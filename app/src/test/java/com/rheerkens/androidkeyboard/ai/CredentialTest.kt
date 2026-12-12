package com.rheerkens.androidkeyboard.ai

import com.rheerkens.androidkeyboard.settings.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CredentialTest {
    private val base = "https://images.example/work/v1"
    private val own = Settings(aiKeyboard = true, aiService = AiService.OWN_SERVER, aiServerUrl = base)
    private val saved = SecretState(saved = true, serverId = serverBinding(base), version = 4)

    @Test fun equivalentAddressesUseTheSameTokenForBothActions() {
        val settings = own.copy(aiServerUrl = "https://IMAGES.example:443/work/v1/images/edits/")
        val read = { secret: Secret, url: String ->
            assertEquals(Secret.SERVER_TOKEN, secret)
            assertEquals(base, url)
            saved.read(secret, url, 4) { "example" }
        }
        assertEquals("example", imageJob(settings, "cat", read, false).job!!.token)
        assertEquals("example", promptJob(settings, "cat", read, false, 0).job!!.token)
        assertEquals("example", textJob(settings, TextRequest.Rewrite("", "text"), read, false).job!!.token)
    }

    @Test fun changingHostPortOrBasePathAndOlderUnboundTokensRequireReviewBeforeReading() {
        for ((settings, credential) in listOf(
            own.copy(aiServerUrl = "https://elsewhere.example/work") to saved,
            own.copy(aiServerUrl = "https://images.example:8443/work") to saved,
            own.copy(aiServerUrl = "https://images.example/Work") to saved,
            own to saved.copy(serverId = null),
        )) {
            val read = { secret: Secret, url: String ->
                credential.read(secret, url, 4) { error("Do not read another server’s token") }
            }
            assertEquals(AiSetup.REVIEW_TOKEN, aiSetupOf(settings, mapOf(Secret.SERVER_TOKEN to credential)))
            assertEquals(AiSetupProblem.CHECK_TOKEN, imageJob(settings, "cat", read, false).problem)
            assertEquals(AiSetupProblem.CHECK_TOKEN, promptJob(settings, "cat", read, false, 0).problem)
            assertEquals(AiSetupProblem.CHECK_TOKEN, textJob(settings, TextRequest.Rewrite("", "text"), read, false).problem)
        }
    }

    @Test fun anonymousRequestsMustBeIntentional() {
        val noToken = SecretState()
        assertNull(aiSetupOf(own, mapOf(Secret.SERVER_TOKEN to noToken)))
        assertNull(noToken.read(Secret.SERVER_TOKEN, base, 0) { error("Nothing saved") }.problem)
        val unavailable = { secret: Secret, url: String -> saved.read(secret, url, 4) { null } }
        assertEquals(AiSetupProblem.CREDENTIAL_UNAVAILABLE, imageJob(own, "cat", unavailable, false).problem)
        assertEquals(AiSetupProblem.CREDENTIAL_UNAVAILABLE, promptJob(own, "cat", unavailable, false, 0).problem)
    }

    @Test fun changingCredentialsOrDestinationWhileReadingCancelsTheRequest() {
        val state = mapOf(Secret.SERVER_TOKEN to saved)
        assertTrue(own.canSendAiRequest(own, 4, state))
        assertFalse(own.canSendAiRequest(own, 3, state))
        assertFalse(own.canSendAiRequest(own.copy(aiKeyboard = false), 4, state))
        assertFalse(own.canSendAiRequest(own.copy(aiService = AiService.OPENAI), 4, state))
        assertFalse(own.canSendAiRequest(own.copy(aiServerUrl = "https://other.example"), 4, state))
        assertEquals(AiSetupProblem.SETTINGS_CHANGED, saved.read(Secret.SERVER_TOKEN, base, 3) {
            error("Credential was replaced")
        }.problem)
    }
}
