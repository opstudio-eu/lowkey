package com.rheerkens.androidkeyboard.backup

import com.rheerkens.androidkeyboard.dictionary.PersonalTerm
import com.rheerkens.androidkeyboard.dictionary.PhraseRule
import com.rheerkens.androidkeyboard.settings.SettingsStore
import java.io.InputStream
import java.io.OutputStream
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Saved words, speech rules and transferable keyboard settings. */
data class BackupContents(
    val terms: List<PersonalTerm>,
    val rules: List<PhraseRule>,
    /** Stored settings: Boolean, String or a set of strings, by key. */
    val settings: Map<String, Any>,
)

internal enum class BackupReadFailure { NOT_BACKUP, INVALID_SETTINGS, TOO_LARGE, NEWER_VERSION }

internal class BackupReadException(val reason: BackupReadFailure, cause: Throwable? = null) :
    IllegalArgumentException(reason.name, cause)

/**
 * The backup file the user saves and opens with Android's file picker: readable JSON, so it can
 * be checked or kept in any folder. Word lists, speech models and the keyboard theme's photo are
 * not in it; they download or are chosen again.
 */
object BackupFile {
    const val MIME = "application/json"
    const val NAME = "lowkey-backup.json"
    private const val FORMAT = "lowkey-backup"
    private const val VERSION = 1
    /** A backup is small; anything larger is not one. */
    private const val MAX_BYTES = 4 shl 20

    fun write(out: OutputStream, contents: BackupContents, exportedAt: Long) {
        val settings = JSONObject()
        fun group(name: String) = settings.optJSONObject(name) ?: JSONObject().also { settings.put(name, it) }
        for ((key, value) in SettingsStore.portableSettings(contents.settings).toSortedMap()) when (value) {
            is Boolean -> group("boolean").put(key, value)
            is String -> group("string").put(key, value)
            is Set<*> -> group("stringSet").put(key, JSONArray(value.filterIsInstance<String>().sorted()))
        }
        val root = JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("exportedAt", exportedAt)
            .put("words", JSONArray().apply { contents.terms.forEach { put(JSONObject().put("text", it.text).put("addedAt", it.addedAt)) } })
            .put("speechRules", JSONArray().apply {
                contents.rules.forEach { put(JSONObject().put("spoken", it.spoken).put("written", it.written).put("enabled", it.enabled)) }
            })
            .put("settings", settings)
        out.write(root.toString(2).toByteArray(Charsets.UTF_8))
        out.flush()
    }

    /** The contents of a backup file. Throws [IllegalArgumentException] for a file that isn't one. */
    fun read(input: InputStream): BackupContents {
        val buffer = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        while (true) {
            val n = input.read(chunk)
            if (n < 0) break
            buffer.write(chunk, 0, n)
            if (buffer.size() > MAX_BYTES) throw BackupReadException(BackupReadFailure.TOO_LARGE)
        }
        val bytes = buffer.toByteArray()
        try {
            val root = JSONObject(String(bytes, Charsets.UTF_8))
            if (root.optString("format") != FORMAT) throw BackupReadException(BackupReadFailure.NOT_BACKUP)
            val version = root.optInt("version")
            if (version < 1) throw BackupReadException(BackupReadFailure.NOT_BACKUP)
            if (version > VERSION) throw BackupReadException(BackupReadFailure.NEWER_VERSION)
            val words = root.optJSONArray("words") ?: JSONArray()
            val terms = List(words.length()) { i ->
                words.getJSONObject(i).let { PersonalTerm(0, it.getString("text"), it.optLong("addedAt")) }
            }
            val spoken = root.optJSONArray("speechRules") ?: JSONArray()
            val rules = List(spoken.length()) { i ->
                spoken.getJSONObject(i).let { PhraseRule(0, it.getString("spoken"), it.getString("written"), it.optBoolean("enabled", true)) }
            }
            val settings = if (root.has("settings")) readSettings(root) else emptyMap()
            return BackupContents(terms, rules, settings)
        } catch (e: JSONException) {
            throw BackupReadException(BackupReadFailure.NOT_BACKUP, e)
        }
    }

    // JSONObject's typed getters can coerce strings, numbers and booleans. Check the original
    // JSON types before presenting the review, so invalid data can't cause a partial import.
    private fun readSettings(root: JSONObject): Map<String, Any> {
        val values = mutableMapOf<String, Any>()
        try {
            val groups = root.getJSONObject("settings")
            for (name in groups.keys()) {
                val group = groups.getJSONObject(name)
                for (key in group.keys()) {
                    require(key !in values)
                    val raw = group.get(key)
                    values[key] = when (name) {
                        "boolean" -> raw.also { require(it is Boolean) }
                        "string" -> raw.also { require(it is String) }
                        "stringSet" -> {
                            require(raw is JSONArray)
                            buildSet<String> {
                                for (i in 0 until raw.length()) {
                                    val item = raw.get(i)
                                    require(item is String)
                                    add(item)
                                }
                            }
                        }
                        // Version 1 also supported numeric preferences.
                        "int", "long" -> raw.also { require(it is Int || it is Long) }
                        "float" -> raw.also { require(it is Number && it.toFloat().isFinite()) }
                        else -> throw JSONException("Unknown settings group")
                    }
                }
            }
            return SettingsStore.portableSettings(values)
        } catch (e: JSONException) {
            throw BackupReadException(BackupReadFailure.INVALID_SETTINGS, e)
        } catch (e: IllegalArgumentException) {
            throw BackupReadException(BackupReadFailure.INVALID_SETTINGS, e)
        }
    }
}
