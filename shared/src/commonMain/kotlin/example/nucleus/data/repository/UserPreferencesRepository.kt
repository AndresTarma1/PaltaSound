package example.nucleus.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import example.nucleus.lyrics.DefaultEnabledLyricsSources
import example.nucleus.lyrics.LyricsProviderSettings
import example.nucleus.lyrics.LyricsSource
import example.nucleus.lyrics.normalizeLyricsSourceOrder
import example.nucleus.utils.PendingAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.json.Json

/** Valor sentinela para la posición del overlay que nunca ha sido configurada por el usuario. */
const val OVERLAY_POS_UNSET = Int.MIN_VALUE

enum class AudioQuality {
    LOW, NORMAL, HIGH
}

enum class ThemeMode {
    SYSTEM, DARK, LIGHT
}

/**
 * Modo principal de la aplicación: música (YouTube Music) o vídeo (YouTube).
 * Cada uno tiene su propia barra de navegación y su pantalla inicial.
 */
enum class AppMode {
    MUSIC, YOUTUBE
}

/** Qué tan oscuras son las superficies del tema oscuro. DIM = gris oscuro teñido, BLACK = negro puro (AMOLED). */
enum class DarkLevel {
    DIM, BLACK
}

/** Estilo de diseño general. ISLANDS = tarjetas redondeadas y espaciadas (actual). ATTACHED = de borde a borde, compacto. SQUARE = armazón cuadrado con bordes separadores entre regiones. */
enum class LayoutMode {
    ATTACHED, SQUARE
}

/** Estilo visual del mini reproductor. BAR = barra pegada al borde inferior de la ventana. FLOATING = tarjeta flotante sobre el contenido. DOCKED = integrado al final de las pantallas. */
enum class MiniPlayerStyle {
    BAR, FLOATING, FLOATING_COMPACT, DOCKED
}

/** Diseño interno del mini reproductor; Flotante + compacto mantiene su layout propio. */
enum class MiniPlayerDesign {
    EXPRESSIVE, CENTERED, MINIMAL
}

/** Fondo de la tarjeta del mini reproductor flotante. SOLID = color sólido del chrome. COVER = carátula desenfocada con gradiente de sus colores. TRANSLUCENT = semitransparente. */
enum class MiniPlayerBackgroundStyle {
    SOLID, COVER, TRANSLUCENT
}

/** Estilos del navigationRail **/
enum class NavigationRailStyle{
    DEFAULT, WIDE, COMPACT, FAB
}

/** Panel lateral derecho: Cola, Letras o Listen Together. */
enum class SidePanelKind {
    HIDDEN, QUEUE, LYRICS, LISTEN_TOGETHER
}

/**
 * Cuánto se redondean los componentes: botones, cards, chips, menús, campos.
 *
 * Es independiente de [LayoutMode]: aquel decide cómo se reparte la superficie (islas flotantes
 * frente a pegado), este decide el carácter de las formas. Se multiplica sobre la escala base de
 * formas de la app (`AppShapes` en el módulo de UI), de forma que un solo ajuste reescala los ocho
 * roles de M3 de una vez, en vez de tener un ajuste por componente.
 *
 * El factor es un multiplicador del radio base, no un dp absoluto: así la jerarquía entre roles se
 * mantiene (un `small` sigue siendo más pequeño que un `extraLarge`) en vez de aplanarse.
 */
enum class CornerStyle(val scale: Float) {
    /** Redondeo suave, el de por defecto: la escala actual de la app. */
    SOFT(1.0f),

    /** Más marcado, estilo M3 Expressive: todo más redondeado. */
    ROUNDED(1.35f),

    /** apenas redondeado: componentes casi rectos, tipo Windows 11. */
    SHARP(0.45f),

    /** Sin redondeo: esquinas rectas. */
    RECTANGULAR(0.0f),
}

// ── Escala tipográfica de las letras sincronizadas ──
//
// Réplica del modelo de Sonora (crates/ui/src/metrics.rs y crates/views/src/chrome/aside.rs):
// un tamaño BASE que depende del tamaño de la ventana, y encima un multiplicador que es lo único
// que el usuario toca. Antes esto era un sp absoluto y por eso la letra se veía grande en ventanas
// pequeñas y pequeña en las grandes: el responsive estaba al revés.

/** `theme.text(Text::Title) + FULLSCREEN_VERSE_GROWTH`: 14 × 1.69 + 3 ≈ 27. */
const val LYRICS_TEXT_SIZE_BASE = 27f

/** Ventana en la que el texto deja de crecer: `LYRICS_FRAME` de Sonora, 1152×648. */
const val LYRICS_FRAME_WIDTH = 1152f
const val LYRICS_FRAME_HEIGHT = 648f

/** Techo de crecimiento: `LYRICS_FRAME_MOST = 2.0`. */
const val LYRICS_FRAME_MOST = 2f

/** `ui::MIN_LYRICS_SCALE` / `ui::MAX_LYRICS_SCALE` de Sonora. */
const val LYRICS_TEXT_SCALE_MIN = 0.6f
const val LYRICS_TEXT_SCALE_MAX = 2f
const val LYRICS_TEXT_SCALE_DEFAULT = 1f

/** `ui::LEADING = 1.25`, el interlineado como cociente del tamaño de la letra. */
const val LYRICS_LINE_SPACING_DEFAULT = 1.25f
const val LYRICS_LINE_SPACING_MIN = 1f
const val LYRICS_LINE_SPACING_MAX = 2f

/**
 * Tamaño de letra con el que se calcularon los sp absolutos viejos (40f). Solo sirve para migrar el
 * interlineado guardado, que era un sp y ahora es un cociente.
 */
const val LYRICS_TEXT_SIZE_MIGRATION_BASE = 40f

/**
 * Estilo visual de la barra de progreso de reproducción, elegido desde un diálogo de vista previa.
 *  - WAVY: garabato animado (estilo Metrolist).
 *  - LINEAR: barra plana delgada con un pulgar de punto redondo (estilo Spotify).
 *  - MATERIAL: el control deslizante grueso estándar de Material 3 con un amplio mango.
 *  - MINIMAL: una línea delgada de seguimiento sin pulgar hasta que se arrastra.
 */
enum class TitleBarCenterContent {
    /** Canción actual (comportamiento clásico). */
    NOW_PLAYING,
    /** Campo de búsqueda con atajo Ctrl+S. */
    SEARCH,
}

enum class SeekBarStyle {
    WAVY, LINEAR, MATERIAL, MINIMAL
}

/** Normalización de volumen (LUFS) vía filtro loudnorm de mpv, como Metrolist. */
enum class LoudnessLevel(val lufs: Int) {
    OFF(-1), AGGRESSIVE(-7), LOUD(-11), BALANCED(-14), QUIET(-19)
}

enum class AppLocale(val tag: String?) {
    SYSTEM(null), ES("es"), EN("en")
}

enum class YouTubeRegion(val gl: String, val hl: String) {
    SYSTEM("", ""),
    US("US", "en"),
    CO("CO", "es"),
    MX("MX", "es"),
    AR("AR", "es"),
    BR("BR", "pt"),
    CL("CL", "es"),
    PE("PE", "es"),
    EC("EC", "es"),
    VE("VE", "es"),
    CA("CA", "en"),
}

enum class ThemePalette(val primary: Long, val secondary: Long) {
    DEFAULT(0xFF687988, 0xFF72787E),
    OCEANO(0xFF0288D1, 0xFF0277BD),
    BOSQUE(0xFF2E7D32, 0xFF388E3C),
    ATARDECER(0xFFC62828, 0xFFEF6C00),
    PURPURA(0xFF6A1B9A, 0xFF8E24AA),
    TEAL(0xFF00695C, 0xFF00897B),
    AMBAR(0xFFFF8F00, 0xFFFFA000),
    INDIGO(0xFF283593, 0xFF3949AB),
    YTMUSIC(0xFFFF0033, 0xFFB00020)
}

enum class ThemePaletteStyle {
    TONAL_SPOT, VIBRANT, EXPRESSIVE, RAINBOW, FRUIT_SALAD, MONOCHROME, NEUTRAL, CONTENT
}

enum class LibraryViewMode {
    GRID, LIST
}

/** Cómo se desplazan las filas horizontales (Home, búsqueda, biblioteca, etc.). */
enum class HorizontalScrollMode {
    /** Barra de scroll horizontal bajo la fila (comportamiento clásico). */
    SCROLLBAR,
    /** Sin barra: botones laterales superpuestos que aparecen al hacer hover. */
    BUTTONS,
}

/** Ritmo del movimiento de la interfaz. */
enum class MotionProfile {
    /** Un poco más pausado y fluido; ideal para transiciones amplias. */
    FLUID,
    /** Ritmo actual de la app. */
    BALANCED,
    /** Sin animaciones: todo cambia de golpe. */
    INSTANT,
}

/** Cuánto tiñe la paleta al resto de superficies fuera de acciones/selección. */
enum class TintIntensity {
    FULL,
    BALANCED,
    MINIMAL,
}

/** Densidad general de filas, tarjetas y rejillas. */
enum class UiDensity {
    COMFORTABLE,
    COMPACT,
}

/** Modo de ventana del reproductor de vídeo de una canción. */
enum class SongVideoWindowMode {
    FULLSCREEN,
    MAXIMIZED,
}

/** Calidad máxima del vídeo de una canción (AUTO = hasta 1080p, como YouTube Music). */
enum class SongVideoQuality(val maxHeight: Int) {
    AUTO(1080),
    P1080(1080),
    P720(720),
    P480(480),
    P360(360),
    P240(240),
    P144(144),
}

/** Tamaño de la carátula grande de Now Playing. */
enum class NowPlayingCoverSize {
    SMALL,
    MEDIUM,
    LARGE,
}

/** Clave fija de la sección de canciones recientes en Inicio. */
const val HOME_RECENT_SECTION_KEY = "__recent__"

enum class BackgroundStyle {
    // GRADIENT y BLURRED_COVER se conservan solo para poder migrar configuraciones
    // antiguas al fondo sólido; la interfaz ya no los ofrece.
    GRADIENT, BLURRED_COVER, SOLID_COLOR
}

/** Diseño visual de la pantalla Now Playing, inspirado en grandes reproductores.
 *  YOUTUBE_MUSIC = carátula centrada con fondo borroso ambiental.
 *  APPLE_MUSIC   = carátula grande a la izquierda y panel frosted a la derecha.
 *  SPOTIFY       = fondo degradado oscuro desde la carátula y tipografía grande. */
enum class NowPlayingDesign {
    YOUTUBE_MUSIC, APPLE_MUSIC, SPOTIFY
}

class UserPreferencesRepository(private val dataStore: DataStore<Preferences>) {

    private object PreferencesKeys {
        val AUDIO_QUALITY = stringPreferencesKey("audio_quality")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val APP_MODE = stringPreferencesKey("app_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val USE_SYSTEM_ACCENT_COLOR = booleanPreferencesKey("use_system_accent_color")
        val HIGH_RES_COVER = booleanPreferencesKey("high_res_cover")
        val CROSSFADE = booleanPreferencesKey("crossfade")
        val CROSSFADE_DURATION = intPreferencesKey("crossfade_duration_seconds")
        val CACHE_IMAGES = booleanPreferencesKey("cache_images")
        val IMAGES_ENABLED = booleanPreferencesKey("images_enabled")
        val MINIMIZE_TO_TRAY = booleanPreferencesKey("minimize_to_tray")
        val TRIM_MEMORY_ON_TRAY = booleanPreferencesKey("trim_memory_on_tray")
        val LAUNCH_AT_STARTUP = booleanPreferencesKey("launch_at_startup")
        val WINDOW_WIDTH = intPreferencesKey("window_width")
        val WINDOW_HEIGHT = intPreferencesKey("window_height")
        val WINDOW_MAXIMIZED = booleanPreferencesKey("window_maximized")
        val SHOW_SONG_INFO_PANEL = booleanPreferencesKey("show_song_info_panel")
        val EQUALIZER_BANDS = stringPreferencesKey("equalizer_bands")
        val THEME_PALETTE = stringPreferencesKey("theme_palette")
        val THEME_PALETTE_STYLE = stringPreferencesKey("theme_palette_style")
        val THEME_CUSTOM_SEED = intPreferencesKey("theme_custom_seed")
        val LIBRARY_VIEW_MODE = stringPreferencesKey("library_view_mode")
        val HORIZONTAL_SCROLL_MODE = stringPreferencesKey("horizontal_scroll_mode")
        val LOCALE = stringPreferencesKey("locale")
        val YOUTUBE_REGION = stringPreferencesKey("youtube_region")
        val DARK_LEVEL = stringPreferencesKey("dark_level")
        val LAYOUT_MODE = stringPreferencesKey("layout_mode")
        val CORNER_STYLE = stringPreferencesKey("corner_style")
        val YTM_SYNC = booleanPreferencesKey("ytm_sync_enabled")
        val LAST_FULL_SYNC_AT = longPreferencesKey("last_full_sync_at")
        val OVERLAY_HOTKEY_ENABLED = booleanPreferencesKey("overlay_hotkey_enabled")
        val OVERLAY_HOTKEY_CODE = intPreferencesKey("overlay_hotkey_code")
        val OVERLAY_HOTKEY_MODS = intPreferencesKey("overlay_hotkey_mods")
        val OVERLAY_HOTKEY_LABEL = stringPreferencesKey("overlay_hotkey_label")
        val OVERLAY_POS_X = intPreferencesKey("overlay_pos_x")
        val OVERLAY_POS_Y = intPreferencesKey("overlay_pos_y")
        val LT_USERNAME = stringPreferencesKey("listen_together_username")
        val LT_ENABLED = booleanPreferencesKey("listen_together_enabled")
        val LT_SERVER_URL = stringPreferencesKey("listen_together_server_url")
        // Pares userId\tusername separados por saltos de linea.
        val LT_BLOCKED = stringPreferencesKey("listen_together_blocked_users")
        val LT_AUTO_ACCEPT_SUGGESTIONS = booleanPreferencesKey("listen_together_auto_accept_suggestions")
        val LT_AUTO_ACCEPT_PARTICIPANTS = booleanPreferencesKey("listen_together_auto_accept_participants")
        val LAST_ACCOUNT_ID = stringPreferencesKey("last_account_id")
        val OFFLINE_MODE = booleanPreferencesKey("offline_mode_enabled")
        val PENDING_ACTIONS = stringPreferencesKey("pending_sync_actions")
        val SEEK_BAR_STYLE = stringPreferencesKey("seek_bar_style")
        val TITLE_BAR_CENTER = stringPreferencesKey("title_bar_center")
        val SHOW_APP_NAME_IN_TITLE_BAR = booleanPreferencesKey("show_app_name_in_title_bar")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val APP_BACKGROUND = stringPreferencesKey("app_background_style")

        val SCALE_UI = floatPreferencesKey("scale_ui")

        val VOLUMEN = intPreferencesKey("volumen")
        val IMAGE_DISK_CACHE_MB = intPreferencesKey("image_disk_cache_mb")
        val IMAGE_MEMORY_CACHE_MB = intPreferencesKey("image_memory_cache_mb")
        val API_DISK_CACHE_MB = intPreferencesKey("api_disk_cache_mb")
        val NAVIGATION_RAIL_STYLE = stringPreferencesKey("navigation_rail_style")
        val MINI_PLAYER_STYLE = stringPreferencesKey("mini_player_style")
        val MINI_PLAYER_DESIGN = stringPreferencesKey("mini_player_design")
        val MINI_PLAYER_BG_STYLE = stringPreferencesKey("mini_player_bg_style")
        val NOW_PLAYING_BACKGROUND = stringPreferencesKey("now_playing_background")
        val NOW_PLAYING_DESIGN = stringPreferencesKey("now_playing_design")
        val SELECTED_FONT = stringPreferencesKey("selected_font")
        val PREFERENCES_MIGRATION_VERSION = intPreferencesKey("preferences_migration_version")
        val ANIMATIONS_ENABLED = booleanPreferencesKey("animations_enabled")
        val NOW_PLAYING_AUTO_HIDE = booleanPreferencesKey("now_playing_auto_hide")
        val TASKBAR_WIDGET_ENABLED = booleanPreferencesKey("taskbar_widget_enabled")
        val LOUDNESS_LEVEL = stringPreferencesKey("loudness_level")
        val SAVED_QUEUE = stringPreferencesKey("saved_queue")
        val SAVED_QUEUE_SHUFFLE = booleanPreferencesKey("saved_queue_shuffle")
        val SAVED_QUEUE_REPEAT = stringPreferencesKey("saved_queue_repeat")
        val QUEUE_PERSISTENCE_ENABLED = booleanPreferencesKey("queue_persistence_enabled")
        val LYRICS_TEXT_SIZE = floatPreferencesKey("lyrics_text_size")
        val LYRICS_LINE_SPACING = floatPreferencesKey("lyrics_line_spacing")
        val LYRICS_KARAOKE_ENABLED = booleanPreferencesKey("lyrics_karaoke_enabled")
        val LYRICS_BLUR_ENABLED = booleanPreferencesKey("lyrics_blur_enabled")
        val LYRICS_ROMANIZE = booleanPreferencesKey("lyrics_romanize")
        val LYRICS_OFFSET_MS = intPreferencesKey("lyrics_offset_ms")
        val LYRICS_PROVIDER_ORDER = stringPreferencesKey("lyrics_provider_order")
        val LYRICS_PROVIDER_ENABLED = stringPreferencesKey("lyrics_provider_enabled")
        val LYRICS_WORD_SYNCED_FIRST = booleanPreferencesKey("lyrics_word_synced_first")
        val LOG_TO_FILE = booleanPreferencesKey("log_to_file")
        val LOG_VERBOSE = booleanPreferencesKey("log_verbose")
        val SABR_ENABLED = booleanPreferencesKey("sabr_enabled")
        val HIDE_VIDEO_SONGS = booleanPreferencesKey("hide_video_songs")
        val AUTOPLAY_ENABLED = booleanPreferencesKey("autoplay_enabled")
        val SONG_VIDEO_ENABLED = booleanPreferencesKey("song_video_enabled")
        val SONG_VIDEO_WINDOW_MODE = stringPreferencesKey("song_video_window_mode")
        val SONG_VIDEO_QUALITY = stringPreferencesKey("song_video_quality")
        val LIQUID_GLASS_ENABLED = booleanPreferencesKey("liquid_glass_enabled")
        val REDUCE_TRANSPARENCY = booleanPreferencesKey("reduce_transparency")
        val HIGH_CONTRAST = booleanPreferencesKey("high_contrast")
        val TINT_INTENSITY = stringPreferencesKey("tint_intensity")
        val MOTION_PROFILE = stringPreferencesKey("motion_profile")
        val UI_DENSITY = stringPreferencesKey("ui_density")
        val RAIL_TRANSLUCENT = booleanPreferencesKey("rail_translucent")
        val SIDE_PANEL_LAST = stringPreferencesKey("side_panel_last")
        val SIDE_PANEL_OPEN = booleanPreferencesKey("side_panel_open")
        val NOW_PLAYING_COVER_SIZE = stringPreferencesKey("now_playing_cover_size")
        val NOW_PLAYING_COVER_SHADOW = booleanPreferencesKey("now_playing_cover_shadow")
        val NOW_PLAYING_COVER_REFLECTION = booleanPreferencesKey("now_playing_cover_reflection")
        val NOW_PLAYING_AUTO_HIDE_DELAY_SECONDS = intPreferencesKey("now_playing_auto_hide_delay_seconds")
        val CANVAS_ENABLED = booleanPreferencesKey("canvas_enabled")
        val CANVAS_FULLSCREEN = booleanPreferencesKey("canvas_fullscreen")
        val HOME_HIDDEN_SECTIONS = stringPreferencesKey("home_hidden_sections")
        val HOME_SECTION_ORDER = stringPreferencesKey("home_section_order")
        val HOME_KNOWN_SECTIONS = stringPreferencesKey("home_known_sections")
        val LIQUID_GLASS_BLUR = floatPreferencesKey("liquid_glass_blur")
        val LIQUID_GLASS_BASE_ALPHA = floatPreferencesKey("liquid_glass_base_alpha")
        val LIQUID_GLASS_SPECULAR = floatPreferencesKey("liquid_glass_specular")
        val LIQUID_GLASS_REFRACTION = floatPreferencesKey("liquid_glass_refraction")
        val DISCORD_RPC_ENABLED = booleanPreferencesKey("discord_rpc_enabled")
        val DISCORD_ACCESS_TOKEN = stringPreferencesKey("discord_access_token")
        val DISCORD_REFRESH_TOKEN = stringPreferencesKey("discord_refresh_token")
        val DISCORD_EXPIRES_AT = longPreferencesKey("discord_expires_at")
        val DISCORD_DEVICE_VENDOR_ID = stringPreferencesKey("discord_device_vendor_id")
        val DISCORD_CLIENT_UUID = stringPreferencesKey("discord_client_uuid")
        // Migración JVM -> GraalVM Native Image (0.9.3+).
        val NATIVE_MIGRATION_DISMISSED_VERSION = stringPreferencesKey("native_migration_dismissed_version")
        val NATIVE_MIGRATION_ATTEMPTED_VERSION = stringPreferencesKey("native_migration_attempted_version")
    }


    /** Factor de escala de la UI (zoom de interfaz), independiente del DPI real del sistema.
     *  1.0f = 100% (normal). Se aplica como multiplicador sobre LocalDensity.current.density. */
    val uiScale: Flow<Float> = dataStore.data.map { it[PreferencesKeys.SCALE_UI] ?: 1.0f }

    suspend fun setUiScale(scale: Float) {
        dataStore.edit { it[PreferencesKeys.SCALE_UI] = scale.coerceIn(0.7f, 2.0f) }
    }

    /** Nombre de la familia de fuentes instalada en el sistema elegida por el usuario. Vacío = la predeterminada de Compose. */
    val selectedFont: Flow<String> = dataStore.data.map { it[PreferencesKeys.SELECTED_FONT] ?: "" }

    suspend fun setSelectedFont(name: String) {
        dataStore.edit { it[PreferencesKeys.SELECTED_FONT] = name }
    }

    /** Habilitar/deshabilitar animaciones de la interfaz. */
    val animationsEnabled: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.ANIMATIONS_ENABLED] ?: true }

    suspend fun setAnimationsEnabled(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.ANIMATIONS_ENABLED] = enabled }
    }

    /** Ocultar automáticamente el cromo de Now Playing (barra, progreso, transporte,
     *  volumen) al dejar de mover el ratón; reaparece con el primer movimiento. */
    val nowPlayingAutoHide: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.NOW_PLAYING_AUTO_HIDE] ?: true }

    suspend fun setNowPlayingAutoHide(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.NOW_PLAYING_AUTO_HIDE] = enabled }
    }

    /** Retardo (s) sin actividad del mouse antes de ocultar el chrome de Now Playing. */
    val nowPlayingAutoHideDelaySeconds: Flow<Int> = dataStore.data.map {
        (it[PreferencesKeys.NOW_PLAYING_AUTO_HIDE_DELAY_SECONDS] ?: 2).coerceIn(1, 10)
    }

    suspend fun setNowPlayingAutoHideDelaySeconds(seconds: Int) {
        dataStore.edit {
            it[PreferencesKeys.NOW_PLAYING_AUTO_HIDE_DELAY_SECONDS] = seconds.coerceIn(1, 10)
        }
    }

    /** Widget del reproductor en la barra de tareas de Windows (SMTC). */
    val taskbarWidgetEnabled: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.TASKBAR_WIDGET_ENABLED] ?: true }

    suspend fun setTaskbarWidgetEnabled(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.TASKBAR_WIDGET_ENABLED] = enabled }
    }

    /** Nivel de normalización de volumen (LUFS). OFF = desactivado. */
    val loudnessLevel: Flow<LoudnessLevel> = dataStore.data.map { pref ->
        try {
            LoudnessLevel.valueOf(pref[PreferencesKeys.LOUDNESS_LEVEL] ?: LoudnessLevel.OFF.name)
        } catch (_: Exception) { LoudnessLevel.OFF }
    }

    suspend fun setLoudnessLevel(level: LoudnessLevel) {
        dataStore.edit { it[PreferencesKeys.LOUDNESS_LEVEL] = level.name }
    }

    // ── Cola persistente (JSON serializado de QueueSession + shuffle/repeat) ──

    val savedQueueJson: Flow<String?> = dataStore.data.map { it[PreferencesKeys.SAVED_QUEUE] }

    suspend fun saveQueue(json: String?) {
        dataStore.edit {
            if (json == null) it.remove(PreferencesKeys.SAVED_QUEUE)
            else it[PreferencesKeys.SAVED_QUEUE] = json
        }
    }

    val savedQueueShuffle: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.SAVED_QUEUE_SHUFFLE] ?: false }

    suspend fun saveQueueShuffle(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.SAVED_QUEUE_SHUFFLE] = enabled }
    }

    val savedQueueRepeat: Flow<String> = dataStore.data.map { it[PreferencesKeys.SAVED_QUEUE_REPEAT] ?: "OFF" }

    suspend fun saveQueueRepeat(mode: String) {
        dataStore.edit { it[PreferencesKeys.SAVED_QUEUE_REPEAT] = mode }
    }

    /** ¿Persistir la cola de reproducción entre sesiones? (por defecto sí). */
    val queuePersistenceEnabled: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.QUEUE_PERSISTENCE_ENABLED] ?: true }

    suspend fun setQueuePersistenceEnabled(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.QUEUE_PERSISTENCE_ENABLED] = enabled }
    }

    // ── Letras ──

    /**
     * Tamaño de la línea activa, como **multiplicador** del tamaño base, no como sp absolutos.
     *
     * POR QUÉ UN MULTIPLICADOR Y NO UN sp
     * -----------------------------------
     * El tamaño base se calcula a partir del tamaño de la ventana (ver `lyricsFrameScale`), así que
     * un sp absoluto se translate mal: si el usuario pide 40 sp se los pones en cualquier ventana
     * y en una de 900px de alto se desborda. Sonora lo hace al revés —14px de base, `Text::Title`
     * = ×1.69 más 3px, o sea ~27px, y encima un multiplicador de 0.6 a 2.0 (`ui::MIN/MAX_LYRICS_SCALE`).
     *
     * El ajuste es el multiplicador; el tamaño sale de `27 * frameScale * multiplicador`.
     */
    val lyricsTextSize: Flow<Float> = dataStore.data.map { pref ->
        val stored = pref[PreferencesKeys.LYRICS_TEXT_SIZE] ?: return@map LYRICS_TEXT_SCALE_DEFAULT
        // Antes esto era un sp absoluto (20..64) y ahora es un multiplicador (0.6..2.0). Los
        // rangos NO se solapan, asi que cualquier valor > 3.0 es un sp antiguo sin duda posible y
        // se convierte con su equivalencia real: dividir por el tamaño base para no encogerle ni
        // agrandarle la letra. Un 40 sp -> 1.48 -> sigue viendo 40 sp.
        if (stored > 3f) (stored / LYRICS_TEXT_SIZE_BASE) else stored
    }

    suspend fun setLyricsTextSize(scale: Float) {
        dataStore.edit {
            it[PreferencesKeys.LYRICS_TEXT_SIZE] = scale.coerceIn(LYRICS_TEXT_SCALE_MIN, LYRICS_TEXT_SCALE_MAX)
        }
    }

    /**
     * Interlineado de la letra como **proporción** del tamaño, no como sp sueltos.
     *
     * Sonora lo deriva del texto: `ui::LEADING = 1.25` (crates/ui/src/metrics.rs:6). El valor
     * guardado es ese cociente, para que el interlineado escale con la letra en vez de quedarse
     * clavado cuando el tamaño depende de la ventana.
     */
    val lyricsLineSpacing: Flow<Float> = dataStore.data.map { pref ->
        val stored = pref[PreferencesKeys.LYRICS_LINE_SPACING] ?: return@map LYRICS_LINE_SPACING_DEFAULT
        // Antes era sp absolutos (30..80) sobre una fuente de 40sp, o sea el cociente era sp/40.
        // 54 -> 1.35, que es justo el aspecto que tenía.
        if (stored > 3f) (stored / LYRICS_TEXT_SIZE_MIGRATION_BASE) else stored
    }

    suspend fun setLyricsLineSpacing(ratio: Float) {
        dataStore.edit {
            it[PreferencesKeys.LYRICS_LINE_SPACING] = ratio.coerceIn(LYRICS_LINE_SPACING_MIN, LYRICS_LINE_SPACING_MAX)
        }
    }

    // The retired style selector is intentionally ignored: every installation starts
    // from one consistent karaoke look, regardless of its old NONE/FADE/GLOW value.
    val lyricsKaraokeEnabled: Flow<Boolean> = dataStore.data.map {
        it[PreferencesKeys.LYRICS_KARAOKE_ENABLED] ?: true
    }

    suspend fun setLyricsKaraokeEnabled(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.LYRICS_KARAOKE_ENABLED] = enabled }
    }

    val lyricsBlurEnabled: Flow<Boolean> = dataStore.data.map {
        it[PreferencesKeys.LYRICS_BLUR_ENABLED] ?: true
    }

    suspend fun setLyricsBlurEnabled(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.LYRICS_BLUR_ENABLED] = enabled }
    }

    /** Romanizar letras en scripts no latinos (JA/KO/RU, estilo Metrolist). */
    val lyricsRomanize: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.LYRICS_ROMANIZE] ?: false }

    suspend fun setLyricsRomanize(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.LYRICS_ROMANIZE] = enabled }
    }

    /**
     * Offset global de sincronización de letras en milisegundos.
     * Positivo = letras más tarde respecto al audio; negativo = más temprano.
     */
    val lyricsOffsetMs: Flow<Int> = dataStore.data.map { it[PreferencesKeys.LYRICS_OFFSET_MS] ?: 0 }

    suspend fun setLyricsOffsetMs(offsetMs: Int) {
        dataStore.edit { it[PreferencesKeys.LYRICS_OFFSET_MS] = offsetMs.coerceIn(-10_000, 10_000) }
    }

    /** Orden, fuentes activas y prioridad de palabra por palabra para resolver letras. */
    val lyricsProviderSettings: Flow<LyricsProviderSettings> = dataStore.data.map { pref ->
        val savedOrder = pref[PreferencesKeys.LYRICS_PROVIDER_ORDER]
            .orEmpty()
            .split(',')
            .mapNotNull { LyricsSource.fromId(it.trim()) }
        val order = normalizeLyricsSourceOrder(savedOrder)
        val rawEnabled = pref[PreferencesKeys.LYRICS_PROVIDER_ENABLED]
        val enabled = if (rawEnabled == null) {
            DefaultEnabledLyricsSources
        } else {
            rawEnabled.split(',').mapNotNull { LyricsSource.fromId(it.trim()) }.toSet()
        }
        LyricsProviderSettings(
            order = order,
            enabled = enabled,
            wordSyncedFirst = pref[PreferencesKeys.LYRICS_WORD_SYNCED_FIRST] ?: true,
        )
    }

    suspend fun setLyricsProviderOrder(order: List<LyricsSource>) {
        val normalized = normalizeLyricsSourceOrder(order)
        dataStore.edit {
            it[PreferencesKeys.LYRICS_PROVIDER_ORDER] = normalized.joinToString(",") { source -> source.id }
        }
    }

    suspend fun setLyricsProviderEnabled(source: LyricsSource, enabled: Boolean) {
        dataStore.edit { pref ->
            val rawEnabled = pref[PreferencesKeys.LYRICS_PROVIDER_ENABLED]
            val current = if (rawEnabled == null) {
                DefaultEnabledLyricsSources
            } else {
                rawEnabled.split(',').mapNotNull { LyricsSource.fromId(it.trim()) }.toSet()
            }
            val next = if (enabled) current + source else current - source
            pref[PreferencesKeys.LYRICS_PROVIDER_ENABLED] = next
                .sortedBy { it.ordinal }
                .joinToString(",") { it.id }
        }
    }

    suspend fun setLyricsWordSyncedFirst(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.LYRICS_WORD_SYNCED_FIRST] = enabled }
    }


    /**
     * El fondo de la app es siempre sólido. Las variantes antiguas (gradiente,
     * portada desenfocada) se migran a sólido al leerse por primera vez.
     */
    val appBackgroundStyle: Flow<BackgroundStyle> = dataStore.data
        .onStart { migrateLegacyBackgroundStyles() }
        .map { BackgroundStyle.SOLID_COLOR }

    suspend fun setAppBackgroundStyle(style: BackgroundStyle) {
        dataStore.edit { it[PreferencesKeys.APP_BACKGROUND] = BackgroundStyle.SOLID_COLOR.name }
    }

    val navigationRailStyle: Flow<NavigationRailStyle> = dataStore.data.map{ pref ->
        try { NavigationRailStyle.valueOf(pref[PreferencesKeys.NAVIGATION_RAIL_STYLE] ?: NavigationRailStyle.DEFAULT.name) }
        catch (_: Exception) { NavigationRailStyle.DEFAULT }
    }

    suspend fun setNavigationRailStyle(style: NavigationRailStyle) {
        dataStore.edit { it[PreferencesKeys.NAVIGATION_RAIL_STYLE] = style.name }
    }

    /** Última posición de la ventana de overlay en dp, o [OVERLAY_POS_UNSET] cuando nunca se ha movido (→ esquina predeterminada). */
    val overlayPosX: Flow<Int> = dataStore.data.map { it[PreferencesKeys.OVERLAY_POS_X] ?: OVERLAY_POS_UNSET }
    val overlayPosY: Flow<Int> = dataStore.data.map { it[PreferencesKeys.OVERLAY_POS_Y] ?: OVERLAY_POS_UNSET }

    suspend fun setOverlayPosition(x: Int, y: Int) {
        dataStore.edit {
            it[PreferencesKeys.OVERLAY_POS_X] = x
            it[PreferencesKeys.OVERLAY_POS_Y] = y
        }
    }

    /** Nombre de usuario recordado para unirse/crear salas de Escuchar Juntos. */
    val listenTogetherUsername: Flow<String> = dataStore.data.map { it[PreferencesKeys.LT_USERNAME] ?: "" }

    suspend fun setListenTogetherUsername(name: String) {
        dataStore.edit { it[PreferencesKeys.LT_USERNAME] = name }
    }

    val listenTogetherEnabled: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.LT_ENABLED] ?: true }

    suspend fun setListenTogetherEnabled(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.LT_ENABLED] = enabled }
    }

    /** URL de servidor LT personalizada; vacio = servidor preestablecido. */
    val listenTogetherServerUrl: Flow<String> = dataStore.data.map { it[PreferencesKeys.LT_SERVER_URL] ?: "" }

    suspend fun setListenTogetherServerUrl(url: String) {
        dataStore.edit { it[PreferencesKeys.LT_SERVER_URL] = url.trim() }
    }

    /** Usuarios bloqueados del host (pares userId a username). */
    val listenTogetherBlockedUsers: Flow<List<Pair<String, String>>> =
        dataStore.data.map { prefs ->
            prefs[PreferencesKeys.LT_BLOCKED].orEmpty()
                .lineSequence()
                .mapNotNull { line ->
                    val parts = line.split("\t")
                    if (parts.size >= 2) parts[0] to parts[1] else null
                }
                .toList()
        }

    suspend fun setListenTogetherBlockedUsers(users: List<Pair<String, String>>) {
        val encoded = users.joinToString("\n") { "${it.first}\t${it.second}" }
        dataStore.edit { it[PreferencesKeys.LT_BLOCKED] = encoded }
    }

    /** El host aprueba las sugerencias de los invitados al instante. */
    val listenTogetherAutoAcceptSuggestions: Flow<Boolean> =
        dataStore.data.map { it[PreferencesKeys.LT_AUTO_ACCEPT_SUGGESTIONS] ?: false }

    suspend fun setListenTogetherAutoAcceptSuggestions(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.LT_AUTO_ACCEPT_SUGGESTIONS] = enabled }
    }

    /** El host admite al instante las solicitudes de unirse a la sala. */
    val listenTogetherAutoAcceptParticipants: Flow<Boolean> =
        dataStore.data.map { it[PreferencesKeys.LT_AUTO_ACCEPT_PARTICIPANTS] ?: false }

    suspend fun setListenTogetherAutoAcceptParticipants(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.LT_AUTO_ACCEPT_PARTICIPANTS] = enabled }
    }

    val volume: Flow<Int> = dataStore.data.map { it[PreferencesKeys.VOLUMEN] ?: 100 }

    suspend fun readSavedVolume(): Int = volume.first()

    suspend fun setVolumen(volumen: Int) {
        dataStore.edit { it[PreferencesKeys.VOLUMEN] = volumen.coerceIn(0, 100) }
    }

    /**
     * Límites de caché estilo Metrolist (se aplican al reiniciar: Coil e InnerTube
     * construyen sus cachés una sola vez al arrancar).
     */
    // Mínimos: 120 MB imágenes en disco, 16 MB imágenes en memoria, 25 MB API.
    val imageDiskCacheMb: Flow<Int> = dataStore.data.map {
        (it[PreferencesKeys.IMAGE_DISK_CACHE_MB] ?: 128).coerceIn(120, 1024)
    }

    suspend fun setImageDiskCacheMb(mb: Int) {
        dataStore.edit { it[PreferencesKeys.IMAGE_DISK_CACHE_MB] = mb.coerceIn(120, 1024) }
    }

    val imageMemoryCacheMb: Flow<Int> = dataStore.data.map {
        (it[PreferencesKeys.IMAGE_MEMORY_CACHE_MB] ?: 16).coerceIn(16, 128)
    }

    suspend fun setImageMemoryCacheMb(mb: Int) {
        dataStore.edit { it[PreferencesKeys.IMAGE_MEMORY_CACHE_MB] = mb.coerceIn(16, 128) }
    }

    val apiDiskCacheMb: Flow<Int> = dataStore.data.map {
        (it[PreferencesKeys.API_DISK_CACHE_MB] ?: 50).coerceIn(25, 512)
    }

    suspend fun setApiDiskCacheMb(mb: Int) {
        dataStore.edit { it[PreferencesKeys.API_DISK_CACHE_MB] = mb.coerceIn(25, 512) }
    }


    /** Identidad (email) de la última cuenta de YouTube iniciada — se usa para detectar cambios de cuenta. */
    val lastAccountId: Flow<String> = dataStore.data.map { it[PreferencesKeys.LAST_ACCOUNT_ID] ?: "" }

    suspend fun setLastAccountId(id: String) {
        dataStore.edit { it[PreferencesKeys.LAST_ACCOUNT_ID] = id }
    }

    // ── Atajos de teclado del overlay del juego ─────────────────────────────────────────────────
    // Un atajo global que activa/desactiva un overlay estilo Steam siempre visible para controlar la música
    // sin salir del juego/aplicación actual. La combinación se almacena como un código de tecla de jnativehook
    // más una máscara de modificadores empaquetada (bit0 ctrl, bit1 alt, bit2 shift, bit3 meta); código 0
    // significa "sin configurar, usar el predeterminado del gestor". [label] es la combinación legible preformateada.

    val overlayHotkeyEnabled: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.OVERLAY_HOTKEY_ENABLED] ?: true }
    val overlayHotkeyCode: Flow<Int> = dataStore.data.map { it[PreferencesKeys.OVERLAY_HOTKEY_CODE] ?: 0 }
    val overlayHotkeyMods: Flow<Int> = dataStore.data.map { it[PreferencesKeys.OVERLAY_HOTKEY_MODS] ?: 0 }
    val overlayHotkeyLabel: Flow<String> = dataStore.data.map { it[PreferencesKeys.OVERLAY_HOTKEY_LABEL] ?: "" }

    suspend fun setOverlayHotkeyEnabled(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.OVERLAY_HOTKEY_ENABLED] = enabled }
    }

    suspend fun setOverlayHotkey(code: Int, mods: Int, label: String) {
        dataStore.edit {
            it[PreferencesKeys.OVERLAY_HOTKEY_CODE] = code
            it[PreferencesKeys.OVERLAY_HOTKEY_MODS] = mods
            it[PreferencesKeys.OVERLAY_HOTKEY_LABEL] = label
        }
    }

    // ── Sincronización con YouTube Music (experimental) ───────────────────────────────────
    // Cuando está habilitado, agregar/eliminar una canción en una playlist local se refleja en una
    // playlist de YouTube Music en la cuenta iniciada. Los IDs de playlist local→remoto se almacenan
    // aquí (no en el esquema SQLite) para que la función no necesite una migración de BD destructiva.

    val ytmSyncEnabled: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.YTM_SYNC] ?: false }

    suspend fun setYtmSyncEnabled(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.YTM_SYNC] = enabled }
    }

    /**
     * Milisegundos de época de la última sincronización completa de la biblioteca (canciones/álbumes/artistas/playlists
     * marcados como favoritos). Se usa para limitar la resincronización: AccountViewModel se recrea cada vez que el
     * usuario navega a la pantalla de Cuenta (es una fábrica de Koin), por lo que sin esto, una sincronización completa
     — incluyendo una recarga completa de las canciones de cada playlist vinculada a YouTube cuando ytmSyncEnabled está
     * activo — se ejecutaría en cada visita en lugar de solo periódicamente.
     */
    val lastFullSyncAt: Flow<Long> = dataStore.data.map { it[PreferencesKeys.LAST_FULL_SYNC_AT] ?: 0L }

    suspend fun setLastFullSyncAt(epochMillis: Long) {
        dataStore.edit { it[PreferencesKeys.LAST_FULL_SYNC_AT] = epochMillis }
    }

    private fun remotePlaylistKey(localId: String) = stringPreferencesKey("ytm_remote_$localId")

    /** ID remoto de playlist YTM que refleja una playlist local dada, o null si aún no existe. */
    suspend fun getRemotePlaylistId(localId: String): String? =
        dataStore.data.first()[remotePlaylistKey(localId)]

    suspend fun setRemotePlaylistId(localId: String, remoteId: String) {
        dataStore.edit { it[remotePlaylistKey(localId)] = remoteId }
    }

    suspend fun clearRemotePlaylistId(localId: String) {
        dataStore.edit { it.remove(remotePlaylistKey(localId)) }
    }

    val darkLevel: Flow<DarkLevel> = dataStore.data.map { pref ->
        try { DarkLevel.valueOf(pref[PreferencesKeys.DARK_LEVEL] ?: DarkLevel.DIM.name) }
        catch (_: Exception) { DarkLevel.DIM }
    }

    suspend fun setDarkLevel(level: DarkLevel) {
        dataStore.edit { it[PreferencesKeys.DARK_LEVEL] = level.name }
    }

    val layoutMode: Flow<LayoutMode> = dataStore.data.map { pref ->
        try { LayoutMode.valueOf(pref[PreferencesKeys.LAYOUT_MODE] ?: LayoutMode.ATTACHED.name) }
        catch (_: Exception) { LayoutMode.ATTACHED }
    }

    suspend fun setLayoutMode(mode: LayoutMode) {
        dataStore.edit { it[PreferencesKeys.LAYOUT_MODE] = mode.name }
    }



    val cornerStyle: Flow<CornerStyle> = dataStore.data.map { pref ->
        try { CornerStyle.valueOf(pref[PreferencesKeys.CORNER_STYLE] ?: CornerStyle.SOFT.name) }
        catch (_: Exception) { CornerStyle.SOFT }
    }

    suspend fun setCornerStyle(style: CornerStyle) {
        dataStore.edit { it[PreferencesKeys.CORNER_STYLE] = style.name }
    }

    val miniPlayerStyle: Flow<MiniPlayerStyle> = dataStore.data.map { pref ->
        try { MiniPlayerStyle.valueOf(pref[PreferencesKeys.MINI_PLAYER_STYLE] ?: MiniPlayerStyle.BAR.name) }
        catch (_: Exception) { MiniPlayerStyle.BAR }
    }

    suspend fun setMiniPlayerStyle(style: MiniPlayerStyle) {
        dataStore.edit { it[PreferencesKeys.MINI_PLAYER_STYLE] = style.name }
    }

    val miniPlayerDesign: Flow<MiniPlayerDesign> = dataStore.data.map { pref ->
        try { MiniPlayerDesign.valueOf(pref[PreferencesKeys.MINI_PLAYER_DESIGN] ?: MiniPlayerDesign.EXPRESSIVE.name) }
        catch (_: Exception) { MiniPlayerDesign.EXPRESSIVE }
    }

    suspend fun setMiniPlayerDesign(design: MiniPlayerDesign) {
        dataStore.edit { it[PreferencesKeys.MINI_PLAYER_DESIGN] = design.name }
    }

    val miniPlayerBackgroundStyle: Flow<MiniPlayerBackgroundStyle> = dataStore.data.map { pref ->
        try { MiniPlayerBackgroundStyle.valueOf(pref[PreferencesKeys.MINI_PLAYER_BG_STYLE] ?: MiniPlayerBackgroundStyle.TRANSLUCENT.name) }
        catch (_: Exception) { MiniPlayerBackgroundStyle.TRANSLUCENT }
    }

    suspend fun setMiniPlayerBackgroundStyle(style: MiniPlayerBackgroundStyle) {
        dataStore.edit { it[PreferencesKeys.MINI_PLAYER_BG_STYLE] = style.name }
    }

    suspend fun setNowPlayingBackground(backgroundStyle: BackgroundStyle) {
        dataStore.edit { it[PreferencesKeys.NOW_PLAYING_BACKGROUND] = BackgroundStyle.SOLID_COLOR.name }
    }

    val nowPlayingBackground: Flow<BackgroundStyle> = dataStore.data
        .onStart { migrateLegacyBackgroundStyles() }
        .map { BackgroundStyle.SOLID_COLOR }

    private suspend fun migrateLegacyBackgroundStyles() {
        val prefs = dataStore.data.first()
        val appBackground = prefs[PreferencesKeys.APP_BACKGROUND]
        val nowPlayingBackground = prefs[PreferencesKeys.NOW_PLAYING_BACKGROUND]
        val needsMigration =
            (appBackground != null && appBackground != BackgroundStyle.SOLID_COLOR.name) ||
                (nowPlayingBackground != null && nowPlayingBackground != BackgroundStyle.SOLID_COLOR.name)
        if (!needsMigration) return
        dataStore.edit { editable ->
            if (appBackground != null && appBackground != BackgroundStyle.SOLID_COLOR.name) {
                editable[PreferencesKeys.APP_BACKGROUND] = BackgroundStyle.SOLID_COLOR.name
            }
            if (nowPlayingBackground != null && nowPlayingBackground != BackgroundStyle.SOLID_COLOR.name) {
                editable[PreferencesKeys.NOW_PLAYING_BACKGROUND] = BackgroundStyle.SOLID_COLOR.name
            }
        }
    }

    val nowPlayingDesign: Flow<NowPlayingDesign> = dataStore.data.map { pref ->
        try { NowPlayingDesign.valueOf(pref[PreferencesKeys.NOW_PLAYING_DESIGN] ?: NowPlayingDesign.YOUTUBE_MUSIC.name) }
        catch (_: Exception) { NowPlayingDesign.YOUTUBE_MUSIC }
    }

    suspend fun setNowPlayingDesign(design: NowPlayingDesign) {
        dataStore.edit { it[PreferencesKeys.NOW_PLAYING_DESIGN] = design.name }
    }

    val audioQuality: Flow<AudioQuality> = dataStore.data.map { preferences ->
        try {
            AudioQuality.valueOf(preferences[PreferencesKeys.AUDIO_QUALITY] ?: AudioQuality.NORMAL.name)
        } catch (e: Exception) {
            AudioQuality.NORMAL
        }
    }

    /** Streaming segmentado SABR/UMP en-proceso (proxy local) antes de recurrir a yt-dlp. Default on. */
    val sabrEnabled: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.SABR_ENABLED] ?: true }

    suspend fun setSabrEnabled(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.SABR_ENABLED] = enabled }
    }

    /**
     * "Solo canciones": omite las canciones en video (MVs) de la cola automática/radio
     * (estilo `hideVideoSongs` de Metrolist). No toca colas explícitas del usuario.
     */
    val hideVideoSongs: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.HIDE_VIDEO_SONGS] ?: false }

    /** Reproducción automática: añade sugerencias/autoplay al final de la cola. */
    val autoplayEnabled: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.AUTOPLAY_ENABLED] ?: true }

    suspend fun setAutoplayEnabled(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.AUTOPLAY_ENABLED] = enabled }
    }

    suspend fun setHideVideoSongs(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.HIDE_VIDEO_SONGS] = enabled }
    }

    /**
     * Vídeo fullscreen para canciones con vídeo: muestra el botón en Now Playing
     * y busca/reproduce el vídeo de YouTube bajo demanda. Activado por defecto.
     */
    val songVideoEnabled: Flow<Boolean> = dataStore.data.map {
        it[PreferencesKeys.SONG_VIDEO_ENABLED] ?: true
    }

    suspend fun setSongVideoEnabled(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.SONG_VIDEO_ENABLED] = enabled }
    }

    /** Pantalla completa (oculta taskbar) o maximizada para el vídeo fullscreen. */
    val songVideoWindowMode: Flow<SongVideoWindowMode> = dataStore.data.map { prefs ->
        val name = prefs[PreferencesKeys.SONG_VIDEO_WINDOW_MODE]
        try {
            SongVideoWindowMode.valueOf(name ?: SongVideoWindowMode.FULLSCREEN.name)
        } catch (_: Exception) {
            SongVideoWindowMode.FULLSCREEN
        }
    }

    suspend fun setSongVideoWindowMode(mode: SongVideoWindowMode) {
        dataStore.edit { it[PreferencesKeys.SONG_VIDEO_WINDOW_MODE] = mode.name }
    }

    /** Resolución máxima del vídeo de la canción (Automática o 1080p..144p). */
    val songVideoQuality: Flow<SongVideoQuality> = dataStore.data.map { prefs ->
        val name = prefs[PreferencesKeys.SONG_VIDEO_QUALITY]
        try {
            SongVideoQuality.valueOf(name ?: SongVideoQuality.AUTO.name)
        } catch (_: Exception) {
            SongVideoQuality.AUTO
        }
    }

    suspend fun setSongVideoQuality(quality: SongVideoQuality) {
        dataStore.edit { it[PreferencesKeys.SONG_VIDEO_QUALITY] = quality.name }
    }

    /** Efecto Liquid Glass (Haze Glass, BETA) en mini reproductor, barra y botones. Default off. */
    val liquidGlassEnabled: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.LIQUID_GLASS_ENABLED] ?: false }

    suspend fun setLiquidGlassEnabled(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.LIQUID_GLASS_ENABLED] = enabled }
    }

    /** Efecto blur del rail/contenido (Haze). Se puede desactivar desde Apariencia. */


    /** Fuerza superficies sólidas y desactiva blur/cristal. */
    val reduceTransparency: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.REDUCE_TRANSPARENCY] ?: false }

    suspend fun setReduceTransparency(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.REDUCE_TRANSPARENCY] = enabled }
    }

    /** Refuerza bordes, contraste de texto secundario y superficies sólidas. */
    val highContrast: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.HIGH_CONTRAST] ?: false }

    suspend fun setHighContrast(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.HIGH_CONTRAST] = enabled }
    }

    val tintIntensity: Flow<TintIntensity> = dataStore.data.map { pref ->
        val name = pref[PreferencesKeys.TINT_INTENSITY] ?: TintIntensity.FULL.name
        try { TintIntensity.valueOf(name) } catch (_: Exception) { TintIntensity.FULL }
    }

    suspend fun setTintIntensity(intensity: TintIntensity) {
        dataStore.edit { it[PreferencesKeys.TINT_INTENSITY] = intensity.name }
    }

    val motionProfile: Flow<MotionProfile> = dataStore.data.map { pref ->
        val name = pref[PreferencesKeys.MOTION_PROFILE] ?: MotionProfile.BALANCED.name
        try { MotionProfile.valueOf(name) } catch (_: Exception) { MotionProfile.BALANCED }
    }

    suspend fun setMotionProfile(profile: MotionProfile) {
        dataStore.edit { it[PreferencesKeys.MOTION_PROFILE] = profile.name }
    }

    val uiDensity: Flow<UiDensity> = dataStore.data.map { pref ->
        val name = pref[PreferencesKeys.UI_DENSITY] ?: UiDensity.COMFORTABLE.name
        try { UiDensity.valueOf(name) } catch (_: Exception) { UiDensity.COMFORTABLE }
    }

    suspend fun setUiDensity(density: UiDensity) {
        dataStore.edit { it[PreferencesKeys.UI_DENSITY] = density.name }
    }

    val navigationRailTranslucent: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.RAIL_TRANSLUCENT] ?: true }

    suspend fun setNavigationRailTranslucent(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.RAIL_TRANSLUCENT] = enabled }
    }

    /** Ultimo panel lateral abierto (Cola por defecto), persistido entre sesiones. */
    val sidePanelLast: Flow<SidePanelKind> = dataStore.data.map { pref ->
        when (pref[PreferencesKeys.SIDE_PANEL_LAST]) {
            SidePanelKind.LYRICS.name -> SidePanelKind.LYRICS
            SidePanelKind.LISTEN_TOGETHER.name -> SidePanelKind.LISTEN_TOGETHER
            else -> SidePanelKind.QUEUE
        }
    }

    suspend fun setSidePanelLast(kind: SidePanelKind) {
        if (kind == SidePanelKind.HIDDEN) return
        dataStore.edit { it[PreferencesKeys.SIDE_PANEL_LAST] = kind.name }
    }

    /** Si el panel lateral estaba visible al cerrar la app. */
    val sidePanelOpen: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.SIDE_PANEL_OPEN] ?: false }

    suspend fun setSidePanelOpen(open: Boolean) {
        dataStore.edit { it[PreferencesKeys.SIDE_PANEL_OPEN] = open }
    }

    val nowPlayingCoverSize: Flow<NowPlayingCoverSize> = dataStore.data.map { pref ->
        val name = pref[PreferencesKeys.NOW_PLAYING_COVER_SIZE] ?: NowPlayingCoverSize.MEDIUM.name
        try { NowPlayingCoverSize.valueOf(name) } catch (_: Exception) { NowPlayingCoverSize.MEDIUM }
    }

    suspend fun setNowPlayingCoverSize(size: NowPlayingCoverSize) {
        dataStore.edit { it[PreferencesKeys.NOW_PLAYING_COVER_SIZE] = size.name }
    }

    val nowPlayingCoverShadow: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.NOW_PLAYING_COVER_SHADOW] ?: false }

    suspend fun setNowPlayingCoverShadow(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.NOW_PLAYING_COVER_SHADOW] = enabled }
    }

    val nowPlayingCoverReflection: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.NOW_PLAYING_COVER_REFLECTION] ?: false }

    suspend fun setNowPlayingCoverReflection(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.NOW_PLAYING_COVER_REFLECTION] = enabled }
    }

    /** Canvas animado en Now Playing (vídeo en bucle sobre la carátula). Apagado por defecto. */
    val canvasEnabled: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.CANVAS_ENABLED] ?: false }

    suspend fun setCanvasEnabled(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.CANVAS_ENABLED] = enabled }
    }

    /** Muestra la carátula/Canvas a toda altura en el lateral izquierdo de Now Playing. */
    val canvasFullscreen: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.CANVAS_FULLSCREEN] ?: false }

    suspend fun setCanvasFullscreen(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.CANVAS_FULLSCREEN] = enabled }
    }

    private fun decodeList(raw: String?): List<String> =
        raw?.split('\n')?.map { it.trim() }?.filter { it.isNotEmpty() }?.distinct().orEmpty()

    private fun encodeList(values: Collection<String>): String =
        values.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("\n")

    /** Secciones de Inicio que el usuario ocultó (títulos o HOME_RECENT_SECTION_KEY). */
    val homeHiddenSections: Flow<Set<String>> = dataStore.data.map { decodeList(it[PreferencesKeys.HOME_HIDDEN_SECTIONS]).toSet() }

    suspend fun setHomeHiddenSections(sections: Set<String>) {
        dataStore.edit { it[PreferencesKeys.HOME_HIDDEN_SECTIONS] = encodeList(sections) }
    }

    /** Orden personalizado de las secciones de Inicio. Vacío = orden original. */
    val homeSectionOrder: Flow<List<String>> = dataStore.data.map { decodeList(it[PreferencesKeys.HOME_SECTION_ORDER]) }

    suspend fun setHomeSectionOrder(sections: List<String>) {
        dataStore.edit { it[PreferencesKeys.HOME_SECTION_ORDER] = encodeList(sections) }
    }

    /** Títulos de secciones de Inicio que ya se han visto, para poder configurarlas desde Ajustes. */
    val homeKnownSections: Flow<List<String>> = dataStore.data.map { decodeList(it[PreferencesKeys.HOME_KNOWN_SECTIONS]) }

    /** Añade títulos nuevos sin duplicar ni escribir si no hay cambios. */
    suspend fun rememberHomeSections(titles: List<String>) {
        val clean = titles.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (clean.isEmpty()) return
        dataStore.edit { prefs ->
            val current = decodeList(prefs[PreferencesKeys.HOME_KNOWN_SECTIONS])
            val merged = (current + clean).distinct()
            if (merged != current) prefs[PreferencesKeys.HOME_KNOWN_SECTIONS] = encodeList(merged)
        }
    }

    /**
     * Ajustes del material Liquid Glass. El cristal solo se aplica con fondo
     * [BackgroundStyle.SOLID_COLOR] (ver gate en App/Navigation): con superficies
     * transparentes la fuente del cristal queda con huecos y el blur no rinde.
     */
    val liquidGlassBlur: Flow<Float> = dataStore.data.map { it[PreferencesKeys.LIQUID_GLASS_BLUR] ?: 16f }

    suspend fun setLiquidGlassBlur(blurDp: Float) {
        dataStore.edit { it[PreferencesKeys.LIQUID_GLASS_BLUR] = blurDp.coerceIn(0f, 32f) }
    }

    val liquidGlassBaseAlpha: Flow<Float> = dataStore.data.map { it[PreferencesKeys.LIQUID_GLASS_BASE_ALPHA] ?: 0.9f }

    suspend fun setLiquidGlassBaseAlpha(alpha: Float) {
        dataStore.edit { it[PreferencesKeys.LIQUID_GLASS_BASE_ALPHA] = alpha.coerceIn(0.3f, 0.98f) }
    }

    val liquidGlassSpecular: Flow<Float> = dataStore.data.map { it[PreferencesKeys.LIQUID_GLASS_SPECULAR] ?: 0.55f }

    suspend fun setLiquidGlassSpecular(intensity: Float) {
        dataStore.edit { it[PreferencesKeys.LIQUID_GLASS_SPECULAR] = intensity.coerceIn(0f, 1f) }
    }

    val liquidGlassRefraction: Flow<Float> = dataStore.data.map { it[PreferencesKeys.LIQUID_GLASS_REFRACTION] ?: 0.8f }

    suspend fun setLiquidGlassRefraction(strength: Float) {
        dataStore.edit { it[PreferencesKeys.LIQUID_GLASS_REFRACTION] = strength.coerceIn(0f, 1f) }
    }

    val themeMode: Flow<ThemeMode> = dataStore.data.map { preferences ->
        try {
            ThemeMode.valueOf(preferences[PreferencesKeys.THEME_MODE] ?: ThemeMode.DARK.name)
        } catch (e: Exception) {
            ThemeMode.DARK
        }
    }

    /** Música o YouTube principal; se conserva entre reinicios. */
    val appMode: Flow<AppMode> = dataStore.data.map { preferences ->
        try {
            AppMode.valueOf(preferences[PreferencesKeys.APP_MODE] ?: AppMode.MUSIC.name)
        } catch (_: Exception) {
            AppMode.MUSIC
        }
    }

    suspend fun setAppMode(mode: AppMode) {
        dataStore.edit { it[PreferencesKeys.APP_MODE] = mode.name }
    }

    val dynamicColorFromArtwork: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.DYNAMIC_COLOR] ?: false }

    /** Usa el color de acento del sistema operativo (Windows/macOS/Linux) como seed del tema. */
    val useSystemAccentColor: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.USE_SYSTEM_ACCENT_COLOR] ?: false }
    val highResCoverArt: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.HIGH_RES_COVER] ?: true }
    // Fundido cruzado real entre pistas (dos decks de mpv solapados). Si está apagado,
    // se conserva el comportamiento gapless/configurable anterior.
    val crossfadeEnabled: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.CROSSFADE] ?: true }
    val crossfadeDurationSeconds: Flow<Int> = dataStore.data.map {
        (it[PreferencesKeys.CROSSFADE_DURATION] ?: 6).coerceIn(5, 10)
    }

    val titleBarCenter: Flow<TitleBarCenterContent> = dataStore.data.map { pref ->
        val name = pref[PreferencesKeys.TITLE_BAR_CENTER] ?: TitleBarCenterContent.NOW_PLAYING.name
        try { TitleBarCenterContent.valueOf(name) } catch (_: Exception) { TitleBarCenterContent.NOW_PLAYING }
    }

    suspend fun setTitleBarCenter(value: TitleBarCenterContent) {
        dataStore.edit { it[PreferencesKeys.TITLE_BAR_CENTER] = value.name }
    }

    /** Mostrar el nombre de la app junto a los controles de navegación de la barra de título. */
    val showAppNameInTitleBar: Flow<Boolean> =
        dataStore.data.map { it[PreferencesKeys.SHOW_APP_NAME_IN_TITLE_BAR] ?: true }

    suspend fun setShowAppNameInTitleBar(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.SHOW_APP_NAME_IN_TITLE_BAR] = enabled }
    }

    val seekBarStyle: Flow<SeekBarStyle> = dataStore.data.map { pref ->
        try { SeekBarStyle.valueOf(pref[PreferencesKeys.SEEK_BAR_STYLE] ?: SeekBarStyle.WAVY.name) }
        catch (_: Exception) { SeekBarStyle.WAVY }
    }

    suspend fun setSeekBarStyle(style: SeekBarStyle) {
        dataStore.edit { it[PreferencesKeys.SEEK_BAR_STYLE] = style.name }
    }

    /** Multiplicador de velocidad de reproducción que se pasa directamente a la propiedad `speed` de mpv. */
    val playbackSpeed: Flow<Float> = dataStore.data.map { it[PreferencesKeys.PLAYBACK_SPEED] ?: 1f }

    suspend fun setPlaybackSpeed(speed: Float) {
        dataStore.edit { it[PreferencesKeys.PLAYBACK_SPEED] = speed.coerceIn(0.5f, 2f) }
    }
    val cacheImages: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.CACHE_IMAGES] ?: true }

    /** Guardar logs de la app en disco (carpeta logs local). Default off. */
    val logToFile: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.LOG_TO_FILE] ?: false }

    /** Incluir DEBUG/VERBOSE en el log diario (solo si [logToFile]). */
    val logVerbose: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.LOG_VERBOSE] ?: false }

    val imagesEnabled: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.IMAGES_ENABLED] ?: true }
    val minimizeToTray: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.MINIMIZE_TO_TRAY] ?: true }
    val trimMemoryOnTray: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.TRIM_MEMORY_ON_TRAY] ?: true }

    /** Si MusicPlayer se registra para iniciarse cuando Windows arranca (sincronizado con la clave de registro Run). */
    val launchAtStartup: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.LAUNCH_AT_STARTUP] ?: false }

    suspend fun setLaunchAtStartup(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.LAUNCH_AT_STARTUP] = enabled }
    }

    /** Discord Rich Presence: publica la canción en curso en el perfil de Discord. */
    val discordRpcEnabled: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.DISCORD_RPC_ENABLED] ?: false }

    suspend fun setDiscordRpcEnabled(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.DISCORD_RPC_ENABLED] = enabled }
    }

    // Tokens OAuth de Discord (flujo PKCE contra la API v10). El access token es
    // de corta vida; el refresh token lo renueva el propio manager.
    val discordAccessToken: Flow<String> = dataStore.data.map { it[PreferencesKeys.DISCORD_ACCESS_TOKEN].orEmpty() }
    val discordRefreshToken: Flow<String> = dataStore.data.map { it[PreferencesKeys.DISCORD_REFRESH_TOKEN].orEmpty() }
    val discordExpiresAt: Flow<Long> = dataStore.data.map { it[PreferencesKeys.DISCORD_EXPIRES_AT] ?: 0L }
    val discordDeviceVendorId: Flow<String> = dataStore.data.map { it[PreferencesKeys.DISCORD_DEVICE_VENDOR_ID].orEmpty() }
    val discordClientUuid: Flow<String> = dataStore.data.map { it[PreferencesKeys.DISCORD_CLIENT_UUID].orEmpty() }

    suspend fun setDiscordTokens(accessToken: String, refreshToken: String, expiresAtSec: Long) {
        dataStore.edit {
            it[PreferencesKeys.DISCORD_ACCESS_TOKEN] = accessToken
            it[PreferencesKeys.DISCORD_REFRESH_TOKEN] = refreshToken
            it[PreferencesKeys.DISCORD_EXPIRES_AT] = expiresAtSec
        }
    }

    suspend fun setDiscordAccessToken(accessToken: String) {
        dataStore.edit { it[PreferencesKeys.DISCORD_ACCESS_TOKEN] = accessToken }
    }

    suspend fun ensureDiscordDeviceIds(vendorId: String, clientUuid: String) {
        dataStore.edit {
            if (it[PreferencesKeys.DISCORD_DEVICE_VENDOR_ID].isNullOrEmpty()) {
                it[PreferencesKeys.DISCORD_DEVICE_VENDOR_ID] = vendorId
            }
            if (it[PreferencesKeys.DISCORD_CLIENT_UUID].isNullOrEmpty()) {
                it[PreferencesKeys.DISCORD_CLIENT_UUID] = clientUuid
            }
        }
    }

    suspend fun clearDiscordTokens() {
        dataStore.edit {
            it[PreferencesKeys.DISCORD_ACCESS_TOKEN] = ""
            it[PreferencesKeys.DISCORD_REFRESH_TOKEN] = ""
            it[PreferencesKeys.DISCORD_EXPIRES_AT] = 0L
        }
    }

    val windowWidth: Flow<Int> = dataStore.data.map { it[PreferencesKeys.WINDOW_WIDTH] ?: 1200 }
    val windowHeight: Flow<Int> = dataStore.data.map { it[PreferencesKeys.WINDOW_HEIGHT] ?: 800 }
    val windowMaximized: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.WINDOW_MAXIMIZED] ?: false }
    val showSongInfoPanel: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.SHOW_SONG_INFO_PANEL] ?: false }

    // Almacenamos 5 bandas separadas por coma, default a 0.0
    val equalizerBands: Flow<List<Float>> = dataStore.data.map { pref ->
        val str = pref[PreferencesKeys.EQUALIZER_BANDS] ?: "0,0,0,0,0"
        try {
            str.split(",").map { it.toFloat() }
        } catch(e: Exception) {
            List(5) { 0f }
        }
    }

    suspend fun setAudioQuality(quality: AudioQuality) {
        dataStore.edit { it[PreferencesKeys.AUDIO_QUALITY] = quality.name }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[PreferencesKeys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColorFromArtwork(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setUseSystemAccentColor(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.USE_SYSTEM_ACCENT_COLOR] = enabled }
    }

    /**
     * Cambia el origen del color en una sola edición de DataStore. El origen se
     * deriva de estos dos flags en la UI; escribirlos con setters separados
     * emitía un estado mixto (p. ej. Sistema→Carátula destellaba la paleta).
     */
    suspend fun setColorSource(
        useSystemAccent: Boolean,
        dynamicFromArtwork: Boolean,
    ) {
        dataStore.edit { prefs ->
            prefs[PreferencesKeys.USE_SYSTEM_ACCENT_COLOR] = useSystemAccent
            prefs[PreferencesKeys.DYNAMIC_COLOR] = dynamicFromArtwork
        }
    }

    suspend fun setHighResCoverArt(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.HIGH_RES_COVER] = enabled }
    }

    suspend fun setCrossfadeEnabled(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.CROSSFADE] = enabled }
    }

    suspend fun setCrossfadeDurationSeconds(seconds: Int) {
        dataStore.edit { it[PreferencesKeys.CROSSFADE_DURATION] = seconds.coerceIn(5, 10) }
    }

    suspend fun setCacheImages(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.CACHE_IMAGES] = enabled }
    }

    suspend fun setLogToFile(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.LOG_TO_FILE] = enabled }
    }

    suspend fun setLogVerbose(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.LOG_VERBOSE] = enabled }
    }

    suspend fun setImagesEnabled(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.IMAGES_ENABLED] = enabled }
    }

    suspend fun setMinimizeToTray(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.MINIMIZE_TO_TRAY] = enabled }
    }

    suspend fun setTrimMemoryOnTray(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.TRIM_MEMORY_ON_TRAY] = enabled }
    }

    suspend fun setWindowSize(width: Int, height: Int) {
        dataStore.edit {
            it[PreferencesKeys.WINDOW_WIDTH] = width
            it[PreferencesKeys.WINDOW_HEIGHT] = height
        }
    }

    suspend fun setWindowMaximized(maximized: Boolean) {
        dataStore.edit { it[PreferencesKeys.WINDOW_MAXIMIZED] = maximized }
    }

    /**
     * Persiste la posición y el tamaño en una sola escritura atómica. La función `edit` de DataStore serializa
     * y reemplaza atómicamente todo el archivo de preferencias en cada llamada, por lo que llamarla dos veces
     * seguidas (como hacía la combinación anterior de setWindowMaximized + setWindowSize) duplica ese viaje de
     * disco justo antes de cerrar la aplicación — noticeable como un breve titubeo al cerrar. Una edición
     * combinada lo reduce a la mitad.
     */
    suspend fun setWindowState(maximized: Boolean, width: Int, height: Int) {
        dataStore.edit {
            it[PreferencesKeys.WINDOW_MAXIMIZED] = maximized
            if (!maximized) {
                it[PreferencesKeys.WINDOW_WIDTH] = width
                it[PreferencesKeys.WINDOW_HEIGHT] = height
            }
        }
    }

    suspend fun setShowSongInfoPanel(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.SHOW_SONG_INFO_PANEL] = enabled }
    }

    suspend fun setEqualizerBands(bands: List<Float>) {
        dataStore.edit { it[PreferencesKeys.EQUALIZER_BANDS] = bands.joinToString(",") }
    }

    val themePalette: Flow<ThemePalette> = dataStore.data.map { pref ->
        val name = pref[PreferencesKeys.THEME_PALETTE] ?: ThemePalette.DEFAULT.name
        try { ThemePalette.valueOf(name) } catch (_: Exception) { ThemePalette.DEFAULT }
    }

    suspend fun setThemePalette(palette: ThemePalette) {
        dataStore.edit { it[PreferencesKeys.THEME_PALETTE] = palette.name }
    }

    val themePaletteStyle: Flow<ThemePaletteStyle> = dataStore.data.map { pref ->
        val name = pref[PreferencesKeys.THEME_PALETTE_STYLE] ?: ThemePaletteStyle.CONTENT.name
        try { ThemePaletteStyle.valueOf(name) } catch (_: Exception) { ThemePaletteStyle.CONTENT }
    }

    suspend fun setThemePaletteStyle(style: ThemePaletteStyle) {
        dataStore.edit { it[PreferencesKeys.THEME_PALETTE_STYLE] = style.name }
    }

    /** Seed ARGB libre del ColorPicker. 0 = sin personalizar (vale la paleta). */
    val themeCustomSeed: Flow<Int> = dataStore.data.map { pref ->
        pref[PreferencesKeys.THEME_CUSTOM_SEED] ?: 0
    }

    val libraryViewMode: Flow<LibraryViewMode> = dataStore.data.map { pref ->
        val name = pref[PreferencesKeys.LIBRARY_VIEW_MODE] ?: LibraryViewMode.GRID.name
        try { LibraryViewMode.valueOf(name) } catch (_: Exception) { LibraryViewMode.GRID }
    }

    suspend fun setLibraryViewMode(mode: LibraryViewMode) {
        dataStore.edit { it[PreferencesKeys.LIBRARY_VIEW_MODE] = mode.name }
    }

    val horizontalScrollMode: Flow<HorizontalScrollMode> = dataStore.data.map { pref ->
        val name = pref[PreferencesKeys.HORIZONTAL_SCROLL_MODE] ?: HorizontalScrollMode.SCROLLBAR.name
        try { HorizontalScrollMode.valueOf(name) } catch (_: Exception) { HorizontalScrollMode.SCROLLBAR }
    }

    suspend fun setHorizontalScrollMode(mode: HorizontalScrollMode) {
        dataStore.edit { it[PreferencesKeys.HORIZONTAL_SCROLL_MODE] = mode.name }
    }

    suspend fun setThemeCustomSeed(argb: Int) {
        dataStore.edit { it[PreferencesKeys.THEME_CUSTOM_SEED] = argb }
    }

    val locale: Flow<AppLocale> = dataStore.data.map { pref ->
        val name = pref[PreferencesKeys.LOCALE] ?: AppLocale.SYSTEM.name
        try { AppLocale.valueOf(name) } catch (_: Exception) { AppLocale.SYSTEM }
    }

    suspend fun setLocale(locale: AppLocale) {
        dataStore.edit { it[PreferencesKeys.LOCALE] = locale.name }
    }

    val youtubeRegion: Flow<YouTubeRegion> = dataStore.data.map { pref ->
        val name = pref[PreferencesKeys.YOUTUBE_REGION] ?: YouTubeRegion.SYSTEM.name
        try { YouTubeRegion.valueOf(name) } catch (_: Exception) { YouTubeRegion.SYSTEM }
    }

    suspend fun setYoutubeRegion(region: YouTubeRegion) {
        dataStore.edit { it[PreferencesKeys.YOUTUBE_REGION] = region.name }
    }

    /**
     * "Modo offline" manual — cuando está activo, la aplicación nunca intenta llamadas de red (búsqueda,
     * feed principal, obtención de letras, sincronización de biblioteca) y solo reproduce canciones
     * descargadas/en caché, independientemente de si una conexión está realmente disponible. Independiente
     * de la DETECCIÓN automática de offline ([example.nucleus.utils.NetworkMonitor]), que reacciona
     * cuando una conexión realmente cae; esto es cuando el usuario opta proactivamente por no usar la red.
     */
    val offlineModeEnabled: Flow<Boolean> = dataStore.data.map { it[PreferencesKeys.OFFLINE_MODE] ?: false }

    suspend fun setOfflineModeEnabled(enabled: Boolean) {
        dataStore.edit { it[PreferencesKeys.OFFLINE_MODE] = enabled }
    }

    // ── Acciones de sincronización remota diferidas (cola offline) ────────────────────────
    // Los envíos remotos a YouTube (like, suscribirse, ...) que fallaron mientras estaba offline se
    // encolan aquí como JSON y se reintenta con PendingSyncQueue una vez que la conectividad vuelve.
    // Ver [PendingAction].

    private val pendingActionsJson = Json { ignoreUnknownKeys = true }

    val pendingActions: Flow<List<PendingAction>> = dataStore.data.map { pref ->
        val raw = pref[PreferencesKeys.PENDING_ACTIONS] ?: return@map emptyList()
        try {
            pendingActionsJson.decodeFromString<List<PendingAction>>(raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun addPendingAction(action: PendingAction) {
        dataStore.edit { pref ->
            val current = pref[PreferencesKeys.PENDING_ACTIONS]?.let {
                try { pendingActionsJson.decodeFromString<List<PendingAction>>(it) } catch (_: Exception) { emptyList() }
            } ?: emptyList()
            // Sustituye acción previa del mismo objetivo (p. ej. like/unlike del mismo id).
            val deduped = when (action) {
                is PendingAction.LikeSong ->
                    current.filterNot { it is PendingAction.LikeSong && it.songId == action.songId }
                is PendingAction.SubscribeArtist ->
                    current.filterNot {
                        it is PendingAction.SubscribeArtist && it.channelId == action.channelId
                    }
            }
            pref[PreferencesKeys.PENDING_ACTIONS] =
                pendingActionsJson.encodeToString(deduped + action)
        }
    }

    suspend fun removePendingAction(action: PendingAction) {
        dataStore.edit { pref ->
            val current = pref[PreferencesKeys.PENDING_ACTIONS]?.let {
                try { pendingActionsJson.decodeFromString<List<PendingAction>>(it) } catch (_: Exception) { emptyList() }
            } ?: emptyList()
            pref[PreferencesKeys.PENDING_ACTIONS] = pendingActionsJson.encodeToString(current - action)
        }
    }

    // --- Migración JVM -> GraalVM Native Image ---

    /** Versión de PaltaSound cuya migración a Native Image el usuario decidió posponer. */
    val nativeMigrationDismissedVersion: Flow<String?> =
        dataStore.data.map { it[PreferencesKeys.NATIVE_MIGRATION_DISMISSED_VERSION] }

    suspend fun setNativeMigrationDismissedVersion(version: String?) {
        dataStore.edit {
            if (version.isNullOrBlank()) it.remove(PreferencesKeys.NATIVE_MIGRATION_DISMISSED_VERSION)
            else it[PreferencesKeys.NATIVE_MIGRATION_DISMISSED_VERSION] = version
        }
    }

    /**
     * Versión del instalador nativo que la app JVM estaba intentando instalar justo antes de
     * cerrarse. Si al volver a arrancar seguimos en JVM, permite avisar de que la migración no
     * llegó a completarse sin perder de vista que los datos siguen intactos.
     */
    val nativeMigrationAttemptedVersion: Flow<String?> =
        dataStore.data.map { it[PreferencesKeys.NATIVE_MIGRATION_ATTEMPTED_VERSION] }

    suspend fun setNativeMigrationAttemptedVersion(version: String?) {
        dataStore.edit {
            if (version.isNullOrBlank()) it.remove(PreferencesKeys.NATIVE_MIGRATION_ATTEMPTED_VERSION)
            else it[PreferencesKeys.NATIVE_MIGRATION_ATTEMPTED_VERSION] = version
        }
    }

}
