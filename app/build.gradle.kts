import java.util.Base64

plugins {
    id("com.android.application")
    // Kotlin: built-in (AGP 9), отдельный плагин kotlin-android не применяется.
    id("com.google.devtools.ksp")
    id("androidx.navigation.safeargs.kotlin")
    id("androidx.room")
}

// Схема Room выгружается в app/schemas (версия = файл <n>.json, хранится в git):
// по ней MigrationTestHelper проверяет будущие миграции.
room {
    schemaDirectory("$projectDir/schemas")
}

// Версия приложения — из файла VERSION в корне репо (фаза C1.6).
// Формат: major.minor.patch. versionCode выводится автоматически.
val appVersionName: String = rootProject.file("VERSION")
    .readText()
    .trim()

val appVersionParts: List<Int> = run {
    val parts = appVersionName.split(".")
    require(parts.size == 3) { "VERSION must be major.minor.patch, got: $appVersionName" }
    parts.map { it.toInt() }
}
val appVersionCode: Int =
    appVersionParts[0] * 10000 + appVersionParts[1] * 100 + appVersionParts[2]

android {
    namespace = "io.github.tledkov.hikelists"
    compileSdk = 34

    // Ресурсы разложены по фичам (Ф18): каждый каталог под src/main/res —
    // отдельный res-корень, внутри обязательна папка типа (layout/, menu/,
    // values/…). Общие ресурсы — в src/main/res/common.
    sourceSets {
        getByName("main") {
            res.setSrcDirs(
                listOf(
                    "src/main/res/common",
                    "src/main/res/inventory",
                    "src/main/res/lists",
                    "src/main/res/foodplan",
                    "src/main/res/settings",
                )
            )
        }
    }

    defaultConfig {
        applicationId = "io.github.tledkov.hikelists"
        minSdk = 26
        targetSdk = 34
        versionCode = appVersionCode
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            // Значения приходят из env в CI (GitHub Secrets, фаза C1.2).
            // Локальные сборки без env — без signingConfig (фоллбэк на debug-подпись).
            val ksBase64 = System.getenv("KEYSTORE_BASE64")
            val ksPassword = System.getenv("KEYSTORE_PASSWORD")
            val alias = System.getenv("KEY_ALIAS")
            val keyPass = System.getenv("KEY_PASSWORD")
            if (ksBase64 != null && ksPassword != null && alias != null && keyPass != null) {
                val keystoreFile = File.createTempFile("hikelists-release", ".jks")
                keystoreFile.writeBytes(Base64.getDecoder().decode(ksBase64))
                storeFile = keystoreFile
                storePassword = ksPassword
                this.keyAlias = alias
                this.keyPassword = keyPass
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // В CI (env заданы) — релизная подпись; локально — debug-подпись,
            // чтобы assembleRelease всегда собирался.
            signingConfig = if (System.getenv("KEYSTORE_BASE64") != null) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
        debug {
            applicationIdSuffix = ".debug"
            isDebuggable = true
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    // kotlinOptions/jvmTarget не задаём: со built-in Kotlin jvmTarget
    // берётся из compileOptions (здесь 1.8).
    buildFeatures {
        viewBinding = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            // Robolectric на JDK 17+: доступ к java.io FileDescriptor
            all { testTask ->
                testTask.jvmArgs(
                    "--add-opens", "java.base/java.io=ALL-UNNAMED",
                    "--add-opens", "java.base/java.util=ALL-UNNAMED",
                )
            }
        }
    }
}

dependencies {

    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.lifecycle:lifecycle-livedata-ktx:2.7.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.7.0")
    implementation("androidx.navigation:navigation-fragment-ktx:2.9.8")
    implementation("androidx.navigation:navigation-ui-ktx:2.9.8")

    // Room (2.7+: KSP2/Kotlin-кодген; room-ktx слит в room-runtime)
    val room_version = "2.8.5"
    implementation("androidx.room:room-runtime:$room_version")
    ksp("androidx.room:room-compiler:$room_version")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.test:core:1.5.0")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
}

