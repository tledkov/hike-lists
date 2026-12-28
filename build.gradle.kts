// Top-level build file where you can add configuration options common to all sub-projects/modules.
// AGP 9: Kotlin-поддержка встроена (KGP 2.2.10 по умолчанию), плагин
// org.jetbrains.kotlin.android и kapt не нужны.
plugins {
    id("com.android.application") version "9.5.0" apply false
    id("com.google.devtools.ksp") version "2.3.16" apply false
    id("androidx.navigation.safeargs.kotlin") version "2.9.8" apply false
    // Экспорт схемы Room в app/schemas (нужен для тестов миграций).
    id("androidx.room") version "2.8.5" apply false
}