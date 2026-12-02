package com.memorycurator.app.ui.components

import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AppScreenLayout(
    title: String? = null,
    subtitle: String? = null,
    topActions: @Composable RowScope.() -> Unit = {},
    showFloatingActions: Boolean = true,
    content: @Composable (topPadding: Dp) -> Unit
) {
    val configuration = LocalConfiguration.current
    // Dynamically calculate 1/3 of screen height (33% of screen height DP)
    val heroTopPadding = (configuration.screenHeightDp * 0.30f).dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF4F4F8))
    ) {
        // Main Screen Content
        content(heroTopPadding)

        // Top Scrim / Gradient Shadow (near status bar)
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(90.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.25f),
                            Color.Transparent
                        )
                    )
                )
        )

        // Bottom Scrim / Gradient Shadow (near bottom navigation)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(110.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.25f)
                        )
                    )
                )
        )

        // Top-Right Custom Action Buttons Bar
        AnimatedVisibility(
            visible = showFloatingActions,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 8.dp, end = 16.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                topActions()
            }
        }
    }
}

@Composable
fun App3DCard(
    isEven: Boolean = true,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val cardBgColor = if (isEven) Color.White else Color(0xFFEBEBEF)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() },
        color = cardBgColor,
        shape = RoundedCornerShape(18.dp),
        shadowElevation = 8.dp,
        tonalElevation = 2.dp,
        border = BorderStroke(0.8.dp, Color(0xFFDCDCE0))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            content = content
        )
    }
}
