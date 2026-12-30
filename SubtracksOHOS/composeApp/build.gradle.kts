import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.akinterop)
}

// AKInterop publishes the N-API .d.ts declarations and libkn.so into the DevEco entry module.
ffi {
    dtsOutput.set(rootProject.projectDir.resolve("harmonyApp/entry/src/main/cpp/types/libentry/ffi_export.d.ts"))
    debugSoOutputDir.set(rootProject.projectDir.resolve("harmonyApp/entry/libs/arm64-v8a"))
    releaseSoOutputDir.set(rootProject.projectDir.resolve("harmonyApp/entry/libs/arm64-v8a"))
}

android {
    namespace = "com.subtracks.ohos"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
    defaultConfig {
        minSdk = libs.versions.android.minSdk.get().toInt()
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "com.subtracks.resources"
}

val copyOhosComposeResources = tasks.register<Copy>("copyOhosComposeResources") {
    dependsOn("prepareComposeResourcesTaskForCommonMain", "prepareComposeResourcesTaskForOhosArm64Main", "prepareComposeResourcesTaskForOhosMain")
    val prepared = layout.buildDirectory.dir("generated/compose/resourceGenerator/preparedResources")
    from(prepared) {
        include("*/composeResources/**")
        eachFile {
            relativePath = org.gradle.api.file.RelativePath(true, *relativePath.segments.drop(2).toTypedArray())
        }
    }
    into(rootProject.file("harmonyApp/entry/src/main/resources/rawfile/composeResources/com.subtracks.resources"))
}

tasks.matching { it.name == "copyFfiSoDebug" || it.name == "copyFfiSoEts" }.configureEach {
    dependsOn(copyOhosComposeResources)
}

kotlin {
    androidTarget {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    // Fork-only target provided by CPF-KMP-CMP. ohosArm64() -> libkn.so for real devices;
    // enable ohosX64() as well when targeting the HarmonyOS emulator.
    ohosArm64 {
        binaries.sharedLib {
            baseName = "kn"
            // Exports the C API header (libkn_api.h) consumed by harmonyApp/entry/src/main/cpp.
            export(libs.compose.multiplatform.export)
            linkerOpts("-lz")
            val rendererBackend = rootProject.findProperty("rendererBackend")?.toString() ?: "fusion-renderer"
            if (rendererBackend == "fusion-renderer") {
                linkerOpts(
                    "-lnative_drawing",
                    "-licu",
                    "-limage_source",
                    "-lpixelmap",
                    "-lpixelmap_ndk.z",
                    "-lnative_window",
                    "-lace_napi.z",
                    "-lhilog_ndk.z",
                    "-lhitrace_ndk.z",
                    "-luv",
                    "-lunwind",
                )
            }
            linkerOpts(
                "-L${rootProject.projectDir}/harmonyApp/entry/oh_modules/@cpf-kmp-cmp/compose/libs/arm64-v8a",
                "-lskikobridge",
            )
        }
        compilations.forEach {
            it.compileTaskProvider.configure {
                compilerOptions {
                    optIn.addAll(
                        "kotlinx.cinterop.ExperimentalForeignApi",
                        "kotlin.experimental.ExperimentalNativeApi",
                        "kotlin.concurrent.atomics.ExperimentalAtomicApi",
                    )
                }
            }
        }
    }

    sourceSets {
        val ohosMain by creating {
            dependsOn(commonMain.get())
        }
        ohosArm64Main.get().apply {
            dependsOn(ohosMain)
            dependencies {
                api(libs.compose.multiplatform.export)
            }
        }
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(compose.components.resources)
            implementation(libs.compose.ui.backhandler)
            implementation(libs.kotlinx.coroutines.core)
        }
        androidMain.dependencies {
            implementation("androidx.core:core-ktx:1.15.0")
            implementation("androidx.activity:activity-compose:1.10.1")
        }
    }
}
