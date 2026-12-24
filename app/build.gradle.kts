import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

plugins {
    alias(libs.plugins.android.application)
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.compose")
    alias(libs.plugins.compose.compiler)
}

val appVersionName: String = providers.gradleProperty("appVersion").orNull
    ?.takeIf { it.isNotBlank() }
    ?: ZonedDateTime.now(ZoneId.of("Asia/Taipei"))
        .format(DateTimeFormatter.ofPattern("'1.2.'yyMMdd.HHmm"))

val appVersionOutputDir = layout.buildDirectory.dir("generated/source/appVersion/commonMain/kotlin")

val generateAppVersionInfo = tasks.register("generateAppVersionInfo") {
    inputs.property("appVersionName", appVersionName)
    outputs.dir(appVersionOutputDir)
    doLast {
        val outputFile = appVersionOutputDir.get().asFile
            .resolve("com/tendchen/stockpricepred/AppVersionInfo.kt")
        outputFile.parentFile.mkdirs()
        outputFile.writeText(
            """
            package com.tendchen.stockpricepred

            object AppVersionInfo {
                const val VERSION_NAME: String = "$appVersionName"
                const val DISPLAY_VERSION: String = "v$appVersionName"
            }
            """.trimIndent() + "\n"
        )
    }
}

kotlin {
    jvmToolchain(17)

    androidTarget {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    js {
        outputModuleName = "StockPricePred"
        browser {
            commonWebpackConfig {
                outputFileName = "StockPricePred.js"
            }
        }
        binaries.executable()
    }

    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName = "StockPricePred"
        browser {
            commonWebpackConfig {
                outputFileName = "StockPricePred.js"
            }
        }
        binaries.executable()
    }

    sourceSets {
        val commonMain = getByName("commonMain") {
            kotlin.srcDir(generateAppVersionInfo)
            dependencies {
                implementation(compose.runtime)
                implementation(compose.foundation)
                implementation(compose.material3)
                implementation(libs.compose.material.icons.core)
                implementation(compose.ui)
                implementation(compose.components.resources)

                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.ktor.client.core)
                implementation(libs.ktor.client.content.negotiation)
                implementation(libs.ktor.serialization.kotlinx.json)
            }
        }
        getByName("androidMain") {
            dependencies {
                implementation(compose.components.uiToolingPreview)
                implementation(libs.androidx.activity.compose)
                implementation(libs.androidx.appcompat)
                implementation(libs.androidx.core.ktx)
                implementation(libs.androidx.lifecycle.runtime.ktx)
                implementation(libs.androidx.lifecycle.viewmodel.compose)
                implementation(libs.material)
                implementation(libs.ktor.client.okhttp)
                implementation(libs.androidx.work.runtime.ktx)
            }
        }
        val webMain = create("webMain") {
            dependsOn(commonMain)
            dependencies {
                implementation(compose.ui)
                implementation(compose.foundation)
                implementation(compose.material3)
                implementation(compose.runtime)
                implementation(libs.ktor.client.js)
            }
        }
        getByName("jsMain") {
            dependsOn(webMain)
        }
        getByName("wasmJsMain") {
            dependsOn(webMain)
        }
    }
}

android {
    namespace = "com.tendchen.stockpricepred"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.tendchen.stockpricepred"
        minSdk = 24
        targetSdk = 34
        versionCode = 2
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    testImplementation(libs.junit)
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}

tasks.matching { it.name == "composeCompatibilityBrowserDistribution" }.configureEach {
    inputs.property("appVersionName", appVersionName)
    doLast {
        val distDir = layout.buildDirectory
            .dir("dist/composeWebCompatibility/productionExecutable")
            .get().asFile
        val indexFile = distDir.resolve("index.html")
        if (indexFile.exists()) {
            val updatedIndex = indexFile.readText(Charsets.UTF_8)
                .replace(
                    Regex("""src="StockPricePred\.js(\?v=[^"]*)?""""),
                    """src="StockPricePred.js?v=$appVersionName""""
                )
                .replace("__APP_VERSION__", "v$appVersionName")
            indexFile.writeText(updatedIndex, Charsets.UTF_8)
        }
        val loaderFile = distDir.resolve("StockPricePred.js")
        if (loaderFile.exists()) {
            val updatedLoader = loaderFile.readText(Charsets.UTF_8)
                .replace(
                    Regex(""""originWasmStockPricePred\.js(\?v=[^"]*)?""""),
                    """"originWasmStockPricePred.js?v=$appVersionName""""
                )
                .replace(
                    Regex(""""originJsStockPricePred\.js(\?v=[^"]*)?""""),
                    """"originJsStockPricePred.js?v=$appVersionName""""
                )
            loaderFile.writeText(updatedLoader, Charsets.UTF_8)
        }
    }
}
