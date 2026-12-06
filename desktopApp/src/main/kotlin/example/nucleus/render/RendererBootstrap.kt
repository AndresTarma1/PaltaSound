package example.nucleus.render

/**
 * Opt-in renderer selection. The call must happen before any Compose scene
 * or graphics object is created.
 */
object RendererBootstrap {
    private const val PROPERTY = "paltasound.renderer"
    private const val BLEND2D = "blend2d"
    private const val INSTALLER = "blend.compose.NucleusBlendBackend"

    @Volatile
    private var state: RendererState = RendererState.Skia

    fun initialize(): RendererState {
        if (System.getProperty(PROPERTY, "skia").trim().lowercase() != BLEND2D) {
            state = RendererState.Skia
            return state
        }

        return runCatching {
            Class.forName(INSTALLER)
                .getMethod("install")
                .invoke(null)
            RendererState.Blend2D.also {
                state = it
                println("[renderer] NewRender Blend2D backend registered")
            }
        }.getOrElse { error ->
            state = RendererState.Skia
            val cause = error.cause ?: error
            System.err.println(
                "[renderer] Blend2D unavailable; falling back to Skia: " +
                    "${cause.javaClass.simpleName}: ${cause.message}",
            )
            state
        }
    }

    fun current(): RendererState = state
}

enum class RendererState {
    Skia,
    Blend2D,
}
