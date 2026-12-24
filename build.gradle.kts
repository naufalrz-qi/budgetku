// Daftar plugin untuk seluruh proyek. "apply false" artinya hanya didaftarkan di sini,
// lalu dipakai di app/build.gradle.kts.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room3) apply false
}
