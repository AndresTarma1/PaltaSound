@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package example.nucleus.ui.screens

import example.nucleus.ui.components.common.PButtonOutline
import example.nucleus.ui.components.common.PButtonText
import example.nucleus.ui.components.common.PButtonIconFilled
import example.nucleus.ui.components.common.PButtonIconTonal
import example.nucleus.ui.components.common.PButtonIcon
import example.nucleus.ui.components.context.ArtistContextMenuPopup
import example.nucleus.utils.copyTextToClipboard
import example.nucleus.ui.components.common.PButtonPill

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.focusable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import example.nucleus.navigation.ScreenConfig
import example.nucleus.platform.NativeDesktop
import example.nucleus.ui.components.*
import example.nucleus.ui.components.glass.LocalLiquidGlass
import example.nucleus.ui.components.images.MusicPlayerImage
import example.nucleus.ui.components.images.PlaceholderType
import example.nucleus.ui.components.layout.AppScreenContentHorizontal
import example.nucleus.ui.components.layout.AppVerticalScrollbar
import example.nucleus.ui.components.layout.HorizontalScrollableRow
import example.nucleus.ui.components.layout.appScrollContentPadding
import example.nucleus.ui.screens.shared.SectionGridItem
import example.nucleus.ui.screens.shared.SectionListItem
import example.nucleus.ui.utils.circleAwareShape
import example.nucleus.ui.themes.AppShapes
import example.nucleus.ui.themes.LocalAppBackdrop
import example.nucleus.ui.themes.LocalContentEndInset
import example.nucleus.ui.themes.LocalContentStartInset
import example.nucleus.ui.themes.ctaLabel
import example.nucleus.ui.themes.expressiveFadeDuration
import example.nucleus.ui.themes.expressiveFadeTween
import example.nucleus.ui.themes.expressiveTween
import example.nucleus.utils.LocalPlayerViewModel
import example.nucleus.utils.LocalAnimationsEnabled
import example.nucleus.viewmodels.ArtistState
import example.nucleus.viewmodels.ArtistManagerViewModel
import example.nucleus.viewmodels.PlayerViewModel
import example.nucleus.innertube.models.*
import example.nucleus.innertube.pages.ArtistPage
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.glass.hazeGlass
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import example.nucleus.generated.resources.Res
import example.nucleus.generated.resources.*
import example.nucleus.utils.upscaleThumbnailUrl
import java.net.URI
import org.jetbrains.compose.resources.stringResource

@Composable
fun ArtistScreenRoute(
    onNavigate: (ScreenConfig) -> Unit,
    onBack: () -> Unit,
    viewModel: ArtistManagerViewModel,
) {
    val playerViewModel = LocalPlayerViewModel.current
    val uiState by viewModel.uiState.collectAsState()
    val isSaved by viewModel.isSaved.collectAsState()
    val browseId by viewModel.currentBrowseId.collectAsState()
    val success = uiState as? ArtistState.Success
    // El botón "Abrir en YouTube" solo tiene sentido con un id real de YouTube;
    // los sinteticos "local:..." no existen fuera de la BD.
    val browsableId = browseId?.takeIf { !it.startsWith("local:") }

    ArtistScreen(
        uiState = uiState,
        playerViewModel = playerViewModel,
        onNavigate = onNavigate,
        onBack = onBack,
        isSaved = isSaved,
        onOpenInBrowser = browsableId?.let { id ->
            { NativeDesktop.browse(URI("https://www.youtube.com/channel/$id")) }
        },
        onRetry = { browseId?.let { viewModel.loadArtist(it) } },
        actions = remember(viewModel, playerViewModel, success) {
            ArtistScreenActions(
                onToggleSave = { viewModel.toggleSave() },
                onPlayArtist = {
                    val endpoint = success?.artistPage?.artist?.playEndpoint
                        ?: return@ArtistScreenActions
                    playerViewModel.playEndpoint(endpoint)
                },
                onShuffleArtist = {
                    val endpoint = success?.artistPage?.artist?.shuffleEndpoint ?: return@ArtistScreenActions
                    playerViewModel.playEndpoint(endpoint)
                },
                onRadioArtist = {
                    val endpoint = success?.artistPage?.artist?.radioEndpoint
                        ?: return@ArtistScreenActions
                    playerViewModel.playEndpoint(endpoint)
                }
            )
        }
    )
}

data class ArtistScreenActions(
    val onToggleSave: () -> Unit,
    val onPlayArtist: () -> Unit,
    val onShuffleArtist: () -> Unit,
    val onRadioArtist: () -> Unit = {},
)


@Composable
fun ArtistScreen(
    uiState: ArtistState,
    onNavigate: (ScreenConfig) -> Unit,
    onBack: () -> Unit,
    isSaved: Boolean = false,
    onOpenInBrowser: (() -> Unit)? = null,
    onRetry: () -> Unit = {},
    actions: ArtistScreenActions,
    playerViewModel: PlayerViewModel
) {
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
    ) {
        when (uiState) {
            is ArtistState.Loading -> ArtistScreenSkeleton()
            is ArtistState.Success -> ArtistScreenContent(uiState.artistPage, onNavigate, isSaved, actions, playerViewModel)
            is ArtistState.Error -> if (uiState.isNotFound) {
                ExpressiveEmptyState(
                    icon = Icons.Default.ErrorOutline,
                    title = stringResource(Res.string.artist_not_found),
                    subtitle = stringResource(Res.string.artist_not_found_desc),
                    actionLabel = onOpenInBrowser?.let { stringResource(Res.string.open_in_youtube) },
                    onAction = onOpenInBrowser,
                )
            } else {
                ExpressiveEmptyState(
                    icon = Icons.Default.ErrorOutline,
                    title = stringResource(Res.string.something_went_wrong),
                    subtitle = uiState.message,
                    actionLabel = stringResource(Res.string.retry),
                    onAction = onRetry,
                )
            }
        }
    }
}

// Contenido principal
@Composable
private fun ArtistScreenContent(
    artistPage: ArtistPage,
    onNavigate: (ScreenConfig) -> Unit,
    isSaved: Boolean,
    actions: ArtistScreenActions,
    playerViewModel: PlayerViewModel
) {
    val lazyListState = rememberLazyListState()
    val surface = MaterialTheme.colorScheme.background
    val backdrop = LocalAppBackdrop.current
    val bannerHeightPx = with(LocalDensity.current) { 520.dp.toPx() }
    LaunchedEffect(artistPage.artist.thumbnail) {
        backdrop.imageUrl = upscaleThumbnailUrl(artistPage.artist.thumbnail, 1200)
        backdrop.scrollFraction = 0f
        backdrop.scrollOffsetPx = 0f
        backdrop.active = true
    }
    DisposableEffect(Unit) {
        onDispose {
            backdrop.active = false
            backdrop.imageUrl = null
            backdrop.scrollFraction = 0f
            backdrop.scrollOffsetPx = 0f
        }
    }
    LaunchedEffect(lazyListState, bannerHeightPx) {
        snapshotFlow {
            lazyListState.firstVisibleItemIndex to lazyListState.firstVisibleItemScrollOffset
        }.collect { (index, offset) ->
            backdrop.scrollOffsetPx = if (index == 0) {
                offset.toFloat()
            } else {
                bannerHeightPx + offset.toFloat()
            }
            backdrop.scrollFraction = if (index == 0) {
                (offset / bannerHeightPx).coerceIn(0f, 1f)
            } else {
                1f
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {

        // Sin fondo propio: usa el fondo global del shell, como el resto de pantallas.

        LazyColumn(
            state = lazyListState,
            modifier = Modifier.fillMaxSize(),
            // El banner es full-bleed detras del rail; las secciones suman su
            // inset lateral para no quedar tapadas.
            contentPadding = appScrollContentPadding(bottom = 24.dp, includeRailInset = false),
        ) {
            item(key = "banner") {
                ArtistBanner(
                    artistPage = artistPage,
                    isSaved = isSaved,
                    actions = actions,
                    surfaceColor = surface,
                    onNavigate = onNavigate
                )
            }

            itemsIndexed(
                artistPage.sections,
            ) { index , section ->
                val railStartInset = LocalContentStartInset.current
                val railEndInset = LocalContentEndInset.current

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp)
                ) {

                    SectionHeaderRow(
                        title = section.title,
                        modifier = Modifier.padding(
                            start = railStartInset,
                            end = railEndInset,
                            bottom = 6.dp,
                        ),
                    )

                    if (index == 0) {
                        Column(
                            modifier = Modifier.padding(
                                start = AppScreenContentHorizontal - 8.dp + railStartInset,
                                end = AppScreenContentHorizontal - 8.dp + railEndInset,
                            ),
                        ) {
                            section.items.forEachIndexed { rowIndex, item ->
                                SectionListItem(
                                    item = item,
                                    onNavigate = onNavigate,
                                    playerViewModel = playerViewModel,
                                    dividerBelow = rowIndex != section.items.lastIndex,
                                )
                            }
                        }

                    } else {
                        HorizontalScrollableRow(
                            state = rememberLazyListState(),
                            modifier = Modifier.fillMaxWidth().padding(end = railEndInset),
                            contentPadding = PaddingValues(
                                start = AppScreenContentHorizontal + railStartInset,
                                end = AppScreenContentHorizontal,
                            ),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            leftFadeBehindRail = true,
                        ) {

                            items(
                                section.items,
                                key = { it.id }
                            ) { item ->
                                SectionGridItem(
                                    item = item,
                                    onNavigate = onNavigate,
                                    playerViewModel = playerViewModel
                                )
                            }
                        }
                    }
                }
            }
        }

        AppVerticalScrollbar(
            state = lazyListState,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
        )
    }
}

// BANNER — imagen con gradientes multicapa al estilo YouTube Music
@Composable
fun ArtistBanner(
    artistPage: ArtistPage,
    isSaved: Boolean,
    actions: ArtistScreenActions,
    surfaceColor: Color,
    onNavigate: (ScreenConfig) -> Unit,
    modifier: Modifier = Modifier // Añadido para mejor reutilización
) {
    var descExpanded by remember { mutableStateOf(false) }

    // Evita recalcular en cada recomposición
    val hasPlayable = remember(artistPage.sections) {
        artistPage.sections.any { s -> s.items.any { it is SongItem } }
    }

    // Aumentamos la resolución a 1440 para que no se pixele en monitores grandes
    val urlImage = upscaleThumbnailUrl(artistPage.artist.thumbnail, 1200)

    // Fuente del cristal de los botones: la propia foto (hermana-anterior de
    // los botones, patrón sibling). Refractan la portada de verdad.
    val bannerHaze = rememberHazeState()
    val bannerGlass = LocalLiquidGlass.current
    val backdrop = LocalAppBackdrop.current
    val lensContainer = Color(0xFF1B1B1B)

    // Memorizamos los gradientes para ahorrar CPU
    val verticalGradient = remember(surfaceColor) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.00f to Color.Transparent,
                0.28f to Color.Transparent,
                0.52f to surfaceColor.copy(alpha = 0.20f),
                0.70f to surfaceColor.copy(alpha = 0.62f),
                0.84f to surfaceColor.copy(alpha = 0.88f),
                1.00f to surfaceColor
            )
        )
    }

    val horizontalGradient = remember {
        Brush.horizontalGradient(
            colorStops = arrayOf(
                0.00f to Color.Black.copy(alpha = 0.55f),
                1.00f to Color.Transparent
            )
        )
    }

    // Contenido sobre el fundido: el banner termina en surfaceColor, así que
    // en modo claro el texto y los botones van en negro y en oscuro en blanco.
    // El fundido no se toca.
    val onBanner = if (surfaceColor.luminance() > 0.5f) Color.Black else Color.White

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(520.dp) // Permite que el contenedor crezca si es necesario
            .animateContentSize(if (LocalAnimationsEnabled.current) expressiveTween(expressiveFadeDuration) else snap()) // Suaviza el cambio de tamaño al expandir el texto
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(bannerHaze),
        ) {
            if (!backdrop.active) {
            MusicPlayerImage(
                url = urlImage,
                contentDescription = artistPage.artist.title,
                modifier = Modifier.fillMaxSize(),
                shape = RectangleShape,
                placeholderType = PlaceholderType.ARTIST,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                // La URL se pide a 1200px; sin override MusicPlayerImage decodifica a 384px y se ve borrosa
                // al estirarse al banner (igual que hace Metrolist con AsyncImage + resize(1200, 1200)).
                coilSizeOverride = 1200,
            )
            }
        }

        if (!backdrop.active) {
        // Capa de gradiente vertical
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(verticalGradient)
        )

        // Capa de gradiente horizontal (sombra para el texto)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopStart)
                .background(horizontalGradient)
        )
        }

        val railStartInset = LocalContentStartInset.current
        val railEndInset = LocalContentEndInset.current
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(
                    start = 40.dp + railStartInset,
                    end = 40.dp + railEndInset,
                    top = 32.dp,
                    bottom = 32.dp,
                )
        ) {
            Text(
                text = artistPage.artist.title,
                style = MaterialTheme.typography.displayMediumEmphasized,
                color = onBanner,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(Modifier.height(6.dp))

            artistPage.monthlyListenerCount?.let { listeners ->
                Text(
                    text = listeners,
                    style = MaterialTheme.typography.bodyLarge,
                    color = onBanner.copy(alpha = 0.75f)
                )
                Spacer(Modifier.height(8.dp))
            }

            artistPage.description?.let { desc ->
                if (desc.isNotBlank()) {
                    Column(modifier = Modifier.fillMaxWidth(0.55f)) {
                        val animationsEnabled = LocalAnimationsEnabled.current
                        AnimatedContent(
                            targetState = descExpanded,
                            transitionSpec = {
                                if (animationsEnabled) {
                                    fadeIn(expressiveFadeTween()) togetherWith fadeOut(expressiveTween(150))
                                } else {
                                    EnterTransition.None togetherWith ExitTransition.None
                                }
                            },
                            label = "descAnim"
                        ) { expanded ->
                            Text(
                                text = desc,
                                style = MaterialTheme.typography.bodyMedium,
                                color = onBanner.copy(alpha = 0.72f),
                                maxLines = if (expanded) Int.MAX_VALUE else 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (desc.length > 120) {
                            PButtonText(
                                onClick = { descExpanded = !descExpanded },
                                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp),
                                modifier = Modifier.pointerHoverIcon(PointerIcon.Hand)
                            ) {
                                Text(
                                    text = if (descExpanded) stringResource(Res.string.less) else stringResource(Res.string.more),
                                    style = MaterialTheme.typography.labelMediumEmphasized,
                                    color = onBanner.copy(alpha = 0.9f)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }
            }

            // M3E hero actions: play solo-icono + shuffle/radio + subscribe.
            // Familia ordenada: el primario va lleno (onBanner), shuffle y
            // radio son tonales del mismo color y subscribe es outline.
            // Con cristal son lentes oscuras sobre la foto (siempre legibles
            // en claro y oscuro); sin cristal, los de abajo.
            var showHeroMenu by remember { mutableStateOf(false) }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PButtonIconFilled(
                    hazeState = bannerHaze,
                    glassContainerColor = lensContainer,
                    glassContentColor = Color.White,
                    onClick = { if (hasPlayable) actions.onPlayArtist() },
                    enabled = hasPlayable,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = onBanner,
                        contentColor = surfaceColor,
                        disabledContainerColor = onBanner.copy(alpha = 0.12f),
                        disabledContentColor = surfaceColor.copy(alpha = 0.38f),
                    ),
                    modifier = Modifier
                        .size(56.dp)
                        .pointerHoverIcon(if (hasPlayable) PointerIcon.Hand else PointerIcon.Default),
                ) {
                    Icon(
                        Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(Res.string.play_item),
                        modifier = Modifier.size(28.dp),
                    )
                }

                PButtonIconTonal(
                    hazeState = bannerHaze,
                    glassContainerColor = lensContainer,
                    glassContentColor = Color.White,
                    onClick = { if (hasPlayable) actions.onShuffleArtist() },
                    enabled = hasPlayable,
                    modifier = Modifier
                        .size(48.dp)
                        .pointerHoverIcon(if (hasPlayable) PointerIcon.Hand else PointerIcon.Default),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = onBanner.copy(alpha = 0.22f),
                        contentColor = onBanner,
                        disabledContainerColor = onBanner.copy(alpha = 0.08f),
                        disabledContentColor = onBanner.copy(alpha = 0.35f),
                    ),
                ) {
                    Icon(Icons.Rounded.Shuffle, stringResource(Res.string.shuffle), modifier = Modifier.size(22.dp))
                }

                PButtonIconTonal(
                    hazeState = bannerHaze,
                    glassContainerColor = lensContainer,
                    glassContentColor = Color.White,
                    onClick = { if (hasPlayable) actions.onRadioArtist() },
                    enabled = hasPlayable,
                    modifier = Modifier
                        .size(48.dp)
                        .pointerHoverIcon(if (hasPlayable) PointerIcon.Hand else PointerIcon.Default),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = onBanner.copy(alpha = 0.22f),
                        contentColor = onBanner,
                        disabledContainerColor = onBanner.copy(alpha = 0.08f),
                        disabledContentColor = onBanner.copy(alpha = 0.35f),
                    ),
                ) {
                    Icon(Icons.Rounded.Radio, stringResource(Res.string.radio_text), modifier = Modifier.size(22.dp))
                }

                val subscribedText = stringResource(Res.string.subscribed)
                val subscribeText = stringResource(Res.string.subscribe_text)
                val subLabel = buildString {
                    append(if (isSaved) subscribedText else subscribeText)
                    artistPage.subscriberCountText?.let { append("  $it") }
                }

                PButtonOutline(
                    hazeState = bannerHaze,
                    glassContainerColor = lensContainer,
                    glassContentColor = Color.White,
                    onClick = actions.onToggleSave,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = onBanner,
                        containerColor = Color.Transparent,
                    ),
                    border = BorderStroke(
                        width = 1.5.dp,
                        color = onBanner.copy(alpha = 0.65f),
                    ),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .pointerHoverIcon(PointerIcon.Hand),
                ) {
                    if (isSaved) {
                        Icon(Icons.Rounded.Check, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(subLabel, style = MaterialTheme.typography.ctaLabel, maxLines = 1)
                }

                PButtonIcon(
                    hazeState = bannerHaze,
                    containerColor = lensContainer,
                    contentTint = Color.White,
                    fallbackContent = Color.White,
                    onClick = { showHeroMenu = true },
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(Res.string.more_options),
                    size = 48.dp,
                    iconSize = 22.dp,
                )
                ArtistContextMenuPopup(
                    expanded = showHeroMenu,
                    onDismiss = { showHeroMenu = false },
                    title = artistPage.artist.title,
                    isSaved = isSaved,
                    onOpen = { onNavigate(ScreenConfig.Artist(artistPage.artist.id)) },
                    onPlay = { if (hasPlayable) actions.onPlayArtist() },
                    onShuffle = { if (hasPlayable) actions.onShuffleArtist() },
                    onRadio = { if (hasPlayable) actions.onRadioArtist() },
                    onToggleSave = actions.onToggleSave,
                    onShare = { copyTextToClipboard(artistPage.artist.shareLink) },
                    queueTarget = artistPage.artist,
                )
        }
    }
}}
