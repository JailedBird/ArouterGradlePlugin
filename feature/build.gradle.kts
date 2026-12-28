@file:Suppress("UnstableApiUsage", "SpellCheckingInspection")

plugins {
    id("com.android.library")
    id("com.google.devtools.ksp")
}

ksp {
    arg("AROUTER_MODULE_NAME", project.name)
}

android {
    namespace = "cn.jailedbird.arouter.feature"
    compileSdk = 33

    defaultConfig {
        minSdk = 21
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("com.alibaba:arouter-api:1.5.2")
    implementation("androidx.appcompat:appcompat:1.4.1")
    ksp("com.github.JailedBird:ArouterKspCompiler:2.2.20-2.0.4")
}
