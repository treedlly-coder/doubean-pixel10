

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.compose) apply false
}

tasks.register("clean").configure{
    delete(rootProject.layout.buildDirectory)
}
