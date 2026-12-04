package com.memorycurator.app.ui.components

import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.memorycurator.app.ui.navigation.AppBottomBar
import com.memorycurator.app.ui.navigation.LocalRouteSelection
import com.memorycurator.app.ui.navigation.rememberIsScrollingUp


@Composable
fun AppScreenLayout(
    title: String? = null,
    subtitle: String? = null,
    topActions: @Composable RowScope.() -> Unit = {},
    showFloatingActions: Boolean = true,
    showBottomBar: Boolean = true,
    selectedRoute: String = "timeline",
    onRouteSelected: (String) -> Unit = LocalRouteSelection.current,
    listState: LazyListState? = null,
    content: @Composable (topPadding: Dp) -> Unit
) {
    val backgroundColor = Color(0xFFF4F4F8)
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current

    val statusBarTopPx = WindowInsets.statusBars.getTop(density).toFloat()
    val collapsedToolbarPx = with(density) { 56.dp.toPx() } + statusBarTopPx
    val expandedHeaderPx = with(density) { (configuration.screenHeightDp * 0.30f).dp.toPx() }
        .coerceAtLeast(collapsedToolbarPx + 1f)

    val maxCollapseOffsetPx = expandedHeaderPx - collapsedToolbarPx
    var headerOffsetPx by remember { mutableFloatStateOf(0f) }

    val nestedScrollConnection = remember(maxCollapseOffsetPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < 0f && headerOffsetPx > -maxCollapseOffsetPx) {
                    val newOffset = (headerOffsetPx + available.y).coerceIn(-maxCollapseOffsetPx, 0f)
                    val consumed = newOffset - headerOffsetPx
                    headerOffsetPx = newOffset
                    return Offset(0f, consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (available.y > 0f && headerOffsetPx < 0f) {
                    val newOffset = (headerOffsetPx + available.y).coerceIn(-maxCollapseOffsetPx, 0f)
                    val consumedY = newOffset - headerOffsetPx
                    headerOffsetPx = newOffset
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }
        }
    }

    val currentHeaderHeightDp = with(density) { (expandedHeaderPx + headerOffsetPx).toDp() }
    val collapseFraction = (-headerOffsetPx / maxCollapseOffsetPx).coerceIn(0f, 1f)
    val heroTitleAlpha = (1f - collapseFraction * 1.7f).coerceIn(0f, 1f)

    // Unconditional Composable call for scroll state detection
    val dummyState = rememberLazyListState()
    val activeState = listState ?: dummyState
    val isScrollingUp = rememberIsScrollingUp(activeState)
    val statusBarHeightDp = with(density) { WindowInsets.statusBars.getTop(density).toDp() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor)
            .nestedScroll(nestedScrollConnection)
    ) {
        // 1. Main Scrollable Content
        content(currentHeaderHeightDp)

        // 2. Top Surface Fade (matches background color instead of black)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .windowInsetsTopHeight(WindowInsets.statusBars)
            //    .height(30.dp)
                .background(
                    Brush.verticalGradient(
                        0.0f to backgroundColor,
                        1.0f to backgroundColor.copy(alpha = 0.8f)
                    )
                )
        )


        // 3. Collapsing Header (Title + Top Actions)
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(currentHeaderHeightDp)
                .statusBarsPadding()
        ) {
            if (!title.isNullOrEmpty()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 24.dp)
                        .padding(bottom = 24.dp)
                        .graphicsLayer {
                            alpha = heroTitleAlpha
                            translationY = headerOffsetPx * 0.25f
                        }
                ) {
                    Text(
                        text = title,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Black,
                        color = Color(0xFF111115),
                        textAlign = TextAlign.Center,
                        letterSpacing = (-0.5).sp
                    )
                    if (!subtitle.isNullOrEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = subtitle,
                            fontSize = 14.sp,
                            color = Color(0xFF666670),
                            textAlign = TextAlign.Center,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = showFloatingActions,
                enter = fadeIn(),
                //exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .height(56.dp)
                    .padding(end = 16.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    topActions()
                }
            }
        }

        // 4. Bottom Surface Fade (matches background color & fades with the bottom bar)
        AnimatedVisibility(
            visible = isScrollingUp,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp)
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.55f to backgroundColor.copy(alpha = 0.85f),
                            1.0f to backgroundColor
                        )
                    )
            )
        }

        // 5. Floating AppBottomBar
        val isBottomBarVisible = isScrollingUp && showBottomBar
        AnimatedVisibility(
            visible = isBottomBarVisible,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            AppBottomBar(
                selectedRoute = selectedRoute,
                onRouteSelected = onRouteSelected
            )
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
