import java.net.URL
import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Fetch the openly licensed recording at build time and verify it before packaging.
val downloadAdhan by tasks.registering {
    val audioFile = layout.projectDirectory.file("src/main/res/raw/adhan.ogg")
    outputs.file(audioFile)
    doLast {
        val target = audioFile.asFile
        target.parentFile.mkdirs()
        if (!target.exists()) {
            URL("https://upload.wikimedia.org/wikipedia/commons/b/b0/Beautiful_adhan.ogg")
                .openConnection().apply {
                    setRequestProperty("User-Agent", "NamazAsistani/1.0 (https://github.com/beratkilicer13-star/tactical-vision)")
                    connectTimeout = 20_000
                    readTimeout = 30_000
                }.getInputStream().use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
        }
        val digest = MessageDigest.getInstance("SHA-1")
            .digest(target.readBytes())
            .joinToString("") { "%02x".format(it) }
        check(digest == "a1fa4fd942401922c5c3301816384aae86956522") {
            "Adhan audio checksum mismatch; refusing to package an unverified recording."
        }
    }
}

tasks.named("preBuild").configure {
    dependsOn(downloadAdhan)
}

android {
    namespace = "com.berat.namazasistani"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.berat.namazasistani"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("org.jsoup:jsoup:1.18.3")
    implementation("com.batoulapps.adhan:adhan:1.2.1")
    testImplementation("junit:junit:4.13.2")
}
