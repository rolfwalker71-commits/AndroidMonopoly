package ch.rolfwalker.eidgenoss.model

import kotlinx.serialization.Serializable

/** Farbgruppen der Strassen (Schweizer Ausgabe: 8 Gruppen wie im Original). */
@Serializable
enum class ColorGroup {
    BROWN, LIGHT_BLUE, PURPLE, ORANGE, RED, YELLOW, GREEN, DARK_BLUE;

    /** Kosten pro Haus (Hotel = 4 Häuser + ein weiteres Haus-Preis). */
    val houseCost: Int get() = intArrayOf(50, 50, 100, 100, 150, 150, 200, 200)[ordinal]

    val members: List<Int> get() = MEMBERS[ordinal]

    companion object {
        private val MEMBERS: List<List<Int>> by lazy {
            entries.map { g -> Board.spaces.filter { it.group == g }.map { it.id } }
        }
    }
}

@Serializable
enum class SpaceKind { GO, STREET, RAILWAY, UTILITY, CHANCE, CHANCERY, TAX, JAIL, PARKING, GO_TO_JAIL }

data class Space(
    val id: Int,
    val kind: SpaceKind,
    val city: String,
    val street: String,
    val price: Int,
    val group: ColorGroup?,
    val rents: List<Int>,
    val tax: Int,
) {
    val name: String get() = if (kind == SpaceKind.STREET) "$city, $street" else city
    val isOwnable: Boolean get() = kind == SpaceKind.STREET || kind == SpaceKind.RAILWAY || kind == SpaceKind.UTILITY
    val mortgageValue: Int get() = price / 2
    val unmortgageCost: Int get() = kotlin.math.ceil(mortgageValue * 1.1).toInt()
    val houseCost: Int get() = group?.houseCost ?: 0
}

object Board {
    val railways = listOf(5, 15, 25, 35)
    val utilities = listOf(12, 28)

    fun rentTable(price: Int, second: Boolean): List<Int> = when (price) {
        60 -> if (second) listOf(4, 20, 60, 180, 320, 450) else listOf(2, 10, 30, 90, 160, 250)
        100 -> listOf(6, 30, 90, 270, 400, 550)
        120 -> listOf(8, 40, 100, 300, 450, 600)
        140 -> listOf(10, 50, 150, 450, 625, 750)
        160 -> listOf(12, 60, 180, 500, 700, 900)
        180 -> listOf(14, 70, 200, 550, 750, 950)
        200 -> listOf(16, 80, 220, 600, 800, 1000)
        220 -> listOf(18, 90, 250, 700, 875, 1050)
        240 -> listOf(20, 100, 300, 750, 925, 1100)
        260 -> listOf(22, 110, 330, 800, 975, 1150)
        280 -> listOf(24, 120, 360, 850, 1025, 1200)
        300 -> listOf(26, 130, 390, 900, 1100, 1275)
        320 -> listOf(28, 150, 450, 1000, 1200, 1400)
        350 -> listOf(35, 175, 500, 1100, 1300, 1500)
        else -> listOf(50, 200, 600, 1400, 1700, 2000)
    }

    private fun street(id: Int, city: String, street: String, price: Int, g: ColorGroup, second: Boolean = false) =
        Space(id, SpaceKind.STREET, city, street, price, g, rentTable(price, second), 0)

    private fun special(id: Int, kind: SpaceKind, name: String, price: Int = 0, tax: Int = 0) =
        Space(id, kind, name, "", price, null, emptyList(), tax)

    /** Die 40 Felder der klassischen Schweizer Ausgabe. */
    val spaces: List<Space> = listOf(
        special(0, SpaceKind.GO, "Los"),
        street(1, "Chur", "Kornplatz", 60, ColorGroup.BROWN),
        special(2, SpaceKind.CHANCERY, "Kanzlei"),
        street(3, "Schaffhausen", "Vordergasse", 60, ColorGroup.BROWN, second = true),
        special(4, SpaceKind.TAX, "Einkommens-Steuer", tax = 200),
        special(5, SpaceKind.RAILWAY, "Vereinigte Privatbahnen", price = 200),
        street(6, "Aarau", "Rathausplatz", 100, ColorGroup.LIGHT_BLUE),
        special(7, SpaceKind.CHANCE, "Chance"),
        street(8, "Neuenburg", "Place Pury", 100, ColorGroup.LIGHT_BLUE),
        street(9, "Thun", "Hauptgasse", 120, ColorGroup.LIGHT_BLUE),
        special(10, SpaceKind.JAIL, "Gefängnis"),
        street(11, "Basel", "Steinen-Vorstadt", 140, ColorGroup.PURPLE),
        special(12, SpaceKind.UTILITY, "Elektrizitätswerke", price = 150),
        street(13, "Solothurn", "Hauptgasse", 140, ColorGroup.PURPLE),
        street(14, "Lugano", "Via Nassa", 160, ColorGroup.PURPLE),
        special(15, SpaceKind.RAILWAY, "Vereinigte Bergbahnen AG", price = 200),
        street(16, "Biel", "Nidaugasse", 180, ColorGroup.ORANGE),
        special(17, SpaceKind.CHANCERY, "Kanzlei"),
        street(18, "Freiburg", "Bahnhofstrasse", 180, ColorGroup.ORANGE),
        street(19, "La Chaux-de-Fonds", "Avenue L. Robert", 200, ColorGroup.ORANGE),
        special(20, SpaceKind.PARKING, "Freier Parkplatz"),
        street(21, "Winterthur", "Bahnhofplatz", 220, ColorGroup.RED),
        special(22, SpaceKind.CHANCE, "Chance"),
        street(23, "St. Gallen", "Marktplatz", 220, ColorGroup.RED),
        street(24, "Bern", "Bundesplatz", 240, ColorGroup.RED),
        special(25, SpaceKind.RAILWAY, "Überlandbahnen", price = 200),
        street(26, "Luzern", "Weggisgasse", 260, ColorGroup.YELLOW),
        street(27, "Zürich", "Rennweg", 260, ColorGroup.YELLOW),
        special(28, SpaceKind.UTILITY, "Wasserwerke", price = 150),
        street(29, "Lausanne", "Rue de Bourg", 280, ColorGroup.YELLOW),
        special(30, SpaceKind.GO_TO_JAIL, "Gehe ins Gefängnis"),
        street(31, "Basel", "Freie Strasse", 300, ColorGroup.GREEN),
        street(32, "Genf", "Rue de la Croix-d'Or", 300, ColorGroup.GREEN),
        special(33, SpaceKind.CHANCERY, "Kanzlei"),
        street(34, "Bern", "Spitalgasse", 320, ColorGroup.GREEN),
        special(35, SpaceKind.RAILWAY, "Vereinigte Schwebebahnen AG", price = 200),
        special(36, SpaceKind.CHANCE, "Chance"),
        street(37, "Lausanne", "Place St. François", 350, ColorGroup.DARK_BLUE),
        special(38, SpaceKind.TAX, "Nachsteuer", tax = 100),
        street(39, "Zürich", "Paradeplatz", 400, ColorGroup.DARK_BLUE),
    )
}

/** Beträge im Schweizer Format (de-CH): Tausendertrennzeichen ’, Präfix «Fr.». */
object Money {
    fun n(v: Int): String {
        val neg = v < 0
        val digits = kotlin.math.abs(v.toLong()).toString()
        val sb = StringBuilder()
        for ((i, c) in digits.withIndex()) {
            if (i > 0 && (digits.length - i) % 3 == 0) sb.append('’')
            sb.append(c)
        }
        return (if (neg) "-" else "") + sb
    }

    fun s(v: Int): String = "Fr. " + n(v)
}

object Tokens {
    val emoji = listOf("🐄", "⛰️", "🧀", "⌚️", "🍫", "🚋", "🔔", "🐐")
    val names = listOf("Kuh", "Berg", "Käse", "Uhr", "Schoggi", "Tram", "Glocke", "Steinbock")
    val aiNames = listOf("Heidi", "Ueli", "Vreni", "Sepp", "Trudi", "Beat", "Lisbeth", "Köbi")
}
