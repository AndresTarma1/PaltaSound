import dev.nucleusframework.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlin.serialization)
    id("dev.nucleusframework") version "3.0.7"

}


kotlin {
    jvmToolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

dependencies {
    implementation(project(":shared"))
    val nucleusVersion = "3.0.7"



    implementation("dev.nucleusframework:nucleus.nucleus-application:${nucleusVersion}")
    implementation("dev.nucleusframework:nucleus.updater-runtime:${nucleusVersion}")
    implementation("dev.nucleusframework:nucleus.window-runtime:${nucleusVersion}")
    implementation("dev.nucleusframework:nucleus.window-material3:${nucleusVersion}")
    implementation("dev.nucleusframework:nucleus.graalvm-runtime:${nucleusVersion}")
    // Add only the modules you need:
    implementation("dev.nucleusframework:nucleus.notification-common:${nucleusVersion}")
    implementation("dev.nucleusframework:nucleus.global-hotkey:${nucleusVersion}")
    implementation("dev.nucleusframework:nucleus.media-control:${nucleusVersion}")
    implementation("dev.nucleusframework:nucleus.system-color:${nucleusVersion}")
    implementation("dev.nucleusframework:nucleus.autolaunch:${nucleusVersion}")

    implementation("dev.nucleusframework:nucleus.tray:${nucleusVersion}")


    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.materialIconsExtended)
    implementation(libs.compose.ui)
    implementation(libs.compose.components.resources)
    implementation(libs.compose.uiToolingPreview)
    implementation(libs.androidx.lifecycle.viewmodelCompose)
    implementation(libs.androidx.lifecycle.runtimeCompose)


    implementation(libs.koin.core)
    implementation(libs.koin.compose.viewmodel)

    implementation(libs.decompose)
    implementation(libs.decompose.compose)
    implementation(libs.decompose.compose.experimental)

    implementation(libs.kotlinx.serialization.core)

    implementation(libs.coil.compose.get().toString()) {
        exclude(group = "org.jetbrains.skiko")
    }
    implementation(libs.coil.network.ktor3.get().toString()) {
        exclude(group = "org.jetbrains.skiko")
    }

    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.cio)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.json)
    // Discord Rich Presence: gateway websocket propio (OAuth PKCE, sin IPC nativo).
    implementation(libs.ktor.client.websockets)

    implementation(libs.materialKolor)
    implementation(libs.kmpalette.core)
    implementation(libs.kmpalette.network)
    implementation(libs.kmpalette.extensions.file)


    implementation(libs.reorderable)

    implementation(libs.heze)
    implementation(libs.heze.blur)
    implementation(libs.heze.blur.materials)
    implementation(libs.heze.glass)
    implementation(libs.heze.glass.material3)


    implementation(libs.composeSettings.ui)
    implementation(libs.composeSettings.ui.expressive)
    implementation(libs.composeSettings.ui.extended)



    testImplementation(libs.kotlin.test)

    implementation(compose.desktop.currentOs) {
        exclude(group = "org.jetbrains.compose.material")
    }
    implementation(libs.jnativehook)

    implementation(libs.jna)
    implementation(libs.jna.platform.jpms)

    implementation(libs.jewel.ui.standalone)
    implementation(libs.jewel.ui.decorated.window)

    // Widgets Compose dentro de la barra de tareas de Windows (solo desktop/JVM)
    implementation("uk.kulikov:compose-windows-taskbar:0.1.0")
}

// Jewel trae el fork de coroutines de JetBrains (`org.jetbrains.intellij.deps.kotlinx`,
// via icons-api de la plataforma IntelliJ) con OTRO groupId, asi que Gradle no lo ve como
// conflicto y AMBOS jars viajan en el app-image: el viejo (1.10.2-intellij-1, sin
// `runBlockingK`) ordena primero en el classpath de jpackage y la app muere al arrancar
// con NoSuchMethodError. Se excluye el fork: la API la cubre el oficial 1.11.0, mas nuevo.
// Si reaparece otro modulo del fork, mirar el arbol (`:desktopApp:dependencies
// --configuration runtimeClasspath`) y ampliar la exclusion.
configurations.all {
    exclude(group = "org.jetbrains.intellij.deps.kotlinx", module = "kotlinx-coroutines-core-jvm")
}

// BouncyCastle (vía PipePipeExtractor) firma sus jars: al fusionarlos en el
// uber-jar las firmas quedan inválidas y native-image muere con
// "Invalid signature file digest for Manifest main attributes".
// Se excluyen (práctica estándar: nadie debe distribuir .SF/.DSA/.RSA
// fusionados; el proveedor JCE funciona igual sin ellas desde Java 9).
tasks.withType<org.gradle.jvm.tasks.Jar>().configureEach {
    exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/*.EC")
}


nucleus.application {
    mainClass = "example.nucleus.MainKt"
    // Optimizaciones runtime de Nucleus (master + per-knob). SerialGC se deja
    // fuera a propósito: el colector explícito ganaría al G1 tuneado de jvmArgs.
    // mallocArenas solo actúa en Linux (glibc); compactHeap no añade nada porque
    // ya fijamos -Xms/-Xmx. En Windows aportan idleGc (GC al minimizar) y
    // partialRedraw (solo repinta lo cambiado en Tao) + singleJar.
    nucleusOptimization = true
    nucleusOptimization {
        serialGc = false
        // lastJdk descargaría el último feature release (JDK 27) para
        // empaquetar/ejecutar: ni lo necesitamos ni hay red para ello en este
        // entorno. Se sigue usando el toolchain del proyecto.
        lastJdk = false
        // singleJar fusiona los JARs del runtime en uno solo y arrastra las
        // firmas .SF/.DSA de BouncyCastle (PipePipeExtractor) → la JVM aborta
        // con "Invalid signature file digest". Las exclusiones de las tareas
        // Jar propias no cubren la fusión del plugin.
        singleJar = false
    }
    jvmArgs(
        "-Xms64m", "-Xmx384m",
        "-XX:+UseG1GC",
        "-XX:MaxGCPauseMillis=100",
        "-XX:G1PeriodicGCInterval=30000",
        "-XX:G1PeriodicGCSystemLoadThreshold=0.0",
        "-XX:+UseStringDeduplication",
        "-XX:MinHeapFreeRatio=10",
        "-XX:MaxHeapFreeRatio=20",
        "-XX:MaxDirectMemorySize=128m",
        "-XX:TrimNativeHeapInterval=5000",
        "-XX:MaxMetaspaceSize=192m",
        "-XX:CompressedClassSpaceSize=96m",
        "-XX:ReservedCodeCacheSize=96m",
        "-XX:ActiveProcessorCount=4",
        "-XX:-UsePerfData",
        "-Xss1m",
        "-Dkotlinx.coroutines.io.parallelism=16",
        "-Dskiko.gpu.resourceCacheLimit=16M",
    )


    // ── Build release con ProGuard (shrink + optimize + obfuscate) ──
    // Como el Lab: recorta clases no alcanzadas (menos metaspace/JIT), con las
    // consumer rules de cada librería + reglas propias abajo. Solo empaquetado
    // release (createReleaseDistributable / CI), nunca `run` en dev.
    buildTypes {
        release {
            proguard {
                isEnabled = true
                // optimize=false: el optimizador de ProGuard aborta con
                // NegativeStackSizeException en bytecode Kotlin complejo
                // (innertube ArtistPage$Companion). El shrink+obfuscate es lo
                // que recorta metaspace/RAM; el optimize era extra.
                optimize = false
                obfuscate = true
                consumerRules = true
                configurationFiles.from(project.file("proguard-rules.pro"))
            }
        }
    }

    nativeDistributions {
        // Cache AOT de Leyden para arranque rapido en JVM. Con `-PaotCache=false` se omite
        // (no hay training ni app.aot): util para iterar el instalador en local sin pagar el
        // training, y como via de escape si el training graba mas clases de las que caben en
        // la region `ro` ("Unable to allocate from 'ro' region"). Por defecto ON para release.
        enableAotCache = findProperty("aotCache") != "false"
        appName = "PaltaSound"
        packageName = "PaltaSound"
        packageVersion = "0.9.3"
        vendor = "Tarma"
        homepage = "https://github.com/AndresTarma1/PaltaSound"

        targetFormats(TargetFormat.Nsis, TargetFormat.Deb, TargetFormat.Rpm)

        windows {
            upgradeUuid = "4A2F8B6C-1D3E-4F5A-B7C8-9D0E1F2A3B4C"
            menu = true
            iconFile.set(project.file("src/icons/PaltaSound.ico"))
            // NSIS (EXE): instalador asistido con página de licencia GPL-3.0 y elección de carpeta.
            nsis {
                oneClick = false
                allowToChangeInstallationDirectory = true
                license = rootProject.file("LICENSE")
                perMachine = true
            }
        }

        linux {
            iconFile.set(project.file("src/icons/PaltaSound.png"))
            debMaintainer = "Andres Tarma <andrestormenta1@gmail.com>"
            // libmpv se carga en runtime vía FFM (dlopen), por lo que el empaquetador no lo
            // detecta como dependencia automática. Debian/Ubuntu modernos traen libmpv2; los
            // anteriores, libmpv1. En RPM el paquete se llama mpv-libs (Fedora/RHEL) o libmpv2 (openSUSE).
            // electron-builder reemplaza sus dependencias base si se declara depends explícitamente,
            // así que conservamos las de escritorio (GTK, notificaciones, NSS, AT-SPI, secret...) y
            // añadimos libmpv al final.
            debDepends = listOf(
                "libgtk-3-0",
                "libnotify4",
                "libnss3",
                "libxss1",
                "libxtst6",
                "xdg-utils",
                "libatspi2.0-0",
                "libuuid1",
                "libsecret-1-0",
                "libmpv2 | libmpv1",
                // rustypipe-botguard (sidecar BotGuard) enlaza dinamicamente OpenSSL 3.
                "libssl3 | libssl3t64",
            )
            rpmRequires = listOf(
                "gtk3",
                "libnotify",
                "nss",
                "libXScrnSaver",
                "xdg-utils",
                "at-spi2-core",
                "(libXtst or libXtst6)",
                "(libuuid or libuuid1)",
                "(mpv-libs or libmpv2)",
                // rustypipe-botguard (sidecar BotGuard) enlaza dinamicamente OpenSSL 3.
                "(openssl-libs or libopenssl3)",
            )
            // electron-builder pierde el bit +x de rustypipe-botguard al copiar recursos; el
            // postinst lo restaura (además la app tiene respaldo copiándolo a la caché).
            afterInstall.set(project.file("packaging/linux/after-install.sh"))
        }

        includeAllModules = true
        appResourcesRootDir.set(project.layout.projectDirectory.dir("../mpv-resources"))
    }

    // ── GraalVM Native Image ──────────────────────────────────────────
    // Binario nativo CON QuickJS (único motor; GraalJS/Truffle ya no está en el proyecto).
    // Nucleus genera los metadatos de reflexión/recursos/JNI automáticamente (5 niveles) y
    // descarga GraalVM CE. Windows usa packageGraalvmNsis; Linux, packageGraalvmDeb/Rpm.
    // graalvm-check.yml valida Windows y Linux con createGraalvmNativeDistributable.
    // Tareas: packageGraalvmNative, createGraalvmNativeDistributable, runGraalvmNative,
    // runWithNativeAgent.
    graalvm {
        isEnabled = true
        // Mismo nombre que el launcher JVM (PaltaSound): la migracion JVM -> nativo
        // reemplaza el paquete en el mismo sitio (/opt/PaltaSound/PaltaSound en Linux,
        // PaltaSound.exe en Windows), de modo que el relanzamiento y los accesos
        // directos/autostart siguen apuntando a una ruta valida. El paquete Debian/RPM
        // sigue siendo "paltasound" (se normaliza desde el package.json interno).
        imageName = "PaltaSound"
        // Toolchain fijado para que todos los builds del CI (base y bloques de
        // optimizacion) comparen con la misma version. El log del build registra
        // "[graalvm] GraalVM Community Edition <version> ..." al resolverlo.
        toolchain {
            distribution = dev.nucleusframework.desktop.application.dsl.GraalvmDistribution.COMMUNITY
            version = "25i6"
        }
        buildArgs.add("--initialize-at-build-time=org.slf4j")
        buildArgs.add("-H:IncludeResources=thumbbar/.*")
        // 126m: según el log -XX:+PrintGC el pico observado fue ~90 MiB antes de GC y
        // ~53 MiB de vivos tras un pico; 126m deja margen sin acercarse al techo.
        // Es un techo por defecto (se puede sobrescribir con -Xmx al lanzar).
        maxHeapSize = "126m"
        // Diagnóstico en Windows (opt-in; no entra en release): habilita heapdump en caliente (jcmd), JFR local y NMT en el binario.
        // Uso: ./gradlew :desktopApp:createGraalvmNativeDistributable -PgraalDiagnostics=true
        if (findProperty("graalDiagnostics") == "true") {
            buildArgs.add("--enable-monitoring=heapdump,jfr,nmt,jcmd")
        }
        // La metadata de analisis estatico de Nucleus enumera nativos de todas las
        // plataformas (sqlite, JNA, JFFI, JNativeHook, QuickJS, Skiko, Nucleus...).
        // En Windows solo hacen falta los de x64; excluir el resto reduce el exe.
        if (System.getProperty("os.name").lowercase().contains("windows")) {
            buildArgs.add("-H:ExcludeResources=^com/github/kwhat/jnativehook/lib/(?!windows/x86_64/).*")
            buildArgs.add("-H:ExcludeResources=^com/sun/jna/(?!win32-x86-64/).*")
            buildArgs.add("-H:ExcludeResources=^jni/(?!windows_x64/libquickjs\\.dll$|x86_64-Windows/jffi-1\\.2\\.dll$).*")
            buildArgs.add("-H:ExcludeResources=^libskiko-(linux|macos)-.*")
            buildArgs.add("-H:ExcludeResources=^skiko-windows-arm64\\.dll$")
            buildArgs.add("-H:ExcludeResources=^nucleus/native/(?!win32-x64/).*")
            buildArgs.add("-H:ExcludeResources=^org/sqlite/native/(?!Windows/x86_64/).*")
            buildArgs.add("-H:ExcludeResources=^win32-x86/libSMTCAdapter\\.dll$")
        }
    }

    // Los recursos de runtime a veces no se propagan desde appResources al app-image
    // GraalVM (especialmente en un checkout limpio). Se copian explícitamente antes de
    // empaquetar; cada host registra solo los suyos para no mezclar DLLs con .so.
    val graalvmOutputDir = layout.buildDirectory.dir("compose/binaries/main/graalvm-app/PaltaSound")
    val hostOsName = System.getProperty("os.name").lowercase()
    if (hostOsName.contains("windows")) {
        val windowsRuntimeResources = rootProject.file("mpv-resources/windows")
        tasks.register<Copy>("copyWindowsRuntimeResourcesGraalvm") {
            description = "Copiamos el runtime de Windows necesario para GraalVM"
            from(windowsRuntimeResources) {
                include("libmpv-2.dll", "yt-dlp.exe", "rustypipe-botguard.exe")
            }
            into(graalvmOutputDir)
        }
        tasks.matching { it.name == "packageGraalvmNative" }.configureEach {
            finalizedBy("copyWindowsRuntimeResourcesGraalvm")
        }
        tasks.matching { it.name.startsWith("packageGraalvm") && it.name.contains("Distribution") }.configureEach {
            dependsOn("copyWindowsRuntimeResourcesGraalvm")
        }
        tasks.matching { it.name == "packageGraalvmMsi" || it.name == "packageGraalvmNsis" }.configureEach {
            dependsOn("copyWindowsRuntimeResourcesGraalvm")
        }
    }
    if (hostOsName.contains("linux")) {
        tasks.register<Copy>("copyLinuxRuntimeResourcesGraalvm") {
            description = "Copia el sidecar BotGuard de Linux al app-image GraalVM"
            from(rootProject.file("mpv-resources/linux")) {
                include("rustypipe-botguard")
            }
            into(graalvmOutputDir)
            doLast {
                val botguard = graalvmOutputDir.get().asFile.resolve("rustypipe-botguard")
                if (botguard.exists() && !botguard.setExecutable(true, false)) {
                    logger.warn("No se pudo marcar ejecutable ${botguard.absolutePath}")
                }
            }
        }
        tasks.matching { it.name == "packageGraalvmNative" }.configureEach {
            finalizedBy("copyLinuxRuntimeResourcesGraalvm")
        }
        tasks.matching { it.name.startsWith("packageGraalvm") && it.name.contains("Distribution") }.configureEach {
            dependsOn("copyLinuxRuntimeResourcesGraalvm")
        }
        tasks.matching { it.name == "packageGraalvmDeb" || it.name == "packageGraalvmRpm" }.configureEach {
            dependsOn("copyLinuxRuntimeResourcesGraalvm")
        }
    }

}
