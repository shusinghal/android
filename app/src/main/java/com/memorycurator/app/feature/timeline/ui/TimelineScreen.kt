package com.memorycurator.app.feature.timeline.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.memorycurator.app.feature.albums.model.Album
import com.memorycurator.app.ui.preview.PreviewStockPhotos
import com.memorycurator.app.feature.timeline.model.TimelineGroup
import com.memorycurator.app.ui.theme.GlassTheme
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun TimelineScreen(
    groups: List<TimelineGroup>,
    onGroupClick: (TimelineGroup) -> Unit,
    onBestTakesClick: (TimelineGroup) -> Unit,
    onRefresh: () -> Unit = {},
    state: LazyListState = rememberLazyListState(),
) {
    Box(modifier = Modifier.fillMaxSize()) {
        if (groups.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No photos found.\nCheck permissions or add photos to your device.",
                    color = Color.White.copy(alpha = 0.5f),
                    textAlign = TextAlign.Center
                )
            }
        }

        // Main Hyper-Compact Timeline Stream
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = state,
            contentPadding = PaddingValues(top = 56.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(groups) { group ->
                TimelineCard(
                    group = group,
                    onClick = { onGroupClick(group) },
                    onBestTakesClick = { onBestTakesClick(group) }
                )
            }
        }

        // Floating Compact Refresh Button (CurationViewer scale, top-right)
        Surface(
            onClick = onRefresh,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 8.dp, end = 16.dp)
                .size(36.dp),
            shape = CircleShape,
            color = Color.White.copy(alpha = 0.12f),
            border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.25f))
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Refresh",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun TimelineCard(
    group: TimelineGroup,
    onClick: () -> Unit,
    onBestTakesClick: () -> Unit
) {
    val context = LocalContext.current
    val representativePhoto = group.photos.firstOrNull()
    val date = remember(representativePhoto?.dateTaken) {
        Date(representativePhoto?.dateTaken ?: 0L)
    }

    // Date Formatters
    val monthFormat = remember { SimpleDateFormat("MMM", Locale.getDefault()) }
    val dayFormat = remember { SimpleDateFormat("dd", Locale.getDefault()) }
    val yearFormat = remember { SimpleDateFormat("yyyy", Locale.getDefault()) }
    val dayOfWeekFormat = remember { SimpleDateFormat("EEEE", Locale.getDefault()) }

    val bestTakesCount = remember(group.photos) {
        if (group.photos.any { it.aiScore != -1f }) {
            group.photos.count { it.isBestTake }
        } else null
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.Top
    ) {
        // 1. Signature Date Column (The Timeline Anchor)
        Column(
            modifier = Modifier
                .width(40.dp)
                .padding(top = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = monthFormat.format(date).uppercase(),
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = dayFormat.format(date),
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Black
            )
            Text(
                text = yearFormat.format(date),
                color = Color.White.copy(alpha = 0.4f),
                fontSize = 9.sp,
                fontWeight = FontWeight.Medium
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        // 2. Signature Timeline Line and Dot
        Box(
            modifier = Modifier
                .height(115.dp)
                .width(2.dp)
                .background(Color.White.copy(alpha = 0.15f)),
            contentAlignment = Alignment.TopCenter
        ) {
            // The Dot
            Box(
                modifier = Modifier
                    .padding(top = 8.dp)
                    .size(8.dp)
                    .background(Color.White.copy(alpha = 0.3f), shape = CircleShape)
                    .border(1.dp, Color.White, CircleShape)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        // 3. Compact Borderless Content Area (No Heavy Card Box)
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable { onClick() }
        ) {
            // Slim 1-Line Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = dayOfWeekFormat.format(date),
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${group.photos.size} photos total",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 11.sp
                    )
                }

                // Compact CurationViewer-scaled Action Pill
                val isAnalyzed = bestTakesCount != null
                Surface(
                    onClick = onBestTakesClick,
                    shape = RoundedCornerShape(8.dp),
                    color = if (isAnalyzed) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.12f),
                    border = BorderStroke(
                        0.8.dp,
                        if (isAnalyzed) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.2f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = if (isAnalyzed) MaterialTheme.colorScheme.primary else Color.White,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isAnalyzed) "$bestTakesCount BEST TAKES" else "FIND BEST TAKES",
                            color = if (isAnalyzed) MaterialTheme.colorScheme.primary else Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.3.sp
                        )
                    }
                }
            }

            // Horizontal Photo Strip (80dp height)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(group.photos.take(6), key = { it.id }) { photo ->
                    val imageRequest = remember(photo.contentUri, photo.dateModified) {
                        ImageRequest.Builder(context)
                            .data(photo.contentUri)
                            .setParameter("modified", photo.dateModified)
                            .crossfade(true)
                            .build()
                    }

                    Box(
                        modifier = Modifier
                            .size(80.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                width = if (photo.isBestTake) 1.5.dp else 0.5.dp,
                                color = if (photo.isBestTake) Color.White else Color.White.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { onClick() }
                    ) {
                        AsyncImage(
                            model = imageRequest,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )

                        if (photo.isBestTake) {
                            Surface(
                                modifier = Modifier
                                    .padding(4.dp)
                                    .align(Alignment.TopStart),
                                color = Color.Black.copy(alpha = 0.75f),
                                shape = RoundedCornerShape(4.dp),
                                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.3f))
                            ) {
                                Text(
                                    text = "✦",
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun TimelineScreenPreview() {
    val mockGroup1 = TimelineGroup(
        title = "Summer Trip",
        photos = PreviewStockPhotos.getPhotos(5)
    )
    val mockGroup2 = TimelineGroup(
        title = "Family Dinner",
        photos = PreviewStockPhotos.getPhotos(3)
    )

    GlassTheme {
        Box(modifier = Modifier.background(Color.Black)) {
            TimelineScreen(
                groups = listOf(mockGroup1, mockGroup2),
                onGroupClick = {},
                onBestTakesClick = {}
            )
        }
    }
}
