# Changelog

Todas las versiones de PaltaSound. Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/).

## [0.9.3] - 2026-12-27

### Migración JVM -> Native Image

- **Si vienes de la variante JVM** (0.9.2 o anterior), esta versión ya solo se publica como imagen nativa de GraalVM. Descarga el instalador nativo de tu sistema (Windows: `paltasound-0.9.3-win-x64-nsis.exe`; Linux: `paltasound-0.9.3-linux-amd64.deb` o `paltasound-0.9.3-linux-x86_64.rpm`) e instálalo encima: reemplaza la instalación JVM y conserva todos tus datos (biblioteca, playlists, ajustes, temas y descargas). En Windows se mantiene `PaltaSound.exe`; en Linux el paquete sigue siendo `paltasound` y el lanzador `/opt/PaltaSound/PaltaSound`. Si el instalador falla o se cancela, la versión JVM sigue funcionando.

### Añadido

- **Temas como archivos JSON, creador integrado y variantes**: Ajustes > Apariencia incorpora una galería de temas `.theme` con recarga en caliente al editar el archivo y validación tolerante a BOM (rechaza esquemas más nuevos). Incluye creador de temas con vista previa en vivo, edición inline de tokens de color con resaltado de los componentes afectados, overrides expertos por token y variantes de color por archivo. Los archivos de tema solo modifican la sección de color: no cambian rail, MiniPlayer, barra de progreso, tipografía, movimiento ni Liquid Glass.
- **MiniPlayer con título y artistas clicables**: el título abre el álbum (si existe) y cada artista abre su página, con subrayado solo al pasar sobre texto navegable; los textos sin destino no muestran cursor ni acción.
- **Nombre de la app configurable en la barra de título**: nuevo interruptor en Sistema > Aplicación > Ventana para mostrar u ocultar «PaltaSound» junto a los controles de navegación, persistente entre arranques.
- **Vídeo fullscreen para canciones con vídeo**: en Now Playing aparece un botón de pantalla completa cuando la canción es un vídeo de YouTube. Al pulsarlo entra un overlay de vídeo con transición compartida desde la portada (el mismo sharedBounds de MiniPlayer ↔ Now Playing) y la ventana se coloca en pantalla completa o maximizada según el ajuste (también alternable desde los controles con F o el botón de modo). Busca y reproduce el vídeo con DASH local, SABR o yt-dlp, pausa la música y la reanuda en la posición del vídeo al salir. La barra de controles reutiliza los componentes de la app (PlayerSeekBar, PlayerVolumeVertical, PButtonIcon) con play/pausa, anterior/siguiente, volumen, tiempo y salida; incluye auto-ocultado del chrome y libera libmpv, la textura D3D11, proxies y temporales al cerrar o fallar (retry reinicializa). Se añade el ajuste Reproducción > Now Playing > Vídeo para activar/desactivar el vídeo y elegir el modo de ventana.
- **Resolución de vídeo robusta para canciones**: el vídeo fullscreen usa ahora la misma cadena de clientes/PoToken/cookies que la reproducción de audio (VISIONOS + clientes alternativos con sesión) antes de recurrir a DASH local, SABR o yt-dlp. Si el vídeo exacto de la canción no está disponible en esos clientes, busca otro vídeo de la misma canción en YouTube por título/artista y prueba candidatos ordenados por coincidencia y duración. Incluye smoke test opt-in (`PALTA_SONG_VIDEO_SMOKE_VIDEO_ID`).
- **Reproductor de vídeo Expressive, calidad y búsqueda sin pausa**: mientras se busca/resuelve el vídeo la música sigue sonando y solo se pausa al arrancar el vídeo, sincronizando la posición con el audio. Los controles se rediseñan en clave Material 3 Expressive sobre un degradado transparente (seek bar con burbuja, play pill, transporte, volumen compartido, tiempo y selector de calidad), con auto-ocultado de chrome/cursor al dejar de mover el mouse y `LoadingIndicator` de Material 3. Nuevo ajuste y menú en el reproductor para la calidad máxima de vídeo (Automática hasta 1080p, 1080p, 720p, 480p, 360p, 240p y 144p), aplicado también a cambios en caliente conservando posición y estado de pausa.
- **Directos de YouTube (HLS/DASH) con badge EN VIVO**: los streams en directo se detectan desde el `playerResponse` y se reproducen con `libmpv` usando el manifiesto HLS/DASH continuo (sin pasar por SABR ni descargar el archivo); si falla, se resuelve con `yt-dlp` en modo directo. El badge rojo **EN VIVO** aparece en Now Playing, en las tres variantes del MiniPlayer, en la esquina inferior derecha de las tarjetas de rejilla de canciones, en la cola y en la ficha de información; en directo se ocultan la barra de progreso y los tiempos, no se permite seek y la recuperación ante cortes reconecta al borde en vivo en lugar de reanudar una posición. Incluye smoke test opt-in (`PALTA_LIVE_SMOKE_VIDEO_ID`).
- **Crossfade real entre canciones (5–10 s configurable)**: en Audio > Calidad y streaming (ajuste global), «Fundido cruzado entre canciones» ahora hace un fundido real equal-power entre la pista actual y la siguiente, con duración configurable de 5 a 10 segundos (6 s por defecto). El siguiente tema se resuelve y precarga en un segundo deck de `libmpv` inactivo y entra en pausa a volumen 0; cuando faltan los segundos configurados ambos decks suenan a la vez (la pista nueva pasa a ser la activa y la anterior se desvanece), respetando pausa, seek, cambio de volumen, ecualización, loudness y velocidad. Los directos no hacen crossfade; si el siguiente tema no se puede resolver a tiempo se mantiene el salto/gapless normal. Incluye smoke test opt-in (`PALTA_CROSSFADE_SMOKE=1`).
- **[Experimental] Botón de pantalla completa en Ajustes**: en Sistema > Avanzado hay una acción de prueba que alterna la ventana principal entre pantalla completa y su placement/tamaño/posición anteriores (Esc también sale). Pensado solo para testing del modo pantalla completa en Modo YouTube; la transición hace un fundido al fondo de la app para tapar el salto nativo de ventana y no se ve como un parpadeo. No cambia preferencias ni reactiva el Modo YouTube.
- **Canvas animado en Now Playing (apagado por defecto)**: nuevo ajuste en Reproducción > Now Playing. Con el ajuste activado resuelve el Spotify Canvas de la canción (token anónimo del web player e índices públicos) con respaldo en las carátulas animadas de Apple Music, y reproduce el vídeo en bucle sobre la portada con una segunda instancia de `libmpv` solo-vídeo y una textura GL adoptada por Skia mediante `rememberTaoGpuRenderContext()`. El reproductor de audio no se toca; si no hay Canvas, falla la red o el ajuste está apagado, se queda la carátula estática. Incluye caché en memoria de resoluciones, validación de hosts y watchdog de 12 s sin primer frame.
- **Now Playing inmersivo al ocultar el mouse**: en la vista de portada, cuando el auto-hide duerme el chrome se desvanecen también título/metadatos y controles, y la misma carátula/Canvas se centra y crece al 65 % del alto disponible (sin duplicar el renderer); en Letras/Cola el panel se mantiene, el título/metadatos también se ocultan y la carátula crece dentro de la columna izquierda. Todo vuelve al mover el mouse. La textura del Canvas admite hasta 1280 px de lado mayor para mantenerse nítida en ese tamaño.
- **Pulido de Now Playing**: al cambiar de pista la portada hace crossfade y título/artistas/álbum entran con un gesto Expressive; el fondo ambiental tiñe sus orbes con la paleta real de la carátula (con transición suave), el corazón de like responde con un pop elástico y el icono de play/pausa anima el cambio de estado. El retardo de auto-ocultado del chrome pasa a ser configurable (1, 2, 3 o 5 s) en Reproducción > Now Playing.
- **Now Playing más limpio, con atajos y letras interactivas**: la portada deja solo título, like y artistas (se quitan el álbum, el chip de origen de la cola y el chip de vídeo; el vídeo sigue accesible desde la barra superior). Now Playing responde a Espacio (play/pausa), ←/→ (±5 s), ↑/↓ (volumen ±5), M (silencio), L (letras), Q (cola) y V (vídeo). En letras sincronizadas, doble clic copia la línea al portapapeles y la vista vuelve sola a la línea activa tras 5 s sin desplazamiento manual mientras suena la música.
- **Gestos y acciones Expressive en Now Playing**: arrastrar la portada hacia abajo colapsa Now Playing de vuelta al mini reproductor con un muelle (se cancela si no se supera el umbral); en la cola, al pasar el ratón por una pista aparece una acción rápida de «reproducir a continuación» con snackbar; y `Ctrl` + rueda del ratón ajusta el volumen desde cualquier punto de Now Playing.
- **Vídeo integrado en la portada y fondo con Canvas desenfocado**: la carátula de Now Playing incluye un botón discreto para alternar carátula ↔ vídeo de YouTube con la misma sesión y textura D3D11 (play/pausa al tocar, buffering, error con reintento y el botón de pantalla completa expande sin volver a resolver ni reiniciar; al salir de fullscreen vuelve al vídeo integrado). El fondo ambiental pinta el frame real del Canvas desenfocado reutilizando el renderer de la portada (sin segundo decoder, publicado a ~11 fps y con blur GPU). Al cerrar un vídeo o salir de Now Playing se liberan libmpv/texturas/proxies y se pide un GC agrupado en un hilo daemon fuera del hilo de UI.
- **Apertura de vídeo más rápida con caché compartida y precarga**: al entrar en Now Playing se precarga el vídeo de la canción actual (prioridad alta) y, tras un debounce, el de la siguiente si tiene vídeo, sin descargarlo ni crear libmpv/textura. La resolución reutiliza la respuesta `/player` que ya se usó para reproducir el audio cuando es compatible, comparte la misma solicitud en curso entre precarga y apertura (una sola petición), cancela el trabajo obsoleto sin interrumpir una apertura que lo necesite y guarda solo resultados exitosos en una caché en memoria acotada con TTL de 10 min, aislada por calidad y cuenta e invalidada al cambiar de calidad o al fallar la reproducción. La validación HTTP de vídeo y audio se hace en paralelo y los logs `[SongVideo][timing]` registran la duración de cada etapa (resolución, metadatos, DASH, SABR, alternativa y yt-dlp) para medir mejoras. Además, yt-dlp directo (streaming sin descargar el archivo completo) se intenta antes de SABR en streaming por chunks (caché en disco servida por proxy local a mpv, sin esperar al archivo completo), y la búsqueda de vídeo alternativo queda al final para no sustituir al vídeo exacto. Con el vídeo integrado activo, Espacio, flechas ←/→/↑/↓ y M controlan el vídeo en lugar de la música. La portada oculta el reflejo mientras muestra el vídeo integrado.
- **Vista previa de tiempo y progreso cargado en la barra**: al pasar el ratón por la barra de progreso aparece una burbuja con el tiempo bajo el puntero (además de la que sigue al thumb al arrastrar), y se pinta un tramo intermedio más claro con lo que mpv ya tiene cacheado, al estilo de YouTube, en todos los estilos de barra (también en el vídeo fullscreen y el mini reproductor compacto).
- **Sincronización del vídeo integrado con Now Playing y salida en pausa**: mientras el vídeo de la portada está activo, la barra de progreso, los tiempos, lo cacheado, play/pausa, anterior/siguiente, las letras sincronizadas, el ecualizador de la cola y la animación del fondo siguen al vídeo en vez de a la música pausada. Al cerrar un vídeo que estaba en pausa, la canción queda en pausa en la posición del vídeo (antes se reanudaba sola); si estaba reproduciendo, se reanuda sincronizada.
- **Versión 0.9.3**.

### Cambiado

- **Apariencia renovada con vistas previas**: selector de paletas y estilos con tarjetas de vista previa, scroll horizontal para paletas y esquinas, y fuente de color curada; se consolidan superficies sólidas y se pule el tono/espaciado de las tarjetas de elección visual.
- **Componentes de medios unificados**: las rejillas y listas de Home, Búsqueda, Biblioteca, Álbum, Playlist, cola y estadísticas comparten ahora `MediaGridCard` y `MediaListRow`, con presentación canónica de `YTItem`, portadas decodificadas según la densidad de pantalla (más nítidas), foco limpiado tras clic/arrastre y layouts de Biblioteca unificados en grid/lista.
- **Cola**: el menú contextual de canciones añade ir al artista/álbum y se elimina el espaciado duplicado de la insignia.

### Corregido

- **Sugerencias de búsqueda**: el parser acepta tanto `searchSuggestionsSectionRenderer` como las respuestas alternativas `sectionListRenderer`/`musicShelfRenderer` de YouTube, corrigiendo sugerencias intermitentemente vacías; la búsqueda en vivo de la barra de título usa debounce de 650 ms.
- **Aleatorio de álbumes**: al pulsar reproducir aleatoriamente desde un álbum, la primera pista y el orden de la cola coinciden con el estado barajado desde el inicio (antes `mpv` arrancaba la pista original y la cola cambiaba después).
- **Borde de Canvas en temas claros**: el degradado de borde de Now Playing usa el tono oscuro de la carátula mediante `rememberArtworkColors` para evitar halos claros sobre superficies oscuras.
- **Auto-ocultado de los controles de vídeo**: el overlay ignora los eventos de movimiento sintéticos que Windows reenvía al cambiar el cursor (`WM_SETCURSOR`), que reiniciaban el temporizador en bucle; ahora el chrome y el cursor se ocultan tras ~2,5 s sin movimiento real y vuelven con cualquier desplazamiento del ratón o clic.
- **Canciones con vídeo detectadas al reproducir directamente**: se restaura `musicVideoType` en los mapeos que lo perdían (inicio/Home, Biblioteca, canciones guardadas, descargas, álbumes y playlists locales) y se persiste/curricula la bandera `isVideo` en `Song` y `SavedSong` (migración aditiva con backfill). Al reproducir una canción de vídeo directamente en Now Playing ya aparece el botón de vídeo sin tener que pasar por radio; además, si el tipo faltaba en la pista actual, la cola de radio lo enriquece al llegar.
- **Inset lateral del rail**: las listas de canciones de Álbum y Playlist en layout ancho ya no consumen dos veces el padding del rail (`AlbumSongList`/`PlaylistSongList` lo sumaban otra vez dentro de un `Row` que ya lo aplicaba). También se corrige la cabecera de carga de Library (Álbumes/Artistas/Playlists) y la barra superior de Estadísticas para respetar el inset del rail cuando está superpuesto.
- **Contenido sin hueco del rail auto-oculto**: con el auto-ocultado del rail activo, su inset lateral anima a `0.dp` mientras está escondido para que contenido, scrollbars y mini player ocupen ese espacio y se desplacen al revelar el rail con hover.
- **Dependencias base en paquetes Linux**: 0.9.2 al declarar `libmpv` reemplazó las dependencias base de electron-builder; 0.9.3 conserva GTK, notificaciones, NSS, XSS, XTest, AT-SPI, XDG, UUID y libsecret en `.deb`, y sus equivalentes RPM (`gtk3`, `libnotify`, `nss`, `libXScrnSaver`, `xdg-utils`, `at-spi2-core`, Xtst/uuid) junto a `libmpv`.
- **MiniPlayer flotante e integrado**: ahora respetan el inset lateral del rail superpuesto (`LocalContentStartInset`/`LocalContentEndInset`), alineándose con el contenido en lugar de quedar debajo del rail.
- **MiniPlayer barra inferior en AMOLED**: la barra fija usa el chrome sólido del tema en vez de aplicar el fondo translúcido con Haze (`surfaceContainer`), por lo que respeta el negro puro del nivel Negro AMOLED.
- **Versión 0.9.3**.

### Compilación

- **Release solo Native Image desde 0.9.3**: se publican únicamente el NSIS nativo de Windows (QuickJS incluido) y los paquetes `.deb`/`.rpm` nativos de Linux; `latest.yml` y `latest-linux.yml` solo referencian esos instaladores. Los JVM de 0.9.2 permanecen en su release histórica para rollback.
- **Migración JVM -> Native Image**: se iguala la identidad del binario nativo con la JVM (`PaltaSound.exe`; paquete Linux `paltasound`, ruta `/opt/PaltaSound/PaltaSound` y `PaltaSound.desktop`) para que el instalador nativo reemplace al JVM sin tocar los datos. La app JVM compilada desde este código ofrece migración con aviso específico por plataforma, descarga e instalación, posposición persistente, ruta clásica de actualización en Windows y detección de fallos con reintento; los JVM 0.9.2 abren la página del release, que indica cómo instalar el nativo encima conservando biblioteca, playlists, ajustes, temas y descargas.
- **GraalVM nativo en Linux**: se habilitan `packageGraalvmDeb` y `packageGraalvmRpm`; se añade el sidecar `rustypipe-botguard` ejecutable y el postinst cubre también el layout nativo.
- **Check GraalVM Windows + Linux**: `graalvm-check.yml` valida con `createGraalvmNativeDistributable` ambos sistemas (metadata, librerías GUI/Skiko, RPATH y layout) sin generar release. Un workflow E2E (`native-migration-test.yml`) instala los JVM 0.9.2 y actualiza con los nativos actuales en Windows, Ubuntu `.deb` y Fedora `.rpm`, verificando datos, launcher, manifiestos y self-test.
- **GraalVM maxHeapSize**: reducido de `320m` a `126m` para el binario nativo, tras medir con `-XX:+PrintGC` un pico de ~90 MiB antes de GC y ~53 MiB de vivos.
- **Versión 0.9.3**.

## [0.9.2] - 2026-12-15

### Corregido

- **Reproducción en Linux**: se fuerza `LC_NUMERIC=C` antes de inicializar `libmpv` (libmpv 0.40 devuelve `mpv_create() == null` con locales como `es_ES.UTF-8` o `en_US.UTF-8`). Se validan `mpv_create`/`mpv_initialize` y se muestra un error claro si el audio no puede inicializarse.
- **Paquetes Linux**: los instaladores `.deb` y `.rpm` ahora declaran la dependencia de `libmpv` (`libmpv2 | libmpv1` en Debian/Ubuntu; `mpv-libs` o `libmpv2` en RPM).
- **BotGuard en Linux**: `rustypipe-botguard` recupera el permiso de ejecución en el postinst del paquete; como respaldo, la app lo copia a la caché del usuario si el recurso empaquetado llega sin `+x`.
- **Versión 0.9.2**.

## [0.9.1] - 2026-12-15

### Añadido

- **Sugerencias y Playlists relacionadas en PlaylistScreen**: secciones extra de YouTube al final de playlists propias/editables con sesión. Cada sugerencia usa `SongListItem` (portada, artistas, popup contextual, like y reproducción con su radio/cola) y cambia el botón `...` por un botón `+` para añadirla a la playlist actual; las relacionadas se muestran en carrusel con `SectionGridItem`. La carga sigue la cadena de continuaciones del `sectionList` sin mezclar la paginación de canciones.
- **Transición compartida de portada** de playlist y álbum desde tarjetas/filas (grid, lista, biblioteca, búsqueda, cuenta y relacionadas) hasta la portada de `PlaylistScreen`/`AlbumScreen`, con `sharedBounds` + `ScaleToBounds` conectado al `SharedTransitionLayout` raíz. Las colecciones no cacheadas muestran una vista previa de la portada durante `Loading` para que el morph también funcione desde Home y búsqueda; se eliminó el bloqueo por extracción de paleta.
- **Modo de scroll horizontal configurable** en Apariencia: barra clásica o botones laterales tipo píldora que aparecen al hacer hover sobre cualquier fila horizontal, se muestran/atenúan según haya contenido a cada lado y desplazan aproximadamente una página respetando reduced-motion.
- **Personalización de escritorio**:
  - **Perfiles de movimiento** Fluido / Equilibrado / Instantáneo conectados a las duraciones y rigidez globales, respetando el interruptor de animaciones/reduced-motion.
  - **Reducir transparencia**: fuerza superficies sólidas y desactiva blur/Liquid Glass en fondo, rail, MiniPlayer y fondo ambiental de Now Playing.
  - **Alto contraste**: bordes más marcados, texto secundario más legible y superficies sólidas.
  - **Intensidad de tinte** Completa / Equilibrada / Solo controles para que la paleta no tiña por igual superficies y terciarios.
  - **Densidad de interfaz** Cómoda / Compacta: afecta filas de canciones, listas, tarjetas grid, rejilla de Biblioteca y espaciados de Home.
  - **Inicio configurable**: ocultar/mostrar y reordenar secciones (incluida Recientes) desde Apariencia → Inicio, con detección de secciones vistas y botón de restablecer.
  - **Rail personalizable**: mostrar etiquetas, mostrar indicador de selección, auto-ocultar con revelado al acercar el cursor al borde y rail translúcido independiente del contenido.
  - **Now Playing**: tamaño de carátula Pequeña / Mediana / Grande, sombra y reflejo difuminado bajo la carátula; el reflejo se escala junto a la carátula cuando el chrome se oculta.
- **Inicio con secciones locales sin sesión**: “Tus más escuchadas” y relacionadas con la más escuchada cuando no hay cuenta o no hay red.
- **Panel de información de canción rediseñado** con portada hero, tarjetas y pestaña de información junto a Cover/Letras/Cola.
- **Cuenta con login expresivo en dos columnas** y respeto de los insets del rail.
- **Búsqueda y exploración**: categorías de Explore como tarjetas con portada tintada, resumen en filas lazy y nuevo resultado destacado.
- **Rail lateral superpuesto con blur/Haze** sobre el contenido, con insets automáticos en pantallas, cabeceras y skeletons, y scrollbars despejadas del carril.
- **Tres diseños de MiniPlayer** (Expresivo/Compacto/Vinilo) independientes de la posición (barra/flotante/integrado), con selector con vista previa en Ajustes y persistencia.
- **Orden global en Todos**, selector de orden doble (campo + dirección) en Biblioteca, búsqueda expansible en la misma fila y animaciones de desplazamiento al filtrar/ordenar.
- **Nuevo icono minimalista de la app** aplicado de forma coherente en ventana, bandeja del sistema, instalador Windows/Linux y tarjeta Acerca de; los SVG de conceptos de prueba no se añaden al repositorio.
- **Insignia de explícito en álbumes** leída del encabezado o de sus pistas.

### Cambiado

- **Ajustes reorganizados y más visuales**:
  - Nueva categoría **Navegación** que agrupa rail e Inicio; **Almacenamiento** pasa a ser pestaña de **Sistema**.
  - Pestañas compactas con `FlexBox` + `ToggleButton` (se ajustan al texto, envuelven y no ocupan todo el ancho) para dividir categorías largas: Apariencia (Tema y color / Disposición / Efectos), Navegación (Navegación / Inicio), Accesibilidad (Movimiento / Contraste / Tipografía), Audio (Calidad y streaming / Ecualizador), Reproducción (Mini reproductor / Now Playing), Biblioteca (Sincronización / Cuenta) y Sistema (Aplicación / Avanzado / Almacenamiento).
  - Cabecera visual por categoría, iconos con contenedor y resaltado primario en la barra lateral, subtítulos actualizados y Acerca de abre con la tarjeta de la app.
  - Se eliminó la tarjeta de vista previa de Apariencia para dejar la sección más limpia.
- **Tarjetas grid con títulos a dos líneas** para reducir truncados en Home y Biblioteca; hover de filas de canciones unificado.
- **Menús unificados** con `AppMenu`/`AppMenuGroup` (fondos únicos, grupos conectados y menú de cuenta agrupado) y jerarquía tonal coherente en Ajustes.
- **Almacenamiento**: confirmación al vaciar la caché de imágenes y límites mínimos de caché configurables.
- **Banner del Artist** legible en claro/oscuro, play circular solo-icono y suscribirse en outline.
- **Canciones de Biblioteca con diseño cuadriculado de Home**, cabecera responsive y controles deslizantes.
- **Navegación con back real** (A → B → A apila; cambiar de pestaña conserva Home como base).
- **Sesión, sincronización y privacidad más estrictas**: playlist privadas ocultas sin sesión, auto-sync por playlist respetado al abrir, cancelación consistente, respuestas viejas de auth/Home ignoradas tras logout y modelo de privacidad centralizado.
- **Logout limpia solo datos de cuenta** (caché/sync remoto) sin borrar playlists locales, guardados locales ni descargas; migraciones para `PrivatePlaylist` y `AccountSynced*`.
- **Biblioteca unificada local + YouTube Music** con filtro de origen y espejos de playlists ocultos sin duplicados.
- **Perfil de memoria experimental**: heap 384m, G1 con GC periódico a 30s.
- **Versión 0.9.1**.

### Corregido

- **Cola de reproducción**: `QueueList` dejó de heredar el inset del rail (`LocalContentStartInset`) que duplicaba un padding enorme a la izquierda dentro del panel acoplado.
- **Reflejo de carátula en Now Playing**: carátula y reflejo se escalan juntos con pivote en el centro de la carátula; los metadatos compensan el alto extra para que no se solapen al ocultarse el chrome.
- **Estados de búsqueda/biblioteca/stats**: paginación con cancelación de respuestas viejas, reintentos y estados de error en lugar de spinners/scroll infinitos; banner de error remoto con reintento; Stats con `try/finally`.
- **Playlists privadas** ya no se quedan cargando para siempre sin sesión y **auto-sync apagado** no dispara llamadas al abrir.
- **Sincronización incompleta nunca borra datos locales** (playlists, canciones ni descargas); respuestas obsoletas de login/Home no pisan la sesión nueva.
- Buscar sin resultados ya no deja la pantalla vacía sin salida; la búsqueda de biblioteca filtra todo el contenido visible.
- `RoundedCornerShape(50)` interpretado como píxeles en pills/botones → `50.dp`; placeholders grises fijos que rompían modo oscuro → tonos del tema.
- Diálogo de error de audio traducido; `!!` con riesgo de NPE en navegación, sync y tokens; firmas `.SF/.DSA` fusionadas en el uber-jar que rompían `nativeImage`.
- Guardar un podcast no aparecía en Biblioteca o fallaba en silencio; el diálogo “Añadir a playlist” ya solo ofrece destinos editables y “Me gusta” hace like real; guardar una playlist remota con continuación conserva la caché bajo el id abierto.

### Compilación

- **CI**: `graalvm-check.yml` valida `nativeImageCompile` y el release de Windows genera instalador **GraalVM nativo** (NSIS, con QuickJS) además del JVM; `latest.yml` apunta al nativo y el JVM se publica como descarga manual.
- El workflow de release de GitHub Actions compila la imagen GraalVM nativa y empaqueta el instalador NSIS nativo en Windows; `graalvm-check.yml` valida `nativeImageCompile` en CI.

## [0.9.0] - 2026-10-27

### Añadido

- **Cola "Up Next" expresiva fuera del Now Playing**: hero "Sonando ahora" (cover 56dp con ecualizador vivo + título con morph al cambiar de tema, sin controles), sección "A continuación" con conteo, filas numeradas tabulares y degradado ambiental del `vibrant` de la carátula (animado). Contenedor unificado en ambos modos (`PlaybackQueuePanel.kt:51`, `QueueItem.kt:57`).
- **Sincronización real al guardar playlists**: stale-while-revalidate al abrir (muestra caché al instante y refresca en segundo plano) + badge de estado ("Actualizando…", "Sincronizada hace X", "Copia local") (`PlaylistManagerViewModel.kt:184`, `PlaylistScreen.kt:162`).
- **Modal "Configurar playlist"** (engranaje en el hero): renombrar (local + push remoto si hay vínculo y sesión), cambiar portada y toggle de sincronización automática (`PlaylistSettingsDialog.kt:1`, `PlaylistScreen.kt:110`).
- **Auto-sync por playlist**: columna `isAutoSync` cableada (toggle en el modal), job filtrado por flag con valor por defecto ON para vinculadas (comportamiento previo) y refresco **paginado** hasta 20 páginas; "Me gusta" se refresca en la sincronización global si está guardada (`SyncUtils.kt:302`, `Playlist.sq:41`).
- **Diálogo "Añadir a playlist" honesto**: solo destinos editables (locales + propias, regla central `isEditablePlaylist`); "Me gusta" aparece como acción de like (mapeo añadir→like, espejo del eliminar→unlike) y aviso si solo hay estanterías del sistema (`SongDownloadComponents.kt:160`, `LibraryViewModel.kt:513`).
- **Solver de cipher nativo hint-free con QuickJS** (`NativePlayerCipher.kt:1`, `NativePlayerScriptAnalyzer.kt:1`): evalúa el player.js con stubs, resuelve firma + `n` y se valida con probe. Tolera señuelos `set("alr","yes")` previos a la función real (player `6b2fce74`) y llamadas computadas `a[ba[19]]`. Se eliminan EjsCipherSolver y sus tests; GraalJS/Truffle salen del proyecto.
- **CI `graalvm-check.yml`**: compila `nativeImageCompile` con motores en PRs (paths relevantes) y manual pre-tag, para no romper el nativo al taggear (`.github/workflows/graalvm-check.yml:1`).
- **Espejo ytm-sync con fila de vínculo**: `linkLocalToRemote` + `mirrorRemoteIds`; la biblioteca oculta el remoto espejo en vez de mostrar duplicados, y el refresh guarda bajo el id con el que se abrió (`PlaylistRepository.kt:244`, `PlaylistsTab.kt:107`).

### Cambiado

- **Migración a backend Tao único (nucleus-3.0-dev)**: fuera `NucleusBackend`, AWT/Swing (`EventQueue`, `SwingUtilities`, `GraphicsEnvironment`, `Toolkit`), propiedad `compose.swing.render.on.graphics` y flag `-Djava.awt.headless`; portapapeles vía `LocalClipboardManager`, fuentes del sistema vía Skia `FontMgr`, thread helpers a `Dispatchers.Main`; `TaskBarMediaWidget` deshabilitado (requería `ComposeWindow`/EDT) y dependencias `kotlinx-coroutines-swing`/`jbr` eliminadas (`main.kt:16`, `desktopApp/build.gradle.kts:8`).
- **Back global único sin AWT**: eliminado el `AWTEventListener` global (el botón 4 ya lo cubre `pointerInput` con `PointerButtons(8)`); un solo listener de Escape/Back en `KeyDown` en la raíz — se acabó el doble-back de playlist→artista (`Navigation.kt:106`).
- **AppUserModelID delegado en Nucleus** y puente SMTC propio retirado (`smtc-bridge/` y su DLL eliminados; el `.lnk` ya lleva el AUMID de Nucleus).
- **Propiedad de playlists**: renombrar/quitar/portada solo en lo propio (locales siempre; guardadas solo si YouTube o la fila sincronizada dicen editable). "Me gusta" y estanterías quedan fuera salvo quitar→unlike (`PlaylistScreen.kt:158`).
- **README**: historia open source (GPL-3.0, sin telemetría, datos locales), relación con Metrolist ampliada y capturas al día.

### Corregido

- Añadir a "Me gusta" creaba una entrada local fantasma que nunca se sincronizaba; ahora da like de verdad (local + `YouTube.likeVideo`).
- El diálogo de añadir ofrecía estanterías no editables (LM/SE/RD/MPSP); ahora se filtran con aviso para crear una local.
- Guardar dejaba un snapshot muerto; ahora refresca al abrir y en la sincronización global.
- Cambiar portada fallaba en silencio (403 de `edit_playlist` en listas ajenas/locales/sin login): solo se ofrece donde puede funcionar y avisa con snackbar de éxito/error.
- `Native analyzer: signature expression not found` con el player rotado (señuelos `alr` delante de la firma real).
- Guardar una playlist remota con continuación partía la caché entre ids; el refresh persiste bajo el id abierto.

### Optimizado

- Cliente HTTP auxiliar unificado (`AppHttpClient`, 4 instancias CIO → 1), `AccountManager.fetchYtCfg` sin churn de clientes, `MediaSessionCoverCache` LRU de 256, eliminado `NetworkConfig` muerto; flags de memoria (`-XX:-UsePerfData`, `skiko.gpu.resourceCacheLimit` unificado en 32M en arranque y reinicio).
- Hover de filas de biblioteca restaurado sin la escala (`DesktopInteraction.kt:1`).

## [0.8.2] - 2026-10-03

### Añadido

- **Dos instaladores Windows: JVM y GraalVM nativo.** La variante JVM incluye los runtimes JS (GraalJS + QuickJS) con cipher web completo y auto-actualización desde `latest.yml`; la variante GraalVM nativa los excluye (flag `-PjsEngines=false` → `compileOnly`, sin Truffle en la imagen) con cipher degradado y actualización manual desde la página de release. Linux sigue en JVM con motores. La app instalada en nativo lo detecta (`isGraalVmNativeImage`) y ofrece "Abrir release" (estado `ManualOnly`) en vez de migrar de variante sin avisar (`AppViewModel.kt:127`, `SupportSection.kt:59`).
- **Podcasts guardados en Biblioteca**: pestaña Podcasts y sección en la mixta con los podcasts de la cuenta (estante `FEmusic_library_non_music_audio_list`), copia local `SavedPodcast` y refresco al abrir la pestaña (`LibraryViewModel.kt:243`, `PodcastsTab.kt:1`, `PodcastRepository.kt:1`).
- **Now Playing estilo Sonora**: fondo ambiental animado con resplandores de la paleta a la deriva (se omite si la app ya usa portada difuminada, y queda fijo sin animaciones), letra limpia sin cajas/sombras/fondos de hover, scroll de letras con muelles (`stiffness 170`, cascada por fila), realce de la línea activa sin cambios de layout, controles acotados al ancho de la columna, auto-hide del cromo y cursor oculto real (`NowPlayingAmbientBackground.kt:1`, `SyncedLyricsView.kt:122`, `NowPlayingLayouts.kt:379`).
- **Reproducción de video en Now Playing** con `libmpv` SW render (`vo=libmpv`, `bgr0`, `MpvRenderContext` + `MpvVideoRenderer` `~30fps`, `VideoSurface` OPAQUE). Toggle video/caratula en Now Playing y overlay a pantalla completa con cola empujando (no superpone), miniPlayer transparente auto-hide (mouse move, 2.6s), doble clic y `F11`/`Esc` para fullscreen, rueda = volumen (`VideoFullscreenOverlay.kt:284`, `App.kt:380`).
- **Panel de ajustes de video en Now Playing** (gear en `NowPlayingTopBar` y overlay) con video on/off, calidad, ajuste `FIT`/`CROP` y auto-fullscreen; quitados del Settings global (`NowPlayingSection.kt:32`).
- **PoTokens web vía sidecar `rustypipe-botguard`** (`RustyPipeBotGuardSidecar.kt:26` API v1, snapshot en tmp, `PoTokenManager.kt:69` `WEB_REMIX` + `WEB` con `pot=`) para clientes web (`FallbackClients.kt:15`). Bundling para GraalVM y JVM (`desktopApp/build.gradle.kts:222`, `mpv-resources/windows/rustypipe-botguard.exe`).
- **Recursos de string** `video_settings`, `video_hint`, `video_fullscreen_enter/exit` hardcodeados → `Res.string` (`values/strings.xml:746`, `VideoFullscreenOverlay.kt:277`).

### Corregido

- Guardar un podcast no aparecía en Biblioteca: se leía el estante de canales (`..._channels_list`, devuelve canales de música como `USER_CHANNEL`) en vez del de podcasts (`..._non_music_audio_list`, con los `PodcastItem MPSP...`). Verificado contra la API real con sonda temporal. Además el guardado fallaba en silencio (solo log); ahora revierte el estado y avisa (`PlaylistManagerViewModel.kt:325`).
- La línea activa de letras cambiaba el layout (tamaño/peso/padding + `Text`→`FlowRow` en karaoke) y movía todo lo de abajo: ahora el tamaño es fijo y el realce va en la capa, y karaoke es siempre `FlowRow` (`SyncedLyricsView.kt:449`).
- El botón de volumen pisaba al de colapsar en la vista de portada: ahora queda encima con aire (`NowPlayingLayouts.kt:887`).
- CI Windows GraalVM `native-image` fallaba con `ForceOnModulePath` de `truffle-runtime` (`Module descriptor for the module org.graalvm.truffle.runtime was not found` en el fat jar). Se resuelve excluyendo los runtimes JS en la variante nativa (`-PjsEngines=false`, `desktopApp/build.gradle.kts:193`, `shared/build.gradle.kts:14`): Windows vuelve a compilar `packageGraalvmNsis` sin motores junto al NSIS JVM.
- CI `Download rustypipe-botguard`: Linux hacía `tar` sobre `.zip` por comparar `rustypipe_bin` en vez de `rustypipe_url`. Ahora compara la URL y usa directorio temporal dedicado (`build-release.yml:91`). Binario Windows `mpv-resources/windows/rustypipe-botguard.exe` añadido a `.gitignore`.
- Seek en video ya no queda `cargando y reconectando`: `MpvAudioPlayer.kt:286` `cache-pause=no` + cache 150MiB en video y `seekTo:350` `pause=no`; `PlayerService.kt:269` `seekToMs` absoluto en video y watchdog `STALL_TICKS_VIDEO=25` + `SEEK_STALL_GRACE_MS=8000`.
- Cerrar video/miniPlayer a NowPlaying: `NowPlayingLayouts.kt:110` usa `showVideo` compartido del `PlayerViewModel` (`PlayerViewModel.kt:86`), overlay `MiniPlayer` `onNowPlaying` cierra NowPlaying (`Navigation.kt:404`).
- `RustyPipeBotGuardSidecar.kt:29` ahora maneja `exe` vs binario Linux y busca en `mpv-resources/linux/` + `resolveOnPath`.
- `MpvAudioPlayer.kt:118` `vo=libmpv` y `MpvLib:259` FFM hardening; `PlayerService` anti-stall `BUFFERING`.

### Cambiado

- **CI** `.github/workflows/build-release.yml:36` descarga `rustypipe-botguard` para Windows y Linux (`x86_64` `v0.1.2` desde Codeberg) y verifica el binario empaquetado. Windows compila los dos NSIS (JVM con motores + GraalVM nativo con `-PjsEngines=false`); `merge-update-yml.py` deja solo el JVM en `latest.yml` y publica el nativo como descarga manual, con paso de verificación de ambos.
- `App.kt:202` `LocalAppFullscreen` + `WindowPlacement.Fullscreen` oculta title bar en fullscreen (`App.kt:390`), `.gitignore` ignora `graphify-out` y `mpv-resources/windows/rustypipe-botguard.exe`.

## [0.8.1] - 2026-08-20

### Añadido

- **Importar CSV con control**: check `Abrir página para extraer` en el tutorial — desmarcado solo abre el selector de archivos.

### Corregido

- Sincronización automática con YouTube al entrar a Cuenta deshabilitada (ahora solo manual tras login).
- Fondo de NowPlaying siempre transparente (preferencia `nowPlayingBackground` quitada de Ajustes).
- Diálogo de actualización en modo oscuro: texto negro sobre fondo oscuro → `color=scheme.onSurface` explícito `App.kt:421` y `CrashReportDialog.kt:38`.
- Mini reproductor integrado (DOCKED) ahora muestra el contenido de las rutas por detrás con Haze translúcido como el flotante, pegado abajo sin márgenes `Navigation.kt:118` `MiniPlayer.kt:612`.
- Barras de scroll (`AppVerticalScrollbar`) ya no quedan detrás del mini flotante/pegado (`LocalMiniPlayerInset` en `AppScrollbars.jvm.kt:62`).
- Cola NowPlaying y principal ya no se re-renderiza al saltar 5 puestos: keys estables `song.id` y `scrollToItem` instantáneo si `distance>3`.
- Tamaño de celdas en Biblioteca mixta `200dp → 150dp` igual que Álbumes/Artistas `LibraryMixedTab.kt:289`.

### Optimizado

- `ArtworkColorPalette` genera paleta en `Dispatchers.IO` y solo si `GRADIENT`/`dynamicColor`.
- `BlurredImageBackgroundLayer` `blur 99dp → 32dp` y gate por estilo.
- `PlayerViewModel` cola persistente `distinctUntilChangedBy { queueSession }` + serialización en `Default` sin loguear `CancellationException`.
- `SyncedLyricsView` `binarySearch` y `useFading` solo si `lines>6`; `NowPlaying` sin doble `BoxWithConstraints`.
- `Coil` `Memory 16→12MB`, `Disk 256→128MB`.
- `CsvImport` `ISRC` primero + `Semaphore(6)` `chunked(20)` `awaitAll` con `Mutex`.
- `MpvLib` validación `isFile/length>=50MB` + `try/catch` por candidatos y `isAvailable` flag con diálogo en vez de `ExceptionInInitializerError`.

## [0.8.0] - 2026-08-09

### Añadido

- **Diseño Material 3 Expressive**: nueva escala de formas (`AppShapes` 4–28dp + xLarge), motion con muelles expresivos (overshoot moderado) en transiciones de pantalla, mini reproductor y tabs de Now Playing, y armazón redondeado en todos los modos de layout (el modo Cuadrado conserva sus bordes separadores con esquinas suaves).
- **Mini reproductor flotante**: nuevo estilo "Flotante" (tarjeta sobre el contenido de las rutas, con padding inferior automático en las screens para que nada quede oculto) además de la barra pegada.
- **Fondos del mini reproductor flotante**: color sólido, de la carátula (desenfocada con gradiente de sus colores) y semitransparente con **desenfoque real del contenido de la ruta** detrás de la tarjeta (integración de la librería Haze, como SimpMusic).
- **Navegación en la barra de título** estilo web: botones de atrás (se desactiva en la raíz) y recargar. El botón de recarga recrea la pantalla activa (detalle) o fuerza la recarga del ViewModel (Home/Search/Library). Se eliminaron los botones de atrás duplicados en Álbum/Playlist/Artista/Búsqueda de YouTube y el botón de refrescar del Home.
- **Ajustes reorganizados por dominio**: Audio, Apariencia, Mini reproductor, Now Playing, Sincronización, Overlay, Aplicación, Avanzado y Soporte, cada uno con su propio ViewModel (se eliminó el `SettingsViewModel` gigante). Nuevas opciones:
  - Widget del reproductor en la barra de tareas de Windows (opcional).
  - Guardar la cola de reproducción al cerrar (opcional) — con restauración completa de la cola, orden, aleatorio y repetición.
  - Estilo de animación, tamaño y espaciado de letras, y romanización de letras.
  - Normalización de volumen (LUFS).
- **Estadísticas de reproducción**: tiempo escuchado, canciones/álbumes/artistas más reproducidos (contadores persistidos en la base de datos).

### Corregido

- Al reproducir tras restaurar la cola persistente, la primera canción quedaba en 0:00/0:00: ahora el play resuelve y reproduce el stream de la canción actual cuando el reproductor aún no tiene medio cargado.
- La búsqueda de canciones similares devolvía vacío siempre: `YouTube.related` ahora envía `endpoint.params` al browse.
- El efecto de desenfoque (Haze) del mini reproductor quedaba "stuck" (tarjeta transparente sin blur) al cambiar de estilo de fondo: se fuerza la invalidación por pre-draw en desktop.
- `hazeSource` solo se activa cuando el mini reproductor flotante está en modo translúcido (menos coste de render al hacer scroll).
- El botón de recarga del TitleBar ahora recarga Home, Search y Library a través de sus ViewModels (antes no hacían nada al ser singletons).
- Se quitó el loading infinito cuando no se encuentran las letras: la búsqueda ahora tiene un timeout (20 s) y cancela correctamente al cambiar de canción, en vez de quedarse esperando para siempre. Cuando no hay letras disponibles se muestra el estado vacío.
- El panel de medios de Windows ahora muestra **PaltaSound** (en vez de "Aplicación Desconocida"): se registra el AppUserModelID del proceso y la app repara su acceso directo del menú Inicio en el arranque para que el panel muestre el nombre correcto.
- El auto-updater vuelve a funcionar para los instaladores `.exe`: el artefacto ahora se nombra `paltasound-<v>-win-x64-nsis.exe` (target `Nsis`), porque el updater selecciona el EXE filtrando por el sufijo `-nsis.` del nombre.
- El empaquetado GraalVM de Windows copia explícitamente `libmpv-2.dll` y `yt-dlp.exe`; así los builds limpios de GitHub Actions no generan instaladores incompletos.
- El instalador EXE (NSIS) ahora es asistido: muestra la licencia **GPL-3.0** con botón de aceptación y permite elegir la carpeta de instalación.

### Cambiado

- Se eliminó la opción "Canciones similares" del menú contextual de canciones; el menú vuelve a su agrupación original (Radio / Me gusta / Descargar).

### Compilación

- Los instaladores de **Windows** (`.msi` y `.exe`) se generan en GitHub Actions como binario **GraalVM nativo** (sin JVM).
- Se restaura el archivo `LICENSE` (GNU GPL-3.0) en la raíz del repo.
- **Linux** (`.deb`/`.rpm`) mantiene la distribución JVM (el native-image de GraalVM falla en los runners de GitHub por memoria).
