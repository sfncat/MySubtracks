#include "napi/native_api.h"
#include <dlfcn.h>

// AKInterop bridge: libentry.so is the NAPI module imported by ArkTS; it dlopen()s
// libkn.so (Kotlin/Native) and forwards napi_env/exports to the @CName registration entry.
typedef void (*RegisterKnSymbolsFuncPtr)(napi_env, napi_value, const char *, const char *);
typedef void (*ComposeArkUIInitFuncPtr)(napi_env, napi_value);

#ifndef KN_LIB_NAME
#define KN_LIB_NAME "libkn.so"
#endif

static RegisterKnSymbolsFuncPtr g_register = nullptr;
static ComposeArkUIInitFuncPtr g_arkui_init = nullptr;
static const char *BUNDLE_NAME = "com.subtracks.ohos";
static const char *MODULE_NAME = "entry";

static void append_kotlin_exports(napi_env env, napi_value exports) {
  if (g_register == nullptr) {
    void *handle = dlopen(KN_LIB_NAME, RTLD_LAZY);
    if (handle == nullptr) {
      return;
    }
    g_register = reinterpret_cast<RegisterKnSymbolsFuncPtr>(
        dlsym(handle, "org_cpf_kotlin_akinterop_register"));
    g_arkui_init = reinterpret_cast<ComposeArkUIInitFuncPtr>(
        dlsym(handle, "androidx_compose_ui_arkui_init"));
  }
  if (g_register != nullptr) {
    g_register(env, exports, BUNDLE_NAME, MODULE_NAME);
  }
  if (g_arkui_init != nullptr) {
    g_arkui_init(env, exports);
  }
}

EXTERN_C_START
static napi_value Init(napi_env env, napi_value exports) {
  append_kotlin_exports(env, exports);
  return exports;
}
EXTERN_C_END

static napi_module entryModule = {
    .nm_version = 1,
    .nm_flags = 0,
    .nm_filename = nullptr,
    .nm_register_func = Init,
    .nm_modname = "entry",
    .nm_priv = ((void *)0),
    .reserved = {0},
};

extern "C" __attribute__((constructor)) void RegisterEntryModule(void) {
  napi_module_register(&entryModule);
}
