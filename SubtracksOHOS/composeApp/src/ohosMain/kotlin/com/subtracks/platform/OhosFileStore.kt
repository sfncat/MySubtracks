package com.subtracks.platform

import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/** HarmonyOS sandbox file writer backed by @kit.CoreFileKit through the AKInterop bridge. */
class OhosFileStore : LocalFileStore {
    override suspend fun write(
        relativePath: String,
        bytes: ByteArray,
    ): String =
        suspendCancellableCoroutine { cont ->
            val sink =
                object : OhosFileSink {
                    override fun onResult(path: String?, error: String?) {
                        if (!cont.isActive) return
                        if (error != null) {
                            cont.resumeWithException(IllegalStateException("File write failed: $error"))
                        } else if (path.isNullOrEmpty()) {
                            cont.resumeWithException(IllegalStateException("File write returned no path"))
                        } else {
                            cont.resume(path)
                        }
                    }
                }
            val encoded = Base64Codec.encode(bytes)
            try {
                platformServices().fileWriteBase64(relativePath, encoded, sink)
            } catch (failure: Throwable) {
                if (cont.isActive) cont.resumeWithException(failure)
            }
        }

    override suspend fun delete(relativePath: String) {
        suspendCancellableCoroutine { cont ->
            val sink =
                object : OhosFileSink {
                    override fun onResult(path: String?, error: String?) {
                        if (!cont.isActive) return
                        if (error != null) {
                            cont.resumeWithException(IllegalStateException("File delete failed: $error"))
                        } else {
                            cont.resume(Unit)
                        }
                    }
                }
            try {
                platformServices().fileDelete(relativePath, sink)
            } catch (failure: Throwable) {
                if (cont.isActive) cont.resumeWithException(failure)
            }
        }
    }
}
