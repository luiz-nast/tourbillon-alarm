package com.implacavel.alarme.jogo

import java.util.concurrent.Executors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** O piloto joga os mapas inteiros, sem desenhar, e o render desenha um quadro. */
class SimulacaoTest {
    /** Os mapas do índice e o `grande`, o bairro de teste de 128 x 128 (`src/test/resources`, fora do índice). */
    private val mapas = Mapa.ids + "grande"

    @Test fun todoMapaTerminaComDezMortesEmCadaDificuldade() {
        for (id in mapas) for (d in Dificuldade.entries) {
            val m = Simulacao.rodar(Mapa.carregar(id), 10, d, limite = 300.0)
            assertTrue("$id $d não chegou a 10 em 300 s: $m", m.ate != null)
        }
    }

    /** Imprime a tabela de métricas (uma linha por mapa, dificuldade e semente) e confere o que vale para todo mapa: termina, anda e não prende bicho. */
    @Test fun todoMapaTerminaComSetentaMortesEmCadaDificuldadeEAndaMais() {
        val linhas = mutableListOf<String>()
        for (id in mapas) for (d in Dificuldade.entries) for (semente in 1L..2L) {
            val m = Simulacao.rodar(Mapa.carregar(id), 70, d, semente, limite = 1200.0)
            linhas += "$id $d semente $semente: $m"
            assertTrue("$id $d não chegou a 70 em 1200 s: $m", m.ate != null)
            assertTrue("$id $d: passou de 14 min: $m", m.ate!! <= 14 * 60)
            assertTrue("$id $d andou ${m.andando}", m.andando >= 0.6)
            assertTrue("$id $d ficou parado ${m.maiorParado} s", m.maiorParado < 20.0)
            assertEquals("$id $d: $m", 0, m.presos)
        }
        println("Tabela de métricas (meta 70):\n${linhas.joinToString("\n")}")
    }

    /** Segue além da meta por 150 s: a janela de bicho preso é de 60 s, mais que o tempo até 10 mortes. */
    @Test fun nenhumBichoFicaPresoEmCadaDificuldade() {
        for (id in mapas) for (d in Dificuldade.entries) {
            val m = Simulacao.rodar(Mapa.carregar(id), 10_000, d, limite = 150.0, pararNaMeta = false)
            assertEquals("$id $d: bicho preso: $m", 0, m.presos)
        }
    }

    /** O bicho que treme entre duas células (numa porta) soma caminho mas não sai do lugar: está preso. Quem anda em círculo se afasta, e não está. */
    @Test fun medidorPegaOBichoQueTremulaEnaoQuemAndaEmCirculo() {
        fun presos(posicao: (Int) -> Pair<Double, Double>): Int {
            val p = Partida(Mapa.carregar("exemplo"), 70, Dificuldade.EASY, 1)
            p.jogador.x = 10.5; p.jogador.y = 10.5
            val b = Bicho(RASTEJO, 30.5, 10.5)
            p.bichos += b
            val medidor = Medidor(p)
            val estado = Estado(100, 100, 0, false, 0.0, true, false, false, null, emptyList())
            repeat(30 * 62) { i -> posicao(i).let { (x, y) -> b.x = x; b.y = y }; medidor.passo(1.0 / 30, estado) }
            return medidor.resultado().presos
        }
        assertEquals("tremulando entre duas células", 1, presos { i -> (if (i % 2 == 0) 30.2 else 30.8) to 10.5 })
        assertEquals("andando em círculo de 5 células", 0, presos { i -> 30.5 + 5 * kotlin.math.cos(i / 30.0) to 10.5 + 5 * kotlin.math.sin(i / 30.0) })
    }

    @Test fun todoPontoDeNascerEAlcancavelDoSpawnDoJogador() {
        for (id in mapas) for (d in Dificuldade.entries) {
            val p = Partida(Mapa.carregar(id), 70, d, 3)
            val m = p.mapa
            val campo = p.distancias(m.nascer.x.toInt(), m.nascer.y.toInt())
            fun alcanca(x: Double, y: Double) = campo[y.toInt() * m.largura + x.toInt()] >= 0
            assertTrue("$id: o chefe nasce onde não chega", alcanca(m.marco.x, m.marco.y))
            m.trilha.forEach { assertTrue("$id: a trilha tem $it inalcançável", alcanca(it.x, it.y)) }
            // cada encontro nasce em ponto que o jogador alcança (a Partida o joga sozinha, parada, 7 encontros de cada vez)
            p.jogador.vida = 1e9
            repeat(30 * 400) {
                val e = p.passo(1.0 / 30, Entrada())
                if (e.eventos.any { it.tipo == TipoDeEvento.NASCEU_ENCONTRO }) {
                    p.bichos.forEach { assertTrue("$id $d: bicho nasceu em (${it.x}, ${it.y}) sem caminho até o jogador", alcanca(it.x, it.y)) }
                    p.bichos.clear()
                }
            }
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

    @Test fun medidorAcusaOPilotoParado() {
        val p = Partida(Mapa.carregar("exemplo"), 10_000, Dificuldade.EASY, 1)
        p.jogador.vida = 1e9
        val medidor = Medidor(p)
        repeat(30 * 40) { medidor.passo(1.0 / 30, p.passo(1.0 / 30, Entrada())) }
        assertTrue("parado 40 s: ${medidor.resultado()}", medidor.resultado().maiorParado > 25 && medidor.resultado().andando < 0.4)
    }

    @Test fun renderDesenhaUmQuadroCompletoComUmaThreadSo() {
        val executor = Executors.newSingleThreadExecutor()
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
        val piloto = Piloto()
        repeat(30 * 10) { p.passo(1.0 / 30, piloto.entrada(p)) }
        val pixels = IntArray(320 * 180)
        Render(executor).renderizar(pixels, 320, 180, p)
        executor.shutdownNow()
        assertTrue(pixels.all { it ushr 24 == 0xFF })
        assertTrue(pixels.toSet().size > 200)
    }
}
