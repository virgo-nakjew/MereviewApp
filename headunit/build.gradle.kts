// Desktop head unit: displays Mereview projection with touch, keys, audio, microphone and simulated driving.
plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}
kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

application {
    mainClass.set("net.prototux.aare.headunit.MainKt")
    applicationName = "mereview-headunit"
    applicationDefaultJvmArgs = listOf("-Xmx384m", "-Dsun.java2d.opengl=false")
}

dependencies {
    implementation(project(":aap"))
    testImplementation(libs.junit)
}
