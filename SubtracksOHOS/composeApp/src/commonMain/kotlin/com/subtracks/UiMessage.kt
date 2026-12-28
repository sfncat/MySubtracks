package com.subtracks

/**
 * Platform-neutral user message key. HarmonyOS resource strings can be bound by key
 * in the ohosMain UI layer; Android keeps its R.string mapping in androidMain.
 */
sealed interface UiMessage {
    val key: String
    val args: List<Any>

    data class Plain(
        override val key: String,
        override val args: List<Any> = emptyList(),
    ) : UiMessage

    data object HttpError : UiMessage {
        override val key = "error_http"
        override val args: List<Any> = emptyList()
    }

    data object ServerUnexpected : UiMessage {
        override val key = "error_server_unexpected"
        override val args: List<Any> = emptyList()
    }

    data object ServerUnknown : UiMessage {
        override val key = "error_server_unknown"
        override val args: List<Any> = emptyList()
    }

    data object ServerMalformed : UiMessage {
        override val key = "error_server_malformed"
        override val args: List<Any> = emptyList()
    }

    data object ServerTruncated : UiMessage {
        override val key = "error_server_truncated"
        override val args: List<Any> = emptyList()
    }

    data class LibraryTooLarge(
        val rows: Long,
    ) : UiMessage {
        override val key = "error_library_too_large"
        override val args: List<Any> = listOf(rows)
    }
}

class UiException(
    val uiMessage: UiMessage,
    message: String = "",
) : Exception(message)
