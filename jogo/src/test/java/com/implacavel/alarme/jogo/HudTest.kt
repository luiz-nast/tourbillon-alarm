package com.implacavel.alarme.jogo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** As regras que o HUD usa: a bússola, o combo, a arma na mão, o lugar e a ajuda na mira. */
class HudTest {
    private val dt = 1.0 / 30
    private fun partida(d: Dificuldade = Dificuldade.NORMAL) = Partida(Mapa.carregar("exemplo"), 100, d, 1)
    private val arma2 = Arma("teste", "Test", dano = 1, intervalo = 0.2)

    @Test fun bussolaApontaParaOProximoLugarDoCircuito() {
        val p = partida()
        assertEquals("Old Square", p.destino?.nome) // nasce em (4,4): o primeiro à frente
        p.jogador.x = 20.5 // dentro da Old Square: o próximo é o East Gate, não ela mesma
        p.jogador.y = 4.5
        p.passo(dt, Entrada())
        assertEquals("Old Square", p.lugar?.nome)
        assertEquals("East Gate", p.destino?.nome)
        p.jogador.x = 35.5
        p.jogador.y = 20.5 // passou do East Gate, rumo ao South Yard
        repeat(3) { p.passo(dt, Entrada()) } // o progresso na trilha anda em janelas
        assertNull(p.lugar)
        assertEquals("South Yard", p.destino?.nome)
    }

    @Test fun bussolaPrefereOAltarEVoltaAoLugar() {
        val p = Partida(Mapa.carregar("exemplo"), 5, Dificuldade.NORMAL, 1)
        p.bichos += Bicho(RASTEJO, 30.5, 20.5).also { it.levar(99, p) } // a 1ª morte (20% de 5) faz nascer o altar
        p.passo(dt, Entrada())
        val d = p.destino!!
        assertTrue(d.altar)
        assertEquals(p.altar!!.x, d.x, 1e-9)
    }

    @Test fun bussolaSemLugaresNemAltarNaoApontaNada() {
        val texto = this::class.java.getResourceAsStream("/mapas/exemplo.txt")!!.bufferedReader().readText().lines().filter { !it.startsWith("lugar:") }.joinToString("\n")
        assertNull(Partida(Mapa.ler(texto), 100, Dificuldade.NORMAL, 1).destino)
    }

    @Test fun comboContaNaJanelaEZeraDepois() {
        val c = Combo()
        assertEquals(1, c.multiplicador)
        c.matou()
        assertEquals(1, c.multiplicador)
        c.matou()
        assertEquals(2, c.multiplicador)
        c.matou(); c.matou()
        assertEquals(3, c.multiplicador)
        c.passo(Combo.JANELA - 0.1)
        c.matou() // dentro da janela: continua e reabre a janela
        assertEquals(5, c.sequencia)
        c.passo(Combo.JANELA + 0.01)
        assertEquals(0, c.sequencia)
        assertEquals(1, c.multiplicador)
    }

    @Test fun partidaContaOComboNasMortesEZeraAoMorrer() {
        val p = partida()
        p.jogador.vida = 1e9
        repeat(2) { p.bichos += Bicho(RASTEJO, p.jogador.x + 2, p.jogador.y).also { it.vida = 1 } }
        repeat(60) { p.passo(dt, Entrada(atirar = true)) }
        assertTrue("sequência ${p.combo.sequencia}", p.combo.sequencia >= 2)
        p.jogador.vida = 0.0
        p.passo(dt, Entrada())
        assertEquals(0, p.combo.sequencia)
    }

    @Test fun trocarArmaAlternaAsDuasUltimas() {
        val p = partida()
        p.jogador.armas += arma2
        p.jogador.arma = arma2
        p.passo(dt, Entrada()) // a tela vê que a mão mudou: a Pistola vira a anterior
        p.trocarArma()
        assertEquals(PISTOLA, p.jogador.arma)
        p.passo(dt, Entrada())
        p.trocarArma()
        assertEquals(arma2, p.jogador.arma)
    }

    @Test fun trocarArmaSemAnteriorVaiParaAProximaEComUmaSoFicaNela() {
        val p = partida()
        p.trocarArma()
        assertEquals(PISTOLA, p.jogador.arma)
        p.jogador.armas += arma2
        p.trocarArma()
        assertEquals(arma2, p.jogador.arma)
    }

    @Test fun escolherArmaPoeNaMaoSoUmaQueOJogadorTem() {
        val p = partida()
        p.escolherArma("teste")
        assertEquals(PISTOLA, p.jogador.arma)
        p.jogador.armas += arma2
        p.escolherArma("teste")
        assertEquals(arma2, p.jogador.arma)
    }

    @Test fun magnetismoMiraNoBichoDentroDoConeEErraForaDele() {
        val p = partida()
        val bicho = Bicho(RASTEJO, p.jogador.x + 3, p.jogador.y + 0.55) // fora da linha (raio 0,4), dentro do cone da Pistola
        p.bichos += bicho
        p.jogador.angulo = 0.0
        p.passo(dt, Entrada(atirar = true))
        assertTrue("o tiro devia acertar", bicho.vida < RASTEJO.vida)
        assertEquals("a mira volta onde estava", 0.0, p.jogador.angulo, 1e-9)

        val longe = partida()
        val b2 = Bicho(RASTEJO, longe.jogador.x + 3, longe.jogador.y + 2.0) // bem fora do cone
        longe.bichos += b2
        longe.passo(dt, Entrada(atirar = true))
        assertEquals(RASTEJO.vida, b2.vida)
    }

    @Test fun atritoSoComAlvoNaMira() {
        val p = partida()
        assertEquals(1.0, p.atrito, 1e-9)
        p.bichos += Bicho(RASTEJO, p.jogador.x + 3, p.jogador.y)
        assertTrue(p.atrito < 1.0)
    }

    @Test fun autoFireSoNoEasy() {
        for (d in Dificuldade.entries) {
            val p = partida(d)
            p.bichos += Bicho(RASTEJO, p.jogador.x + 3, p.jogador.y)
            val atirou = p.passo(dt, Entrada()).eventos.any { it.tipo == TipoDeEvento.TIRO }
            assertEquals("$d", d == Dificuldade.EASY, atirou)
        }
    }

    @Test fun lugarSoDentroDoRaio() {
        val p = partida()
        assertNull(p.lugar)
        p.jogador.x = 20.5
        p.jogador.y = 4.5
        assertNotNull(p.lugar)
    }
}
