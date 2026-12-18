package example.nucleus.ui.screens.settings

import example.nucleus.ui.components.common.PButtonIcon

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.alorma.compose.settings.ui.SettingsGroup
import com.alorma.compose.settings.ui.expressive.SettingsMenuLink
import com.alorma.compose.settings.ui.expressive.SettingsSwitch
import example.nucleus.data.repository.AudioQuality
import example.nucleus.data.repository.LoudnessLevel
import example.nucleus.ui.screens.shared.displayName
import example.nucleus.viewmodels.AudioSettingsViewModel
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AudioSettingsGroup(
    onOpenEqualizer: () -> Unit,
    showEqualizerOnly: Boolean = false,
) {
    val colors = LocalSettingsColors.current
    val viewModel: AudioSettingsViewModel = koinInject()
    val audioQuality by viewModel.audioQuality.collectAsState()
    val loudnessLevel by viewModel.loudnessLevel.collectAsState()
    val sabrEnabled by viewModel.sabrEnabled.collectAsState()
    val hideVideoSongs by viewModel.hideVideoSongs.collectAsState()
    val crossfadeEnabled by viewModel.crossfadeEnabled.collectAsState()
    val crossfadeDurationSeconds by viewModel.crossfadeDurationSeconds.collectAsState()

    var showAudioDropdown by remember { mutableStateOf(false) }
    if (!showEqualizerOnly) {
    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.settings_sec_quality),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors,
    ) {
        DropdownSelector(
            label = stringResource(Res.string.streaming_quality),
            icon = Icons.Rounded.Tune,
            currentValue = audioQuality.displayName(),
            expanded = showAudioDropdown,
            onExpandedChange = { showAudioDropdown = it },
            segmentedShape = ListItemDefaults.segmentedShapes(index = 0, count = 2),
            options = AudioQuality.entries.map { it to it.displayName() },
            isSelected = { it == audioQuality },
            onSelect = { viewModel.setAudioQuality(it); showAudioDropdown = false }
        )
        SingleChoiceRow(
            label = stringResource(Res.string.loudness_level),
            icon = Icons.Rounded.VolumeUp,
            currentValue = loudnessLevel.displayName(),
            segmentedShape = ListItemDefaults.segmentedShapes(index = 1, count = 2),
            options = LoudnessLevel.entries.map { it to it.displayName() },
            isSelected = { it == loudnessLevel },
            onSelect = { viewModel.setLoudnessLevel(it) }
        )
    }
    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.settings_sec_streaming),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors,
    ) {
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.Bolt, null) },
            title = { Text(stringResource(Res.string.sabr_streaming)) },
            subtitle = { Text(stringResource(Res.string.sabr_streaming_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
            colors = colors,
            state = sabrEnabled,
            onCheckedChange = { viewModel.setSabrEnabled(it) }
        )
    }
    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.settings_sec_content),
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
            onCheckedChange = { viewModel.setHideVideoSongs(it) }
        )
    }
    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.settings_sec_transitions),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors,
    ) {
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.Shuffle, null) },
            title = { Text(stringResource(Res.string.crossfade)) },
            subtitle = { Text(stringResource(Res.string.crossfade_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 0, count = 2),
            colors = colors,
            state = crossfadeEnabled,
            onCheckedChange = { viewModel.setCrossfadeEnabled(it) }
        )
        SingleChoiceRow(
            label = stringResource(Res.string.crossfade_duration),
            icon = Icons.Rounded.Timer,
            currentValue = "$crossfadeDurationSeconds s",
            segmentedShape = ListItemDefaults.segmentedShapes(index = 1, count = 2),
            options = (5..10).map { it to "$it s" },
            isSelected = { it == crossfadeDurationSeconds },
            onSelect = { viewModel.setCrossfadeDurationSeconds(it) },
            enabled = crossfadeEnabled,
        )
    }
    }
    if (showEqualizerOnly) {
    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.equalizer),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors,
    ) {
        SettingsMenuLink(
            icon = { Icon(Icons.Rounded.GraphicEq, null) },
            colors = colors,
            shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
            title = { Text(stringResource(Res.string.equalizer)) },
            action = {
                PButtonIcon(onClick = onOpenEqualizer) {
                    Icon(Icons.Rounded.ChevronRight, null)
                }
            },
            subtitle = { Text(stringResource(Res.string.ten_bands)) },
            onClick = onOpenEqualizer
        )
    }
    }
}
