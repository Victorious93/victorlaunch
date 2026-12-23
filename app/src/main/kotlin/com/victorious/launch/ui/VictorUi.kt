package com.victorious.launch.ui

import android.content.pm.PackageManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.victorious.launch.launcher.toImageBitmap
import com.victorious.launch.theme.LocalFleetColors

/**
 * Shared building blocks for VictorLaunch screens, so settings, the fleet list and the home
 * dashboard share one look: rounded glass cards, status pills and setting rows.
 */

enum class PillTone { GOOD, WARN, BAD, INFO, NEUTRAL }

/** A soft shadow for text drawn straight on the wallpaper, so it reads on bright art. */
val WallpaperTextShadow = Shadow(color = Color.Black.copy(alpha = 0.85f), offset = Offset(0f, 2f), blurRadius = 10f)

/** Gives every Text inside a shadow. Use it only for content drawn on the wallpaper. */
@Composable
fun OnWallpaper(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(shadow = WallpaperTextShadow)) {
        content()
    }
}

/** A gradient that darkens the top of the wallpaper behind the status row and toolbar. */
fun topScrim(): Brush = Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Black.copy(alpha = 0.25f), Color.Transparent))

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    corner: Dp = 20.dp,
    padding: Dp = 16.dp,
    accent: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalFleetColors.current
    val shape = RoundedCornerShape(corner)
    Surface(
        modifier = modifier.fillMaxWidth().clip(shape).let { if (onClick != null) it.clickable(onClick = onClick) else it },
        shape = shape,
        color = colors.surface.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, (accent ?: colors.primary).copy(alpha = 0.18f)),
    ) {
        // Cards sit on their own surface, so text in them needs no wallpaper shadow.
        CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(shadow = null)) {
            Column(Modifier.padding(padding), content = content)
        }
    }
}

@Composable
fun StatusPill(text: String, tone: PillTone, modifier: Modifier = Modifier) {
    val colors = LocalFleetColors.current
    val fg =
        when (tone) {
            PillTone.GOOD -> colors.primary
            PillTone.WARN -> colors.stale
            PillTone.BAD -> colors.danger
            PillTone.INFO -> colors.secondary
            PillTone.NEUTRAL -> colors.muted
        }
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(fg.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(fg))
        Spacer(Modifier.width(6.dp))
        Text(text, color = fg, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, style = LocalTextStyle.current.copy(shadow = null))
    }
}

/** A title bar with a back arrow, used at the top of every full-screen page. */
@Composable
fun ScreenHeader(title: String, onBack: () -> Unit, subtitle: String? = null, actions: @Composable RowScope.() -> Unit = {}) {
    val colors = LocalFleetColors.current
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = colors.primary)
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = colors.onBackground, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) Text(subtitle, color = colors.muted, fontSize = 13.sp)
        }
        actions()
    }
}

/** A small caps label above a group of cards. */
@Composable
fun GroupLabel(text: String, modifier: Modifier = Modifier) {
    val colors = LocalFleetColors.current
    Text(
        text.uppercase(),
        color = colors.primary.copy(alpha = 0.85f),
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.2.sp,
        modifier = modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp),
    )
}

/** A rounded square holding an icon in the accent colour, for setting rows and hub tiles. */
@Composable
fun IconBadge(icon: ImageVector, tint: Color, size: Dp = 40.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.55f))
    }
}

/** One tappable row: icon, title, optional summary, then a trailing slot or a chevron. */
@Composable
fun SettingRow(
    title: String,
    summary: String? = null,
    icon: ImageVector? = null,
    tint: Color? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = LocalFleetColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (icon != null) IconBadge(icon, tint ?: colors.primary)
        Column(Modifier.weight(1f)) {
            Text(title, color = colors.onBackground, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            if (!summary.isNullOrBlank()) {
                Text(summary, color = colors.muted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        when {
            trailing != null -> trailing()
            onClick != null -> Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = colors.muted)
        }
    }
}

/** The launcher icon of an installed package, or a lettered circle when it is not installed. */
@Composable
fun PackageIcon(packageName: String, fallbackLabel: String, size: Dp = 44.dp) {
    val context = LocalContext.current
    val colors = LocalFleetColors.current
    val bitmap: ImageBitmap? =
        remember(packageName) {
            try {
                context.packageManager.getApplicationIcon(packageName).toImageBitmap()
            } catch (_: PackageManager.NameNotFoundException) {
                null
            } catch (_: RuntimeException) {
                null
            }
        }
    if (bitmap != null) {
        Image(bitmap, contentDescription = null, modifier = Modifier.size(size).clip(RoundedCornerShape(size / 3.5f)))
    } else {
        Box(
            Modifier
                .size(size)
                .clip(RoundedCornerShape(size / 3.5f))
                .background(Brush.linearGradient(listOf(colors.primary.copy(alpha = 0.35f), colors.secondary.copy(alpha = 0.35f)))),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                fallbackLabel.trim().take(1).uppercase().ifEmpty { "?" },
                color = colors.onBackground,
                fontSize = (size.value * 0.42f).sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
