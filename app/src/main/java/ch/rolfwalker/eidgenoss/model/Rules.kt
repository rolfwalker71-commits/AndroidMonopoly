package ch.rolfwalker.eidgenoss.model

import kotlin.random.Random

// MARK: - Abfragen

fun GameState.ownedBy(p: Int): List<Int> = (0 until 40).filter { props[it].owner == p }

fun GameState.ownsFullGroup(p: Int, g: ColorGroup): Boolean = g.members.all { props[it].owner == p }

fun GameState.groupHasBuildings(g: ColorGroup): Boolean = g.members.any { props[it].houses > 0 }

fun GameState.groupHasMortgage(g: ColorGroup): Boolean = g.members.any { props[it].mortgaged }

/** Miete für ein Feld; [diceSum] erlaubt Hochrechnungen mit angenommener Augenzahl. */
fun GameState.rent(id: Int, diceSum: Int = diceTotal): Int {
    val sp = Board.spaces[id]
    val owner = props[id].owner ?: return 0
    return when (sp.kind) {
        SpaceKind.STREET -> {
            val h = props[id].houses
            when {
                h > 0 -> sp.rents[h]
                sp.group != null && ownsFullGroup(owner, sp.group) -> sp.rents[0] * 2
                else -> sp.rents[0]
            }
        }
        SpaceKind.RAILWAY -> {
            val n = Board.railways.count { props[it].owner == owner }
            val base = intArrayOf(25, 50, 100, 200)[maxOf(0, n - 1)]
            if (cardRailDouble) base * 2 else base
        }
        SpaceKind.UTILITY -> {
            val n = Board.utilities.count { props[it].owner == owner }
            val mult = if (cardUtility10) 10 else if (n >= 2) 10 else 4
            diceSum * mult
        }
        else -> 0
    }
}

/** Geld, das ein Spieler durch Verkauf aller Gebäude und Hypotheken maximal beschaffen kann. */
fun GameState.liquidation(p: Int): Int {
    var total = players[p].cash
    for (i in ownedBy(p)) {
        val sp = Board.spaces[i]
        total += props[i].houses * (sp.houseCost / 2)
        if (!props[i].mortgaged) total += sp.mortgageValue
    }
    return total
}

/** Gesamtvermögen: Bargeld, Grundstücke (verpfändet: halber Preis) und Gebäude. */
fun GameState.netWorth(p: Int): Int {
    var total = players[p].cash
    for (i in ownedBy(p)) {
        val sp = Board.spaces[i]
        total += if (props[i].mortgaged) sp.mortgageValue else sp.price
        total += props[i].houses * sp.houseCost
    }
    return total
}

fun GameState.canManage(p: Int): Boolean =
    p == current && (phase == Phase.AWAIT_ROLL || phase == Phase.TURN_END || phase == Phase.DEBT) && trade == null

fun GameState.canBuild(id: Int, p: Int): Boolean {
    if (!canManage(p) || phase == Phase.DEBT) return false
    val sp = Board.spaces[id]
    val g = sp.group ?: return false
    if (sp.kind != SpaceKind.STREET || props[id].owner != p || !ownsFullGroup(p, g) || groupHasMortgage(g)) return false
    val h = props[id].houses
    if (h >= 5 || players[p].cash < sp.houseCost) return false
    if (!g.members.all { props[it].houses >= h }) return false
    return if (h == 4) hotelsLeft > 0 else housesLeft > 0
}

fun GameState.canSell(id: Int, p: Int): Boolean {
    if (!canManage(p)) return false
    val sp = Board.spaces[id]
    val g = sp.group ?: return false
    if (sp.kind != SpaceKind.STREET || props[id].owner != p) return false
    val h = props[id].houses
    if (h <= 0) return false
    if (!g.members.all { props[it].houses <= h }) return false
    return if (h == 5) housesLeft >= 4 else true
}

fun GameState.canMortgage(id: Int, p: Int): Boolean {
    if (!canManage(p) || props[id].owner != p || props[id].mortgaged) return false
    val sp = Board.spaces[id]
    if (sp.group != null && groupHasBuildings(sp.group)) return false
    return sp.isOwnable
}

fun GameState.canUnmortgage(id: Int, p: Int): Boolean {
    if (!canManage(p) || phase == Phase.DEBT || props[id].owner != p || !props[id].mortgaged) return false
    return players[p].cash >= Board.spaces[id].unmortgageCost
}

fun GameState.isTradable(id: Int, owner: Int): Boolean {
    if (props[id].owner != owner) return false
    val g = Board.spaces[id].group
    if (g != null && groupHasBuildings(g)) return false
    return true
}

/** Nächste Aktion, mit der ein Spieler in Geldnot Bargeld beschaffen kann. */
fun GameState.raiseCandidate(p: Int): GameAction? {
    val owned = ownedBy(p)
    // Gebäude zuerst, von den teuersten Gruppen
    val sellable = owned.filter { props[it].houses > 0 && canSell(it, p) }
    sellable.maxByOrNull { Board.spaces[it].houseCost }?.let { return GameAction.SellBuilding(it) }
    val mortgageable = owned.filter { canMortgage(it, p) }
    mortgageable.minByOrNull { Board.spaces[it].price }?.let { return GameAction.Mortgage(it) }
    return null
}

// MARK: - Zustandsänderungen

fun GameState.nextPhaseAfterLanding(): Phase {
    val p = players[current]
    return if (rolledDoubles && !p.inJail && !p.bankrupt) Phase.AWAIT_ROLL else Phase.TURN_END
}

fun GameState.finishLanding() { phase = nextPhaseAfterLanding() }

fun GameState.nextTurn() {
    doublesCount = 0
    rolledDoubles = false
    auction = null
    trade = null
    var n = current
    do { n = (n + 1) % players.size } while (players[n].bankrupt)
    current = n
    turnNumber += 1
    if (rules.roundLimit > 0 && turnNumber > rules.roundLimit * players.size) {
        val best = alive.maxByOrNull { netWorth(it.id) }
        if (best != null) {
            winner = best.id
            phase = Phase.GAME_OVER
            emit(EventKind.WIN, best.id, text = "Rundenlimit erreicht: ${best.name} gewinnt mit dem grössten Vermögen.")
            return
        }
    }
    phase = Phase.AWAIT_ROLL
    emit(EventKind.TURN, n)
}

fun GameState.checkWinner(): Boolean {
    val living = alive
    if (living.size == 1) {
        winner = living[0].id
        phase = Phase.GAME_OVER
        emit(EventKind.WIN, living[0].id, text = "${living[0].name} gewinnt das Spiel!")
        return true
    }
    return false
}

fun GameState.sendToJail(p: Int) {
    players[p].position = 10
    players[p].inJail = true
    players[p].jailTurns = 0
    rolledDoubles = false
    doublesCount = 0
    emit(EventKind.JAIL, p, text = "${name(p)} geht ins Gefängnis.")
}

fun GameState.moveForward(p: Int, target: Int) {
    val from = players[p].position
    val steps = (target - from + 40) % 40
    players[p].position = target
    emit(EventKind.MOVE, p, a = from, b = steps)
    if (steps > 0 && from + steps >= 40) {
        adjust(p, rules.goBonus, "${name(p)} zieht beim Überqueren von Los ${Money.s(rules.goBonus)} ein.")
    }
}

/**
 * Zahlung, bei der der Spieler im Zug ist und sich Geld beschaffen darf.
 * Gibt true zurück, wenn bezahlt wurde; sonst steht das Spiel in Schuldenphase oder der Spieler ist bankrott.
 */
fun GameState.charge(p: Int, amount: Int, creditor: Int?, text: String): Boolean {
    if (amount <= 0) return true
    if (players[p].cash >= amount) {
        adjust(p, -amount, text)
        if (creditor != null) adjust(creditor, amount) else if (rules.jackpot) pot += amount
        return true
    }
    if (liquidation(p) >= amount) {
        phase = Phase.DEBT
        debtOwed = amount
        debtCreditor = creditor
        resumePhase = nextPhaseAfterLanding()
        log("${name(p)} muss ${Money.s(amount)} zahlen und hat nicht genug Bargeld.")
        emit(EventKind.INFO, p)
        return false
    }
    goBankrupt(p, creditor)
    return false
}

/** Zwangsverkauf für Spieler, die nicht am Zug sind. */
fun GameState.autoRaise(p: Int, needed: Int) {
    var guardCount = 0
    while (players[p].cash < needed && guardCount < 100) {
        guardCount += 1
        // Während des Zwangsverkaufs darf auch ausserhalb des eigenen Zuges verkauft werden.
        val savedCurrent = current
        val savedPhase = phase
        val savedTrade = trade
        current = p; phase = Phase.DEBT; trade = null
        val action = raiseCandidate(p)
        if (action != null) applyManagement(action, p)
        current = savedCurrent; phase = savedPhase; trade = savedTrade
        if (action == null) break
    }
}

fun GameState.forcePayTo(q: Int, amount: Int, c: Int, text: String) {
    if (players[q].cash < amount) autoRaise(q, amount)
    if (players[q].cash >= amount) {
        adjust(q, -amount, text)
        adjust(c, amount)
    } else {
        goBankrupt(q, c)
    }
}

fun GameState.forcePayBank(p: Int, amount: Int, text: String) {
    if (players[p].cash < amount) autoRaise(p, amount)
    if (players[p].cash >= amount) {
        adjust(p, -amount, text)
        if (rules.jackpot) pot += amount
    } else {
        goBankrupt(p, null)
    }
}

fun GameState.goBankrupt(p: Int, creditor: Int?) {
    for (i in 0 until 40) {
        if (props[i].owner != p) continue
        val h = props[i].houses
        if (h == 5) hotelsLeft += 1 else housesLeft += h
        props[i].houses = 0
        if (creditor != null) {
            props[i].owner = creditor
        } else {
            props[i].owner = null
            props[i].mortgaged = false
        }
    }
    val cash = players[p].cash
    if (cash > 0) {
        adjust(p, -cash)
        if (creditor != null) adjust(creditor, cash)
    }
    if (creditor != null) players[creditor].jailCards += players[p].jailCards
    players[p].jailCards = 0
    players[p].bankrupt = true
    emit(EventKind.BANKRUPT, p, text = "${name(p)} ist bankrott!")
    if (checkWinner()) return
    if (p == current) {
        debtOwed = 0
        debtCreditor = null
        nextTurn()
    }
}

// MARK: Würfeln und Ziehen

fun GameState.doRoll(random: Random = Random) {
    val d1 = random.nextInt(1, 7)
    val d2 = random.nextInt(1, 7)
    dice = listOf(d1, d2)
    val p = current
    emit(EventKind.ROLL, p, a = d1, b = d2, text = "${name(p)} würfelt $d1 + $d2.")
    val dbl = d1 == d2

    if (players[p].inJail) {
        if (dbl) {
            players[p].inJail = false
            players[p].jailTurns = 0
            rolledDoubles = false
            emit(EventKind.FREE, p, text = "${name(p)} würfelt einen Pasch und kommt frei.")
            moveForward(p, (players[p].position + diceTotal) % 40)
            land()
        } else {
            players[p].jailTurns += 1
            if (players[p].jailTurns >= 3) {
                players[p].inJail = false
                players[p].jailTurns = 0
                forcePayBank(p, GameState.JAIL_FINE, "${name(p)} zahlt ${Money.s(GameState.JAIL_FINE)} und verlässt das Gefängnis.")
                if (players[p].bankrupt) return
                emit(EventKind.FREE, p)
                rolledDoubles = false
                moveForward(p, (players[p].position + diceTotal) % 40)
                land()
            } else {
                log("${name(p)} bleibt im Gefängnis.")
                phase = Phase.TURN_END
            }
        }
        return
    }

    rolledDoubles = dbl
    doublesCount = if (dbl) doublesCount + 1 else 0
    if (doublesCount >= 3) {
        log("${name(p)} würfelt dreimal einen Pasch.")
        sendToJail(p)
        phase = Phase.TURN_END
        return
    }
    moveForward(p, (players[p].position + diceTotal) % 40)
    land()
}

fun GameState.land() {
    val p = current
    val sp = Board.spaces[players[p].position]
    when (sp.kind) {
        SpaceKind.GO, SpaceKind.JAIL -> finishLanding()
        SpaceKind.PARKING -> {
            if (pot > 0) {
                val win = pot
                pot = 0
                adjust(p, win, "${name(p)} kassiert den Jackpot von ${Money.s(win)}.")
            }
            finishLanding()
        }
        SpaceKind.GO_TO_JAIL -> {
            sendToJail(p)
            finishLanding()
        }
        SpaceKind.TAX -> {
            if (charge(p, sp.tax, null, "${name(p)} zahlt ${Money.s(sp.tax)} (${sp.city}).")) finishLanding()
        }
        SpaceKind.CHANCE -> drawCard(true)
        SpaceKind.CHANCERY -> drawCard(false)
        SpaceKind.STREET, SpaceKind.RAILWAY, SpaceKind.UTILITY -> {
            val st = props[sp.id]
            val owner = st.owner
            if (owner == null) {
                phase = Phase.BUY_DECISION
            } else if (owner == p || st.mortgaged) {
                finishLanding()
            } else {
                val r = rent(sp.id)
                if (charge(p, r, owner, "${name(p)} zahlt ${Money.s(r)} Miete an ${name(owner)} (${sp.name}).")) {
                    finishLanding()
                }
            }
        }
    }
}

fun GameState.drawCard(chance: Boolean) {
    val p = current
    val idx = if (chance) chanceDeck.removeAt(0) else chanceryDeck.removeAt(0)
    val card = (if (chance) Cards.chance else Cards.chancery)[idx]
    if (card.effect != CardEffect.JailFree) {
        if (chance) chanceDeck.add(idx) else chanceryDeck.add(idx)
    }
    emit(EventKind.CARD, p, a = if (chance) 1 else 0, text = card.text)
    log("${name(p)} zieht eine ${if (chance) "Chance" else "Kanzlei"}-Karte: ${card.text}")

    when (val e = card.effect) {
        is CardEffect.Gain -> {
            adjust(p, e.n, "${name(p)} erhält ${Money.s(e.n)}.")
            finishLanding()
        }
        is CardEffect.Pay -> {
            if (charge(p, e.n, null, "${name(p)} zahlt ${Money.s(e.n)}.")) finishLanding()
        }
        is CardEffect.MoveTo -> {
            moveForward(p, e.target)
            land()
        }
        is CardEffect.MoveBack -> {
            val to = (players[p].position - e.n + 40) % 40
            players[p].position = to
            emit(EventKind.TELEPORT, p, a = to)
            land()
        }
        CardEffect.ToJail -> {
            sendToJail(p)
            finishLanding()
        }
        CardEffect.JailFree -> {
            players[p].jailCards += 1
            finishLanding()
        }
        is CardEffect.Repairs -> {
            var total = 0
            for (i in ownedBy(p)) {
                val h = props[i].houses
                total += if (h == 5) e.hotel else h * e.house
            }
            if (charge(p, total, null, "${name(p)} zahlt ${Money.s(total)} für Reparaturen.")) finishLanding()
        }
        is CardEffect.CollectFromEach -> {
            for (q in players.indices) {
                if (q == p || players[q].bankrupt) continue
                forcePayTo(q, e.n, p, "")
                if (phase == Phase.GAME_OVER) return
            }
            finishLanding()
        }
        CardEffect.NearestRailway -> {
            val pos = players[p].position
            val target = Board.railways.firstOrNull { it > pos } ?: Board.railways[0]
            moveForward(p, target)
            cardRailDouble = true
            land()
            cardRailDouble = false
        }
        CardEffect.NearestUtility -> {
            val pos = players[p].position
            val target = Board.utilities.firstOrNull { it > pos } ?: Board.utilities[0]
            moveForward(p, target)
            cardUtility10 = true
            land()
            cardUtility10 = false
        }
    }
}

// MARK: Versteigerung

fun GameState.startAuction(space: Int) {
    val order = (1..players.size).map { (current + it) % players.size }.filter { !players[it].bankrupt }
    auction = AuctionState(space = space, active = order.toMutableList(), turn = order[0])
    phase = Phase.AUCTION
    log("${Board.spaces[space].name} wird versteigert.")
    emit(EventKind.INFO, current)
}

private fun GameState.advanceAuction(after: Int) {
    val au = auction ?: return
    val h = au.highBidder
    if (h != null && au.active == listOf(h)) {
        concludeAuction()
        return
    }
    if (au.active.isEmpty()) {
        auction = null
        log("Niemand bietet. ${Board.spaces[au.space].name} bleibt bei der Bank.")
        finishLanding()
        return
    }
    // nächster aktiver Spieler in Reihenfolge nach pid
    val all = (1..players.size).map { (after + it) % players.size }
    au.turn = all.firstOrNull { au.active.contains(it) } ?: au.active[0]
}

private fun GameState.concludeAuction() {
    val au = auction ?: return
    val w = au.highBidder ?: return
    props[au.space].owner = w
    adjust(w, -au.highBid, "${name(w)} ersteigert ${Board.spaces[au.space].name} für ${Money.s(au.highBid)}.")
    emit(EventKind.BUY, w, a = au.space)
    auction = null
    finishLanding()
}

// MARK: Aktionen

fun GameState.applyManagement(action: GameAction, p: Int): Boolean {
    when (action) {
        is GameAction.Build -> {
            val id = action.id
            if (!canBuild(id, p)) return false
            val sp = Board.spaces[id]
            if (props[id].houses == 4) { hotelsLeft -= 1; housesLeft += 4 } else housesLeft -= 1
            props[id].houses += 1
            adjust(p, -sp.houseCost, "${name(p)} baut auf ${sp.name}.")
            emit(EventKind.BUILD, p, a = id)
            return true
        }
        is GameAction.SellBuilding -> {
            val id = action.id
            if (!canSell(id, p)) return false
            val sp = Board.spaces[id]
            if (props[id].houses == 5) { hotelsLeft += 1; housesLeft -= 4 } else housesLeft += 1
            props[id].houses -= 1
            adjust(p, sp.houseCost / 2, "${name(p)} verkauft ein Gebäude auf ${sp.name}.")
            emit(EventKind.BUILD, p, a = id)
            return true
        }
        is GameAction.Mortgage -> {
            val id = action.id
            if (!canMortgage(id, p)) return false
            val sp = Board.spaces[id]
            props[id].mortgaged = true
            adjust(p, sp.mortgageValue, "${name(p)} nimmt eine Hypothek auf ${sp.name} auf.")
            emit(EventKind.MORTGAGE, p, a = id)
            return true
        }
        is GameAction.Unmortgage -> {
            val id = action.id
            if (!canUnmortgage(id, p)) return false
            val sp = Board.spaces[id]
            props[id].mortgaged = false
            adjust(p, -sp.unmortgageCost, "${name(p)} löst die Hypothek auf ${sp.name} ab.")
            emit(EventKind.MORTGAGE, p, a = id)
            return true
        }
        else -> return false
    }
}

fun GameState.apply(action: GameAction, p: Int): Boolean {
    if (phase == Phase.GAME_OVER || p !in players.indices || players[p].bankrupt) return false
    when (action) {
        GameAction.Roll -> {
            if (p != current || phase != Phase.AWAIT_ROLL || trade != null) return false
            doRoll()
            return true
        }
        GameAction.Buy -> {
            if (p != current || phase != Phase.BUY_DECISION) return false
            val id = players[p].position
            val sp = Board.spaces[id]
            if (players[p].cash < sp.price) return false
            props[id].owner = p
            adjust(p, -sp.price, "${name(p)} kauft ${sp.name} für ${Money.s(sp.price)}.")
            emit(EventKind.BUY, p, a = id)
            finishLanding()
            return true
        }
        GameAction.DeclineBuy -> {
            if (p != current || phase != Phase.BUY_DECISION) return false
            if (rules.auctions) {
                startAuction(players[p].position)
            } else {
                log("${Board.spaces[players[p].position].name} bleibt bei der Bank.")
                finishLanding()
            }
            return true
        }
        is GameAction.Bid -> {
            val au = auction
            if (phase != Phase.AUCTION || au == null || au.turn != p ||
                action.amount <= au.highBid || action.amount > players[p].cash) return false
            au.highBid = action.amount
            au.highBidder = p
            log("${name(p)} bietet ${Money.s(action.amount)}.")
            emit(EventKind.INFO, p)
            advanceAuction(p)
            return true
        }
        GameAction.FoldAuction -> {
            val au = auction
            if (phase != Phase.AUCTION || au == null || au.turn != p) return false
            au.active.removeAll { it == p }
            advanceAuction(p)
            return true
        }
        GameAction.EndTurn -> {
            if (p != current || phase != Phase.TURN_END || trade != null) return false
            if (!checkWinner()) nextTurn()
            return true
        }
        is GameAction.Build, is GameAction.SellBuilding, is GameAction.Mortgage, is GameAction.Unmortgage ->
            return applyManagement(action, p)

        GameAction.PayJailFine -> {
            if (p != current || phase != Phase.AWAIT_ROLL || !players[p].inJail ||
                players[p].cash < GameState.JAIL_FINE || trade != null) return false
            players[p].inJail = false
            players[p].jailTurns = 0
            adjust(p, -GameState.JAIL_FINE, "${name(p)} zahlt ${Money.s(GameState.JAIL_FINE)} und wird entlassen.")
            if (rules.jackpot) pot += GameState.JAIL_FINE
            emit(EventKind.FREE, p)
            return true
        }
        GameAction.UseJailCard -> {
            if (p != current || phase != Phase.AWAIT_ROLL || !players[p].inJail ||
                players[p].jailCards <= 0 || trade != null) return false
            players[p].inJail = false
            players[p].jailTurns = 0
            players[p].jailCards -= 1
            if (!chanceDeck.contains(Cards.chanceJail)) chanceDeck.add(Cards.chanceJail)
            else chanceryDeck.add(Cards.chanceryJail)
            log("${name(p)} setzt eine Befreiungskarte ein.")
            emit(EventKind.FREE, p)
            return true
        }
        GameAction.SettleDebt -> {
            if (p != current || phase != Phase.DEBT || players[p].cash < debtOwed) return false
            adjust(p, -debtOwed, "${name(p)} begleicht die Schuld von ${Money.s(debtOwed)}.")
            val c = debtCreditor
            if (c != null) adjust(c, debtOwed) else if (rules.jackpot) pot += debtOwed
            debtOwed = 0
            debtCreditor = null
            phase = resumePhase
            return true
        }
        GameAction.DeclareBankruptcy -> {
            if (p != current || phase != Phase.DEBT) return false
            goBankrupt(p, debtCreditor)
            return true
        }
        is GameAction.ProposeTrade -> {
            val offer = action.offer
            if (p != current || offer.from != p || trade != null ||
                !(phase == Phase.AWAIT_ROLL || phase == Phase.TURN_END) || !validTrade(offer)) return false
            trade = offer
            log("${name(p)} schlägt ${name(offer.to)} einen Tausch vor.")
            emit(EventKind.TRADE, p, a = offer.to)
            return true
        }
        GameAction.AcceptTrade -> {
            val t = trade ?: return false
            if (t.to != p || !validTrade(t)) return false
            return executeTrade(t)
        }
        GameAction.RejectTrade -> {
            val t = trade ?: return false
            if (t.to != p && t.from != p) return false
            trade = null
            log(if (t.from == p) "${name(p)} zieht das Tauschangebot zurück." else "${name(p)} lehnt das Tauschangebot ab.")
            emit(EventKind.INFO, p)
            return true
        }
    }
}

// MARK: Tausch

fun GameState.validTrade(t: TradeOffer): Boolean {
    if (t.from !in players.indices || t.to !in players.indices || t.from == t.to ||
        players[t.from].bankrupt || players[t.to].bankrupt) return false
    if (t.giveCash < 0 || t.wantCash < 0 || t.giveCash > players[t.from].cash || t.wantCash > players[t.to].cash) return false
    if (!t.giveProps.all { isTradable(it, t.from) } || !t.wantProps.all { isTradable(it, t.to) }) return false
    return !(t.giveProps.isEmpty() && t.wantProps.isEmpty() && t.giveCash == 0 && t.wantCash == 0)
}

private fun GameState.executeTrade(t: TradeOffer): Boolean {
    // Gebühr von 10 % auf übernommene Hypotheken
    fun fee(ids: List<Int>): Int = ids.filter { props[it].mortgaged }.sumOf { Board.spaces[it].mortgageValue / 10 }
    val feeTo = fee(t.giveProps)
    val feeFrom = fee(t.wantProps)
    val cashTo = players[t.to].cash + t.giveCash - t.wantCash - feeTo
    val cashFrom = players[t.from].cash - t.giveCash + t.wantCash - feeFrom
    if (cashTo < 0 || cashFrom < 0) return false

    for (id in t.giveProps) props[id].owner = t.to
    for (id in t.wantProps) props[id].owner = t.from
    val netFrom = -t.giveCash + t.wantCash - feeFrom
    val netTo = t.giveCash - t.wantCash - feeTo
    if (netFrom != 0) adjust(t.from, netFrom)
    if (netTo != 0) adjust(t.to, netTo)
    trade = null
    log("${name(t.from)} und ${name(t.to)} haben getauscht.")
    emit(EventKind.TRADE, t.to, a = t.from)
    return true
}
