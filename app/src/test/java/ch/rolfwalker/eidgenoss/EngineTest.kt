package ch.rolfwalker.eidgenoss

import ch.rolfwalker.eidgenoss.model.*
import ch.rolfwalker.eidgenoss.net.NetCodec
import ch.rolfwalker.eidgenoss.net.NetMessage
import org.junit.Assert.*
import org.junit.Test

class EngineTest {
    private fun makeState(n: Int): GameState =
        GameState.create((0 until n).map { Player(it, "KI $it", it, isAI = true) })

    @Test
    fun boardHas40SpacesAnd28Properties() {
        assertEquals(40, Board.spaces.size)
        assertEquals(28, Board.spaces.count { it.isOwnable })
        Board.spaces.forEachIndexed { i, s -> assertEquals(i, s.id) }
        for (g in ColorGroup.entries) assertTrue(g.members.size >= 2)
    }

    @Test
    fun rentDoublesOnMonopoly() {
        val s = makeState(2)
        s.props[1].owner = 0
        assertEquals(2, s.rent(1))
        s.props[3].owner = 0
        assertEquals(4, s.rent(1))
        s.props[1].houses = 1
        assertEquals(10, s.rent(1))
    }

    @Test
    fun houseRules() {
        val rules = HouseRules(startCash = 2000, jackpot = true, auctions = false, roundLimit = 1)
        val s = GameState.create((0 until 2).map { Player(it, "S$it", it, isAI = false) }, rules)
        assertEquals(2000, s.players[0].cash)
        // Steuer fliesst in den Jackpot
        s.players[0].position = 4
        s.land()
        assertEquals(200, s.pot)
        // Jackpot auf Freiem Parkplatz kassieren
        s.phase = Phase.AWAIT_ROLL; s.current = 1; s.players[1].position = 20
        val before = s.players[1].cash
        s.land()
        assertEquals(before + 200, s.players[1].cash)
        assertEquals(0, s.pot)
        // Ohne Versteigerung bleibt das Grundstück bei der Bank
        s.current = 0; s.players[0].position = 1; s.phase = Phase.BUY_DECISION
        assertTrue(s.apply(GameAction.DeclineBuy, 0))
        assertNull(s.props[1].owner)
        assertNotEquals(Phase.AUCTION, s.phase)
        // Rundenlimit: nach 1 Runde (2 Züge) gewinnt das grösste Vermögen
        s.phase = Phase.TURN_END
        s.turnNumber = 2
        assertTrue(s.apply(GameAction.EndTurn, 0))
        assertEquals(Phase.GAME_OVER, s.phase)
        assertNotNull(s.winner)
    }

    @Test
    fun buildEvenRule() {
        val s = makeState(2)
        s.props[1].owner = 0
        s.props[3].owner = 0
        assertTrue(s.apply(GameAction.Build(1), 0))
        assertFalse("gleichmässiges Bauen", s.apply(GameAction.Build(1), 0))
        assertTrue(s.apply(GameAction.Build(3), 0))
        assertEquals(30, s.housesLeft)
    }

    @Test
    fun swissMoneyFormat() {
        assertEquals("Fr. 1’500", Money.s(1500))
        assertEquals("200", Money.n(200))
        assertEquals("-1’000’000", Money.n(-1_000_000))
    }

    @Test
    fun deepCopyIsIndependent() {
        val s = makeState(3)
        val c = s.copy()
        c.players[0].cash = 1
        c.props[5].owner = 2
        assertEquals(GameState.START_CASH, s.players[0].cash)
        assertNull(s.props[5].owner)
    }

    @Test
    fun netMessagesRoundTrip() {
        val s = makeState(4)
        repeat(30) { s.apply(GameAction.Roll, s.current); if (s.phase == Phase.BUY_DECISION) s.apply(GameAction.Buy, s.current); if (s.phase == Phase.TURN_END) s.apply(GameAction.EndTurn, s.current) }
        val msgs = listOf(
            NetMessage.State(s),
            NetMessage.Action(GameAction.ProposeTrade(TradeOffer(0, 1, 50, listOf(1), 0, listOf(3)))),
            NetMessage.Action(GameAction.Bid(120)),
            NetMessage.Start(2, s, Difficulty.HARD),
        )
        for (m in msgs) {
            val bytes = NetCodec.encode(m)
            assertTrue("Nutzlast zu gross: ${bytes.size}", bytes.size < 32_000)
            val back = NetCodec.decode(bytes)
            assertNotNull(back)
            if (m is NetMessage.State) {
                val b = back as NetMessage.State
                assertEquals(m.state.turnNumber, b.state.turnNumber)
                assertEquals(m.state.players, b.state.players)
                assertEquals(m.state.props, b.state.props)
            } else if (m is NetMessage.Action) {
                assertEquals(m, back)
            }
        }
    }

    @Test
    fun fullAIGamesTerminateWithoutInvariantViolations() {
        var finished = 0
        for (game in 0 until 30) {
            val s = makeState(2 + game % 5)
            var steps = 0
            var tradedTurn = -1
            while (s.phase != Phase.GAME_OVER && steps < 60_000) {
                steps += 1
                val canTrade = tradedTurn != s.turnNumber
                val d = AI.nextDecision(s, Difficulty.HARD, canTrade)
                    ?: return fail("KI ohne Entscheidung in Phase ${s.phase}")
                if (d.action is GameAction.ProposeTrade) tradedTurn = s.turnNumber
                val ok = s.apply(d.action, d.player)
                if (!ok) {
                    if (d.action is GameAction.ProposeTrade) continue
                    return fail("Aktion abgelehnt: ${d.action} phase ${s.phase}")
                }
                for (p in s.players) if (!p.bankrupt) assertTrue(p.cash >= 0)
                assertTrue(s.housesLeft in 0..32)
                assertTrue(s.hotelsLeft >= 0)
            }
            if (s.phase == Phase.GAME_OVER) finished += 1
        }
        println("FINISHED $finished/30")
        assertTrue("Die meisten Partien sollten mit einem Sieger enden", finished > 15)
    }
}
