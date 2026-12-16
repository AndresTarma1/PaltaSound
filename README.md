<div align="center">

<img src="shared/src/commonMain/composeResources/drawable/PaltaSound.png" alt="PaltaSound" width="96">

# PaltaSound

### La música se queda contigo.

YouTube Music en una app de escritorio hecha para escuchar, descubrir y volver a tus canciones.

[Descargar](../../releases) · [Ver la app](#la-app-en-pantalla) · [Instalar desde código](#construir-desde-el-código) · [Reportar un problema](../../issues)

<br>

<img src="docs/readme/02-buscar.png" alt="PaltaSound: búsqueda y exploración de música" width="100%">

<sub>Una interfaz nativa que deja hablar a las carátulas.</sub>

</div>

---

<div align="center">

**Windows 10/11** &nbsp; / &nbsp; **Linux alpha** &nbsp; / &nbsp; **Kotlin + Compose Multiplatform** &nbsp; / &nbsp; **GPL-3.0**

</div>

## Música, de principio a fin

Desde el primer descubrimiento hasta la última canción de la cola: PaltaSound reúne búsqueda, biblioteca, reproducción, letras y descargas en una sola ventana. El color de la experiencia puede adaptarse a la portada que escuchas, y los controles permanecen a mano mientras navegas.

## La app en pantalla

Capturas reales de PaltaSound en Windows. El contenido musical y el color del tema cambian con cada sesión.

### 01 / Descubre

<table>
  <tr>
    <td width="50%"><img src="docs/readme/01-inicio.png" alt="Inicio de PaltaSound"><br><b>Inicio</b><br><sub>Recomendaciones, escuchado recientemente y música para volver a poner.</sub></td>
    <td width="50%"><img src="docs/readme/02-buscar.png" alt="Búsqueda de PaltaSound"><br><b>Buscar</b><br><sub>Novedades, canciones, artistas, álbumes y categorías para explorar.</sub></td>
  </tr>
</table>

### 02 / Hazla tuya

<table>
  <tr>
    <td width="50%"><img src="docs/readme/03-biblioteca.png" alt="Biblioteca de PaltaSound"><br><b>Biblioteca</b><br><sub>Playlists, álbumes, favoritos y descargas en un mismo lugar.</sub></td>
    <td width="50%"><img src="docs/readme/10-playlist.png" alt="Detalle de una playlist"><br><b>Playlists</b><br><sub>Tu selección, sus canciones y sus controles de reproducción.</sub></td>
  </tr>
</table>

<table>
  <tr>
    <td width="50%"><img src="docs/readme/07-album.png" alt="Detalle de un álbum"><br><b>Álbumes</b><br><sub>Portada, lista de canciones y acceso directo a escuchar.</sub></td>
    <td width="50%"><img src="docs/readme/09-artista.png" alt="Página de artista"><br><b>Artistas</b><br><sub>Una vista amplia para entrar en su música.</sub></td>
  </tr>
</table>

### 03 / Dale play

<img src="docs/readme/04-reproductor.png" alt="Reproductor expandido de PaltaSound" width="100%">

<div align="center"><sub>La música al centro. Portada grande, controles claros y una interfaz que responde a lo que suena.</sub></div>

<br>

<table>
  <tr>
    <td width="50%"><img src="docs/screenshots/06-lyrics.png" alt="Letras sincronizadas en PaltaSound"><br><b>Letras</b><br><sub>Sigue la canción línea por línea cuando hay letras disponibles.</sub></td>
    <td width="50%"><img src="docs/readme/06-cola.png" alt="Cola de reproducción de PaltaSound"><br><b>Cola</b><br><sub>Mira lo que sigue y controla la sesión sin perder el contexto.</sub></td>
  </tr>
</table>

### 04 / A tu manera

<img src="docs/readme/08-ajustes.png" alt="Ajustes de apariencia de PaltaSound" width="100%">

<div align="center"><sub>Apariencia, navegación, accesibilidad, audio y reproducción: ajusta la app a tu forma de escuchar.</sub></div>

### 05 / Comparte la sesión

<img src="docs/readme/11-escuchar-juntos.png" alt="Panel de Escuchar juntos con opciones para crear o unirse a una sala" width="100%">

<div align="center"><sub>Crea una sala o únete con un código para escuchar en sincronía con tus amigos.</sub></div>

## Lo esencial

| Escuchar | Explorar | Personalizar |
|:---|:---|:---|
| Reproducción nativa con MPV | Búsqueda de canciones, álbumes y artistas | Temas y colores desde la carátula |
| Letras sincronizadas | Biblioteca local y playlists | Modo oscuro, AMOLED y opciones de apariencia |
| Descargas para escuchar sin conexión | Historial y recomendaciones | Ecualizador y calidad configurable |
| Cola y controles multimedia | Escuchar juntos en salas sincronizadas | Atajos e integración con el escritorio |

## Descargar

Ve a la [página de versiones](../../releases) y descarga el instalador más reciente para **Windows**. Es la plataforma principal y el paquete incluye las dependencias de reproducción.

> [!NOTE]
> Linux está en fase **alpha**. La reproducción, el empaquetado y algunas integraciones de escritorio aún pueden presentar fallos.

En Linux, instala `mpv`, `libmpv` y `yt-dlp` con el gestor de paquetes de tu distribución:

```bash
# Debian / Ubuntu
sudo apt install mpv libmpv2 yt-dlp

# Fedora
sudo dnf install mpv-libs yt-dlp

# Arch
sudo pacman -S mpv yt-dlp
```

El icono de bandeja puede necesitar `libayatana-appindicator3` o `libappindicator3`.

## Construir desde el código

Necesitas **JDK 21 o superior**. Se recomienda [JetBrains Runtime](https://github.com/JetBrains/JetBrainsRuntime).

```bash
./gradlew :desktopApp:run
./gradlew :desktopApp:packageDistributionForCurrentOS
```

| Componente | Tecnología |
|---|---|
| Interfaz | Kotlin · Compose Multiplatform · Material 3 |
| Ventana | Nucleus / Tao |
| Audio | MPV / libmpv |
| Persistencia | SQLDelight · DataStore |
| Red | Ktor · OkHttp · cliente innertube |

El cliente `innertube/` se mantiene como subtree adaptado desde [Metrolist](https://github.com/MetrolistGroup/Metrolist). Consulta la [guía de sincronización](docs/innertube-sync.md).

## Código abierto

PaltaSound es un proyecto [GPL-3.0](LICENSE) inspirado en [Metrolist](https://github.com/MetrolistGroup/Metrolist). Si encuentras un fallo o tienes una idea, abre un [issue](../../issues). Las contribuciones son bienvenidas.

<div align="center">

<sub>Hecho para quienes siempre tienen una canción sonando.</sub>

</div>
