package com.memorycurator.app.ui.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.memorycurator.app.ui.theme.GlassTheme

val LocalRouteSelection = staticCompositionLocalOf<(String) -> Unit> { {} }

@Composable
fun AppBottomBar(
    selectedRoute: String,
    onRouteSelected: (String) -> Unit
) {
    val items = listOf(
        BottomNavItem.Timeline,
        BottomNavItem.Maps,
        BottomNavItem.Albums,
        BottomNavItem.Profile
    )

    // Floating rounded glass pill matching CurationViewerScreen reference
    Surface(
        modifier = Modifier
            .padding(bottom = 12.dp)
            .navigationBarsPadding(),
        color = Color.Black.copy(alpha = 0.85f),
        shape = RoundedCornerShape(24.dp),
        shadowElevation = 8.dp,
        border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.20f))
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
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val isSelected = selectedRoute == item.route

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onRouteSelected(item.route) }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.label,
                        tint = if (isSelected) Color.White else Color.White.copy(alpha = 0.45f),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = item.label,
                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.45f),
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Preview
@Composable
fun AppBottomBarPreview() {
    GlassTheme {
        AppBottomBar(
            selectedRoute = BottomNavItem.Timeline.route,
            onRouteSelected = {}
        )
    }
}
