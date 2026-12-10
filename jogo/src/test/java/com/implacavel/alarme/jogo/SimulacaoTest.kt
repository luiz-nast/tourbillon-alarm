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
            assertEquals("$id $d: bicho preso: $m", 0, m.presos)
        }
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
