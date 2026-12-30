buildscript {
    repositories {
        google()
        // Google-hosted mirror avoids Maven Central rate limiting in CI.
        maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2") }
        mavenCentral()
        gradlePluginPortal()
    }

    // AGP brings these libraries onto the build-tool classpath. Keep the
    // patched compatible versions there; they are not app runtime dependencies.
    configurations.classpath {
        resolutionStrategy.eachDependency {
            // DependencyResolveDetails.requested is the requested module selector.
            when {
                requested.group == "org.bouncycastle" &&
                    requested.name in setOf("bcprov-jdk18on", "bcpkix-jdk18on", "bcutil-jdk18on") ->
                    useVersion("1.85")
                requested.group == "io.netty" &&
                    requested.name.startsWith("netty-") &&
                    !requested.name.startsWith("netty-tcnative-") ->
                    useVersion("4.1.137.Final")
                requested.group == "com.google.guava" && requested.name == "guava" ->
                    useVersion("33.7.2-jre")
                requested.group == "com.google.protobuf" && requested.name == "protobuf-java" ->
                    useVersion("3.25.5")
            }
        }
    }

    dependencies {
        classpath("com.android.tools.build:gradle:9.6.0")
        // Explicitly pin the built-in Kotlin compiler/plugin version selected by AGP 9.6.
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.0")
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.0.21")
    }
}
