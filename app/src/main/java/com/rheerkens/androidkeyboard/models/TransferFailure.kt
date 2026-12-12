package com.rheerkens.androidkeyboard.models

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.rheerkens.androidkeyboard.R
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** Expected failure categories shared by model and language-pack downloads. */
sealed interface TransferFailure {
    enum class Kind : TransferFailure { UNKNOWN, CONNECTION, TIMEOUT, FILE, SAVE, MEMORY }
    data class Remote(val status: Int) : TransferFailure
    data class Storage(val requiredMb: Long) : TransferFailure

    companion object {
        fun from(error: Exception): TransferFailure = when (error) {
            is TransferException -> error.failure
            is ConnectException, is UnknownHostException -> Kind.CONNECTION
            is SocketTimeoutException -> Kind.TIMEOUT
            else -> Kind.UNKNOWN
        }
    }
}

internal class TransferException(val failure: TransferFailure, diagnostic: String, cause: Throwable? = null) : IOException(diagnostic, cause)

@Composable
internal fun TransferFailure.label(): String = when (this) {
    is TransferFailure.Remote -> stringResource(R.string.transfer_remote, status)
    is TransferFailure.Storage -> stringResource(R.string.transfer_storage, requiredMb)
    TransferFailure.Kind.UNKNOWN -> stringResource(R.string.transfer_unknown)
    TransferFailure.Kind.CONNECTION -> stringResource(R.string.transfer_connection)
    TransferFailure.Kind.TIMEOUT -> stringResource(R.string.transfer_timeout)
    TransferFailure.Kind.FILE -> stringResource(R.string.transfer_file)
    TransferFailure.Kind.SAVE -> stringResource(R.string.transfer_save)
    TransferFailure.Kind.MEMORY -> stringResource(R.string.transfer_memory)
}
