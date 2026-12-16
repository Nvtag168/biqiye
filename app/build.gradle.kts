import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val signingPath = providers.environmentVariable("BIQIYE_SIGNING_FILE").orNull
    ?: rootProject.file("signing.local").takeIf { it.isFile }?.readText()?.trim()
val publishKeys = signingPath?.let { path ->
    Properties().apply { rootProject.file(path).inputStream().use { load(it) } }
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
        testInstrumentationRunner = "com.ren.biqiye.Check"
        versionCode = 910
        versionName = "v0.9.1.0"
    }

    if (publishKeys != null) {
        signingConfigs.create("publish") {
            storeFile = rootProject.file(publishKeys.getProperty("storeFile"))
            storePassword = publishKeys.getProperty("storePassword")
            keyAlias = publishKeys.getProperty("keyAlias")
            keyPassword = publishKeys.getProperty("keyPassword")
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
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (publishKeys != null) signingConfig = signingConfigs.getByName("publish")
        }
    }

    // 蒙古文映射表的字体文件不压缩（字体本身已压缩，二次压缩无收益）
    androidResources {
        noCompress += listOf("ttf")
    }
}

/**
 * 硬约束：verified: false 的映射项不允许出现在 Release 包里。
 * Release 构建前校验 translit.json：
 *  - 未验证 / codepoints 为空 → 拦截
 *  - latin 键重复 → 拦截（后一条会静默覆盖前一条，等于悄悄丢键）
 *  - 条目数比上次出包少 → 拦截（防止合并、覆盖把整块映射弄丢）
 */
val MAPPING_BASELINE = 27

val checkMappingTable = tasks.register("checkMappingTable") {
    val tableFile = file("src/main/assets/translit.json")
    inputs.file(tableFile)
    doLast {
        val text = tableFile.readText()
        val entries = Regex("\\{[^{}]*\\}").findAll(text).map { it.value }.toList()
        val latins = mutableListOf<String>()
        val bad = mutableListOf<String>()
        entries.forEach { obj ->
            val latin = Regex("\"latin\"\\s*:\\s*\"([^\"]*)\"").find(obj)?.groupValues?.get(1) ?: "?"
            val verified = Regex("\"verified\"\\s*:\\s*(true|false)").find(obj)?.groupValues?.get(1) ?: "false"
            val codes = Regex("\"codepoints\"\\s*:\\s*\\[([^\\]]*)\\]").find(obj)?.groupValues?.get(1)?.trim() ?: ""
            latins += latin
            if (verified != "true" || codes.isEmpty()) {
                bad += "$latin(verified=$verified, codepoints=${if (codes.isEmpty()) "空" else "有"})"
            }
        }
        val duplicated = latins.groupingBy { it }.eachCount().filter { it.value > 1 }.keys
        val problems = mutableListOf<String>()
        if (bad.isNotEmpty()) {
            problems += "未验证或 codepoints 为空的条目 → ${bad.joinToString("、")}"
        }
        if (duplicated.isNotEmpty()) {
            problems += "latin 键重复 → ${duplicated.joinToString("、")}"
        }
        if (latins.size < MAPPING_BASELINE) {
            problems += "条目数骤减 → 现在 ${latins.size} 条，上次出包是 $MAPPING_BASELINE 条（只允许增加，加了就同步改 MAPPING_BASELINE）"
        }
        if (problems.isNotEmpty()) {
            throw GradleException(
                "Release 构建被拦截：translit.json 校验没通过\n" +
                    problems.joinToString("\n") { " - $it" } + "\n" +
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
