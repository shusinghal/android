package com.memorycurator.app.feature.timeline.ui.components
import androidx.compose.material3.TextButton
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.memorycurator.app.core.ai.CuratedResult
import com.memorycurator.app.data.media.MediaPhoto
import com.memorycurator.app.ui.components.App3DCard

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TimelineClusterView(
    results: List<CuratedResult>,
    photos: List<MediaPhoto>,
    onPhotoClick: (CuratedResult, List<CuratedResult>) -> Unit,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    topPadding: Dp = 220.dp,
    isSelectionMode: Boolean = false,
    selectedIds: Set<Long> = emptySet(),
    onPhotoSelectionToggle: (Long) -> Unit = {},
    onSelectPhotos: (List<Long>) -> Unit = {},
    onDeselectPhotos: (List<Long>) -> Unit = {}
) {
    val analyzedResults = remember(results) {
        results.filter { it.score != -1f }
    }

    val clusters = remember(results, analyzedResults) {
        val groupedMap = mutableMapOf<String, MutableList<CuratedResult>>()

        analyzedResults.forEach { result ->
            val key = result.clusterId ?: "cluster_${result.photo.dateTaken / (10 * 60 * 1000)}"
            groupedMap.getOrPut(key) { mutableListOf() }.add(result)
        }

        groupedMap.values.mapIndexed { idx, list ->
            val sortedCluster = list.sortedWith(
                compareByDescending<CuratedResult> { it.isBestTake }
                    .thenByDescending { it.score }
            )
            val bestTake = sortedCluster.first()
            val reviewList = sortedCluster.drop(1)
            ClusterGroup(
                id = idx + 1,
                bestTake = bestTake,
                reviewPhotos = reviewList,
                allClusterPhotos = sortedCluster
            )
        }
    }

    val allPhotoIds = remember(clusters) {
        clusters.flatMap { it.allClusterPhotos }.map { it.photo.id }.distinct()
    }
    val allRejectIds = remember(clusters) {
        clusters.flatMap { cluster ->
            cluster.allClusterPhotos
                .filter { !it.isBestTake && it.photo.id != cluster.bestTake.photo.id }
                .map { it.photo.id }
        }.distinct()
    }
    var showGlobalMenu by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = state,
        contentPadding = PaddingValues(top = topPadding, bottom = 120.dp, start = 8.dp, end = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "selection_actions_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isSelectionMode || selectedIds.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${selectedIds.size} selected",
                            color = Color(0xFF28313B),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        TextButton(
                            onClick = { onSelectPhotos(allPhotoIds) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("Select all", fontSize = 12.sp)
                        }
                        TextButton(
                            onClick = { onDeselectPhotos(allPhotoIds) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("Cancel", fontSize = 12.sp, color = Color(0xFFB3261E))
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }

                Box {
                    IconButton(
                        onClick = { showGlobalMenu = true },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Selection actions for all moments",
                            tint = Color(0xFF39434E)
                        )
                    }
                    DropdownMenu(
                        expanded = showGlobalMenu,
                        onDismissRequest = { showGlobalMenu = false },
                        modifier = Modifier.background(Color.White)
                    ) {
                        DropdownMenuItem(
                            text = { Text("Select all photos", color = Color(0xFF111115)) },
                            onClick = {
                                showGlobalMenu = false
                                onSelectPhotos(allPhotoIds)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Select rejects across all moments", color = Color(0xFF111115)) },
                            enabled = allRejectIds.isNotEmpty(),
                            onClick = {
                                showGlobalMenu = false
                                onSelectPhotos(allRejectIds)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Clear selection", color = Color(0xFF111115)) },
                            enabled = selectedIds.isNotEmpty(),
                            onClick = {
                                showGlobalMenu = false
                                onDeselectPhotos(allPhotoIds)
                            }
                        )
                    }
                }
            }
        }

        itemsIndexed(clusters, key = { _, cluster -> cluster.id }) { index, cluster ->
            ClusterGlassCard(
                cluster = cluster,
                isEven = index % 2 == 0,
                isSelectionMode = isSelectionMode,
                selectedIds = selectedIds,
                onPhotoSelectionToggle = onPhotoSelectionToggle,
                onSelectPhotos = onSelectPhotos,
                onDeselectPhotos = onDeselectPhotos,
                onPhotoClick = { clickedItem ->
                    onPhotoClick(clickedItem, analyzedResults)
                }
            )
        }
    }
}

private data class ClusterGroup(
    val id: Int,
    val bestTake: CuratedResult,
    val reviewPhotos: List<CuratedResult>,
    val allClusterPhotos: List<CuratedResult>
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ClusterGlassCard(
    cluster: ClusterGroup,
    isEven: Boolean = true,
    isSelectionMode: Boolean,
    selectedIds: Set<Long>,
    onPhotoSelectionToggle: (Long) -> Unit,
    onSelectPhotos: (List<Long>) -> Unit,
    onDeselectPhotos: (List<Long>) -> Unit,
    onPhotoClick: (CuratedResult) -> Unit
) {
    // Strictly enforce !isBestTake and exclude bestTake ID to prevent skipping wrong items
    val allRejects = remember(cluster) {
        cluster.allClusterPhotos
            .filter { !it.isBestTake && it.photo.id != cluster.bestTake.photo.id }
            .map { it.photo.id }
    }
    val allRejectsSelected = remember(selectedIds, allRejects) {
        allRejects.isNotEmpty() && allRejects.all { selectedIds.contains(it) }
    }
    val someRejectsSelected = remember(selectedIds, allRejects) {
        allRejects.any { selectedIds.contains(it) } && !allRejectsSelected
    }

    val pillText = when {
        allRejectsSelected -> "Deselect rejects"
        someRejectsSelected -> "Select remaining"
        else -> "Select rejects"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = {},
                onLongClick = { showContextMenu = true }
            )
    ) {
        App3DCard(isEven = isEven) {
<<<<<<< HEAD
<<<<<<< HEAD
            Column {
                // Reject selection is intentionally scoped to this moment only.
=======
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                // Minimalist Top Action Row with Borderless Select Rejects Pill
>>>>>>> parent of d3977af (Tighten timeline cluster card spacing and expose actions menu)
=======
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                // Minimalist Top Action Row with Borderless Select Rejects Pill
>>>>>>> parent of d3977af (Tighten timeline cluster card spacing and expose actions menu)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = {
                            if (allRejectsSelected) {
                                onDeselectPhotos(allRejects)
                            } else {
                                onSelectPhotos(allRejects)
                            }
<<<<<<< HEAD
<<<<<<< HEAD
=======
=======
>>>>>>> parent of d3977af (Tighten timeline cluster card spacing and expose actions menu)
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = if (allRejectsSelected) Color(0xFFE8F5E9) else Color(0xFFF4F5F7),
                        border = BorderStroke(
                            1.dp,
                            if (allRejectsSelected) Color(0xFFB7DDBD) else Color(0xFFD9DCE1)
                        ),
                        shadowElevation = 0.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 32.dp)
                                .padding(horizontal = 11.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (allRejectsSelected) Icons.Default.CheckCircle else Icons.Default.SelectAll,
                                contentDescription = null,
                                tint = if (allRejectsSelected) Color(0xFF246B35) else Color(0xFF39434E),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = pillText,
                                color = if (allRejectsSelected) Color(0xFF246B35) else Color(0xFF28313B),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.1.sp
                            )
>>>>>>> parent of d3977af (Tighten timeline cluster card spacing and expose actions menu)
                        }
                    }
                }

                PassportCollageContent(
                    clusterGroup = cluster,
                    isSelectionMode = isSelectionMode,
                    selectedIds = selectedIds,
                    onPhotoSelectionToggle = onPhotoSelectionToggle,
                    onPhotoClick = onPhotoClick
                )
            }
        }

        // Context Menu
        DropdownMenu(
            expanded = showContextMenu,
            onDismissRequest = { showContextMenu = false },
            modifier = Modifier.background(Color.White)
        ) {
            DropdownMenuItem(
                text = { Text("Select All in Moment", color = Color(0xFF111115)) },
                onClick = {
                    showContextMenu = false
                    onSelectPhotos(allClusterIds)
                }
            )
            DropdownMenuItem(
                text = { Text("Select Rejects Only (Protect Best Take)", color = Color(0xFF111115)) },
                onClick = {
                    showContextMenu = false
                    onSelectPhotos(allRejects)
                }
            )
            DropdownMenuItem(
                text = { Text("Deselect Moment", color = Color(0xFF111115)) },
                onClick = {
                    showContextMenu = false
                    onDeselectPhotos(allClusterIds)
                }
            )
        }
    }
}

@Composable
private fun PassportCollageContent(
    clusterGroup: ClusterGroup,
    isSelectionMode: Boolean,
    selectedIds: Set<Long>,
    onPhotoSelectionToggle: (Long) -> Unit,
    onPhotoClick: (CuratedResult) -> Unit
) {
    val allPhotos = listOf(clusterGroup.bestTake) + clusterGroup.reviewPhotos
    val chunkedRows = remember(allPhotos) { allPhotos.chunked(3) }

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        chunkedRows.forEach { rowPhotos ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(115.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rowPhotos.forEach { photoResult ->
                    ClusterPhotoItem(
                        result = photoResult,
                        isBestTake = photoResult.isBestTake,
                        isSelected = selectedIds.contains(photoResult.photo.id),
                        isSelectionMode = isSelectionMode,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        onClick = { onPhotoClick(photoResult) },
                        onLongClick = { onPhotoSelectionToggle(photoResult.photo.id) }
                    )
                }
                repeat(3 - rowPhotos.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ClusterPhotoItem(
    result: CuratedResult,
    isBestTake: Boolean,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val context = LocalContext.current
    val imageRequest = remember(result.photo.contentUri, result.photo.dateModified) {
        ImageRequest.Builder(context)
            .data(result.photo.contentUri)
            .setParameter("modified", result.photo.dateModified)
            .crossfade(true)
            .build()
    }

    val scoreInt = if (result.score != -1f) (result.score * 100).toInt() else -1
    val bestTakeGreen = Color(0xFFB9F6CA)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .border(
                width = if (isBestTake) 1.5.dp else 0.8.dp,
                color = if (isBestTake) bestTakeGreen else Color(0xFFCCCCCC),
                shape = RoundedCornerShape(10.dp)
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        AsyncImage(
            model = imageRequest,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // Score Badge (Top Left)
        if (scoreInt != -1 || isBestTake) {
            Surface(
                modifier = Modifier
                    .padding(5.dp)
                    .align(Alignment.TopStart),
                color = Color.Black.copy(alpha = 0.88f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isBestTake) {
                        Text(
                            text = "✦ ",
                            color = bestTakeGreen,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (scoreInt != -1) {
                        Text(
                            text = "$scoreInt",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Selection Overlay & Checkmark (Top Right)
        if (isSelectionMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (isSelected) Color.White.copy(alpha = 0.25f) else Color.Transparent)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .background(if (isSelected) Color.White else Color.Black.copy(alpha = 0.3f), CircleShape)
                    .border(1.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Selected",
                        tint = Color.Black,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}
