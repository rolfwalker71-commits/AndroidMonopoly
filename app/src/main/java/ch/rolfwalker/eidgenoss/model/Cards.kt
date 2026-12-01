package ch.rolfwalker.eidgenoss.model

sealed interface CardEffect {
    data class Gain(val n: Int) : CardEffect
    data class Pay(val n: Int) : CardEffect
    data class MoveTo(val target: Int) : CardEffect
    data class MoveBack(val n: Int) : CardEffect
    data object ToJail : CardEffect
    data object JailFree : CardEffect
    data class Repairs(val house: Int, val hotel: Int) : CardEffect
    data class CollectFromEach(val n: Int) : CardEffect
    data object NearestRailway : CardEffect
    data object NearestUtility : CardEffect
}

data class Card(val text: String, val effect: CardEffect)

object Cards {
    val chance: List<Card> = listOf(
        Card("Rücke vor bis auf Los. Ziehe Fr. 200 ein.", CardEffect.MoveTo(0)),
        Card("Rücke vor bis zum Paradeplatz in Zürich.", CardEffect.MoveTo(39)),
        Card("Rücke vor zur Bahnhofstrasse in Freiburg. Kommst du über Los, ziehst du Fr. 200 ein.", CardEffect.MoveTo(18)),
        Card("Reise nach Lugano an die Via Nassa. Kommst du über Los, ziehst du Fr. 200 ein.", CardEffect.MoveTo(14)),
        Card("Fahre mit der Vereinigten Privatbahnen. Kommst du über Los, ziehst du Fr. 200 ein.", CardEffect.MoveTo(5)),
        Card("Rücke vor zur nächsten Bahngesellschaft. Gehört sie jemandem, zahlst du die doppelte Miete.", CardEffect.NearestRailway),
        Card("Rücke vor zur nächsten Bahngesellschaft. Gehört sie jemandem, zahlst du die doppelte Miete.", CardEffect.NearestRailway),
        Card("Rücke vor zum nächsten Werk. Gehört es jemandem, zahlst du das Zehnfache der Augenzahl.", CardEffect.NearestUtility),
        Card("Die Bank zahlt dir eine Dividende von Fr. 50.", CardEffect.Gain(50)),
        Card("Du kommst aus dem Gefängnis frei. Diese Karte kannst du behalten, bis du sie brauchst.", CardEffect.JailFree),
        Card("Gehe drei Felder zurück.", CardEffect.MoveBack(3)),
        Card("Gehe direkt ins Gefängnis. Gehe nicht über Los, ziehe nicht Fr. 200 ein.", CardEffect.ToJail),
        Card("Allgemeine Reparaturen an deinen Häusern: Zahle Fr. 25 pro Haus und Fr. 100 pro Hotel.", CardEffect.Repairs(25, 100)),
        Card("Busse für zu schnelles Fahren auf der Autobahn: Zahle Fr. 15.", CardEffect.Pay(15)),
        Card("Dein Bausparvertrag wird fällig. Du erhältst Fr. 150.", CardEffect.Gain(150)),
        Card("Du gewinnst einen Kreuzworträtsel-Wettbewerb. Ziehe Fr. 100 ein.", CardEffect.Gain(100)),
    )

    val chancery: List<Card> = listOf(
        Card("Rücke vor bis auf Los. Ziehe Fr. 200 ein.", CardEffect.MoveTo(0)),
        Card("Irrtum der Bank zu deinen Gunsten. Ziehe Fr. 200 ein.", CardEffect.Gain(200)),
        Card("Arztkosten: Zahle Fr. 50.", CardEffect.Pay(50)),
        Card("Aus dem Verkauf von Aktien erhältst du Fr. 50.", CardEffect.Gain(50)),
        Card("Du kommst aus dem Gefängnis frei. Diese Karte kannst du behalten, bis du sie brauchst.", CardEffect.JailFree),
        Card("Gehe direkt ins Gefängnis. Gehe nicht über Los, ziehe nicht Fr. 200 ein.", CardEffect.ToJail),
        Card("Die Ferienkasse wird ausbezahlt: Du erhältst Fr. 100.", CardEffect.Gain(100)),
        Card("Steuerrückerstattung: Du erhältst Fr. 20.", CardEffect.Gain(20)),
        Card("Du hast Geburtstag. Jeder Mitspieler schenkt dir Fr. 10.", CardEffect.CollectFromEach(10)),
        Card("Deine Lebensversicherung wird fällig. Du erhältst Fr. 100.", CardEffect.Gain(100)),
        Card("Spitalrechnung: Zahle Fr. 100.", CardEffect.Pay(100)),
        Card("Schulgeld: Zahle Fr. 50.", CardEffect.Pay(50)),
        Card("Beratungshonorar: Du erhältst Fr. 25.", CardEffect.Gain(25)),
        Card("Strassenreparaturen: Zahle Fr. 40 pro Haus und Fr. 115 pro Hotel.", CardEffect.Repairs(40, 115)),
        Card("Du gewinnst den zweiten Preis im Schönheitswettbewerb. Ziehe Fr. 10 ein.", CardEffect.Gain(10)),
        Card("Du erbst Fr. 100.", CardEffect.Gain(100)),
    )

    val chanceJail = chance.indexOfFirst { it.effect == CardEffect.JailFree }
    val chanceryJail = chancery.indexOfFirst { it.effect == CardEffect.JailFree }
}
