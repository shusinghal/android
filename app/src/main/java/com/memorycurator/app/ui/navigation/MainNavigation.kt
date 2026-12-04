package com.memorycurator.app.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import com.memorycurator.app.data.local.DatabaseProvider
import com.memorycurator.app.data.media.MediaIndexer
import com.memorycurator.app.data.media.MediaRepository
import com.memorycurator.app.data.media.MediaRepositoryImpl
import com.memorycurator.app.feature.albums.data.AlbumsRepository
import com.memorycurator.app.feature.albums.ui.AlbumsScreen
import com.memorycurator.app.feature.albums.ui.AlbumsViewModel
import com.memorycurator.app.feature.albums.ui.AlbumsViewModelFactory
import com.memorycurator.app.feature.gallery.ui.GalleryScreen
import com.memorycurator.app.feature.maps.ui.MapsScreen
import com.memorycurator.app.feature.timeline.data.TimelineGrouper
import com.memorycurator.app.feature.albums.model.Album
import com.memorycurator.app.feature.timeline.model.TimelineGroup
import com.memorycurator.app.feature.timeline.ui.TimelineDetailScreen
import com.memorycurator.app.feature.timeline.ui.TimelineScreen
import com.memorycurator.app.ui.screens.OnboardingScreen
import com.memorycurator.app.ui.screens.ProfileScreen
import com.memorycurator.app.ui.gallery.GalleryViewModel
import com.memorycurator.app.ui.theme.GlassTheme
import com.memorycurator.app.ui.navigation.LocalRouteSelection
import com.memorycurator.app.ui.components.BlurBackground
import kotlinx.coroutines.launch

@Composable
fun MainNavigation(
    viewModel: GalleryViewModel,
    openTimelineFresh: Boolean = false
) {
    val context = LocalContext.current

    val mediaRepository = remember {
        MediaRepositoryImpl(context)
    }

    val database = remember {
        DatabaseProvider.getDatabase(context)
    }

    val mediaIndexer = remember {
        MediaIndexer(context, database.mediaDao())
    }

    val albumsRepository = remember {
        AlbumsRepository(
            database.mediaDao()
        )
    }

    val albumsViewModel: AlbumsViewModel =
        viewModel(
            factory = AlbumsViewModelFactory(
                albumsRepository,
                mediaRepository,
                mediaIndexer
            )
        )

    val pagingPhotos =
        viewModel.photos.collectAsLazyPagingItems()

    val allPhotos by viewModel.allPhotos.collectAsState(initial = emptyList())

    val timelineGroups = remember(
        allPhotos
    ) {
        TimelineGrouper.groupByDate(
            allPhotos
        )
    }

    var selectedRoute by remember {
        mutableStateOf(BottomNavItem.Timeline.route)
    }

    var selectedTimelineGroup by remember { mutableStateOf<TimelineGroup?>(null) }
    var selectedAlbumGroup by remember { mutableStateOf<TimelineGroup?>(null) }
    var selectedMapGroup by remember { mutableStateOf<TimelineGroup?>(null) }
    var isBestTakesTriggered by remember { mutableStateOf(false) }

    LaunchedEffect(openTimelineFresh) {
        if (openTimelineFresh) {
            selectedRoute = BottomNavItem.Timeline.route
            selectedTimelineGroup = null
            selectedAlbumGroup = null
            selectedMapGroup = null
            isBestTakesTriggered = false
        }
    }
    
    val timelineListState = rememberLazyListState()
    val galleryGridState = rememberLazyGridState()
    val albumsListState = rememberLazyListState()
    val mapsListState = rememberLazyListState()

    val scope = rememberCoroutineScope()

    var showOnboarding by remember {
        mutableStateOf(
            context.getSharedPreferences("prefs", android.content.Context.MODE_PRIVATE)
                .getBoolean("first_run", true)
        )
    }

    if (showOnboarding) {
        OnboardingScreen(
            onContinue = {
                context.getSharedPreferences("prefs", android.content.Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean("first_run", false)
                    .apply()
                showOnboarding = false
                viewModel.indexMedia()
            }
        )
        return
    }

    MainNavigationContent(
        selectedRoute = selectedRoute,
        onRouteSelected = { selectedRoute = it },
        timelineGroups = timelineGroups,
        galleryViewModel = viewModel,
        albumsViewModel = albumsViewModel,
        selectedTimelineGroup = selectedTimelineGroup,
        onTimelineGroupSelected = { group, isBestTakes ->
            isBestTakesTriggered = isBestTakes
            selectedTimelineGroup = group
        },
        selectedAlbumGroup = selectedAlbumGroup,
        onAlbumGroupSelected = { group, isBestTakes ->
            isBestTakesTriggered = isBestTakes
            selectedAlbumGroup = group
        },
        selectedMapGroup = selectedMapGroup,
        onMapGroupSelected = { group, isBestTakes ->
            isBestTakesTriggered = isBestTakes
            selectedMapGroup = group
        },
        isBestTakesTriggered = isBestTakesTriggered,
        mediaRepository = mediaRepository,
        mediaIndexer = mediaIndexer,
        timelineListState = timelineListState,
        galleryGridState = galleryGridState,
        albumsListState = albumsListState,
        mapsListState = mapsListState,
        scope = scope
    )
}

@Composable
fun MainNavigationContent(
    selectedRoute: String,
    onRouteSelected: (String) -> Unit,
    timelineGroups: List<TimelineGroup>,
    galleryViewModel: GalleryViewModel?,
    albumsViewModel: AlbumsViewModel?,
    selectedTimelineGroup: TimelineGroup?,
    onTimelineGroupSelected: (TimelineGroup?, Boolean) -> Unit,
    selectedAlbumGroup: TimelineGroup?,
    onAlbumGroupSelected: (TimelineGroup?, Boolean) -> Unit,
    selectedMapGroup: TimelineGroup?,
    onMapGroupSelected: (TimelineGroup?, Boolean) -> Unit,
    isBestTakesTriggered: Boolean = false,
    mediaRepository: MediaRepository?,
    mediaIndexer: MediaIndexer?,
    timelineListState: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(),
    galleryGridState: androidx.compose.foundation.lazy.grid.LazyGridState = rememberLazyGridState(),
    albumsListState: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(),
    mapsListState: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(),
    scope: kotlinx.coroutines.CoroutineScope
) {
    // Handle System Back Button
    BackHandler(enabled = selectedTimelineGroup != null || selectedAlbumGroup != null || selectedMapGroup != null) {
        if (selectedTimelineGroup != null && selectedRoute == "timeline") {
            onTimelineGroupSelected(null, false)
        } else if (selectedAlbumGroup != null && selectedRoute == "albums") {
            onAlbumGroupSelected(null, false)
        } else if (selectedMapGroup != null && selectedRoute == "maps") {
            onMapGroupSelected(null, false)
        }
    }

    // Detect Invert Scroll (Scrolling Up)
    val isScrollingUp = rememberIsScrollingUp(timelineListState)

    CompositionLocalProvider(LocalRouteSelection provides onRouteSelected) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF4F4F8))
    ) {
        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            when (selectedRoute) {
                "gallery" -> {
                    if (galleryViewModel != null) {
                        GalleryScreen(
                            viewModel = galleryViewModel,
                            state = galleryGridState
                        )
                    }
                }

                "timeline" -> {
                    if (selectedTimelineGroup != null) {
                        TimelineDetailScreen(
                            group = selectedTimelineGroup,
                            onBack = { onTimelineGroupSelected(null, false) },
                            onBestTakesClick = { onTimelineGroupSelected(it, true) },
                            repository = mediaRepository,
                            mediaIndexer = mediaIndexer,
                            initialBestTakesActive = isBestTakesTriggered,
                                selectedRoute = selectedRoute
                        )
                    } else {
                        TimelineScreen(
                            groups = timelineGroups,
                            onGroupClick = { onTimelineGroupSelected(it, false) },
                            onBestTakesClick = { onTimelineGroupSelected(it, true) },
                            onRefresh = { galleryViewModel?.indexMedia() },
                            state = timelineListState
                        )
                    }
                }

                "albums" -> {
                    if (albumsViewModel != null) {
                        if (selectedAlbumGroup != null) {
                            TimelineDetailScreen(
                                group = selectedAlbumGroup,
                                onBack = { onAlbumGroupSelected(null, false) },
                                onBestTakesClick = { onAlbumGroupSelected(it, true) },
                                repository = mediaRepository,
                                mediaIndexer = mediaIndexer,
                                initialBestTakesActive = isBestTakesTriggered,
                                selectedRoute = selectedRoute
                            )
                        } else {
                            AlbumsScreen(
                                viewModel = albumsViewModel,
                                onAlbumClick = { album ->
                                    scope.launch {
                                        val photos = albumsViewModel.getPhotosInAlbum(album)
                                        onAlbumGroupSelected(TimelineGroup(album.folderName, photos), false)
                                    }
                                },
                                onPhotosForCuration = { photos ->
                                    val albumName = "Library Album"
                                    onAlbumGroupSelected(TimelineGroup(albumName, photos), true)
                                },
                                state = albumsListState
                            )
                        }
                    }
                }

                "maps" -> {
                    if (albumsViewModel != null) {
                        if (selectedMapGroup != null) {
                            TimelineDetailScreen(
                                group = selectedMapGroup,
                                onBack = { onMapGroupSelected(null, false) },
                                onBestTakesClick = { onMapGroupSelected(it, true) },
                                repository = mediaRepository,
                                mediaIndexer = mediaIndexer,
                                initialBestTakesActive = isBestTakesTriggered,
                                selectedRoute = selectedRoute
                            )
                        } else {
                            MapsScreen(
                                viewModel = albumsViewModel,
                                onAlbumClick = { album ->
                                    scope.launch {
                                        val photos = albumsViewModel.getPhotosAtLocation(album)
                                        onMapGroupSelected(TimelineGroup(album.folderName, photos), false)
                                    }
                                },
                                onPhotosForCuration = { photos ->
                                    val locationName = "Location Photos"
                                    onMapGroupSelected(TimelineGroup(locationName, photos), true)
                                },
                                state = mapsListState
                            )
                        }
                    }
                }

                "profile" -> {
                    ProfileScreen()
                }
            }
        }
        val density = LocalDensity.current
        val statusBarHeightDp = with(density) { WindowInsets.statusBars.getTop(density).toDp() }

        // Top Surface Fade (strictly covering the notification bar)
//        Box(
//            modifier = Modifier
//                .align(Alignment.TopCenter)
//                .fillMaxWidth()
//                .height(statusBarHeightDp) // <--- Exactly matches notification bar height
//                .background(
//                    Brush.verticalGradient(
//                        0.0f to Color.White,
//                        1.0f to Color.White.copy(alpha = 0.8f)
//                    )
//                )
//        )


        // Bottom Scrim / Gradient Shadow (near bottom navigation)
//        Box(
//            modifier = Modifier
//                .align(Alignment.BottomCenter)
//                .fillMaxWidth()
//                .height(50.dp)
//                .background(
//                    Brush.verticalGradient(
//                        colors = listOf(
//                            Color.Transparent,
//                            Color.Black.copy(alpha = 0.25f)
//                        )
//                    )
//                )
//        )

        /*
        // Floating AppBottomBar pinned at Alignment.BottomCenter
        val showBottomBar = remember(selectedRoute, selectedTimelineGroup, selectedAlbumGroup, selectedMapGroup, isScrollingUp) {
            val isDetailActive = selectedTimelineGroup != null || selectedAlbumGroup != null || selectedMapGroup != null
            !isDetailActive && isScrollingUp
        }
        AnimatedVisibility(
            visible = showBottomBar,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            AppBottomBar(
                selectedRoute = selectedRoute,
                onRouteSelected = onRouteSelected
            )
        }
        */

    }
    }
}

@Preview
@Composable
fun MainNavigationPreview() {
    GlassTheme {
        MainNavigationContent(
            selectedRoute = BottomNavItem.Timeline.route,
            onRouteSelected = {},
            timelineGroups = emptyList(),
            galleryViewModel = null,
            albumsViewModel = null,
            selectedTimelineGroup = null,
            onTimelineGroupSelected = { _, _ -> },
            selectedAlbumGroup = null,
            onAlbumGroupSelected = { _, _ -> },
            selectedMapGroup = null,
            onMapGroupSelected = { _, _ -> },
            isBestTakesTriggered = false,
            mediaRepository = null,
            mediaIndexer = null,
            scope = rememberCoroutineScope()
        )
    }
}

@Composable
fun rememberIsScrollingUp(state: androidx.compose.foundation.lazy.LazyListState): Boolean {
    var isScrollingUp by remember { mutableStateOf(true) }
    var previousIndex by remember { mutableIntStateOf(state.firstVisibleItemIndex) }
    var previousScrollOffset by remember { mutableIntStateOf(state.firstVisibleItemScrollOffset) }

    LaunchedEffect(state) {
        snapshotFlow { Pair(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset) }
            .collect { (currentIndex, currentOffset) ->
                val delta = if (currentIndex != previousIndex) {
                    (currentIndex - previousIndex) * 1000
                } else {
                    currentOffset - previousScrollOffset
                }
                if (delta < -10) {
                    isScrollingUp = true
                } else if (delta > 10) {
                    isScrollingUp = false
                }
                previousIndex = currentIndex
                previousScrollOffset = currentOffset
            }
    }
    return isScrollingUp
}
