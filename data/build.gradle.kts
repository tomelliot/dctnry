import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.benchmark)
}

/** Hashes dict.db into a generated constant, so the app knows when to re-copy it out of the APK. */
abstract class DictStampTask : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val db: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val out: DirectoryProperty

    @TaskAction
    fun run() {
        val md = MessageDigest.getInstance("SHA-256")
        val file = db.singleFile
        if (file.exists()) {
            file.inputStream().use { s ->
                val buf = ByteArray(1 shl 16)
                while (true) {
                    val n = s.read(buf)
                    if (n < 0) break
                    md.update(buf, 0, n)
                }
            }
        } else {
            logger.warn("dict.db is missing: build it with tools/build-dict (see README). The app will not start without it.")
        }
        val hex = if (file.exists()) md.digest().joinToString("") { "%02x".format(it) }.take(16) else "missing"
        val dir = out.get().asFile.resolve("app/wortlaut/data").apply { mkdirs() }
        dir.resolve("DictStamp.kt").writeText(
            "package app.wortlaut.data\n\ninternal object DictStamp {\n" +
                "    const val HASH = \"$hex\"\n    const val SIZE = ${file.length()}L\n}\n",
        )
    }
}

android {
    namespace = "app.wortlaut.data"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    defaultConfig {
        minSdk = providers.gradleProperty("wortlaut.minSdk").get().toInt()
        testInstrumentationRunner = "androidx.benchmark.junit4.AndroidBenchmarkRunner"
        consumerProguardFiles("consumer-rules.pro")
    }
    testBuildType = "release"
    buildTypes {
        release { isMinifyEnabled = false }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    androidResources { noCompress += "db" }
    testOptions {
        unitTests {
            isIncludeAndroidResources = false
            all {
                it.systemProperty("wortlaut.dict", layout.projectDirectory.file("src/main/assets/dict.db").asFile.path)
                it.systemProperty("wortlaut.shared", rootProject.layout.projectDirectory.dir("shared").asFile.path)
                it.maxHeapSize = "2g"
            }
        }
    }
}

androidComponents {
    onVariants { variant ->
        val stamp = tasks.register<DictStampTask>("stampDict${variant.name.replaceFirstChar { it.uppercase() }}") {
            db.from(layout.projectDirectory.file("src/main/assets/dict.db"))
        }
        variant.sources.kotlin?.addGeneratedSourceDirectory(stamp, DictStampTask::out)
    }
}

dependencies {
    implementation(libs.coroutines.android)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.benchmark.junit4)
}
