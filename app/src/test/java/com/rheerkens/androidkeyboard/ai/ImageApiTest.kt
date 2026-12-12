package com.rheerkens.androidkeyboard.ai

import com.rheerkens.androidkeyboard.R

import com.rheerkens.androidkeyboard.settings.Settings
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class ImageApiTest {
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3)

    /** The Create image endpoint for an own server's address, and why there is none. */
    private data class Endpoint(val url: String?, val problem: AiAddressProblem?)
    private fun own(url: String, local: Boolean = false) = AiConnection.apiBase(AiService.OWN_SERVER, url, local)
        .let { Endpoint(it.endpoint(AiAction.CREATE_IMAGE.path), it.problem) }

    @Test
    fun openAiAlwaysUsesItsOwnEndpoint() {
        assertEquals("https://api.openai.com/v1/images/generations",
            AiConnection.apiBase(AiService.OPENAI, "https://ignored.example").endpoint(AiAction.CREATE_IMAGE.path))
    }

    @Test
    fun ownServerGetsTheImageApiPath() {
        assertEquals("https://images.example.net/v1/images/generations", own("https://images.example.net").url)
        assertEquals("https://images.example.net/v1/images/generations", own(" https://images.example.net/ ").url)
        assertEquals("https://images.example.net:8443/api/v1/images/generations", own("https://images.example.net:8443/api").url)
        assertEquals("https://h.example/custom/images/generations", own("https://h.example/custom/images/generations").url)
        assertEquals("https://h.example/v1/images/generations", own("https://h.example/v1").url)
        assertEquals("https://h.example/v1/images/generations", own("https://h.example/v1/").url)
    }

    @Test
    fun ownServerNeedsHttpsExceptLocallyInDebug() {
        assertNull(own("http://images.example.net").url)
        assertNull(own("http://127.0.0.1:8787").url)
        assertEquals("http://127.0.0.1:8787/v1/images/generations", own("http://127.0.0.1:8787", local = true).url)
        assertNull(own("http://images.example.net", local = true).url)
    }

    @Test
    fun badAddressesSayWhy() {
        assertEquals(AiAddressProblem.EMPTY, own("  ").problem)
        assertEquals(AiAddressProblem.INCOMPLETE, own("images.example.net").problem)
        assertEquals(AiAddressProblem.INCOMPLETE, own("ftp://images.example.net").problem)
        assertEquals(AiAddressProblem.HAS_SECRETS, own("https://name:secret@localhost").problem)
        assertEquals(AiAddressProblem.HAS_SECRETS, own("https://images.example.net/?key=abc").problem)
        assertEquals(AiAddressProblem.HAS_SECRETS, own("https://images.example.net/#x").problem)
        assertEquals(AiAddressProblem.BAD_PORT, own("https://images.example.net:99999").problem)
        assertEquals(AiAddressProblem.NOT_HTTPS, own("http://images.example.net").problem)
    }

    @Test
    fun localizedFailureDoesNotDependOnProviderWording() {
        val reason = """{"error":{"message":"Untranslated provider message"}}"""
        val image = ImageApi.parse(429, reason) as ImageReply.Failed
        val prompt = PromptApi.parse(503, reason) as PromptReply.Failed
        assertEquals(AiReplyError(R.string.ai_ui_request_limit), image.presentation)
        assertEquals(AiReplyError(R.string.ai_ui_request_server, 503), prompt.presentation)
    }

    @Test
    fun anImageReplacesOnlyTheClipFromBeforeOrLowkeysOwn() {
        // Nothing copied meanwhile.
        assertTrue(mayReplaceClip(current = 100, atSubmit = 100, lastOwn = 0))
        // Another image Lowkey made meanwhile: the newest image takes its place.
        assertTrue(mayReplaceClip(current = 200, atSubmit = 100, lastOwn = 200))
        // The user copied something meanwhile: it stays.
        assertTrue(!mayReplaceClip(current = 300, atSubmit = 100, lastOwn = 200))
        assertTrue(!mayReplaceClip(current = 300, atSubmit = 100, lastOwn = 0))
    }

    @Test
    fun requestAsksForOneImage() {
        val body = JSONObject(ImageApi.requestBody("a cat \"in\" sunglasses", "gpt-image-2.6-flare", ImageQuality.LOW))
        assertEquals("gpt-image-2.6-flare", body.getString("model"))
        assertEquals("a cat \"in\" sunglasses", body.getString("prompt"))
        assertEquals(1, body.getInt("n"))
        assertEquals("low", body.getString("quality"))
        assertTrue(!JSONObject(ImageApi.requestBody("x", "m", null)).has("quality"))
        assertEquals(ImageApi.MAX_PROMPT_CHARS, JSONObject(ImageApi.requestBody("y".repeat(5000), "m", null)).getString("prompt").length)
    }

    @Test
    fun readsABase64Image() {
        val body = """{"created":1,"data":[{"b64_json":"${Base64.getEncoder().encodeToString(png)}"}]}"""
        val reply = ImageApi.parse(200, body) as ImageReply.Image
        assertEquals("image/png", reply.mimeType)
        assertArrayEquals(png, reply.bytes)
    }

    @Test
    fun rejectsWhatIsNotAnImage() {
        val text = Base64.getEncoder().encodeToString("hello".toByteArray())
        assertTrue(ImageApi.parse(200, """{"data":[{"b64_json":"$text"}]}""") is ImageReply.Failed)
        assertTrue(ImageApi.parse(200, """{"data":[]}""") is ImageReply.Failed)
        assertTrue(ImageApi.parse(200, "<html>") is ImageReply.Failed)
    }

    @Test
    fun refusesImagesLargerThanTheHistoryKeeps() {
        val huge = "A".repeat(ImageApi.MAX_IMAGE_BYTES / 3 * 4 + 8)
        assertEquals(ImageReply.Failed("The image is too large", presentation = AiReplyError(R.string.ai_ui_image_large)),
            ImageApi.parse(200, """{"data":[{"b64_json":"$huge"}]}"""))
    }

    @Test
    fun followsOnlyHttpsLinks() {
        assertEquals(ImageReply.Link("https://cdn.example/x.png"), ImageApi.parse(200, """{"data":[{"url":"https://cdn.example/x.png"}]}"""))
        assertTrue(ImageApi.parse(200, """{"data":[{"url":"http://cdn.example/x.png"}]}""") is ImageReply.Failed)
        // A JSON null must not read as the text "null" (Android's optString does that).
        assertEquals(ImageReply.Link("https://cdn.example/x.png"),
            ImageApi.parse(200, """{"data":[{"b64_json":null,"url":"https://cdn.example/x.png"}]}"""))
    }

    @Test
    fun errorsArePlain() {
        assertEquals(ImageReply.Failed("The API key or token was refused", refused = true, presentation = AiReplyError.http(401)),
            ImageApi.parse(401, """{"error":{"message":"Incorrect API key provided: sk-abc."}}"""))
        assertEquals(ImageReply.Failed("Not done: Your request was rejected by the safety system", presentation = AiReplyError.http(400)),
            ImageApi.parse(400, """{"error":{"message":"Your request was rejected by the safety system. More text here."}}"""))
        assertEquals(ImageReply.Failed("Too many requests or no credit left", presentation = AiReplyError.http(429)),
            ImageApi.parse(429, ""))
        assertEquals(ImageReply.Failed("The AI service had a problem (502). Try again", presentation = AiReplyError.http(502)),
            ImageApi.parse(502, "Bad gateway"))
    }

    @Test
    fun sniffsCommonImageTypes() {
        assertEquals("image/png", ImageApi.sniffMime(png))
        assertEquals("image/jpeg", ImageApi.sniffMime(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0)))
        assertEquals("image/webp", ImageApi.sniffMime("RIFF\u0000\u0000\u0000\u0000WEBPVP8 ".toByteArray(Charsets.ISO_8859_1)))
        assertEquals("image/gif", ImageApi.sniffMime("GIF89a".toByteArray()))
        assertNull(ImageApi.sniffMime(byteArrayOf(1, 2)))
    }

    @Test
    fun jobNeedsAKeyForOpenAi() {
        val on = Settings(aiKeyboard = true)
        assertEquals(AiSetupProblem.ADD_KEY, imageJob(on, "cat", { _, _ -> Credential(null) }, false).problem)
        val job = imageJob(on, "  cat  ", { _, _ -> Credential("sk-test") }, false).job!!
        assertEquals("cat", job.prompt)
        assertEquals("sk-test", job.token)
        assertEquals("https://api.openai.com/v1/images/generations", job.endpoint)
        assertEquals(ImageModel.FLARE.id, job.model)
        assertEquals(AiSetupProblem.DESCRIBE, imageJob(on, " ", { _, _ -> Credential("sk-test") }, false).problem)
    }

    @Test
    fun ownServerTokenIsOptional() {
        val s = Settings(aiKeyboard = true, aiService = AiService.OWN_SERVER, aiServerUrl = "https://img.example")
        val job = imageJob(s, "cat", { _, _ -> Credential(null) }, false).job!!
        assertNull(job.token)
        assertNull(job.model)
        assertTrue(!JSONObject(ImageApi.requestBody("x", null, null)).has("model"))
        assertEquals("flux", imageJob(s.copy(imageServerModel = " flux "), "cat", { _, _ -> Credential(null) }, false).job!!.model)
        assertEquals("https://img.example/v1/images/generations", job.endpoint)
        assertEquals(AiSetupProblem.CHECK_ADDRESS,
            imageJob(s.copy(aiServerUrl = "http://img.example"), "cat", { _, _ -> Credential(null) }, false).problem)
    }
}
