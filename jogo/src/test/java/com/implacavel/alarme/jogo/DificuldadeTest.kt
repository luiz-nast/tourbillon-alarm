package com.implacavel.alarme.jogo

import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** O que a dificuldade muda nos encontros: o respiro, o cerco em grupos, o tamanho do bando e a volta de uma morte. */
class DificuldadeTest {
    private val dt = 1.0 / 30

    /** Os instantes (s) em que um encontro nasce, com o jogador parado e os bichos sumindo a cada passo. */
    private fun encontros(d: Dificuldade, ate: Double, morreEm: Double? = null, aCada: (Partida) -> Unit = {}): List<Double> {
        val p = Partida(Mapa.carregar("grande"), 70, d, 1)
        p.jogador.vida = 1e9
        val instantes = mutableListOf<Double>()
        var t = 0.0
        while (t < ate) {
            if (morreEm != null && t >= morreEm && t < morreEm + dt) p.jogador.vida = 0.0
            val e = p.passo(dt, Entrada())
            if (e.eventos.any { it.tipo == TipoDeEvento.NASCEU_ENCONTRO }) { instantes += t; aCada(p) }
            p.bichos.clear()
            t += dt
        }
        return instantes
    }

    @Test fun oProximoEncontroVemDepoisDoRespiroDaDificuldade() {
        for (d in Dificuldade.entries) {
            val nasceu = encontros(d, d.respiro * 2.5)
            assertEquals("$d: o primeiro encontro vem logo", 3.0, nasceu[0], 0.1)
            assertEquals("$d: o segundo vem depois do respiro", d.respiro, nasceu[1] - nasceu[0], 0.1)
            assertEquals("$d: o terceiro também", d.respiro, nasceu[2] - nasceu[1], 0.1)
        }
    }

    @Test fun oEncontroTemOTamanhoDaDificuldadeEHardEhMaiorQueNormal() {
        for (d in Dificuldade.entries) {
            val tamanhos = mutableListOf<Int>()
            encontros(d, d.respiro * 12) { tamanhos += it.bichos.size }
            tamanhos.removeAt(0) // o primeiro encontro é o aquecimento de 5 bichos
            assertTrue("$d: ${tamanhos.min()} a ${tamanhos.max()} bichos", tamanhos.all { it in d.minEncontro..d.maxEncontro })
            assertTrue("$d: o tamanho varia", tamanhos.toSet().size > 1)
        }
        assertTrue(Dificuldade.HARD.minEncontro > Dificuldade.NORMAL.minEncontro)
        assertTrue(Dificuldade.NORMAL.minEncontro > Dificuldade.EASY.maxEncontro)
    }

    @Test fun oBandoCercaEmGruposAtrasEAdiante() {
        fun lados(d: Dificuldade): Pair<Int, Int> {
            var atras = 0
            var adiante = 0
            encontros(d, d.respiro * 12) { p ->
                val n = p.mapa.trilha.size
                for (b in p.bichos) {
                    val i = p.mapa.trilha.indices.minBy { hypot(p.mapa.trilha[it].x - b.x, p.mapa.trilha[it].y - b.y) }
                    val desloca = (i - p.progresso + n / 2).mod(n) - n / 2
                    if (desloca < 0) atras++ else adiante++
                }
            }
            return atras to adiante
        }
        assertEquals("o EASY vem só pela frente", 0, lados(Dificuldade.EASY).first)
        assertTrue("o NORMAL corta a volta por trás", lados(Dificuldade.NORMAL).first > 0)
        val (atras, adiante) = lados(Dificuldade.HARD)
        assertTrue("o HARD cerca dos dois lados: $atras atrás, $adiante adiante", atras > 0 && adiante > 0)
    }

    @Test fun morrerNaoEncurtaORespiro() {
        for (d in listOf(Dificuldade.NORMAL, Dificuldade.HARD)) {
            val nasceu = encontros(d, d.respiro * 2.5, morreEm = 10.0)
            assertTrue("$d: o segundo encontro veio ${nasceu[1] - nasceu[0]} s depois do primeiro, antes do respiro de ${d.respiro} s", nasceu[1] - nasceu[0] >= d.respiro - 0.1)
        }
    }

    @Test fun oProximoEncontroEsperaOBandoCairMasNaoParaSempre() {
        val d = Dificuldade.NORMAL
        val vivos = { p: Partida -> while (p.bichos.size < 4) p.bichos += Bicho(RASTEJO, p.jogador.x + 20, p.jogador.y) } // um bando que não cai e não chega
        val p = Partida(Mapa.carregar("grande"), 70, d, 1)
        p.jogador.vida = 1e9
        val nasceu = mutableListOf<Double>()
        var t = 0.0
        while (t < d.respiro + 40) {
            if (nasceu.isNotEmpty()) vivos(p)
            if (p.passo(dt, Entrada()).eventos.any { it.tipo == TipoDeEvento.NASCEU_ENCONTRO }) { nasceu += t; p.bichos.clear() }
            t += dt
        }
        assertTrue("o encontro seguinte nasceu em ${nasceu.getOrNull(1)} s com o bando de pé", nasceu.size == 2 && nasceu[1] - nasceu[0] > d.respiro + 20)
    }

    @Test fun osProjeteisDoBichoSeguemADificuldade() {
        fun velocidade(d: Dificuldade): Double {
            val p = Partida(Mapa.carregar("exemplo"), 70, d, 1)
            p.jogador.x = 10.5; p.jogador.y = 10.5
            val cuspidor = Bicho(CUSPIDOR, 16.5, 10.5)
            p.bichos += cuspidor
            cuspidor.fase = Fase.AVISO
            cuspidor.tempo = CUSPIDOR.aviso * d.aviso
            p.passo(dt, Entrada())
            return p.projeteis.first { it.doBicho }.let { hypot(it.vx, it.vy) }
        }
        assertEquals(4.5 * Dificuldade.EASY.projetil, velocidade(Dificuldade.EASY), 1e-9)
        assertEquals(4.5 * Dificuldade.HARD.projetil, velocidade(Dificuldade.HARD), 1e-9)
        assertTrue(Dificuldade.HARD.projetil > Dificuldade.NORMAL.projetil && Dificuldade.NORMAL.projetil > Dificuldade.EASY.projetil)
    }

    /** Sem bicho vivo, a rua não fica vazia por mais que o `fluxo` da dificuldade: um bicho sai da vista. */
    @Test fun aRuaNuncaFicaVaziaPorMaisQueOFluxo() {
        for (d in Dificuldade.entries) {
            val p = Partida(Mapa.carregar("grande"), 70, d, 1)
            p.jogador.vida = 1e9
            var t = 0.0
            var ultimo = 0.0
            var maior = 0.0
            while (t < 400) {
                p.passo(dt, Entrada())
                t += dt
                if (p.bichos.isNotEmpty()) { maior = maxOf(maior, t - ultimo); ultimo = t; p.bichos.clear() }
            }
            assertTrue("$d: ficou $maior s sem bicho vivo, mais que o fluxo de ${d.fluxo} s", maior <= d.fluxo + 0.2)
        }
    }

    /** Parado, o jogador leva o encontro para perto, mas o bando nunca nasce a menos de 3 células dele (a punição é devagar e tem piso). */
    @Test fun ficarParadoNaoColaOBandoNoJogador() {
        for (d in Dificuldade.entries) {
            val distancias = mutableListOf<Double>()
            encontros(d, d.respiro * 3.5) { p -> distancias += p.bichos.minOf { hypot(it.x - p.jogador.x, it.y - p.jogador.y) } }
            assertTrue("$d: só ${distancias.size} encontros", distancias.size >= 3)
            assertTrue("$d: um bicho nasceu a ${distancias.min()} células do jogador parado", distancias.all { it >= 3.0 })
        }
    }

    /** O encontro e o bicho solto nascem com a vida do tipo (o elite, o dobro) em toda dificuldade: a dificuldade não faz esponja de bala. */
    @Test fun aVidaDosBichosNaoSegueADificuldade() {
        for (d in Dificuldade.entries) {
            val p = Partida(Mapa.carregar("grande"), 70, d, 1)
            p.jogador.vida = 1e9
            var vistos = 0
            repeat(30 * 400) {
                p.passo(dt, Entrada())
                p.bichos.forEach { vistos++; assertEquals("$d: ${it.tipo.id}", it.tipo.vida * (if (it.elite) 2 else 1), it.vida.toInt()) }
                p.bichos.clear()
            }
            assertTrue("$d: só $vistos bichos", vistos > 20)
        }
    }

    /** A fração das mortes de elite que soltam vida, com a mesma semente. */
    private fun vidaDoElite(d: Dificuldade): Double {
        val p = Partida(Mapa.carregar("grande"), 70, d, 1)
        repeat(2000) { p.matar(Bicho(RASTEJO, p.jogador.x, p.jogador.y, elite = true)) }
        return p.itens.count { it.tipo == TipoDeItem.VIDA } / 2000.0
    }

    @Test fun oEliteDoHardNaoAnulaARaridadeDaVida() {
        assertEquals(1.0, vidaDoElite(Dificuldade.NORMAL), 1e-9)
        assertEquals(Dificuldade.HARD.chanceDeVida, vidaDoElite(Dificuldade.HARD), 0.02)
    }

    @Test fun osNumerosDoHardSaoDeVerdade() {
        val h = Dificuldade.HARD
        val n = Dificuldade.NORMAL
        assertTrue("o dano do HARD é no máximo 2x o do NORMAL", h.dano >= 1.6 && h.dano > n.dano && n.dano >= 1.0 && h.dano <= 2 * n.dano)
        assertTrue("nenhum bicho comum derruba de vida cheia com um golpe", TEMAS.flatMap { it.bichos + it.chefe }.all { it.dano * h.dano < 100 })
        assertTrue(h.chanceDeVida <= 0.08 && h.chanceDeVida < n.chanceDeVida)
        assertTrue(h.velocidade >= 1.25 && h.projetil >= 1.3 * n.projetil && h.aviso <= 0.75)
        assertTrue("o bando do HARD é pelo menos 1,25x o do NORMAL", h.minEncontro + h.maxEncontro >= 1.25 * (n.minEncontro + n.maxEncontro) && h.grupos > n.grupos)
        assertEquals(1.0 / 6, chanceDeElite(h), 1e-9)
        assertTrue(Dificuldade.EASY.autoFire && !n.autoFire && !h.autoFire)
    }

    /** Nenhum golpe (nem a explosão do barril) tira mais que o teto de vida cheia, e um golpe não destrói o buggy nem o carro. */
    @Test fun umGolpeNaoDerrubaDeVidaCheiaNemDestroiUmVeiculo() {
        for (d in Dificuldade.entries) {
            val p = Partida(Mapa.carregar("deserto"), 70, d, 1)
            p.ferir(1000.0)
            assertTrue("$d: um golpe deixou o piloto com ${p.jogador.vida}", p.jogador.vida >= 40)
            val v = p.veiculos.first()
            p.jogador.x = v.x; p.jogador.y = v.y
            p.passo(dt, Entrada(dirigir = true))
            val antes = p.dirigindo!!.vida
            p.ferir(1000.0)
            assertTrue("$d: um golpe destruiu o veículo (${p.dirigindo?.vida})", p.dirigindo != null && p.dirigindo!!.vida >= antes - 60)
        }
    }

    /** O encontro forçado com o bando ainda de pé nunca passa do teto de bichos vivos. */
    @Test fun oEncontroNuncaPassaDoTetoDeBichosVivos() {
        val p = Partida(Mapa.carregar("grande"), 70, Dificuldade.HARD, 1)
        p.jogador.vida = 1e9
        var maior = 0
        var t = 0.0
        while (t < Dificuldade.HARD.respiro + 60) {
            while (p.bichos.size < Partida.MAX_VIVOS - 1) p.bichos += Bicho(RASTEJO, p.jogador.x + 20, p.jogador.y)
            p.passo(dt, Entrada())
            maior = maxOf(maior, p.bichos.size)
            t += dt
        }
        assertTrue("chegou a $maior bichos vivos", maior <= Partida.MAX_VIVOS)
    }

    /** Quem já matou em bando mais que o relógio da dificuldade pede espera o encontro: a partida dura o mesmo para quem mata depressa. */
    @Test fun quemMataAdiantadoEsperaOProximoEncontro() {
        val d = Dificuldade.NORMAL
        val p = Partida(Mapa.carregar("grande"), 70, d, 1)
        p.jogador.vida = 1e9
        val nasceu = mutableListOf<Double>()
        var t = 0.0
        while (t < 150) {
            if (p.passo(dt, Entrada()).eventos.any { it.tipo == TipoDeEvento.NASCEU_ENCONTRO }) nasceu += t
            p.bichos.toList().forEach { it.levar(1000, p) } // mata tudo na hora
            t += dt
        }
        assertTrue("o segundo encontro veio ${nasceu[1] - nasceu[0]} s depois do primeiro: devia esperar além do respiro de ${d.respiro} s", nasceu[1] - nasceu[0] > d.respiro + 5)
    }
}
