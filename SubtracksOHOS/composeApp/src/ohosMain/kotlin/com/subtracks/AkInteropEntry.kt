@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlin.experimental.ExperimentalNativeApi::class)

package com.subtracks

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.toKString
import org.cpf.kotlin.akinterop.generated.registerKNExports
import org.cpf.kotlin.akinterop.runtime.OhosFFIContext
import org.cpf.kotlin.akinterop.runtime.initMainHandler
import platform.ArkTS.ArkTS_Napi_NativeModule.napi_env
import platform.ArkTS.ArkTS_Napi_NativeModule.napi_value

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
}
