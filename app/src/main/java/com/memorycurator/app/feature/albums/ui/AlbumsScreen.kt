package com.memorycurator.app.feature.albums.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.tooling.preview.Preview
import com.memorycurator.app.data.media.MediaPhoto
import com.memorycurator.app.feature.albums.model.Album
import com.memorycurator.app.feature.albums.ui.components.GlassAlbumCard
import com.memorycurator.app.ui.components.AppScreenLayout
import com.memorycurator.app.ui.theme.MemoryCuratorTheme
import kotlinx.coroutines.launch

@Composable
fun AlbumsScreen(
    viewModel: AlbumsViewModel,
    onAlbumClick: (Album) -> Unit,
    onPhotosForCuration: (List<MediaPhoto>) -> Unit,
    state: LazyListState = rememberLazyListState()
) {
    val albums by viewModel.albums.collectAsState()
    val scope = rememberCoroutineScope()

    AlbumsScreenContent(
        albums = albums,
        onAlbumClick = onAlbumClick,
        onBestTakesClick = { album ->
            scope.launch {
                val photos = viewModel.getPhotosInAlbum(album)
                onPhotosForCuration(photos)
            }
        },
        state = state
    )
}

@Composable
fun AlbumsScreenContent(
    albums: List<Album>,
    onAlbumClick: (Album) -> Unit,
    onBestTakesClick: (Album) -> Unit,
    state: LazyListState = rememberLazyListState()
) {
    AppScreenLayout { topPadding ->
        if (albums.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No albums found.",
                    color = Color(0xFF666670)
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = state,
            contentPadding = PaddingValues(top = topPadding, bottom = 120.dp, start = 12.dp, end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Large Editorial Hero Title (33% Percentage Screen Height Padding)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "Library",
                        color = Color(0xFF111115),
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-0.5).sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${albums.size} albums available",
                        color = Color(0xFF666670),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            itemsIndexed(albums, key = { _, album -> album.folderName }) { index, album ->
                GlassAlbumCard(
                    album = album,
                    isEven = index % 2 == 0,
                    onClick = { onAlbumClick(album) },
                    onBestTakesClick = { onBestTakesClick(album) }
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF4F4F8)
@Composable
fun AlbumsScreenPreview() {
    val mockAlbums = listOf(
        Album("Summer 2023", "", 156),
        Album("Family Trip", "", 42),
        Album("Screenshots", "", 89)
    )

    MemoryCuratorTheme {
        AlbumsScreenContent(
            albums = mockAlbums,
            onAlbumClick = {},
            onBestTakesClick = {}
        )
    }
}
