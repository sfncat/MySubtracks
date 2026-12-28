package com.subtracks

import com.subtracks.di.AppContainer

/**
 * HarmonyOS UI host entry. Once the CPF-KMP-CMP toolchain is installed:
 *  - annotate the exported factory with @CName (AKInterop) or the CMP export annotation,
 *  - build libkn.so + libkn_api.h into harmonyApp/entry/libs/arm64-v8a and cpp/include,
 *  - instantiate the generated controller from harmonyApp/entry/src/main/ets/pages/Index.ets.
 *
 * Keep the AppContainer as the single composition root so ArkTS and Compose share one instance.
 */
object MainArkUIViewController {
    private val container: AppContainer by lazy { AppContainer() }

    fun appContainer(): AppContainer = container
}
