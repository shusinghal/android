package com.memorycurator.app.feature.timeline.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatchPrediction
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.ViewAgenda
import com.memorycurator.app.feature.timeline.ui.components.TimelineClusterView
import androidx.compose.material3.*
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.memorycurator.app.core.ai.CuratedResult
import com.memorycurator.app.core.ai.RejectionReason
import com.memorycurator.app.data.media.MediaIndexer
import com.memorycurator.app.data.media.MediaPhoto
import com.memorycurator.app.data.media.MediaRepository
import com.memorycurator.app.feature.timeline.model.TimelineGroup
import com.memorycurator.app.ui.preview.PreviewStockPhotos
import com.memorycurator.app.ui.screens.AICurationViewModel
import com.memorycurator.app.ui.screens.AICurationViewModelFactory
import com.memorycurator.app.ui.screens.AnalysisProgressView
import com.memorycurator.app.ui.screens.CurationViewerScreen
import com.memorycurator.app.ui.theme.MemoryCuratorTheme
import com.memorycurator.app.ui.navigation.LocalMediaNavigator
import com.memorycurator.app.ui.components.AppScreenLayout
import com.memorycurator.app.ui.components.App3DCard
import com.memorycurator.app.ui.navigation.BottomNavItem

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TimelineDetailScreen(
    group: TimelineGroup,
    onBack: () -> Unit,
    onBestTakesClick: (TimelineGroup) -> Unit,
    repository: MediaRepository? = null,
    mediaIndexer: MediaIndexer? = null,
    initialBestTakesActive: Boolean = false
) {
    var selectedIndex by remember { mutableIntStateOf(-1) }
    var isBestTakesActive by rememberSaveable { mutableStateOf(initialBestTakesActive) }
    var isClusterView by rememberSaveable { mutableStateOf(true) }
    var viewerSourceList by remember { mutableStateOf<List<CuratedResult>>(emptyList()) }
    var showDeleteConfirmation by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val navigator = LocalMediaNavigator.current

    val viewModel: AICurationViewModel? = if (repository != null && mediaIndexer != null) {
        viewModel(
            key = "curation_${group.title}",
            factory = AICurationViewModelFactory(repository, mediaIndexer, context)
        )
    } else null
    val analysisResults by viewModel?.analysisResults?.collectAsState() ?: remember { mutableStateOf(emptyList()) }
    val isAnalyzing by viewModel?.isAnalyzing?.collectAsState() ?: remember { mutableStateOf(false) }
    val isSyncing by viewModel?.isSyncing?.collectAsState() ?: remember { mutableStateOf(false) }
    val progress by viewModel?.progress?.collectAsState() ?: remember { mutableStateOf(null) }

    val isSelectionMode by viewModel?.isSelectionMode?.collectAsState() ?: remember { mutableStateOf(false) }
    val selectedIds by viewModel?.selectedIds?.collectAsState() ?: remember { mutableStateOf(emptySet()) }
    val isDirty by viewModel?.isDirty?.collectAsState() ?: remember { mutableStateOf(false) }

    // Derived Category Slices
    val permissionRequest by viewModel?.permissionRequest?.collectAsState() ?: remember { mutableStateOf(null) }
    val favoriteRequest by viewModel?.favoriteRequest?.collectAsState() ?: remember { mutableStateOf(null) }
    val syncStatus by viewModel?.syncStatus?.collectAsState() ?: remember { mutableStateOf(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel?.consumePermissionRequest()
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            // Permission granted! Auto-retry the save operation
            viewModel?.syncAllToExif(context)
        }
    }

    val favoriteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { _ ->
        viewModel?.consumeFavoriteRequest()
    }

    val editLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { _ ->
        viewModel?.refresh()
    }

    LaunchedEffect(permissionRequest) {
        permissionRequest?.let {
            permissionLauncher.launch(it)
        }
    }

    LaunchedEffect(favoriteRequest) {
        favoriteRequest?.let {
            favoriteLauncher.launch(it)
        }
    }

    LaunchedEffect(syncStatus) {
        syncStatus?.let {
            snackbarHostState.showSnackbar(it)
            viewModel?.consumeSyncStatus()
        }
    }

    val keepers = remember(analysisResults) { analysisResults.filter { it.score != -1f && it.isBestTake } }
    val forReview = remember(analysisResults) { analysisResults.filter { it.score != -1f && !it.isBestTake } }
    val notAnalyzed = remember(analysisResults) { analysisResults.filter { it.score == -1f } }

    // Filter out photos that might have been deleted but index hasn't caught up
    val activePhotos = group.photos

    // Keep viewerSourceList in sync with latest analysis results without changing structure
    LaunchedEffect(analysisResults) {
        if (selectedIndex >= 0 && viewerSourceList.isNotEmpty()) {
            val latestMap = analysisResults.associateBy { it.photo.id }
            viewerSourceList = viewerSourceList.map { item ->
                latestMap[item.photo.id] ?: item
            }
        }
    }

    val listState = rememberLazyListState()

    val deleteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            viewModel?.deleteSelected()
        }
    }

    fun requestTrash(uris: List<Uri>) {
        if (uris.isEmpty()) return
        try {
            val pendingIntent = MediaStore.createTrashRequest(context.contentResolver, uris, true)
            deleteLauncher.launch(IntentSenderRequest.Builder(pendingIntent.intentSender).build())
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    LaunchedEffect(group.photos) {
        viewModel?.setSessionPhotos(group.photos)
    }

    LaunchedEffect(initialBestTakesActive) {
        if (initialBestTakesActive && group.photos.isNotEmpty()) {
            isBestTakesActive = true
            viewModel?.filterBestTakes(context, group.photos)
        }
    }

    LaunchedEffect(analysisResults) {
        if (analysisResults.any { it.score != -1f }) {
            isBestTakesActive = true
        }
    }

    LaunchedEffect(isAnalyzing) {
        if (!isAnalyzing && isBestTakesActive && analysisResults.isNotEmpty()) {
            listState.scrollToItem(0)
        }
    }

    BackHandler(enabled = selectedIndex >= 0 || isSelectionMode) {
        if (selectedIndex >= 0) {
            selectedIndex = -1
        } else {
            viewModel?.toggleSelectionMode(false)
        }
    }

    val isPhysicalEnabled = remember { com.memorycurator.app.data.local.UserPreferences(context).isPhysicalStorageEnabled }

    AppScreenLayout(
        title = group.title,
        subtitle = "${activePhotos.size} photos",
        selectedRoute = BottomNavItem.Timeline.route,
        showBottomBar = !isSelectionMode,
        listState = listState,
        topActions = {
            if (isSelectionMode) {
                val idsToSelectCount = if (analysisResults.isNotEmpty()) analysisResults.size else activePhotos.size
                val isAllSelected = selectedIds.size == idsToSelectCount && idsToSelectCount > 0
                IconButton(onClick = { viewModel?.selectAll() }) {
                    Icon(
                        imageVector = if (isAllSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                        contentDescription = if (isAllSelected) "Deselect All" else "Select All",
                        tint = Color(0xFF111115)
                    )
                }
            } else {
                if (isBestTakesActive && analysisResults.isNotEmpty()) {
                    Surface(
                        onClick = {
                            isBestTakesActive = false
                            viewModel?.resetCuration(group.photos)
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White,
                        shadowElevation = 3.dp,
                        border = BorderStroke(0.8.dp, Color(0xFFDCDCE0))
                    ) {
                        Text(
                            text = "Reset",
                            color = Color(0xFF111115),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                Surface(
                    onClick = { isClusterView = !isClusterView },
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White,
                    shadowElevation = 3.dp,
                    border = BorderStroke(0.8.dp, Color(0xFFDCDCE0))
                ) {
                    Box(
                        modifier = Modifier.padding(6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isClusterView) Icons.Default.GridView else Icons.Default.ViewAgenda,
                            contentDescription = if (isClusterView) "Grid View" else "Cluster View",
                            tint = Color(0xFF111115),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (!isBestTakesActive || analysisResults.isEmpty() || notAnalyzed.isNotEmpty()) {
                    Surface(
                        onClick = {
                            isBestTakesActive = true
                            viewModel?.filterBestTakes(context, group.photos)
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFE8F5E9),
                        shadowElevation = 3.dp,
                        border = BorderStroke(0.8.dp, Color(0xFF81C784))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = Color(0xFF2E7D32),
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "FIND BEST TAKES",
                                color = Color(0xFF2E7D32),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.3.sp
                            )
                        }
                    }
                }

                if (isBestTakesActive && analysisResults.isNotEmpty() && isPhysicalEnabled && isDirty) {
                    Surface(
                        onClick = { viewModel?.syncAllToExif(context) },
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFE8F5E9),
                        shadowElevation = 3.dp,
                        border = BorderStroke(0.8.dp, Color(0xFF81C784))
                    ) {
                        Text(
                            text = "Save",
                            color = Color(0xFF2E7D32),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    ) { topPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
        ) {
            AnimatedContent(
                targetState = isAnalyzing,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "analysis_transition"
            ) { analyzing ->
                if (analyzing) {
                    progress?.let { currentProgress ->
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            AnalysisProgressView(currentProgress)
                        }
                    }
                } else {
                    if (isClusterView && isBestTakesActive && analysisResults.any { it.score != -1f }) {
                        TimelineClusterView(
                            results = analysisResults,
                            photos = activePhotos,
                            modifier = Modifier.fillMaxSize(),
                            state = listState,
                            topPadding = topPadding,
                            isSelectionMode = isSelectionMode,
                            selectedIds = selectedIds,
                            onPhotoSelectionToggle = { id -> viewModel?.togglePhotoSelection(id) },
                            onSelectPhotos = { ids -> viewModel?.selectSectionIds(ids) },
                            onDeselectPhotos = { ids -> viewModel?.toggleSectionSelection(ids) },
                            onPhotoClick = { clickedItem, allList ->
                                if (isSelectionMode) {
                                    viewModel?.togglePhotoSelection(clickedItem.photo.id)
                                } else {
                                    viewerSourceList = allList
                                    selectedIndex = allList.indexOfFirst { it.photo.id == clickedItem.photo.id }.coerceAtLeast(0)
                                }
                            }
                        )
                    } else {
                        // Structured 3D Elevated Cards for Keepers, For Review, Yet to Review
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            state = listState,
                            contentPadding = PaddingValues(top = topPadding, bottom = 120.dp, start = 8.dp, end = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            if (isBestTakesActive && (keepers.isNotEmpty() || forReview.isNotEmpty() || notAnalyzed.isNotEmpty())) {
                                // Section 1: Keepers (Pure White Card)
                                if (keepers.isNotEmpty()) {
                                    item(key = "keepers_section") {
                                        val sectionIds = remember(keepers) { keepers.map { it.photo.id } }
                                        val allSelected = remember(selectedIds, sectionIds) {
                                            sectionIds.isNotEmpty() && sectionIds.all { selectedIds.contains(it) }
                                        }
                                        App3DCard(isEven = true) {
                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                SectionHeaderSmall(
                                                    title = "Keepers",
                                                    icon = Icons.Default.AutoAwesome,
                                                    action = {
                                                        if (isSelectionMode) {
                                                            IconButton(onClick = { viewModel?.toggleSectionSelection(sectionIds) }) {
                                                                Icon(
                                                                    imageVector = if (allSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                                                    contentDescription = "Select All",
                                                                    tint = if (allSelected) MaterialTheme.colorScheme.primary else Color(0xFF666670)
                                                                )
                                                            }
                                                        }
                                                    }
                                                )
                                                val chunkedKeepers = remember(keepers) { keepers.chunked(3) }
                                                chunkedKeepers.forEach { rowItems ->
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        rowItems.forEach { result ->
                                                            val globalIndex = keepers.indexOf(result)
                                                            Box(modifier = Modifier.weight(1f)) {
                                                                PhotoGridItem(
                                                                    photo = result.photo,
                                                                    score = result.score,
                                                                    rejectionReason = result.rejectionReason,
                                                                    isBestTake = result.isBestTake,
                                                                    isSelected = selectedIds.contains(result.photo.id),
                                                                    isSelectionMode = isSelectionMode,
                                                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)),
                                                                    onClick = {
                                                                        if (isSelectionMode) {
                                                                            viewModel?.togglePhotoSelection(result.photo.id)
                                                                        } else {
                                                                            viewerSourceList = keepers
                                                                            selectedIndex = globalIndex
                                                                        }
                                                                    },
                                                                    onLongClick = {
                                                                        viewModel?.togglePhotoSelection(result.photo.id)
                                                                    }
                                                                )
                                                            }
                                                        }
                                                        repeat(3 - rowItems.size) {
                                                            Spacer(modifier = Modifier.weight(1f))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Section 2: For Review (Soft Off-White Card)
                                if (forReview.isNotEmpty()) {
                                    item(key = "review_section") {
                                        val sectionIds = remember(forReview) { forReview.map { it.photo.id } }
                                        val allSelected = remember(selectedIds, sectionIds) {
                                            sectionIds.isNotEmpty() && sectionIds.all { selectedIds.contains(it) }
                                        }
                                        App3DCard(isEven = false) {
                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                SectionHeaderSmall(
                                                    title = "For Review",
                                                    icon = Icons.Default.BatchPrediction,
                                                    action = {
                                                        if (isSelectionMode) {
                                                            IconButton(onClick = { viewModel?.toggleSectionSelection(sectionIds) }) {
                                                                Icon(
                                                                    imageVector = if (allSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                                                    contentDescription = "Select All",
                                                                    tint = if (allSelected) MaterialTheme.colorScheme.primary else Color(0xFF666670)
                                                                )
                                                            }
                                                        }
                                                    }
                                                )
                                                val chunkedReview = remember(forReview) { forReview.chunked(3) }
                                                chunkedReview.forEach { rowItems ->
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        rowItems.forEach { result ->
                                                            val globalIndex = forReview.indexOf(result)
                                                            Box(modifier = Modifier.weight(1f)) {
                                                                PhotoGridItem(
                                                                    photo = result.photo,
                                                                    score = result.score,
                                                                    rejectionReason = result.rejectionReason,
                                                                    isBestTake = result.isBestTake,
                                                                    isSelected = selectedIds.contains(result.photo.id),
                                                                    isSelectionMode = isSelectionMode,
                                                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)),
                                                                    onClick = {
                                                                        if (isSelectionMode) {
                                                                            viewModel?.togglePhotoSelection(result.photo.id)
                                                                        } else {
                                                                            viewerSourceList = forReview
                                                                            selectedIndex = globalIndex
                                                                        }
                                                                    },
                                                                    onLongClick = {
                                                                        viewModel?.togglePhotoSelection(result.photo.id)
                                                                    }
                                                                )
                                                            }
                                                        }
                                                        repeat(3 - rowItems.size) {
                                                            Spacer(modifier = Modifier.weight(1f))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Section 3: Yet to Review (Pure White Card)
                                if (notAnalyzed.isNotEmpty()) {
                                    item(key = "not_analyzed_section") {
                                        val sectionIds = remember(notAnalyzed) { notAnalyzed.map { it.photo.id } }
                                        val unanalyzedPhotos = remember(notAnalyzed) { notAnalyzed.map { it.photo } }
                                        val allSelected = remember(selectedIds, sectionIds) {
                                            sectionIds.isNotEmpty() && sectionIds.all { selectedIds.contains(it) }
                                        }
                                        App3DCard(isEven = true) {
                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                SectionHeaderSmall(
                                                    title = "Yet to Review",
                                                    icon = Icons.Default.HelpOutline,
                                                    action = {
                                                        if (isSelectionMode) {
                                                            IconButton(onClick = { viewModel?.toggleSectionSelection(sectionIds) }) {
                                                                Icon(
                                                                    imageVector = if (allSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                                                    contentDescription = "Select All",
                                                                    tint = if (allSelected) MaterialTheme.colorScheme.primary else Color(0xFF666670)
                                                                )
                                                            }
                                                        } else {
                                                            Surface(
                                                                onClick = {
                                                                    viewModel?.filterBestTakes(context, unanalyzedPhotos)
                                                                },
                                                                shape = RoundedCornerShape(8.dp),
                                                                color = Color(0xFFE8F5E9),
                                                                border = BorderStroke(0.8.dp, Color(0xFF81C784))
                                                            ) {
                                                                Row(
                                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                                    verticalAlignment = Alignment.CenterVertically
                                                                ) {
                                                                    Icon(
                                                                        imageVector = Icons.Default.AutoAwesome,
                                                                        contentDescription = "Best Takes",
                                                                        tint = Color(0xFF2E7D32),
                                                                        modifier = Modifier.size(11.dp)
                                                                    )
                                                                    Spacer(Modifier.width(3.dp))
                                                                    Text(
                                                                        text = "Best Takes",
                                                                        color = Color(0xFF2E7D32),
                                                                        fontSize = 9.sp,
                                                                        fontWeight = FontWeight.Bold,
                                                                        letterSpacing = 0.3.sp
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                )
                                                val chunkedNotAnalyzed = remember(notAnalyzed) { notAnalyzed.chunked(3) }
                                                chunkedNotAnalyzed.forEach { rowItems ->
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        rowItems.forEach { result ->
                                                            val globalIndex = notAnalyzed.indexOf(result)
                                                            Box(modifier = Modifier.weight(1f)) {
                                                                PhotoGridItem(
                                                                    photo = result.photo,
                                                                    score = result.score,
                                                                    rejectionReason = result.rejectionReason,
                                                                    isBestTake = result.isBestTake,
                                                                    isSelected = selectedIds.contains(result.photo.id),
                                                                    isSelectionMode = isSelectionMode,
                                                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)),
                                                                    onClick = {
                                                                        if (isSelectionMode) {
                                                                            viewModel?.togglePhotoSelection(result.photo.id)
                                                                        } else {
                                                                            viewerSourceList = notAnalyzed
                                                                            selectedIndex = globalIndex
                                                                        }
                                                                    },
                                                                    onLongClick = {
                                                                        viewModel?.togglePhotoSelection(result.photo.id)
                                                                    }
                                                                )
                                                            }
                                                        }
                                                        repeat(3 - rowItems.size) {
                                                            Spacer(modifier = Modifier.weight(1f))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                item(key = "default_grid_card") {
                                    App3DCard(isEven = true) {
                                        val chunkedAll = remember(analysisResults) { analysisResults.chunked(3) }
                                        chunkedAll.forEach { rowItems ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                rowItems.forEach { result ->
                                                    val globalIndex = analysisResults.indexOf(result)
                                                    Box(modifier = Modifier.weight(1f)) {
                                                        PhotoGridItem(
                                                            photo = result.photo,
                                                            score = result.score,
                                                            rejectionReason = result.rejectionReason,
                                                            isBestTake = result.isBestTake,
                                                            isSelected = selectedIds.contains(result.photo.id),
                                                            isSelectionMode = isSelectionMode,
                                                            modifier = Modifier.clip(RoundedCornerShape(8.dp)),
                                                            onClick = {
                                                                if (isSelectionMode) {
                                                                    viewModel?.togglePhotoSelection(result.photo.id)
                                                                } else {
                                                                    viewerSourceList = analysisResults
                                                                    selectedIndex = globalIndex
                                                                }
                                                            },
                                                            onLongClick = {
                                                                viewModel?.togglePhotoSelection(result.photo.id)
                                                          }
                                                        )
                                                    }
                                                }
                                                repeat(3 - rowItems.size) {
                                                    Spacer(modifier = Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Floating Quick-Access Selection Toolbar (CurationViewer style)
            AnimatedVisibility(
                visible = isSelectionMode,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp)
                    .navigationBarsPadding()
            ) {
                val selectedPhotos = remember(selectedIds, activePhotos) {
                    activePhotos.filter { it.id in selectedIds }
                }

                Surface(
                    color = Color.Black.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(24.dp),
                    shadowElevation = 10.dp,
                    border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier
                            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                            .drawWithCache {
                                onDrawWithContent {
                                    drawContent()
                                    drawRect(
                                        color = Color.White.copy(alpha = 0.08f),
                                        blendMode = BlendMode.Overlay
                                    )
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Selected Count Badge
                        Text(
                            text = "${selectedIds.size} Selected",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(end = 4.dp)
                        )

                        // Share Button
                        IconButton(
                            onClick = {
                                navigator.share(context, selectedPhotos)
                            },
                            enabled = selectedIds.isNotEmpty()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Share",
                                tint = if (selectedIds.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.4f),
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Edit Button (if 1 item selected)
                        if (selectedIds.size == 1) {
                            IconButton(
                                onClick = {
                                    try {
                                        val photo = selectedPhotos.firstOrNull()
                                        if (photo != null) {
                                            val intent = navigator.getEditIntent(context, photo)
                                            editLauncher.launch(intent)
                                        }
                                    } catch (e: Exception) {
                                        e.printStackTrace()
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Edit",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        // Delete Button (Red error tint)
                        IconButton(
                            onClick = {
                                if (viewModel != null) {
                                    viewModel.deletePhotos(selectedIds.toList(), context)
                                } else {
                                    requestTrash(selectedPhotos.map { it.contentUri })
                                }
                            },
                            enabled = selectedIds.isNotEmpty()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete",
                                tint = if (selectedIds.isNotEmpty()) Color(0xFFFF5252) else Color.White.copy(alpha = 0.4f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // Full Screen Large Photo/Video Viewer
        if (selectedIndex >= 0) {
            CurationViewerScreen(
                results = viewerSourceList,
                allResults = if (analysisResults.isNotEmpty()) analysisResults else viewerSourceList,
                initialIndex = selectedIndex,
                onToggleAction = { id -> viewModel?.toggleBestTake(id) },
                onDismiss = { selectedIndex = -1 },
                onFavorite = { result -> viewModel?.toggleFavorite(context, listOf(result.photo), true) },
                onEditComplete = { viewModel?.refresh() },
                onDeleteRequested = { ids ->
                    if (viewModel != null) {
                        viewModel.deletePhotos(ids, context)
                    } else {
                        val uris = viewerSourceList.filter { it.photo.id in ids }.map { it.photo.contentUri }
                        requestTrash(uris)
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PhotoGridItem(
    photo: MediaPhoto,
    score: Float = -1f,
    rejectionReason: RejectionReason? = null,
    isBestTake: Boolean = false,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val imageRequest = remember(photo.contentUri, photo.dateModified) {
        ImageRequest.Builder(context)
            .data(photo.contentUri)
            .setParameter("modified", photo.dateModified)
            .crossfade(true)
            .build()
    }

    val label = remember(rejectionReason, isBestTake, score) {
        if (isBestTake || score == -1f || rejectionReason == null || rejectionReason == RejectionReason.NONE) null else when (rejectionReason) {
            RejectionReason.DUPLICATE -> "Similar"
            RejectionReason.BLURRY -> "Hazy"
            RejectionReason.EYES_CLOSED -> "Blinked"
            RejectionReason.BAD_EXPRESSION -> "Awkward"
            RejectionReason.POOR_LIGHTING -> "Darkish"
            RejectionReason.POOR_COMPOSITION -> "Framing"
            RejectionReason.LOW_QUALITY -> "Subpar"
            RejectionReason.MANUAL -> "Your choice"
            RejectionReason.UTILITY -> "Utility"
            RejectionReason.NO_SUBJECT -> "Unclear"
            RejectionReason.NONE -> null
        }
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        AsyncImage(
            model = imageRequest,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            error = ColorPainter(Color.DarkGray)
        )

        // Footer Info Bar (AI Score & Reason)
        if (score != -1f || label != null) {
            val isHigh = score >= 0.7f
            val softGreen = Color(0xFFA5D6A7)
            
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp),
                color = Color.Black.copy(alpha = 0.75f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
            ) {
                Row(
                    modifier = Modifier
                        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                        .drawWithCache {
                            onDrawWithContent {
                                drawContent()
                                drawRect(
                                    color = Color.White.copy(alpha = 0.12f),
                                    blendMode = BlendMode.Overlay
                                )
                            }
                        }
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (label != null) {
                        Text(
                            text = label.uppercase(java.util.Locale.getDefault()),
                            color = Color.White,
                            fontSize = 7.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        )
                        if (score != -1f) {
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                    }

                    if (score != -1f) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = if (isHigh) softGreen else Color.White.copy(alpha = 0.5f),
                                modifier = Modifier.size(8.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = "${(score * 100).toInt()}",
                                color = if (isHigh) softGreen else Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }
            }
        }

        // Best Take Badge (Top Left)
        if (isBestTake) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(20.dp)
                    .background(Color.Black.copy(alpha = 0.5f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
            }
        }

        if (isSelectionMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (isSelected) Color.White.copy(alpha = 0.2f) else Color.Transparent)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(24.dp)
                    .background(if (isSelected) Color.White else Color.Black.copy(alpha = 0.3f), CircleShape)
                    .border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(Icons.Default.Check, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                }
            }
        } else if (photo.isVideo) {
            Icon(
                imageVector = Icons.Default.PlayCircle,
                contentDescription = "Video",
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(24.dp),
                tint = Color.White.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
fun SectionHeaderSmall(
    title: String,
    icon: ImageVector,
    action: @Composable () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Color(0xFF111115), modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            text = title,
            color = Color(0xFF111115),
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.3).sp,
            modifier = Modifier.weight(1f)
        )
        action()
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000)
@Composable
fun TimelineDetailScreenPreview() {
    val mockPhotos = PreviewStockPhotos.getPhotos(9)
    val mockGroup = TimelineGroup(
        title = "Recent Memories",
        photos = mockPhotos
    )

    MemoryCuratorTheme {
        TimelineDetailScreen(
            group = mockGroup,
            onBack = {},
            onBestTakesClick = {},
            repository = null
        )
    }
}

@Preview
@Composable
fun PhotoGridItemPreview() {
    MemoryCuratorTheme {
        PhotoGridItem(
            photo = MediaPhoto(1, Uri.EMPTY, System.currentTimeMillis(), System.currentTimeMillis()),
            onClick = {},
            isSelected = false,
            isSelectionMode = false
        )
    }
}
