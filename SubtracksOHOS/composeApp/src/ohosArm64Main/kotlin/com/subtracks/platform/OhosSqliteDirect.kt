@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.subtracks.platform

import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import org.cpf.kotlin.akinterop.generated.FFIProxy_OhosPlatformServices
import org.cpf.kotlin.akinterop.generated.toArkInterface
import org.cpf.kotlin.akinterop.napi.call
import org.cpf.kotlin.akinterop.types.tsfnRegister
import platform.ArkTS.ArkTS_Napi_NativeModule.napi_create_string_utf8
import platform.ArkTS.ArkTS_Napi_NativeModule.napi_env
import platform.ArkTS.ArkTS_Napi_NativeModule.napi_value
import platform.ArkTS.ArkTS_Napi_NativeModule.napi_valueVar

private fun createUtf8NapiString(env: napi_env, value: String): napi_value =
    memScoped {
        val result = alloc<napi_valueVar>()
        napi_create_string_utf8(env, value, value.encodeToByteArray().size.toULong(), result.ptr)
        result.value ?: error("napi_create_string_utf8 failed")
    }

internal fun execSqliteBatch(
    services: OhosPlatformServices,
    statementsJson: String,
    sink: OhosSqliteSink,
) {
    val proxy = services as? FFIProxy_OhosPlatformServices
    if (proxy == null) {
        services.sqliteExecBatch(statementsJson, sink)
        return
    }
    val jsObject = proxy.jsObject
    tsfnRegister.callSyncSafe<Unit>(jsObject.tid) {
        val env = jsObject.env
        val jsObj = jsObject.napiValue
        jsObj.call(
            env,
            "sqliteExecBatch",
            arrayOf(createUtf8NapiString(env, statementsJson), sink.toArkInterface(env)),
        )
        Unit
    }
}
