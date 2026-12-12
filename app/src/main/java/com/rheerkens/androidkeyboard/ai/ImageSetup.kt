package com.rheerkens.androidkeyboard.ai

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.rheerkens.androidkeyboard.BuildConfig
import com.rheerkens.androidkeyboard.settings.Settings
import java.io.IOException

/** A request ready to send, or why it can't be sent yet ([problem], shown on the keyboard). */
data class JobCheck(val job: ImageJob?, val problem: AiSetupProblem?)

/**
 * The request for [prompt] with the current [settings], reading the API key or token through
 * [secret]. With [images], the service changes or combines them ([AiAction.EDIT_IMAGE]). Says what
 * is missing instead when the service isn't set up.
 */
internal fun imageJob(
    settings: Settings, prompt: String, secret: (Secret, String) -> Credential, allowLocalHttp: Boolean,
    images: List<InputImage> = emptyList(),
): JobCheck {
    val text = prompt.trim()
    if (text.isEmpty()) return JobCheck(null, AiSetupProblem.DESCRIBE)
    val connection = aiConnection(settings, secret, allowLocalHttp)
    val action = if (images.isEmpty()) AiAction.CREATE_IMAGE else AiAction.EDIT_IMAGE
    val endpoint = connection.base?.endpoint(action.path) ?: return JobCheck(null, connection.problem)
    val model = if (settings.aiService == AiService.OPENAI) settings.imageModel else settings.imageServerModel.trim()
    return JobCheck(ImageJob(endpoint, connection.token, model.ifEmpty { null }, settings.imageQuality, text,
        images.take(ImageApi.MAX_INPUT_IMAGES)), null)
}

/** Improve's request, or why it can't be sent yet ([problem]). */
data class PromptJobCheck(val job: PromptJob?, val problem: AiSetupProblem?)

/** Improve for [prompt], sent with [imageCount] pictures added: the same connection as Create. */
internal fun promptJob(settings: Settings, prompt: String, secret: (Secret, String) -> Credential, allowLocalHttp: Boolean, imageCount: Int): PromptJobCheck {
    val text = prompt.trim()
    if (text.isEmpty()) return PromptJobCheck(null, AiSetupProblem.TYPE_WORDS)
    val connection = aiConnection(settings, secret, allowLocalHttp)
    val endpoint = connection.base?.endpoint(CHAT_PATH) ?: return PromptJobCheck(null, connection.problem)
    val openAi = settings.aiService == AiService.OPENAI
    val model = if (openAi) PromptApi.OPENAI_MODEL else settings.promptServerModel.trim().ifEmpty { null }
    return PromptJobCheck(PromptJob(endpoint, connection.token, model, openAi, text, imageCount), null)
}

/** Read text's or Rewrite's request, or why it can't be sent yet ([problem]). */
data class TextJobCheck(val job: TextJob?, val problem: AiSetupProblem?)

/** Read text or Rewrite for [request]: the same connection and text model as Improve. */
internal fun textJob(
    settings: Settings, request: TextRequest, secret: (Secret, String) -> Credential, allowLocalHttp: Boolean,
): TextJobCheck {
    when (request) {
        is TextRequest.Read -> if (request.images.isEmpty()) return TextJobCheck(null, AiSetupProblem.NO_PICTURE)
        is TextRequest.Rewrite -> {
            if (request.text.isBlank()) return TextJobCheck(null, AiSetupProblem.NO_SOURCE)
            if (request.text.length > TextApi.MAX_REWRITE_CHARS) return TextJobCheck(null, AiSetupProblem.TOO_LONG)
        }
    }
    val connection = aiConnection(settings, secret, allowLocalHttp)
    val endpoint = connection.base?.endpoint(CHAT_PATH) ?: return TextJobCheck(null, connection.problem)
    val openAi = settings.aiService == AiService.OPENAI
    val model = if (openAi) PromptApi.OPENAI_MODEL else settings.promptServerModel.trim().ifEmpty { null }
    return TextJobCheck(TextJob(endpoint, connection.token, model, openAi, request), null)
}

/** The shared connection for any AI action, or what is missing in Settings ([problem]). */
data class AiConnectionCheck(val base: ApiBase?, val token: String?, val problem: AiSetupProblem?)

/** The API base and key or token from [settings], or what is still missing, for the keyboard to show. */
internal fun aiConnection(settings: Settings, secret: (Secret, String) -> Credential, allowLocalHttp: Boolean): AiConnectionCheck {
    val base = AiConnection.apiBase(settings.aiService, settings.aiServerUrl, allowLocalHttp)
    if (base.url == null) return AiConnectionCheck(null, null,
        if (settings.aiServerUrl.isBlank()) AiSetupProblem.ADD_ADDRESS
        else AiSetupProblem.CHECK_ADDRESS)
    val credential = secret(settings.aiSecret, base.url)
    if (credential.problem != null) return AiConnectionCheck(null, null, credential.problem)
    if (settings.aiService == AiService.OPENAI && credential.value == null) {
        return AiConnectionCheck(null, null, AiSetupProblem.ADD_KEY)
    }
    return AiConnectionCheck(base, credential.value, null)
}

internal val Settings.aiSecret: Secret
    get() = if (aiService == AiService.OPENAI) Secret.OPENAI_API_KEY else Secret.SERVER_TOKEN

/** Recheck after a potentially slow key read, before sending the prompt or pictures. */
internal fun Settings.canSendAiRequest(current: Settings, expectedVersion: Int, state: Map<Secret, SecretState>): Boolean =
    current.aiKeyboard && current.aiService == aiService &&
        (aiService == AiService.OPENAI || aiServerUrl == current.aiServerUrl) &&
        state.getValue(aiSecret).version == expectedVersion

/** Whether this Android version can save to the gallery without a storage permission (Android 10+). */
val gallerySupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

/**
 * Saves a created image to Pictures/Lowkey, where gallery apps show it. Android 10+ only, which
 * needs no permission for the app's own new photos. Call on an IO dispatcher.
 */
fun saveToGallery(context: Context, bytes: ByteArray, mimeType: String, timeMs: Long): Boolean {
    if (!gallerySupported) return false
    val resolver = context.contentResolver
    val ext = mimeType.substringAfter('/').replace("jpeg", "jpg")
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "lowkey-$timeMs.$ext")
        put(MediaStore.Images.Media.MIME_TYPE, mimeType)
        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Lowkey")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val uri = try {
        resolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
    } catch (_: RuntimeException) {
        null
    } ?: return false
    return try {
        resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: throw IOException("No output stream")
        val published = resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        if (published != 1) throw IOException("Not published")
        true
    } catch (_: IOException) {
        runCatching { resolver.delete(uri, null, null) }
        false
    } catch (_: RuntimeException) {
        runCatching { resolver.delete(uri, null, null) }
        false
    }
}

/** Show a different action when an older token has no binding or the server changed. */
internal fun aiSetupOf(s: Settings, state: Map<Secret, SecretState>): AiSetup? {
    val credential = state.getValue(s.aiSecret)
    return when (s.aiService) {
        AiService.OPENAI -> when {
            !credential.saved -> AiSetup.NO_KEY
            credential.refused -> AiSetup.BAD_KEY
            else -> null
        }
        AiService.OWN_SERVER -> {
            val base = AiConnection.apiBase(s.aiService, s.aiServerUrl, BuildConfig.DEBUG).url
            when {
                s.aiServerUrl.isBlank() -> AiSetup.NO_SERVER
                base == null -> AiSetup.BAD_SERVER
                credential.needsReview(base) -> AiSetup.REVIEW_TOKEN
                credential.refused -> AiSetup.BAD_TOKEN
                else -> null
            }
        }
    }
}

/** The own server's host (and port), as the options name it. */
fun serverHostOf(s: Settings): String =
    AiConnection.apiBase(AiService.OWN_SERVER, s.aiServerUrl, BuildConfig.DEBUG).url
        ?.let { runCatching { java.net.URI(it) }.getOrNull() }
        ?.let { uri -> uri.host.orEmpty() + if (uri.port >= 0) ":${uri.port}" else "" }
        .orEmpty()
