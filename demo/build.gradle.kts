plugins {
    application
}

val javaRelease: String = providers.gradleProperty("javaRelease").get()
val javafxVersion: String = providers.gradleProperty("javafxVersion").get()

// Приложение само выбирает платформу JavaFX — библиотека её не поставляет.
val javafxPlatform: String = when {
    System.getProperty("os.name").startsWith("Win") -> "win"
    System.getProperty("os.name").startsWith("Mac") && System.getProperty("os.arch") == "aarch64" -> "mac-aarch64"
    System.getProperty("os.name").startsWith("Mac") -> "mac"
    else -> "linux"
}

dependencies {
    implementation(project(":library"))
    listOf("javafx-base", "javafx-graphics", "javafx-controls").forEach {
        implementation("org.openjfx:$it:$javafxVersion:$javafxPlatform")
    }
}

java {
    // Версию компиляции и запуска примера задаёт тулчейн, а не JVM самого Gradle.
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(javaRelease.toInt()))
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(javaRelease.toInt())
}

application {
    mainModule.set("by.gdev.navigationfx.demo")
    mainClass.set("by.gdev.navigationfx.demo.DemoApp")
    // JavaFX 25 грузит нативные библиотеки через System::load, и JDK 25 требует явного разрешения.
    applicationDefaultJvmArgs = listOf("--enable-native-access=javafx.graphics")
}
