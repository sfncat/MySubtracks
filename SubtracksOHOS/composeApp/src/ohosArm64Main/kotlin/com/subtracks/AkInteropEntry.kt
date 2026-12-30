@file:OptIn(
    kotlinx.cinterop.ExperimentalForeignApi::class,
    kotlin.experimental.ExperimentalNativeApi::class,
)

package com.subtracks

import androidx.compose.ui.window.ComposeArkUIViewController
import com.subtracks.ui.App
import kotlinx.coroutines.initMainHandler
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.toKString
import org.cpf.kotlin.akinterop.OhosFFIContext
import org.cpf.kotlin.akinterop.defineFunctionToExport
import org.cpf.kotlin.akinterop.generated.registerKNExports
import platform.ArkTS.ArkTS_Napi_NativeModule.napi_callback_info
import platform.ArkTS.ArkTS_Napi_NativeModule.napi_env
import platform.ArkTS.ArkTS_Napi_NativeModule.napi_value

private fun mainArkUIViewControllerCallback(
    env: napi_env?,
    info: napi_callback_info?,
): napi_value? {
    val theEnv = env ?: return null
    return ComposeArkUIViewController(theEnv) {
        App(MainArkUIViewController.appContainer())
    }
}

/**
 * AKInterop registration entry. libentry.so dlopen()s libkn.so and dlsym()s this C symbol,
 * then forwards (napi_env, exports, bundleName, moduleName) so KSP-generated @KNExport*
 * bindings (including installOhosPlatformServices) are attached to ArkTS's exports object.
 */
@CName("org_cpf_kotlin_akinterop_register")
fun registerAkInterop(
    env: napi_env,
    exports: napi_value,
    bundleName: CPointer<ByteVar>,
    moduleName: CPointer<ByteVar>,
) {
    initMainHandler(env)
    OhosFFIContext.init(env, exports, bundleName.toKString(), moduleName.toKString())
    registerKNExports(env, exports)
    defineFunctionToExport(env, exports, "MainArkUIViewController", staticCFunction(::mainArkUIViewControllerCallback))
}
