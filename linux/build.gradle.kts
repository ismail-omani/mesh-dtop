import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":shared"))

    implementation(compose.desktop.currentOs)
    implementation(compose.material3)

    implementation(libs.json)
    implementation(libs.coroutines.core)
    implementation(libs.zxing)
}

compose.desktop {
    application {
        mainClass = "ru.mesh.dtop.linux.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.Rpm)
            packageName = "mesh-dtop"
            packageVersion = "1.0.2.1"
            description = "mesh-dtop — свободный клиент МЭШ для Linux"
            vendor = "mesh-dtop Contributors"

            linux {
                iconFile.set(project.file("src/main/resources/icon.png"))
                menuGroup = "Education"
                appCategory = "Education"
            }
        }
    }
}
