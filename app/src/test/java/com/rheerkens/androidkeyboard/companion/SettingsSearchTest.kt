package com.rheerkens.androidkeyboard.companion

import com.rheerkens.androidkeyboard.BuildConfig
import com.rheerkens.androidkeyboard.updates.acceptsReleaseUpdates
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchTest {
    private fun searchSettings(
        query: String,
        labelOf: (SettingEntry) -> String = { it.title },
        locationOf: (SettingEntry) -> String = { it.location },
        extraKeywordsOf: (SettingEntry) -> List<String> = { emptyList() },
    ) = SettingsSearchIndex(labelOf = labelOf, locationOf = locationOf, extraKeywordsOf = extraKeywordsOf)
        .search(query).map { it.entry }

    @Test fun localizedLabelsAreResolvedOnceAndTravelWithTheResult() {
        var reads = 0
        val index = SettingsSearchIndex(labelOf = { entry ->
            reads++
            if (entry.title == "Keyboard shortcuts") "Sneltoetsen" else entry.title
        })
        for (prefix in listOf("snel", "sneltoets", "ctrl")) {
            assertEquals("Sneltoetsen", index.search(prefix).first().label)
        }
        assertEquals(settingsIndex.size, reads)
    }

    private fun titles(query: String) = searchSettings(query).map { it.title }

    @Test fun blankQueryShowsNothing() {
        assertEquals(emptyList<String>(), titles(""))
        assertEquals(emptyList<String>(), titles("  - "))
    }

    @Test fun findsByTitleIgnoringCaseAccentsAndPunctuation() {
        assertEquals("Number row", titles("number")[0])
        assertEquals("Auto-capitalize", titles("AUTO CAP")[0])
        assertEquals("Auto-capitalize", titles("autocapitalize")[0])
        assertEquals("Theme", titles("thème")[0])
    }

    @Test fun findsBySynonyms() {
        assertEquals("Theme", titles("dark mode")[0])
        assertEquals("Vibrate on key press", titles("haptic")[0])
        assertEquals("Keep model loaded", titles("ram")[0])
        assertTrue("Layouts" in titles("qwerty"))
        // Words for pages that became part of another page still find their settings.
        assertEquals("Vibrate on key press", titles("key feedback")[0])
        assertTrue("Speech models" in titles("storage"))
        assertEquals("Learn the gestures", titles("tutorial")[0])
    }

    @Test fun findsLocalizedLabelWhileKeepingTheCanonicalNavigationTarget() {
        val correction = settingsIndex.first { it.title == "Autocorrect" }
        val label: (SettingEntry) -> String = { if (it == correction) "Correction automatique" else it.title }
        for (query in listOf("correction auto", "autocorrect")) {
            val result = searchSettings(query, labelOf = label).first()
            assertEquals(correction, result)
            assertEquals(Destination.SETTINGS_KEYBOARD, result.destination)
            assertTrue(result.highlight)
        }
    }

    @Test fun findsRowsUnderALocalizedDestination() {
        val entries = searchSettings("klembord", locationOf = { entry ->
            entry.locationWith { if (it == Destination.SETTINGS_CLIPBOARD) "Klembord en afbeeldingen" else it.title }
        })
        assertTrue(entries.any { it.title == "Keep copied clips" && it.destination == Destination.SETTINGS_CLIPBOARD })
    }

    @Test fun everyWordMustMatch() {
        assertEquals(listOf("Vibrate on key press"), titles("key vib"))
        assertEquals(emptyList<String>(), titles("vibrate zebra"))
    }

    @Test fun titleMatchesRankAboveKeywordMatches() {
        val results = titles("spelling")
        assertEquals("Match the spelling of my words", results[0])
        assertTrue("Autocorrect" in results)
    }

    @Test fun locationNamesThePageOrItsParent() {
        val number = settingsIndex.first { it.title == "Number row" }
        assertEquals("Settings › Keyboard", number.location)
        assertEquals("Settings › Keyboard", settingsIndex.first { it.title == "Autocorrect" }.location)
        assertEquals("Settings", settingsIndex.first { it.title == "Keyboard" }.location)
        assertEquals("Home", settingsIndex.first { it.title == "Learn the gestures" }.location)
        val dictation = settingsIndex.first { it.title == "Stop after silence" }
        assertEquals("Voice › Dictation settings", dictation.location)
        assertEquals("Voice › Dictation settings", settingsIndex.first { it.title == "Keep model loaded" }.location)
        // A part of a page names the page it is on.
        assertEquals("Settings › About & updates", settingsIndex.first { it.title == "Updates" }.location)
        assertEquals("Settings › About & updates", settingsIndex.first { it.title == "Diagnostics" }.location)
        assertEquals("Settings › Languages & layouts", settingsIndex.first { it.title == "Layouts" }.location)
        assertEquals("Voice", settingsIndex.first { it.title == "Voice typing" }.location)
        assertEquals("Dictionary › Speech rules", settingsIndex.first { it.title == "Use speech rules" }.location)
    }

    @Test fun resultsOpenOverTheSettingsTabSoBackReturnsToThem() {
        assertEquals(listOf(Destination.SETTINGS, Destination.SETTINGS_VOICE), searchResultRoute(Destination.SETTINGS_VOICE))
        assertEquals(listOf(Destination.SETTINGS, Destination.DICTIONARY), searchResultRoute(Destination.DICTIONARY))
        assertEquals(listOf(Destination.SETTINGS, Destination.SETTINGS_KEYBOARD), searchResultRoute(Destination.SETTINGS_KEYBOARD))
    }

    @Test fun titlesAreUnique() {
        val duplicates = settingsIndex.groupBy { it.title }.filterValues { it.size > 1 }.keys
        assertTrue("Duplicate titles: $duplicates", duplicates.isEmpty())
    }

    private val screens = File("src/main/java/com/rheerkens/androidkeyboard/companion/screens")

    /** The screen files that draw a destination's rows. */
    private fun screenOf(destination: Destination): String = when (destination) {
        Destination.ABOUT -> listOf("AboutScreen.kt", "UpdateCard.kt", "DiagnosticsScreen.kt")
        Destination.DICTIONARY -> listOf("DictionaryScreen.kt")
        Destination.KEYBOARD_THEME -> listOf("KeyboardThemeScreen.kt")
        Destination.LANGUAGES -> listOf("LanguagesScreen.kt")
        Destination.SETTINGS_EXPERIMENTAL -> listOf("ExperimentalScreen.kt")
        else -> listOf("SettingsScreen.kt")
    }.joinToString("\n") { File(screens, it).readText() }

    private val rowCall = Regex("""(SwitchRow|ChoiceDialogRow|ActionRow|LinkRow|SecretRow|ValueRow|TextSettingRow)\(\s*(?:title\s*=\s*)?"([^"]+)"""")

    @Test fun everyHighlightedTitleIsARowOnItsOwnScreen() {
        // A renamed or moved row would otherwise stay findable under its old name and never highlight.
        val missing = settingsIndex.filter { it.highlight }.filterNot { entry ->
            val source = screenOf(entry.destination)
            rowCall.findAll(source).any { it.groupValues[2] == entry.title } ||
                "settingHighlight(\"${entry.title}\")" in source ||
                "highlightTitle = \"${entry.title}\"" in source
        }.map { "${it.title} on ${it.destination}" }
        assertTrue("Not a row on its screen: $missing", missing.isEmpty())
    }

    @Test fun everyPageResultIsNamedInTheApp() {
        val source = File("src/main/java/com/rheerkens/androidkeyboard/companion").walk()
            .filter { it.extension == "kt" && it.name != "SettingsSearch.kt" }.joinToString("\n") { it.readText() }
        val missing = settingsIndex.filterNot { it.highlight }
            .filterNot { it.title == it.destination.title || it.title in settingLabelResources || "\"${it.title}\"" in source }
            .map { it.title }
        assertTrue("Not found in the companion screens: $missing", missing.isEmpty())
    }

    @Test fun everySwitchAndChoiceIsIndexed() {
        val titles = settingsIndex.map { it.title }.toSet()
        val unindexed = screens.listFiles()!!.filter { it.extension == "kt" }
            .flatMap { file -> rowCall.findAll(file.readText()).filter { it.groupValues[1] != "LinkRow" }.map { it.groupValues[2] } }
            .filterNot { it in titles }
            .filterNot { it in variantOnly() }
        assertTrue("Settings missing from the search index: $unindexed", unindexed.isEmpty())
    }

    /** Rows only some builds show, and that only those builds index. */
    private fun variantOnly() = buildSet {
        // Only debug builds offer the bundled test clips.
        if (!BuildConfig.DEBUG) add("Dictation audio")
        // UI Preview builds install updates by hand.
        if (!acceptsReleaseUpdates(BuildConfig.APPLICATION_ID)) add("Check for updates automatically")
    }

    @Test fun variantOnlyRowsFollowTheBuild() {
        val titles = settingsIndex.map { it.title }
        assertEquals(BuildConfig.DEBUG, "Dictation audio" in titles)
        assertEquals(acceptsReleaseUpdates(BuildConfig.APPLICATION_ID), "Check for updates automatically" in titles)
    }

    @Test fun dictionaryResultsNameARealTab() {
        for (entry in settingsIndex.filter { it.destination == Destination.DICTIONARY && it.highlight }) {
            assertTrue(entry.title, entry.section in com.rheerkens.androidkeyboard.companion.screens.DICTIONARY_TABS)
        }
    }

    @Test fun keyboardThemeControlsAreFindable() {
        assertEquals("Colors", titles("accent")[0])
        assertEquals("Advanced colors", titles("space bar label")[0])
        assertEquals("Restore default colors", titles("restore")[0])
        assertEquals("Settings › Appearance › Keyboard theme › Custom", settingsIndex.first { it.title == "Contrast" }.location)
    }

    @Test fun layoutAndEverydayAliasesAreWiredToResources() {
        assertTrue("Layouts" in settingLabelResources)
        for (title in listOf(
            "Layouts", "Auto-capitalize", "Number row", "Pointing stick", "Resize and move",
            "Stop after silence", "Keep model loaded", "Learn the gestures", "Updates"
        )) {
            assertTrue(title, title in settingKeywordResources && settingsIndex.any { it.title == title })
        }
    }

    @Test fun localizedAliasesParticipateInRanking() {
        fun result(query: String, title: String): String? =
            searchSettings(query, extraKeywordsOf = { entry ->
                if (entry.title == title) listOf(query) else emptyList()
            }).firstOrNull()?.title
        assertEquals("Theme", result("sombre", "Theme"))
        assertEquals("Vibrate on key press", result("trillen", "Vibrate on key press"))
        assertEquals("Keep copied clips", result("coller", "Keep copied clips"))
        assertEquals("Export words and settings", result("sauvegarde", "Export words and settings"))
    }
}
