package example.nucleus.ui.screens.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.author_label
import example.nucleus.generated.resources.item_artist
import example.nucleus.ui.components.PlaylistSongListSkeleton
import example.nucleus.ui.components.ProvideShimmerTransition
import example.nucleus.ui.components.SongListSkeleton
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.components.layout.appScrollContentPadding
import example.nucleus.ui.components.shimmerBackground
import example.nucleus.ui.helpers.CollectionKind
import example.nucleus.ui.helpers.CollectionPreview
import example.nucleus.ui.helpers.albumCoverElement
import example.nucleus.ui.helpers.playlistCoverElement
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.themes.LocalContentEndInset
import example.nucleus.ui.themes.LocalContentStartInset
import example.nucleus.ui.themes.collectionTitle
import example.nucleus.ui.themes.ctaLabel
import example.nucleus.ui.utils.circleAwareShape
import org.jetbrains.compose.resources.stringResource

/**
 * Estado de carga de PlaylistScreen/AlbumScreen cuando ya conocemos la portada
 * del item clicado (Home, búsqueda, biblioteca, relacionadas...).
 *
 * Mantiene la portada real en la misma geometría que el layout final para que
 * el shared transition pueda aterrizar en ella aunque las canciones todavía no
 * estén en caché, y luego se sustituye por la pantalla real sin saltos.
 */
@Composable
fun CollectionLoadingLayout(
    preview: CollectionPreview,
    modifier: Modifier = Modifier,
) {
    ProvideShimmerTransition {
        BoxWithConstraints(modifier = modifier.fillMaxSize()) {
            if (maxWidth < CollectionCompactBreakpoint) {
                CollectionLoadingCompact(preview)
            } else {
                CollectionLoadingWide(preview)
            }
        }
    }
}

@Composable
private fun CollectionLoadingWide(preview: CollectionPreview) {
    val railStartInset = LocalContentStartInset.current
    val railEndInset = LocalContentEndInset.current
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = CollectionWidePaddingStart + railStartInset,
                end = railEndInset,
                top = CollectionWidePaddingTop,
                bottom = CollectionWidePaddingBottom,
            ),
        horizontalArrangement = Arrangement.spacedBy(CollectionWideGap),
    ) {
        Column(
            modifier = Modifier
                .width(CollectionWideHeroWidth)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CollectionLoadingHero(preview = preview, coverSize = CollectionWideCoverSize)
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
        ) {
            CollectionLoadingRows(preview.kind)
        }
    }
}

@Composable
private fun CollectionLoadingCompact(preview: CollectionPreview) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = appScrollContentPadding(bottom = 24.dp),
    ) {
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(16.dp))
                CollectionLoadingHero(preview = preview, coverSize = CollectionCompactCoverSize)
                Spacer(Modifier.height(12.dp))
            }
        }
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                CollectionLoadingRows(preview.kind)
            }
        }
    }
}

@Composable
private fun CollectionLoadingRows(kind: CollectionKind) {
    when (kind) {
        CollectionKind.PLAYLIST -> PlaylistSongListSkeleton(count = 8)
        CollectionKind.ALBUM -> SongListSkeleton(count = 8)
    }
}

@Composable
private fun CollectionLoadingHero(
    preview: CollectionPreview,
    coverSize: Dp,
) {
    val isAlbum = preview.kind == CollectionKind.ALBUM

    if (isAlbum) {
        Surface(
            shape = AppShapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.clip(AppShapes.large),
        ) {
            Text(
                text = stringResource(Res.string.author_label) +
                    " • " +
                    (preview.authorName ?: stringResource(Res.string.item_artist)),
                style = MaterialTheme.typography.ctaLabel,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
    } else if (!preview.authorName.isNullOrBlank()) {
        AssistChip(
            onClick = {},
            label = {
                Text(
                    text = preview.authorName,
                    style = MaterialTheme.typography.ctaLabel,
                )
            },
            leadingIcon = {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(circleAwareShape())
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) {}
            },
            shape = AppShapes.large,
        )
        Spacer(Modifier.height(16.dp))
    }

    val coverModifier = when (preview.kind) {
        CollectionKind.PLAYLIST -> Modifier.playlistCoverElement(preview.id)
        CollectionKind.ALBUM -> Modifier.albumCoverElement(preview.id)
    }
    Card(
        modifier = coverModifier
            .size(coverSize)
            .shadow(elevation = 16.dp, shape = AppShapes.xLarge, clip = false),
        shape = AppShapes.xLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            MusicPlayerImage(
                url = preview.thumbnail,
                contentDescription = preview.title,
                modifier = Modifier.fillMaxSize(),
                placeholderType = if (isAlbum) PlaceholderType.ALBUM else PlaceholderType.PLAYLIST,
                contentScale = ContentScale.Crop,
                iconSize = coverSize * 0.33f,
            )
        }
    }

    Spacer(Modifier.height(22.dp))
    Text(
        text = preview.title,
        style = MaterialTheme.typography.collectionTitle,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 40.dp),
    )
    Spacer(Modifier.height(10.dp))
    Box(
        modifier = Modifier
            .width(120.dp)
            .height(14.dp)
            .shimmerBackground(AppShapes.extraSmall),
    )
    Spacer(Modifier.height(28.dp))
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp).shimmerBackground(circleAwareShape()))
        Box(Modifier.size(52.dp).shimmerBackground(circleAwareShape()))
        Box(Modifier.size(52.dp).shimmerBackground(circleAwareShape()))
        Box(Modifier.size(44.dp).shimmerBackground(circleAwareShape()))
    }
}
