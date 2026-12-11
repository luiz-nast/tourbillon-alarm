package com.implacavel.alarme.jogo

import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Gera `build/metricas.md`: a tabela do piloto em cada mapa, dificuldade e meta (média de 6 sementes). Não confere nada (quem confere é o `EquilibrioTest`) e só roda com `METRICAS=1` no ambiente: são 180 partidas. */
class TabelaDeMetricasTest {
    @Test fun geraATabela() {
        assumeTrue(System.getenv("METRICAS") != null)
        val pool = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors().coerceAtMost(6))
        val linhas = StringBuilder("| mapa | dif | N | tempo até N | mortes do jogador | andando | maior parado | abates por arma (média) |\n|---|---|---|---|---|---|---|---|\n")
        try {
            for (id in Mapa.ids) for (d in Dificuldade.entries) for (n in listOf(10, 70)) {
                val ms = (1L..6L).map { s -> pool.submit(Callable { Simulacao.rodar(Mapa.carregar(id), n, d, s, limite = 1200.0) }) }.map { it.get() }
                val tempos = ms.mapNotNull { it.ate }
                val armas = ms.flatMap { it.abatidosPorArma.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum().toDouble() / ms.size }
                linhas.append("| $id | $d | $n | ${"%.0f s (%.0f a %.0f)".format(tempos.average(), tempos.min(), tempos.max())}${if (tempos.size < ms.size) " (${ms.size - tempos.size} não chegou)" else ""} | " +
                    "${"%.1f".format(ms.map { it.mortesDoJogador }.average())} (${ms.minOf { it.mortesDoJogador }} a ${ms.maxOf { it.mortesDoJogador }}) | ${"%.0f".format(ms.map { it.andando }.average() * 100)}% | " +
                    "${"%.1f".format(ms.maxOf { it.maiorParado })} s | ${armas.entries.sortedByDescending { it.value }.joinToString(" ") { "${it.key} ${"%.1f".format(it.value)}" }} |\n")
            }
        } finally { pool.shutdown() }
        File("build/metricas.md").writeText(linhas.toString())
    }
}
