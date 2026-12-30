package com.tunecloud.app.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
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
import com.tunecloud.app.domain.model.ServerConfig
import com.tunecloud.app.domain.model.UserSettings
import com.tunecloud.app.domain.repository.AuthRepository
import com.tunecloud.app.domain.repository.SettingsRepository
import com.tunecloud.app.player.PlayerController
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

    TuneCloudTheme(
        themeMode = settings.themeMode,
        useDynamicWallpaperColors = settings.useDynamicWallpaperColors,
    ) {
        when (authState) {
            AuthState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularWavyProgressIndicator()
                }
            }

            AuthState.Unauthenticated -> {
                LoginScreen(onLoginSuccess = { /* authState flips automatically */ })
            }

            is AuthState.Authenticated -> {
                AuthenticatedAppShell(
                    initialOpenNowPlaying = initialOpenNowPlaying,
                    rootViewModel = rootViewModel,
                    playbackState = playbackState,
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedAppShell(
    initialOpenNowPlaying: Boolean,
    rootViewModel: AppRootViewModel,
    playbackState: com.tunecloud.app.player.PlaybackUiState,
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    var nowPlayingExpanded by remember { mutableStateOf(initialOpenNowPlaying) }

    val currentSong = playbackState.currentSong
    val dynamicColors = rememberDynamicPlayerColors(
        coverArtId = currentSong?.coverArtId,
        coverArtUrl = rootViewModel.coverUrl(currentSong?.coverArtId, 300),
    )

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
            TopDestination(LibraryRoute, "Библиотека", Icons.Rounded.LibraryMusic),
            TopDestination(SearchRoute, "Поиск", Icons.Rounded.Search),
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
            showBottomBar && currentSong != null -> 166.dp
            showBottomBar -> 92.dp
            currentSong != null -> 86.dp
            else -> 12.dp
        }
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
        ) { _ ->
            NavHost(
                navController = navController,
                startDestination = HomeRoute,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
            ) {
                composable<HomeRoute> {
                    HomeScreen(
                        onOpenAlbum = { navController.navigate(AlbumDetailRoute(it)) },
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

        // Floating Mini Player + Floating Expressive Bottom Navigation Bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AnimatedVisibility(
                visible = currentSong != null && !nowPlayingExpanded,
                enter = slideInVertically(
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                    initialOffsetY = { it },
                ) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            ) {
                FloatingMiniPlayer(
                    playbackState = playbackState,
                    coverUrl = rootViewModel.coverUrl(currentSong?.coverArtId, 240),
                    dynamicColors = dynamicColors,
                    onExpand = { nowPlayingExpanded = true },
                    onTogglePlayPause = { rootViewModel.playerController.togglePlayPause() },
                    onSkipNext = { rootViewModel.playerController.skipNext() },
                    onSkipPrevious = { rootViewModel.playerController.skipPrevious() },
                )
            }

            if (showBottomBar) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                    tonalElevation = 6.dp,
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                ) {
                    NavigationBar(
                        containerColor = Color.Transparent,
                        tonalElevation = 0.dp,
                    ) {
                        topDestinations.forEach { dest ->
                            val selected = when (dest.route) {
                                HomeRoute -> currentDest?.hasRoute<HomeRoute>() == true
                                LibraryRoute -> currentDest?.hasRoute<LibraryRoute>() == true
                                SearchRoute -> currentDest?.hasRoute<SearchRoute>() == true
                                else -> false
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(dest.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                label = { Text(dest.label) },
                            )
                        }
                    }
                }
            }
        }

        // Full-Screen Immersive Now Playing Overlay
        AnimatedVisibility(
            visible = nowPlayingExpanded && currentSong != null,
            enter = slideInVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                initialOffsetY = { it },
            ) + fadeIn(),
            exit = slideOutVertically(
                animationSpec = spring(stiffness = Spring.StiffnessMedium),
                targetOffsetY = { it },
            ) + fadeOut(),
        ) {
            NowPlayingScreen(
                dynamicColors = dynamicColors,
                onCollapse = { nowPlayingExpanded = false },
                onOpenAlbum = { albumId -> navController.navigate(AlbumDetailRoute(albumId)) },
                onOpenArtist = { artistId -> navController.navigate(ArtistDetailRoute(artistId)) },
            )
        }
    }
}
