@file:Suppress("SpellCheckingInspection")

plugins {
    id("java-gradle-plugin")
    id("org.jetbrains.kotlin.jvm") version "2.2.10"
    id("com.gradle.plugin-publish") version "2.2.1"
}

repositories {
    maven(url = "https://maven.aliyun.com/repository/central")
    maven(url = "https://maven.aliyun.com/repository/public")
    maven(url = "https://maven.aliyun.com/repository/gradle-plugin")
    google()
    mavenCentral()
    gradlePluginPortal()
}

// The project version will be used as your plugin version when publishing.
group = "io.github.JailedBird"
version = "2.0.0"

//pluginBundle {
//    vcsUrl = "https://github.com/JailedBird/ArouterGradlePlugin"
//    website = "https://github.com/JailedBird/ArouterGradlePlugin/blob/main/README_EN.md"
//    tags = listOf("Arouter", "AGP7", "Arouter plugin", "AGP8", "Transform", "Auto Register")
//}

gradlePlugin {
    website = "https://github.com/JailedBird/ArouterGradlePlugin/blob/main/README_EN.md"
    vcsUrl = "https://github.com/JailedBird/ArouterGradlePlugin"
    plugins {
        register("ARouterPlugin") {
            id = "io.github.JailedBird.ARouterPlugin"
            implementationClass = "cn.jailedbird.arouter_gradle_plugin.ARouterPlugin"
            displayName = "Arouter AGP 9 plugin"
            description = "ARouter auto registration for AGP 9 using post-compilation class scanning and per-class instrumentation"
            tags = listOf(
                "arouter",
                "agp9",
                "android",
                "instrumentation",
                "auto-register",
                "build-speed",
            )
        }
    }
}

/*gradlePlugin {
    website.set("https://github.com/JailedBird/ArouterGradlePlugin")
    vcsUrl.set("https://github.com/JailedBird/ArouterGradlePlugin/README_EN.md")
    plugins {
        create("greetingsPlugin") {
            id = "io.github.johndoe.greeting"
            implementationClass = "io.github.johndoe.gradle.GreetingPlugin"
            displayName = "Gradle Greeting plugin"
            description = "Gradle plugin to say hello!"
            tags.set(listOf("search", "tags", "for", "your", "hello", "plugin"))
        }
        create("goodbyePlugin") {
            id = "io.github.johndoe.goodbye"
            implementationClass = "io.github.johndoe.gradle.GoodbyePlugin"
            displayName = "Gradle Goodbye plugin"
            description = "Gradle plugin to say goodbye!"
            tags.set(listOf("search", "tags", "for", "your", "goodbye", "plugin"))
        }
    }
}*/

dependencies {
    implementation(kotlin("stdlib"))
    gradleApi()
    compileOnly("com.android.tools.build:gradle:9.0.0")
    // Gradle/AGP 在运行期提供 ASM；这里只用于编译插件。
    compileOnly("org.ow2.asm:asm:9.7")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.ow2.asm:asm:9.7")
    testImplementation("org.ow2.asm:asm-tree:9.7")
    testImplementation("org.ow2.asm:asm-util:9.7")
}
