import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)

    id("com.gladed.androidgitversion")
    id("com.google.devtools.ksp")
}

val keystoreProperties = Properties()
val keystorePropertiesFile = rootProject.file("keystore.properties")
if (keystorePropertiesFile.exists()) {
    FileInputStream(keystorePropertiesFile).use { keystoreProperties.load(it) }
}

android {
    // compileSdk { version = release(36) { minorApiLevel = 1 } }
    compileSdk = 37
    flavorDimensions += "main"
    namespace = "nl.mpcjanssen.simpletask"

    buildFeatures {
        buildConfig = true
        viewBinding = true
    }

    packaging {
        resources {
            excludes +=
                setOf(
                    "META-INF/LICENSE.txt",
                    "META-INF/DEPENDENCIES",
                    "META-INF/LICENSE",
                    "META-INF/NOTICE.txt",
                    "LICENSE.txt",
                )
        }
    }

    defaultConfig {
        versionCode = 1000400
        versionName = "1.0.4"
        buildConfigField("String", "GIT_VERSION", "\"" + androidGitVersion.name() + "\"")

        // minSdk = 23
        minSdk = 29
        targetSdk = 37

        applicationId = "willemw12.simpletask"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    productFlavors {
        create("cloudless") {
            dimension = "main"
            applicationId = "willemw12.simpletask"
        }
    }

    signingConfigs {
        maybeCreate("release").apply {
            if (keystorePropertiesFile.exists()) {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug (Simpletask fork)"
            // manifestPlaceholders["providerBuildType"] = "debug"
        }
        release {
            versionNameSuffix = " (Simpletask fork)"

            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // manifestPlaceholders["providerBuildType"] = "release"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    // lint {
    //     disable += setOf("InvalidPackage", "MissingTranslation", "ResourceType")
    // }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.localbroadcastmanager)
    implementation(libs.androidx.preference)
    implementation(libs.androidx.recyclerview)
    implementation(libs.commonmark)
    implementation(libs.hirondelle.date4j)
    implementation(libs.luaj.jse)
    implementation(libs.material)

    annotationProcessor(libs.androidx.room.compiler)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.room.runtime)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    // androidTestImplementation(libs.androidx.espresso.core)
    // androidTestImplementation(libs.androidx.test.runner)
}

allprojects {
    afterEvaluate {
        tasks.withType<JavaCompile> {
            options.compilerArgs.addAll(listOf("-Xlint:unchecked", "-Xlint:deprecation"))
        }
    }
}
