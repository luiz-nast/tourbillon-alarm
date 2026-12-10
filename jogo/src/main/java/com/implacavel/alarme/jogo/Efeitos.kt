package com.implacavel.alarme.jogo

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Uma fagulha só de desenho (chama, relâmpago, traço): anda em (x, y, [elev]) e passa pelos [quadros] do nascer ao fim da
 * [vida]. Não fere ninguém. [elev] é a altura do pé do sprite, em células. Mora num [Bando]: é reaproveitada, nunca alocada no jogo.
 */
class Efeito {
    var x = 0.0
    var y = 0.0
    var elev = 0.0
    var vx = 0.0
    var vy = 0.0
    var ve = 0.0
    var vida = 1.0
    var idade = 0.0
    var quadros: List<Sprite> = emptyList()
    val figura: Sprite get() = quadros[(idade / vida * quadros.size).toInt().coerceAtMost(quadros.size - 1)]
}

/** Um bando fixo de [MAXIMO] [Efeito]s, pré-alocado: nada é alocado por quadro. Cheio, o novo é descartado. */
class Bando {
    private val todos = Array(MAXIMO) { Efeito() }
    var vivos = 0
        private set

    operator fun get(i: Int) = todos[i]

    fun soltar(id: String, x: Double, y: Double, elev: Double, vx: Double, vy: Double, ve: Double, vida: Double) {
        if (vivos == MAXIMO) return
        todos[vivos++].apply {
            this.x = x; this.y = y; this.elev = elev; this.vx = vx; this.vy = vy; this.ve = ve; this.vida = vida
            idade = 0.0
            quadros = SpritesDeArmas.efeitos.getValue(id)
        }
    }

    fun passo(dt: Double) {
        var i = 0
        while (i < vivos) {
            val e = todos[i]
            e.idade += dt
            if (e.idade >= e.vida) { todos[i] = todos[--vivos]; todos[vivos] = e; continue }
            e.x += e.vx * dt
            e.y += e.vy * dt
            e.elev += e.ve * dt
            i++
        }
    }

    fun limpar() { vivos = 0 }

    private companion object { const val MAXIMO = 160 }
}

/**
 * O que fica "ligado" num alvo depois do tiro: [queimar] (1 de dano por segundo no tempo dado) e [atordoar] (o bicho para; ver
 * [atordoado]). Mora na [Partida]: o estado é da partida.
 */
class Estados(private val p: Partida) {
    private companion object { const val IMUNIDADE = 1.0 }

    private class Queima(val alvo: Alvo, val arma: String, var resta: Double = 0.0, var acumulado: Double = 0.0, var brasa: Double = 0.0)

    private val queimando = HashMap<Alvo, Queima>()
    private val devidas = ArrayList<Queima>() // as queimaduras que ferem neste passo: reaproveitada, e o dano só vem depois do laço (matar mexe no mapa)
    /** > 0: atordoado, o tempo que resta; < 0: imune a novo atordoamento, o tempo que falta para a imunidade acabar. */
    private val atordoados = HashMap<Alvo, Double>()

    /** Põe fogo em [a] por [segundos] (de novo, só renova o tempo). [arma] leva o crédito das mortes. */
    fun queimar(a: Alvo, segundos: Double, arma: String) {
        queimando.getOrPut(a) { Queima(a, arma) }.resta = segundos
    }

    /** Para [a] por [segundos]. O chefe é imune, e quem acabou de acordar fica [IMUNIDADE] s imune: ninguém fica preso para sempre. */
    fun atordoar(a: Alvo, segundos: Double) {
        if (a is Bicho && a.tipo === p.tema.chefe) return
        val t = atordoados[a] ?: 0.0
        if (t >= 0) atordoados[a] = maxOf(t, segundos)
    }

    fun esquecer(a: Alvo) {
        queimando -= a
        atordoados -= a
    }

    fun limpar() {
        queimando.clear()
        atordoados.clear()
    }

    fun queimando(a: Alvo) = a in queimando

    fun atordoado(a: Alvo) = (atordoados[a] ?: 0.0) > 0

    fun passo(dt: Double) {
        val acordando = atordoados.entries.iterator()
        while (acordando.hasNext()) {
            val e = acordando.next()
            val t = e.value
            val novo = if (t > 0) (t - dt).let { if (it <= 0) -IMUNIDADE else it } else (t + dt).coerceAtMost(0.0)
            if (novo == 0.0) acordando.remove() else e.setValue(novo)
        }
        val fogo = queimando.values.iterator()
        while (fogo.hasNext()) {
            val q = fogo.next()
            q.resta -= dt
            q.acumulado += dt
            q.brasa += dt
            if (q.brasa >= 0.25) { q.brasa = 0.0; Efeitos.brasa(p, q.alvo.x, q.alvo.y) }
            if (q.acumulado >= 1.0) { q.acumulado -= 1.0; devidas += q }
            if (q.resta <= 0) fogo.remove()
        }
        for (i in devidas.indices) devidas[i].let { q -> p.comoAutor(q.arma) { q.alvo.levar(1, p) } }
        devidas.clear()
    }
}

/** Os desenhos que as armas soltam. Usa o sorteio comum (não o da partida): o desenho nunca muda o jogo. */
object Efeitos {
    private val acaso = Random.Default

    /** O jato do lança-chamas: línguas baixas que nascem no bico e se abrem em cone até [alcance]. */
    fun chama(p: Partida, alcance: Double) {
        val j = p.jogador
        repeat(6) {
            val a = j.angulo + acaso.nextDouble(-0.22, 0.22)
            val v = alcance / 0.4 * acaso.nextDouble(0.6, 1.0)
            p.efeitos.soltar("chama", j.x + cos(j.angulo) * 0.5, j.y + sin(j.angulo) * 0.5, 0.14, cos(a) * v, sin(a) * v, acaso.nextDouble(0.0, 0.25), 0.4)
        }
    }

    /** Chama pequena num bicho que queima. */
    fun brasa(p: Partida, x: Double, y: Double) =
        p.efeitos.soltar("brasa", x + acaso.nextDouble(-0.2, 0.2), y + acaso.nextDouble(-0.2, 0.2), 0.05, 0.0, 0.0, 0.8, 0.4)

    /** Pontos de [id] de (x0, y0) a (x1, y1), de [passo] em [passo] células, à altura do cano; [tremor] é o desvio de lado (relâmpago). */
    fun trilha(p: Partida, id: String, x0: Double, y0: Double, x1: Double, y1: Double, passo: Double, vida: Double, tremor: Double = 0.0, elev: Double = 0.38) {
        val d = hypot(x1 - x0, y1 - y0)
        val n = (d / passo).toInt().coerceIn(1, 60)
        val a = atan2(y1 - y0, x1 - x0) + Math.PI / 2
        for (i in 1..n) {
            val t = i / n.toDouble() * d
            val lado = if (tremor > 0) acaso.nextDouble(-tremor, tremor) else 0.0
            p.efeitos.soltar(id, x0 + (x1 - x0) / d * t + cos(a) * lado, y0 + (y1 - y0) / d * t + sin(a) * lado, elev, 0.0, 0.0, 0.0, vida)
        }
    }
}
