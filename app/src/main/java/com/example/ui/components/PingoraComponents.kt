package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.theme.PingoraTheme

@Composable
fun PingoraAvatar(
    imageUrl: String?,
    displayName: String,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    ringSegments: Int = 0,
    hasUnviewedRing: Boolean = false,
    hasGlowBorder: Boolean = true,
    isOnline: Boolean = false,
    showAddBadge: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val colors = PingoraTheme.colors
    val ringWidth = if (ringSegments > 0 || hasGlowBorder) 2.5.dp else 0.dp

    Box(
        modifier = modifier
            .size(size + 6.dp)
            .let { mod ->
                if (onClick != null) mod.clickable(onClick = onClick) else mod
            },
        contentAlignment = Alignment.Center
    ) {
        if (ringSegments > 0) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = 2.6.dp.toPx()
                val segments = ringSegments.coerceIn(1, 10)
                val gap = if (segments > 1) 12f else 0f
                val sweep = (360f - gap * segments) / segments
                for (i in 0 until segments) {
                    val startAngle = -90f + i * (sweep + gap)
                    drawArc(
                        brush = if (hasUnviewedRing) colors.storyRingBrush else Brush.linearGradient(
                            listOf(colors.textSecondary.copy(alpha = 0.5f), colors.textSecondary.copy(alpha = 0.5f))
                        ),
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
            }
        } else if (hasGlowBorder) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .border(
                        width = ringWidth,
                        brush = colors.storyRingBrush,
                        shape = CircleShape
                    )
            )
        }

        val innerSize = size - 2.dp
        Box(
            modifier = Modifier
                .size(innerSize)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            colors.neonPurple.copy(alpha = 0.35f),
                            colors.surfaceElevated
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            if (!imageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = "$displayName profile photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val initials = displayName
                    .trim()
                    .split(" ")
                    .filter { it.isNotBlank() }
                    .take(2)
                    .joinToString("") { it.first().uppercase() }
                    .ifBlank { "P" }
                Text(
                    text = initials,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = (size.value * 0.34f).sp
                    ),
                    color = Color.White
                )
            }
        }

        if (isOnline && !showAddBadge) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = (-1).dp, y = (-1).dp)
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(colors.background)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(colors.onlineGreen)
            )
        }

        if (showAddBadge) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(colors.background)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(colors.neonPurple),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Add status",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
fun PingoraGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = PingoraTheme.colors
    Surface(
        modifier = modifier.let { m -> if (onClick != null) m.clickable(onClick = onClick) else m },
        shape = RoundedCornerShape(cornerRadius),
        color = colors.surfaceCard,
        border = BorderStroke(1.dp, colors.glassBorder)
    ) {
        Column(content = content)
    }
}

@Composable
fun PingoraTopBrandBar(
    unreadNotifications: Int,
    onSearchClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PingoraTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // PINGORA Crest Emblem + Brand Wordmark with swoosh underline
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .border(2.dp, colors.storyRingBrush, CircleShape)
                .background(Color(0xFF090612)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.pingora_launcher_foreground),
                contentDescription = "PINGORA logo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = colors.textPrimary, fontWeight = FontWeight.ExtraBold)) {
                        append("PING")
                    }
                    withStyle(SpanStyle(color = colors.electricMagenta, fontWeight = FontWeight.ExtraBold)) {
                        append("ORA")
                    }
                },
                style = MaterialTheme.typography.titleLarge.copy(
                    fontStyle = FontStyle.Italic,
                    letterSpacing = 0.8.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Canvas(
                modifier = Modifier
                    .width(94.dp)
                    .height(6.dp)
            ) {
                val path = Path().apply {
                    moveTo(0f, size.height * 0.7f)
                    quadraticTo(size.width * 0.48f, -size.height * 0.3f, size.width, size.height * 0.55f)
                }
                drawPath(
                    path = path,
                    brush = Brush.horizontalGradient(listOf(colors.neonPurple, colors.electricMagenta)),
                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        CircleGlassIconButton(
            icon = Icons.Default.Search,
            contentDescription = "Search",
            onClick = onSearchClick,
            testTag = "top_search_button"
        )

        Spacer(modifier = Modifier.width(8.dp))

        Box {
            CircleGlassIconButton(
                icon = Icons.Default.Notifications,
                contentDescription = "Notifications",
                onClick = onNotificationsClick,
                testTag = "top_notifications_button"
            )
            if (unreadNotifications > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 2.dp, y = (-2).dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(colors.unreadBadge),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (unreadNotifications > 9) "9+" else unreadNotifications.toString(),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        CircleGlassIconButton(
            icon = Icons.Default.MoreVert,
            contentDescription = "More options",
            onClick = onMenuClick,
            testTag = "top_menu_button"
        )
    }
}

@Composable
fun CircleGlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    containerColor: Color? = null
) {
    val colors = PingoraTheme.colors
    Surface(
        modifier = modifier
            .size(42.dp)
            .minimumInteractiveComponentSize()
            .testTag(testTag),
        shape = CircleShape,
        color = containerColor ?: colors.surfaceCard,
        border = BorderStroke(1.dp, colors.glassBorder),
        onClick = onClick
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint ?: colors.textPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

data class SegmentedPillItem(
    val id: String,
    val label: String,
    val icon: ImageVector
)

@Composable
fun PingoraSegmentedPills(
    items: List<SegmentedPillItem>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PingoraTheme.colors
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(28.dp),
        color = colors.pillContainer,
        border = BorderStroke(1.dp, colors.glassBorder)
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val selected = item.id == selectedId
                val bgColor by animateColorAsState(
                    targetValue = if (selected) colors.neonPurple else Color.Transparent,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "pillBg"
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(bgColor)
                        .clickable { onSelect(item.id) }
                        .testTag("pill_${item.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        tint = if (selected) Color.White else colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) Color.White else colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

enum class PingoraBottomTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("Home", Icons.Filled.Home, Icons.Outlined.Home),
    UPDATES("Updates", Icons.Filled.RadioButtonChecked, Icons.Outlined.RadioButtonChecked),
    CHAT("Chat", Icons.Filled.ChatBubble, Icons.Outlined.ChatBubbleOutline),
    CALLS("Calls", Icons.Filled.Call, Icons.Outlined.Call),
    PROFILE("Profile", Icons.Filled.Person, Icons.Outlined.Person)
}

@Composable
fun PingoraBottomNavBar(
    currentTab: PingoraBottomTab,
    unreadChatCount: Int,
    onSelectTab: (PingoraBottomTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PingoraTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.navBarBackground,
        border = BorderStroke(0.75.dp, colors.glassBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PingoraBottomTab.entries.forEach { tab ->
                val selected = tab == currentTab
                BottomNavItem(
                    tab = tab,
                    selected = selected,
                    badgeCount = if (tab == PingoraBottomTab.CHAT) unreadChatCount else 0,
                    onClick = { onSelectTab(tab) }
                )
            }
        }
    }
}

@Composable
private fun RowScope.BottomNavItem(
    tab: PingoraBottomTab,
    selected: Boolean,
    badgeCount: Int,
    onClick: () -> Unit
) {
    val colors = PingoraTheme.colors
    val tint = if (selected) colors.electricMagenta else colors.textSecondary
    Column(
        modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag("nav_${tab.name.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (selected) colors.neonPurple.copy(alpha = 0.22f) else Color.Transparent)
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = tab.label,
                    tint = tint,
                    modifier = Modifier.size(22.dp)
                )
            }
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .offset(x = 2.dp, y = (-3).dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(colors.unreadBadge),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (badgeCount > 99) "99" else badgeCount.toString(),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = tab.label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = tint,
            maxLines = 1
        )
    }
}
