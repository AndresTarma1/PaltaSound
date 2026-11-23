# Kotlin nativo en Windows: informe de investigación

**Fecha:** 22 de noviembre de 2026  
**Alcance:** app de escritorio solo Windows, Kotlin como lenguaje principal, máximo rendimiento, bajo consumo y sensación nativa. Se evalúa la viabilidad de prescindir de la JVM, las variantes de Skia/Skiko, la gestión de memoria y la integración real con Windows 11.

> **Cómo leer este informe.** Los datos vienen de documentación oficial, releases, issues, benchmarks públicos y mediciones puntuales de los agentes de investigación. Las cifras de RAM/arranque varían mucho según hardware, build, GPU, antivirus y metodología: tómense como órdenes de magnitud, no como promesas. Donde hay estimación, se indica.

---

## 0. Veredicto en 30 segundos

1. **Hoy no existe una vía “Kotlin puro + GUI nativa Windows + sin JVM + madura”.** La única opción oficial y estable para GUI en Kotlin es **Compose Multiplatform Desktop sobre JVM**.
2. **Kotlin/Native `mingwX64` sigue en Tier 3** y no tiene toolkit gráfico oficial. Compose rechazó explícitamente el target nativo desktop; Skiko no publica artefactos para Windows nativo. Existe un fork comunitario (`bitsycore/compose-desktop-native`) que funciona, pero es experimental.
3. **“Sin JVM” no equivale automáticamente a “bajo consumo”.** En una UI real, el coste dominante es Skia + ICU + fuentes + superficies + recursos, no el runtime. Un demo Compose nativo en Windows midió **~90–120 MiB de private working set** y **141–291 ms** hasta ventana; no son 20 MB.
4. **La palanca real de RAM en Kotlin/Native es el asignador por hilo**, no el GC. Las páginas por clase de tamaño y por hilo pueden costar MB por hilo; ajustar `fixedBlockPageSize` es la optimización con mejor relación esfuerzo/resultado.
5. **Para máxima sensación nativa y mínimo consumo**, la ruta más corta no es Compose nativo: es **núcleo Kotlin/Native (o Rust) + shell Win32/WinUI 3/Direct2D**, o **Qt Widgets**. Implica dos toolchains y mucho más esfuerzo.
6. **Para el stack actual de PaltaSound** (JVM 25 + Compose + Nucleus + GraalVM), la mejor relación riesgo/resultado es **optimizar y medir antes de reescribir**: actualizar Compose/Kotlin, activar AOT/AppCDS, adelgazar el empaquetado, medir RAM nativa y probar GraalVM native-image con PGO en una rama.
7. **La sensación nativa es 80 % comportamiento y 20 % píxeles.** Antes de Mica o esquinas redondeadas: teclado, foco, IME, snap layouts, accesibilidad y ciclo de vida MSIX.

---

## 1. El problema real: “sin JVM” no es la palanca principal

### 1.1 Qué pesa de verdad en una app de escritorio

En una app con UI rica, el footprint se reparte así:

| Componente | Peso típico | ¿Lo elimina Kotlin/Native? |
|---|---:|---|
| Runtime JVM (metaspace, code cache, GC, hilos) | 60–160 MB | Sí |
| Skia / Skiko (código, glyph cache, surfaces) | 20–100 MB | **No** |
| ICU / fuentes / datos de localización | 10–30 MB | **No** |
| Recursos e imágenes de la app | 10–100 MB | **No** (depende de tu gestión) |
| Buffers GPU / VRAM | 32–300 MB | **No** (puede empeorar) |
| Heap de objetos | 10–200 MB | Sí, pero suele ser la parte pequeña |

**Conclusión:** K/N elimina el suelo fijo de la JVM y mejora el arranque, pero si el producto es visual, el renderer y los recursos mandan. Cambiar de runtime no convierte una app de 300 MB en una de 30 MB.

### 1.2 Sin JVM instalado ≠ sin runtime JVM

Hay que separar dos requisitos:

- **“No quiero que el usuario tenga Java instalado”**: se resuelve con `jpackage`/`jlink` (runtime embebido) o con **GraalVM native-image**. El binario final no necesita JVM instalada.
- **“No quiero ninguna JVM en el proceso, ni embebida”**: obliga a Kotlin/Native, Kotlin/Wasm + WebView2, o un shell nativo con núcleo K/N/Rust.

Muchas decisiones se toman por el primer requisito creyendo que es el segundo. El coste de ingeniería es muy distinto.

---

## 2. Mapa de opciones

> RAM = proceso + hijos, en reposo, app simple / app compleja. Arranque = frío hasta primera ventana interactiva. Tamaño = instalado o self-contained. Las cifras son rangos; `≈` indica estimación.

| Opción | UI | ¿JVM? | RAM reposo | Arranque | Tamaño | Native feel | Madurez / riesgo |
|---|---|---|---:|---:|---:|---|---|
| **Compose Desktop JVM** | Compose | Sí | 120–360 MB / 390–650 MB | 0,65–1,5 s (AOT) | 119–160 MB | 3/5 | **Alta / bajo** |
| **Compose + GraalVM native-image** | Compose | No en runtime | ≈120–270 MB / 269–330 MB | ≈0,3–0,6 s | 129–174 MB | 3/5 | Media / medio-alto |
| **Compose Desktop Native** (bitsycore) | Compose | No | ≈40–80 MB / 90–150 MB | 0,15–0,4 s | 79 MB instalado (demo) | 3/5 | Baja / alto |
| **K/N core + WinUI 3** | XAML nativo | No | 60–120 MB / 250–1000 MB | 0,5–1,5 s | 30–60 MB | 5/5 | Media / alto esfuerzo |
| **K/N core + Qt Widgets** | Qt | No | 30–80 MB / 133–174 MB | 0,1–0,4 s | 49–59 MB | 4/5 | Alta / alto esfuerzo |
| **K/N core + Win32/D2D** | Win32/D2D | No | 45–80 MB / 90–140 MB | 0,15–0,3 s | 20–35 MB | 5/5 | Alta / muy alto esfuerzo |
| **Flutter + K/N FFI** | Flutter | No | 42–71 MB / 165–364 MB | 0,4–1 s | 15–40 MB | 3/5 | Alta / medio |
| **Tauri + WebView2** | Web | No | 126–333 MB / 307–739 MB | 0,3–1 s | 1–10 MB + WebView2 | 2/5 | Alta / medio |
| **Avalonia + K/N DLL** | XAML .NET | No | 80–150 MB / 200–412 MB | 0,5–1,5 s | 35–100 MB | 3,5/5 | Alta / medio |
| **Electron** (referencia) | Web | No | 90–300 MB / 440–640 MB | 1–3 s | 80–150 MB | 1,5/5 | Alta / bajo |

**Lectura rápida:**

- **Qt Widgets** y **Win32/D2D** son los únicos que se acercan a “nativo” en RAM y arranque.
- **Compose JVM** es el más pesado, pero el más productivo en Kotlin.
- **GraalVM** mejora RAM/arranque, pero no convierte Compose en Qt: sigue en ~269 MB de pico en carga compleja.
- **Flutter** es ligero en apps simples, pero no en apps complejas.
- **Tauri** no es más ligero que Electron en Windows cuando sumas WebView2; su ventaja es el tamaño del instalador.

---

## 3. Kotlin/Native en Windows: estado real

### 3.1 Target `mingwX64`: Tier 3

La documentación oficial de Kotlin (agosto de 2026) clasifica `mingwX64` como **Tier 3**:

> “El target no está garantizado en CI, no está en desarrollo activo y puede tener breaking issues. Úsalo con cautela.”

Implicaciones:

- Solo **x64**. No hay `winArm64`; en Snapdragon X Elite se ejecuta bajo emulación x64.
- Toolchain **MinGW-w64**, no MSVC. Las librerías estáticas compiladas con MSVC no se pueden enlazar directamente.
- El linker es **LLD**; para DLLs hacen falta import libraries (`.dll.a`).
- No hay garantía de compatibilidad binaria entre versiones de Kotlin.
- Debugging con LLDB/GDB y DWARF; sin evaluación de expresiones en el debugger.

### 3.2 No hay toolkit GUI oficial

- **Compose Multiplatform Desktop es JVM.** La matriz oficial lista Android, JVM desktop, iOS, JS, Wasm y macOS arm64; **no hay `mingwX64` ni `linuxX64`**.
- El issue **CMP-2305 “mingwX64 support”** fue cerrado como **Declined** por JetBrains en marzo de 2026: *“We do not plan adding official support for any native desktop target at this time.”*
- **Skiko no publica target Windows nativo.** Su build configura macOS, Linux, iOS y tvOS; no Windows. Los issues **SKIKO-446** y **SKIKO-611** siguen abiertos o sin artefacto.
- `kotlin-libui` está abandonado (último push 2023). `win32compose` es un experimento de 1 estrella.

### 3.3 La excepción: `bitsycore/compose-desktop-native`

Es el proyecto que demuestra que “Compose sin JVM en Windows” es posible:

- Compose 1.12.2, Kotlin 2.4.21, **SDL3** para ventana/input, **fork de Skiko** `0.150.2-mingw`.
- Render en Windows: **OpenGL** o CPU raster, no D3D12.
- SkParagraph portado de forma reducida; IME/accesibilidad/emoji incompletos.
- Repo creado en junio de 2026, ~138 estrellas, un mantenedor principal, vendoriza Koin/Coil/Navigation3/material3-adaptive porque no hay klibs `mingwX64`.
- Demo medido: **~79 MiB instalado**, **38,8 MiB comprimido**, **90–120 MiB private WS**, **141–291 ms** hasta ventana, **0,1 % CPU idle**.

**Veredicto:** excelente spike y prueba de concepto; no es una base para un producto a 2–3 años sin un mantenedor dedicado a graphics/build.

### 3.4 Interop con Win32, COM y DirectX

| Área | Estado | Comentario |
|---|---|---|
| Win32 básico | **Viable** | `platform.windows` incluye `user32`, `gdi32`, `comctl32`, `dwmapi`, `shell32`, `imm32`, `uxtheme` |
| COM | **Artesanal** | cinterop es C, no C++; vtables a mano; `COMInterop` es pequeño y temprano |
| DirectX 11/12 | **Proyecto aparte** | No hay platform libs de D3D/DXGI/D2D; headers C++/COM; hace falta shim C o vtables manuales |
| WinRT | **Experimental** | `RoInitialize`, IIDs y vtables a mano |
| Skia | **Fork/recompilación** | Skia Windows se compila con MSVC; K/N usa MinGW; hay que recompilar con MinGW o usar shim C++ |

**Consecuencia:** el 90 % del esfuerzo de una app K/N nativa no estará en tu lógica, sino en bindings, shim C++, IME, accesibilidad y ventana.

### 3.5 `Dispatchers.Main` no existe en Windows nativo

En targets Native que no son Darwin, `Dispatchers.Main` no está disponible. Para una GUI hay que implementar un dispatcher sobre el message loop de Win32/SDL. Es infraestructura real, no un detalle.

---

## 4. Skia y Skiko: variantes, backends y calidad

### 4.1 Qué es Skiko

Skiko es el binding Kotlin de Skia. Expone `Canvas`, `Paint`, `Path`, `Surface`, `DirectContext`, `Image`, `Typeface`, `Paragraph`, etc., **más** la capa de ventana, swap chain y bucle de redibujado.

No es un toolkit de UI: no tiene widgets, layout, menús nativos, diálogos, accesibilidad ni edición de texto. Eso lo pone Compose o lo escribes tú.

### 4.2 Targets oficiales (noviembre 2026)

| Plataforma | Target | Backend |
|---|---|---|
| JVM Windows | x86_64, arm64 | **D3D12**, ANGLE, OpenGL, software |
| JVM Linux | x86_64, arm64 | OpenGL, software |
| JVM macOS | x86_64, arm64 | Metal, software |
| JVM Android | x86_64, arm64 | OpenGL ES |
| Kotlin/Native | iOS, macOS, tvOS | Metal |
| JS/WASM | navegadores | WebGL / Canvas2D |

**No hay Kotlin/Native Windows oficial.** El fork de bitsycore usa Skia recompilada con MinGW y una DLL propia.

### 4.3 Backends en Windows

| Backend | Estado | Rendimiento | Notas |
|---|---|---|---|
| **D3D12 (Ganesh)** | Default de Skiko/Compose | Muy bueno; bajo overhead de CPU | 2 backbuffers, `Present(1)`, sin waitable object; artefactos históricos con paths grandes, flicker, transparencia |
| **ANGLE (D3D11)** | Experimental en Skiko, desactivado por defecto | Bueno | Es el “D3D11 probado” de Chrome; requiere DLLs ANGLE; buena vía de escape si D3D12 falla |
| **OpenGL** | Legacy, “no bien probado en Windows” | Variable según driver | Único hardware en el fork bitsycore; no existe en Windows ARM64 |
| **Vulkan** | Bindings Ganesh desde 0.154, **no seleccionable** en `SkiaLayer` | Muy bueno en GPU modernas | No expuesto como backend de ventana |
| **Software** | Fallback | 10–20 fps a 1080p | Para VMs/RDP/drivers rotos |

**Selección:** `SKIKO_RENDER_API` > `skiko.renderApi` > default por OS. En Windows x64 el default es `DIRECT3D`; fallback `ANGLE → D3D → OpenGL → software`.

### 4.4 Graphite vs Ganesh

| Aspecto | Ganesh | Graphite |
|---|---|---|
| Diseño | GL ES original, grabación single-thread | Metal/Vulkan/Dawn, multihilo |
| Overdraw | Orden de pintor | Depth buffer 2D, reordena opacos |
| APIs nativas | GL, GLES, Vulkan, Metal, D3D12 | Metal, Vulkan, **Dawn** (D3D11/D3D12) |
| Estado en Skiko | Producción | **Experimental, solo Vulkan** |
| Estado en Chrome | En retirada progresiva | Default en macOS Apple Silicon; Windows vía Dawn/D3D11 |

**No conviene para una app nueva en 2026:**

- En Skiko, Graphite es `@ExperimentalSkikoApi` y no tiene `makeD3D12`.
- Graphite D3D12 no existe de forma nativa en Skia; solo vía Dawn.
- Consume más VRAM por MSAA/depth no *memoryless*.
- La migración es irreversible a medio plazo, pero 2026 es año de convivencia.

**Diseña para no depender de detalles de Ganesh** (evita blends raros, `drawMesh`, `drawImageLattice`) y revisa Graphite en 2027.

### 4.5 Variantes y alternativas

| Opción | Tipo | Veredicto para Kotlin/Windows |
|---|---|---|
| **Skia + Skiko oficial** | C++ + binding Kotlin | **Mejor opción si aceptas JVM**; maduro en JVM, inexistente en K/N Windows |
| **Skiko fork bitsycore** | Fork MinGW | Único camino práctico para Skia nativo; riesgo de fork |
| **brahmkshatriya/skiko-native + compose-native** | Fork comunitario | Alternativa a bitsycore; misma categoría experimental |
| **Direct2D/DirectWrite** | API Windows | Mejor texto/IME/accesibilidad, cero dependencias, solo Windows; requiere shim COM desde K/N |
| **SkiaSharp 4.157** | .NET | Excelente si fuera .NET; no consumible desde K/N sin otro runtime |
| **rust-skia 0.157** | Rust | Rendimiento Skia real; build pesado y shim C |
| **tiny-skia** | Rust CPU | ~200 KiB, sin texto; no sirve para UI completa |
| **Vello 0.12** | Rust CPU/GPU | Prometedor; texto experimental; no producción 2026 |
| **femtovg 0.28** | Rust OpenGL ES | Ligero; sin D3D12 ni texto avanzado |
| **Blend2D** | C++ CPU | Raster CPU muy rápido; sin GPU ni texto avanzado |

### 4.6 Texto: la brecha con una app nativa

Pipeline de SkParagraph:

1. **ICU** para bidi, saltos de línea, grafemas y palabras.
2. **HarfBuzz** para shaping (kerning, ligaduras, scripts complejos).
3. **FontCollection** para familias, estilos y fallback.
4. **TextWrapper** y **TextLine** para líneas, bidi, justificación, elipsis y decoraciones.

En Windows, el `SkFontMgr` por defecto es **DirectWrite** para enumerar fuentes y rasterizar glifos, pero la composición final la hace Skia.

Problemas prácticos:

- **ClearType:** Skia no lee el ClearType Tuner. Compose pasa `PixelGeometry.UNKNOWN`, así que usa **antialiasing en escala de grises**, no subpíxel. En 1080p/125 % se nota; en 4K/200 % mucho menos.
- **Emoji:** Segoe UI Emoji funciona vía DirectWrite (COLR/CPAL). Noto Color Emoji CBDT/CBLC no funciona sin FreeType.
- **IME:** en JVM pasa por el puente AWT; funciona, pero históricamente frágil en HiDPI y CJK. En K/N nativo tendrías que implementar TSF.
- **Hyphenation:** SkParagraph no la soporta; solo soft hyphen, y el renderizado visible está desactivado por defecto.
- **Justificación:** básica, no TeX.

Si el producto es text-heavy (editor, chat, notas, código), **prueba tipografía antes de comprometerte**.

### 4.7 Rendimiento y latencia

- Swap chain de **2 buffers**, `DXGI_SWAP_EFFECT_FLIP_DISCARD`.
- Con vsync: `Present(1)` bloquea; latencia observada ~2 frames.
- Sin vsync: `Present(0)`; ~1 frame, pero sin `ALLOW_TEARING` y con más CPU/GPU.
- **No hay waitable object** de frame latency: no se puede hacer el patrón “esperar buffer antes de renderizar”.
- Resize con jank hasta Compose 1.13; el fix es opt-in (`skiko.rendering.windows.direct3DSynchronousLiveResize=true`).
- Blur/sombras por frame son caros: el benchmark de 500 tarjetas animadas dio p95 de **160 ms** en Compose frente a **8,5 ms** en egui/Slint. En listas normales, Compose mantiene 120 Hz.
- VRAM: Ganesh cachea hasta **256 MiB por contexto** por defecto; a 4K, dos backbuffers RGBA8 son ~66 MB; súmale atlas de glifos e imágenes.

**Reglas:** evita `Modifier.shadow`/blur por frame; cachea sombras como imagen; usa `graphicsLayer` solo para transform/alpha; `drawWithCache`, `remember` de `Paint`/`Path`; listas con keys estables; reduce overdraw.

---

## 5. Memoria y rendimiento en Kotlin/Native

### 5.1 GC actual

- **CMS (concurrent mark & sweep)** por defecto desde Kotlin 2.4.0. No generacional, no compactante.
- Marcado concurrente; **dos pausas stop-the-world** por colección (inicio y fin).
- Defaults del scheduler: `targetHeapBytes=10 MiB`, `targetHeapUtilization=0.5`, `heapTriggerCoefficient=0.9`, `regularGCInterval=10 s` (10–20 s).
- Weak references concurrentes por defecto.
- Si la app asigna más rápido de lo que el GC recoge, hay STW forzado.

**Pausas:** en iOS, con 300k objetos/s en el hilo principal, mediana 78 µs, p99 < 3,1 ms, máximo 13,7 ms. En escritorio el orden es similar, salvo heaps grandes o marcado que se alarga.

### 5.2 El GC no ve la memoria nativa

Este es el punto más importante:

- Skia, SDL, D3D, fuentes, texturas, buffers de audio y libmpv **no cuentan** para `targetHeapBytes`.
- Si el heap Kotlin es pequeño, el GC puede no ejecutarse y los recursos nativos crecen.
- El port de Compose nativo documentó un caso real de **50 → 190 MB** al navegar por este motivo; lo arreglaron con liberación determinista + `GC.collect()` periódico.
- Los finalizadores no son deterministas.

**Patrón correcto:** cada recurso nativo pesado tiene `close()`/`dispose()` explícito; `DisposableEffect`/`try/finally`; un “resource owner” por pantalla/ventana; `GC.collect()` solo en idle/hide/close.

### 5.3 Asignadores de RAM: qué funciona y qué no

#### La palanca nº 1: páginas del allocator por hilo

El allocator de K/N usa páginas de **256 KiB por clase de tamaño y por hilo**. En un servidor con muchos hilos se midió:

| Configuración | MB/hilo ajustados | Pico a 512 MiB |
|---|---:|---:|
| Default (256 KiB) | **2,96** | 268 MB |
| `fixedBlockPageSize=16` | **0,66** | 53 MB |
| `fixedBlockPageSize=4` | **0,40** | 39,5 MB |
| `-Xallocator=std` (legacy) | 0,06 | 24,5 MB |

La página de 16 KiB fue casi gratis en p99/CPU. En escritorio, con 10–19 hilos, el ahorro potencial es de **20–50 MB**.

**Recomendación:** probar `kotlin.native.binary.fixedBlockPageSize=16` (o 8/4) en release, midiendo private WS, p99 de frame, p99 de GC y CPU en scroll.

#### Otras opciones

- `kotlin.native.binary.pagedAllocator=false`: asigna por objeto; reduce RSS de arranque, pero el sweep es más lento. Experimental.
- `latin1Strings=true`: strings Latin-1; reduce binario/RAM. Experimental.
- `smallBinary=true`: `-Oz`; reduce tamaño, puede costar CPU.
- **Evita `-Xallocator=std`**: deprecado desde Kotlin 2.3.
- **mimalloc/jemalloc/rpmalloc no sustituyen el heap de Kotlin.** Solo tienen sentido en un shim C/C++, libmpv o código nativo propio.
- En Skia, limita `SkGraphics::SetResourceCacheTotalByteLimit` (32–64 MB) y libera surfaces/images al cerrar ventana.
- En SQLite, `cache_size` 8–16 MB, `mmap_size=0` en Windows, consultas paginadas.

### 5.4 Hilos

Presupuesto razonable para una app de escritorio:

- 1 main/UI, 1 render, 1 audio, 1 GC, 1 event loop/SDL, 4–8 IO, 1 timers → **10–14 hilos**.
- `Dispatchers.Default` limitado a núcleos físicos; `Dispatchers.IO` a 8–16, no 64.
- Evita `GlobalScope.launch` sin límite y “un hilo por descarga”.
- Cada hilo reserva 1 MiB de stack (committed solo lo usado) + TEB + estructuras.

### 5.5 Caches: presupuesto orientativo

| Caché | Límite |
|---|---:|
| Portadas decodificadas | 24–48 MB |
| Miniaturas | 8–16 MB |
| Metadatos/letras | 8–16 MB |
| SQLite page cache | 8–16 MB |
| Buffers de red | 4–8 MB |
| Ring buffer de audio | 1–4 MB |
| Texturas GPU | 32–64 MB |
| Fuentes/glyph atlas | 4–8 MB |
| **Total objetivo** | **80–140 MB** private WS |

Todo caché debe tener tamaño máximo, evicción, trim al minimizar/ocultar y telemetría de hits/misses/bytes.

### 5.6 Herramientas de medición en Windows

| Herramienta | Uso |
|---|---|
| **VMMap** | Primera parada: Image/Heap/Private Data/Stack/Page Table; snapshots y diff |
| **WPA + WPR** | ETW: CPU, heap allocations, VirtualAlloc lifetimes, GPU; el mejor para fugas nativas |
| **PerfView** | CPU/thread time; heap nativo y VirtualAlloc; sus vistas GC son .NET |
| **Superluminal** | Muestreo 8 kHz, timeline, call stacks; excelente para arranque y jank |
| **Visual Studio Diagnostics** | Heap nativo con snapshots; no entiende el allocator custom de K/N |
| **UMDH** | Diff de allocaciones del heap de Windows con stacks; requiere PDB |
| **kdump + kdumputil** | Grafo de objetos Kotlin → HPROF; solo heap Kotlin |
| **PresentMon / GPUView** | Frame time, present, VRAM |
| **`GC.lastGCInfo()` / `-Xruntime-logs=gc=info`** | Pausas y heap Kotlin |

**Ojo:** Task Manager muestra **private working set**, no RAM total. Mide private WS y private bytes por separado. La VRAM no aparece ahí.

### 5.7 Protocolo anti-fuga

1. Baseline: arranque, 60 s idle, medir private WS/bytes/WS/threads/handles/GPU.
2. Estrés: 100 ciclos de navegación, midiendo cada 10.
3. Idle: minimizar 5 min, medir; restaurar, medir.
4. Forzar `GC.collect()`: si el heap Kotlin vuelve pero private WS no, es nativo.
5. Kotlin: kdump + diff; buscar listas globales, `remember` sin `DisposableEffect`, listeners, caches sin límite.
6. Nativo: WPA/UMDH/Deleaker; GPUView para VRAM.
7. Soak 8 h: crecimiento < 10 % tras warmup y plateau, no línea recta.

### 5.8 Arranque y distribución

- **Release + LTO** por defecto; evita `enableReleaseBinaryCache` si priorizas tamaño/rendimiento.
- DCE: marca `internal`, evita `transitiveExport`, elimina dependencias/recursos no usados.
- Firma el build: reduce escaneo de Defender y mejora SmartScreen con el tiempo.
- Inicialización perezosa: nada de red/BD/audio/updater antes del primer frame.
- Splash nativo < 50 ms; ventana principal oculta hasta el primer frame.
- El binario K/N en Windows enlaza estáticamente `libgcc`, `libstdc++` y `winpthread`; **no requiere VC++ Redistributable** ni DLLs de MinGW (verificado con `objdump -p` en el demo).
- Si añades `libmpv`/`yt-dlp`, revisa sus dependencias y licencias; descarga lo pesado bajo demanda a `%LocalAppData%`.
- **MSIX** si quieres identidad, updates, asociaciones, startup task y desinstalación limpia. **NSIS/Velopack** si quieres control total y escritura en la carpeta de datos.
- **No hay target ARM64 nativo** en Kotlin/Native; el MSIX x64 corre bajo emulación.

---

## 6. Sensación nativa en Windows 11

### 6.1 La regla 80/20

La sensación nativa se gana sobre todo con **comportamiento**:

1. Teclado y foco.
2. IME.
3. Snap, sombra, esquinas, menú del sistema.
4. Accesibilidad (UIA, Narrator, alto contraste, text scaling).
5. Notificaciones, jump lists, taskbar, tray, asociaciones, drag & drop.
6. Tipografía y scroll.
7. Mica/Acrylic.

Si inviertes el orden, tendrás una app bonita que se siente rota.

### 6.2 Ventana: no uses `WS_POPUP`

Para la ventana principal conserva:

`WS_CAPTION | WS_SYSMENU | WS_THICKFRAME | WS_MINIMIZEBOX | WS_MAXIMIZEBOX`

y elimina el área no cliente en `WM_NCCALCSIZE`. No crees una ventana `WS_POPUP` sin frame “porque es más fácil”.

Si usas `WS_POPUP` pierdes, según el caso:

- Snap layouts y snapping por arrastre.
- Animaciones de minimizar/maximizar/restaurar.
- Sombra DWM.
- Menú del sistema (Alt+Espacio, clic derecho en el título).
- Comportamiento correcto en taskbar/Alt+Tab.
- Redondeo automático.
- DPI del área no cliente.

**Hit-testing:** `WM_NCHITTEST` usa coordenadas de pantalla. Devuelve `HTCAPTION` en la zona arrastrable, `HTMAXBUTTON` sobre el botón maximizar (para Snap Layouts), `HTLEFT`/`HTRIGHT`/etc. en bordes, `HTCLIENT` en contenido.

**El error clásico:** si el canvas es un child HWND (Skia, WebView2, SDL), el `WM_NCHITTEST` va al child y no al top-level; el snap se rompe. Tauri sufre exactamente esto. Renderiza en el top-level o subclasifica el child.

### 6.3 Mica y Acrylic

- **Mica** samplea el wallpaper una vez; es opaco y barato. **Mica Alt** tinta más fuerte. **Acrylic** samplea en vivo lo que hay detrás; solo para superficies transitorias.
- Se aplica con `DWMWA_SYSTEMBACKDROP_TYPE` (`DWMSBT_MAINWINDOW`, `TABBEDWINDOW`, `TRANSIENTWINDOW`) o con `MicaController` de WinAppSDK.
- Requiere build 22621+; `DWMWA_REDIRECTIONBITMAP_ALPHA` requiere 26100+.

**Mica + Skia:** es posible, pero no gratis.

- Necesitas swapchain de composición (`CreateSwapChainForComposition`) con **alpha premultiplicado**, visual de DirectComposition y ventana captioned.
- Si usas `WS_EX_LAYERED`/`UpdateLayeredWindow`, pierdes rendimiento y esquinas DWM.
- Las superficies transparentes no pueden usar subpíxel AA: **texto en escala de grises**.
- Microsoft dice que las ventanas con per-pixel alpha o window regions “no pueden ser redondeadas nunca”; si necesitas material real y esquinas/sombra nativas, hay que validar la ruta en 22621/26100/26200/26300.

**Recomendación pragmática:** **Mica en el chrome** (título, sidebar, paneles flotantes) y **canvas opaco** con el color de fallback de Mica. Se ve nativo, evita el impuesto de transparencia y conserva esquinas/sombras.

**Nunca simules Mica sampleando el wallpaper:** falla con slideshow, cambio de monitor, accent color, batería, alto contraste y ventana inactiva.

### 6.4 Title bar, DPI y multi-monitor

- Altura estándar: **32 px**; 48 px con búsqueda o PersonPicture.
- Icono 16×16 a 16 px del borde; título a 16 px del icono, Segoe UI Variable caption.
- Botones de sistema full-bleed; glifos Segoe Fluent Icons.
- Toda zona vacía del título debe ser arrastrable; doble clic maximiza/restaura; clic derecho abre menú del sistema.
- `PerMonitorV2` en el manifest; maneja `WM_DPICHANGED` con el rect sugerido; recrea la superficie Skia al cambiar DPI.
- No hardcodees 32/16/46 px; usa `GetDpiForWindow`/`GetSystemMetricsForDpi`.
- Guarda `WINDOWPLACEMENT` (rect normal, showCmd, monitor), no solo `GetWindowRect`.
- Al restaurar, verifica que el title bar sea visible; si el monitor desapareció, mueve al primario/más cercano.
- En maximizado, no dibujes sombra ni esquinas; Windows espera una ventana cuadrada.
- Respeta “Animation effects” apagado y “Transparencia” apagada.

### 6.5 Shell

| Característica | API | Nota |
|---|---|---|
| Notificaciones toast | `AppNotificationManager` (WinAppSDK) | No usar `ToastNotificationManager` legacy; apps elevadas no las soportan |
| Jump lists | `ICustomDestinationList` + `IShellLink` | Tareas con argumentos; funcionan sin la app corriendo |
| Progreso taskbar | `ITaskbarList3` | Esperar `TaskbarButtonCreated` |
| Thumbnail toolbar | `ITaskbarList3` | Máximo 7 botones |
| Tray | `Shell_NotifyIcon` | Re-agregar en `TaskbarCreated`; un icono por componente |
| Asociaciones | Manifest MSIX o `HKCU\Software\Classes` | Windows 11 decide el default; no te apropies |
| Drag & drop | OLE `IDropTarget`/`IDataObject` | UIPI bloquea apps elevadas |
| Context menu moderno | `IExplorerCommand` + MSIX/sparse | Solo aparece en el menú nuevo |
| Share | `IDataTransferManagerInterop` | Requiere identidad de paquete |
| Single instance | `AppInstance` | Redirigir activaciones, no abrir otra ventana |

**Menús y diálogos:** usa `TrackPopupMenuEx`, `IFileOpenDialog`/`IFileSaveDialog`, `TaskDialogIndirect`. Un file picker propio es uno de los errores más visibles.

### 6.6 Accesibilidad: el mayor coste oculto

Un canvas Skia es, para Windows, **una sola HWND**. Si no haces nada, UIA ve una ventana vacía o una imagen. Hay que construir un árbol de fragmentos UIA:

- `WM_GETOBJECT` + `UiaReturnRawElementProvider`/`UiaHostProviderFromHwnd`.
- `IRawElementProviderSimple` y `IRawElementProviderFragment` por elemento.
- Patrones: `Invoke`, `Toggle`, `Selection`, `ExpandCollapse`, `Value`, `RangeValue`, `Scroll`, `Text`, `Grid`, `Table`, `Transform`.
- Propiedades: `Name`, `ControlType`, `AutomationId`, `BoundingRectangle`, `IsEnabled`, `IsKeyboardFocusable`, `HasKeyboardFocus`, `IsOffscreen`, etc.
- **Texto en canvas:** `ITextProvider`/`ITextRangeProvider` es obligatorio para que Narrator lea, seleccione y navegue.
- Eventos: `UiaRaiseAutomationEvent(FocusChanged)`, `PropertyChanged`, `StructureChanged`, `NotificationEvent`.
- Lazy activation: no construyas el árbol completo en cada frame.

**AccessKit** (Rust, C ABI) implementa UIA para toolkits custom y puede ahorrar meses; lo usan egui, Slint, Bevy y GTK. Para K/N, compílalo como librería Rust con C ABI y expón una API plana.

**Obligaciones:** Tab/Shift+Tab, flechas, Enter/Space, Esc, F10, Shift+F10, foco visible, sin trampas de foco, alto contraste (4 temas), text scaling hasta 225 %, teclado táctil que no tape el campo, Narrator + NVDA/JAWS.

**Presupuesta 25–35 % del esfuerzo de UI** en accesibilidad e IME.

### 6.7 IME y teclado

- **TSF** es la ruta correcta para una app nueva; **IMM32** es legacy/fallback.
- Implementa `ITextStoreACP`, `ITfThreadMgr`, `ITfDocumentMgr`, `ITfContext`, `ITfContextOwnerCompositionSink`.
- Desactiva el IME cuando no hay campo (`ImmAssociateContextEx`/TSF Deactivate); cancela la composición al perder foco.
- Posiciona composición/candidatos en coordenadas de pantalla, con DPI y multi-monitor.
- Prueba Microsoft Pinyin, japonés, coreano, Sogou/WeType.
- Para layout latinoamericano: `ToUnicodeEx` con dead keys (`´`, `¨`), AltGr, `ñ`, vocales acentuadas; no asumas US.
- Touchpad de precisión: `WM_MOUSEWHEEL` con `zDelta=1`; acumula delta o haz scroll por píxeles; no añadas suavizado extra.
- `Ctrl+wheel` zoom, `Shift+wheel` horizontal; respeta `SPI_GETWHEELSCROLLLINES`.
- No interceptes `Win+...`, `Alt+Tab`, `Ctrl+Alt+Del`; `RegisterHotKey` solo para atajos globales reales.

### 6.8 Distribución y ciclo de vida

- **MSIX** desde el día 1 si quieres identidad, updates, asociaciones, startup task, context menu, share y desinstalación limpia.
- **NSIS per-user + Velopack** si quieres control total, escritura en `%LocalAppData%`, delta updates y evitar UAC.
- **Sparse MSIX** si ya tienes EXE/MSI y necesitas identidad sin abandonar tu instalador.
- Firma `.exe`, DLLs, instalador, desinstalador y updater; timestamp RFC 3161; mismo Publisher entre versiones.
- MSIX es read-only: `yt-dlp`, modelos y datos van a `%LocalAppData%`.
- Startup task: `Enabled=false` por defecto; si el usuario lo desactiva en Task Manager, no puedes reactivarlo.
- No hay hook de desinstalación en MSIX; escribe todo el estado en `ApplicationData`/`LocalAppData`.
- Crash reporting: WER/minidumps, PDBs, handler C++ (un crash nativo puede saltarse el handler de Kotlin).

---

## 7. Qué haría yo para PaltaSound

### 7.1 Punto de partida real

El repo ya está en una arquitectura razonable:

- Kotlin 2.4.10, Compose Multiplatform 1.12.0, JBR 25, Nucleus 3.0.0-dev, `nucleus.graalvm-runtime`.
- `jpackage` con NSIS; `libmpv` nativo para audio.
- Build release local reportado por la investigación: **~429 MB en disco**, de los cuales ~158 MB son runtime JBR, ~13,5 MB Skiko, ~36 MB `material-icons-extended`, ~13,8 MB SQLite y varios JNA/JNR duplicados.
- Arranque medido: ~418 MB working set / ~493 MB privados, sin llegar a ventana en 20 s en una de las pruebas (posible bandeja/red).

Estos números son de **una** máquina y no son un benchmark reproducible, pero apuntan a que el coste está en runtime + Skiko + librerías + recursos, no en el heap.

### 7.2 Plan recomendado (sin reescribir)

1. **Actualizar** Compose a 1.13.x y Kotlin a 2.4.21 (o la última estable), y activar **AOT/AppCDS** con JDK/JBR 25. Medir cold start a primera ventana con `Measure-Command` y árbol de procesos completo.
2. **Adelgazar el empaquetado**: `jlink` más agresivo, eliminar iconos no usados, excluir JNA/JNR duplicados, revisar SQLite y recursos. Objetivo: **150–250 MB** en disco, instalador **≤ 60 MB**.
3. **Medir RAM real** en reposo, visible, minimizado y tras 1 h: private WS + private bytes + VRAM. Ajustar `skiko.gpu.resourceCacheLimit`, caches de portadas, SQLite y buffers de audio. Objetivo: **≤ 150 MB private WS idle** para una app de música.
4. **Probar GraalVM native-image + PGO en una rama**, validando Ktor, Coil, SQLDelight, Koin y el JNI de mpv. Mantener el build JVM como fallback. Objetivo: arranque **≤ 600 ms**, pico **≤ 300 MB**.
5. **Solo si el footprint sigue siendo bloqueante**, dividir el core en KMP `mingwX64` y montar un shell **Win32/D2D o WinUI 3/Qt**. Es una reescritura de **6–12 meses** para un reproductor; no lo hagas por moda ni por benchmarks de macOS.

### 7.3 Si “sin JVM” es un requisito duro

Ordenado por coste/riesgo:

1. **K/N core + Win32/Direct2D/DirectWrite** — máxima eficiencia (45–80 MB, 150–300 ms), texto/IME/accesibilidad nativos, pero UI completa a mano y shim C++.
2. **K/N core + Qt Widgets** — 30–80 MB, maduro, libmpv directo; equipo C++/QML.
3. **Compose Desktop Native (bitsycore)** — 100 % Kotlin, 90–150 MB, arranque 150–400 ms; experimental, fork, IME/accesibilidad incompletos.
4. **Kotlin/Wasm + Tauri/WebView2** — sin JVM, UI web, 126–333 MB; no es “nativo” y depende de WebView2.

**No recomendado:** GraalVM + Compose con proyectos archivados, Graphite en producción, Skiko “a pelo” sin Compose, tiny-skia/Vello para una UI completa, `WS_POPUP` para la ventana principal, canvas transparente por defecto.

---

## 8. Metas numéricas realistas

### Perfil A — K/N + Win32/D2D (máxima eficiencia)

| Métrica | Meta |
|---|---:|
| Cold start a ventana p95 | ≤ 250 ms |
| Warm start p95 | ≤ 120 ms |
| Primer frame p95 | ≤ 500 ms |
| Private WS idle | 45–70 MiB |
| Private WS activo | 90–140 MiB |
| Pico | ≤ 180 MiB |
| CPU idle visible | ≤ 0,2 % |
| Hilos | ≤ 10 |
| Instalador | 20–35 MB |
| Instalado | 50–80 MiB |

### Perfil B — K/N + Compose nativo

| Métrica | Meta |
|---|---:|
| Cold start a ventana p95 | ≤ 400 ms |
| Warm start p95 | ≤ 200 ms |
| Private WS idle | 80–120 MiB |
| Private WS activo | 140–200 MiB |
| Pico | ≤ 260 MiB |
| CPU idle visible | ≤ 0,5 % |
| Hilos | ≤ 16 |
| Instalador | 35–50 MB |
| Instalado | 90–130 MiB |

### Perfil C — JVM + Compose + GraalVM/AOT (baseline actual)

| Métrica | Meta |
|---|---:|
| Cold start a ventana p95 | ≤ 600 ms |
| Warm start p95 | ≤ 300 ms |
| Private WS idle | 60–150 MiB |
| Private WS activo | 120–250 MiB |
| Instalador | 40–60 MB |
| Instalado | 80–130 MiB |

---

## 9. Riesgos principales

| Riesgo | Prob. | Impacto | Mitigación |
|---|---|---|---|
| JetBrains mantiene el “no” a native desktop | Alta | Alto | No apostar la v1 a Compose nativo |
| `mingwX64` sigue Tier 3 | Alta | Alto | Fijar versión, CI de smoke tests, presupuesto de actualización |
| Fork de Skiko/Skia | Alta | Alto | Vendorizar, CI propio, plan de upstream |
| Ecosistema sin klibs `mingwX64` | Alta | Alto | Vendorizar Koin/Coil/Navigation o evitar |
| COM/DirectX manual | Media-alta | Alto | Shim C++/WinRT con API C |
| UIA/TSF complejos | Alta | Alto | AccessKit + shim; pruebas con screen readers/IME reales |
| Texto sin ClearType | Alta | Medio | Canvas opaco o DirectWrite para texto; validar |
| Sin ARM64 nativo | Media | Medio | Emulación x64 o núcleo C++/Rust |
| Memoria nativa fuera del GC | Alta | Medio | `dispose()` explícito, caches acotadas, soak tests |
| Compose JVM pesado | Alta | Medio | GraalVM/AOT, caches, render on demand |
| SmartScreen/antivirus | Media | Medio | Firma consistente, Store, VM limpia |

---

## 10. Fuentes principales

**Kotlin / Compose / Skiko**
- Kotlin/Native targets (Tier 3): https://kotlinlang.org/docs/native-target-support.html
- Kotlin/Native memory manager: https://kotlinlang.org/docs/native-memory-manager.html
- Kotlin/Native binary options: https://kotlinlang.org/docs/native-binary-options.html
- What's new in Kotlin 2.4: https://kotlinlang.org/docs/whatsnew24.html
- CMP-2305 (declined): https://youtrack.jetbrains.com/issue/CMP-2305
- SKIKO-446: https://youtrack.jetbrains.com/issue/SKIKO-446
- Skiko: https://github.com/JetBrains/skiko
- Compose 1.13 (AOT): https://kotlinlang.org/docs/multiplatform/whats-new-compose-113.html
- Compose Desktop accessibility: https://kotlinlang.org/docs/multiplatform/compose-desktop-accessibility.html
- bitsycore/compose-desktop-native: https://github.com/bitsycore/compose-desktop-native
- brahmkshatriya/compose-native: https://github.com/brahmkshatriya/compose-native

**Skia / gráficos**
- Skia Graphite (Chromium): https://blog.google/chromium/introducing-skia-graphite-chromes/
- Skia Graphite backends: https://skia.googlesource.com/skia/+/refs/heads/main/src/gpu/graphite/
- Skia resource cache: https://github.com/google/skia/blob/main/src/gpu/ganesh/GrResourceCache.h
- Skiko D3D12 renderer: https://github.com/JetBrains/skiko/blob/master/skiko/skiko-platform/src/awtMain/cpp/windows/directXRenderer.cc
- SkiaSharp 4.157: https://github.com/mono/SkiaSharp/releases/tag/v4.157.0
- rust-skia 0.157: https://github.com/rust-skia/rust-skia/releases/tag/0.157.0
- Vello 0.12: https://github.com/linebender/vello
- Blend2D performance: https://blend2d.com/performance.html

**Rendimiento / memoria**
- K/N under load: https://kotlin.website/blog/native-under-load
- K/N container limit: https://kotlin.website/blog/under-a-container-limit
- Nucleus benchmarks: https://nucleusframework.dev/en/docs/performance/benchmarks/
- Zenn 15 frameworks: https://zenn.dev/mizugeeks/articles/1019cf2353d343
- ui.surf GPU UI frameworks: https://ui.surf/en/articles/gpu-ui-frameworks-ai-era
- VMMap: https://learn.microsoft.com/en-us/sysinternals/downloads/vmmap
- WPA heap: https://learn.microsoft.com/en-us/windows-hardware/test/wpt/memory-footprint-optimization-exercise-2
- EcoQoS: https://learn.microsoft.com/en-us/windows/win32/procthread/quality-of-service
- `timeBeginPeriod`: https://learn.microsoft.com/en-us/windows/win32/api/timeapi/nf-timeapi-timebeginperiod

**Windows / native feel**
- Mica: https://learn.microsoft.com/en-us/windows/apps/design/style/mica
- Mica en Win32: https://learn.microsoft.com/en-us/windows/apps/desktop/modernize/ui/apply-mica-win32
- Snap layouts: https://learn.microsoft.com/en-us/windows/apps/desktop/modernize/ui/apply-snap-layout-menu
- Title bar: https://learn.microsoft.com/en-us/windows/apps/design/basics/titlebar-design
- High DPI: https://learn.microsoft.com/en-us/windows/win32/hidpi/high-dpi-desktop-application-development-on-windows
- UIA providers: https://learn.microsoft.com/en-us/windows/win32/winauto/uiauto-providersoverview
- TextPattern: https://learn.microsoft.com/en-us/windows/win32/winauto/uiauto-about-text-and-textrange-patterns
- TSF text stores: https://learn.microsoft.com/en-us/windows/win32/tsf/text-stores
- Notificaciones: https://learn.microsoft.com/en-us/windows/apps/develop/notifications
- ITaskbarList3: https://learn.microsoft.com/en-us/windows/win32/api/shobjidl_core/nn-shobjidl_core-itaskbarlist3
- Context menu moderno: https://learn.microsoft.com/en-us/windows/apps/desktop/modernize/integrate-packaged-app-with-file-explorer
- MSIX auto-update: https://learn.microsoft.com/en-us/windows/msix/app-installer/auto-update-and-repair--overview
- Velopack: https://docs.velopack.io/packaging/overview
- AccessKit: https://github.com/sig-a11y/AccessKit

---

## 11. Conclusión

- **La utopía “Kotlin puro, sin JVM, Skia, 30 MB de RAM y sensación 100 % nativa” no existe hoy como stack maduro en Windows.** Existe como combinación de piezas experimentales que hay que mantener.
- **Kotlin/Native sí es ligero en el núcleo** (arranque de milisegundos, 20 MiB en un servicio), pero **la UI gráfica pone el suelo en 80–150 MiB** y añade riesgos de ecosistema, IME, accesibilidad y toolchain.
- **La mejor decisión para PaltaSound no es reescribir, sino medir y exprimir el stack actual**: Compose 1.13 + AOT, empaquetado más fino, caches acotadas, GraalVM + PGO. Si el requisito de ligereza extrema se vuelve producto, el siguiente paso es un shell nativo con núcleo K/N, no un fork de Compose.
- **La sensación nativa se gana con teclado, foco, IME, snap, accesibilidad y ciclo de vida**, no con Mica. Ese es el orden correcto de inversión.
