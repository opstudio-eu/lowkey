package com.rheerkens.androidkeyboard.ai

import com.rheerkens.androidkeyboard.settings.Settings
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64

/** Read text (pictures to text) and Rewrite (the field's text, changed as asked), on `chat/completions`. */
class TextActionsTest {
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3)
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 9, 9)
    private val on = Settings(aiKeyboard = true)
    private val own = Settings(aiKeyboard = true, aiService = AiService.OWN_SERVER, aiServerUrl = "https://ai.example")

    private fun answer(content: String) = JSONObject()
        .put("choices", org.json.JSONArray().put(JSONObject().put("message", JSONObject().put("content", content))))
        .toString()

    @Test
    fun readSendsThePicturesAsDataUrlsWithTheInstruction() {
        val request = TextRequest.Read("  just the code ", listOf(InputImage(png, "image/png"), InputImage(jpeg, "image/jpeg")))
        val job = textJob(on, request, { "sk-test" }, false).job!!
        assertEquals("https://api.openai.com/v1/chat/completions", job.endpoint)
        assertEquals(PromptApi.OPENAI_MODEL, job.model)
        val body = JSONObject(TextApi.requestBody(job.request, job.model, job.openAi))
        assertEquals("none", body.getString("reasoning_effort"))
        assertTrue(body.getInt("max_completion_tokens") >= 2000)
        val messages = body.getJSONArray("messages")
        assertTrue(messages.getJSONObject(0).getString("content").contains(TextApi.NO_TEXT))
        val parts = messages.getJSONObject(1).getJSONArray("content")
        assertEquals(3, parts.length())
        assertEquals("just the code", parts.getJSONObject(0).getString("text"))
        assertEquals("data:image/png;base64," + Base64.getEncoder().encodeToString(png),
            parts.getJSONObject(1).getJSONObject("image_url").getString("url"))
        assertEquals("image_url", parts.getJSONObject(2).getString("type"))
        assertTrue(parts.getJSONObject(2).getJSONObject("image_url").getString("url").startsWith("data:image/jpeg;base64,"))
    }

    @Test
    fun readWithoutAnInstructionAsksForAllTheText() {
        val body = JSONObject(TextApi.requestBody(TextRequest.Read(" ", listOf(InputImage(png, "image/png"))), null, openAi = false))
        assertFalse(body.has("model"))
        assertFalse(body.has("reasoning_effort"))
        val parts = body.getJSONArray("messages").getJSONObject(1).getJSONArray("content")
        assertEquals("All the text in this picture.", parts.getJSONObject(0).getString("text"))
        val many = List(ImageApi.MAX_INPUT_IMAGES + 2) { InputImage(png, "image/png") }
        val capped = JSONObject(TextApi.requestBody(TextRequest.Read("", many), null, openAi = false))
        assertEquals(ImageApi.MAX_INPUT_IMAGES + 1, capped.getJSONArray("messages").getJSONObject(1).getJSONArray("content").length())
    }

    @Test
    fun rewriteSendsTheTextAndTheInstruction() {
        val job = textJob(own.copy(promptServerModel = " llama "), TextRequest.Rewrite("more formal", "hey can u send it"), { null }, false).job!!
        assertEquals("https://ai.example/v1/chat/completions", job.endpoint)
        assertEquals("llama", job.model)
        val body = JSONObject(TextApi.requestBody(job.request, job.model, job.openAi))
        assertFalse(body.has("reasoning_effort"))
        val user = body.getJSONArray("messages").getJSONObject(1).getString("content")
        assertEquals("Instruction: more formal\n\nText:\nhey can u send it", user)
        val none = JSONObject(TextApi.requestBody(TextRequest.Rewrite("", "x"), null, true))
        assertTrue(none.getJSONArray("messages").getJSONObject(1).getString("content").startsWith("Instruction: none\n"))
    }

    @Test
    fun textJobSaysWhatIsMissing() {
        assertEquals("Add a picture first", textJob(on, TextRequest.Read("x", emptyList()), { "sk" }, false).problem)
        assertEquals("Type some text in the app first", textJob(on, TextRequest.Rewrite("x", "  "), { "sk" }, false).problem)
        assertEquals("Too long to rewrite. Select a part first",
            textJob(on, TextRequest.Rewrite("", "w".repeat(TextApi.MAX_REWRITE_CHARS + 1)), { "sk" }, false).problem)
        assertEquals("Add your OpenAI API key in Settings › Experimental",
            textJob(on, TextRequest.Rewrite("", "hello"), { null }, false).problem)
        assertNull(textJob(own, TextRequest.Rewrite("", "hello"), { null }, false).job!!.token)
    }

    @Test
    fun readsTheAnswerKeepingLineBreaks() {
        assertEquals(TextReply.Text("fun main() {\n    println(1)\n}"),
            TextApi.parse(200, answer("```kotlin\nfun main() {\n    println(1)\n}\n```")))
        assertEquals(TextReply.Text("Line one\nLine two"), TextApi.parse(200, answer("\n Line one\r\nLine two \n")))
        assertEquals(TextReply.Text("4821 7730"),
            TextApi.parse(200, """{"choices":[{"message":{"content":[{"type":"text","text":"4821 "},{"type":"text","text":"7730"}]}}]}"""))
        assertEquals(TextReply.Failed("No such text in the picture"), TextApi.parse(200, answer(" NO_TEXT ")))
        assertEquals(TextReply.Failed("The AI service sent no text"), TextApi.parse(200, answer("  ")))
        assertEquals(TextReply.Failed("The API key or token was refused", refused = true), TextApi.parse(401, "{}"))
        assertEquals(TextReply.Failed("Not done: Invalid image"), TextApi.parse(400, """{"error":{"message":"Invalid image. Try another"}}"""))
    }

    @Test
    fun quotationMarksAroundTheAnswerGoUnlessTheTextHadThem() {
        assertEquals("Could you send it, please?", TextApi.clean("\"Could you send it, please?\""))
        assertEquals("Could you send it?", TextApi.clean("“Could you send it?”", original = "can u send it"))
        assertEquals("\"Hi,\" she said", TextApi.clean("\"Hi,\" she said", original = "\"hi\" she said"))
        assertEquals("\"Quoted\"", TextApi.clean("\"Quoted\"", original = "\"quoted\""))
        // Several quotations aren't one pair around the answer.
        assertEquals("\"A\" and \"B\"", TextApi.clean("\"A\" and \"B\""))
        assertEquals(TextApi.MAX_REPLY_CHARS, TextApi.clean("w".repeat(TextApi.MAX_REPLY_CHARS + 10)).length)
    }

    @Test
    fun fieldTextRewritesTheSelectionOrAllOfIt() {
        val all = FieldText("Hello wor", "", "ld!")
        assertFalse(all.hasSelection)
        assertEquals("Hello world!", all.source)
        assertEquals(0 to 12, all.start to all.end)
        val part = FieldText("Hi. ", "pls send", " Bye")
        assertEquals("pls send", part.source)
        assertEquals("Hi. pls send Bye", part.full)
        assertEquals(4 to 12, part.start to part.end)
        assertEquals(FieldText("a", "", "b"), FieldText.of("a", null, "b"))
        assertNull(FieldText.of("x".repeat(FieldText.READ_LIMIT), "", ""))
        assertNull(FieldText.of("", "", "x".repeat(FieldText.READ_LIMIT)))
        assertEquals(FieldText("", "", ""), FieldText.of(null, null, null))
    }

    @Test
    fun readTextGoesInAfterASpaceWhenItWouldTouchAWord() {
        assertEquals(" 4821", insertionText("4821", "Code:"))
        assertEquals("4821", insertionText("4821", "Code: "))
        assertEquals("4821", insertionText("4821", ""))
        assertEquals("\nline", insertionText("\nline", "word"))
    }

    @Test
    fun onlyTheThreeChoicesAreOffered() {
        assertEquals(listOf(AiAction.CREATE_IMAGE, AiAction.READ_TEXT, AiAction.REWRITE), AiAction.CHOICES)
        assertTrue(AiAction.READ_TEXT.text && AiAction.REWRITE.text)
        assertFalse(AiAction.CREATE_IMAGE.text || AiAction.EDIT_IMAGE.text)
        assertEquals(CHAT_PATH, AiAction.READ_TEXT.path)
        // An own server's address given as the chat endpoint is still cut back to its base.
        assertEquals("https://h.example/v1", AiConnection.apiBase(AiService.OWN_SERVER, "https://h.example/v1/chat/completions").url)
    }

    @Test
    fun clientSendsTheRequestAndReadsTheText() {
        val fake = FakeConnection(200, answer("\"Could you send it, please?\""))
        val job = textJob(on, TextRequest.Rewrite("more polite", "send it"), { "sk-test" }, false).job!!
        val reply = AiClient { fake }.text(job)
        assertEquals(TextReply.Text("Could you send it, please?"), reply)
        assertEquals("application/json", fake.headers["Content-Type"])
        assertEquals("Bearer sk-test", fake.headers["Authorization"])
        val sent = JSONObject(fake.sent.toString(Charsets.UTF_8.name()))
        assertTrue(sent.getJSONArray("messages").getJSONObject(1).getString("content").endsWith("Text:\nsend it"))
        val cancelled = AiClient { fake }.apply { cancel() }.text(job)
        assertEquals(TextReply.Failed("Can't reach the AI service"), cancelled)
    }

    /** An HTTP connection that records what is sent and answers [code] with [body]. */
    private class FakeConnection(private val code: Int, private val body: String) : HttpURLConnection(URL("https://fake.example")) {
        val headers = mutableMapOf<String, String>()
        val sent = ByteArrayOutputStream()
        override fun setRequestProperty(key: String, value: String) { headers[key] = value }
        override fun getOutputStream(): OutputStream = sent
        override fun getResponseCode(): Int = code
        override fun getInputStream(): InputStream = ByteArrayInputStream(body.toByteArray())
        override fun getErrorStream(): InputStream = ByteArrayInputStream(body.toByteArray())
        override fun connect() {}
        override fun disconnect() {}
        override fun usingProxy() = false
    }
}
