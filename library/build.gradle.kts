plugins {
    `java-library`
    `maven-publish`
}

val javaRelease: String = providers.gradleProperty("javaRelease").get()
val javafxVersion: String = providers.gradleProperty("javafxVersion").get()

// Gradle не читает профили ОС из pom JavaFX, поэтому платформенный jar берут явным классификатором.
val javafxPlatform: String = when {
    System.getProperty("os.name").startsWith("Win") -> "win"
    System.getProperty("os.name").startsWith("Mac") && System.getProperty("os.arch") == "aarch64" -> "mac-aarch64"
    System.getProperty("os.name").startsWith("Mac") -> "mac"
    else -> "linux"
}

// Модули JavaFX, которые нужны для компиляции модуля by.gdev.navigationfx.
val javafxModules = listOf("javafx-base", "javafx-graphics", "javafx-controls")
fun javafxCoordinates(module: String) = "org.openjfx:$module:$javafxVersion:$javafxPlatform"

dependencies {
    // JavaFX остаётся зависимостью приложения: библиотека не выбирает платформу за потребителя
    // и не навязывает свою версию, поэтому в публикуемый pom она не попадает.
    javafxModules.forEach { compileOnly(javafxCoordinates(it)) }

    javafxModules.forEach { testImplementation(javafxCoordinates(it)) }

    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    // Версию компиляции и тестов задаёт тулчейн, а не та JVM, на которой запущен сам Gradle.
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(javaRelease.toInt()))
    }
    withSourcesJar()
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(javaRelease.toInt())
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // Тесты запускаются вне модуля JavaFX (своего module-info у них нет), поэтому разрешение глобальное.
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

publishing {
    publications {
        create<MavenPublication>("library") {
            from(components["java"])
            // Координаты публикации: by.gdev:NavigationFX, а не имя модуля Gradle.
            artifactId = "NavigationFX"
        }
    }
}
