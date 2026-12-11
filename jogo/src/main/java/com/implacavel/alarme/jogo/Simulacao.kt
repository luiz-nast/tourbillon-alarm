package com.implacavel.alarme.jogo

import kotlin.math.hypot

/**
 * O que se mede de uma partida. [ate] é o tempo (s) em que as mortes chegaram à [meta] (null se não chegaram); [andando] vai de
 * 0 a 1, pelo detector; [presos] conta os bichos que em 60 s não chegaram a 3 células do jogador e nunca se afastaram 3 células de onde estavam
 * (o maior afastamento, não o caminho: quem treme numa porta soma caminho e continua preso, e quem persegue um jogador que corre em círculo se afasta).
 * [bandos] conta os encontros (o aquecimento do começo é o primeiro; o chefe não) e [maiorVaoSemBando] é o maior tempo entre dois deles, ou entre o último e o fim: o que nasce nesse vão é só bicho solto.
 * [comBicho] (0 a 1) é a parte do tempo com algum bicho vivo e [maiorVazio] o maior tempo seguido sem nenhum: o ritmo tem de vir da luta, não de esperar o relógio.
 */
data class Metricas(
    val meta: Int,
    val ate: Double?,
    val mortesDoJogador: Int,
    val andando: Double,
    val maiorParado: Double,
    val abatidosPorArma: Map<String, Int>,
    val presos: Int,
    val comBicho: Double,
    val maiorVazio: Double,
    val bandos: Int,
    val maiorVaoSemBando: Double,
) {
    override fun toString() = "tempo até $meta: ${ate?.let { "%.1f s".format(it) } ?: "não chegou"}, mortes do jogador $mortesDoJogador, " +
        "andando ${"%.0f".format(andando * 100)}%, maior parado ${"%.1f".format(maiorParado)} s, abates por arma $abatidosPorArma, bichos presos $presos, " +
        "com bicho vivo ${"%.0f".format(comBicho * 100)}%, maior vazio ${"%.1f".format(maiorVazio)} s, $bandos bandos, maior vão sem bando ${"%.0f".format(maiorVaoSemBando)} s"
}

/** Acumula as [Metricas] de [p], passo a passo (a simulação e a tela usam o mesmo). */
class Medidor(private val p: Partida) {
    private class Vigia(val desde: Double, val x: Double, val y: Double, var maisPerto: Double = Double.MAX_VALUE, var afastou: Double = 0.0)

    private val vigias = HashMap<Bicho, Vigia>()
    private val presos = HashSet<Bicho>()
    private var tempo = 0.0
    private var ate: Double? = null
    private var andando = 0.0
    private var parado = 0.0
    private var maiorParado = 0.0
    private var comBicho = 0.0
    private var vazio = 0.0
    private var maiorVazio = 0.0
    private var bandos = 0
    private var ultimoBando = 0.0
    private var maiorVao = 0.0

    fun passo(dt: Double, e: Estado) {
        tempo += dt
        if (ate == null && p.mortes >= p.meta) ate = tempo
        if (e.eventos.any { it.tipo == TipoDeEvento.NASCEU_ENCONTRO && it.quem.isEmpty() }) { bandos++; maiorVao = maxOf(maiorVao, tempo - ultimoBando); ultimoBando = tempo }
        if (e.andando) { andando += dt; parado = 0.0 } else { parado += dt; maiorParado = maxOf(maiorParado, parado) }
        if (p.bichos.isEmpty()) { vazio += dt; maiorVazio = maxOf(maiorVazio, vazio) } else { comBicho += dt; vazio = 0.0 }
        vigias.keys.retainAll(p.bichos.toSet())
        for (b in p.bichos) {
            val v = vigias.getOrPut(b) { Vigia(tempo, b.x, b.y) }
            v.maisPerto = minOf(v.maisPerto, hypot(b.x - p.jogador.x, b.y - p.jogador.y))
            v.afastou = maxOf(v.afastou, hypot(b.x - v.x, b.y - v.y))
            if (tempo - v.desde >= JANELA_PRESO) {
                if (v.maisPerto > PERTO && v.afastou < PERTO) presos += b
                vigias[b] = Vigia(tempo, b.x, b.y)
            }
        }
    }

    fun resultado() = Metricas(p.meta, ate, p.mortesDoJogador, if (tempo > 0) andando / tempo else 0.0, maiorParado, p.abatidos.toMap(), presos.size, if (tempo > 0) comBicho / tempo else 0.0, maiorVazio, bandos, maxOf(maiorVao, (ate ?: tempo) - ultimoBando))

    private companion object {
        const val JANELA_PRESO = 60.0
        const val PERTO = 3.0
    }
}

/** Joga uma [Partida] inteira com o [Piloto], a 30 passos por segundo e sem desenhar, até a meta ou o [limite] em segundos ([pararNaMeta] falso segue até o limite, para ver bichos presos). A [semente] sorteia a partida e o piloto. */
object Simulacao {
    const val PASSO = 1.0 / 30

    fun rodar(mapa: Mapa, meta: Int, dificuldade: Dificuldade, semente: Long = 1, limite: Double = 900.0, pararNaMeta: Boolean = true): Metricas {
        val partida = Partida(mapa, meta, dificuldade, semente)
        val piloto = Piloto(semente = semente)
        val medidor = Medidor(partida)
        var tempo = 0.0
        while (tempo < limite && (!pararNaMeta || partida.mortes < meta)) {
            medidor.passo(PASSO, partida.passo(PASSO, piloto.entrada(partida)))
            tempo += PASSO
        }
        return medidor.resultado()
    }
}
