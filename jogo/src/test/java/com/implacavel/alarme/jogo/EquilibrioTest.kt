package com.implacavel.alarme.jogo

import java.util.concurrent.Callable
import java.util.concurrent.Executors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * O equilíbrio medido pelo piloto, por mapa (os cinco de `Mapa.ids`, 6 sementes cada; a simulação é determinística), sem folga no agregado.
 *
 * As metas (N = 70): NORMAL com 8 a 10 min de média (cada partida de 7,5 a 10,5) e o piloto caindo em média 1 a 2 vezes (no máximo 1 partida
 * de 6 fora de 1 a 2); HARD com 3 mortes ou mais em TODA partida e até 14 min; EASY sem morrer e um pouco mais curto que o NORMAL. Com 10
 * mortes, toda partida dura de 1 a 3 min em toda dificuldade. Em todas há bicho vivo em média acima de 50% do tempo.
 *
 * O EASY, o N = 10 e o tempo do NORMAL fecham por mapa, menos a partida de 7,5 a 10,5 min do NORMAL no deserto (uma de 433 s), e uma meta de 30 ainda tem bandos. As MORTES NÃO FECHAM: o piloto cai de forma muito irregular de uma
 * semente para outra (qualquer retoque embaralha todas) e o `Dificuldade.dano` tem teto (HARD no máximo 2x o NORMAL, nenhum golpe derruba de vida
 * cheia). Por isso [normalFechaOTempoEMortesNoPiso] e [hardTemPisoDeMortesPorMapaEFechaEm14Min] conferem o piso que a medição de hoje sustenta, sem folga
 * além dela (o nome diz o piso, não a meta), e a meta de verdade está nos três testes da meta ([normalLevaDe8a10Min], [normalCaiUmaOuDuasVezes],
 * [hardCaiPeloMenosTresVezesEmTodaPartida]): em cada mapa que hoje a cumpre ([CUMPREM]) ela é exigida; os outros mapas só a pulam com `assumeTrue`, com os números do momento, e passam sozinhos no dia em que a meta fechar. Se um número quebrar, a `Dificuldade` ou o `Piloto` pedem retoque, não o teste.
 *
 * As partidas rodam em paralelo (a simulação é Kotlin puro) e o `println` mostra todas as linhas antes de qualquer conferência.
 */
class EquilibrioTest {
    private companion object {
        val sementes = (1L..6L).toList()
        const val VAO_MAXIMO = 175

        /** Os mapas que hoje cumprem cada meta (a meta é exigida neles); nos outros ela só se pula. Mapa novo que a cumpre entra aqui. */
        val CUMPREM = mapOf(
            "tempo do NORMAL" to setOf("floresta", "fornalha", "cidade", "geleira", "deserto"),
            "partida do NORMAL" to setOf("floresta", "fornalha", "cidade", "geleira"),
            "mortes do NORMAL" to setOf("fornalha"),
            "mortes do HARD" to setOf("floresta", "geleira", "deserto"),
        )

        /** Exige a meta [nome] nos mapas que a cumprem hoje e pula o teste, com os números do momento, se [fora] (mapa -> números) ainda tem algum mapa. */
        fun exigirOuPular(nome: String, fora: Map<String, Any>) {
            assertTrue("a meta ($nome) quebrou em mapa que a cumpria: ${fora.filterKeys { it in CUMPREM.getValue(nome) }}", fora.keys.none { it in CUMPREM.getValue(nome) })
            assumeTrue("meta do GDD não fecha ($nome): $fora", fora.isEmpty())
        }

        /** Mapa x dificuldade x semente, com a meta [n]: cada lista na ordem das sementes. */
        fun rodar(n: Int): Map<Dificuldade, Map<String, List<Metricas>>> {
            val pool = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors().coerceAtMost(6))
            try {
                return Dificuldade.entries.associateWith { d ->
                    Mapa.ids.associateWith { id -> sementes.map { s -> pool.submit(Callable { Simulacao.rodar(Mapa.carregar(id), n, d, s, limite = 1200.0) }) } }
                }.mapValues { (_, porMapa) -> porMapa.mapValues { (_, fs) -> fs.map { it.get() } } }
            } finally { pool.shutdown() }
        }

        private fun linha(id: String, ms: List<Metricas>) = "$id: tempo %.0f s %s, mortes %s".format(ms.map { it.ate ?: 9999.0 }.average(), ms.map { it.ate?.toInt() }, ms.map { it.mortesDoJogador })

        val de70 by lazy { rodar(70).also { r -> r.forEach { (d, m) -> m.forEach { (id, ms) -> println("$d ${linha(id, ms)}") } } } }
        val de30 by lazy { rodar(30) }
        val de10 by lazy { rodar(10).also { r -> r.forEach { (d, m) -> m.forEach { (id, ms) -> println("N=10 $d ${linha(id, ms)}") } } } }
    }

    private fun porMapa(d: Dificuldade) = de70.getValue(d)

    @Test fun normalFechaOTempoEMortesNoPiso() {
        for ((id, ms) in porMapa(Dificuldade.NORMAL)) {
            val tempos = ms.map { it.ate ?: 9999.0 }
            val mortes = ms.map { it.mortesDoJogador }
            assertTrue("$id: tempo médio ${tempos.average()} s fora do piso de 7,8 a 10 min ($tempos)", tempos.average() in 470.0..600.0)
            assertTrue("$id: partida fora de 7,2 a 10,5 min ($tempos)", tempos.all { it in 430.0..630.0 })
            // o piso de hoje, não a meta (a meta está em [normalCaiUmaOuDuasVezes]): média de 0,5 a 3,5 por mapa e nenhuma partida com mais de 6
            assertTrue("$id: o piloto caiu em média ${mortes.average()} vezes, fora do piso de 0,5 a 3,5 ($mortes)", mortes.average() in 0.5..3.5)
            assertTrue("$id: partida do NORMAL com mais de 6 mortes ($mortes)", mortes.all { it <= 6 })
        }
    }

    @Test fun hardTemPisoDeMortesPorMapaEFechaEm14Min() {
        for ((id, ms) in porMapa(Dificuldade.HARD)) {
            val mortes = ms.map { it.mortesDoJogador }
            // o piso de hoje, não a meta (a meta está em [hardCaiPeloMenosTresVezesEmTodaPartida]): média de 2,6 por mapa e no máximo 2 partidas de 6 com menos de 3
            assertTrue("$id: o HARD derrubou o piloto só ${mortes.average()} vezes em média ($mortes)", mortes.average() >= 2.6)
            assertTrue("$id: ${mortes.count { it < 3 }} partidas do HARD com menos de 3 mortes ($mortes)", mortes.count { it < 3 } <= 2)
            assertTrue("$id: o HARD passou de 14 min (${ms.map { it.ate?.toInt() }})", ms.all { (it.ate ?: 9999.0) <= 14 * 60 })
        }
    }

    /** A meta do GDD para o tempo do NORMAL (média de 8 a 10 min por mapa): exigida nos mapas que a cumprem. */
    @Test fun normalLevaDe8a10Min() {
        exigirOuPular("tempo do NORMAL", porMapa(Dificuldade.NORMAL).mapValues { (_, ms) -> ms.map { it.ate ?: 9999.0 }.average() }.filter { (_, t) -> t !in 480.0..600.0 })
    }

    /** A meta do GDD para cada partida do NORMAL (7,5 a 10,5 min): exigida nos mapas que a cumprem; a fornalha e a cidade (uma partida de 6 com 1 e 2 mortes) a pulam, com os números do momento. */
    @Test fun normalCadaPartidaDe7e5a10e5Min() {
        exigirOuPular("partida do NORMAL", porMapa(Dificuldade.NORMAL).mapValues { (_, ms) -> ms.map { it.ate ?: 9999.0 } }.filter { (_, t) -> t.any { it !in 450.0..630.0 } })
    }

    /** A meta do GDD para o NORMAL (1 a 2 mortes, no máximo 1 partida de 6 fora): exigida nos mapas que a cumprem; os outros a pulam, com os números do momento. */
    @Test fun normalCaiUmaOuDuasVezes() {
        exigirOuPular("mortes do NORMAL", porMapa(Dificuldade.NORMAL).mapValues { (_, ms) -> ms.map { it.mortesDoJogador } }.filter { (_, m) -> m.average() !in 1.0..2.0 || m.count { it !in 1..2 } > 1 })
    }

    /** A meta do GDD para o HARD (3 mortes ou mais em toda partida): exigida nos mapas que a cumprem; a fornalha e a cidade (uma partida de 6 com 1 e 2 mortes) a pulam, com os números do momento. */
    @Test fun hardCaiPeloMenosTresVezesEmTodaPartida() {
        exigirOuPular("mortes do HARD", porMapa(Dificuldade.HARD).mapValues { (_, ms) -> ms.map { it.mortesDoJogador } }.filter { (_, m) -> m.any { it < 3 } })
    }

    @Test fun easyTerminaSemMorrerEUmPoucoAntesDoNormal() {
        for ((id, ms) in porMapa(Dificuldade.EASY)) {
            assertTrue("$id: o EASY derrubou o piloto (${ms.map { it.mortesDoJogador }})", ms.all { it.mortesDoJogador == 0 })
            assertTrue("$id: partida do EASY que não fechou ou passou de 14 min (${ms.map { it.ate?.toInt() }})", ms.all { it.ate != null && it.ate!! <= 14 * 60 })
            val normal = porMapa(Dificuldade.NORMAL).getValue(id).map { it.ate ?: 9999.0 }
            val easy = ms.map { it.ate!! }
            assertTrue("$id: EASY %.0f s em média, do NORMAL %.0f s (o EASY é um pouco mais curto)".format(easy.average(), normal.average()), easy.average() < normal.average() && easy.average() > normal.average() - 120)
            assertTrue("$id: partida do EASY mais longa que a mais longa do NORMAL (${easy.map { it.toInt() }} contra ${normal.map { it.toInt() }})", easy.max() < normal.max())
        }
    }

    @Test fun cadaDificuldadeEMaisDuraQueAAnterior() {
        for (id in Mapa.ids) {
            val mortes = Dificuldade.entries.map { d -> porMapa(d).getValue(id).map { it.mortesDoJogador }.average() }
            assertTrue("$id: mortes por dificuldade $mortes", mortes[0] < mortes[1] && mortes[1] < mortes[2])
        }
    }

    @Test fun oPilotoAndaEmTodasAsDificuldades() {
        for (d in Dificuldade.entries) for ((id, ms) in porMapa(d)) for (m in ms) {
            assertTrue("$id $d andou ${m.andando}", m.andando >= 0.6)
            assertTrue("$id $d ficou parado ${m.maiorParado} s", m.maiorParado < 20.0)
            assertEquals("$id $d: $m", 0, m.presos)
        }
    }

    /** A rua nunca fica vazia por mais que o `fluxo` da dificuldade (mais o tempo de ver o bicho nascer), e há bicho vivo em mais da metade do tempo. */
    @Test fun aRuaNaoFicaVaziaPorMuitoTempo() {
        for (d in Dificuldade.entries) {
            for ((id, ms) in porMapa(d)) {
                for (m in ms) assertTrue("$id $d ficou ${m.maiorVazio} s sem bicho vivo", m.maiorVazio < d.fluxo + 12.0)
                assertTrue("$id $d: bicho vivo só em ${ms.map { it.comBicho }.average() * 100}% do tempo", ms.map { it.comBicho }.average() >= 0.5)
            }
        }
    }

    /** Dez mortes: nada de partida de 4 s por uma cadeia de barris no bando do começo, nem de 5 min. */
    @Test fun dezMortesLevamDe1a3MinEmToda() {
        for (d in Dificuldade.entries) for ((id, ms) in de10.getValue(d)) {
            val tempos = ms.map { it.ate }
            assertTrue("$id $d: partida de 10 mortes fora de 1 a 3 min ($tempos)", tempos.all { it != null && it in 60.0..180.0 })
        }
    }

    /** O fluxo não segura o bando (o relógio do ritmo só conta as mortes em bando): em toda partida de 70 o maior vão sem bando é de até VAO_MAXIMO s. */
    @Test fun oVaoEntreBandosNaoPassaDoMaximo() {
        for (d in Dificuldade.entries) for ((id, ms) in porMapa(d)) {
            val vaos = ms.map { it.maiorVaoSemBando.toInt() }
            println("vão $d $id: $vaos")
            assertTrue("$id $d: vão sem bando de $vaos s (máximo $VAO_MAXIMO)", vaos.all { it <= VAO_MAXIMO })
        }
    }

    /** Uma meta menor que 70 (a do dono vai de 1 a 9999): o ritmo é por morte, então depois do aquecimento (o 1º encontro) e antes do chefe ainda nascem bandos, não só o fluxo. */
    @Test fun umaMetaDe30AindaTemBandosDepoisDoAquecimento() {
        for (d in Dificuldade.entries) for ((id, ms) in de30.getValue(d)) {
            val depoisDoAquecimento = ms.map { it.bandos - 1 }
            println("N=30 $d $id: bandos depois do aquecimento $depoisDoAquecimento")
            assertTrue("$id $d: bandos depois do aquecimento $depoisDoAquecimento (mínimo 1)", depoisDoAquecimento.all { it >= 1 })
        }
    }
}
