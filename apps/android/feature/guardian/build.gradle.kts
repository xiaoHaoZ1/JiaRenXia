import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// 默认编译经过校验的源码制品，显式指定 guardianRoot 时才启用跨仓联调。
val shared = providers.gradleProperty("guardianRoot").orNull?.let { file(it) } ?: run {
    val archive = file("guardian-3a542d6-sources.zip")
    val sha = MessageDigest.getInstance("SHA-256").digest(archive.readBytes())
        .joinToString("") { "%02x".format(it) }
    check(sha == "8128ba8d205c2be45fa75d48f00ec64a3137db904a9c8f012e12c177975a3b27") {
        "守护源码与锁定版本不符，请检查制品来源"
    }
    val cache = rootDir.resolve(".gradle/guardian/$sha")
    copy {
        from(zipTree(archive))
        into(cache)
    }
    cache
}
val sources = shared.resolve("feature/guardian/src")
check(sources.resolve("main/AndroidManifest.xml").isFile) { "未找到守护模块源码" }

android {
    sourceSets.getByName("main") {
        manifest.srcFile(sources.resolve("main/AndroidManifest.xml"))
        java.setSrcDirs(listOf(sources.resolve("main/java")))
        res.setSrcDirs(listOf(sources.resolve("main/res")))
    }
    sourceSets.getByName("test").java.setSrcDirs(listOf(sources.resolve("test/java")))
    namespace = "io.github.xiaohaoz1.jiarenxia.guardian"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core:designsystem"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
}
