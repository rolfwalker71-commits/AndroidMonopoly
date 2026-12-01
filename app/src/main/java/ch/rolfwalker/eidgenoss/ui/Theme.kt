package ch.rolfwalker.eidgenoss.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate as drawRotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.eidgenoss.audio.SFX
import ch.rolfwalker.eidgenoss.audio.SoundEngine
import ch.rolfwalker.eidgenoss.model.ColorGroup
import ch.rolfwalker.eidgenoss.model.Player
import ch.rolfwalker.eidgenoss.model.Space
import ch.rolfwalker.eidgenoss.model.SpaceKind
import ch.rolfwalker.eidgenoss.model.Tokens

fun rgb(r: Double, g: Double, b: Double) = Color(r.toFloat(), g.toFloat(), b.toFloat())

object Theme {
    val red = rgb(0.84, 0.17, 0.12)
    val redDark = rgb(0.55, 0.08, 0.07)
    val paper = rgb(0.96, 0.94, 0.88)
    val ink = rgb(0.11, 0.11, 0.14)
    val gold = rgb(0.89, 0.73, 0.33)
    val boardCenter = rgb(0.84, 0.91, 0.84)
    val positive = rgb(0.30, 0.85, 0.50)
    val negative = rgb(1.0, 0.38, 0.34)
    val orange = Color(0xFFFF9500)
    val blue = rgb(0.2, 0.45, 0.85)
    val sheet = rgb(0.04, 0.14, 0.15)

    val tokenColors = listOf(
        rgb(0.93, 0.25, 0.22), rgb(0.22, 0.52, 0.96), rgb(0.20, 0.76, 0.42),
        rgb(0.98, 0.74, 0.15), rgb(0.66, 0.35, 0.90), rgb(0.10, 0.78, 0.80),
    )

    fun playerColor(id: Int) = tokenColors[id % tokenColors.size]

    val primaryGradient = Brush.verticalGradient(listOf(rgb(0.92, 0.24, 0.17), rgb(0.70, 0.10, 0.08)))
    val goldGradient = Brush.verticalGradient(listOf(rgb(0.95, 0.74, 0.2), rgb(0.75, 0.5, 0.1)))
    val grayGradient = Brush.verticalGradient(listOf(Color.Gray, Color.Gray.copy(alpha = 0.6f)))
}

val ColorGroup.color: Color
    get() = when (this) {
        ColorGroup.BROWN -> rgb(0.55, 0.33, 0.20)
        ColorGroup.LIGHT_BLUE -> rgb(0.55, 0.80, 0.95)
        ColorGroup.PURPLE -> rgb(0.76, 0.30, 0.62)
        ColorGroup.ORANGE -> rgb(0.96, 0.58, 0.14)
        ColorGroup.RED -> rgb(0.86, 0.15, 0.18)
        ColorGroup.YELLOW -> rgb(0.98, 0.84, 0.18)
        ColorGroup.GREEN -> rgb(0.12, 0.60, 0.36)
        ColorGroup.DARK_BLUE -> rgb(0.13, 0.31, 0.70)
    }

/** Farbe eines Grundstücks in Listen (Strassen: Gruppe, Bahnen grau, Werke gelb). */
fun Space.chipColor(): Color = group?.color ?: if (kind == SpaceKind.RAILWAY) Color.Gray else Color(0xFFFFD60A)

/** Schriftgrösse in dp, unabhängig von der Systemschriftgrösse (für das massstäbliche Brett). */
@Composable
fun Dp.fs(): TextUnit {
    val d = LocalDensity.current
    return (value / d.fontScale).sp
}

@Composable
fun T(
    text: String,
    size: TextUnit = 15.sp,
    weight: FontWeight = FontWeight.Normal,
    color: Color = Color.White,
    modifier: Modifier = Modifier,
    align: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    family: FontFamily? = null,
    strike: Boolean = false,
    letterSpacing: TextUnit = TextUnit.Unspecified,
) {
    Text(
        text, modifier = modifier, color = color, fontSize = size, fontWeight = weight, textAlign = align,
        maxLines = maxLines, overflow = TextOverflow.Ellipsis, fontFamily = family,
        textDecoration = if (strike) TextDecoration.LineThrough else null, letterSpacing = letterSpacing,
        lineHeight = size * 1.2f,
    )
}

// MARK: Hintergründe

@Composable
fun TableBackground(modifier: Modifier = Modifier.fillMaxSize()) {
    Canvas(modifier) {
        drawRect(Brush.verticalGradient(listOf(rgb(0.05, 0.20, 0.19), rgb(0.02, 0.09, 0.11))))
        drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent), center = Offset(size.width / 2, 0f), radius = 700.dp.toPx()))
        drawRect(Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.5f)), center = center, radius = maxOf(size.width, size.height) * 0.75f))
    }
}

@Composable
fun MenuBackground() {
    Box(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(rgb(0.10, 0.05, 0.07), rgb(0.04, 0.04, 0.08)))),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(
                Brush.radialGradient(
                    listOf(Theme.red.copy(alpha = 0.55f), Color.Transparent),
                    center = Offset(size.width / 2, size.height * 0.12f), radius = 520.dp.toPx(),
                ),
            )
            val s = size.width * 1.3f
            drawRotate(-12f, pivot = Offset(size.width * 0.9f, size.height * 0.85f)) {
                swissCross(Offset(size.width * 0.9f, size.height * 0.85f), s, Color.White.copy(alpha = 0.035f))
            }
        }
    }
}

fun DrawScope.swissCross(center: Offset, s: Float, color: Color) {
    val t = s * 0.30f
    drawRect(color, Offset(center.x - s / 2, center.y - t / 2), Size(s, t))
    drawRect(color, Offset(center.x - t / 2, center.y - s / 2), Size(t, s))
}

@Composable
fun SwissEmblem(size: Dp = 60.dp) {
    Box(
        Modifier.size(size)
            .shadow(size * 0.08f, RoundedCornerShape(size * 0.2f))
            .clip(RoundedCornerShape(size * 0.2f))
            .background(Theme.primaryGradient)
            .border(size * 0.02f, Color.White.copy(alpha = 0.25f), RoundedCornerShape(size * 0.2f)),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            swissCross(Offset(this.size.width / 2, this.size.height / 2), this.size.width * 0.56f, Color.White)
        }
    }
}

// MARK: Panels und Knöpfe

fun Modifier.panel(radius: Dp = 20.dp): Modifier =
    this.clip(RoundedCornerShape(radius))
        .background(Color.White.copy(alpha = 0.08f))
        .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(radius))

private fun clickTap(volume: Float) {
    SoundEngine.play(SFX.TAP, volume)
    SoundEngine.tapHaptic()
}

@Composable
private fun PressableBox(
    onClick: () -> Unit,
    enabled: Boolean,
    shape: RoundedCornerShape,
    background: Modifier.(pressed: Boolean) -> Modifier,
    pressScale: Float,
    tapVolume: Float,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) pressScale else 1f, spring(dampingRatio = 0.7f, stiffness = 600f), label = "press")
    LaunchedEffect(pressed) { if (pressed) clickTap(tapVolume) }
    Box(
        modifier
            .scale(scale)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(shape)
            .background(pressed)
            .clickable(source, null, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
fun PrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false,
    tint: Brush = Theme.primaryGradient,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = RoundedCornerShape(if (compact) 14.dp else 18.dp)
    PressableBox(
        onClick, enabled, shape,
        { _ -> this.background(tint).border(1.dp, Color.White.copy(alpha = 0.28f), shape) },
        0.96f, 0.6f, modifier.fillMaxWidth().shadow(if (enabled) 8.dp else 0.dp, shape),
    ) {
        Row(
            Modifier.padding(vertical = if (compact) 11.dp else 16.dp, horizontal = if (compact) 16.dp else 22.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            content = content,
        )
    }
}

@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false,
    fill: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = RoundedCornerShape(if (compact) 13.dp else 16.dp)
    PressableBox(
        onClick, enabled, shape,
        { pressed -> this.background(Color.White.copy(alpha = if (pressed) 0.22f else 0.12f)).border(1.dp, Color.White.copy(alpha = 0.22f), shape) },
        0.97f, 0.5f, if (fill) modifier.fillMaxWidth() else modifier,
    ) {
        Row(
            Modifier.padding(vertical = if (compact) 10.dp else 14.dp, horizontal = if (compact) 14.dp else 20.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            content = content,
        )
    }
}

@Composable
fun SquareIconButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    PressableBox(
        onClick, true, shape,
        { pressed -> this.background(Color.White.copy(alpha = if (pressed) 0.24f else 0.12f)).border(1.dp, Color.White.copy(alpha = 0.2f), shape) },
        0.94f, 0.5f, Modifier.size(42.dp),
    ) {
        Icon(icon, description, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

/** Beschriftung mit Symbol, wie SwiftUI-Label. */
@Composable
fun RowScope.LabelContent(text: String, icon: ImageVector?, size: TextUnit = 18.sp, weight: FontWeight = FontWeight.Bold, color: Color = Color.White) {
    if (icon != null) Icon(icon, null, tint = color, modifier = Modifier.size(with(LocalDensity.current) { (size.value * 1.1f).dp }))
    T(text, size, weight, color, maxLines = 2, align = TextAlign.Center)
}

@Composable
fun IconLabel(text: String, icon: ImageVector, size: TextUnit = 13.sp, weight: FontWeight = FontWeight.Medium, color: Color = Color.White, modifier: Modifier = Modifier, iconColor: Color = color) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, null, tint = iconColor, modifier = Modifier.size(with(LocalDensity.current) { (size.value * 1.15f).dp }))
        T(text, size, weight, color)
    }
}

// MARK: Spielfigur

@Composable
fun TokenView(player: Player, size: Dp, highlighted: Boolean = false, modifier: Modifier = Modifier) {
    val color = Theme.playerColor(player.id)
    val scale by animateFloatAsState(if (highlighted) 1.12f else 1f, label = "token")
    Box(
        modifier.size(size).scale(scale).shadow(size * 0.12f, CircleShape)
            .clip(CircleShape)
            .background(Brush.radialGradient(listOf(color.copy(alpha = 0.95f), color.copy(alpha = 0.65f))))
            .border(maxOf(1.dp, size * 0.07f), Color.White, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(Tokens.emoji[player.token % Tokens.emoji.size], fontSize = (size * 0.55f).fs(), lineHeight = (size * 0.6f).fs())
    }
}

/** Scrollbereich, der bei genügend Platz vertikal zentriert (z. B. Tablet). */
@Composable
fun CenteredScroll(maxWidth: Dp = 560.dp, padding: Dp = 20.dp, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val h = this.maxHeight
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthInMax(maxWidth).fillMaxWidth().heightIn(min = h).padding(padding),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = content,
            )
        }
    }
}

fun Modifier.widthInMax(max: Dp): Modifier = this.widthIn(max = max)

@Composable
fun Dim(onClick: (() -> Unit)? = null) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.7f))
            .then(if (onClick != null) Modifier.clickable(remember { MutableInteractionSource() }, null, onClick = onClick) else Modifier.clickable(remember { MutableInteractionSource() }, null) {}),
    )
}

@Composable
fun SectionTitle(text: String) {
    T(text.uppercase(), 13.sp, FontWeight.Bold, Color.White.copy(alpha = 0.65f))
}

val NoBorder = BorderStroke(0.dp, Color.Transparent)
