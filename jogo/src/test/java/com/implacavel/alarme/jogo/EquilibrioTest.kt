package com.implacavel.alarme.jogo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * O equilíbrio medido pelo piloto (a meta é sempre 70): o NORMAL leva de 8 a 10 min e o piloto cai 1 ou 2 vezes, o HARD o derruba
 * 3 vezes ou mais e ainda fecha em 14 min, o EASY quase nunca o derruba. Cada dificuldade joga 6 sementes em 2 mapas (o de exemplo e o
 * bairro de 128 x 128); a simulação é determinística, então o resultado é o mesmo toda vez. Se um número destes quebrar depois de
 * mexer no jogo, a `Dificuldade` ou o `Piloto` pedem retoque, não o teste.
 */
class EquilibrioTest {
    private companion object {
        val mapas = listOf("exemplo", "grande")
        val sementes = (1L..6L).toList()
        val partidas: Map<Dificuldade, List<Metricas>> by lazy {
            Dificuldade.entries.associateWith { d -> mapas.flatMap { id -> sementes.map { Simulacao.rodar(Mapa.carregar(id), 70, d, it, limite = 1200.0) } } }
        }
    }

    private fun media(d: Dificuldade, f: (Metricas) -> Double) = partidas.getValue(d).map(f).average()

    @Test fun normalLevaDe8a10MinEOPilotoCaiUmaOuDuasVezes() {
        val tempo = media(Dificuldade.NORMAL) { it.ate!! }
        val mortes = media(Dificuldade.NORMAL) { it.mortesDoJogador.toDouble() }
        println("NORMAL: tempo médio %.0f s, mortes médias %.2f".format(tempo, mortes))
        assertTrue("tempo médio $tempo s", tempo in 480.0..600.0)
        assertTrue("mortes médias $mortes", mortes in 0.9..2.2)
        assertTrue("alguma partida passou de 4 mortes", partidas.getValue(Dificuldade.NORMAL).all { it.mortesDoJogador <= 4 })
    }

    @Test fun hardDerrubaOPilotoPeloMenosTresVezesEAindaFechaEm14Min() {
        val todas = partidas.getValue(Dificuldade.HARD)
        val mortes = media(Dificuldade.HARD) { it.mortesDoJogador.toDouble() }
        println("HARD: mortes médias %.2f, mínima %d, tempo máximo %.0f s".format(mortes, todas.minOf { it.mortesDoJogador }, todas.maxOf { it.ate!! }))
        assertTrue("mortes médias $mortes", mortes >= 3.5)
        assertTrue("alguma partida teve só ${todas.minOf { it.mortesDoJogador }} mortes", todas.all { it.mortesDoJogador >= 2 })
        assertTrue("alguma passou de 14 min", todas.all { it.ate!! <= 14 * 60 })
    }

    @Test fun easyTerminaSemMorrerQuaseSempre() {
        val todas = partidas.getValue(Dificuldade.EASY)
        assertTrue("o EASY derrubou o piloto ${todas.sumOf { it.mortesDoJogador }} vezes em ${todas.size} partidas", todas.sumOf { it.mortesDoJogador } <= 1)
        assertTrue("tempo médio ${media(Dificuldade.EASY) { it.ate!! }}", media(Dificuldade.EASY) { it.ate!! } in 450.0..620.0)
    }

    @Test fun cadaDificuldadeEMaisDuraQueAAnterior() {
        val mortes = Dificuldade.entries.map { d -> media(d) { it.mortesDoJogador.toDouble() } }
        assertTrue("mortes por dificuldade $mortes", mortes[0] < mortes[1] && mortes[1] < mortes[2])
    }

    @Test fun oPilotoAndaEmTodasAsDificuldades() {
        for (d in Dificuldade.entries) for (m in partidas.getValue(d)) {
            assertTrue("$d andou ${m.andando}", m.andando >= 0.6)
            assertTrue("$d ficou parado ${m.maiorParado} s", m.maiorParado < 20.0)
            assertEquals("$d: $m", 0, m.presos)
        }
    }
}
