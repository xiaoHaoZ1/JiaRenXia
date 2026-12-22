plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// 两个宿主编译同一份源码，构建产物和主题依赖各自隔离。
val shared = providers.gradleProperty("guardianRoot").orNull?.let { file(it) }
    ?: generateSequence(rootDir) { it.parentFile }
        .map { it.resolve("ShouHuXia/worktrees/jrx-shared") }
        .firstOrNull { it.resolve("feature/guardian/src").isDirectory }
    ?: error("请用 -PguardianRoot=<守护家人侠源码根目录> 指定共享模块")
val sources = shared.resolve("feature/guardian/src")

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
