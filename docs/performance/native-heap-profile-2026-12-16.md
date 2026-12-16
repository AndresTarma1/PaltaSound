# Perfil de memoria nativa — 16 de diciembre de 2026

## Alcance

Se inició la instalación de PaltaSound desde VMMap con **Launch and trace a new process** (PID 5920). Se tomaron tres exportaciones CSV del mismo proceso:

1. Inicio visible, canción en pausa y antes del primer play.
2. Tras iniciar la reproducción, sin navegar.
3. Tras abrir Buscar, Biblioteca, un artista, el reproductor expandido, Letras y Cola.

Los CSV originales se conservan fuera del repositorio, en el directorio local de diagnóstico de Codex. No se versionan: contienen direcciones de memoria y rutas locales.

VMMap expresa sus cifras en KiB. La tabla siguiente las convierte a MiB (KiB / 1024).

| Métrica | Antes | Primer play | Navegación | Cambio total |
|---|---:|---:|---:|---:|
| Working set total | 329,2 | 365,2 | 408,9 | +79,8 |
| Working set privado | 221,2 | 242,9 | 282,8 | +61,6 |
| Heap: working set privado | 107,5 | 119,1 | 164,6 | +57,1 |
| Private Data: working set privado | 106,0 | 113,5 | 108,3 | +2,3 |
| Memoria privada comprometida | 467,7 | 501,2 | 585,7 | +118,0 |

## Hallazgos

- `libmpv-2.dll` no figura antes del primer play y sí aparece después. El primer play aumentó el working set total unos **36,1 MiB** y el privado unos **21,7 MiB**. De ese último aumento, **11,6 MiB** corresponden a Heap. La aparición de la DLL confirma carga diferida; no prueba por sí sola que todas las asignaciones nuevas sean de MPV.
- La navegación posterior añadió unos **43,7 MiB** al working set total y **39,9 MiB** al privado. El Heap creció **45,4 MiB** mientras Private Data residente disminuyó unos **5,2 MiB**. Los bloques positivos más grandes en esta fase fueron un heap nuevo de **32,0 MiB** (Heap ID 10) y otro de **15,8 MiB** (Heap ID 1). El ID identifica un heap de Windows, no al módulo que llamó al asignador.
- El crecimiento de memoria privada comprometida no equivale al aumento de RAM residente. Para evaluar ahorro real, comparar principalmente working set privado y total junto con latencia y fallos de página.

## Límite de atribución

La exportación CSV de VMMap clasifica regiones, pero no conserva las pilas de cada asignación. El árbol global de llamadas del proceso instrumentado llegó a consumir más de **4 GiB** en VMMap y dejó de responder. Se detuvo solo VMMap para proteger la sesión. **Fue un error dejar abierta la instancia instrumentada de PaltaSound:** la instrumentación de asignaciones permanece en ese proceso y puede ralentizarlo aunque VMMap ya esté cerrado. El usuario cerró esa instancia posteriormente. En futuras pruebas se debe cerrar también la app instrumentada al terminar. Por ello, **no hay evidencia suficiente para repartir los 57,1 MiB de crecimiento de Heap entre MPV, Skia, decodificación de imágenes y el runtime**.

Windows Performance Recorder y Windows Performance Analyzer están instalados. Se intentó activar el seguimiento de heaps de WPR, pero Windows devolvió `0x80070005` (acceso denegado) porque la configuración requiere privilegios de administrador. No quedó activada. Para atribuir llamadas en una próxima sesión, usar una captura WPR con elevación, reiniciar la app tras habilitar `HeapTracingConfig`, filtrar `paltasound.exe` por pila en WPA y desactivar la configuración al finalizar. Un registro de VirtualAlloc separado cubriría las regiones Private Data.

## Interpretación práctica

El primer play explica una parte del crecimiento, y la mayor parte del aumento privado posterior aparece al navegar. La siguiente optimización debe basarse en pilas de asignación de la fase de navegación o en un experimento más pequeño que abra una sola pantalla por vez. Esta medición no justifica todavía cambiar el límite de heap de GraalVM, el GC ni el backend gráfico.
