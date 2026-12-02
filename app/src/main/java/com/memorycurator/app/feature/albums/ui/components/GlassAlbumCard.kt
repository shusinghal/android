package com.memorycurator.app.feature.albums.ui.components

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.tooling.preview.Preview
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.memorycurator.app.feature.albums.model.Album
import com.memorycurator.app.ui.theme.MemoryCuratorTheme

@Composable
fun GlassAlbumCard(
    album: Album,
    title: String = album.folderName,
    bestTakesCount: Int? = null,
    isEven: Boolean = true,
    onClick: () -> Unit,
    onBestTakesClick: () -> Unit
) {
    val cardBgColor = if (isEven) Color.White else Color(0xFFEBEBEF)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        color = cardBgColor,
        shape = RoundedCornerShape(18.dp),
        shadowElevation = 8.dp,
        tonalElevation = 2.dp,
        border = BorderStroke(0.8.dp, Color(0xFFDCDCE0))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(album.thumbnailUri)
                    .crossfade(true)
                    .build(),
                contentDescription = null,
                modifier = Modifier
                    .size(80.dp)
                    .clip(RoundedCornerShape(12.dp)),
                contentScale = ContentScale.Crop
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp, end = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (title.isNotEmpty()) {
                    Text(
                        text = title,
                        color = Color(0xFF111115),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                Text(
                    text = "${album.photoCount} total photos",
                    color = Color(0xFF555560),
                    fontSize = 12.sp
                )

                // Compact Action Pill
                val isAnalyzed = bestTakesCount != null
                Surface(
                    onClick = onBestTakesClick,
                    shape = RoundedCornerShape(8.dp),
                    color = if (isAnalyzed) Color(0xFFE8F5E9) else Color(0xFFE6E6EB),
                    border = BorderStroke(
                        0.8.dp,
                        if (isAnalyzed) Color(0xFF81C784) else Color(0xFFCCCCCC)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = if (isAnalyzed) Color(0xFF2E7D32) else Color(0xFF22222A),
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isAnalyzed) "$bestTakesCount BEST TAKES" else "FIND BEST TAKES",
                            color = if (isAnalyzed) Color(0xFF2E7D32) else Color(0xFF22222A),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.3.sp
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFFFFFFF)
@Composable
fun GlassAlbumCardPreview() {
    MemoryCuratorTheme {
        Box(Modifier.padding(16.dp)) {
            GlassAlbumCard(
                album = Album("Vacation", "", 42),
                bestTakesCount = 5,
                onClick = {},
                onBestTakesClick = {}
            )
        }
    }
}
