package com.rheerkens.androidkeyboard.companion

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class OnboardingTranslationsTest {
    @Test fun dutchAndFrenchCoverTheSameStringsAndPlaceholders() {
        val english = strings("")
        assertTrue("Onboarding, voice setup and main navigation must be covered", english.size >= 40)
        val placeholder = Regex("%(?:\\d+\\$)?(?:\\.\\d+)?[dfs]")
        assertTrue("Everyday features must be covered", setOf(
            "settings_search", "settings_autocorrect", "settings_suggestions", "settings_learning",
            "ime_search_emoji", "ime_emoji_search_query", "ime_clipboard_empty", "ime_dictation_insert",
            "voice_note_failed", "voice_note_cancelled", "voice_note_cancelled_words:one",
            "voice_note_left_in_field:other", "voice_note_rules:other", "voice_memory_empty",
            "dictionary_matches:one", "dictionary_rule_count:other", "languages_add", "models_progress",
            "settings_keep_clips", "search_clipboard_keywords", "key_space", "backspace_before_cursor",
            "backspace_delete_word_count:other", "fan_clear_clips", "emoji_category_travel",
            "language_menu_switch", "picker_retry", "updates_tap_install",
            "resize_top", "about_privacy_body", "photos_allow_all", "search_layouts_label", "search_caps_keywords",
            "image_caption", "image_shape_delete", "theme_advanced", "theme_contrast_low:other", "theme_role_stop",
            "diagnostics_title", "diagnostics_show_sessions:other", "diagnostics_technical_log",
            "experimental_keyboard_detail", "experimental_sent_detail", "experimental_credential_refused",
            "ai_ui_prompt", "ai_ui_request_limit", "ai_ui_attached:other", "ai_ui_running:one",
            "transfer_connection", "transfer_file", "transfer_storage", "transfer_remote", "brand_visit",
        ).all { it in english })
        for (locale in listOf("-nl", "-fr")) {
            val localized = strings(locale)
            // French has a separate category for multiples of a million.
            val expected = if (locale == "-fr") {
                english + english.filterKeys { it.endsWith(":other") }
                    .mapKeys { it.key.removeSuffix(":other") + ":many" }
            } else english
            assertEquals(locale, expected.keys, localized.keys)
            for ((key, source) in expected) {
                val target = localized.getValue(key)
                assertTrue("$locale $key must not be blank", target.isNotBlank())
                assertEquals("$locale $key placeholders",
                    placeholder.findAll(source).map { it.value }.sorted().toList(),
                    placeholder.findAll(target).map { it.value }.sorted().toList())
            }
            assertNotEquals(english["welcome_setup"], localized["welcome_setup"])
            assertNotEquals(english["voice_ready"], localized["voice_ready"])
            assertTrue(localized.getValue("tour_practice_cursor").split("\\n").size >= 3)
        }
    }

    @Test fun everydayKeyboardUiDoesNotIntroduceEnglishDisplayLiterals() {
        val root = File("src/main/java/com/rheerkens/androidkeyboard")
        val sources = listOf("keyboard/ui", "voice/ui", "editor").flatMap { dir ->
            File(root, dir).walkTopDown().filter { it.extension == "kt" }.toList()
        } + listOf("UpdateCard.kt", "PhotoAccessCard.kt", "KeyboardThemeScreen.kt", "DiagnosticsScreen.kt", "ExperimentalScreen.kt")
            .map { File(root, "companion/screens/$it") }
        val exceptions = setOf("ABC")
        val literal = Regex(
            """(?<![\w.])(?:Text|PressTarget|PlacementDragTarget)\(\s*"([\p{Lu}][^"\n]*)"|""" +
                """StripIconButton\(\s*[^,\n]+,\s*"([\p{Lu}][^"\n]*)"|""" +
                """(?:contentDescription|stateDescription|onClickLabel)\s*=\s*"([\p{Lu}][^"\n]*)""""
        )
        val violations = sources.flatMap { file ->
            literal.findAll(file.readText()).mapNotNull { match ->
                val label = match.groupValues.drop(1).firstOrNull { it.isNotEmpty() }
                if (label == null || label in exceptions) null else "${file.name}: $label"
            }.toList()
        }
        assertTrue("Use localized string resources:\n${violations.joinToString("\n")}", violations.isEmpty())
    }

    private fun strings(locale: String): Map<String, String> {
        return buildMap {
            for (file in File("src/main/res/values$locale").listFiles().orEmpty().filter { it.extension == "xml" }) {
                val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
                val nodes = document.getElementsByTagName("string")
                for (i in 0 until nodes.length) {
                    val node = nodes.item(i) as Element
                    if (node.getAttribute("translatable") == "false") continue
                    val key = node.getAttribute("name")
                    check(key !in this) { "Duplicate string: $key" }
                    put(key, node.textContent)
                }
                val plurals = document.getElementsByTagName("plurals")
                for (i in 0 until plurals.length) {
                    val group = plurals.item(i) as Element
                    val variants = group.getElementsByTagName("item")
                    for (j in 0 until variants.length) {
                        val variant = variants.item(j) as Element
                        val key = "${group.getAttribute("name")}:${variant.getAttribute("quantity")}"
                        check(key !in this) { "Duplicate plural: $key" }
                        put(key, variant.textContent)
                    }
                }
            }
        }
    }
}
