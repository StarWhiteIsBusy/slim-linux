import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

kotlin {
    jvmToolchain(21)
}

tasks.withType<ProcessResources> {
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

sourceSets {
    main {
        kotlin {
            srcDirs("src/main/kotlin", "src/shared/kotlin")
        }
        resources {
            srcDirs("src/main/resources", "src/shared/resources")
        }
    }
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)

    // Miuix KMP Desktop UI
    implementation("top.yukonga.miuix.kmp:miuix-desktop:0.7.2")

    // Coil 3 KMP
    implementation("io.coil-kt.coil3:coil-compose:3.1.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.1.0")

    // Core networking, HTML parsing, compression, JSON, ONNX, PDF
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jsoup:jsoup:1.18.1")
    implementation("com.microsoft.onnxruntime:onnxruntime:1.23.0")
    implementation("org.apache.commons:commons-compress:1.26.1")
    implementation("org.json:json:20240303")
    implementation("org.apache.pdfbox:pdfbox:2.0.32")
    implementation("net.sf.kxml:kxml2:2.3.0")

    // Coroutines Swing dispatcher for Desktop Main
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
}

compose.desktop {
    application {
        mainClass = "com.storm.shijuan.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.AppImage)
            packageName = "shijuan"
            packageVersion = "4.18.0"
            description = "拾卷（Shijuan）— 小说漫画阅读器 Linux 版"
            vendor = "StarWhiteIsBusy"

            linux {
                packageName = "shijuan"
                debMaintainer = "shijuan@linux.local"
                menuGroup = "Office;Education;"
                appCategory = "Office"
            }
        }
    }
}
