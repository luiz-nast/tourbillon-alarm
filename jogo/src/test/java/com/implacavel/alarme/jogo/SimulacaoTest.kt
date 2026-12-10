package com.implacavel.alarme.jogo

import java.util.concurrent.Executors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** O piloto joga os mapas inteiros, sem desenhar, e o render desenha um quadro. */
class SimulacaoTest {
    @Test fun todoMapaTerminaComDezMortesEmCadaDificuldade() {
        for (id in Mapa.ids) for (d in Dificuldade.entries) {
            val m = Simulacao.rodar(Mapa.carregar(id), 10, d, limite = 300.0)
            println("$id $d: $m")
            assertTrue("$id $d não chegou a 10 em 300 s: $m", m.ate != null)
        }
    }

    /** Segue além da meta por 150 s: a janela de bicho preso é de 60 s, mais que o tempo até 10 mortes. */
    @Test fun nenhumBichoFicaPresoEmCadaDificuldade() {
        for (id in Mapa.ids) for (d in Dificuldade.entries) {
            val m = Simulacao.rodar(Mapa.carregar(id), 10_000, d, limite = 150.0, pararNaMeta = false)
            assertEquals("$id $d: bicho preso: $m", 0, m.presos)
        }
    }

    @Test fun medidorAcusaBichoEmBolsaoIsolado() {
        val p = Partida(Mapa.carregar("exemplo"), 10_000, Dificuldade.NORMAL, 1)
        p.bichosDoTema = listOf(RASTEJO) // a explosão de uma Bolha perto do bolsão o mataria
        val parede = (0 until p.mapa.largura * p.mapa.altura).first { p.mapa.celula(it % p.mapa.largura, it / p.mapa.largura).parede != null && !p.mapa.celula(it % p.mapa.largura, it / p.mapa.largura).passa }
        p.bichos += Bicho(RASTEJO, parede % p.mapa.largura + 0.5, parede / p.mapa.largura + 0.5) // sem caminho até o jogador
        p.jogador.vida = 1e9 // parado, sem morrer: morrer limpa os bichos
        val medidor = Medidor(p)
        repeat(30 * 130) { medidor.passo(1.0 / 30, p.passo(1.0 / 30, Entrada())) }
        assertTrue(medidor.resultado().presos >= 1)
    }

    @Test fun simulacaoDeSetentaMortesTambemTermina() {
        val m = Simulacao.rodar(Mapa.carregar("exemplo"), 70, Dificuldade.NORMAL, limite = 900.0)
        println("exemplo 70: $m")
        assertTrue("não chegou a 70: $m", m.ate != null)
        assertEquals(0, m.presos)
    }

    @Test fun renderDesenhaUmQuadroCompletoComUmaThreadSo() {
        val executor = Executors.newSingleThreadExecutor()
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
        repeat(30 * 10) { p.passo(1.0 / 30, Piloto().entrada(p)) }
        val pixels = IntArray(320 * 180)
        Render(executor).renderizar(pixels, 320, 180, p)
        executor.shutdownNow()
        assertTrue(pixels.all { it ushr 24 == 0xFF })
        assertTrue(pixels.toSet().size > 200)
    }
}
