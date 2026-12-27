package example.nucleus.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import example.nucleus.models.MediaMetadata
import example.nucleus.navigation.ScreenConfig
import example.nucleus.ui.components.context.isBrowsableArtistId

/** Enlaces del mini player: solo subrayan al pasar el ratón y solo si hay destino. */
private val MiniPlayerLinkStyles = TextLinkStyles(
    hoveredStyle = SpanStyle(textDecoration = TextDecoration.Underline),
)

/**
 * Título del mini player. Lleva al álbum cuando la canción tiene uno con id
 * utilizable; si no, queda como texto plano sin hover ni click.
 */
internal fun miniPlayerTitleText(
    song: MediaMetadata,
    onNavigate: ((ScreenConfig) -> Unit)?,
): AnnotatedString {
    val albumId = song.album?.id?.takeIf { it.isNotBlank() }
    val canGoToAlbum = onNavigate != null && albumId != null && song.title.isNotEmpty()
    return buildAnnotatedString {
        append(song.title)
        if (canGoToAlbum) {
            addLink(
                LinkAnnotation.Clickable(
                    tag = "miniplayer-album:${albumId}",
                    styles = MiniPlayerLinkStyles,
                    linkInteractionListener = { onNavigate?.invoke(ScreenConfig.collection(albumId!!)) },
                ),
                start = 0,
                end = song.title.length,
            )
        }
    }
}

/**
 * Artistas del mini player, cada uno enlazado a su página solo si tiene un
 * browseId navegable. Los separadores y artistas sin id no son interactivos.
 */
internal fun miniPlayerArtistsText(
    song: MediaMetadata,
    onNavigate: ((ScreenConfig) -> Unit)?,
): AnnotatedString = buildAnnotatedString {
    song.artists.forEachIndexed { index, artist ->
        if (index > 0) append(", ")
        val start = length
        append(artist.name)
        val end = length
        val artistId = artist.id?.takeIf { it.isBrowsableArtistId() }
        if (onNavigate != null && artistId != null && end > start) {
            addLink(
                LinkAnnotation.Clickable(
                    tag = "miniplayer-artist:$index:$artistId",
                    styles = MiniPlayerLinkStyles,
                    linkInteractionListener = { onNavigate(ScreenConfig.Artist(artistId)) },
                ),
                start = start,
                end = end,
            )
        }
    }
}

/** Subtítulo del mini player: artistas enlazados o mensaje de error plano. */
internal fun miniPlayerSubtitleText(
    song: MediaMetadata,
    isError: Boolean,
    errorText: String?,
    onNavigate: ((ScreenConfig) -> Unit)?,
): AnnotatedString =
    if (isError) AnnotatedString(errorText.orEmpty()) else miniPlayerArtistsText(song, onNavigate)
