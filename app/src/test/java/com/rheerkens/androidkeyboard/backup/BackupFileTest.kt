package com.rheerkens.androidkeyboard.backup

import com.rheerkens.androidkeyboard.settings.SettingsStore
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupFileTest {
    private fun readSettings(groups: String) = BackupFile.read(
        """{"format":"lowkey-backup","version":1,"settings":$groups}""".byteInputStream(),
    ).settings

    @Test fun wrongPreferenceTypesAreRejectedBeforeReview() {
        for (invalid in listOf(
            """{"string":{"number_row":"true"}}""",
            """{"boolean":{"number_row":"true"}}""",
            """{"boolean":{"hardware_shortcuts":1}}""",
            """{"boolean":{"theme":true}}""",
            """{"stringSet":{"enabled_keyboards":["nl",7]}}""",
            """{"string":{"enabled_keyboards":"nl"}}""",
            """{"string":{"current_keyboard":"nl\u0000"}}""",
            """{"string":{"keyboard_placement":"${"x".repeat(8193)}"}}""",
            """{"string":{"theme":"DARK"},"boolean":{"theme":true}}""",
            """{"int":{"old_option":1},"long":{"old_option":2}}""",
            """{"float":{"old_option":1e77}}""",
            """{"boolean":[]}""",
            "[]",
        )) {
            val error = assertThrows(invalid, BackupReadException::class.java) { readSettings(invalid) }
            assertEquals(BackupReadFailure.INVALID_SETTINGS, error.reason)
        }
    }

    @Test fun unrelatedFilesDoNotSuggestRepairingSettings() {
        val error = assertThrows(BackupReadException::class.java) {
            BackupFile.read("""{"format":"unrelated","settings":[]}""".byteInputStream())
        }
        assertEquals(BackupReadFailure.NOT_BACKUP, error.reason)
    }

    @Test fun legacyLayoutKeysStillWorkAndUnknownKeysAreIgnored() {
        val settings = readSettings(
            """{"string":{"current_layout":"NL_NL","old_option":"unused"},
                "stringSet":{"enabled_layouts":["EN_US","NL_NL"]}}""",
        )
        assertEquals(mapOf("current_layout" to "NL_NL", "enabled_layouts" to setOf("EN_US", "NL_NL")), settings)
    }

    @Test fun importingOldPrivacyOptionsCannotChangeLocalPolicyOrRedirectRequests() {
        val settings = readSettings(
            """{"boolean":{"ai_keyboard":true,"learn_from_typing":true,"recent_screenshots":true,
                "auto_start_voice":true,"keyboard_first_dictation":false,"continuous":true,"dictation_recovery_no_time_limit":true,
                "image_save_to_gallery":true,"check_for_updates":true,"setup_skipped":true},
                "string":{"ai_service":"OWN_SERVER","ai_server_url":"https://other.example",
                "last_mode":"VOICE","clip_expiry":"ONE_HOUR","recent_emoji":"sample"}}""",
        )
        assertEquals(emptyMap<String, Any>(), settings)
    }

    @Test fun exportOmitsDeviceOnlyValuesAndRoundTripsTransferablePreferences() {
        val portable = mapOf("hardware_shortcuts" to false, "number_row" to true,
            "enabled_keyboards" to setOf("nl", "fr"), "theme" to "LIGHT")
        val all = portable + mapOf("ai_server_url" to "https://local.example", "learn_from_typing" to true)
        assertEquals(portable, SettingsStore.portableSettings(all))
        val bytes = ByteArrayOutputStream()
        BackupFile.write(bytes, BackupContents(emptyList(), emptyList(), all), 0)
        val file = bytes.toString("UTF-8")
        assertFalse("local.example" in file)
        assertFalse("learn_from_typing" in file)
        assertEquals(portable, BackupFile.read(file.byteInputStream()).settings)
    }
}
