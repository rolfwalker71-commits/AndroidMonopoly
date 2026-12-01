package ch.rolfwalker.eidgenoss.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material.icons.filled.Tram
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import ch.rolfwalker.eidgenoss.game.GameController
import ch.rolfwalker.eidgenoss.model.Board
import ch.rolfwalker.eidgenoss.model.Money
import ch.rolfwalker.eidgenoss.model.Phase
import ch.rolfwalker.eidgenoss.model.PropState
import ch.rolfwalker.eidgenoss.model.Space
import ch.rolfwalker.eidgenoss.model.SpaceKind
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

class BoardGeo(val size: Dp) {
    val w: Dp get() = size / 11.9f
    val c: Dp get() = w * 1.45f

    fun center(i: Int): DpOffset = when (i) {
        0 -> DpOffset(size - c / 2, size - c / 2)
        in 1..9 -> DpOffset(size - c - w * (i - 0.5f), size - c / 2)
        10 -> DpOffset(c / 2, size - c / 2)
        in 11..19 -> DpOffset(c / 2, size - c - w * (i - 10 - 0.5f))
        20 -> DpOffset(c / 2, c / 2)
        in 21..29 -> DpOffset(c + w * (i - 20 - 0.5f), c / 2)
        30 -> DpOffset(size - c / 2, c / 2)
        else -> DpOffset(size - c / 2, c + w * (i - 30 - 0.5f))
    }

    fun rotation(i: Int): Float = when (i) {
        in 11..19 -> 90f
        in 31..39 -> 270f
        else -> 0f
    }

    fun isCorner(i: Int) = i % 10 == 0

    /** Feld unter einem Punkt (in Brett-Koordinaten, dp). */
    fun hit(x: Float, y: Float): Int? {
        val s = size.value; val cc = c.value; val ww = w.value
        if (x < 0 || y < 0 || x > s || y > s) return null
        val left = x < cc; val right = x > s - cc; val top = y < cc; val bottom = y > s - cc
        return when {
            bottom && right -> 0
            bottom && left -> 10
            top && left -> 20
            top && right -> 30
            bottom -> 1 + floor((s - cc - x) / ww).toInt().coerceIn(0, 8)
            left -> 11 + floor((s - cc - y) / ww).toInt().coerceIn(0, 8)
            top -> 21 + floor((x - cc) / ww).toInt().coerceIn(0, 8)
            right -> 31 + floor((y - cc) / ww).toInt().coerceIn(0, 8)
            else -> null
        }
    }
}

private val hotelRed = rgb(0.75, 0.05, 0.05)
private val houseGreen = rgb(0.05, 0.50, 0.15)
private val waterBlue = rgb(0.2, 0.5, 0.9)

@Composable
private fun AutoText(text: String, max: Dp, weight: FontWeight, color: Color = Theme.ink, modifier: Modifier = Modifier, maxLines: Int = 2) {
    val maxSp = max.fs()
    BasicText(
        text, modifier,
        style = TextStyle(color = color, fontWeight = weight, textAlign = TextAlign.Center, fontSize = maxSp, lineHeight = maxSp * 1.08f),
        maxLines = maxLines,
        autoSize = TextAutoSize.StepBased(minFontSize = maxSp * 0.5f, maxFontSize = maxSp, stepSize = maxSp * 0.05f),
    )
}

// MARK: - Felder

@Composable
fun HouseRow(houses: Int, size: Dp) {
    if (houses == 5) {
        Icon(Icons.Filled.Apartment, null, tint = hotelRed, modifier = Modifier.size(size * 1.2f))
    } else if (houses > 0) {
        Row(horizontalArrangement = Arrangement.spacedBy(size * 0.02f)) {
            repeat(houses) { Icon(Icons.Filled.Home, null, tint = houseGreen, modifier = Modifier.size(size)) }
        }
    }
}

@Composable
fun TileView(space: Space, prop: PropState, ownerColor: Color?, w: Dp, c: Dp, flipped: Boolean) {
    Box(Modifier.size(w, c).background(Theme.paper).border(0.6.dp, Theme.ink.copy(alpha = 0.75f))) {
        when (space.kind) {
            SpaceKind.STREET -> StreetContent(space, prop, w, c, flipped)
            SpaceKind.RAILWAY -> LabelTile(Icons.Filled.Tram, Theme.ink, space.city, space.price, w, c, flipped)
            SpaceKind.UTILITY -> LabelTile(
                if (space.id == 12) Icons.Filled.Bolt else Icons.Filled.WaterDrop,
                if (space.id == 12) Theme.orange else waterBlue, space.city, space.price, w, c, flipped,
            )
            SpaceKind.CHANCE -> LabelTile(Icons.Filled.QuestionMark, Theme.orange, "Chance", null, w, c, flipped, bigIcon = true)
            SpaceKind.CHANCERY -> LabelTile(Icons.Filled.AccountBalance, Theme.blue, "Kanzlei", null, w, c, flipped, bigIcon = true)
            SpaceKind.TAX -> LabelTile(Icons.Filled.Payments, rgb(0.1, 0.5, 0.3), space.city, space.tax, w, c, flipped, taxStyle = true)
            else -> Unit
        }
        if (ownerColor != null) {
            Box(Modifier.align(if (flipped) Alignment.TopCenter else Alignment.BottomCenter).fillMaxWidth().height(maxOf(2.dp, c * 0.07f)).background(ownerColor))
        }
        if (prop.mortgaged) {
            Box(Modifier.fillMaxSize().background(Color.Gray.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                Text(
                    "HYP.", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = (w * 0.2f).fs(),
                    modifier = Modifier.rotate(-20f).background(Theme.ink.copy(alpha = 0.7f)).padding(horizontal = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun StreetContent(space: Space, prop: PropState, w: Dp, c: Dp, flipped: Boolean) {
    val bar = @Composable {
        Box(Modifier.fillMaxWidth().height(c * 0.25f).background(space.group!!.color), contentAlignment = Alignment.Center) {
            HouseRow(prop.houses, c * 0.16f)
            Box(Modifier.align(if (flipped) Alignment.TopCenter else Alignment.BottomCenter).fillMaxWidth().height(0.5.dp).background(Theme.ink.copy(alpha = 0.7f)))
        }
    }
    val city = @Composable { AutoText(space.city, w * 0.19f, FontWeight.ExtraBold, modifier = Modifier.fillMaxWidth()) }
    val street = @Composable { AutoText(space.street, w * 0.145f, FontWeight.Normal, Theme.ink.copy(alpha = 0.8f), Modifier.fillMaxWidth()) }
    val price = @Composable {
        Text(Money.n(space.price), color = Theme.ink, fontSize = (w * 0.19f).fs(), fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (!flipped) {
            bar()
            Column(Modifier.weight(1f).padding(horizontal = 1.5.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) { city(); street() }
            price()
            Spacer(Modifier.height(c * 0.08f))
        } else {
            Spacer(Modifier.height(c * 0.08f))
            price()
            Column(Modifier.weight(1f).padding(horizontal = 1.5.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) { city(); street() }
            bar()
        }
    }
}

@Composable
private fun LabelTile(icon: ImageVector, iconColor: Color, title: String, price: Int?, w: Dp, c: Dp, flipped: Boolean, bigIcon: Boolean = false, taxStyle: Boolean = false) {
    val iconV = @Composable { Icon(icon, null, tint = iconColor, modifier = Modifier.size(if (bigIcon) w * 0.6f else w * 0.42f)) }
    val titleV = @Composable { AutoText(title, w * 0.15f, FontWeight.Bold, maxLines = 3, modifier = Modifier.fillMaxWidth().padding(horizontal = 1.5.dp)) }
    val priceV = @Composable {
        if (price != null) {
            Text(if (taxStyle) "zahle ${Money.n(price)}" else Money.n(price), color = Theme.ink, fontSize = (w * 0.17f).fs(), fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (!flipped) {
            Spacer(Modifier.height(c * 0.05f))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(c * 0.03f, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) { iconV(); titleV() }
            priceV()
            Spacer(Modifier.height(c * 0.08f))
        } else {
            Spacer(Modifier.height(c * 0.08f))
            priceV()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(c * 0.03f, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) { titleV(); iconV() }
            Spacer(Modifier.height(c * 0.05f))
        }
    }
}

@Composable
fun CornerTileView(space: Space, c: Dp, pot: Int) {
    Box(Modifier.size(c).border(0.8.dp, Theme.ink.copy(alpha = 0.75f)), contentAlignment = Alignment.Center) {
        when (space.kind) {
            SpaceKind.GO -> {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Theme.red, Theme.redDark))))
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(c * 0.0f)) {
                    Text("Ziehe Fr. 200 ein", color = Color.White.copy(alpha = 0.9f), fontSize = (c * 0.1f).fs(), fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text("LOS", color = Color.White, fontSize = (c * 0.32f).fs(), fontWeight = FontWeight.Black, lineHeight = (c * 0.34f).fs())
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White, modifier = Modifier.size(c * 0.24f))
                }
            }
            SpaceKind.JAIL -> {
                Box(Modifier.fillMaxSize().background(rgb(0.98, 0.62, 0.1)))
                Canvas(Modifier.size(c * 0.62f).offset(c * 0.1f, -c * 0.08f)) {
                    drawRect(Theme.paper)
                    val bw = size.width * 0.03f / 0.62f
                    val gap = size.width * 0.07f / 0.62f
                    val total = 5 * bw + 4 * gap
                    var x = (size.width - total) / 2
                    repeat(5) { drawRect(Theme.ink, Offset(x, 0f), Size(bw, size.height)); x += bw + gap }
                }
                Text(
                    "nur zu Besuch", color = Theme.ink, fontSize = (c * 0.09f).fs(), fontWeight = FontWeight.SemiBold, maxLines = 1,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = c * 0.04f),
                )
                Text(
                    "Gefängnis", color = Theme.ink, fontSize = (c * 0.11f).fs(), fontWeight = FontWeight.ExtraBold, maxLines = 1,
                    modifier = Modifier.offset(-c * 0.33f, -c * 0.05f).rotate(-90f),
                )
            }
            SpaceKind.PARKING -> {
                Box(Modifier.fillMaxSize().background(Theme.paper))
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(c * 0.03f)) {
                    Icon(Icons.Filled.DirectionsCar, null, tint = Theme.red, modifier = Modifier.size(c * 0.34f))
                    Text("Freier\nParkplatz", color = Theme.ink, fontSize = (c * 0.13f).fs(), fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, lineHeight = (c * 0.14f).fs())
                    if (pot > 0) {
                        Text(
                            "Jackpot ${Money.n(pot)}", color = Color.White, fontSize = (c * 0.1f).fs(), fontWeight = FontWeight.ExtraBold, maxLines = 1,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(Theme.red).padding(horizontal = c * 0.06f, vertical = c * 0.015f),
                        )
                    }
                }
            }
            else -> {
                Box(Modifier.fillMaxSize().background(Theme.paper))
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(c * 0.04f)) {
                    Icon(Icons.Filled.PanTool, null, tint = rgb(0.2, 0.4, 0.9), modifier = Modifier.size(c * 0.32f))
                    Text("Gehe ins\nGefängnis", color = Theme.ink, fontSize = (c * 0.13f).fs(), fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, lineHeight = (c * 0.14f).fs())
                }
            }
        }
    }
}

// MARK: - Würfel

@Composable
fun DieView(value: Int, size: Dp, rolling: Boolean) {
    val pips = when (value) {
        1 -> listOf(1 to 1)
        2 -> listOf(0 to 0, 2 to 2)
        3 -> listOf(0 to 0, 1 to 1, 2 to 2)
        4 -> listOf(0 to 0, 2 to 0, 0 to 2, 2 to 2)
        5 -> listOf(0 to 0, 2 to 0, 1 to 1, 0 to 2, 2 to 2)
        else -> listOf(0 to 0, 2 to 0, 0 to 1, 2 to 1, 0 to 2, 2 to 2)
    }
    val targetRot = if (rolling) value * 31f else listOf(-6f, 5f, -3f, 7f, -5f, 4f)[(value - 1).coerceIn(0, 5)]
    val rot by animateFloatAsState(targetRot, spring(dampingRatio = 0.5f, stiffness = 800f), label = "dieRot")
    val scale by animateFloatAsState(if (rolling) 1.12f else 1f, spring(dampingRatio = 0.6f, stiffness = 500f), label = "dieScale")
    val shape = RoundedCornerShape(size * 0.2f)
    Box(
        Modifier.size(size).graphicsLayer { rotationZ = rot; scaleX = scale; scaleY = scale }
            .shadow(size * 0.1f, shape).clip(shape)
            .background(Brush.linearGradient(listOf(Color.White, rgb(0.86, 0.86, 0.88))))
            .border(0.8.dp, Color.Black.copy(alpha = 0.25f), shape),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.width * 0.085f
            for ((px, py) in pips) {
                drawCircle(
                    if (value == 1) Theme.red else Theme.ink, r,
                    Offset(this.size.width * (0.24f + 0.26f * px), this.size.height * (0.24f + 0.26f * py)),
                )
            }
        }
    }
}

// MARK: - Brett

@Composable
fun BoardView(game: GameController, size: Dp) {
    val geo = BoardGeo(size)
    val s = game.state
    val shape = RoundedCornerShape(size * 0.012f)
    Box(Modifier.size(size).shadow(18.dp, shape).clip(shape).background(Theme.paper)) {
        // Mitte
        val inner = size - geo.c * 2
        Box(
            Modifier.offset(geo.c, geo.c).size(inner)
                .background(Brush.linearGradient(listOf(Theme.boardCenter, rgb(0.74, 0.86, 0.76))))
                .border(0.8.dp, Theme.ink.copy(alpha = 0.75f)),
        ) { CenterView(game, inner) }

        // Felder
        for (sp in Board.spaces) {
            val ctr = geo.center(sp.id)
            if (geo.isCorner(sp.id)) {
                Box(Modifier.offset(ctr.x - geo.c / 2, ctr.y - geo.c / 2)) { CornerTileView(sp, geo.c, s.pot) }
            } else {
                Box(Modifier.offset(ctr.x - geo.w / 2, ctr.y - geo.c / 2).rotate(geo.rotation(sp.id))) {
                    TileView(sp, s.props[sp.id], s.props[sp.id].owner?.let { Theme.playerColor(it) }, geo.w, geo.c, sp.id in 21..29)
                }
            }
        }

        // Figuren
        val living = s.players.filter { !it.bankrupt }
        fun posOf(id: Int) = if (id in game.shownPos.indices) game.shownPos[id] else s.players[id].position
        for (p in living) key(p.id) {
            val pos = posOf(p.id)
            val mates = living.filter { posOf(it.id) == pos }
            val idx = mates.indexOfFirst { it.id == p.id }.coerceAtLeast(0)
            val n = mates.size
            val angle = idx.toDouble() / maxOf(1, n) * 2 * Math.PI - Math.PI / 2
            val r = if (n > 1) geo.w * 0.27f else 0.dp
            val jailShift = if (pos == 10 && p.inJail) geo.c * 0.12f else 0.dp
            val ctr = geo.center(pos)
            val tokenSize = geo.w * (if (n > 2) 0.58f else 0.7f)
            val tx = ctr.x + r * cos(angle).toFloat() + jailShift
            val ty = ctr.y + r * sin(angle).toFloat() - jailShift
            val anim = spring<Dp>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
            val ax by animateDpAsState(tx, anim, label = "tx${p.id}")
            val ay by animateDpAsState(ty, anim, label = "ty${p.id}")
            TokenView(
                p, tokenSize, highlighted = p.id == s.current && s.phase != Phase.GAME_OVER,
                modifier = Modifier.offset(ax - tokenSize / 2, ay - tokenSize / 2),
            )
        }
        // Goldrand
        Canvas(Modifier.fillMaxSize()) {
            drawRoundRect(Theme.gold.copy(alpha = 0.9f), cornerRadius = CornerRadius(size.toPx() * 0.012f), style = Stroke(2.dp.toPx()))
        }
    }
}

@Composable
private fun BoxScope.Deck(label: String, icon: ImageVector, color: Color, inner: Dp, x: Float, rot: Float) {
    Box(
        Modifier.align(Alignment.TopStart)
            .offset(inner * x - inner * 0.11f, inner * 0.5f - inner * 0.075f)
            .size(inner * 0.22f, inner * 0.15f)
            .rotate(rot)
            .shadow(3.dp, RoundedCornerShape(inner * 0.02f))
            .clip(RoundedCornerShape(inner * 0.02f))
            .background(color)
            .border(1.5.dp, Color.White.copy(alpha = 0.8f), RoundedCornerShape(inner * 0.02f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(inner * 0.06f))
            Text(label, color = Color.White, fontSize = (inner * 0.034f).fs(), fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
    }
}

@Composable
fun CenterView(game: GameController, inner: Dp) {
    val s = game.state
    Box(Modifier.fillMaxSize()) {
        Deck("Chance", Icons.Filled.QuestionMark, Theme.orange, inner, 0.14f, -8f)
        Deck("Kanzlei", Icons.Filled.AccountBalance, Theme.blue, inner, 0.86f, 8f)
        Column(
            Modifier.fillMaxSize().padding(vertical = inner * 0.03f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(inner * 0.03f)) {
                SwissEmblem(inner * 0.14f)
                Column {
                    AutoText("EIDGENOSS", inner * 0.105f, FontWeight.Black, Theme.red, maxLines = 1)
                    AutoText("Das Handelsspiel der Schweiz", inner * 0.04f, FontWeight.SemiBold, Theme.ink.copy(alpha = 0.7f), maxLines = 1)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(inner * 0.05f)) {
                DieView(game.diceFace.firstOrNull() ?: 1, inner * 0.17f, game.rolling)
                DieView(game.diceFace.lastOrNull() ?: 1, inner * 0.17f, game.rolling)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(inner * 0.02f)) {
                if (s.phase == Phase.GAME_OVER) {
                    Text("Spiel beendet", color = Theme.ink, fontSize = (inner * 0.06f).fs(), fontWeight = FontWeight.Bold)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(inner * 0.02f)) {
                        TokenView(game.current, inner * 0.07f)
                        AutoText("${game.current.name} ist am Zug", inner * 0.05f, FontWeight.Bold, maxLines = 1)
                    }
                }
                AutoText(
                    s.log.lastOrNull() ?: "Viel Erfolg!", inner * 0.037f, FontWeight.Medium, Theme.ink.copy(alpha = 0.75f),
                    Modifier.width(inner * 0.84f), maxLines = 2,
                )
            }
        }
    }
}

// MARK: - Zoombar

@Composable
fun ZoomableBoard(game: GameController, size: Dp, onSelect: (Int) -> Unit) {
    val density = LocalDensity.current
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val anim = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val sizePx = with(density) { size.toPx() }
    val outerPx = with(density) { (size + 8.dp).toPx() }

    fun clamp(o: Offset, sc: Float): Offset {
        val limit = sizePx * (sc - 1) / 2
        return Offset(o.x.coerceIn(-limit, limit), o.y.coerceIn(-limit, limit))
    }

    Box(
        Modifier.size(size + 8.dp).clipToBounds()
            .pointerInput(size) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 3.2f)
                    offset = clamp(if (scale > 1f) offset + pan else Offset.Zero, scale)
                }
            }
            .pointerInput(size) {
                detectTapGestures(
                    onDoubleTap = {
                        val target = if (scale > 1.05f) 1f else 2f
                        val startScale = scale
                        val startOffset = offset
                        scope.launch {
                            anim.snapTo(0f)
                            anim.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)) {
                                scale = startScale + (target - startScale) * value
                                offset = startOffset * (1 - value)
                            }
                        }
                    },
                    onTap = { pos ->
                        val bx = (pos.x - outerPx / 2 - offset.x) / scale + sizePx / 2
                        val by = (pos.y - outerPx / 2 - offset.y) / scale + sizePx / 2
                        BoardGeo(size).hit(bx / density.density, by / density.density)?.let(onSelect)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y }) {
            BoardView(game, size)
        }
    }
}

@Suppress("unused") private val circle = CircleShape
@Suppress("unused") private fun unusedScale(m: Modifier) = m.scale(1f).fillMaxHeight()
