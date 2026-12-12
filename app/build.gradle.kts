import com.android.build.api.artifact.SingleArtifact
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile
import java.io.ByteArrayOutputStream
import java.util.Properties
import java.io.FileInputStream
import java.util.zip.ZipFile
import javax.inject.Inject
import org.gradle.process.ExecOperations

plugins {
    alias(libs.plugins.android)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.detekt)
}

val keystorePropertiesFile: File = rootProject.file("keystore.properties")
val keystoreProperties = Properties()
if (keystorePropertiesFile.exists()) {
    keystoreProperties.load(FileInputStream(keystorePropertiesFile))
}

fun hasSigningVars(): Boolean {
    return providers.environmentVariable("SIGNING_KEY_ALIAS").orNull != null
            && providers.environmentVariable("SIGNING_KEY_PASSWORD").orNull != null
            && providers.environmentVariable("SIGNING_STORE_FILE").orNull != null
            && providers.environmentVariable("SIGNING_STORE_PASSWORD").orNull != null
}

fun isCommandOnPath(name: String): Boolean {
    val pathEntries = (System.getenv("PATH") ?: return false)
        .split(File.pathSeparator)
        .filter { it.isNotBlank() }

    val candidates = if (System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) {
        val pathext = (System.getenv("PATHEXT") ?: ".COM;.EXE;.BAT;.CMD")
            .split(";")
            .filter { it.isNotBlank() }
        if (name.contains(".")) {
            listOf(name)
        } else {
            listOf(name) + pathext.map { ext ->
                if (ext.startsWith(".")) "$name$ext" else "$name.$ext"
            }
        }
    } else {
        listOf(name)
    }

    return pathEntries.any { entry ->
        candidates.any { candidate -> File(entry, candidate).isFile }
    }
}

fun toWslPath(file: File): String? {
    val normalized = file.absolutePath.replace('\\', '/')
    val match = Regex("^([A-Za-z]):/(.*)$").matchEntire(normalized) ?: return null
    val drive = match.groupValues[1].lowercase()
    val rest = match.groupValues[2]
    return "/mnt/$drive/$rest"
}

fun shellSingleQuote(value: String): String = value.replace("'", "'\"'\"'")

val blockedReleaseUrlFragments = listOf(
    "play.google.com/store/apps/",
    "play.google.com/store/apps/dev",
    "fossify.org/upgrade_to_pro",
    "www.fossify.org/policy/",
    "github.com/FossifyOrg",
    "github.com/sponsors/FossifyOrg",
    "opencollective.com/fossify/",
    "www.patreon.com/naveen3singh",
    "paypal.me/naveen3singh",
    "liberapay.com/naveensingh",
    "t.me/Fossify",
    "www.reddit.com/r/Fossify"
)

val fedimintSourceRoot = rootProject.file("third_party/fedimint-web")
val fedimintGeneratedAssetRootDir = layout.buildDirectory.dir("generated/fedimintRuntime/assets")
val fedimintGeneratedAssetDir = layout.buildDirectory.dir("generated/fedimintRuntime/assets/fedimint")
val fedimintRustTargetDir = layout.buildDirectory.dir("intermediates/fedimintRuntime/target")
val fedimintRuntimeBuildScript = rootProject.file("scripts/build-fedimint-web-runtime.mjs")
val isWindowsHost = System.getProperty("os.name").startsWith("Windows", ignoreCase = true)
// rustup installs here. The runtime script adds it to the PATH itself.
val hasLocalCargo = isCommandOnPath("cargo") ||
    File(System.getProperty("user.home"), if (isWindowsHost) ".cargo/bin/cargo.exe" else ".cargo/bin/cargo").exists()
val hasWsl = isCommandOnPath("wsl")
val fedimintWslRoot = if (isWindowsHost && !hasLocalCargo) toWslPath(rootProject.projectDir) else null

fun hasFedimintSource() = fedimintSourceRoot.listFiles()?.isNotEmpty() == true

// Release builds always need the engine, so they fetch its pinned source when it is missing.
val fetchFedimintSource by tasks.registering(Exec::class) {
    group = "build"
    description = "Checks out the pinned Fedimint source if it is missing."
    notCompatibleWithConfigurationCache("Fedimint source checkout depends on the state of the Git submodule.")
    onlyIf { !hasFedimintSource() }
    workingDir = rootProject.projectDir
    commandLine(
        "git", "-c", "core.longpaths=true",
        "submodule", "update", "--init", "--depth", "1", "third_party/fedimint-web",
    )
}

val generateFedimintWebRuntime by tasks.registering(Exec::class) {
    group = "build"
    description = "Builds the Fedimint Web runtime from pinned source into generated Android assets."
    doNotTrackState("Fedimint runtime generation depends on external toolchain state and submodule contents.")
    notCompatibleWithConfigurationCache("Fedimint runtime generation depends on external toolchain state and submodule contents.")
    mustRunAfter(fetchFedimintSource)
    onlyIf {
        val hasSourceCheckout = hasFedimintSource()
        if (!hasSourceCheckout) {
            logger.warn("Fedimint source checkout is not populated; this build will not include the Fedimint wallet engine.")
        }
        hasSourceCheckout
    }

    val outputDir = fedimintGeneratedAssetDir.get().asFile
    val targetDir = fedimintRustTargetDir.get().asFile

    inputs.dir(fedimintSourceRoot)
    inputs.file(fedimintRuntimeBuildScript)
    outputs.dir(outputDir)

    if (fedimintWslRoot != null && hasWsl) {
        val wslCommand =
            "cd '${shellSingleQuote(fedimintWslRoot)}' && " +
                    "node scripts/build-fedimint-web-runtime.mjs " +
                    "third_party/fedimint-web " +
                    "app/build/generated/fedimintRuntime/assets/fedimint " +
                    "app/build/intermediates/fedimintRuntime/target"
        commandLine("wsl.exe", "bash", "-lc", wslCommand)
    } else {
        commandLine(
            "node",
            fedimintRuntimeBuildScript.absolutePath,
            fedimintSourceRoot.absolutePath,
            outputDir.absolutePath,
            targetDir.absolutePath,
        )
    }
}

android {
    compileSdk = project.libs.versions.app.build.compileSDKVersion.get().toInt()

    defaultConfig {
        applicationId = project.property("APP_ID").toString()
        minSdk = project.libs.versions.app.build.minimumSDK.get().toInt()
        targetSdk = project.libs.versions.app.build.targetSDK.get().toInt()
        // Deterministic versioning for reproducible release builds.
        versionName = project.property("VERSION_NAME").toString()
        versionCode = project.property("VERSION_CODE").toString().toInt()
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    signingConfigs {
        if (keystorePropertiesFile.exists()) {
            register("release") {
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
            }
        } else if (hasSigningVars()) {
            register("release") {
                keyAlias = providers.environmentVariable("SIGNING_KEY_ALIAS").get()
                keyPassword = providers.environmentVariable("SIGNING_KEY_PASSWORD").get()
                storeFile = file(providers.environmentVariable("SIGNING_STORE_FILE").get())
                storePassword = providers.environmentVariable("SIGNING_STORE_PASSWORD").get()
            }
        } else {
            logger.warn("Warning: No signing config found. Build will be unsigned.")
        }
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            isMinifyEnabled = false
            isShrinkResources = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            installation {
                // Some Studio/device combinations fail APK deployment with
                // INSTALL_BASELINE_PROFILE_FAILED on non-debuggable builds.
                // Disable per-APK baseline profile sidecar generation to keep
                // release APK installs reliable during local testing.
                enableBaselineProfile = false
            }
            if (keystorePropertiesFile.exists() || hasSigningVars()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        val currentJavaVersionFromLibs =
            JavaVersion.valueOf(libs.versions.app.build.javaVersion.get())
        sourceCompatibility = currentJavaVersionFromLibs
        targetCompatibility = currentJavaVersionFromLibs
    }

    dependenciesInfo {
        includeInApk = false
    }

    androidResources {
        @Suppress("UnstableApiUsage")
        generateLocaleConfig = true
    }

    packaging {
        // ldk-node-android uses JNA internally. Some devices/ROMs require legacy native library
        // packaging to ensure the dispatch/native libs are loadable from the filesystem.
        jniLibs {
            useLegacyPackaging = true
        }
    }

    tasks.withType<KotlinCompile> {
        compilerOptions.jvmTarget.set(
            JvmTarget.fromTarget(project.libs.versions.app.build.kotlinJVMTarget.get())
        )
    }

    // Keep source package namespace stable while allowing applicationId branding changes.
    namespace = "org.fossify.phone"

    lint {
        checkReleaseBuilds = false
        abortOnError = true
        warningsAsErrors = false
        baseline = file("lint-baseline.xml")
        lintConfig = rootProject.file("lint.xml")
    }

    bundle {
        language {
            enableSplit = false
        }
    }

    sourceSets.getByName("main").assets.directories.add(fedimintGeneratedAssetRootDir.get().asFile.absolutePath)
}

detekt {
    baseline = layout.projectDirectory.file("detekt-baseline.xml").asFile
    config.setFrom("$rootDir/detekt.yml")
    buildUponDefaultConfig = true
    allRules = false
}

dependencies {
    implementation(libs.fossify.commons)
    implementation(libs.indicator.fast.scroll)
    implementation(libs.autofit.text.view)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.eventbus)
    implementation(libs.libphonenumber)
    implementation(libs.carrier)
    implementation(libs.geocoder)
    implementation(libs.libphonenumberinfo)
    implementation(libs.okhttp)
    implementation(libs.bouncycastle)
    implementation(libs.slf4j.android)
    implementation(libs.androidx.swiperefreshlayout)
    implementation(libs.androidx.webkit)
    implementation(libs.work.runtime)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.concentus)
    implementation(libs.ldk.node.android)
    detektPlugins(libs.compose.detekt)
    implementation(project(":messages"))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}

tasks.register("testClasses") {
    group = "verification"
    description = "Runs unit tests (alias for testDebugUnitTest)."
    dependsOn("testDebugUnitTest")
}

tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Assets") }.configureEach {
    dependsOn(generateFedimintWebRuntime)
}

// Lint reads the assets folder too, so it has to wait when both run in the same build.
tasks.matching { it.name.contains("lint", ignoreCase = true) }.configureEach {
    mustRunAfter(generateFedimintWebRuntime)
}

// Release builds generate the Fedimint engine. This makes sure it really ended up in the assets, so
// a release can never ship without it.
abstract class VerifyFedimintEngineTask : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val mergedAssets: DirectoryProperty

    @TaskAction
    fun verify() {
        val missing = listOf("fedimint_client_wasm.js", "fedimint_client_wasm_bg.wasm")
            .filter { mergedAssets.file("fedimint/$it").get().asFile.length() == 0L }
        if (missing.isNotEmpty()) {
            throw GradleException(
                "The release is missing the Fedimint wallet engine (${missing.joinToString()}). " +
                    "See docs/fedimint-web-runtime.md for the tools that build it."
            )
        }
    }
}

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        val variantName = variant.name.replaceFirstChar { it.uppercase() }
        val verifyFedimintEngine = tasks.register<VerifyFedimintEngineTask>("verify${variantName}FedimintEngine") {
            group = "verification"
            description = "Fails if the Fedimint wallet engine is missing from the ${variant.name} assets."
            mergedAssets.set(variant.artifacts.get(SingleArtifact.ASSETS))
        }
        val packageTasks = setOf("package$variantName", "package${variantName}Bundle")
        tasks.matching { it.name in packageTasks }.configureEach {
            dependsOn(verifyFedimintEngine)
        }
    }
}

// concentus is pinned to a commit because upstream publishes no releases, so Dependabot never
// updates it, and JitPack can stop serving old commits. Release builds fail when the pin is not
// the latest upstream commit. Use -PallowOutdatedConcentus to release with an older one.
abstract class VerifyLatestConcentusTask @Inject constructor(
    private val execOperations: ExecOperations,
) : DefaultTask() {
    @get:Input
    abstract val pinnedCommit: Property<String>

    @get:Input
    abstract val allowOutdated: Property<Boolean>

    @TaskAction
    fun verify() {
        val pinned = pinnedCommit.get()
        val output = ByteArrayOutputStream()
        val result = execOperations.exec {
            commandLine("git", "ls-remote", "https://github.com/lostromb/concentus.git", "HEAD")
            standardOutput = output
            isIgnoreExitValue = true
        }
        val latest = output.toString().substringBefore('\t').trim()
        val problem = when {
            result.exitValue != 0 || latest.length != 40 -> "Could not read the latest concentus commit from GitHub."
            !latest.startsWith(pinned) ->
                "concentus is pinned to $pinned, but the latest commit is ${latest.take(10)}. " +
                    "Review the changes, then update it in gradle/libs.versions.toml: " +
                    "https://github.com/lostromb/concentus/compare/$pinned...${latest.take(10)}"
            else -> null
        }

        when {
            problem == null -> logger.lifecycle("concentus $pinned is the latest commit")
            allowOutdated.get() -> logger.warn(problem)
            else -> throw GradleException("$problem Use -PallowOutdatedConcentus to release anyway.")
        }
    }
}

val verifyLatestConcentus by tasks.registering(VerifyLatestConcentusTask::class) {
    group = "verification"
    description = "Fails if the pinned concentus commit is not the latest upstream commit."
    pinnedCommit.set(libs.versions.concentus)
    allowOutdated.set(providers.gradleProperty("allowOutdatedConcentus").map { true }.orElse(false))
}

tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    dependsOn(verifyLatestConcentus, fetchFedimintSource)
}

tasks.register("verifyReleaseUrlScrub") {
    group = "verification"
    description = "Checks that blocked ecosystem/store URL fragments are absent from the release APK."
    dependsOn("assembleRelease")
    doLast {
        val apkFile = layout.buildDirectory.file("outputs/apk/release/app-release.apk").get().asFile
        if (!apkFile.exists()) {
            throw GradleException("Release APK not found at ${apkFile.absolutePath}")
        }

        val hits = LinkedHashSet<String>()
        ZipFile(apkFile).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory) continue

                val content = zip.getInputStream(entry).use { it.readBytes() }.toString(Charsets.ISO_8859_1)
                blockedReleaseUrlFragments.forEach { blocked ->
                    if (content.contains(blocked)) {
                        hits.add("${entry.name} -> $blocked")
                    }
                }
            }
        }

        if (hits.isNotEmpty()) {
            throw GradleException(
                buildString {
                    appendLine("Blocked URL fragments detected in release APK:")
                    hits.forEach { appendLine(it) }
                }
            )
        }
        logger.lifecycle("verifyReleaseUrlScrub: OK")
    }
}
