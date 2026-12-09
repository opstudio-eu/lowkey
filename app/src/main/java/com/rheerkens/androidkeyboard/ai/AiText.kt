package com.rheerkens.androidkeyboard.ai

import android.content.res.Resources
import androidx.annotation.StringRes
import com.rheerkens.androidkeyboard.R

enum class AiSetupProblem(@StringRes val resource: Int) {
    DESCRIBE(R.string.ai_ui_describe_first),
    TYPE_WORDS(R.string.ai_ui_word_first),
    NO_PICTURE(R.string.ai_add_to_read),
    NO_SOURCE(R.string.ai_field_empty),
    TOO_LONG(R.string.ai_rewrite_too_long),
    ADD_ADDRESS(R.string.ai_ui_setup_server_info),
    CHECK_ADDRESS(R.string.ai_ui_setup_server_check),
    ADD_KEY(R.string.ai_ui_setup_key_info),
    CHECK_TOKEN(R.string.experimental_check_token),
    CREDENTIAL_UNAVAILABLE(R.string.ai_ui_credential_unavailable),
    SETTINGS_CHANGED(R.string.ai_ui_settings_changed),
}

enum class AiAddressProblem(@StringRes val resource: Int) {
    EMPTY(R.string.ai_ui_setup_server_info),
    MALFORMED(R.string.ai_ui_address_full),
    INCOMPLETE(R.string.ai_ui_address_full),
    HAS_SECRETS(R.string.ai_ui_address_secrets),
    BAD_PORT(R.string.ai_ui_address_port),
    NOT_HTTPS(R.string.ai_ui_address_https),
}

/** Present a local action-oriented error. A server may return raw text in any language. */
data class AiReplyError(@StringRes val resource: Int = R.string.ai_ui_request_connect, val httpStatus: Int? = null) {
    fun localized(resources: Resources): String = when (resource) {
        R.string.ai_ui_request_server -> resources.getString(R.string.ai_ui_request_server, checkNotNull(httpStatus))
        R.string.ai_ui_request_other -> resources.getString(R.string.ai_ui_request_other, checkNotNull(httpStatus))
        else -> resources.getString(resource)
    }

    companion object {
        fun http(status: Int) = when (status) {
            400 -> AiReplyError(R.string.ai_ui_request_bad)
            401 -> AiReplyError(R.string.ai_ui_request_refused)
            403 -> AiReplyError(R.string.ai_ui_request_forbidden)
            404 -> AiReplyError(R.string.ai_ui_request_missing)
            429 -> AiReplyError(R.string.ai_ui_request_limit)
            in 500..599 -> AiReplyError(R.string.ai_ui_request_server, status)
            else -> AiReplyError(R.string.ai_ui_request_other, status)
        }
    }
}

internal val AiSetup.actionResource get() = when (this) {
    AiSetup.NO_KEY -> R.string.ai_ui_setup_add_key
    AiSetup.NO_SERVER -> R.string.ai_ui_setup_add_server
    AiSetup.BAD_SERVER -> R.string.ai_ui_setup_fix_server
    AiSetup.BAD_KEY -> R.string.ai_ui_setup_fix_key
    AiSetup.BAD_TOKEN, AiSetup.REVIEW_TOKEN -> R.string.ai_ui_setup_fix_token
}

internal val AiSetup.chipResource get() = when (this) {
    AiSetup.NO_KEY -> R.string.ai_ui_setup_key_needed
    AiSetup.NO_SERVER -> R.string.ai_ui_setup_address_needed
    AiSetup.BAD_SERVER -> R.string.ai_ui_setup_bad_address
    AiSetup.BAD_KEY -> R.string.ai_ui_setup_key_refused
    AiSetup.BAD_TOKEN -> R.string.ai_ui_setup_token_refused
    AiSetup.REVIEW_TOKEN -> R.string.ai_ui_review_token
}

internal val AiSetup.rowResource get() = when (this) {
    AiSetup.NO_KEY, AiSetup.BAD_KEY -> R.string.experimental_key_title
    AiSetup.NO_SERVER, AiSetup.BAD_SERVER -> R.string.ai_ui_server
    AiSetup.BAD_TOKEN, AiSetup.REVIEW_TOKEN -> R.string.experimental_token
}

internal val AiSetup.valueResource get() = when (this) {
    AiSetup.NO_KEY -> R.string.experimental_not_set
    AiSetup.NO_SERVER -> R.string.ai_ui_setup_address_missing
    AiSetup.BAD_SERVER -> R.string.ai_ui_setup_address_wrong
    AiSetup.BAD_KEY, AiSetup.BAD_TOKEN -> R.string.ai_ui_setup_refused
    AiSetup.REVIEW_TOKEN -> R.string.ai_ui_review_token
}

internal val ImageModel.speedResource get() =
    if (this == ImageModel.FLARE) R.string.experimental_images_quick else R.string.experimental_images_detailed

internal val ImageQuality.labelResource get() = when (this) {
    ImageQuality.LOW -> R.string.experimental_quality_fast
    ImageQuality.MEDIUM -> R.string.experimental_quality_balanced
    ImageQuality.HIGH -> R.string.experimental_quality_best
}
