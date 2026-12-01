package ch.rolfwalker.eidgenoss.model

import kotlin.math.abs
import kotlin.math.roundToInt

data class Danger(
    val id: Int,          // Feld
    val steps: Int,
    val rent: Int,
    val chance: Double,   // Wahrscheinlichkeit, dieses Feld mit dem nächsten Wurf zu erreichen
    val owner: Int,
) {
    val expected: Double get() = rent * chance
}

data class GroupStatus(val group: ColorGroup, val owners: List<Int?>) {
    /** Spieler, dem nur noch ein Grundstück zum Monopol fehlt */
    val nearMonopoly: Int?
        get() {
            val counts = owners.filterNotNull().groupingBy { it }.eachCount()
            return counts.entries.firstOrNull { it.value == owners.size - 1 }?.key
        }

    val monopoly: Int?
        get() {
            val f = owners.firstOrNull() ?: return null
            return if (owners.all { it == f }) f else null
        }
}

/** Berechnungen für die Spielhilfen (Risiko, Farbgruppen, Vermögen). */
object PlayAids {
    /** Fremde Grundstücke, die mit dem nächsten Wurf erreichbar sind, nach erwartetem Schaden sortiert. */
    fun dangers(s: GameState, p: Int): List<Danger> {
        val pos = s.players[p].position
        val out = mutableListOf<Danger>()
        for (steps in 2..12) {
            val id = (pos + steps) % 40
            val o = s.props[id].owner
            if (!Board.spaces[id].isOwnable || o == null || o == p || s.props[id].mortgaged) continue
            val chance = (6 - abs(steps - 7)).toDouble() / 36
            out.add(Danger(id, steps, s.rent(id, diceSum = 7), chance, o))
        }
        return out.sortedByDescending { it.expected }
    }

    fun expectedRent(s: GameState, p: Int): Int = dangers(s, p).sumOf { it.expected }.roundToInt()

    fun groups(s: GameState): List<GroupStatus> =
        ColorGroup.entries.map { g -> GroupStatus(g, g.members.map { s.props[it].owner }) }

    /** Schwerwiegendste Warnung als Einzeiler, falls ein teures Feld in Reichweite liegt. */
    fun warning(s: GameState, p: Int): String? {
        val d = dangers(s, p).firstOrNull { it.rent >= 100 || it.rent > s.players[p].cash * 0.25 } ?: return null
        return "In Reichweite: ${Board.spaces[d.id].name} (${Money.s(d.rent)}, ${(d.chance * 100).roundToInt()} %)"
    }
}
