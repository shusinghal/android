package com.memorycurator.app.ui.screens

import android.net.Uri
import android.content.Intent
import android.content.ClipData
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.filled.Delete
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.memorycurator.app.core.ai.CuratedResult
import com.memorycurator.app.core.ai.RejectionReason
import com.memorycurator.app.ui.components.VideoPlayer
import com.memorycurator.app.ui.navigation.LocalMediaNavigator
import com.memorycurator.app.ui.preview.PreviewStockPhotos
import com.memorycurator.app.ui.theme.MemoryCuratorTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.absoluteValue

/**
 * Optimized state holder managing swipe actions with job cancellation
 * to prevent coroutine flooding during rapid gestures.
 */
@Stable
class CurationSwipeState(
    val density: Density,
    val coroutineScope: CoroutineScope,
    val haptic: HapticFeedback,
    val onConfirmAction: () -> Unit,
    val onDismiss: () -> Unit
) {
    val verticalOffset = Animatable(0f)
    var isLifted by mutableStateOf(false)
        private set
    var isDragging by mutableStateOf(false)
        private set

    val liftThreshold = with(density) { -50.dp.toPx() }
    val liftAnchor = with(density) { -100.dp.toPx() }
    val confirmThreshold = with(density) { -150.dp.toPx() }
    val cancelThreshold = with(density) { -30.dp.toPx() }
    val dismissThreshold = with(density) { 150.dp.toPx() }

    private var dragJob: Job? = null

    fun onDrag(delta: Float) {
        val target = verticalOffset.value + delta
        if (target < 0 || (target >= 0 && !isLifted)) {
            dragJob?.cancel()
            dragJob = coroutineScope.launch {
                verticalOffset.snapTo(target)
            }
        }
    }

    fun onDragStarted() {
        isDragging = true
    }

    fun onDragStopped(velocity: Float) {
        isDragging = false
        coroutineScope.launch {
            val currentVal = verticalOffset.value
            if (currentVal < liftThreshold) {
                if (!isLifted) {
                    isLifted = true
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    verticalOffset.animateTo(liftAnchor, spring(stiffness = Spring.StiffnessMediumLow))
                } else if (currentVal < confirmThreshold || velocity < -500f) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    isLifted = false
                    // Call confirmation immediately so the UI state (colors/text) 
                    // updates while the card is still animating back to center.
                    onConfirmAction()
                    verticalOffset.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                } else {
                    verticalOffset.animateTo(liftAnchor, spring(stiffness = Spring.StiffnessMediumLow))
                }
            } else if (isLifted && (currentVal > cancelThreshold || velocity > 500f)) {
                isLifted = false
                verticalOffset.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
            } else if (!isLifted && currentVal > dismissThreshold) {
                onDismiss()
            } else {
                verticalOffset.animateTo(if (isLifted) liftAnchor else 0f, spring(stiffness = Spring.StiffnessMediumLow))
            }
        }
    }

    fun reset() {
        dragJob?.cancel()
        coroutineScope.launch {
            verticalOffset.snapTo(0f)
            isLifted = false
            isDragging = false
        }
    }
}

/**
 * Idiomatic factory for CurationSwipeState.
 */
@Composable
fun rememberCurationSwipeState(
    key: Any?,
    onConfirmAction: () -> Unit,
    onDismiss: () -> Unit,
    density: Density = LocalDensity.current,
    coroutineScope: CoroutineScope = rememberCoroutineScope(),
    haptic: HapticFeedback = LocalHapticFeedback.current
): CurationSwipeState {
    return remember(key) {
        CurationSwipeState(
            density = density,
            coroutineScope = coroutineScope,
            haptic = haptic,
            onConfirmAction = onConfirmAction,
            onDismiss = onDismiss
        )
    }
}

@Composable
fun CurationViewerScreen(
    results: List<CuratedResult>,
    allResults: List<CuratedResult>,
    initialIndex: Int,
    onToggleAction: (Long) -> Unit,
    onDismiss: () -> Unit,
    onFavorite: (CuratedResult) -> Unit = {},
    onEditComplete: () -> Unit = {},
    onDeleteRequested: ((List<Long>) -> Unit)? = null
) {
    if (results.isEmpty()) return

    val density = LocalDensity.current

    val mainPagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, (results.size - 1).coerceAtLeast(0)),
        pageCount = { results.size }
    )

    val currentMainItem = results.getOrNull(mainPagerState.currentPage)
    var focusedClusterPhoto by remember { mutableStateOf<CuratedResult?>(null) }
    var isZoomed by remember { mutableStateOf(false) }
    var showSemanticDetails by remember { mutableStateOf(false) }

    val activeItem = focusedClusterPhoto ?: currentMainItem
    val actualIsBestTake = activeItem?.isBestTake ?: false
    val navigator = LocalMediaNavigator.current
    val context = LocalContext.current

    val editLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { _ ->
        onEditComplete()
    }



    // Fixing closure captures for toggling
    val currentOnConfirm by rememberUpdatedState(onToggleAction)
    val currentActiveItem by rememberUpdatedState(activeItem)

    val swipeState = rememberCurationSwipeState(
        key = activeItem?.photo?.id,
        onConfirmAction = {
            currentActiveItem?.let { currentOnConfirm(it.photo.id) }
        },
        onDismiss = {
            if (focusedClusterPhoto != null) {
                focusedClusterPhoto = null
            } else {
                onDismiss()
            }
        }
    )

    // UI-stable state that only updates when card is not in motion
    var displayIsBestTake by remember(activeItem?.photo?.id) { mutableStateOf(actualIsBestTake) }
    
    // Optimized motion observer: Updates display state only when card is idle
    LaunchedEffect(swipeState, actualIsBestTake) {
        snapshotFlow { 
            swipeState.verticalOffset.value.absoluteValue < 0.5f && !swipeState.isDragging 
        }
        .distinctUntilChanged()
        .filter { isIdle -> isIdle }
        .collectLatest { 
            displayIsBestTake = actualIsBestTake 
        }
    }

    // Optimized O(1) cluster lookup
    val clusterMap = remember(allResults) {
        allResults.groupBy { it.clusterId }
    }

    val clusterMembers = remember(currentMainItem?.clusterId, clusterMap) {
        currentMainItem?.clusterId?.let { clusterMap[it] } ?: emptyList()
    }

    val reviewReasonLabel = remember(activeItem) {
        if (activeItem?.isBestTake == true) null else when (activeItem?.rejectionReason) {
            RejectionReason.DUPLICATE -> "Similar"
            RejectionReason.BLURRY -> "Hazy"
            RejectionReason.EYES_CLOSED -> "Blinked"
            RejectionReason.BAD_EXPRESSION -> "Awkward"
            RejectionReason.POOR_LIGHTING -> "Darkish"
            RejectionReason.POOR_COMPOSITION -> "Framing"
            RejectionReason.LOW_QUALITY -> "Subpar"
            RejectionReason.MANUAL -> "Your choice"
            else -> "Subpar"
        }
    }

    LaunchedEffect(mainPagerState.currentPage) {
        swipeState.reset()
        focusedClusterPhoto = null
        isZoomed = false
        showSemanticDetails = false
    }

    LaunchedEffect(activeItem?.photo?.id) {
        showSemanticDetails = false
    }

    BackHandler {
        when {            showSemanticDetails -> showSemanticDetails = false
            isZoomed -> isZoomed = false
            focusedClusterPhoto != null -> focusedClusterPhoto = null
            swipeState.isLifted -> swipeState.reset()
            else -> onDismiss()
        }
    }

    val actionColor = if (displayIsBestTake) Color(0xFFEF5350) else Color(0xFF4CAF50)
    val dragDistancePx = with(density) { 300.dp.toPx() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .drawBehind {
                    // Optimized Glow: Defer state read to Draw Phase to skip recomposition
                    val offset = swipeState.verticalOffset.value
                    if (offset < 0) {
                        val alpha = (offset.absoluteValue / dragDistancePx).coerceIn(0f, 0.6f)
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.Transparent, actionColor.copy(alpha = alpha)),
                                startY = 200.dp.toPx()
                            )
                        )
                    }
                }
        ) {
            // LAYER 2: Background Information (Revealed when card is lifted)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        // Dampened alpha multiplier (2f instead of 5f) to prevent flickering during small wobbles
                        val horizontalOffset = mainPagerState.currentPageOffsetFraction.absoluteValue
                        alpha = (1f - (horizontalOffset * 2f)).coerceIn(0f, 1f)
                    }
                    .navigationBarsPadding()
            ) {
                val isActive by remember(swipeState) {
                    derivedStateOf {
                        swipeState.verticalOffset.value < -20f || swipeState.isLifted
                    }
                }

                // Confirmation Hint: Moved 50dp higher (140dp + 50dp = 190dp from bottom)
                if (isActive) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = 190.dp),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        val isManual = (activeItem?.score ?: 0f) == -1f
                        val confirmText = if (displayIsBestTake) "SWIPE UP AGAIN TO REMOVE" else if (isManual) "SWIPE UP AGAIN TO KEEP" else "SWIPE UP AGAIN TO INCLUDE"
                        Text(
                            text = confirmText,
                            color = actionColor.copy(alpha = 0.9f),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }

            // LAYER 3: 3D Cover Flow Horizontal Pager
            HorizontalPager(
                state = mainPagerState,
                key = { page -> results.getOrNull(page)?.photo?.id ?: page },
                modifier = Modifier.fillMaxSize(),
                // Improvement: Strictly lock horizontal scrolling if a vertical lift has started
                userScrollEnabled = focusedClusterPhoto == null && !swipeState.isLifted && !swipeState.isDragging && !isZoomed && swipeState.verticalOffset.value == 0f,
                pageSpacing = (-8).dp,
                beyondViewportPageCount = 0,
                contentPadding = PaddingValues(horizontal = 16.dp)
            ) { page ->
                val result = results.getOrNull(page) ?: return@HorizontalPager
                val isCurrentPage = page == mainPagerState.currentPage

                val pageOffset = ((mainPagerState.currentPage - page) + mainPagerState.currentPageOffsetFraction)
                val pageOffsetAbs = pageOffset.absoluteValue

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val rotationTarget = pageOffset * -28f
                            rotationY = rotationTarget.coerceIn(-45f, 45f)

                            val scale = 1f - (pageOffsetAbs * 0.15f).coerceIn(0f, 0.35f)
                            scaleX = scale
                            scaleY = scale

                            alpha = 1f - (pageOffsetAbs * 0.45f).coerceIn(0f, 0.75f)
                            translationX = pageOffset * -with(density) { 6.dp.toPx() }
                            translationY = (pageOffsetAbs * 40f) + if (isCurrentPage && focusedClusterPhoto == null) swipeState.verticalOffset.value else 0f
                            cameraDistance = 12 * density.density

                            shadowElevation = if (isCurrentPage) 16f else 4f
                            shape = RoundedCornerShape(16.dp)
                            clip = true
                        }
                        .zIndex(if (isCurrentPage) 1f else 0f)
                        .semantics {
                            // Accessibility support
                            customActions = listOf(
                                CustomAccessibilityAction(
                                    label = if (displayIsBestTake) "Remove from Best Takes" else "Add to Best Takes",
                                    action = {
                                        activeItem?.let { currentOnConfirm(it.photo.id) }
                                        true
                                    }
                                )
                            )
                        }
                        .draggable(
                            orientation = Orientation.Vertical,
                            enabled = isCurrentPage && focusedClusterPhoto == null && !isZoomed,
                            onDragStarted = { swipeState.onDragStarted() },
                            state = rememberDraggableState { delta -> swipeState.onDrag(delta) },
                            onDragStopped = { velocity -> swipeState.onDragStopped(velocity) }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .wrapContentHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        // Image/Video Area
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .wrapContentHeight()
                                .weight(1f, fill = false),
                            contentAlignment = Alignment.Center
                        ) {
                            if (result.photo.isVideo) {
                                VideoPlayer(
                                    videoUri = result.photo.contentUri,
                                    modifier = Modifier.wrapContentSize(),
                                    active = isCurrentPage && focusedClusterPhoto == null
                                )
                            } else {
                                ZoomableMediaView(
                                    uri = result.photo.contentUri,
                                    dateModified = result.photo.dateModified,
                                    isCurrentPage = isCurrentPage,
                                    modifier = Modifier.wrapContentSize(),
                                    onZoomStateChanged = { zoomed -> isZoomed = zoomed }
                                )
                            }
                        }

                        // NEW FRAME: sit exactly below the pixels of image
                        if (!isZoomed) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp, horizontal = 24.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // LEFT: Comment / Best Take
                                val label = if (result.isBestTake) "BEST TAKE" else when (result.rejectionReason) {
                                    RejectionReason.DUPLICATE -> "Similar"
                                    RejectionReason.BLURRY -> "Hazy"
                                    RejectionReason.EYES_CLOSED -> "Blinked"
                                    RejectionReason.BAD_EXPRESSION -> "Awkward"
                                    RejectionReason.POOR_LIGHTING -> "Darkish"
                                    RejectionReason.POOR_COMPOSITION -> "Framing"
                                    RejectionReason.LOW_QUALITY -> "Subpar"
                                    RejectionReason.MANUAL -> "Choice"
                                    else -> "Review"
                                }
                                Text(
                                    text = label,
                                    color = if (result.isBestTake) Color(0xFFA5D6A7) else Color.White.copy(alpha = 0.5f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )

                                // CENTER: Swipe Guidance
                                val isManual = (result.score == -1f)
                                val hintText = if (result.isBestTake) "Swipe up to remove" else if (isManual) "Swipe up to keep" else "Swipe up to include"
                                Text(
                                    text = hintText,
                                    color = Color.White.copy(alpha = 0.35f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(2.2f)
                                )

                                // RIGHT: AI Score
                                if (result.score != -1f) {
                                    Text(
                                        text = "${(result.score * 100).toInt()}",
                                        color = Color.White.copy(alpha = 0.5f),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.weight(0.8f)
                                    )
                                } else {
                                    Spacer(modifier = Modifier.weight(0.8f))
                                }
                            }
                        }
                    }
                }
            }

            // LAYER 4: Focused Cluster Detail Overlay
            AnimatedVisibility(
                visible = focusedClusterPhoto != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                focusedClusterPhoto?.let { clusterItem ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationY = swipeState.verticalOffset.value
                                if (swipeState.verticalOffset.value < 0) {
                                    val progress = (swipeState.verticalOffset.value.absoluteValue / swipeState.liftAnchor.absoluteValue).coerceIn(0f, 1f)
                                    val scale = 1f - (progress * 0.08f)
                                    scaleX = scale
                                    scaleY = scale
                                }
                            }
                            .draggable(
                                orientation = Orientation.Vertical,
                                enabled = !isZoomed,
                                onDragStarted = { swipeState.onDragStarted() },
                                state = rememberDraggableState { delta -> swipeState.onDrag(delta) },
                                onDragStopped = { velocity -> swipeState.onDragStopped(velocity) }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .wrapContentHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .wrapContentHeight()
                                    .weight(1f, fill = false), 
                                contentAlignment = Alignment.Center
                            ) {
                                if (clusterItem.photo.isVideo) {
                                    VideoPlayer(
                                        videoUri = clusterItem.photo.contentUri,
                                        modifier = Modifier.wrapContentSize(),
                                        active = true
                                    )
                                } else {
                                    ZoomableMediaView(
                                        uri = clusterItem.photo.contentUri,
                                        dateModified = clusterItem.photo.dateModified,
                                        isCurrentPage = true,
                                        modifier = Modifier.wrapContentSize(),
                                        onZoomStateChanged = { zoomed -> isZoomed = zoomed }
                                    )
                                }
                            }
                            
                            if (!isZoomed) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp, horizontal = 24.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val label = if (clusterItem.isBestTake) "BEST TAKE" else clusterItem.rejectionReason.name
                                    Text(
                                        text = label,
                                        color = if (clusterItem.isBestTake) Color(0xFFA5D6A7) else Color.White.copy(alpha = 0.5f),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    val hintText = if (clusterItem.isBestTake) "Swipe up to remove" else "Swipe up to include"
                                    Text(
                                        text = hintText,
                                        color = Color.White.copy(alpha = 0.35f),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.weight(2.2f)
                                    )

                                    if (clusterItem.score != -1f) {
                                        Text(
                                            text = "${(clusterItem.score * 100).toInt()}",
                                            color = Color.White.copy(alpha = 0.5f),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Black,
                                            textAlign = TextAlign.End,
                                            modifier = Modifier.weight(0.8f)
                                        )
                                    } else {
                                        Spacer(modifier = Modifier.weight(0.8f))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // LAYER 5: Bottom Cluster Thumbnails Strip (Positioned ABOVE action bar)
            if (clusterMembers.size > 1 && !swipeState.isLifted && !isZoomed && !showSemanticDetails) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(bottom = 68.dp)
                ) {
                    val context = LocalContext.current
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(
                            items = clusterMembers,
                            key = { it.photo.id }
                        ) { member ->
                            val isSelected = member.photo.id == (activeItem?.photo?.id)
                            val request = remember(member.photo.contentUri, member.photo.dateModified) {
                                ImageRequest.Builder(context)
                                    .data(member.photo.contentUri)
                                    .setParameter("modified", member.photo.dateModified)
                                    .crossfade(true)
                                    .build()
                            }

                            Box(
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(
                                        width = if (isSelected) 2.dp else 0.dp,
                                        color = if (isSelected) Color.White else Color.Transparent,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable {
                                        focusedClusterPhoto = member
                                        swipeState.reset()
                                    }
                            ) {
                                AsyncImage(
                                    model = request,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                    error = ColorPainter(Color.DarkGray)
                                )
                                if (member.isBestTake) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(3.dp)
                                            .size(8.dp)
                                            .background(Color.White, CircleShape)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // LAYER 6: Header Bar
            if (!swipeState.isLifted && !isZoomed) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = Color.White
                        )
                    }

                    Text(
                        text = "${mainPagerState.currentPage + 1} / ${results.size}",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )

                    var showMenu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Options",
                                tint = Color.White
                            )
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                            modifier = Modifier.background(Color(0xFF2C2C2E))
                        ) {
                            DropdownMenuItem(
                                text = { Text("Share", color = Color.White) },
                                leadingIcon = { Icon(Icons.Default.Share, null, tint = Color.White) },
                                onClick = {
                                    showMenu = false
                                    activeItem?.let { navigator.share(context, listOf(it.photo)) }
                                }
                            )
                            if (activeItem?.photo?.isVideo == false) {
                                DropdownMenuItem(
                                    text = { Text("Edit", color = Color.White) },
                                    leadingIcon = { Icon(Icons.Default.Edit, null, tint = Color.White) },
                                    onClick = {
                                        showMenu = false
                                        try {
                                            activeItem?.let { 
                                                val intent = navigator.getEditIntent(context, it.photo)
                                                editLauncher.launch(intent)
                                            }
                                        } catch (e: Exception) {
                                            android.util.Log.e("CurationViewerScreen", "Failed to open editor", e)
                                            Toast.makeText(context, "Could not open editor", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Set as Wallpaper", color = Color.White) },
                                leadingIcon = { Icon(Icons.Default.Wallpaper, null, tint = Color.White) },
                                onClick = {
                                    showMenu = false
                                    activeItem?.let { navigator.setAsWallpaper(context, it.photo) }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Print", color = Color.White) },
                                leadingIcon = { Icon(Icons.Default.Print, null, tint = Color.White) },
                                onClick = {
                                    showMenu = false
                                    activeItem?.let { navigator.print(context, it.photo) }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Details", color = Color.White) },
                                leadingIcon = { Icon(Icons.Default.Info, null, tint = Color.White) },
                                onClick = {
                                    showMenu = false
                                    showSemanticDetails = true
                                }
                            )
                            HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                            DropdownMenuItem(
                                text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                onClick = {
                                    showMenu = false
                                    activeItem?.let { item -> onDeleteRequested?.invoke(listOf(item.photo.id)) }
                                }
                            )
                        }
                    }
                }
            }

            // Semantic assessment review remains on the enlarged-photo page.
            if (showSemanticDetails && !swipeState.isLifted && !isZoomed) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    activeItem?.let { item ->
                        SemanticDetailsPanel(
                            result = item,
                            onClose = { showSemanticDetails = false },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .navigationBarsPadding()
                        )
                    }
                }
            }

            // LAYER 7: Compact Lower Bottom Action Bar (Favorite, Share, Edit, Delete)
            if (!swipeState.isLifted && !isZoomed && !showSemanticDetails) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp)
                        .navigationBarsPadding(),
                    color = Color.Black.copy(alpha = 0.70f),
                    shape = RoundedCornerShape(20.dp),
                    border = androidx.compose.foundation.BorderStroke(0.5.dp, Color.White.copy(alpha = 0.20f))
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
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 1. Share
                        IconButton(
                            onClick = { activeItem?.let { navigator.share(context, listOf(it.photo)) } },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Share",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // 3. Edit (if photo)
                        if (activeItem?.photo?.isVideo == false) {
                            IconButton(
                                onClick = {
                                    try {
                                        activeItem?.let {
                                            val intent = navigator.getEditIntent(context, it.photo)
                                            editLauncher.launch(intent)
                                        }
                                    } catch (e: Exception) {
                                        android.util.Log.e("CurationViewerScreen", "Failed to open editor", e)
                                        Toast.makeText(context, "Could not open editor", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Edit",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        // 4. Delete
                        IconButton(
                            onClick = {
                                activeItem?.let { item ->
                                    onDeleteRequested?.invoke(listOf(item.photo.id))
                                }
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // LAYER 7: Floating Badges (Always on Top) - REMOVED TO PREVENT COLLISION
            // Score and Reason moved to Header (Layer 6)
        }
    }
}

@Composable
private fun SemanticDetailsPanel(
    result: CuratedResult,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semanticJson = remember(result.semanticContextJson) {
        result.semanticContextJson?.let { raw ->
            runCatching { JSONObject(raw) }.getOrNull()
        }
    }
    val paragraph = result.aiDescription.ifBlank {
        semanticJson?.optString("paragraph", "").orEmpty()
    }

    Surface(
        modifier = modifier.heightIn(max = 340.dp),
        color = Color(0xF21D1D1F),
        shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
        tonalElevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Photo details",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close details", tint = Color.White)
                }
            }

            if (paragraph.isNotBlank()) {
                Text(
                    text = paragraph,
                    color = Color.White,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            } else {
                Text(
                    text = "No saved semantic assessment. Run Deep Analysis to generate subject, composition, and context details.",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            }

            if (semanticJson == null) {
                Text(
                    text = "Structured semantic fields are not available for this photo. Enable Deep Analysis and analyze it again to generate them.",
                    color = Color.White.copy(alpha = 0.62f),
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }

            if (semanticJson != null) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
                SemanticDetailRow("Primary subject", semanticJson.optString("primary_subject"))
                SemanticDetailRow("Category", semanticJson.optString("subject_category"))
                SemanticDetailRow("Specific type", semanticJson.optString("subject_type"))
                SemanticDetailRow("Subject confidence", semanticJson.optDouble("subject_confidence", 0.0).let { "${(it * 100).toInt()}%" })
                SemanticDetailRow("Composition", semanticJson.optString("composition"))
                SemanticDetailRow("Framing", semanticJson.optString("framing"))
                SemanticDetailRow("Subject count", semanticJson.optInt("subject_count", 0).takeIf { it > 0 }?.toString().orEmpty())
                SemanticDetailRow("Position", semanticJson.optString("subject_position"))
                SemanticDetailRow("Environment", semanticJson.optString("environment"))
                SemanticDetailRow("Activity", semanticJson.optString("activity"))
                SemanticDetailRow("Moment", semanticJson.optString("moment"))
                SemanticDetailRow("Intentional moment", if (semanticJson.optBoolean("intentional_moment", false)) "Yes" else "No")
                SemanticDetailRow("Intentional closed eyes", if (semanticJson.optBoolean("intentional_closed_eyes", false)) "Yes" else "No")
                SemanticDetailRow("Assessment confidence", semanticJson.optDouble("confidence", 0.0).let { "${(it * 100).toInt()}%" })
            }
        }
    }
}

@Composable
private fun SemanticDetailRow(label: String, rawValue: String) {
    val value = rawValue.takeIf {
        it.isNotBlank() && !it.equals("unknown", ignoreCase = true) && it != "null"
    } ?: return
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.62f),
            fontSize = 12.sp,
            modifier = Modifier.weight(0.9f)
        )
        Text(
            text = value.replace('_', ' '),
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.1f)
        )
    }
}

/**
 * Unified high-performance zoomable media view.
 */
@Composable
fun ZoomableMediaView(
    uri: Uri,
    dateModified: Long,
    isCurrentPage: Boolean,
    modifier: Modifier = Modifier,
    onZoomStateChanged: (isZoomed: Boolean) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val scaleAnim = remember { Animatable(1f) }
    val offsetXAnim = remember { Animatable(0f) }
    val offsetYAnim = remember { Animatable(0f) }

    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage && scaleAnim.value != 1f) {
            scaleAnim.snapTo(1f)
            offsetXAnim.snapTo(0f)
            offsetYAnim.snapTo(0f)
            onZoomStateChanged(false)
        }
    }

    val request = remember(uri, dateModified) {
        ImageRequest.Builder(context)
            .data(uri)
            .setParameter("modified", dateModified)
            .crossfade(true)
            .build()
    }

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { tapCenter ->
                        coroutineScope.launch {
                            if (scaleAnim.value > 1.05f) {
                                launch { scaleAnim.animateTo(1f, spring(stiffness = Spring.StiffnessMediumLow)) }
                                launch { offsetXAnim.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                                launch { offsetYAnim.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                                onZoomStateChanged(false)
                            } else {
                                val targetScale = 3f
                                val width = size.width.toFloat()
                                val height = size.height.toFloat()
                                val maxOffsetX = (width * (targetScale - 1f)) / 2f
                                val maxOffsetY = (height * (targetScale - 1f)) / 2f
                                val targetX = ((width / 2f - tapCenter.x) * (targetScale - 1f)).coerceIn(-maxOffsetX, maxOffsetX)
                                val targetY = ((height / 2f - tapCenter.y) * (targetScale - 1f)).coerceIn(-maxOffsetY, maxOffsetY)
                                launch { scaleAnim.animateTo(targetScale, spring(stiffness = Spring.StiffnessMediumLow)) }
                                launch { offsetXAnim.animateTo(targetX, spring(stiffness = Spring.StiffnessMediumLow)) }
                                launch { offsetYAnim.animateTo(targetY, spring(stiffness = Spring.StiffnessMediumLow)) }
                                onZoomStateChanged(true)
                            }
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pointerCount = event.changes.size
                        val currentScale = scaleAnim.value

                        if (currentScale > 1.05f) {
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            if (zoom != 1f || pan != Offset.Zero) {
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                                coroutineScope.launch {
                                    val newScale = (currentScale * zoom).coerceIn(1f, 5f)
                                    scaleAnim.snapTo(newScale)
                                    val width = size.width.toFloat()
                                    val height = size.height.toFloat()
                                    val maxOffsetX = (width * (newScale - 1f)) / 2f
                                    val maxOffsetY = (height * (newScale - 1f)) / 2f
                                    offsetXAnim.snapTo((offsetXAnim.value + pan.x).coerceIn(-maxOffsetX, maxOffsetX))
                                    offsetYAnim.snapTo((offsetYAnim.value + pan.y).coerceIn(-maxOffsetY, maxOffsetY))
                                    if (newScale <= 1.05f) onZoomStateChanged(false)
                                }
                            }
                        } else if (pointerCount >= 2) {
                            val zoom = event.calculateZoom()
                            if (zoom != 1f) {
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                                coroutineScope.launch {
                                    val newScale = (currentScale * zoom).coerceIn(1f, 5f)
                                    scaleAnim.snapTo(newScale)
                                    if (newScale > 1.05f) onZoomStateChanged(true)
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    if (scaleAnim.value < 1.05f && scaleAnim.value != 1f) {
                        coroutineScope.launch {
                            launch { scaleAnim.animateTo(1f, spring(stiffness = Spring.StiffnessMediumLow)) }
                            launch { offsetXAnim.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                            launch { offsetYAnim.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                            onZoomStateChanged(false)
                        }
                    }
                }
            }
    ) {
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight() // Key: Hug the pixels
                .graphicsLayer {
                    scaleX = scaleAnim.value
                    scaleY = scaleAnim.value
                    translationX = offsetXAnim.value
                    translationY = offsetYAnim.value
                }
        )
    }
}

@Preview
@Composable
fun CurationViewerScreenPreview() {
    val mockPhotos = PreviewStockPhotos.getPhotos(5)
    val mockResults = mockPhotos.mapIndexed { index, photo ->
        CuratedResult(
            photo = photo,
            score = 0.8f + (index * 0.05f),
            isBestTake = index % 2 == 0,
            clusterId = if (index < 3) "cluster_1" else null
        )
    }

    MemoryCuratorTheme {
        CurationViewerScreen(
            results = mockResults,
            allResults = mockResults,
            initialIndex = 0,
            onToggleAction = {},
            onDismiss = {}
        )
    }
}