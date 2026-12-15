package com.implacavel.alarme.jogo

import kotlin.math.atan2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** As regras que o HUD usa: a bússola, o combo, a arma na mão, o lugar e a ajuda na mira. */
class HudTest {
    private val dt = 1.0 / 30
    private fun partida(d: Dificuldade = Dificuldade.NORMAL) = Partida(Mapa.carregar("exemplo"), 100, d, 1)
    private val arma2 = Arma("teste", "Test", dano = 1, intervalo = 0.2)

    @Test fun destinoApontaParaOProximoLugarDoCircuito() {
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

    @Test fun destinoPrefereOAltarEVoltaAoLugar() {
        val p = Partida(Mapa.carregar("exemplo"), 5, Dificuldade.NORMAL, 1).apply { andarUmPouco() }
        p.bichos += Bicho(RASTEJO, 30.5, 20.5).also { it.levar(99, p) } // a 1ª morte (20% de 5) faz nascer o altar
        p.passo(dt, Entrada())
        val d = p.destino!!
        assertTrue(d.altar)
        assertEquals(p.altar!!.x, d.x, 1e-9)
        assertSame("o mesmo objeto enquanto o altar é o mesmo", d, p.destino)
        p.jogador.x = d.x // chega ao altar: ele some e a bússola volta a um lugar do circuito
        p.jogador.y = d.y
        p.passo(dt, Entrada())
        assertNull(p.altar)
        val volta = p.destino!!
        assertFalse(volta.altar)
        assertTrue(volta.nome in p.mapa.lugares.map { it.nome })
        assertSame(volta, p.destino)
    }

    @Test fun destinoSemLugaresNemAltarNaoApontaNada() {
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

    @Test fun magnetismoApontaOProjetilParaOBichoDentroDoConeEDevolveAMira() {
        val p = partida()
        val bola = Arma("bola", "Ball", dano = 1, intervalo = 0.2, velocidadeProjetil = 10.0, magnetismo = 0.1)
        p.jogador.armas += bola
        p.jogador.arma = bola
        val bicho = Bicho(RASTEJO, p.jogador.x + 3, p.jogador.y + 0.55) // fora da linha reta (raio 0,4), dentro do cone (0,4 + 3 * tan 0,1)
        p.bichos += bicho
        p.jogador.angulo = 0.0
        p.passo(dt, Entrada(atirar = true))
        val tiro = p.projeteis.single()
        assertTrue("o projétil devia ir para o bicho (vy ${tiro.vy})", tiro.vy > 0.5)
        assertEquals(atan2(0.55, 3.0), atan2(tiro.vy, tiro.vx), 1e-6)
        assertEquals("a mira volta onde estava", 0.0, p.jogador.angulo, 1e-9)

        val longe = partida()
        longe.jogador.armas += bola
        longe.jogador.arma = bola
        longe.bichos += Bicho(RASTEJO, longe.jogador.x + 3, longe.jogador.y + 2.0) // bem fora do cone
        longe.passo(dt, Entrada(atirar = true))
        assertEquals(0.0, longe.projeteis.single().vy, 1e-9)
    }

    @Test fun bichoEscondidoAtrasDaQuinaNaoRoubaOMagnetismoDoVisivel() {
        val p = partida()
        p.jogador.x = 10.5
        p.jogador.y = 8.7
        p.jogador.angulo = 0.0
        val escondido = Bicho(RASTEJO, 22.5, 10.05) // dentro do cone, atrás da casa de tijolo
        val visivel = Bicho(RASTEJO, 28.5, 8.7) // no centro da mira
        assertFalse(p.linhaLivre(10.5, 8.7, 22.5, 10.05))
        assertTrue(p.linhaLivre(10.5, 8.7, 28.5, 8.7))
        p.bichos += escondido
        p.passo(dt, Entrada())
        assertFalse("só o escondido: a mira não acende", p.bichoNaMira)
        p.bichos += visivel
        val e = p.passo(dt, Entrada(atirar = true))
        assertTrue(e.eventos.any { it.tipo == TipoDeEvento.ACERTO })
        assertTrue(visivel.vida < RASTEJO.vida)
        assertEquals(RASTEJO.vida, escondido.vida)
    }

    @Test fun atritoSoComAlvoNaMira() {
        val p = partida()
        p.passo(dt, Entrada())
        assertEquals(1.0, p.atrito, 1e-9)
        p.bichos += Bicho(RASTEJO, p.jogador.x + 3, p.jogador.y)
        p.passo(dt, Entrada())
        assertEquals("o bicho que ainda surge não acende a mira", 1.0, p.atrito, 1e-9)
        p.bichos.forEach { it.idade = Render.SURGIR }
        p.passo(dt, Entrada())
        assertTrue(p.atrito < 1.0)
    }

    @Test fun barrilNaMiraNaoPrendeACameraNemLigaOAutoFire() {
        for (d in listOf(Dificuldade.NORMAL, Dificuldade.EASY)) {
            val p = partida(d)
            p.andarUmPouco()
            p.objetos += ObjetoVivo(BARRIL, p.jogador.x + 3, p.jogador.y)
            val atirou = p.passo(dt, Entrada()).eventos.any { it.tipo == TipoDeEvento.TIRO }
            assertFalse("$d: barril não é bicho", atirou || p.bichoNaMira)
            assertEquals(1.0, p.atrito, 1e-9)
        }
    }

    @Test fun armaSemMunicaoNaoVoltaPeloToqueNoIcone() {
        val p = partida()
        val limitada = Arma("limitada", "Limited", dano = 1, intervalo = 0.2, municao = 5)
        p.jogador.armas += limitada
        p.jogador.arma = limitada
        p.jogador.municao[limitada.id] = 0
        p.passo(dt, Entrada(atirar = true)) // sem munição: o tiro troca sozinho para a primeira arma
        assertEquals(PISTOLA, p.jogador.arma)
        p.passo(dt, Entrada())
        p.trocarArma() // a anterior está vazia: fica na Pistola em vez de voltar a ela
        assertEquals(PISTOLA, p.jogador.arma)
        p.jogador.municao[limitada.id] = 3
        p.trocarArma()
        assertEquals(limitada, p.jogador.arma)
    }

    @Test fun autoFireSoNoEasy() {
        for (d in Dificuldade.entries) {
            val p = partida(d)
            p.andarUmPouco()
            p.bichos += Bicho(RASTEJO, p.jogador.x + 3, p.jogador.y).apply { idade = Render.SURGIR }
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
