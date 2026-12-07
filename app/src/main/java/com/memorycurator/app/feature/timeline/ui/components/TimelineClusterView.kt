package com.memorycurator.app.feature.timeline.ui.components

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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.memorycurator.app.core.ai.BestTakePolicy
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
            // Derive the displayed keeper from the same score/rejection policy
            // as analysis. Never assume the first item is the keeper.
            val bestTake = BestTakePolicy.selectBestTake(list)
            val sortedCluster = list.sortedWith(
                compareByDescending<CuratedResult> { it.photo.id == bestTake?.photo?.id }
                    .thenByDescending { it.score }
            )
            val reviewList = sortedCluster.filter { it.photo.id != bestTake?.photo?.id }
            ClusterGroup(
                id = idx + 1,
                bestTake = bestTake,
                reviewPhotos = reviewList,
                allClusterPhotos = sortedCluster
            )
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = state,
        contentPadding = PaddingValues(top = topPadding, bottom = 120.dp, start = 8.dp, end = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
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
    val bestTake: CuratedResult?,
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
    // Reject selection is ID-based. If no image passes the keeper threshold,
    // every image in this cluster is a reject; never preserve list[0] implicitly.
    val allRejects = remember(cluster) {
        val bestTakeId = cluster.bestTake?.photo?.id
        cluster.allClusterPhotos
            .filter { it.photo.id != bestTakeId }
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

    Box(modifier = Modifier.fillMaxWidth()) {
        App3DCard(isEven = isEven) {
            Column {
                if (allRejects.isNotEmpty()) {
                    Text(
                        text = pillText,
                        modifier = Modifier
                            .align(Alignment.End)
                            .clickable {
                                if (allRejectsSelected) {
                                    onDeselectPhotos(allRejects)
                                } else {
                                    onSelectPhotos(allRejects)
                                }
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (allRejectsSelected) Color(0xFF246B35) else Color(0xFF39434E)
                    )
                }

                // Moment actions dropdown intentionally disabled; retain code for later rework.
                /*
                Box {
                    IconButton(
                        onClick = { showContextMenu = true },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "More moment actions",
                            tint = Color(0xFF39434E),
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = showContextMenu,
                        onDismissRequest = { showContextMenu = false },
                        modifier = Modifier.background(Color.White)
                    ) {
                        DropdownMenuItem(
                            text = { Text("Select All in Moment", color = Color(0xFF111115)) },
                            onClick = {
                                showContextMenu = false
                                onSelectPhotos(cluster.allClusterPhotos.map { it.photo.id })
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Select Rejects Only (Protect Best Take)", color = Color(0xFF111115)) },
                            enabled = allRejects.isNotEmpty(),
                            onClick = {
                                showContextMenu = false
                                onSelectPhotos(allRejects)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Deselect Moment", color = Color(0xFF111115)) },
                            onClick = {
                                showContextMenu = false
                                onDeselectPhotos(cluster.allClusterPhotos.map { it.photo.id })
                            }
                        )
                    }
                }
                */

                PassportCollageContent(
                    clusterGroup = cluster,
                    isSelectionMode = isSelectionMode,
                    selectedIds = selectedIds,
                    onPhotoSelectionToggle = onPhotoSelectionToggle,
                    onPhotoClick = onPhotoClick
                )
            }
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
    val allPhotos = listOfNotNull(clusterGroup.bestTake) + clusterGroup.reviewPhotos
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
                        isBestTake = photoResult.photo.id == clusterGroup.bestTake?.photo?.id,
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

@OptIn(ExperimentalFoundationApi::class)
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
