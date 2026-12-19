package example.nucleus.ui.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.account_title
import example.nucleus.generated.resources.equalizer
import example.nucleus.generated.resources.section_sync
import example.nucleus.generated.resources.section_system
import example.nucleus.generated.resources.section_storage
import example.nucleus.generated.resources.settings_tab_advanced
import example.nucleus.generated.resources.settings_tab_application
import example.nucleus.generated.resources.settings_tab_audio_quality
import example.nucleus.generated.resources.settings_tab_mini_player
import example.nucleus.generated.resources.tab_lyrics
import org.jetbrains.compose.resources.stringResource

private enum class PlaybackSettingsTab { MINI_PLAYER, NOW_PLAYING, LYRICS }
private enum class AudioSettingsTab { QUALITY, EQUALIZER }
private enum class LibrarySettingsTab { SYNC, ACCOUNT }
private enum class SystemSettingsTab { APPLICATION, ADVANCED, STORAGE }

@Composable
fun PlaybackSettingsGroup(onOpenSeekBarStyleDialog: () -> Unit) {
    var tab by remember { mutableStateOf(PlaybackSettingsTab.MINI_PLAYER) }
    SettingsTabBar(
        tabs = listOf(
            PlaybackSettingsTab.MINI_PLAYER to stringResource(Res.string.settings_tab_mini_player),
            PlaybackSettingsTab.NOW_PLAYING to "Now Playing",
            PlaybackSettingsTab.LYRICS to stringResource(Res.string.tab_lyrics),
        ),
        selected = tab,
        onSelect = { tab = it },
    )
    when (tab) {
        PlaybackSettingsTab.MINI_PLAYER -> MiniPlayerSettingsGroup(onOpenSeekBarStyleDialog)
        PlaybackSettingsTab.NOW_PLAYING -> NowPlayingSettingsGroup()
        PlaybackSettingsTab.LYRICS -> LyricsSettingsGroup()
    }
}

@Composable
fun AudioSettingsGroupTabbed(onOpenEqualizer: () -> Unit) {
    var tab by remember { mutableStateOf(AudioSettingsTab.QUALITY) }
    SettingsTabBar(
        tabs = listOf(
            AudioSettingsTab.QUALITY to stringResource(Res.string.settings_tab_audio_quality),
            AudioSettingsTab.EQUALIZER to stringResource(Res.string.equalizer),
        ),
        selected = tab,
        onSelect = { tab = it },
    )
    when (tab) {
        AudioSettingsTab.QUALITY -> AudioSettingsGroup(onOpenEqualizer = onOpenEqualizer, showEqualizerOnly = false)
        AudioSettingsTab.EQUALIZER -> AudioSettingsGroup(onOpenEqualizer = onOpenEqualizer, showEqualizerOnly = true)
    }
}

@Composable
fun LibrarySettingsGroup(
    onOpenAccount: () -> Unit,
    onShowYtmSyncWarning: () -> Unit,
) {
    var tab by remember { mutableStateOf(LibrarySettingsTab.SYNC) }
    SettingsTabBar(
        tabs = listOf(
            LibrarySettingsTab.SYNC to stringResource(Res.string.section_sync),
            LibrarySettingsTab.ACCOUNT to stringResource(Res.string.account_title),
        ),
        selected = tab,
        onSelect = { tab = it },
    )
    when (tab) {
        LibrarySettingsTab.SYNC -> SyncSettingsGroup(onShowYtmSyncWarning = onShowYtmSyncWarning)
        LibrarySettingsTab.ACCOUNT -> AccountSettingsGroup(onOpenAccount = onOpenAccount)
    }
}

@Composable
fun SystemSettingsGroup(onShowClearDownloadsDialog: () -> Unit) {
    var tab by remember { mutableStateOf(SystemSettingsTab.APPLICATION) }
    SettingsTabBar(
        tabs = listOf(
            SystemSettingsTab.APPLICATION to stringResource(Res.string.settings_tab_application),
            SystemSettingsTab.ADVANCED to stringResource(Res.string.settings_tab_advanced),
            SystemSettingsTab.STORAGE to stringResource(Res.string.section_storage),
        ),
        selected = tab,
        onSelect = { tab = it },
    )
    when (tab) {
        SystemSettingsTab.APPLICATION -> ApplicationSettingsGroup()
        SystemSettingsTab.ADVANCED -> AdvancedSettingsGroup(onShowClearDownloadsDialog = onShowClearDownloadsDialog)
        SystemSettingsTab.STORAGE -> StorageSettingsSection()
    }
}
