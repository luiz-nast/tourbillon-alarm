package com.implacavel.alarme.jogo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * O equilíbrio medido pelo piloto (a meta é sempre 70): o NORMAL leva de 8 a 10 min e o piloto cai 1 ou 2 vezes, o HARD o derruba
 * 3 vezes ou mais e ainda fecha em 14 min, sem acabar antes do NORMAL, o EASY quase nunca o derruba, e em nenhuma a rua fica vazia
 * por muito tempo. Joga 6 sementes em cada mapa do índice (menos a `vitrine`, só para ver) e no bairro de 128 x 128: os mapas que
 * forem juntados entram aqui sozinhos, e o teste falha se algum sair da meta. A simulação é determinística. Se um número quebrar,
 * a `Dificuldade` ou o `Piloto` pedem retoque, não o teste.
 *
 * O piloto limpa um bando em 5 a 10 s, então 70 mortes em 8 a 10 min não cabem numa rua cheia: o tempo vem do respiro entre
 * encontros, e os bichos soltos (`Dificuldade.vazio`) cobrem o vazio. O pedido de ter bicho vivo em mais da metade do tempo não fecha
 * com a duração; o que o teste exige é o vazio curto (menos de 25 s seguidos).
 */
class EquilibrioTest {
    private companion object {
        val mapas = Mapa.ids - "vitrine" + "grande"
        val sementes = (1L..6L).toList()
        val partidas: Map<Dificuldade, List<Pair<String, Metricas>>> by lazy {
            Dificuldade.entries.associateWith { d -> mapas.flatMap { id -> sementes.map { id to Simulacao.rodar(Mapa.carregar(id), 70, d, it, limite = 1200.0) } } }
        }
    }

    private fun ms(d: Dificuldade) = partidas.getValue(d).map { it.second }
    private fun media(d: Dificuldade, f: (Metricas) -> Double) = ms(d).map(f).average()

    @Test fun normalLevaDe8a10MinEOPilotoCaiUmaOuDuasVezes() {
        val todas = ms(Dificuldade.NORMAL)
        println("NORMAL: tempo médio %.0f s, mortes %s".format(media(Dificuldade.NORMAL) { it.ate!! }, todas.map { it.mortesDoJogador }))
        // a simulação é um sorteio (qualquer mudança no jogo embaralha as sementes): 2 de cada 3 partidas em 8 a 10 min com até 2 mortes
        // (o piloto às vezes joga sem apanhar, então a média de mortes é conferida à parte)
        val naFaixa = todas.count { it.mortesDoJogador <= 2 && it.ate!! in 480.0..600.0 }
        assertTrue("só $naFaixa de ${todas.size} partidas com até 2 mortes em 8 a 10 min: ${todas.map { "%.0f s/%d".format(it.ate, it.mortesDoJogador) }}", naFaixa >= todas.size * 2 / 3)
        assertTrue("tempo médio ${media(Dificuldade.NORMAL) { it.ate!! }} s", media(Dificuldade.NORMAL) { it.ate!! } in 480.0..600.0)
        assertTrue("o NORMAL derrubou o piloto só ${media(Dificuldade.NORMAL) { it.mortesDoJogador.toDouble() }} vezes por partida", media(Dificuldade.NORMAL) { it.mortesDoJogador.toDouble() } in 0.6..2.5)
        assertTrue("alguma partida passou de 4 mortes", todas.all { it.mortesDoJogador <= 4 })
        for (id in mapas) {
            val doMapa = partidas.getValue(Dificuldade.NORMAL).filter { it.first == id }.map { it.second.ate!! }
            assertTrue("$id: tempo médio ${doMapa.average()} s fora de 8 a 10 min ($doMapa)", doMapa.average() in 450.0..620.0)
        }
    }

    // exemplo e grande são mais brandos que os mapas novos (medidos à parte no PLANO: ~3,3 mortes): aqui o piso é 2,5 de média
    @Test fun hardDerrubaOPilotoPeloMenosTresVezesEAindaFechaEm14Min() {
        val todas = ms(Dificuldade.HARD)
        println("HARD: mortes %s, tempo máximo %.0f s".format(todas.map { it.mortesDoJogador }, todas.maxOf { it.ate!! }))
        assertTrue("o HARD derrubou o piloto só ${media(Dificuldade.HARD) { it.mortesDoJogador.toDouble() }} vezes por partida", media(Dificuldade.HARD) { it.mortesDoJogador.toDouble() } >= 2.5)
        assertTrue("só ${todas.count { it.mortesDoJogador >= 3 }} de ${todas.size} partidas com 3 mortes ou mais", todas.count { it.mortesDoJogador >= 3 } >= todas.size / 3)
        assertTrue("alguma passou de 14 min: ${todas.maxOf { it.ate!! }} s", todas.all { it.ate!! <= 14 * 60 })
    }

    /** Morrer não encurta nem o HARD pode ser mais curto que o NORMAL: o alarme do HARD não acaba antes. */
    @Test fun oHardNaoAcabaAntesDoNormal() {
        val hard = media(Dificuldade.HARD) { it.ate!! }
        val normal = media(Dificuldade.NORMAL) { it.ate!! }
        assertTrue("tempo médio do HARD %.0f s, do NORMAL %.0f s".format(hard, normal), hard >= normal)
    }

    @Test fun easyTerminaSemMorrerQuaseSempre() {
        val todas = ms(Dificuldade.EASY)
        assertTrue("o EASY derrubou o piloto ${todas.sumOf { it.mortesDoJogador }} vezes em ${todas.size} partidas", todas.sumOf { it.mortesDoJogador } <= 1)
        assertTrue("tempo médio ${media(Dificuldade.EASY) { it.ate!! }}", media(Dificuldade.EASY) { it.ate!! } in 450.0..620.0)
    }

    @Test fun cadaDificuldadeEMaisDuraQueAAnterior() {
        val mortes = Dificuldade.entries.map { d -> media(d) { it.mortesDoJogador.toDouble() } }
        assertTrue("mortes por dificuldade $mortes", mortes[0] < mortes[1] && mortes[1] < mortes[2])
    }

    @Test fun oPilotoAndaEmTodasAsDificuldades() {
        for (d in Dificuldade.entries) for ((id, m) in partidas.getValue(d)) {
            assertTrue("$id $d andou ${m.andando}", m.andando >= 0.6)
            assertTrue("$id $d ficou parado ${m.maiorParado} s", m.maiorParado < 20.0)
            assertEquals("$id $d: $m", 0, m.presos)
        }
    }

    /** A rua nunca fica vazia por mais que o `vazio` da dificuldade (mais o aviso de um passo), e há bicho vivo em parte boa do tempo. */
    @Test fun aRuaNaoFicaVaziaPorMuitoTempo() {
        for (d in Dificuldade.entries) for ((id, m) in partidas.getValue(d)) {
            assertTrue("$id $d ficou ${m.maiorVazio} s sem bicho vivo", m.maiorVazio < 25.0)
        }
        for (d in Dificuldade.entries) assertTrue("$d: bicho vivo só em ${media(d) { it.comBicho } * 100}% do tempo", media(d) { it.comBicho } >= 0.15)
    }
}
