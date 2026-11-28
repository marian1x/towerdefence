// Ages of Siege game server: runs the shared :core simulation on the Raspberry Pi (Kotlin/JVM).
// It sits behind the Node relay (server/relay.mjs), which handles TLS, lobby keys and forwards "AOS1 GAME" connections.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    application
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11
    }
}

application {
    mainClass.set("com.marian1x.agesofsiege.server.MainKt")
    applicationName = "ages-of-siege-game"
}

dependencies {
    implementation(project(":core"))
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
}
