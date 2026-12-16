plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.ren.biqiye"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.ren.biqiye"
        minSdk = 26
        targetSdk = 36
        // 版本号规则 v大.功能.bug.UI → versionCode = 大×1000 + 功能×100 + bug×10 + UI
        // v0.1.1.2 用的是旧式 大×100+功能×10+bug×10+UI=22；0.2 若沿用会算成 20 比 22 小，装不上覆盖，
        // 所以从 v0.2.0.0 起改用 大×1000+功能×100+bug×10+UI（200）。
        versionCode = 0 * 1000 + 4 * 100 + 2 * 10 + 5
        versionName = "v0.4.2.5"
    }

    signingConfigs {
        create("shared") {
            storeFile = file("../debug.keystore")
            storePassword = "android"
            keyAlias = "debug"
            keyPassword = "android"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("shared")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("shared")
        }
    }

    // 蒙古文映射表的字体文件不压缩（字体本身已压缩，二次压缩无收益）
    androidResources {
        noCompress += listOf("ttf")
    }
}

/**
 * 硬约束：verified: false 的映射项不允许出现在 Release 包里。
 * 本任务在 Release 构建前校验 translit.json，存在未验证项或空 codepoints 就直接拦住构建。
 */
val checkMappingTable = tasks.register("checkMappingTable") {
    val tableFile = file("src/main/assets/translit.json")
    inputs.file(tableFile)
    doLast {
        val text = tableFile.readText()
        val entryRegex = Regex("\\{[^{}]*\\}")
        val bad = mutableListOf<String>()
        entryRegex.findAll(text).forEach { m ->
            val obj = m.value
            val latin = Regex("\"latin\"\\s*:\\s*\"([^\"]*)\"").find(obj)?.groupValues?.get(1) ?: "?"
            val verified = Regex("\"verified\"\\s*:\\s*(true|false)").find(obj)?.groupValues?.get(1) ?: "false"
            val codes = Regex("\"codepoints\"\\s*:\\s*\\[([^\\]]*)\\]").find(obj)?.groupValues?.get(1)?.trim() ?: ""
            if (verified != "true" || codes.isEmpty()) bad += "$latin(verified=$verified, codepoints=${if (codes.isEmpty()) "空" else "有"})"
        }
        if (bad.isNotEmpty()) {
            throw GradleException(
                "Release 构建被拦截：translit.json 仍有未验证或 codepoints 为空的映射项 → ${bad.joinToString("、")}\n" +
                    "请先补全并核实映射（verified: true）后再出 Release 包。"
            )
        }
    }
}

tasks.configureEach {
    if (name == "preReleaseBuild" || name == "assembleRelease" || name == "bundleRelease") {
        dependsOn(checkMappingTable)
    }
}

dependencies {
}
