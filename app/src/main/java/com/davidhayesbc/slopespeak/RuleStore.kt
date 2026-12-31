package com.davidhayesbc.slopespeak

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/** Only user-selected source, conversation identifiers and labels live in private local preferences. */
object RuleStore {
    var rules by mutableStateOf<List<ConversationRule>>(emptyList())
        private set
    private var loaded = false
    fun load(context: Context) {
        if (loaded) return
        rules = runCatching {
            val raw = context.getSharedPreferences("reader_rules", Context.MODE_PRIVATE).getString("rules", "[]")
            val data = JSONArray(raw ?: "[]")
            (0 until minOf(data.length(), 128)).mapNotNull { i ->
                runCatching {
                    val row = data.getJSONObject(i)
                    val id = row.getString("id")
                    require(id.isNotBlank() && id.length <= 512)
                    ConversationRule(ConversationKey(MessageSource.valueOf(row.getString("source")), id),
                        row.getString("alias").take(80),
                        RuleMode.valueOf(row.getString("mode")), ReadStyle.valueOf(row.getString("style")))
                }.getOrNull()
            }
        }.getOrDefault(emptyList())
        loaded = true
    }
    fun update(context: Context, rule: ConversationRule) {
        if (ReaderState.armed) return
        load(context)
        if (rule.key !in rules.map { it.key } && rules.size >= 128) return
        rules = rules.filterNot { it.key == rule.key } + rule
        persist(context)
    }
    fun remove(context: Context, key: ConversationKey) {
        if (ReaderState.armed) return
        rules = rules.filterNot { it.key == key }
        persist(context)
    }
    private fun persist(context: Context) {
        val data = JSONArray()
        rules.forEach {
            data.put(JSONObject().put("source", it.key.source.name).put("id", it.key.id)
                .put("alias", it.alias).put("mode", it.mode.name).put("style", it.style.name))
        }
        context.getSharedPreferences("reader_rules", Context.MODE_PRIVATE).edit()
            .putString("rules", data.toString()).apply()
    }
}
