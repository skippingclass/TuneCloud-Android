package com.tunecloud.app.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.tunecloud.app.domain.model.NavBarStyle
import com.tunecloud.app.domain.model.ServerConfig
import com.tunecloud.app.domain.model.UserSettings
import com.tunecloud.app.domain.repository.AuthRepository
import com.tunecloud.app.domain.repository.SettingsRepository
import com.tunecloud.app.player.PlaybackUiState
import com.tunecloud.app.player.PlayerController
import com.tunecloud.app.ui.components.ExpressiveLoader
import com.tunecloud.app.ui.screens.detail.AlbumDetailScreen
import com.tunecloud.app.ui.screens.detail.ArtistDetailScreen
import com.tunecloud.app.ui.screens.detail.PlaylistDetailScreen
import com.tunecloud.app.ui.screens.home.HomeScreen
import com.tunecloud.app.ui.screens.library.LibraryScreen
import com.tunecloud.app.ui.screens.login.LoginScreen
import com.tunecloud.app.ui.screens.nowplaying.FloatingMiniPlayer
import com.tunecloud.app.ui.screens.nowplaying.NowPlayingScreen
import com.tunecloud.app.ui.screens.search.SearchScreen
import com.tunecloud.app.ui.screens.settings.SettingsScreen
import com.tunecloud.app.ui.theme.DynamicPlayerColors
import com.tunecloud.app.ui.theme.LocalHairlineBorder
import com.tunecloud.app.ui.theme.TuneCloudTheme
import com.tunecloud.app.ui.theme.rememberDynamicPlayerColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.Serializable
import javax.inject.Inject

// Type-safe routes
@Serializable data object LoginRoute
@Serializable data object HomeRoute
@Serializable data object LibraryRoute
@Serializable data object SearchRoute
@Serializable data object SettingsRoute
@Serializable data class AlbumDetailRoute(val albumId: String)
@Serializable data class ArtistDetailRoute(val artistId: String)
@Serializable data class PlaylistDetailRoute(val playlistId: String)

private data class TopDestination(
    val route: Any,
    val label: String,
    val icon: ImageVector,
)

sealed interface AuthState {
    data object Loading : AuthState
    data object Unauthenticated : AuthState
    data class Authenticated(val config: ServerConfig) : AuthState
}

@HiltViewModel
class AppRootViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    settingsRepository: SettingsRepository,
    val playerController: PlayerController,
) : ViewModel() {

    val authState: StateFlow<AuthState> = authRepository.serverConfig
        .map { cfg -> if (cfg != null) AuthState.Authenticated(cfg) else AuthState.Unauthenticated }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AuthState.Loading)

    val settings: StateFlow<UserSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    fun coverUrl(coverArtId: String?, size: Int = 300): String? =
        authRepository.buildCoverArtUrl(coverArtId, size)
}

@Composable
fun TuneCloudApp(
    initialOpenNowPlaying: Boolean = false,
    rootViewModel: AppRootViewModel = hiltViewModel(),
) {
    val authState by rootViewModel.authState.collectAsStateWithLifecycle()
    val settings by rootViewModel.settings.collectAsStateWithLifecycle()
    val playbackState by rootViewModel.playerController.state.collectAsStateWithLifecycle()

    val currentSong = playbackState.currentSong
    val dynamicColors = rememberDynamicPlayerColors(
        coverArtId = currentSong?.coverArtId,
        coverArtUrl = rootViewModel.coverUrl(currentSong?.coverArtId, 300),
    )

    TuneCloudTheme(
        settings = settings,
        ambientTint = if (dynamicColors.hasArtworkTint) dynamicColors.accent else null,
    ) {
        AnimatedContent(
            targetState = authState,
            transitionSpec = {
                (fadeIn(tween(260)) + scaleIn(initialScale = 0.96f)) togetherWith
                    (fadeOut(tween(200)) + scaleOut(targetScale = 0.98f))
            },
            label = "authStateTransition",
        ) { currentAuth ->
            when (currentAuth) {
                AuthState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        ExpressiveLoader()
                    }
                }

                AuthState.Unauthenticated -> {
                    LoginScreen(onLoginSuccess = { /* authState flips automatically */ })
                }

                is AuthState.Authenticated -> {
                    AuthenticatedAppShell(
                        initialOpenNowPlaying = initialOpenNowPlaying,
                        rootViewModel = rootViewModel,
                        settings = settings,
                        playbackState = playbackState,
                        dynamicColors = dynamicColors,
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthenticatedAppShell(
    initialOpenNowPlaying: Boolean,
    rootViewModel: AppRootViewModel,
    settings: UserSettings,
    playbackState: PlaybackUiState,
    dynamicColors: DynamicPlayerColors,
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    var nowPlayingExpanded by remember { mutableStateOf(initialOpenNowPlaying) }

    val currentSong = playbackState.currentSong

    LaunchedEffect(playbackState.errorMessage) {
        playbackState.errorMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            rootViewModel.playerController.clearError()
        }
    }

    LaunchedEffect(currentSong == null) {
        if (currentSong == null && nowPlayingExpanded) {
            nowPlayingExpanded = false
        }
    }

    BackHandler(enabled = nowPlayingExpanded) {
        nowPlayingExpanded = false
    }

    val topDestinations = remember {
        listOf(
            TopDestination(HomeRoute, "Главная", Icons.Rounded.Home),
            TopDestination(SearchRoute, "Поиск", Icons.Rounded.Search),
            TopDestination(LibraryRoute, "Библиотека", Icons.Rounded.LibraryMusic),
        )
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination
    val showBottomBar = currentDest != null && (
        currentDest.hasRoute<HomeRoute>() ||
            currentDest.hasRoute<LibraryRoute>() ||
            currentDest.hasRoute<SearchRoute>()
        )

    val bottomPadding = PaddingValues(
        bottom = when {
            showBottomBar && currentSong != null -> 158.dp
            showBottomBar -> 84.dp
            currentSong != null -> 86.dp
            else -> 12.dp
        }
    )

    SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
        val sharedScope = this

        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                containerColor = MaterialTheme.colorScheme.background,
            ) { _ ->
                NavHost(
                    navController = navController,
                    startDestination = HomeRoute,
                    enterTransition = {
                        fadeIn(tween(240)) + scaleIn(
                            initialScale = 0.965f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        )
                    },
                    exitTransition = {
                        fadeOut(tween(180)) + scaleOut(targetScale = 0.98f)
                    },
                    popEnterTransition = {
                        fadeIn(tween(240)) + scaleIn(initialScale = 0.97f)
                    },
                    popExitTransition = {
                        fadeOut(tween(180)) + scaleOut(targetScale = 0.95f)
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding(),
                ) {
                    composable<HomeRoute> {
                        HomeScreen(
                            onOpenAlbum = { navController.navigate(AlbumDetailRoute(it)) },
                            onOpenLibrary = {
                                navController.navigate(LibraryRoute) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onOpenSettings = { navController.navigate(SettingsRoute) },
                            bottomContentPadding = bottomPadding,
                        )
                    }

                    composable<LibraryRoute> {
                        LibraryScreen(
                            onOpenAlbum = { navController.navigate(AlbumDetailRoute(it)) },
                            onOpenArtist = { navController.navigate(ArtistDetailRoute(it)) },
                            onOpenPlaylist = { navController.navigate(PlaylistDetailRoute(it)) },
                            bottomContentPadding = bottomPadding,
                        )
                    }

                    composable<SearchRoute> {
                        SearchScreen(
                            onOpenAlbum = { navController.navigate(AlbumDetailRoute(it)) },
                            onOpenArtist = { navController.navigate(ArtistDetailRoute(it)) },
                            bottomContentPadding = bottomPadding,
                        )
                    }

                    composable<AlbumDetailRoute> { entry ->
                        val route = entry.toRoute<AlbumDetailRoute>()
                        AlbumDetailScreen(
                            albumId = route.albumId,
                            onBack = { navController.popBackStack() },
                            onOpenArtist = { navController.navigate(ArtistDetailRoute(it)) },
                            bottomContentPadding = bottomPadding,
                        )
                    }

                    composable<ArtistDetailRoute> { entry ->
                        val route = entry.toRoute<ArtistDetailRoute>()
                        ArtistDetailScreen(
                            artistId = route.artistId,
                            onBack = { navController.popBackStack() },
                            onOpenAlbum = { navController.navigate(AlbumDetailRoute(it)) },
                            onOpenArtist = { navController.navigate(ArtistDetailRoute(it)) },
                            bottomContentPadding = bottomPadding,
                        )
                    }

                    composable<PlaylistDetailRoute> { entry ->
                        val route = entry.toRoute<PlaylistDetailRoute>()
                        PlaylistDetailScreen(
                            playlistId = route.playlistId,
                            onBack = { navController.popBackStack() },
                            onOpenAlbum = { navController.navigate(AlbumDetailRoute(it)) },
                            onOpenArtist = { navController.navigate(ArtistDetailRoute(it)) },
                            bottomContentPadding = bottomPadding,
                        )
                    }

                    composable<SettingsRoute> {
                        SettingsScreen(
                            onBack = { navController.popBackStack() },
                            onLoggedOut = { /* AuthState transitions to Unauthenticated */ },
                            bottomContentPadding = bottomPadding,
                        )
                    }
                }
            }

            // Floating Mini Player + Design Lab switchable Bottom Navigation Bar
            val isDocked = settings.navBarStyle == NavBarStyle.DOCKED_TUNECLOUD
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .then(
                        if (isDocked) Modifier else Modifier.navigationBarsPadding().padding(bottom = 8.dp)
                    ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AnimatedVisibility(
                    visible = currentSong != null && !nowPlayingExpanded,
                    enter = slideInVertically(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                        initialOffsetY = { it },
                    ) + fadeIn(),
                    exit = fadeOut(tween(150)),
                ) {
                    FloatingMiniPlayer(
                        playbackState = playbackState,
                        coverUrl = rootViewModel.coverUrl(currentSong?.coverArtId, 240),
                        dynamicColors = dynamicColors,
                        sharedTransitionScope = sharedScope,
                        animatedVisibilityScope = this@AnimatedVisibility,
                        onExpand = { nowPlayingExpanded = true },
                        onTogglePlayPause = { rootViewModel.playerController.togglePlayPause() },
                        onSkipNext = { rootViewModel.playerController.skipNext() },
                        onSkipPrevious = { rootViewModel.playerController.skipPrevious() },
                        onToggleStar = { rootViewModel.playerController.toggleCurrentSongStar() },
                        modifier = if (isDocked && !showBottomBar) {
                            Modifier.navigationBarsPadding().padding(bottom = 8.dp)
                        } else {
                            Modifier
                        },
                    )
                }

                AnimatedVisibility(
                    visible = showBottomBar && !nowPlayingExpanded,
                    enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                ) {
                    val destSnapshot = currentDest
                    if (isDocked) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.96f))
                                .navigationBarsPadding(),
                        ) {
                            HorizontalDivider(thickness = 0.6.dp, color = LocalHairlineBorder.current)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                topDestinations.forEach { dest ->
                                    val selected = destSnapshot != null && when (dest.route) {
                                        HomeRoute -> destSnapshot.hasRoute<HomeRoute>()
                                        LibraryRoute -> destSnapshot.hasRoute<LibraryRoute>()
                                        SearchRoute -> destSnapshot.hasRoute<SearchRoute>()
                                        else -> false
                                    }
                                    ExpressiveNavPillItem(
                                        icon = dest.icon,
                                        label = dest.label,
                                        selected = selected,
                                        showPillBg = false,
                                        onClick = {
                                            navController.navigate(dest.route) {
                                                popUpTo(navController.graph.findStartDestination().id) {
                                                    saveState = true
                                                }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f),
                            border = BorderStroke(0.8.dp, LocalHairlineBorder.current),
                            shadowElevation = 10.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                topDestinations.forEach { dest ->
                                    val selected = destSnapshot != null && when (dest.route) {
                                        HomeRoute -> destSnapshot.hasRoute<HomeRoute>()
                                        LibraryRoute -> destSnapshot.hasRoute<LibraryRoute>()
                                        SearchRoute -> destSnapshot.hasRoute<SearchRoute>()
                                        else -> false
                                    }
                                    ExpressiveNavPillItem(
                                        icon = dest.icon,
                                        label = dest.label,
                                        selected = selected,
                                        showPillBg = true,
                                        onClick = {
                                            navController.navigate(dest.route) {
                                                popUpTo(navController.graph.findStartDestination().id) {
                                                    saveState = true
                                                }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Full-Screen Immersive Now Playing with Shared Element Morph
            AnimatedVisibility(
                visible = nowPlayingExpanded && currentSong != null,
                enter = fadeIn(tween(220)),
                exit = fadeOut(tween(180)),
            ) {
                NowPlayingScreen(
                    dynamicColors = dynamicColors,
                    sharedTransitionScope = sharedScope,
                    animatedVisibilityScope = this@AnimatedVisibility,
                    onCollapse = { nowPlayingExpanded = false },
                    onOpenAlbum = { albumId -> navController.navigate(AlbumDetailRoute(albumId)) },
                    onOpenArtist = { artistId -> navController.navigate(ArtistDetailRoute(artistId)) },
                )
            }
        }
    }
}

@Composable
private fun ExpressiveNavPillItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    showPillBg: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pillBg by animateColorAsState(
        targetValue = if (selected && showPillBg) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
        } else {
            Color.Transparent
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "navPillBg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "navContent",
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 0.96f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "navIconScale",
    )

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = pillBg,
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    },
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}
