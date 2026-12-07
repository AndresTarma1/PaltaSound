# Botones compartidos

Todas las pantallas y componentes desktop consumen esta familia:

- `PButton`, `PButtonOutline`, `PButtonTonal`, `PButtonText`.
- `PButtonIcon`, `PButtonIconFilled`, `PButtonIconTonal`, `PButtonIconOutline`.
- `PButtonToggle` para selección y `PButtonFab` para acciones flotantes.
- `PButtonPill` para texto/icono/carga y `PButtonItemAction` para acciones compactas.

Los componentes conservan interacción, foco, teclado y estado deshabilitado de Material.
Los callbacks y el estado siguen perteneciendo a la pantalla.

## Material

`glass = PButtonGlass.Auto` sigue `LocalLiquidGlass` (valor predeterminado).
`Off` fuerza Material; `On` solicita Glass. Sin una fuente Haze válida se usa Material.
La fuente predeterminada es el fondo ambiental (rail), después el contenido.
Los overlays pueden pasar su propio `hazeState`; no creen ramas Glass/Material en la pantalla.

Todos los botones usan `AppShapes.medium`, incluidos iconos, miniPlayer, FAB y toggle (normal, pulsado y seleccionado). La forma se define solo en `PButtons.kt` y no se sobrescribe desde las pantallas; Glass y Material reciben la misma forma.

Colores, padding, estado, interactionSource y contenido son parámetros.
`glassContainerColor` y `glassContentColor` permiten ajustar contraste sobre portadas.
El overload de icono con ImageVector conserva los parámetros de ajuste óptico.

```kotlin
PButtonOutline(onClick = onSave, enabled = canSave) {
    Text("Guardar")
}
PButtonPill(onClick = onSync, text = "Sincronizar", loading = syncing)
PButtonIcon(onClick = onClose, imageVector = Icons.Default.Close,
    contentDescription = "Cerrar", glass = PButtonGlass.Off)
```

Añadir nuevas variantes aquí, reutilizando la política y el modificador compartidos.
Los controles de dominio (p. ej. reproducción) solo deben configurar estos botones.
