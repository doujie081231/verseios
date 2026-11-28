plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

kotlin {
    // iOS 端产物：真机 arm64 + Apple Silicon 模拟器
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "VerseIOS"
            // 静态框架：把 VerseUIKit / VerseUI 与 Compose 运行时一起链入，
            // Xcode 侧只需链接一个 framework，无需嵌入动态库
            isStatic = true
            export(project(":VerseUIKit"))
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":VerseUIKit"))
            api(project(":VerseShared"))
            implementation(project(":VerseUI"))
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.animation)
            implementation(compose.ui)
            implementation("org.jetbrains.compose.material3:material3:1.9.0")
        }
    }
}
