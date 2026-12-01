// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.spotless)
}

// One code style for all Kotlin, including build scripts. See docs/build-and-release.md.
spotless {
    kotlin {
        target("**/*.kt")
        targetExclude("**/build/**")
        ktfmt(libs.versions.ktfmt.get()).kotlinlangStyle()
    }
    kotlinGradle {
        target("**/*.gradle.kts")
        targetExclude("**/build/**")
        ktfmt(libs.versions.ktfmt.get()).kotlinlangStyle()
    }
}

// The standard check. Each module adds its checks by type, so a new module is never skipped.
val standardCheck =
    tasks.register("standardCheck") {
        group = "verification"
        description =
            "Runs the format check, JVM tests, lint, and device test compile in every module."
        dependsOn("spotlessCheck")
    }

subprojects {
    val modulePath = path
    var covered = false
    fun addChecks(vararg names: String) {
        covered = true
        standardCheck.configure { dependsOn(names.map { "$modulePath:$it" }) }
    }
    pluginManager.withPlugin("com.android.base") {
        addChecks("testDebugUnitTest", "lintDebug", "compileDebugAndroidTestKotlin")
    }
    pluginManager.withPlugin("java") { addChecks("test") }
    afterEvaluate {
        check(covered || childProjects.isNotEmpty()) {
            "standardCheck does not know how to check $modulePath. Add its module type in the root build.gradle.kts."
        }
    }
}
