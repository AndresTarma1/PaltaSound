# PaltaSound — guía para agentes

App de música estilo YouTube Music para escritorio. Kotlin + Compose Multiplatform (Desktop/JVM), ventana Nucleus/Tao, mpv para reproducción, SQLite vía SQLDelight.

## Comandos

- Compilar: gradlew :desktopApp:compileKotlin
- Tests JVM: gradlew :shared:jvmTest
- Smoke test de red (opt-in): definir PALTA_BOTGUARD_SMOKE_VIDEO_ID y correr BotGuardSabrSmokeTest.

## Ramas y worktrees

- PaltaSound/ → main. Es la rama de producción.
- PaltaSound-design/ → feature/design-studio-workspace (worktree separado).
- PaltaSound-playlists/ → respaldo en aa9415d67 (detached). No trabajar ahí.
- Una rama solo puede estar activa en un worktree a la vez. No cambiar de rama en un worktree con cambios sin commitear ajenos.

## Modo YouTube: DESHABILITADO hasta madurar

- AppMode.YOUTUBE, YouTubeHome y YouTubeWatch existen, pero el modo está desactivado a propósito: YouTubeWatch redirige al Home.
- No añadir features ahí ni reactivarlo sin una decisión explícita del usuario.
- El foco de producto es el modo Música.

## Design Studio: fuera de main hasta estar perfeccionado

- Vive en feature/design-studio-workspace. No fusionar a main hasta que el usuario lo dé por acabado.
- En main no debe haber entrada visible al editor. La personalización que sí llega a usuarios es la de Ajustes > Apariencia.

## Integridad de datos (no negociable)

- Una sincronización fallida o incompleta nunca debe borrar datos locales: ni playlists, ni canciones, ni descargas. Comprobar la respuesta antes de reconciliar.
- Cerrar sesión borra credenciales, no la biblioteca local.
- Los metadatos desconocidos no se convierten en '0 canciones'.

## RAM (conclusiones medidas, dic 2026)

- JVM en desarrollo: ~450 MiB residentes tras navegar. Nativo GraalVM: ~290 MiB.
- Probado sin ahorro repetible: precalentamiento, crossfade, caché GPU Skia, SerialGC, Xms32. No cambiar GC/heap basándose en una sola medición; repetir con instancias alternadas y el mismo recorrido antes de concluir.
- MPV ya se crea en el primer play (diferido a propósito).

## Estilo de trabajo

- Un commit por tema, mensajes en inglés tipo Conventional Commits.
- Verificar con compilación/tests antes de dar por hecho un cambio; nada de declarar ahorros o arreglos sin medirlos.
- No commitear assets de design/icon-concepts/ ni docs/screenshots/ sin que se pida expresamente.
