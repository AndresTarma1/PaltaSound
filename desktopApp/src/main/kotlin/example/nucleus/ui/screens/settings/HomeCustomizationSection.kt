package example.nucleus.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alorma.compose.settings.ui.SettingsGroup
import com.alorma.compose.settings.ui.expressive.SettingsMenuLink
import example.nucleus.data.repository.HOME_RECENT_SECTION_KEY
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.home_customize_move_down
import example.nucleus.generated.resources.home_customize_move_up
import example.nucleus.generated.resources.home_customize_reset
import example.nucleus.generated.resources.home_customize_subtitle
import example.nucleus.generated.resources.home_customize_title
import example.nucleus.generated.resources.recently_played
import example.nucleus.generated.resources.settings_sec_home
import example.nucleus.ui.components.common.PButtonIcon
import example.nucleus.ui.components.common.PButtonText
import example.nucleus.utils.LocalUserPreferences
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
fun HomeCustomizationSettingsGroup() {
    val colors = LocalSettingsColors.current
    val prefs = LocalUserPreferences.current
    val scope = rememberCoroutineScope()
    val knownSections by remember(prefs) { prefs.homeKnownSections }.collectAsState(emptyList())
    val hiddenSections by remember(prefs) { prefs.homeHiddenSections }.collectAsState(emptySet())
    val sectionOrder by remember(prefs) { prefs.homeSectionOrder }.collectAsState(emptyList())
    var showDialog by remember { mutableStateOf(false) }

    SettingsGroup(
        title = {
            Text(
                stringResource(Res.string.settings_sec_home),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        },
        colors = colors,
    ) {
        SettingsMenuLink(
            icon = { Icon(Icons.Rounded.Tune, null) },
            title = { Text(stringResource(Res.string.home_customize_title)) },
            subtitle = { Text(stringResource(Res.string.home_customize_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
            colors = colors,
            action = {
                PButtonIcon(onClick = { showDialog = true }) {
                    Icon(Icons.Rounded.ChevronRight, null)
                }
            },
            onClick = { showDialog = true },
        )
    }

    if (showDialog) {
        val displayOrder = remember(sectionOrder, knownSections) {
            val defaults = listOf(HOME_RECENT_SECTION_KEY) + knownSections
            (sectionOrder + defaults).distinct().filter { it.isNotBlank() }
        }
        ResponsiveSettingsDialog(
            onDismiss = { showDialog = false },
            icon = Icons.Rounded.Tune,
            title = stringResource(Res.string.home_customize_title),
        ) {
            Text(
                text = stringResource(Res.string.home_customize_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                displayOrder.forEachIndexed { index, key ->
                    val label = if (key == HOME_RECENT_SECTION_KEY) {
                        stringResource(Res.string.recently_played)
                    } else {
                        key
                    }
                    val visible = key !in hiddenSections
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        PButtonIcon(
                            onClick = {
                                val next = displayOrder.toMutableList()
                                val target = index - 1
                                if (index in next.indices && target in next.indices) {
                                    val tmp = next[index]
                                    next[index] = next[target]
                                    next[target] = tmp
                                    scope.launch { prefs.setHomeSectionOrder(next) }
                                }
                            },
                            enabled = index > 0,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowUp, stringResource(Res.string.home_customize_move_up))
                        }
                        PButtonIcon(
                            onClick = {
                                val next = displayOrder.toMutableList()
                                val target = index + 1
                                if (index in next.indices && target in next.indices) {
                                    val tmp = next[index]
                                    next[index] = next[target]
                                    next[target] = tmp
                                    scope.launch { prefs.setHomeSectionOrder(next) }
                                }
                            },
                            enabled = index < displayOrder.lastIndex,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowDown, stringResource(Res.string.home_customize_move_down))
                        }
                        Switch(
                            checked = visible,
                            onCheckedChange = { checked ->
                                scope.launch {
                                    prefs.setHomeHiddenSections(
                                        if (checked) hiddenSections - key else hiddenSections + key,
                                    )
                                }
                            },
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                PButtonText(onClick = {
                    scope.launch {
                        prefs.setHomeHiddenSections(emptySet())
                        prefs.setHomeSectionOrder(emptyList())
                    }
                }) {
                    Text(stringResource(Res.string.home_customize_reset))
                }
            }
        }
    }
}
