package com.memorycurator.app.feature.timeline.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.memorycurator.app.core.ai.CuratedResult
import com.memorycurator.app.data.media.MediaPhoto

@Composable
fun TimelineClusterView(
    results: List<CuratedResult>,
    photos: List<MediaPhoto>,
    onPhotoClick: (CuratedResult, List<CuratedResult>) -> Unit,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState()
) {
    // Reactive filtering of analyzed results
    val analyzedResults = remember(results) {
        results.filter { it.score != -1f }
    }

    // Cluster results by clusterId or by 10-minute time intervals
    val clusters = remember(results, analyzedResults) {
        val groupedMap = mutableMapOf<String, MutableList<CuratedResult>>()

        analyzedResults.forEach { result ->
            val key = result.clusterId ?: "cluster_${result.photo.dateTaken / (10 * 60 * 1000)}"
            groupedMap.getOrPut(key) { mutableListOf() }.add(result)
        }

        groupedMap.values.mapIndexed { idx, list ->
            // Sort cluster so all isBestTake == true photos come first (sorted by score)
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

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = state,
        contentPadding = PaddingValues(top = 12.dp, bottom = 120.dp, start = 6.dp, end = 6.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        itemsIndexed(clusters, key = { _, cluster -> cluster.id }) { _, cluster ->
            ClusterGlassCard(
                cluster = cluster,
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

@Composable
private fun ClusterGlassCard(
    cluster: ClusterGroup,
    onPhotoClick: (CuratedResult) -> Unit
) {
    // Opaque white frosted glass backdrop (28% opacity) to prevent background interference without looking black
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color.White.copy(alpha = 0.28f), // Opaque white frosted glass
        shape = RoundedCornerShape(18.dp),
        shadowElevation = 10.dp,
        tonalElevation = 4.dp,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.50f))
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithCache {
                    onDrawWithContent {
                        drawContent()
                        drawRect(
                            color = Color.White.copy(alpha = 0.15f),
                            blendMode = BlendMode.Overlay
                        )
                    }
                }
                .padding(8.dp)
        ) {
            PassportCollageContent(
                bestTake = cluster.bestTake,
                reviewPhotos = cluster.reviewPhotos,
                onPhotoClick = onPhotoClick
            )
        }
    }
}

@Composable
private fun PassportCollageContent(
    bestTake: CuratedResult,
    reviewPhotos: List<CuratedResult>,
    onPhotoClick: (CuratedResult) -> Unit
) {
    val allPhotos = listOf(bestTake) + reviewPhotos
    val chunkedRows = remember(allPhotos) { allPhotos.chunked(3) }

    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        chunkedRows.forEach { rowPhotos ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(115.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                rowPhotos.forEach { photoResult ->
                    ClusterPhotoItem(
                        result = photoResult,
                        isBestTake = photoResult.isBestTake,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        onClick = { onPhotoClick(photoResult) }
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
    modifier: Modifier = Modifier,
    onClick: () -> Unit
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
    val bestTakeGreen = Color(0xFF00E676) // Vivid green accent for Best Take score

    Box(
        modifier = modifier
            .then(
                if (isBestTake) {
                    Modifier.graphicsLayer {
                        shadowElevation = 12f // 3D Floating Shadow on Best Take
                        shape = RoundedCornerShape(10.dp)
                        clip = false
                    }
                } else Modifier
            )
            .clip(RoundedCornerShape(10.dp))
            // 1st Outer Reflection Ring (All 4 Sides)
            .border(
                width = if (isBestTake) 1.5.dp else 0.8.dp,
                color = if (isBestTake) Color.White.copy(alpha = 0.95f) else Color.White.copy(alpha = 0.45f),
                shape = RoundedCornerShape(10.dp)
            )
            // 2nd Inner Ambient Glow Ring (All 4 Sides)
            .padding(1.dp)
            .border(
                width = if (isBestTake) 1.dp else 0.5.dp,
                color = if (isBestTake) Color.White.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.25f),
                shape = RoundedCornerShape(9.dp)
            )
            .clickable { onClick() }
    ) {
        AsyncImage(
            model = imageRequest,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // Score Badge (out of 100)
        if (scoreInt != -1 || isBestTake) {
            Surface(
                modifier = Modifier
                    .padding(5.dp)
                    .align(Alignment.TopStart),
                color = Color.Black.copy(alpha = 0.85f), // High contrast dark badge background
                shape = RoundedCornerShape(5.dp),
                border = BorderStroke(0.8.dp, if (isBestTake) bestTakeGreen else Color.White.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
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
                            color = if (isBestTake) bestTakeGreen else Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
