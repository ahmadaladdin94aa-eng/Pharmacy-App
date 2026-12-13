import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

dependencies {
    implementation(project(":feat:pharm"))
    implementation(project(":core:design"))
    implementation(project(":core:common"))
    implementation(project(":core:data"))
    implementation(project(":core:model"))

    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.compose.components.resources)
    implementation(libs.compose.uiToolingPreview)
    implementation(libs.kotlinx.coroutinesSwing)
}

compose.desktop {
    application {
        mainClass = "dev.dotp.rx.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "Pharmacy"
            packageVersion = libs.versions.app.version.get()

            windows {
                perUserInstall = true
                menuGroup = "Pharmacy"
                upgradeUuid = "9f6b4b32-8c4a-4e21-9b8f-2e5a3b6c1d01"
                // TODO: supply verified .ico icon asset before release distribution:
                // iconFile.set(project.file("src/main/resources/pharmacy.ico"))
            }
        }
    }
}

tasks.withType<JavaExec>().configureEach {
    if (name == "run") {
        jvmArgs("-Drx.debug=true")
    }
}
