package com.implacavel.alarme.jogo

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Uma fagulha só de desenho (chama, faísca, relâmpago, fumaça): anda em (x, y, [elev]) e passa pelos [quadros] do nascer ao fim
 * da [vida]. Não fere ninguém. [elev] é a altura do pé do sprite, em células.
 */
class Efeito(var x: Double, var y: Double, var elev: Double, val vx: Double, val vy: Double, val ve: Double, val vida: Double, val quadros: List<Sprite>) {
    var idade = 0.0
    val figura: Sprite get() = quadros[(idade / vida * quadros.size).toInt().coerceAtMost(quadros.size - 1)]

    fun passo(dt: Double) {
        idade += dt
        x += vx * dt
        y += vy * dt
        elev += ve * dt
    }
}

/**
 * O que fica "ligado" num alvo depois do tiro: [queimar] (1 de dano por segundo no tempo dado) e [atordoar] (o bicho para; ver
 * [atordoado]). Mora na [Partida]: o estado é da partida.
 */
class Estados(private val p: Partida) {
    private class Queima(var resta: Double, var acumulado: Double = 0.0, var brasa: Double = 0.0, val arma: String)

    private val queimando = HashMap<Alvo, Queima>()
    private val atordoados = HashMap<Alvo, Double>()

    /** Põe fogo em [a] por [segundos] (de novo, só renova o tempo). [arma] leva o crédito das mortes. */
    fun queimar(a: Alvo, segundos: Double, arma: String) {
        queimando.getOrPut(a) { Queima(0.0, arma = arma) }.resta = segundos
    }

    fun atordoar(a: Alvo, segundos: Double) {
        atordoados[a] = maxOf(atordoados[a] ?: 0.0, segundos)
    }

    fun queimando(a: Alvo) = a in queimando

    fun atordoado(a: Alvo) = (atordoados[a] ?: 0.0) > 0

    private fun vivo(a: Alvo) = p.bichos.any { it === a } || p.objetos.any { it === a }

    fun passo(dt: Double) {
        atordoados.entries.removeAll { (a, t) -> t - dt <= 0 || !vivo(a) }
        atordoados.replaceAll { _, t -> t - dt }
        for ((a, q) in queimando.entries.toList()) {
            if (!vivo(a)) { queimando -= a; continue }
            q.resta -= dt
            q.acumulado += dt
            q.brasa += dt
            if (q.brasa >= 0.1) { q.brasa = 0.0; Efeitos.brasa(p, a.x, a.y) }
            if (q.acumulado >= 1.0) { q.acumulado -= 1.0; p.comoAutor(q.arma) { a.levar(1, p) } }
            if (q.resta <= 0) queimando -= a
        }
    }
}

/** Os desenhos que as armas soltam. Usa o sorteio comum (não o da partida): o desenho nunca muda o jogo. */
object Efeitos {
    private const val MAXIMO = 160
    private val acaso = Random.Default

    private fun soltar(p: Partida, id: String, x: Double, y: Double, elev: Double, vx: Double, vy: Double, ve: Double, vida: Double) {
        if (p.efeitos.size < MAXIMO) p.efeitos += Efeito(x, y, elev, vx, vy, ve, vida, SpritesDeArmas.efeitos.getValue(id))
    }

    /** Uma baforada de chama saindo do cano, em leque, na [direcao] e [alcance] do lança-chamas. */
    fun chama(p: Partida, alcance: Double) {
        val j = p.jogador
        repeat(5) {
            val a = j.angulo + acaso.nextDouble(-0.25, 0.25)
            val v = alcance / 0.5 * acaso.nextDouble(0.7, 1.0)
            soltar(p, "chama", j.x + cos(j.angulo) * 0.5, j.y + sin(j.angulo) * 0.5, 0.2, cos(a) * v, sin(a) * v, acaso.nextDouble(0.1, 0.5), 0.5)
        }
    }

    /** Chama pequena num bicho que queima. */
    fun brasa(p: Partida, x: Double, y: Double) = soltar(p, "chama", x + acaso.nextDouble(-0.2, 0.2), y + acaso.nextDouble(-0.2, 0.2), 0.05, 0.0, 0.0, 1.2, 0.4)

    fun faiscas(p: Partida, x: Double, y: Double, elev: Double, n: Int) = repeat(n) {
        val a = acaso.nextDouble(0.0, 6.283)
        val v = acaso.nextDouble(1.0, 3.5)
        soltar(p, "faisca", x, y, elev, cos(a) * v, sin(a) * v, acaso.nextDouble(0.5, 2.5), 0.35)
    }

    /** Pontos de [id] de (x0, y0) a (x1, y1), de [passo] em [passo] células, à altura do cano; [tremor] é o desvio de lado (relâmpago). */
    fun trilha(p: Partida, id: String, x0: Double, y0: Double, x1: Double, y1: Double, passo: Double, vida: Double, tremor: Double = 0.0, elev: Double = 0.38) {
        val d = hypot(x1 - x0, y1 - y0)
        val n = (d / passo).toInt().coerceIn(1, 60)
        val a = atan2(y1 - y0, x1 - x0) + Math.PI / 2
        for (i in 1..n) {
            val t = i / n.toDouble() * d
            val lado = if (tremor > 0) acaso.nextDouble(-tremor, tremor) else 0.0
            soltar(p, id, x0 + (x1 - x0) / d * t + cos(a) * lado, y0 + (y1 - y0) / d * t + sin(a) * lado, elev, 0.0, 0.0, 0.0, vida)
        }
    }

    fun explosao(p: Partida, x: Double, y: Double, raio: Double) {
        repeat((raio * 1.5).toInt().coerceIn(1, 4)) {
            val d = if (it == 0) 0.0 else raio * 0.5
            soltar(p, "explosao", x + (acaso.nextDouble() * 2 - 1) * d, y + (acaso.nextDouble() * 2 - 1) * d, acaso.nextDouble(0.0, 0.5), 0.0, 0.0, 0.0, 0.45)
        }
        faiscas(p, x, y, 0.3, (raio * 4).toInt().coerceIn(4, 14))
    }
}
