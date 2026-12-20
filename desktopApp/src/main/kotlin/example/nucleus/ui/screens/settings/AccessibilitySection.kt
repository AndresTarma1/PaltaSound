package example.nucleus.ui.screens.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.alorma.compose.settings.ui.SettingsGroup
import com.alorma.compose.settings.ui.expressive.SettingsSwitch
import example.nucleus.ui.screens.shared.displayName
import example.nucleus.data.repository.MotionProfile
import example.nucleus.viewmodels.AppearanceSettingsViewModel
import example.nucleus.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import kotlin.math.roundToInt

private enum class AccessibilityTab {
    MOTION,
    CONTRAST,
    TYPOGRAPHY,
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AccessibilitySettingsGroup() {
    val colors = LocalSettingsColors.current
    val viewModel: AppearanceSettingsViewModel = koinInject()
    val animationsEnabled by viewModel.animationsEnabled.collectAsState()
    val motionProfile by viewModel.motionProfile.collectAsState()
    val reduceTransparency by viewModel.reduceTransparency.collectAsState()
    val highContrast by viewModel.highContrast.collectAsState()
    val uiScale by viewModel.uiScale.collectAsState()
    val selectedFont by viewModel.selectedFont.collectAsState()

    var tab by remember { mutableStateOf(AccessibilityTab.MOTION) }
    var showMotionProfileDropdown by remember { mutableStateOf(false) }
    SettingsTabBar(
        tabs = listOf(
            AccessibilityTab.MOTION to stringResource(Res.string.settings_tab_motion),
            AccessibilityTab.CONTRAST to stringResource(Res.string.settings_tab_contrast),
            AccessibilityTab.TYPOGRAPHY to stringResource(Res.string.settings_tab_typography),
        ),
        selected = tab,
        onSelect = { tab = it },
    )
    when (tab) {
        AccessibilityTab.MOTION -> SettingsGroup(
        title = { Text(stringResource(Res.string.appearance_motion), style = MaterialTheme.typography.titleMediumEmphasized) },
        colors = colors,
    ) {
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.Animation, null) },
            title = { Text(stringResource(Res.string.animations_enabled)) },
            subtitle = { Text(stringResource(Res.string.animations_enabled_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 0, count = 2),
            colors = colors,
            state = animationsEnabled,
            onCheckedChange = { viewModel.setAnimationsEnabled(it) }
        )
        DropdownSelector(
            label = stringResource(Res.string.motion_profile),
            icon = Icons.Rounded.SlowMotionVideo,
            currentValue = motionProfile.displayName(),
            expanded = showMotionProfileDropdown,
            onExpandedChange = { showMotionProfileDropdown = it },
            segmentedShape = ListItemDefaults.segmentedShapes(index = 1, count = 2),
            options = MotionProfile.entries.map { it to it.displayName() },
            isSelected = { it == motionProfile },
            onSelect = { viewModel.setMotionProfile(it); showMotionProfileDropdown = false },
            enabled = animationsEnabled,
        )
    }

        AccessibilityTab.CONTRAST -> SettingsGroup(
        title = { Text(stringResource(Res.string.settings_sec_materials_contrast), style = MaterialTheme.typography.titleMediumEmphasized) },
        colors = colors,
    ) {
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.BlurOn, null) },
            title = { Text(stringResource(Res.string.reduce_transparency)) },
            subtitle = { Text(stringResource(Res.string.reduce_transparency_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 0, count = 2),
            colors = colors,
            state = reduceTransparency,
            onCheckedChange = { viewModel.setReduceTransparency(it) }
        )
        SettingsSwitch(
            icon = { Icon(Icons.Rounded.Contrast, null) },
            title = { Text(stringResource(Res.string.high_contrast)) },
            subtitle = { Text(stringResource(Res.string.high_contrast_subtitle)) },
            shapes = ListItemDefaults.segmentedShapes(index = 1, count = 2),
            colors = colors,
            state = highContrast,
            onCheckedChange = { viewModel.setHighContrast(it) }
        )
    }

        AccessibilityTab.TYPOGRAPHY -> SettingsGroup(
        title = { Text(stringResource(Res.string.appearance_typography), style = MaterialTheme.typography.titleMediumEmphasized) },
        colors = colors,
    ) {
        SystemFontSelector(
            selectedFont = selectedFont,
            onSelect = { viewModel.setSelectedFont(it) },
            segmentedShape = ListItemDefaults.segmentedShapes(index = 0, count = 2),
        )
        val closestScale = scalePresets.minByOrNull { kotlin.math.abs(it - uiScale) } ?: 1.00f
        SingleChoiceRow(
            label = stringResource(Res.string.ui_scale),
            icon = Icons.Rounded.ZoomIn,
            currentValue = "${(closestScale * 100).roundToInt()}%",
            segmentedShape = ListItemDefaults.segmentedShapes(index = 1, count = 2),
            options = scalePresets.map { it to "${(it * 100).roundToInt()}%" },
            isSelected = { it == closestScale },
            onSelect = { viewModel.setUiScale(it) },
        )
    }
    }
}

private val scalePresets = listOf(0.75f, 0.80f, 0.90f, 1.00f, 1.10f, 1.20f, 1.30f, 1.50f)
