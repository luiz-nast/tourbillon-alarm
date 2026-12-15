package com.implacavel.alarme.jogo

import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Gera `build/metricas.md`: a tabela dos sete pilotos (o parado, que não toca em nada: o mapa fica quieto; a trilha, o andarilho, o humano, que só vê a tela, o humano andarilho, o perfil do dono, a bússola, que só vê a tela e anda para o destino dela, o lento, o humano andarilho a 0,6 da velocidade e com metade do giro)
 * em cada mapa e dificuldade (média de `SEMENTES` sementes, 6 se faltar; `PILOTOS=humano,bússola` filtra). Não confere nada (quem confere é o `EquilibrioTest`) e só roda com `METRICAS=N` no ambiente (N é a meta de mortes; `METRICAS=1` vale 70):
 * são 450 partidas por meta. O contato sem ver e o por trás saem por minuto e em fração; é o por minuto que o dono sente.
 */
class TabelaDeMetricasTest {
    private fun porMin(n: Int, ms: List<Metricas>) = "%.2f".format(n / (ms.sumOf { it.tempo } / 60))

    @Test fun geraATabela() {
        val meta = System.getenv("METRICAS")?.toIntOrNull()?.let { if (it == 1) 70 else it }
        assumeTrue(meta != null)
        val sementes = (1L..(System.getenv("SEMENTES")?.toLongOrNull() ?: 6L))
        val pool = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors().coerceAtMost(6))
        val cabecalho = "| dif | piloto | tempo | mortes | em série | vazio fora do altar | sem nada na tela (maior) | sem ver /min (fração) | por trás /min (fração) | surpresa por trás /min | na tela < 12 /min | atrás e perto | empilhados | altares | bandos | regiões limpas | espera na tela média (maior) |\n|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|\n"
        val linhas = StringBuilder("# N = $meta, ${sementes.last} sementes\n\n| mapa $cabecalho")
        val somas = linkedMapOf<Pair<Dificuldade, String>, MutableList<Metricas>>()
        fun linha(ms: List<Metricas>, d: Dificuldade, piloto: String): String {
            val tempos = ms.mapNotNull { it.ate }
            return "| $d | $piloto | ${if (tempos.isEmpty()) "não chegou" else "%.0f s (%.0f a %.0f)".format(tempos.average(), tempos.min(), tempos.max()) + if (tempos.size < ms.size) " (${ms.size - tempos.size} não chegou)" else ""} | ${"%.1f".format(ms.map { it.mortesDoJogador }.average())} (${ms.minOf { it.mortesDoJogador }} a ${ms.maxOf { it.mortesDoJogador }}) | " +
                "${ms.sumOf { it.mortesEmSerie }} de ${ms.sumOf { it.mortesDoJogador }} | ${"%.0f".format(ms.map { it.vazio }.average() * 100)}% | ${"%.0f".format(ms.map { it.vazioNaTela }.average() * 100)}% (${"%.1f".format(ms.maxOf { it.maiorVazioNaTela })} s) | " +
                "${porMin(ms.sumOf { it.contatosSemVer }, ms)} (${ms.sumOf { it.contatosSemVer }} de ${ms.sumOf { it.contatos }}) | ${porMin(ms.sumOf { it.contatosPorTras }, ms)} (${ms.sumOf { it.contatosPorTras }}) | ${porMin(ms.sumOf { it.surpresasPorTras }, ms)} (${ms.sumOf { it.surpresasPorTras }}) | ${porMin(ms.sumOf { it.nascidosNaTela }, ms)} | ${ms.sumOf { it.nascidosAtrasEPerto }} | ${ms.sumOf { it.empilhados }} | ${ms.map { it.altares }.average().let { "%.1f".format(it) }} | ${"%.0f".format(ms.map { it.bandos }.average())} | ${"%.1f".format(ms.map { it.regioesLimpas }.average())} | ${"%.1f".format(ms.map { it.esperaMedia }.average())} s (${"%.1f".format(ms.maxOf { it.maiorVazioNaTela })} s) |\n"
        }
        try {
            for (id in Mapa.ids) for (d in Dificuldade.entries) for (piloto in System.getenv("PILOTOS")?.split(",") ?: PILOTOS) {
                val ms = sementes.map { s -> pool.submit(Callable { Simulacao.rodar(Mapa.carregar(id), meta!!, d, s, limite = 2400.0, andarilho = piloto.endsWith("andarilho") || piloto == "lento", humano = piloto.startsWith("humano") || piloto == "lento", bussola = piloto == "bússola", lento = piloto == "lento", parado = piloto == "parado") }) }.map { it.get() }
                somas.getOrPut(d to piloto) { mutableListOf() } += ms
                linhas.append("| $id ${linha(ms, d, piloto)}")
            }
            linhas.append("\n## Os cinco mapas juntos\n\n| dif | piloto | tempo | mortes | em série | vazio fora do altar | sem nada na tela (maior) | sem ver /min (fração) | por trás /min (fração) | surpresa por trás /min | na tela < 12 /min | atrás e perto | empilhados | altares | bandos | regiões limpas | espera na tela média (maior) |\n|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|\n")
            for ((chave, ms) in somas) linhas.append(linha(ms, chave.first, chave.second))
        } finally { pool.shutdown() }
        File("build/metricas.md").writeText(linhas.toString())
    }

    private companion object {
        val PILOTOS = listOf("trilha", "andarilho", "humano", "humano andarilho", "bússola", "lento", "parado")
    }
}
