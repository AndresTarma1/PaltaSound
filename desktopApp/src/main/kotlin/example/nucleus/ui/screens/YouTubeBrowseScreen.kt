@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.screens

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import example.nucleus.navigation.ScreenConfig
import example.nucleus.ui.components.SectionHeaderRow
import example.nucleus.ui.components.SectionSkeleton
import example.nucleus.ui.components.layout.AppScreenContentHorizontal
import example.nucleus.ui.components.layout.AppVerticalScrollbar
import example.nucleus.ui.components.layout.HorizontalScrollableRow
import example.nucleus.ui.screens.shared.SectionGridItem
import example.nucleus.ui.themes.LocalContentEndInset
import example.nucleus.ui.themes.LocalContentStartInset
import example.nucleus.utils.LocalPlayerViewModel
import example.nucleus.viewmodels.YouTubeBrowseState
import example.nucleus.viewmodels.YouTubeBrowseManagerViewModel
import example.nucleus.innertube.pages.BrowseResult
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import example.nucleus.ui.components.layout.appScrollContentPadding

@Composable
fun YouTubeBrowseScreenRoute(
    viewModel: YouTubeBrowseManagerViewModel,
    onNavigate: (ScreenConfig) -> Unit,
    onBack: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()
    val title by viewModel.title.collectAsState()

    YouTubeBrowseScreen(
        uiState = uiState,
        title = title,
        onBack = onBack,
        onNavigate = onNavigate,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun YouTubeBrowseScreen(
    uiState: YouTubeBrowseState,
    title: String,
    onBack: () -> Unit,
    onNavigate: (ScreenConfig) -> Unit,
) {
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                modifier = Modifier.padding(
                    start = LocalContentStartInset.current,
                    end = LocalContentEndInset.current,
                ),
                title = {
                    Text(
                        text = title.ifEmpty { stringResource(Res.string.title_fallback) },
                        style = MaterialTheme.typography.displaySmallEmphasized,
                        maxLines = 1,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                ),
            )
        },
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .focusRequester(focusRequester)
                .focusable()
        ) {
            when (uiState) {
                is YouTubeBrowseState.Loading -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        repeat(3) { SectionSkeleton() }
                    }
                }

                is YouTubeBrowseState.Success -> {
                    BrowseContent(
                        result = uiState.result,
                        onNavigate = onNavigate,
                    )
                }

                is YouTubeBrowseState.Error -> {
                    YouTubeBrowseError(
                        message = uiState.message,
                    )
                }
            }
        }
    }
}

@Composable
private fun BrowseContent(
    result: BrowseResult,
    onNavigate: (ScreenConfig) -> Unit,
) {
    val listState = rememberLazyListState()

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = appScrollContentPadding(bottom = 24.dp, includeRailInset = false),
        ) {
            result.items.forEach { section ->
                item {
                    BrowseSection(
                        section = section,
                        onNavigate = onNavigate,
                    )
                }
            }

            if (result.items.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(Res.string.no_content_available),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        AppVerticalScrollbar(
            state = listState,
            modifier = Modifier.align(Alignment.CenterEnd),
        )
    }
}

@Composable
private fun BrowseSection(
    section: BrowseResult.Item,
    onNavigate: (ScreenConfig) -> Unit,
) {
    if (section.items.isEmpty()) return

    val playerViewModel = LocalPlayerViewModel.current
    val railStartInset = LocalContentStartInset.current
    val railEndInset = LocalContentEndInset.current

    Column(modifier = Modifier.padding(top = 12.dp, bottom = 8.dp)) {
        section.title?.let { title ->
            SectionHeaderRow(
                title = title,
                modifier = Modifier.padding(
                    start = railStartInset,
                    end = railEndInset,
                    bottom = 6.dp,
                ),
            )
        }

        val scrollState = rememberLazyListState()
        HorizontalScrollableRow(
            modifier = Modifier.fillMaxWidth().padding(end = railEndInset),
            state = scrollState,
            contentPadding = PaddingValues(
                start = AppScreenContentHorizontal + railStartInset,
                end = AppScreenContentHorizontal,
                top = 4.dp,
                bottom = 4.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            leftFadeBehindRail = true,
        ) {
            items(
                count = section.items.size,
                key = { index -> "browse_${section.title}_${section.items[index].id}" }
            ) { index ->
                SectionGridItem(
                    item = section.items[index],
                    onNavigate = onNavigate,
                    playerViewModel = playerViewModel,
                    modifier = Modifier.widthIn(min = 200.dp),
                )
            }
        }
    }
}

@Composable
private fun YouTubeBrowseError(message: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Default.ErrorOutline,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.error,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(Res.string.could_not_load_content),
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
