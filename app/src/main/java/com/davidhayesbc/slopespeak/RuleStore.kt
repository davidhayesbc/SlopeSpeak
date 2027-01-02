package com.davidhayesbc.slopespeak

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/** Only explicitly configured rules and policies are persisted. Recent titles stay in RAM. */
object RuleStore {
    var rules by mutableStateOf<List<ConversationRule>>(emptyList())
        private set
    var apps by mutableStateOf(MessageSource.entries.associateWith(::defaultAppPolicy))
        private set
    var tags by mutableStateOf(ConversationTag.entries.associateWith(::defaultTagPolicy))
        private set
    var mountain by mutableStateOf(MountainPolicy())
        private set
    var valid by mutableStateOf(true)
        private set
    private var loaded = false
    fun load(context: Context) {
        if (loaded) return
        loaded = true
        try {
            val prefs = context.getSharedPreferences("reader_rules", Context.MODE_PRIVATE)
            val data = JSONArray(prefs.getString("rules", "[]") ?: "[]")
            require(data.length() <= 128)
            rules = (0 until data.length()).map { i ->
                val row = data.getJSONObject(i)
                val id = row.getString("id")
                require(id.isNotBlank() && id.length <= 512)
                ConversationRule(ConversationKey(MessageSource.valueOf(row.getString("source")), id),
                    row.getString("alias").take(80),
                    RuleMode.valueOf(row.getString("mode")), ReadStyle.valueOf(row.getString("style")),
                    if (row.has("tag")) ConversationTag.valueOf(row.getString("tag")) else null, row.optBoolean("isGroup", false))
            }
            require(rules.distinctBy { it.key }.size == rules.size)
            val sourceData = JSONObject(prefs.getString("apps", "{}") ?: "{}")
            apps = MessageSource.entries.associateWith { source ->
                (if (sourceData.has(source.name)) sourceData.getJSONObject(source.name) else null)?.let {
                    AppPolicy(it.getBoolean("enabled"), ReadStyle.valueOf(it.getString("style")),
                        it.optBoolean("announceGroup", defaultAppPolicy(source).announceGroup))
                } ?: defaultAppPolicy(source)
            }
            mountain = readMountain(JSONObject(prefs.getString("mountain", "{}") ?: "{}"))
            val tagData = JSONObject(prefs.getString("tags", "{}") ?: "{}")
            tags = ConversationTag.entries.associateWith { tag ->
                (if (tagData.has(tag.name)) tagData.getJSONObject(tag.name) else null)?.let {
                    TagPolicy(RuleMode.valueOf(it.getString("mode")),
                        if (it.has("style")) ReadStyle.valueOf(it.getString("style")) else null)
                } ?: defaultTagPolicy(tag)
            }
        } catch (_: Exception) {
            valid = false
            ReaderState.status = "Could not load rules; reader disabled"
        }
    }

    fun update(context: Context, rule: ConversationRule) {
        load(context)
        if (!valid) return
        if (rules.none { it.key == rule.key } && rules.size >= 128) {
            ReaderState.status = "Rule limit reached; remove an override first"
            return
        }
        rules = rules.filterNot { it.key == rule.key } + rule
        persist(context)
    }
    fun remove(context: Context, key: ConversationKey) {
        load(context)
        if (!valid) return
        rules = rules.filterNot { it.key == key }
        persist(context)
    }
    fun updateApp(context: Context, source: MessageSource, policy: AppPolicy) {
        load(context)
        if (!valid) return
        apps = apps + (source to policy)
        persist(context)
    }
    fun updateTag(context: Context, tag: ConversationTag, policy: TagPolicy) {
        load(context)
        if (!valid || tag == ConversationTag.Muted) return
        tags = tags + (tag to policy)
        persist(context)
    }
    fun updateMountain(context: Context, policy: MountainPolicy) {
        load(context)
        if (!valid) return
        mountain = policy.copy(modes = mapOf(MountainSource.Direct to (policy.modes[MountainSource.Direct] ?: RuleMode.Off)), operations = emptySet())
        persist(context)
    }
    internal fun readMountain(row: JSONObject): MountainPolicy {
        val defaults = MountainPolicy()
        val modes = row.optJSONObject("modes")
        fun <T : Enum<T>> readSet(name: String, values: List<T>, fallback: Set<T>): Set<T> {
            if (!row.has(name)) return fallback
            val entries = row.getJSONArray(name)
            return (0 until entries.length()).map { i ->
                values.first { it.name == entries.getString(i) }
            }.toSet()
        }
        return MountainPolicy(
            // Retired My Epic / Peak Live settings are intentionally ignored on upgrade.
            mapOf(MountainSource.Direct to (modes?.takeIf { it.has(MountainSource.Direct.name) }
                ?.let { RuleMode.valueOf(it.getString(MountainSource.Direct.name)) } ?: RuleMode.Off)),
            readSet("lifts", AlpineLift.entries, defaults.lifts),
            readSet("statuses", LiftStatus.entries, defaults.statuses),
            emptySet(),
            LiftPollInterval.entries.firstOrNull { it.name == row.optString("pollInterval") } ?: defaults.pollInterval
        )
    }
    private fun mountainJson(): JSONObject {
        val modes = JSONObject()
        mountain.modes.forEach { (source, mode) -> modes.put(source.name, mode.name) }
        return JSONObject().put("modes", modes)
            .put("lifts", JSONArray(mountain.lifts.map { it.name }))
            .put("statuses", JSONArray(mountain.statuses.map { it.name }))
            .put("operations", JSONArray(mountain.operations.map { it.name }))
            .put("pollInterval", mountain.pollInterval.name)
    }
    private fun persist(context: Context) {
        // Invalidate already prepared speech before any new policy takes effect.
        ReaderState.policyChanged?.invoke()
        val data = JSONArray()
        rules.forEach {
            val row = JSONObject().put("source", it.key.source.name).put("id", it.key.id)
                .put("alias", it.alias).put("mode", it.mode.name).put("style", it.style.name).put("isGroup", it.isGroup)
            it.tag?.let { tag -> row.put("tag", tag.name) }
            data.put(row)
        }
        val sourceData = JSONObject()
        apps.forEach { (source, policy) ->
            sourceData.put(source.name, JSONObject().put("enabled", policy.enabled).put("style", policy.style.name).put("announceGroup", policy.announceGroup))
        }
        val tagData = JSONObject()
        tags.forEach { (tag, policy) ->
            val row = JSONObject().put("mode", policy.mode.name)
            policy.style?.let { row.put("style", it.name) }
            tagData.put(tag.name, row)
        }
        val saved = runCatching {
            context.getSharedPreferences("reader_rules", Context.MODE_PRIVATE).edit()
                .putString("rules", data.toString()).putString("apps", sourceData.toString())
                .putString("tags", tagData.toString()).putString("mountain", mountainJson().toString()).commit()
        }.getOrDefault(false)
        if (!saved) {
            valid = false
            ReaderState.stop?.invoke("Couldn't save rules; reader stopped")
            ReaderState.status = "Couldn't save rules; reader disabled"
        }
    }
}