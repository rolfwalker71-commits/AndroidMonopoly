package ch.rolfwalker.eidgenoss.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Player(
    var id: Int,
    var name: String,
    var token: Int,
    var isAI: Boolean,
    var cash: Int = GameState.START_CASH,
    var position: Int = 0,
    var inJail: Boolean = false,
    var jailTurns: Int = 0,
    var jailCards: Int = 0,
    var bankrupt: Boolean = false,
)

@Serializable
data class PropState(
    var owner: Int? = null,
    var houses: Int = 0,        // 0…4 Häuser, 5 = Hotel
    var mortgaged: Boolean = false,
)

@Serializable
data class AuctionState(
    var space: Int,
    var highBid: Int = 0,
    var highBidder: Int? = null,
    var active: MutableList<Int>,
    var turn: Int,
)

@Serializable
data class TradeOffer(
    val from: Int,
    val to: Int,
    val giveCash: Int = 0,
    val giveProps: List<Int> = emptyList(),
    val wantCash: Int = 0,
    val wantProps: List<Int> = emptyList(),
)

@Serializable
enum class Phase { AWAIT_ROLL, BUY_DECISION, AUCTION, TURN_END, DEBT, GAME_OVER }

@Serializable
enum class EventKind { ROLL, MOVE, TELEPORT, CASH, BUY, BUILD, JAIL, FREE, CARD, BANKRUPT, WIN, MORTGAGE, TRADE, TURN, INFO }

@Serializable
data class GameEvent(
    val id: Int,
    val kind: EventKind,
    val player: Int,
    val a: Int = 0,
    val b: Int = 0,
    val text: String = "",
)

@Serializable
sealed interface GameAction {
    @Serializable @SerialName("roll") data object Roll : GameAction
    @Serializable @SerialName("buy") data object Buy : GameAction
    @Serializable @SerialName("declineBuy") data object DeclineBuy : GameAction
    @Serializable @SerialName("bid") data class Bid(val amount: Int) : GameAction
    @Serializable @SerialName("foldAuction") data object FoldAuction : GameAction
    @Serializable @SerialName("endTurn") data object EndTurn : GameAction
    @Serializable @SerialName("build") data class Build(val id: Int) : GameAction
    @Serializable @SerialName("sellBuilding") data class SellBuilding(val id: Int) : GameAction
    @Serializable @SerialName("mortgage") data class Mortgage(val id: Int) : GameAction
    @Serializable @SerialName("unmortgage") data class Unmortgage(val id: Int) : GameAction
    @Serializable @SerialName("payJailFine") data object PayJailFine : GameAction
    @Serializable @SerialName("useJailCard") data object UseJailCard : GameAction
    @Serializable @SerialName("settleDebt") data object SettleDebt : GameAction
    @Serializable @SerialName("declareBankruptcy") data object DeclareBankruptcy : GameAction
    @Serializable @SerialName("proposeTrade") data class ProposeTrade(val offer: TradeOffer) : GameAction
    @Serializable @SerialName("acceptTrade") data object AcceptTrade : GameAction
    @Serializable @SerialName("rejectTrade") data object RejectTrade : GameAction
}

/** Wählbare Hausregeln (werden beim Spielstart festgelegt). */
@Serializable
data class HouseRules(
    val startCash: Int = 1500,
    val goBonus: Int = 200,
    val jackpot: Boolean = false,      // Steuern und Bussen landen auf «Freier Parkplatz»
    val auctions: Boolean = true,      // Nicht gekaufte Grundstücke werden versteigert
    val roundLimit: Int = 0,           // 0 = unbegrenzt; sonst gewinnt nach X Runden das grösste Vermögen
) {
    val isDefault: Boolean get() = this == HouseRules()

    val summary: List<String>
        get() = buildList {
            if (startCash != 1500) add("Startkapital ${Money.s(startCash)}")
            if (goBonus != 200) add("Los-Bonus ${Money.s(goBonus)}")
            if (jackpot) add("Parkplatz-Jackpot")
            if (!auctions) add("Keine Versteigerungen")
            if (roundLimit > 0) add("Limit $roundLimit Runden")
        }
}

@Serializable
class GameState(
    var players: MutableList<Player>,
    var props: MutableList<PropState> = MutableList(40) { PropState() },
    var current: Int = 0,
    var phase: Phase = Phase.AWAIT_ROLL,
    var dice: List<Int> = listOf(1, 1),
    var doublesCount: Int = 0,
    var rolledDoubles: Boolean = false,
    var chanceDeck: MutableList<Int> = Cards.chance.indices.shuffled().toMutableList(),
    var chanceryDeck: MutableList<Int> = Cards.chancery.indices.shuffled().toMutableList(),
    var housesLeft: Int = 32,
    var hotelsLeft: Int = 12,
    var auction: AuctionState? = null,
    var trade: TradeOffer? = null,
    var debtOwed: Int = 0,
    var debtCreditor: Int? = null,
    var resumePhase: Phase = Phase.TURN_END,
    var cardRailDouble: Boolean = false,
    var cardUtility10: Boolean = false,
    var events: MutableList<GameEvent> = mutableListOf(),
    var nextEventID: Int = 1,
    var log: MutableList<String> = mutableListOf(),
    var winner: Int? = null,
    var turnNumber: Int = 1,
    var rules: HouseRules = HouseRules(),
    var pot: Int = 0,
) {
    companion object {
        const val START_CASH = 1500
        const val JAIL_FINE = 50

        fun create(players: List<Player>, rules: HouseRules = HouseRules()): GameState =
            GameState(players = players.map { it.copy(cash = rules.startCash) }.toMutableList(), rules = rules)
    }

    val diceTotal: Int get() = dice.sum()
    val alive: List<Player> get() = players.filter { !it.bankrupt }

    /** Tiefe Kopie (Wertsemantik wie im Swift-Original). */
    fun copy(): GameState = GameState(
        players = players.map { it.copy() }.toMutableList(),
        props = props.map { it.copy() }.toMutableList(),
        current = current, phase = phase, dice = dice.toList(), doublesCount = doublesCount,
        rolledDoubles = rolledDoubles, chanceDeck = chanceDeck.toMutableList(),
        chanceryDeck = chanceryDeck.toMutableList(), housesLeft = housesLeft, hotelsLeft = hotelsLeft,
        auction = auction?.let { it.copy(active = it.active.toMutableList()) }, trade = trade,
        debtOwed = debtOwed, debtCreditor = debtCreditor, resumePhase = resumePhase,
        cardRailDouble = cardRailDouble, cardUtility10 = cardUtility10, events = events.toMutableList(),
        nextEventID = nextEventID, log = log.toMutableList(), winner = winner, turnNumber = turnNumber,
        rules = rules, pot = pot,
    )

    // Ereignisse

    fun emit(kind: EventKind, player: Int, a: Int = 0, b: Int = 0, text: String = "") {
        events.add(GameEvent(nextEventID, kind, player, a, b, text))
        nextEventID += 1
        if (events.size > 40) repeat(events.size - 40) { events.removeAt(0) }
        if (text.isNotEmpty() && kind != EventKind.CASH && kind != EventKind.CARD) log(text)
    }

    fun adjust(p: Int, delta: Int, text: String = "") {
        players[p].cash += delta
        emit(EventKind.CASH, p, a = delta)
        if (text.isNotEmpty()) log(text)
    }

    fun log(text: String) {
        log.add(text)
        if (log.size > 80) repeat(log.size - 80) { log.removeAt(0) }
    }

    fun name(p: Int): String = players[p].name
}
