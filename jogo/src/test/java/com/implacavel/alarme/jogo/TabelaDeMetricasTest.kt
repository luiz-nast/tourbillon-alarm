package com.implacavel.alarme.jogo

import java.io.File
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Gera `build/metricas.md`: a tabela do piloto em cada mapa sorteável, dificuldade e meta (média de 6 sementes). Não confere nada (quem confere é o `EquilibrioTest`) e só roda com `METRICAS=1` no ambiente: são 180 partidas. */
class TabelaDeMetricasTest {
    @Test fun geraATabela() {
        assumeTrue(System.getenv("METRICAS") != null)
        val linhas = StringBuilder("| mapa | dif | N | tempo até N | mortes do jogador | andando | maior parado | abates por arma |\n|---|---|---|---|---|---|---|---|\n")
        for (id in Mapa.sorteaveis) for (d in Dificuldade.entries) for (n in listOf(10, 70)) {
            val ms = (1L..6L).map { Simulacao.rodar(Mapa.carregar(id), n, d, it, limite = 1200.0) }
            val tempos = ms.mapNotNull { it.ate }
            val armas = ms.flatMap { it.abatidosPorArma.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum().toDouble() / ms.size }
            linhas.append("| $id | $d | $n | ${"%.0f s (%.0f a %.0f)".format(tempos.average(), tempos.min(), tempos.max())}${if (tempos.size < ms.size) " (${ms.size - tempos.size} não chegou)" else ""} | " +
                "${"%.1f".format(ms.map { it.mortesDoJogador }.average())} (${ms.minOf { it.mortesDoJogador }} a ${ms.maxOf { it.mortesDoJogador }}) | ${"%.0f".format(ms.map { it.andando }.average() * 100)}% | " +
                "${"%.1f".format(ms.maxOf { it.maiorParado })} s | ${armas.entries.sortedByDescending { it.value }.joinToString(" ") { "${it.key} ${"%.1f".format(it.value)}" }} |\n")
        }
        File("build/metricas.md").writeText(linhas.toString())
    }
}
