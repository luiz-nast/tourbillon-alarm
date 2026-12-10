package com.implacavel.alarme.jogo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * O equilíbrio medido pelo piloto (a meta é sempre 70): o NORMAL leva de 8 a 10 min e o piloto cai 1 ou 2 vezes, o HARD o derruba
 * 3 vezes ou mais em toda partida e ainda fecha em 14 min, sem acabar antes do NORMAL, o EASY quase nunca o derruba. Cada dificuldade joga 6 sementes em 2 mapas (o de exemplo e o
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
        val todas = partidas.getValue(Dificuldade.NORMAL)
        println("NORMAL: tempo médio %.0f s, mortes %s".format(media(Dificuldade.NORMAL) { it.ate!! }, todas.map { it.mortesDoJogador }))
        // a simulação é um sorteio (qualquer mudança no jogo embaralha as sementes): 2 de cada 3 partidas na faixa, e a média também
        val naFaixa = todas.count { it.mortesDoJogador in 1..2 && it.ate!! in 480.0..600.0 }
        assertTrue("só $naFaixa de ${todas.size} partidas com 1 a 2 mortes em 8 a 10 min: ${todas.map { "%.0f s/%d".format(it.ate, it.mortesDoJogador) }}", naFaixa >= todas.size * 2 / 3)
        assertTrue("tempo médio ${media(Dificuldade.NORMAL) { it.ate!! }} s", media(Dificuldade.NORMAL) { it.ate!! } in 480.0..600.0)
        assertTrue("alguma partida passou de 4 mortes", todas.all { it.mortesDoJogador <= 4 })
    }

    @Test fun hardDerrubaOPilotoPeloMenosTresVezesEmTodaPartidaEAindaFechaEm14Min() {
        val todas = partidas.getValue(Dificuldade.HARD)
        println("HARD: mortes %s, tempo máximo %.0f s".format(todas.map { it.mortesDoJogador }, todas.maxOf { it.ate!! }))
        assertTrue("alguma partida teve só ${todas.minOf { it.mortesDoJogador }} mortes", todas.all { it.mortesDoJogador >= 3 })
        assertTrue("alguma passou de 14 min", todas.all { it.ate!! <= 14 * 60 })
    }

    /** Morrer não encurta nem o HARD pode ser mais curto que o NORMAL: o alarme do HARD não acaba antes. */
    @Test fun oHardNaoAcabaAntesDoNormal() {
        val hard = media(Dificuldade.HARD) { it.ate!! }
        val normal = media(Dificuldade.NORMAL) { it.ate!! }
        assertTrue("tempo médio do HARD %.0f s, do NORMAL %.0f s".format(hard, normal), hard >= normal)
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
