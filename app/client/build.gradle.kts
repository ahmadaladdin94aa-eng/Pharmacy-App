import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

abstract class GenerateBrandResTask : DefaultTask() {
    @get:Input
    abstract val appNameEn: Property<String>

    @get:Input
    abstract val appNameAr: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val out = outputDir.get().asFile
        val enDir = File(out, "values").apply { mkdirs() }
        val arDir = File(out, "values-ar").apply { mkdirs() }
        File(enDir, "strings.xml").writeText(
            "<resources>\n    <string name=\"app_name\">${escapeXml(appNameEn.get())}</string>\n</resources>\n",
        )
        File(arDir, "strings.xml").writeText(
            "<resources>\n    <string name=\"app_name\">${escapeXml(appNameAr.get())}</string>\n</resources>\n",
        )
    }

    private fun escapeXml(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "\\'")
}

val pharmacySlug = providers.gradleProperty("pharmacy").orNull?.trim().orEmpty().ifEmpty { "demo" }
val brandPropsFile = rootProject.file("pharmacies/$pharmacySlug/brand.properties")
if (!brandPropsFile.isFile) {
    throw GradleException("Missing brand.properties for -Ppharmacy=$pharmacySlug at ${brandPropsFile.path}")
}
val brandProps = Properties().apply { brandPropsFile.inputStream().use(::load) }
val brandSlug = brandProps.getProperty("slug")?.trim().orEmpty().ifEmpty { pharmacySlug }
val brandSuffix = brandProps.getProperty("applicationIdSuffix", "").trim()
val brandNameEn = brandProps.getProperty("appNameEn")?.trim().orEmpty().ifEmpty { "Rx Client" }
val brandNameAr = brandProps.getProperty("appNameAr")?.trim().orEmpty().ifEmpty { "Rx العميل" }
val clientApplicationId = "dev.dotp.rx.client" + if (brandSuffix.isEmpty()) "" else ".$brandSuffix"

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:common"))
    implementation(project(":core:data"))
    implementation(project(":core:design"))
    implementation(project(":feat:client"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.kotlinx.coroutines.core)

    implementation(libs.compose.uiToolingPreview)
    debugImplementation(libs.compose.uiTooling)

    coreLibraryDesugaring(libs.desugar.jdk.libs)
}

android {
    namespace = "dev.dotp.rx.client"
    compileSdk {
        version = release(libs.versions.android.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
        }
    }

    val localProps = Properties().apply {
        val f = rootProject.file("local.properties")
        if (f.isFile) f.inputStream().use(::load)
    }
    fun configValue(key: String): String = (
        providers.gradleProperty(key).orNull
            ?: providers.environmentVariable(key).orNull
            ?: localProps.getProperty(key)
            ?: ""
        ).trim()
    fun quoteBuildConfig(value: String): String =
        "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    defaultConfig {
        applicationId = clientApplicationId
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
        versionNameSuffix = "-$brandSlug"
        buildConfigField("String", "SUPABASE_URL", quoteBuildConfig(configValue("SUPABASE_URL")))
        buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", quoteBuildConfig(configValue("SUPABASE_PUBLISHABLE_KEY")))
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", quoteBuildConfig(configValue("GOOGLE_WEB_CLIENT_ID")))
    }

    val keystoreDirPath = providers.environmentVariable("RX_KEYSTORE_DIR").orNull?.trim().orEmpty()
    val signingPropsFile = if (keystoreDirPath.isNotEmpty()) {
        File(keystoreDirPath, "$clientApplicationId.properties")
    } else {
        null
    }
    val releaseSigningConfig = if (signingPropsFile != null && signingPropsFile.isFile) {
        val signingProps = Properties().apply { signingPropsFile.inputStream().use(::load) }
        val storePath = signingProps.getProperty("storeFile")?.trim().orEmpty()
        val storeFileCandidate = if (File(storePath).isAbsolute) File(storePath) else File(keystoreDirPath, storePath)
        val storePass = signingProps.getProperty("storePassword")?.trim().orEmpty()
        val alias = signingProps.getProperty("keyAlias")?.trim().orEmpty()
        val keyPass = signingProps.getProperty("keyPassword")?.trim().orEmpty()
        if (storeFileCandidate.isFile && storePass.isNotEmpty() && alias.isNotEmpty() && keyPass.isNotEmpty()) {
            signingConfigs.create("release") {
                storeFile = storeFileCandidate
                storePassword = storePass
                keyAlias = alias
                keyPassword = keyPass
            }
        } else {
            null
        }
    } else {
        null
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    buildTypes {
        release {
            if (releaseSigningConfig != null) {
                signingConfig = releaseSigningConfig
            }
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        abortOnError = false
    }
}

androidComponents {
    onVariants { variant ->
        val capName = variant.name.replaceFirstChar { it.uppercase() }
        val genTask = tasks.register<GenerateBrandResTask>("generate${capName}BrandRes") {
            appNameEn.set(brandNameEn)
            appNameAr.set(brandNameAr)
        }
        variant.sources.res?.addGeneratedSourceDirectory(genTask, GenerateBrandResTask::outputDir)
    }
}
