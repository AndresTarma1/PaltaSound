package example.nucleus.ui.components.search
import androidx.compose.foundation.layout.fillMaxHeight
import example.nucleus.ui.components.layout.AppVerticalScrollbar

import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import org.jetbrains.jewel.foundation.modifier.onHover
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import example.nucleus.innertube.YouTube
import example.nucleus.innertube.models.AlbumItem
import example.nucleus.innertube.models.ArtistItem
import example.nucleus.innertube.models.EpisodeItem
import example.nucleus.innertube.models.PlaylistItem
import example.nucleus.innertube.models.PodcastItem
import example.nucleus.innertube.models.SongItem
import example.nucleus.innertube.models.YTItem
import example.nucleus.innertube.models.filterVideoSongs
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import example.nucleus.ui.components.common.PButtonIcon
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.themes.AppShapes
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
/**
 * Ventana de búsqueda del centro de la barra de título (Ctrl+S).
 * Sugerencias + resultados en vivo; Enter abre la pantalla de búsqueda con la consulta.
 */
@Composable
fun TitleBarSearchDialog(
    songsOnly: Boolean,
    onDismiss: () -> Unit,
    onSearch: (String) -> Unit,
    onOpenItem: (YTItem) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var results by remember { mutableStateOf<List<YTItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    var selectedIndex by remember { mutableStateOf(-1) }
    // El hover SOLO resalta: si escribiera en selectedIndex, al aparecer filas
    // bajo el cursor el efecto de scroll saltaría solo. El teclado manda.
    var hoveredIndex by remember { mutableStateOf(-1) }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    LaunchedEffect(query) {
        selectedIndex = -1
        hoveredIndex = -1
        if (query.isBlank()) {
            suggestions = emptyList()
            results = emptyList()
            loading = false
            return@LaunchedEffect
        }
        delay(250)
        YouTube.searchSuggestions(query)
            .onSuccess { suggestions = it.queries.take(6) }
            .onFailure { suggestions = emptyList() }
    }

    LaunchedEffect(query) {
        if (query.isBlank()) return@LaunchedEffect
        // Al teclear solo se piden sugerencias; la busqueda completa se lanza
        // cuando el usuario hace una pausa, no en cada tecla.
        delay(650)
        loading = true
        YouTube.searchSummary(query)
            .onSuccess { page ->
                results = page.summaries
                    .flatMap { it.items }
                    .distinctBy { it.id }
                    .filterVideoSongs(songsOnly)
                    .take(14)
            }
            .onFailure { results = emptyList() }
        loading = false
    }

    LaunchedEffect(selectedIndex) {
        val sel = selectedIndex
        val total = suggestions.size + results.size
        if (sel < 0 || sel >= total) return@LaunchedEffect
        // Índice perezoso real: 0 = label de sugerencias, 1.. = sugerencias,
        // siguiente = label de resultados, resto = resultados. Antes el
        // mapeo se saltaba la label de resultados y animaba al final del todo.
        val lazyIndex = when {
            sel < suggestions.size -> 1 + sel
            results.isNotEmpty() -> (if (suggestions.isNotEmpty()) 1 + suggestions.size + 1 else 1) + (sel - suggestions.size)
            else -> 1 + sel
        }
        listState.animateScrollToItem(lazyIndex)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.width(720.dp),
            shape = AppShapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 0.dp,
            shadowElevation = 16.dp,
        ) {
            Column(
                modifier = Modifier.padding(20.dp).onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) {
                        false
                    } else when (event.key) {
                        Key.Escape -> {
                            onDismiss()
                            true
                        }
                        Key.DirectionDown -> {
                            val count = suggestions.size + results.size
                            if (count == 0) {
                                false
                            } else {
                                selectedIndex = if (selectedIndex < 0) 0 else (selectedIndex + 1).coerceAtMost(count - 1)
                                true
                            }
                        }
                        Key.DirectionUp -> {
                            val count = suggestions.size + results.size
                            if (count == 0) {
                                false
                            } else {
                                selectedIndex = if (selectedIndex < 0) count - 1 else (selectedIndex - 1).coerceAtLeast(0)
                                true
                            }
                        }
                        Key.Enter -> {
                            val sel = selectedIndex
                            val count = suggestions.size + results.size
                            if (sel >= 0 && sel < count) {
                                if (sel < suggestions.size) {
                                    onSearch(suggestions[sel])
                                } else {
                                    onOpenItem(results[sel - suggestions.size])
                                }
                                true
                            } else {
                                false
                            }
                        }
                        else -> false
                    }
                },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.weight(1f).focusRequester(focusRequester).onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.Enter) {
                                val q = query.trim()
                                if (q.isNotEmpty()) onSearch(q)
                                true
                            } else false
                        },
                        singleLine = true,
                        placeholder = { Text(stringResource(Res.string.title_bar_search_placeholder)) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                        trailingIcon = {
                            PButtonIcon(
                                onClick = onDismiss,
                                imageVector = Icons.Rounded.Close,
                                contentDescription = null,
                            )
                        },
                        shape = RoundedCornerShape(50),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                    )
                }
                Spacer(Modifier.height(14.dp))
                when {
                    query.isBlank() -> EmptyHint()
                    else -> Box(modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp)) {
                        LazyColumn(state = listState, modifier = Modifier.heightIn(max = 460.dp)) {
                        if (suggestions.isNotEmpty()) {
                            item { SectionLabel(stringResource(Res.string.title_bar_search_suggestions)) }
                            itemsIndexed(suggestions) { index, suggestion ->
                                Row(
                                    modifier = Modifier.fillMaxWidth()
                                        .clip(AppShapes.medium)
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .onHover { hovered -> hoveredIndex = if (hovered) index else -1 }
                                        .clickable { onSearch(suggestion) }
                                        .background(
                                            if (index == selectedIndex || index == hoveredIndex) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                                            else Color.Transparent,
                                        )
                                        .padding(horizontal = 8.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                    Text(suggestion, style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        }
                        if (results.isNotEmpty()) {
                            item { SectionLabel(stringResource(Res.string.title_bar_search_results)) }
                            itemsIndexed(results, key = { _, it -> it.id }) { index, item ->
                                val globalIndex = suggestions.size + index
                                SearchResultRow(
                                    item = item,
                                    selected = globalIndex == selectedIndex || globalIndex == hoveredIndex,
                                    onHover = { hovered -> hoveredIndex = if (hovered) globalIndex else -1 },
                                ) { onOpenItem(item) }
                            }
                        } else if (!loading && query.isNotBlank() && suggestions.isEmpty()) {
                            item {
                                Text(
                                    stringResource(Res.string.title_bar_search_empty),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                        if (loading) {
                            item {
                                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                }
                            }
                        }
                        }
                        AppVerticalScrollbar(listState, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyHint() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(34.dp))
        Text(stringResource(Res.string.title_bar_search_hint), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Ctrl+S", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
    )
}

@Composable
private fun SearchResultRow(item: YTItem, selected: Boolean = false, onHover: (Boolean) -> Unit = {}, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(AppShapes.medium)
            .pointerHoverIcon(PointerIcon.Hand)
            .onHover { hovered -> onHover(hovered) }
            .clickable(onClick = onClick)
            .background(if (selected) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f) else Color.Transparent)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MusicPlayerImage(
            url = item.thumbnail,
            contentDescription = item.title,
            modifier = Modifier.size(44.dp),
            shape = AppShapes.small,
            placeholderType = when (item) {
                is ArtistItem -> PlaceholderType.ARTIST
                is AlbumItem -> PlaceholderType.ALBUM
                is PlaylistItem, is PodcastItem -> PlaceholderType.PLAYLIST
                else -> PlaceholderType.SONG
            },
            iconSize = 20.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(resultSubtitle(item), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun resultSubtitle(item: YTItem): String = when (item) {
    is SongItem -> item.artists.joinToString { it.name }
    is AlbumItem -> item.artists?.joinToString { it.name } ?: stringResource(Res.string.item_album)
    is PlaylistItem -> item.author?.name ?: stringResource(Res.string.item_playlist)
    is ArtistItem -> stringResource(Res.string.item_artist)
    is PodcastItem -> item.author?.name ?: stringResource(Res.string.item_podcast)
    is EpisodeItem -> item.podcast?.name ?: item.author?.name.orEmpty()
}
