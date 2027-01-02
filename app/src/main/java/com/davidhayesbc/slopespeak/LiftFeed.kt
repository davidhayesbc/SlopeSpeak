package com.davidhayesbc.slopespeak

import java.io.ByteArrayOutputStream
import java.io.StringReader
import java.net.URL
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale
import javax.net.ssl.HttpsURLConnection
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.xml.sax.InputSource
import org.xml.sax.SAXException

internal data class LiftSnapshot(val updatedMs: Long, val states: Map<AlpineLift, LiftStatus>)
internal interface LiftFeedProvider { fun fetch(): LiftSnapshot? }

enum class LiftPollInterval(val label: String, val seconds: Long) {
    Fast("30 seconds", 30), Standard("1 minute", 60), Slow("2 minutes", 120),
    Five("5 minutes", 300), Ten("10 minutes", 600), Fifteen("15 minutes", 900),
    Thirty("30 minutes", 1800), Hour("60 minutes", 3600);
    fun delayMs(failures: Int): Long {
        val base = seconds * 1000
        if (failures <= 0) return base
        // Never poll more often than requested, including interval > 5 minutes.
        return (base * (1L shl failures.coerceIn(1, 4))).coerceAtMost(maxOf(300_000L, base * 2))
    }
}

/** Exact names and mountain identity from the WB lift XML schema, not wait-time/speed inference. */
internal object WbLiftXml {
    const val MAX_BYTES = 128 * 1024
    private val names = mapOf(
        ("Whistler" to "PEAK EXPRESS") to AlpineLift.Peak,
        ("Whistler" to "HARMONY 6 EXPRESS") to AlpineLift.Harmony,
        ("Whistler" to "SYMPHONY EXPRESS") to AlpineLift.Symphony,
        ("Whistler" to "T-BARS") to AlpineLift.Tbars,
        ("Blackcomb" to "GLACIER EXPRESS") to AlpineLift.Glacier,
        ("Blackcomb" to "7TH HEAVEN EXPRESS") to AlpineLift.Seventh,
        ("Blackcomb" to "CRYSTAL RIDGE EXPRESS") to AlpineLift.Crystal,
        ("Blackcomb" to "SHOWCASE T-BAR") to AlpineLift.Showcase,
        ("Blackcomb" to "SHOWCASE QUAD") to AlpineLift.Showcase
    )
    private val format = DateTimeFormatter.ofPattern("M/d/uuuu h:mm:ss a", Locale.US)
        .withResolverStyle(ResolverStyle.STRICT)
    // WB's feed has a local wall-clock timestamp, verified since BC chose permanent UTC-07.
    private val wbOffset = ZoneOffset.ofHours(-7)

    fun parse(bytes: ByteArray): LiftSnapshot? = runCatching {
        require(bytes.isNotEmpty() && bytes.size <= MAX_BYTES)
        val xml = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
        // Reject all declarations/DTD/CDATA before XML parsing; no external entities or schema lookup.
        require(!xml.contains("<!"))
        val factory = DocumentBuilderFactory.newInstance()
        factory.isExpandEntityReferences = false
        val builder = factory.newDocumentBuilder()
        builder.setEntityResolver { _, _ -> throw SAXException("External entity not allowed") }
        val root = builder.parse(InputSource(StringReader(xml))).documentElement
        require(root.tagName == "Lifts")
        val updated = LocalDateTime.parse(root.getAttribute("updated"), format)
            .toInstant(wbOffset).toEpochMilli()
        val rows = root.childNodes
        val states = mutableMapOf<AlpineLift, LiftStatus>()
        val seen = mutableSetOf<AlpineLift>()
        for (i in 0 until rows.length) {
            val row = rows.item(i) as? Element ?: continue
            require(row.tagName == "Lift")
            val lift = names[row.getAttribute("mountain") to row.getAttribute("name")] ?: continue
            require(seen.add(lift)) // Conflicting duplicate identities invalidate the snapshot.
            when (row.getAttribute("status")) {
                "OPEN" -> states[lift] = LiftStatus.Open
                "CLOSED" -> states[lift] = LiftStatus.Closed
                "STANDBY" -> states[lift] = LiftStatus.Hold
                // Unknown/missing state is not a closure.
            }
        }
        require(states.isNotEmpty())
        LiftSnapshot(updated, states.toMap())
    }.getOrNull()
}

/** Single public HTTPS request; no credentials, redirects, private data or cookies supplied. */
internal class WbLiftFeedProvider : LiftFeedProvider {
    override fun fetch(): LiftSnapshot? = runCatching {
        val connection = URL("https://secure.whistlerblackcomb.com/ls/lifts.aspx")
            .openConnection() as HttpsURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            connection.useCaches = false
            connection.setRequestProperty("Accept", "text/xml, application/xml")
            connection.setRequestProperty("User-Agent", "SlopeSpeak/0.1")
            if (Thread.currentThread().isInterrupted || connection.responseCode != 200) return null
            val type = connection.contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
            if (type != "text/xml" && type != "application/xml") return null
            if (connection.contentLengthLong > WbLiftXml.MAX_BYTES) return null
            val deadline = System.nanoTime() + 12_000_000_000L
            val bytes = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(4096)
                while (true) {
                    if (Thread.currentThread().isInterrupted || System.nanoTime() > deadline) return null
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (bytes.size() + count > WbLiftXml.MAX_BYTES) return null
                    bytes.write(buffer, 0, count)
                }
            }
            WbLiftXml.parse(bytes.toByteArray())
        } finally { connection.disconnect() }
    }.getOrNull()
}

/** Quiet first snapshot and re-baseline after outages, unknown states or clock rollback. */
internal class LiftTransitions(private val maximumGapMs: Long) {
    private var previous: LiftSnapshot? = null
    private var highestUpdated = Long.MIN_VALUE
    private var previousReceived = 0L
    fun invalidate() { previous = null; previousReceived = 0L }
    fun observe(snapshot: LiftSnapshot, nowMs: Long): List<MountainAlert.Lift>? {
        if (snapshot.updatedMs > nowMs + 5_000 || nowMs - snapshot.updatedMs > 120_000 ||
            snapshot.updatedMs < highestUpdated || snapshot.states.isEmpty()) {
            invalidate()
            return null
        }
        val before = previous
        if (before != null && snapshot.updatedMs == before.updatedMs && snapshot.states != before.states) {
            invalidate()
            return null
        }
        val changes = if (before == null || nowMs < previousReceived ||
            nowMs - previousReceived > maximumGapMs || snapshot.updatedMs == highestUpdated) emptyList()
        else snapshot.states.mapNotNull { (lift, status) ->
            val prior = before.states[lift]
            if (prior != null && prior != status) MountainAlert.Lift(MountainSource.Direct, lift, status)
            else null
        }
        highestUpdated = snapshot.updatedMs
        previous = snapshot
        previousReceived = nowMs
        return changes
    }
}
