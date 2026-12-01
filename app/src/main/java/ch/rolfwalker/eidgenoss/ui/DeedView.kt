package ch.rolfwalker.eidgenoss.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Tram
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.eidgenoss.model.ColorGroup
import ch.rolfwalker.eidgenoss.model.Money
import ch.rolfwalker.eidgenoss.model.Space
import ch.rolfwalker.eidgenoss.model.SpaceKind

/** Grundbuchkarte (Besitzkarte) eines Feldes. */
@Composable
fun DeedView(space: Space, width: Dp = 240.dp) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier.width(width).shadow(10.dp, shape).clip(shape).background(Theme.paper)
            .border(1.5.dp, Theme.ink.copy(alpha = 0.8f), shape),
    ) {
        Header(space)
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) { Body(space) }
    }
}

private fun contrast(g: ColorGroup): Color = if (g == ColorGroup.YELLOW || g == ColorGroup.LIGHT_BLUE) Theme.ink else Color.White

@Composable
private fun Header(space: Space) {
    when (space.kind) {
        SpaceKind.STREET -> {
            val g = space.group!!
            val fg = contrast(g)
            Column(Modifier.fillMaxWidth().background(g.color).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                T("GRUNDSTÜCK", 10.sp, FontWeight.Bold, fg.copy(alpha = 0.75f), letterSpacing = 1.5.sp)
                T(space.city, 20.sp, FontWeight.Black, fg, align = TextAlign.Center)
                T(space.street, 14.sp, FontWeight.SemiBold, fg, align = TextAlign.Center)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Theme.ink.copy(alpha = 0.7f)))
        }
        SpaceKind.RAILWAY -> Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(Icons.Filled.Tram, null, tint = Theme.ink, modifier = Modifier.size(30.dp))
            T(space.city, 16.sp, FontWeight.ExtraBold, Theme.ink, align = TextAlign.Center)
        }
        else -> Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(
                if (space.id == 12) Icons.Filled.Bolt else Icons.Filled.WaterDrop, null,
                tint = if (space.id == 12) Theme.orange else rgb(0.2, 0.5, 0.9), modifier = Modifier.size(30.dp),
            )
            T(space.city, 16.sp, FontWeight.ExtraBold, Theme.ink)
        }
    }
}

@Composable
private fun DeedRow(l: String, v: String, bold: Boolean = false, small: Boolean = false) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        T(l, if (small) 11.sp else 13.sp, if (bold) FontWeight.Bold else FontWeight.Normal, Theme.ink, Modifier.weight(1f))
        Spacer(Modifier.width(6.dp))
        T(v, if (small) 11.sp else 13.sp, if (bold) FontWeight.Bold else FontWeight.SemiBold, Theme.ink)
    }
}

@Composable
private fun Div() = HorizontalDivider(color = Theme.ink.copy(alpha = 0.6f))

@Composable
private fun Body(space: Space) {
    when (space.kind) {
        SpaceKind.STREET -> {
            DeedRow("Miete", Money.s(space.rents[0]), bold = true)
            DeedRow("Mit allen Grundstücken der Farbe", Money.s(space.rents[0] * 2), small = true)
            DeedRow("Mit 1 Haus", Money.s(space.rents[1]))
            DeedRow("Mit 2 Häusern", Money.s(space.rents[2]))
            DeedRow("Mit 3 Häusern", Money.s(space.rents[3]))
            DeedRow("Mit 4 Häusern", Money.s(space.rents[4]))
            DeedRow("Mit Hotel", Money.s(space.rents[5]), bold = true)
            Div()
            DeedRow("Haus kostet", Money.s(space.houseCost), small = true)
            DeedRow("Hotel kostet", Money.s(space.houseCost) + " + 4 Häuser", small = true)
            DeedRow("Hypothekarwert", Money.s(space.mortgageValue), small = true)
        }
        SpaceKind.RAILWAY -> {
            DeedRow("Miete", Money.s(25), bold = true)
            DeedRow("Mit 2 Bahnen", Money.s(50))
            DeedRow("Mit 3 Bahnen", Money.s(100))
            DeedRow("Mit 4 Bahnen", Money.s(200))
            Div()
            DeedRow("Hypothekarwert", Money.s(space.mortgageValue), small = true)
        }
        else -> {
            T("Besitzt du ein Werk, beträgt die Miete das 4-Fache der gewürfelten Augenzahl.", 12.sp, color = Theme.ink, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            T("Besitzt du beide Werke, das 10-Fache.", 12.sp, color = Theme.ink, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Div()
            DeedRow("Hypothekarwert", Money.s(space.mortgageValue), small = true)
        }
    }
    Div()
    DeedRow("Kaufpreis", Money.s(space.price), bold = true)
}
