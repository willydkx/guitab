plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "io.github.willydkx.guitab"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.willydkx.guitab"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "1.3.2"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // NewPipeExtractor usa APIs de Java 11 que en Android < 13 hay que traer con desugaring
        isCoreLibraryDesugaringEnabled = true
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions { unitTests.all { it.systemProperty("guitab.red", System.getProperty("guitab.red") ?: "0"); it.testLogging { showStandardStreams = true } } }
    packaging { resources.excludes += setOf("META-INF/*.md", "META-INF/LICENSE*", "META-INF/NOTICE*") }
}

// La página es la misma que la del programa de escritorio: se copia de ../index.html en cada compilación
val copiarPagina by tasks.registering(Copy::class) {
    from(rootProject.file("../index.html"))
    into(layout.projectDirectory.dir("src/main/assets"))
    // y el modelo de IA de acordes (se baja con tools/bajar_nn.py)
    from(rootProject.file("../nn")) { into("nn") }
}
tasks.named("preBuild") { dependsOn(copiarPagina) }

dependencies {
    implementation("com.github.teamnewpipe:NewPipeExtractor:v0.27.1")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.4")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303") // org.json real en las pruebas (el de android.jar está vacío)
}
