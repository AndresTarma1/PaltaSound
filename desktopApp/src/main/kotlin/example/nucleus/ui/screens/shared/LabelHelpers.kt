package example.nucleus.ui.screens.shared

import androidx.compose.runtime.Composable
import example.nucleus.generated.resources.*
import example.nucleus.generated.resources.Res
import org.jetbrains.compose.resources.stringResource
import example.nucleus.data.repository.AppLocale
import example.nucleus.data.repository.CornerStyle
import example.nucleus.data.repository.AudioQuality
import example.nucleus.data.repository.DarkLevel
import example.nucleus.data.repository.HorizontalScrollMode
import example.nucleus.data.repository.LayoutMode
import example.nucleus.data.repository.LoudnessLevel
import example.nucleus.data.repository.LyricsAnimationStyle
import example.nucleus.data.repository.MiniPlayerBackgroundStyle
import example.nucleus.data.repository.MiniPlayerDesign
import example.nucleus.data.repository.MiniPlayerStyle
import example.nucleus.data.repository.MotionProfile
import example.nucleus.data.repository.NowPlayingCoverSize
import example.nucleus.data.repository.TintIntensity
import example.nucleus.data.repository.UiDensity
import example.nucleus.data.repository.NavigationRailStyle
import example.nucleus.data.repository.BackgroundStyle
import example.nucleus.data.repository.ThemeMode
import example.nucleus.data.repository.ThemePalette
import example.nucleus.data.repository.ThemePaletteStyle
import example.nucleus.data.repository.TitleBarCenterContent
import example.nucleus.data.repository.SeekBarStyle
import example.nucleus.data.repository.SongVideoQuality
import example.nucleus.data.repository.YouTubeRegion
import example.nucleus.viewmodels.LibrarySortField
import example.nucleus.viewmodels.LibrarySortOrder
import example.nucleus.viewmodels.UpdateCheckState
import example.nucleus.viewmodels.UpdateStatus
import example.nucleus.viewmodels.LibrarySourceFilter

@Composable
fun SongVideoQuality.displayName(): String = when (this) {
    SongVideoQuality.AUTO -> stringResource(Res.string.song_video_quality_auto)
    SongVideoQuality.P1080 -> stringResource(Res.string.song_video_quality_1080p)
    SongVideoQuality.P720 -> stringResource(Res.string.song_video_quality_720p)
    SongVideoQuality.P480 -> stringResource(Res.string.song_video_quality_480p)
    SongVideoQuality.P360 -> stringResource(Res.string.song_video_quality_360p)
    SongVideoQuality.P240 -> stringResource(Res.string.song_video_quality_240p)
    SongVideoQuality.P144 -> stringResource(Res.string.song_video_quality_144p)
}

@Composable
fun SongVideoQuality.shortLabel(): String = when (this) {
    SongVideoQuality.AUTO -> stringResource(Res.string.song_video_quality_auto_short)
    else -> displayName()
}

@Composable
fun AudioQuality.displayName(): String = when (this) {
    AudioQuality.LOW -> stringResource(Res.string.audio_quality_low)
    AudioQuality.NORMAL -> stringResource(Res.string.audio_quality_normal)
    AudioQuality.HIGH -> stringResource(Res.string.audio_quality_high)
}

@Composable
fun LoudnessLevel.displayName(): String = when (this) {
    LoudnessLevel.OFF -> stringResource(Res.string.loudness_off)
    LoudnessLevel.AGGRESSIVE -> stringResource(Res.string.loudness_aggressive)
    LoudnessLevel.LOUD -> stringResource(Res.string.loudness_loud)
    LoudnessLevel.BALANCED -> stringResource(Res.string.loudness_balanced)
    LoudnessLevel.QUIET -> stringResource(Res.string.loudness_quiet)
}

@Composable
fun LyricsAnimationStyle.displayName(): String = when (this) {
    LyricsAnimationStyle.NONE -> stringResource(Res.string.lyrics_animation_none)
    LyricsAnimationStyle.FADE -> stringResource(Res.string.lyrics_animation_fade)
    LyricsAnimationStyle.KARAOKE -> stringResource(Res.string.lyrics_animation_karaoke)
    LyricsAnimationStyle.GLOW -> stringResource(Res.string.lyrics_animation_glow)
}

@Composable
fun ThemeMode.displayName(): String = when (this) {
    ThemeMode.SYSTEM -> stringResource(Res.string.theme_system)
    ThemeMode.DARK -> stringResource(Res.string.theme_dark)
    ThemeMode.LIGHT -> stringResource(Res.string.theme_light)
}

@Composable
fun DarkLevel.displayName(): String = when (this) {
    DarkLevel.DIM -> stringResource(Res.string.dark_level_dim)
    DarkLevel.BLACK -> stringResource(Res.string.dark_level_black)
}

@Composable
fun NavigationRailStyle.displayName(): String = when (this) {
    NavigationRailStyle.DEFAULT -> stringResource(Res.string.navigation_rail_default)
    NavigationRailStyle.WIDE -> stringResource(Res.string.navigation_rail_wide)
    NavigationRailStyle.COMPACT -> stringResource(Res.string.navigation_rail_compact)
    NavigationRailStyle.FAB -> stringResource(Res.string.navigation_rail_fab)
}

@Composable
fun LayoutMode.displayName(): String = when (this) {
    LayoutMode.ATTACHED -> stringResource(Res.string.layout_attached)
    LayoutMode.SQUARE -> stringResource(Res.string.layout_square)
}

@Composable
fun HorizontalScrollMode.displayName(): String = when (this) {
    HorizontalScrollMode.SCROLLBAR -> stringResource(Res.string.horizontal_scroll_mode_scrollbar)
    HorizontalScrollMode.BUTTONS -> stringResource(Res.string.horizontal_scroll_mode_buttons)
}

@Composable
fun MotionProfile.displayName(): String = when (this) {
    MotionProfile.FLUID -> stringResource(Res.string.motion_profile_fluid)
    MotionProfile.BALANCED -> stringResource(Res.string.motion_profile_balanced)
    MotionProfile.INSTANT -> stringResource(Res.string.motion_profile_instant)
}

@Composable
fun TintIntensity.displayName(): String = when (this) {
    TintIntensity.FULL -> stringResource(Res.string.tint_intensity_full)
    TintIntensity.BALANCED -> stringResource(Res.string.tint_intensity_balanced)
    TintIntensity.MINIMAL -> stringResource(Res.string.tint_intensity_minimal)
}

@Composable
fun UiDensity.displayName(): String = when (this) {
    UiDensity.COMFORTABLE -> stringResource(Res.string.ui_density_comfortable)
    UiDensity.COMPACT -> stringResource(Res.string.ui_density_compact)
}

@Composable
fun NowPlayingCoverSize.displayName(): String = when (this) {
    NowPlayingCoverSize.SMALL -> stringResource(Res.string.now_playing_cover_size_small)
    NowPlayingCoverSize.MEDIUM -> stringResource(Res.string.now_playing_cover_size_medium)
    NowPlayingCoverSize.LARGE -> stringResource(Res.string.now_playing_cover_size_large)
}

@Composable
fun MiniPlayerStyle.displayName(): String = when (this) {
    MiniPlayerStyle.BAR -> stringResource(Res.string.mini_player_style_bar)
    MiniPlayerStyle.FLOATING -> stringResource(Res.string.mini_player_style_floating)
    MiniPlayerStyle.FLOATING_COMPACT -> stringResource(Res.string.mini_player_style_floating_compact)
    MiniPlayerStyle.DOCKED -> stringResource(Res.string.mini_player_style_docked)
}

@Composable
fun MiniPlayerDesign.displayName(): String = when (this) {
    MiniPlayerDesign.EXPRESSIVE -> stringResource(Res.string.mini_player_design_classic)
    MiniPlayerDesign.CENTERED -> stringResource(Res.string.mini_player_design_centered)
    MiniPlayerDesign.MINIMAL -> stringResource(Res.string.mini_player_design_minimal)
}

@Composable
fun MiniPlayerDesign.description(): String = when (this) {
    MiniPlayerDesign.EXPRESSIVE -> stringResource(Res.string.mini_player_design_expressive_desc)
    MiniPlayerDesign.CENTERED -> stringResource(Res.string.mini_player_design_centered_desc)
    MiniPlayerDesign.MINIMAL -> stringResource(Res.string.mini_player_design_minimal_desc)
}

@Composable
fun MiniPlayerBackgroundStyle.displayName(): String = when (this) {
    MiniPlayerBackgroundStyle.SOLID -> stringResource(Res.string.mini_player_bg_solid)
    MiniPlayerBackgroundStyle.COVER -> stringResource(Res.string.mini_player_bg_cover)
    MiniPlayerBackgroundStyle.TRANSLUCENT -> stringResource(Res.string.mini_player_bg_translucent)
}

@Composable
fun CornerStyle.displayName(): String = when (this) {
    CornerStyle.ROUNDED -> stringResource(Res.string.corner_style_rounded)
    CornerStyle.SOFT -> stringResource(Res.string.corner_style_soft)
    CornerStyle.SHARP -> stringResource(Res.string.corner_style_sharp)
    CornerStyle.RECTANGULAR -> stringResource(Res.string.corner_style_rectangular)
}

@Composable
fun SeekBarStyle.displayName(): String = when (this) {
    SeekBarStyle.WAVY -> stringResource(Res.string.seek_bar_style_wavy)
    SeekBarStyle.LINEAR -> stringResource(Res.string.seek_bar_style_linear)
    SeekBarStyle.MATERIAL -> stringResource(Res.string.seek_bar_style_material)
    SeekBarStyle.MINIMAL -> stringResource(Res.string.seek_bar_style_minimal)
}

@Composable
fun ThemePalette.displayName(): String = when (this) {
    ThemePalette.DEFAULT -> stringResource(Res.string.palette_default)
    ThemePalette.OCEANO -> stringResource(Res.string.palette_ocean)
    ThemePalette.BOSQUE -> stringResource(Res.string.palette_forest)
    ThemePalette.ATARDECER -> stringResource(Res.string.palette_sunset)
    ThemePalette.PURPURA -> stringResource(Res.string.palette_purple)
    ThemePalette.TEAL -> stringResource(Res.string.palette_teal)
    ThemePalette.AMBAR -> stringResource(Res.string.palette_amber)
    ThemePalette.INDIGO -> stringResource(Res.string.palette_indigo)
    ThemePalette.YTMUSIC -> stringResource(Res.string.palette_ytmusic)
}

@Composable
fun ThemePaletteStyle.displayName(): String = when (this) {
    ThemePaletteStyle.TONAL_SPOT -> stringResource(Res.string.palette_style_tonal_spot)
    ThemePaletteStyle.VIBRANT -> stringResource(Res.string.palette_style_vibrant)
    ThemePaletteStyle.EXPRESSIVE -> stringResource(Res.string.palette_style_expressive)
    ThemePaletteStyle.RAINBOW -> stringResource(Res.string.palette_style_rainbow)
    ThemePaletteStyle.FRUIT_SALAD -> stringResource(Res.string.palette_style_fruit_salad)
    ThemePaletteStyle.MONOCHROME -> stringResource(Res.string.palette_style_monochrome)
    ThemePaletteStyle.NEUTRAL -> stringResource(Res.string.palette_style_neutral)
    ThemePaletteStyle.CONTENT -> stringResource(Res.string.palette_style_content)
}

@Composable
fun TitleBarCenterContent.displayName(): String = when (this) {
    TitleBarCenterContent.NOW_PLAYING -> stringResource(Res.string.title_bar_center_now_playing)
    TitleBarCenterContent.SEARCH -> stringResource(Res.string.title_bar_center_search)
}

@Composable
fun BackgroundStyle.displayName(): String = when (this) {    BackgroundStyle.GRADIENT -> stringResource(Res.string.background_style_gradient)
    BackgroundStyle.BLURRED_COVER -> stringResource(Res.string.background_style_blur)
    BackgroundStyle.SOLID_COLOR -> stringResource(Res.string.background_style_solid)
}

@Composable
fun LibrarySortOrder.displayName(): String = when (this) {
    LibrarySortOrder.NAME_ASC -> stringResource(Res.string.sort_name_asc_label)
    LibrarySortOrder.NAME_DESC -> stringResource(Res.string.sort_name_desc_label)
    LibrarySortOrder.DATE_ADDED -> stringResource(Res.string.sort_date_added)
    LibrarySortOrder.DATE_ADDED_DESC -> stringResource(Res.string.sort_date_added_desc)
}

@Composable
fun LibrarySortField.displayName(): String = when (this) {
    LibrarySortField.NAME -> stringResource(Res.string.sort_field_name)
    LibrarySortField.DATE_ADDED -> stringResource(Res.string.sort_field_date_added)
}

@Composable
fun LibrarySourceFilter.displayName(): String = when (this) {
    LibrarySourceFilter.ALL -> stringResource(Res.string.library_source_all)
    LibrarySourceFilter.LOCAL -> stringResource(Res.string.library_source_local)
    LibrarySourceFilter.YOUTUBE -> stringResource(Res.string.library_source_youtube)
}

@Composable
fun AppLocale.displayName(): String = when (this) {
    AppLocale.SYSTEM -> stringResource(Res.string.language_system)
    AppLocale.ES -> stringResource(Res.string.language_spanish)
    AppLocale.EN -> stringResource(Res.string.language_english)
}

@Composable
fun YouTubeRegion.displayName(): String = when (this) {
    YouTubeRegion.SYSTEM -> stringResource(Res.string.region_system)
    YouTubeRegion.US -> stringResource(Res.string.region_us)
    YouTubeRegion.CO -> stringResource(Res.string.region_co)
    YouTubeRegion.MX -> stringResource(Res.string.region_mx)
    YouTubeRegion.AR -> stringResource(Res.string.region_ar)
    YouTubeRegion.BR -> stringResource(Res.string.region_br)
    YouTubeRegion.CL -> stringResource(Res.string.region_cl)
    YouTubeRegion.PE -> stringResource(Res.string.region_pe)
    YouTubeRegion.EC -> stringResource(Res.string.region_ec)
    YouTubeRegion.VE -> stringResource(Res.string.region_ve)
    YouTubeRegion.CA -> stringResource(Res.string.region_ca)
}

/** Subtítulo de la entrada "Buscar actualizaciones" según el estado del updater. */
@Composable
fun updateCheckSubtitle(updateStatus: UpdateStatus, checkState: UpdateCheckState): String {
    val downloading = updateStatus as? UpdateStatus.Downloading
    val manualOnly = updateStatus as? UpdateStatus.ManualOnly
    return when {
        updateStatus is UpdateStatus.Ready -> stringResource(Res.string.check_updates_ready)
        manualOnly != null -> stringResource(Res.string.check_updates_manual_only, manualOnly.info.latestVersion)
        downloading != null -> {
            val pct = downloading.progress
            if (pct >= 0f) {
                "${stringResource(Res.string.check_updates_downloading)} ${(pct * 100).toInt()}%"
            } else {
                stringResource(Res.string.check_updates_downloading)
            }
        }
        checkState is UpdateCheckState.Checking -> stringResource(Res.string.check_updates_checking)
        checkState is UpdateCheckState.UpToDate -> stringResource(Res.string.check_updates_up_to_date)
        checkState is UpdateCheckState.Failed -> stringResource(Res.string.check_updates_failed)
        else -> stringResource(Res.string.check_updates_subtitle)
    }
}

/** Subtítulo de "Sincronizar ahora": operación en curso o el texto por defecto. */
@Composable
fun syncNowSubtitle(isSyncing: Boolean, currentOperation: String): String =
    if (isSyncing) currentOperation.ifBlank { stringResource(Res.string.sync_now_syncing) }
    else stringResource(Res.string.sync_now_subtitle)
