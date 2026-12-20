package example.nucleus.ui.screens.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.alorma.compose.settings.ui.SettingsGroup
import com.alorma.compose.settings.ui.expressive.SettingsSwitch
import example.nucleus.data.repository.AppLocale
import example.nucleus.data.repository.YouTubeRegion
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import example.nucleus.ui.screens.shared.displayName
import example.nucleus.viewmodels.ApplicationSettingsViewModel
import example.nucleus.viewmodels.AudioSettingsViewModel
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * Contenido: cuenta, idioma/región y contenido visible. Lo que antes vivía
 * repartido entre Biblioteca (cuenta), Aplicación (idioma y región),
 * Audio («Solo canciones») y Navegación (secciones de Inicio).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ContentSettingsGroup(onOpenAccount: () -> Unit) {
    val colors = LocalSettingsColors.current
    val appViewModel: ApplicationSettingsViewModel = koinInject()
    val audioViewModel: AudioSettingsViewModel = koinInject()
    val currentLocale by appViewModel.locale.collectAsState()
    val youtubeRegion by appViewModel.youtubeRegion.collectAsState()
    val hideVideoSongs by audioViewModel.hideVideoSongs.collectAsState()
    var showLanguageDropdown by remember { mutableStateOf(false) }

    AccountSettingsGroup(onOpenAccount = onOpenAccount)

    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.settings_sec_language_region),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors
    ) {
        DropdownSelector(
            label = stringResource(Res.string.language),
            icon = Icons.Rounded.Language,
            currentValue = currentLocale.displayName(),
            expanded = showLanguageDropdown,
            onExpandedChange = { showLanguageDropdown = it },
            segmentedShape = ListItemDefaults.segmentedShapes(index = 0, count = 2),
            options = AppLocale.entries.map { it to it.displayName() },
            isSelected = { it == currentLocale },
            onSelect = { appViewModel.setLocale(it); showLanguageDropdown = false }
        )
        SingleChoiceRow(
            label = stringResource(Res.string.youtube_region),
            icon = Icons.Rounded.Public,
            currentValue = youtubeRegion.displayName(),
            segmentedShape = ListItemDefaults.segmentedShapes(index = 1, count = 2),
            options = YouTubeRegion.entries.map { it to it.displayName() },
            isSelected = { it == youtubeRegion },
            onSelect = { appViewModel.setYoutubeRegion(it) }
        )
    }
    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.settings_sec_filters),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors,
    ) {
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.MusicNote, null) },
            title = { Text(stringResource(Res.string.hide_video_songs)) },
            subtitle = { Text(stringResource(Res.string.hide_video_songs_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
            colors = colors,
            state = hideVideoSongs,
            onCheckedChange = { audioViewModel.setHideVideoSongs(it) }
        )
    }

    HomeCustomizationSettingsGroup()
}
