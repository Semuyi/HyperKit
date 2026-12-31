import com.android.build.api.artifact.ArtifactTransformationRequest
import com.android.build.api.artifact.SingleArtifact
import java.util.Properties
import javax.inject.Inject
import org.gradle.work.DisableCachingByDefault

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val configuredStore = Properties().apply {
    val settingsFile = rootProject.file("local.properties")
    if (settingsFile.isFile) settingsFile.inputStream().use { load(it) }
}.getProperty("RELEASE_STORE_FILE")
val releaseStore = file(configuredStore ?: "release-key.p12")
val signingFiles = listOf(
    releaseStore,
    releaseStore.resolveSibling("${releaseStore.nameWithoutExtension}.dpapi"),
    releaseStore.resolveSibling("${releaseStore.nameWithoutExtension}.lineage"),
)
val localSigning = configuredStore != null || signingFiles.any { it.exists() }
if (localSigning) {
    require(releaseStore.extension == "p12") { "RELEASE_STORE_FILE must point to a .p12 keystore" }
    signingFiles.forEach { require(it.isFile) { "Missing local signing file: ${it.name}" } }
}

android {
    namespace = "io.github.semuyi.hyperkit"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "io.github.semuyi.hyperkit"
        minSdk = 33
        targetSdk = 37
        versionCode = 3
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        // Robolectric's API 34 PathIterator shadow reads the backing buffer on JDK 21.
        unitTests.all { it.jvmArgs("--add-opens=java.base/java.nio=ALL-UNNAMED") }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    packaging {
        resources {
            merges += "META-INF/xposed/*"
        }
    }
}

// AGP 的 SigningConfig 无法传入证书轮换证明。使用最终 APK 变换保留内测版的升级路径。
@DisableCachingByDefault(because = "Signed APKs belong to the local signing machine")
abstract class SignHyperKitApk @Inject constructor(private val exec: ExecOperations) : DefaultTask() {
    @get:InputDirectory @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val inputApks: DirectoryProperty
    @get:OutputDirectory abstract val outputApks: DirectoryProperty
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE)
    abstract val script: RegularFileProperty
    @get:Internal abstract val buildTools: DirectoryProperty
    @get:Internal abstract val keyStore: RegularFileProperty
    @get:InputFiles @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val signingInputs: ConfigurableFileCollection
    @get:Input abstract val variantName: Property<String>
    @get:Internal abstract val request: Property<ArtifactTransformationRequest<SignHyperKitApk>>

    @TaskAction
    fun sign() {
        val out = outputApks.get().asFile.apply { mkdirs() }
        request.get().submit(this) { artifact ->
            val input = File(artifact.outputFile)
            val output = out.resolve(input.nameWithoutExtension.removeSuffix("-unsigned") + ".apk")
            exec.exec {
                commandLine(
                    "pwsh.exe", "-NoProfile", "-NonInteractive", "-File", script.get().asFile,
                    "-Apk", input, "-OutputPath", output, "-StoreFile", keyStore.get().asFile,
                    "-BuildTools", buildTools.get().asFile, "-Variant", variantName.get(),
                )
            }
            output
        }
    }
}

if (localSigning) {
    val toolsPath = "build-tools/${android.buildToolsVersion}"
    val toolsDir = androidComponents.sdkComponents.sdkDirectory.map { it.dir(toolsPath) }
    androidComponents.onVariants { variant ->
        val task = tasks.register<SignHyperKitApk>("sign${variant.name.replaceFirstChar { it.uppercase() }}Apk") {
            script.set(rootProject.layout.projectDirectory.file("gradle/sign-apk.ps1"))
            buildTools.set(toolsDir)
            keyStore.set(releaseStore)
            signingInputs.from(signingFiles, buildTools.file("aapt2.exe"), buildTools.file("apksigner.bat"),
                buildTools.file("lib/apksigner.jar"))
            variantName.set(variant.name)
        }
        val transform = variant.artifacts.use(task)
            .wiredWithDirectories(SignHyperKitApk::inputApks, SignHyperKitApk::outputApks)
            .toTransformMany(SingleArtifact.APK)
        task.configure { request.set(transform) }
    }
}

dependencies {
    compileOnly(libs.libxposed.api)
    implementation(libs.libxposed.service)
    implementation(libs.miuix.ui)
    implementation(libs.miuix.nav)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.navigationevent.compose)
    implementation(libs.miuix.glass)
    implementation(libs.miuix.preference)
    implementation(libs.miuix.icons.symbol)
    implementation(libs.androidx.activity.compose)
    testImplementation(libs.junit)
    testImplementation(libs.libxposed.api)
    testImplementation(libs.robolectric)
    testImplementation(libs.compose.ui.test)
}
