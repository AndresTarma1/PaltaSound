<div align="center">

<img src="shared/src/commonMain/composeResources/drawable/PaltaSound.png" alt="Icono de PaltaSound" width="88">

# PaltaSound

### Tu música merece su propio espacio.

Una app de escritorio para explorar YouTube Music, escuchar sin distracciones y hacer tuya cada sesión.

[**Descargar para Windows**](../../releases) &nbsp;·&nbsp; [Ver capturas](#una-app-para-quedarte) &nbsp;·&nbsp; [Explorar el código](#construir-desde-el-código)

<br>

![PaltaSound mostrando la pantalla de artista](docs/screenshots/artist-screen.png)

<sub>Una ventana, todo el universo de tu música.</sub>

</div>

---

<div align="center">

**WINDOWS 10/11** &nbsp;·&nbsp; **LINUX ALPHA** &nbsp;·&nbsp; **CÓDIGO ABIERTO**

</div>

## Una app para quedarte

PaltaSound lleva la experiencia musical a una ventana nativa. Busca lo que te gusta, descubre algo nuevo y sigue escuchando mientras haces otras cosas. La interfaz cambia de color con la portada que está sonando.

<table>
  <tr>
    <td width="50%"><img src="docs/screenshots/search.png" alt="Búsqueda de música y géneros"><br><b>Descubre sin perder el ritmo</b><br><sub>Canciones, artistas, álbumes y estados de ánimo en un mismo lugar.</sub></td>
    <td width="50%"><img src="docs/screenshots/library.png" alt="Biblioteca musical"><br><b>Una biblioteca que se siente tuya</b><br><sub>Playlists, favoritos, artistas y descargas siempre a mano.</sub></td>
  </tr>
</table>

### Dale play. Quédate en la música.

![Reproductor de PaltaSound con letras sincronizadas](docs/screenshots/nowplaying-queue.png)

<div align="center"><sub>Portadas grandes, letras sincronizadas y una cola que puedes controlar.</sub></div>

<br>

<table>
  <tr>
    <td width="50%"><img src="docs/screenshots/album-screen.png" alt="Vista de un álbum"><br><b>Álbumes para recorrer</b><br><sub>Del arte de portada a cada canción, sin salir de la app.</sub></td>
    <td width="50%"><img src="docs/screenshots/playlist-screen.png" alt="Vista de una playlist"><br><b>Playlists a tu manera</b><br><sub>Organiza y vuelve a encontrar lo que quieres escuchar.</sub></td>
  </tr>
</table>

## Lo que hace especial a PaltaSound

| | |
|---|---|
| **Audio nativo** | Reproducción con MPV y calidad de streaming configurable. |
| **Letras que acompañan** | Letras sincronizadas con resaltado durante la reproducción. |
| **A tu gusto** | Tema dinámico basado en la carátula, opciones de apariencia y ecualizador de cinco bandas. |
| **Tu música, incluso sin conexión** | Descargas, caché y biblioteca local persistente. |
| **Escuchar juntos** | Salas para compartir una sesión sincronizada con amigos. |
| **Hecha para escritorio** | Integración con bandeja, controles multimedia y atajos globales. |

## Empieza a escuchar

Descarga el instalador más reciente desde [Releases](../../releases). **Windows es la plataforma principal.** El instalador incluye las dependencias de reproducción necesarias.

> [!NOTE]
> Linux está en fase **alpha**. Puede haber fallos de reproducción, empaquetado e integración con el escritorio.

En Linux, instala `mpv`, `libmpv` y `yt-dlp` con el gestor de paquetes de tu distribución. En Debian o Ubuntu:

```bash
sudo apt install mpv libmpv2 yt-dlp
```

En Fedora: `sudo dnf install mpv-libs yt-dlp`. En Arch: `sudo pacman -S mpv yt-dlp`. El icono de bandeja puede requerir `libayatana-appindicator3` o `libappindicator3`.

## Construir desde el código

Necesitas **JDK 21 o superior**. Recomendamos [JetBrains Runtime](https://github.com/JetBrains/JetBrainsRuntime).

```bash
# Ejecutar la app
./gradlew :desktopApp:run

# Crear el paquete para el sistema actual
./gradlew :desktopApp:packageDistributionForCurrentOS
```

| Área | Tecnología |
|---|---|
| Interfaz | Kotlin · Compose Multiplatform · Material 3 |
| Ventana | Nucleus / Tao |
| Audio | MPV / libmpv |
| Datos | SQLDelight · DataStore |
| Red | Ktor · OkHttp · cliente innertube |

El cliente `innertube/` se mantiene como subtree adaptado desde [Metrolist](https://github.com/MetrolistGroup/Metrolist). Consulta la [guía de sincronización](docs/innertube-sync.md).

## Un proyecto abierto

PaltaSound está inspirado en [Metrolist](https://github.com/MetrolistGroup/Metrolist) y se distribuye bajo [GPL-3.0](LICENSE). Puedes [reportar un problema](../../issues), proponer una idea o enviar un pull request.

<div align="center">

<sub>Hecho con Kotlin, Compose y mucho amor por la música.</sub>

</div>
