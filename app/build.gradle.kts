import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.androidx.baselineprofile)
}

if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

// The benchmark package has no Firebase project, and the foss flavor must not
// process google-services.json even when one is present for full builds.
tasks.matching {
    it.name.matches(Regex("process(Foss.*|.*Performance)GoogleServices"))
}.configureEach { enabled = false }

val localProperties =
    Properties().apply {
        val file = rootProject.file("local.properties")
        if (file.exists()) {
            file.inputStream().use(::load)
        }
    }

fun credential(name: String): String? =
    localProperties.getProperty(name)?.takeIf { it.isNotBlank() }
        ?: providers.gradleProperty(name).orNull?.takeIf { it.isNotBlank() }
        ?: System.getenv(name)?.takeIf { it.isNotBlank() }
        ?: System.getenv("TELEGRAM_$name")?.takeIf { it.isNotBlank() }

fun buildConfigString(value: String): String =
    "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

val telegramApiId: Int = credential("API_ID")?.toIntOrNull() ?: 0
val telegramApiHash: String = credential("API_HASH").orEmpty()
val unsignedBuild =
    providers.gradleProperty("unsigned").orNull.equals("true", ignoreCase = true)
val startupPrewarm = !providers.gradleProperty("startupPrewarm").orNull.equals("false", ignoreCase = true)
val targetAbiProp = providers.gradleProperty("targetAbi").orNull
val selectedAbis =
    if (!targetAbiProp.isNullOrBlank()) {
        listOf(targetAbiProp)
    } else {
        listOf("armeabi-v7a", "arm64-v8a")
    }
val appVersionCode = 22
val appVersionName = "0.6.0"

/** Short git SHA of the checked-out commit, shown next to the build type in settings. */
val gitCommit: String =
    providers
        .exec {
            commandLine("git", "rev-parse", "--short", "HEAD")
            isIgnoreExitValue = true
        }.standardOutput.asText
        .get()
        .trim()
        .ifEmpty { "unknown" }

android {
    namespace = "org.monogram"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "id.vern.xgram"
        minSdk = 24
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("int", "TELEGRAM_API_ID", telegramApiId.toString())
        buildConfigField("String", "TELEGRAM_API_HASH", buildConfigString(telegramApiHash))
        buildConfigField("String", "GIT_COMMIT", "\"$gitCommit\"")
        buildConfigField("boolean", "STARTUP_PREWARM", startupPrewarm.toString())

        // AGP rejects ndk abiFilters duplicating the splits ABI set. Splits
        // restrict default builds; abiFilters only pin a -PtargetAbi build,
        // where splits are disabled below.
        if (!targetAbiProp.isNullOrBlank()) {
            ndk {
                abiFilters += selectedAbis
            }
        }
    }

    if (targetAbiProp.isNullOrBlank()) {
        splits {
            abi {
                isEnable = true
                reset()
                include("armeabi-v7a", "arm64-v8a")
                isUniversalApk = false
            }
        }
    }

    val releaseStoreFile = localProperties.getProperty("RELEASE_STORE_FILE")
    if (!releaseStoreFile.isNullOrBlank()) {
        signingConfigs {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile)
                storePassword = localProperties.getProperty("RELEASE_STORE_PASSWORD").orEmpty()
                keyAlias = localProperties.getProperty("RELEASE_KEY_ALIAS").orEmpty()
                keyPassword = localProperties.getProperty("RELEASE_KEY_PASSWORD").orEmpty()
            }
        }
    }

    flavorDimensions += "distribution"
    productFlavors {
        create("full") {
            dimension = "distribution"
            isDefault = true
            buildConfigField("boolean", "FOSS_BUILD", "false")
        }
        // F-Droid flavor: no Google Play services, Firebase, or other
        // proprietary libraries. Push uses UnifiedPush; in-app self-update
        // is disabled so updates come from the store that installed the app.
        create("foss") {
            dimension = "distribution"
            buildConfigField("boolean", "FOSS_BUILD", "true")
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            signingConfig = signingConfigs.findByName("release")
                ?: if (unsignedBuild) null else signingConfigs.getByName("debug")
            optimization {
                enable = true
                keepRules {
                    includeDefault = true
                }
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
        create("performance") {
            initWith(getByName("release"))
            applicationIdSuffix = ".benchmark"
            signingConfig = signingConfigs.getByName("debug")
            isDebuggable = false
            matchingFallbacks += listOf("release")
            // Synthetic values satisfy local validation; the benchmark manifest removes network access.
            buildConfigField("int", "TELEGRAM_API_ID", "1")
            buildConfigField("String", "TELEGRAM_API_HASH", "\"benchmark-offline\"")
        }
        create("play") {
            initWith(getByName("release"))
            // Google Play delivers updates itself; the play manifest overlay removes the
            // package-install permissions and AppUpdate disables the in-app updater.
            matchingFallbacks += listOf("release")
        }
        create("beta") {
            initWith(getByName("release"))
            // Release behavior without R8: Kotlin/Java stays unminified so stack traces
            // and debugger frames keep their real names.
            optimization {
                enable = false
            }
            matchingFallbacks += listOf("release")
        }
    }
    packaging {
        jniLibs {
            // ARM-only app (see ABI splits above): never package x86/x86_64
            // native libraries, e.g. WebRTC's libjingle_peerconnection_so.so.
            excludes += listOf("lib/x86/**", "lib/x86_64/**")
        }
    }
    bundle {
        abi {
            enableSplit = true
        }
        density {
            enableSplit = true
        }
        language {
            enableSplit = true
        }
    }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    sourceSets.getByName("androidTest").assets.directories.add("../core/database/schemas")
    listOf("debug", "release", "beta", "play").forEach { name ->
        sourceSets.getByName(name).kotlin.directories.add("src/prod/java")
    }
}

androidComponents {
    finalizeDsl { extension ->
        // Baseline Profile 1.5 resets legacy flags, but AGP 9.3 also inherits optimization.enable.
        // Run after its finalizeDsl callback has created and initialized collection build types.
        extension.buildTypes.filter { it.name.startsWith("nonMinified") }.forEach {
            it.optimization.enable = false
        }
        listOf("nonMinifiedPerformance", "benchmarkPerformance").forEach { name ->
            extension.sourceSets.findByName(name)?.kotlin?.directories?.add("src/performance/java")
        }
    }
    onVariants { variant ->
        val buildType = variant.buildType ?: variant.name.substringAfterLast("-")
        variant.outputs.forEach { output ->
            val abi =
                output.filters
                    .firstOrNull { it.filterType.name == "ABI" }
                    ?.identifier
                    ?: targetAbiProp?.takeIf { it.isNotBlank() }
                    ?: "universal"
            output.outputFileName.set("vernxgram-$abi-$appVersionName-$buildType.apk")
        }
    }
}

baselineProfile {
    automaticGenerationDuringBuild = false
    saveInSrc = true
    mergeIntoMain = true
    variants {
        create("performance") {
            from(project(":benchmark"))
        }
    }
}

dependencies {
    implementation(libs.androidx.profileinstaller)
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    implementation(project(":core:common"))
    implementation(project(":core:models"))
    implementation(project(":core:markup"))
    implementation(project(":core:ui"))
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.session)
    implementation(project(":core:database"))
    implementation(project(":feature:auth"))
    implementation(project(":feature:chats"))
    implementation(project(":feature:dialog"))
    implementation(project(":feature:folders"))
    implementation(project(":feature:profile"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:call"))
    implementation(project(":network:http"))
    implementation(project(":network:bridge"))
    implementation(project(":native:mtproto"))

    implementation(libs.decompose)
    implementation(libs.decompose.compose)
    implementation(libs.androidx.window)
    implementation(libs.essenty.lifecycle)
    implementation(libs.mvikotlin)
    implementation(libs.mvikotlin.main)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.json)
    "fullImplementation"(platform(libs.firebase.bom))
    "fullImplementation"(libs.firebase.messaging)
    "fullImplementation"(libs.play.services.base)
    // Passkey provider backed by Play services; the foss flavor relies on the
    // platform Credential Manager and third-party providers instead.
    "fullImplementation"(libs.androidx.credentials.play.services.auth)
    implementation(libs.unifiedpush.connector)

    testImplementation(libs.junit)
    testImplementation(libs.ktor.client.core)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.media3.exoplayer)
    androidTestImplementation(libs.coil.video)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}

// Fail-safe for the foss flavor: proprietary Google artifacts must never enter
// its compile or runtime classpath, including transitively.
configurations.configureEach {
    if (name.matches(Regex("foss.*(Compile|Runtime)Classpath"))) {
        exclude(group = "com.google.firebase")
        exclude(group = "com.google.android.gms")
    }
}
