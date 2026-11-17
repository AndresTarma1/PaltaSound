package example.nucleus.ui.screens.library

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.filter_all
import example.nucleus.generated.resources.tab_albums
import example.nucleus.generated.resources.tab_artists
import example.nucleus.generated.resources.tab_playlists
import example.nucleus.generated.resources.tab_podcasts
import example.nucleus.generated.resources.tab_songs
import example.nucleus.viewmodels.LibraryTab
import org.jetbrains.compose.resources.stringResource

/**
 * Pestañas como grupo de botones conectado (M3 Expressive ButtonGroup):
 * seleccionado lleno y resto tonal, con formas conectadas. Si no caben,
 * el sobrante colapsa al menú overflow en vez de cortarse.
 */
@Composable
internal fun LibraryTabRow(
    selectedTab: LibraryTab?,
    onTabSelected: (LibraryTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val allTabs = listOf(
        null to stringResource(Res.string.filter_all),
        LibraryTab.SONGS to stringResource(Res.string.tab_songs),
        LibraryTab.PLAYLISTS to stringResource(Res.string.tab_playlists),
        LibraryTab.ARTISTS to stringResource(Res.string.tab_artists),
        LibraryTab.ALBUMS to stringResource(Res.string.tab_albums),
        LibraryTab.PODCASTS to stringResource(Res.string.tab_podcasts),
    )

    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 4.dp),
    ) {
        ButtonGroup(
            overflowIndicator = { ButtonGroupDefaults.OverflowIndicator(menuState = it) },
            expandedRatio = 0f,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
        ) {
            allTabs.forEach { (tab, label) ->
                val isSelected = if (tab == null) {
                    selectedTab == null || selectedTab == LibraryTab.LIBRARY
                } else {
                    selectedTab == tab
                }
                toggleableItem(
                    checked = isSelected,
                    onCheckedChange = { _ -> onTabSelected(tab ?: LibraryTab.LIBRARY) },
                    label = label,
                    icon = {

                        if (isSelected) {
                            Icon(Icons.Default.Check, contentDescription = null)
                        }
                    },
                )
            }
        }
    }
}
