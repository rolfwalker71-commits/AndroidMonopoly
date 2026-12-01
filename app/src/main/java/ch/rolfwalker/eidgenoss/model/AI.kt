package ch.rolfwalker.eidgenoss.model

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
enum class Difficulty {
    EASY, NORMAL, HARD;

    val label: String get() = listOf("Leicht", "Mittel", "Schwer")[ordinal]
}

/** Computergegner: wählt die jeweils nächste Aktion für einen Spieler. */
object AI {
    data class Decision(val player: Int, val action: GameAction, val isManagement: Boolean = false)

    fun nextDecision(s: GameState, level: Difficulty, canTrade: Boolean): Decision? {
        if (s.phase == Phase.GAME_OVER) return null

        s.trade?.let { t ->
            if (!s.players[t.to].isAI) return null
            return Decision(t.to, if (evaluate(t, s, level)) GameAction.AcceptTrade else GameAction.RejectTrade)
        }

        val au = s.auction
        if (s.phase == Phase.AUCTION && au != null) {
            val q = au.turn
            if (!s.players[q].isAI) return null
            return Decision(q, auctionMove(s, au, q, level))
        }

        val p = s.current
        if (!s.players[p].isAI || s.players[p].bankrupt) return null

        return when (s.phase) {
            Phase.AWAIT_ROLL -> {
                if (s.players[p].inJail) {
                    if (s.players[p].jailCards > 0) return Decision(p, GameAction.UseJailCard)
                    val early = s.props.count { it.owner != null } < 14
                    if (early && s.players[p].cash > 200) return Decision(p, GameAction.PayJailFine)
                }
                manage(s, p, level)?.let { return Decision(p, it, true) }
                if (canTrade && level != Difficulty.EASY) {
                    proposeTrade(s, p, level)?.let { return Decision(p, GameAction.ProposeTrade(it), true) }
                }
                Decision(p, GameAction.Roll)
            }
            Phase.TURN_END -> {
                manage(s, p, level)?.let { return Decision(p, it, true) }
                Decision(p, GameAction.EndTurn)
            }
            Phase.BUY_DECISION -> {
                val sp = Board.spaces[s.players[p].position]
                val reserve = intArrayOf(150, 100, 60)[level.ordinal]
                val wants = s.players[p].cash >= sp.price + reserve ||
                    (s.players[p].cash >= sp.price && completesGroup(s, p, sp))
                Decision(p, if (wants) GameAction.Buy else GameAction.DeclineBuy)
            }
            Phase.DEBT -> {
                if (s.players[p].cash >= s.debtOwed) return Decision(p, GameAction.SettleDebt)
                s.raiseCandidate(p)?.let { return Decision(p, it, true) }
                Decision(p, GameAction.DeclareBankruptcy)
            }
            Phase.AUCTION, Phase.GAME_OVER -> null
        }
    }

    // MARK: Verwalten

    fun manage(s: GameState, p: Int, level: Difficulty): GameAction? {
        val cash = s.players[p].cash
        val reserve = intArrayOf(350, 220, 120)[level.ordinal]

        // Hypotheken zurückzahlen, wenn genug Geld da ist
        val mortgaged = s.ownedBy(p).filter { s.props[it].mortgaged }
        val top = mortgaged.maxByOrNull { Board.spaces[it].price }
        if (top != null && cash - Board.spaces[top].unmortgageCost >= reserve + 200 && s.canUnmortgage(top, p)) {
            return GameAction.Unmortgage(top)
        }

        // Bauen: günstigste Ausbaustufe zuerst, gleichmässig
        var bestId: Int? = null
        var bestScore = 0.0
        for (id in s.ownedBy(p)) {
            if (!s.canBuild(id, p)) continue
            val sp = Board.spaces[id]
            if (cash - sp.houseCost < reserve) continue
            val h = s.props[id].houses
            val gain = (sp.rents[minOf(5, h + 1)] - sp.rents[h]).toDouble() / sp.houseCost
            if (bestId == null || gain > bestScore) { bestId = id; bestScore = gain }
        }
        return bestId?.let { GameAction.Build(it) }
    }

    // MARK: Kaufen und Bieten

    fun completesGroup(s: GameState, p: Int, sp: Space): Boolean {
        val g = sp.group
        if (g == null) {
            if (sp.kind == SpaceKind.RAILWAY) return Board.railways.count { s.props[it].owner == p } >= 2
            return false
        }
        return g.members.filter { it != sp.id }.all { s.props[it].owner == p }
    }

    fun blocksOpponent(s: GameState, p: Int, sp: Space): Boolean {
        val g = sp.group ?: return false
        val others = g.members.filter { it != sp.id }
        val o = s.props[others[0]].owner ?: return false
        if (o == p) return false
        return others.all { s.props[it].owner == o }
    }

    fun value(s: GameState, p: Int, sp: Space, level: Difficulty): Int {
        var v = sp.price * doubleArrayOf(0.7, 0.95, 1.1)[level.ordinal]
        if (completesGroup(s, p, sp)) v += sp.price * 0.7
        if (blocksOpponent(s, p, sp)) v += sp.price * 0.45
        if (sp.kind == SpaceKind.RAILWAY) v += sp.price * 0.15
        val owned = sp.group?.let { g -> g.members.count { s.props[it].owner == p } } ?: 0
        v += owned * sp.price * 0.12
        return v.toInt()
    }

    fun auctionMove(s: GameState, au: AuctionState, q: Int, level: Difficulty): GameAction {
        val sp = Board.spaces[au.space]
        val limit = minOf(value(s, q, sp, level), s.players[q].cash - 20)
        val step = maxOf(10, (sp.price / 20 / 10) * 10)
        val bid = au.highBid + if (au.highBid == 0) maxOf(10, sp.price / 10) else step
        if (au.highBidder != q && bid <= limit) return GameAction.Bid(bid)
        return GameAction.FoldAuction
    }

    // MARK: Tauschhandel

    fun propValue(s: GameState, id: Int, gainer: Int, giver: Int): Double {
        val sp = Board.spaces[id]
        var v = sp.price.toDouble()
        if (s.props[id].mortgaged) v *= 0.6
        val g = sp.group
        if (g != null) {
            val others = g.members.filter { it != id }
            if (others.all { s.props[it].owner == gainer }) v += sp.price * 1.0
            val ownedByGiver = others.count { s.props[it].owner == giver }
            if (ownedByGiver == others.size - 1 && ownedByGiver > 0) v += sp.price * 0.25
        }
        return v
    }

    /** Bewertet ein Angebot aus Sicht des Empfängers. */
    fun evaluate(t: TradeOffer, s: GameState, level: Difficulty): Boolean {
        val me = t.to
        val other = t.from
        var receive = t.giveCash.toDouble()
        for (id in t.giveProps) receive += propValue(s, id, me, other)
        var give = t.wantCash.toDouble()
        for (id in t.wantProps) {
            give += propValue(s, id, other, me)
            // Gibt die KI das Monopol eines Gegners frei, wird es teuer.
            val g = Board.spaces[id].group
            if (g != null && g.members.filter { it != id }.all { s.props[it].owner == other }) {
                give += Board.spaces[id].price * doubleArrayOf(0.8, 1.2, 1.8)[level.ordinal]
            }
        }
        val margin = doubleArrayOf(1.0, 1.1, 1.25)[level.ordinal]
        return receive >= give * margin && receive > 0
    }

    /** Versucht, Grundstücke einer Farbgruppe zusammenzuführen – bevorzugt das letzte fehlende. */
    fun proposeTrade(s: GameState, p: Int, level: Difficulty): TradeOffer? {
        val cash = s.players[p].cash
        var bestScore = 0.0
        var best: TradeOffer? = null
        for (g in ColorGroup.entries) {
            val members = g.members
            val mine = members.filter { s.props[it].owner == p }
            if (mine.isEmpty() || mine.size >= members.size) continue
            val completes = mine.size == members.size - 1
            for (m in members) {
                if (s.props[m].owner == p) continue
                val q = s.props[m].owner ?: continue
                if (!s.isTradable(m, q)) continue
                // Menschen werden nur mit Angeboten behelligt, die ein Monopol vervollständigen.
                if (!(completes || s.players[q].isAI)) continue
                val price = Board.spaces[m].price
                val factor = if (completes) (if (level == Difficulty.HARD) 2.4 else 2.7)
                else (if (level == Difficulty.HARD) 1.5 else 1.35)
                val wanted = (price * factor / 10).roundToInt() * 10
                val offer = minOf(wanted, ((cash - 120) / 10) * 10)
                if (offer < (price * 1.1).toInt()) continue
                val score = mine.size.toDouble() / members.size + if (completes) 1 else 0
                val t = TradeOffer(from = p, to = q, giveCash = offer, wantProps = listOf(m))
                if (s.validTrade(t) && (best == null || score > bestScore)) { best = t; bestScore = score }
            }
        }
        return best
    }
}
