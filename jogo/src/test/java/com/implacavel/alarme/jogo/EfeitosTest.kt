package com.implacavel.alarme.jogo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** As regras do "juice" na [Partida]: tremor, câmera lenta, dor, partículas e o vidro que quebra. */
class EfeitosTest {
    private val dt = 1.0 / 30

    private fun campo(legenda: String = ".: piso=grama", vararg linhas: String) = Partida(sala(legenda, *linhas), 70, Dificuldade.NORMAL, 1)

    private val aberto = arrayOf("..........", "..........", "..........")

    @Test fun explosaoPertoTremeELongeNem() {
        val perto = campo(linhas = aberto).also { it.jogador.x = 2.0; it.jogador.y = 1.5 }
        perto.explodir(3.0, 1.5, 2.5, 0)
        assertTrue(perto.tremor > 0.9)
        val longe = campo(linhas = aberto).also { it.jogador.x = 1.0; it.jogador.y = 1.5 }
        longe.explodir(9.5, 1.5, 2.5, 0)
        assertTrue("longe treme bem menos", longe.tremor < 0.2)
        repeat(40) { perto.passo(dt, Entrada()) }
        assertEquals("o tremor passa sozinho", 0.0, perto.tremor, 1e-9)
    }

    @Test fun tiroForteTremeEFracoNao() {
        val p = campo(linhas = aberto)
        p.jogador.arma = Arma("canhao", "Cannon", dano = 6, intervalo = 0.5)
        p.passo(dt, Entrada(atirar = true))
        assertTrue(p.tremor > 0.2)
        val fraco = campo(linhas = aberto)
        fraco.passo(dt, Entrada(atirar = true)) // a Pistola, dano 1
        assertEquals(0.0, fraco.tremor, 1e-9)
    }

    @Test fun escalaDeTempoDevagarizaOMundoMasNaoOTempoReal() {
        val normal = campo(linhas = aberto).also { it.bichos += Bicho(RASTEJO, 9.0, 1.5) }
        val lento = campo(linhas = aberto).also { it.bichos += Bicho(RASTEJO, 9.0, 1.5); it.escalaDeTempo = 0.3 }
        repeat(30) { normal.passo(dt, Entrada()); lento.passo(dt, Entrada()) }
        val andouNormal = 9.0 - normal.bichos[0].x
        val andouLento = 9.0 - lento.bichos[0].x
        assertEquals(0.3, andouLento / andouNormal, 0.05)
    }

    @Test fun morteDoChefePedeMeioSegundoATrintaPorCento() {
        val p = campo(linhas = aberto)
        val chefe = Bicho(p.tema.chefe, 5.0, 1.5)
        p.bichos += chefe
        chefe.levar(chefe.vida, p)
        assertEquals(0.3, p.escalaDeTempo, 1e-9)
        repeat(14) { p.passo(dt, Entrada()) } // 0,47 s reais
        assertEquals(0.3, p.escalaDeTempo, 1e-9)
        repeat(3) { p.passo(dt, Entrada()) } // passou de 0,5 s
        assertEquals(1.0, p.escalaDeTempo, 1e-9)
    }

    @Test fun bichoComumNaoPedeCameraLenta() {
        val p = campo(linhas = aberto)
        val b = Bicho(RASTEJO, 5.0, 1.5)
        p.bichos += b
        b.levar(b.vida, p)
        assertEquals(1.0, p.escalaDeTempo, 1e-9)
    }

    @Test fun danoAcendeADorEElaPassa() {
        val p = campo(linhas = aberto)
        assertEquals(0.0, p.dor, 1e-9)
        p.ferir(20.0)
        assertTrue(p.dor > 0.9)
        repeat(60) { p.passo(dt, Entrada()) }
        assertEquals(0.0, p.dor, 1e-9)
    }

    @Test fun mortesSoltamGosmaDaCorDoBichoEImpactosFaiscas() {
        val p = campo(linhas = aberto)
        val b = Bicho(RASTEJO, 5.0, 1.5)
        p.bichos += b
        b.levar(b.vida, p)
        assertTrue(p.particulas.vivas >= 10)
        val cor = Particulas.corDoBicho(RASTEJO)
        assertTrue("laranja: r > b", ((cor shr 16) and 255) > (cor and 255) + 40)
        repeat(60) { p.passo(dt, Entrada()) }
        assertEquals("as partículas somem", 0, p.particulas.vivas)
    }

    @Test fun bandoDePartículasNuncaPassaDoMaximo() {
        val q = Particulas()
        repeat(100) { q.gosma(1.0, 1.0, 0.5, 0xFF00FF00.toInt(), 20) }
        assertEquals(Particulas.MAX, q.vivas)
        repeat(30) { q.passo(dt) }
        assertEquals(0, q.vivas)
    }

    @Test fun particulasCaemEQuicamNoChao() {
        val q = Particulas()
        q.gosma(1.0, 1.0, 0.5, 0xFF00FF00.toInt(), 30)
        repeat(20) { q.passo(dt); for (i in 0 until q.vivas) assertTrue(q.z[i] >= 0.0) }
    }

    private val janela = arrayOf("#####", "#...#", "#.W.#", "#...#", "#...#", "#####")
    private val legendaDaJanela = ".: piso=grama\n#: parede=pedra\nW: piso=grama parede=tijolo janela"

    @Test fun janelaNaoBarraAVistaNemOTiroMasBarraOCorpo() {
        val p = campo(legendaDaJanela, *janela)
        assertFalse(p.barraVista(2, 2))
        assertTrue(p.bloqueia(2, 2))
        assertTrue(p.linhaLivre(2.5, 4.2, 2.5, 1.5))
        val parede = campo(".: piso=grama\n#: parede=pedra\nW: piso=grama parede=tijolo", *janela)
        assertTrue(parede.barraVista(2, 2))
        assertFalse(parede.linhaLivre(2.5, 4.2, 2.5, 1.5))
    }

    @Test fun tiroAtravessaOVidroQuebraEAcertaOBichoAtras() {
        val p = campo(legendaDaJanela, *janela)
        p.jogador.x = 2.5; p.jogador.y = 4.2; p.jogador.angulo = -Math.PI / 2
        val bicho = Bicho(RASTEJO, 2.5, 1.3)
        p.bichos += bicho
        val e = p.passo(dt, Entrada(atirar = true))
        assertEquals("o vidro quebrou", 1f, p.abertura[2 * 5 + 2], 0f)
        assertTrue(e.eventos.any { it.tipo == TipoDeEvento.VIDRO })
        assertFalse("a abertura deixa passar", p.bloqueia(1, 2))
        assertTrue("o bicho levou o tiro", bicho.vida < RASTEJO.vida)
        assertTrue("cacos voando", p.particulas.vivas > 0)
    }

    @Test fun projetilQuebraOVidroSemSerBarradoAntes() {
        val p = campo(legendaDaJanela, *janela)
        p.jogador.x = 2.5; p.jogador.y = 4.2; p.jogador.angulo = -Math.PI / 2
        p.projeteis += Projetil(2.5, 3.2, 0.0, -12.0, 1, 0.0, "teste")
        repeat(5) { p.passo(dt, Entrada()) }
        assertEquals(1f, p.abertura[2 * 5 + 2], 0f)
    }
}
