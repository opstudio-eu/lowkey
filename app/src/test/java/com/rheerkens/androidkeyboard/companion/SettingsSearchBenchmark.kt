package com.rheerkens.androidkeyboard.companion

import org.junit.Test
import org.junit.Assume.assumeTrue

class SettingsSearchBenchmark {
    @Test fun queries() {
        assumeTrue(System.getenv("LOWKEY_BENCH") == "1")
        val queries = listOf("number row", "auto cap", "spelling", "dark mode", "search", "qwerty", "vibration", "model")
            .flatMap { word -> (1..word.length).map(word::take) }
        // Keep the original result set comparable when measuring the index migration.
        val index = SettingsSearchIndex(settingsIndex.filterNot { it.title in setOf("Keyboard shortcuts", "App language") })
        val search: (String) -> List<SettingEntry> = { index.search(it).map(SettingResult::entry) }
        repeat(3) { queries.forEach { search(it) } }
        var checksum = 0
        val samples = List(12) {
            queries.map {
                val start = System.nanoTime()
                val results = search(it)
                val elapsed = System.nanoTime() - start
                checksum = 31 * checksum + results.map { it.title }.hashCode()
                elapsed
            }
        }.flatten().sorted()
        println("Search n=${samples.size} p50=${samples[samples.size/2]}ns p95=${samples[95*samples.size/100]}ns checksum=$checksum")
    }
}
