package com.implacavel.alarme.jogo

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

/**
 * O arco do Raio: os pontos (x, y no mundo) do cano até o último bicho atingido. A tela o projeta e o desenha por cima do quadro
 * como uma linha quebrada brilhante, em resolução cheia. É um só, reaproveitado: nada é alocado por quadro.
 */
class Relampago {
    val x = DoubleArray(MAXIMO)
    val y = DoubleArray(MAXIMO)
    var n = 0
        private set
    var idade = VIDA
        private set

    /** 0 (acabou de sair) a 1 (apagou). */
    val fase get() = (idade / VIDA).coerceAtMost(1.0)
    val vivo get() = idade < VIDA

    /** Um arco novo, saindo de ([x], [y]). */
    fun iniciar(x: Double, y: Double) {
        n = 0
        idade = 0.0
        ponto(x, y)
    }

    fun ponto(x: Double, y: Double) {
        if (n == MAXIMO) return
        this.x[n] = x; this.y[n] = y; n++
    }

    fun passo(dt: Double) { idade += dt }

    fun limpar() { idade = VIDA }

    private companion object {
        const val VIDA = 0.2
        /** O cano mais os 4 bichos, e mais 2 com a melhoria de saltos. */
        const val MAXIMO = 8
    }
}

/** Um bando fixo de [MAXIMO] [Efeito]s, pré-alocado: nada é alocado por quadro. Cheio, o novo é descartado. Leva também o [relampago]. */
class Bando {
    private val todos = Array(MAXIMO) { Efeito() }
    val relampago = Relampago()
    var vivos = 0
        private set

    operator fun get(i: Int) = todos[i]

    fun soltar(id: String, x: Double, y: Double, elev: Double, vx: Double, vy: Double, ve: Double, vida: Double) =
        soltar(SpritesDeArmas.efeitos.getValue(id), x, y, elev, vx, vy, ve, vida)

    fun soltar(quadros: List<Sprite>, x: Double, y: Double, elev: Double, vx: Double, vy: Double, ve: Double, vida: Double) {
        if (vivos == MAXIMO) return
        todos[vivos++].apply {
            this.x = x; this.y = y; this.elev = elev; this.vx = vx; this.vy = vy; this.ve = ve; this.vida = vida
            idade = 0.0
            this.quadros = quadros
        }
    }

    fun passo(dt: Double) {
        relampago.passo(dt)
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

    fun limpar() { vivos = 0; relampago.limpar() }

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

    /** O fogo do lança-chamas no mundo: bolhas cheias que nascem à frente do jogador e se abrem em cone até [alcance] (o jato do bico é desenhado pela tela). */
    fun chama(p: Partida, alcance: Double) {
        val j = p.jogador
        repeat(4) {
            val a = j.angulo + acaso.nextDouble(-0.22, 0.22)
            val v = alcance / 0.4 * acaso.nextDouble(0.6, 1.0)
            p.efeitos.soltar("chama", j.x + cos(j.angulo) * 1.2, j.y + sin(j.angulo) * 1.2, 0.14, cos(a) * v, sin(a) * v, acaso.nextDouble(0.0, 0.25), 0.4)
        }
        p.efeitos.soltar("fumaca", j.x + cos(j.angulo) * 1.2, j.y + sin(j.angulo) * 1.2, 0.2, cos(j.angulo) * alcance * 1.4, sin(j.angulo) * alcance * 1.4, 0.5, 1.1) // a fumaça fica no ar depois da chama
    }

    /** A explosão de [raio] células, no estilo do lança-chamas: bolas de fogo para todo lado e fumaça subindo. */
    fun explosao(p: Partida, x: Double, y: Double, raio: Double) {
        repeat(10) {
            val a = 2 * Math.PI * it / 10
            p.efeitos.soltar("chama", x, y, 0.2, cos(a) * raio * 1.6, sin(a) * raio * 1.6, acaso.nextDouble(0.3, 1.0), 0.45)
        }
        repeat(5) { p.efeitos.soltar("fumaca", x + acaso.nextDouble(-0.3, 0.3), y + acaso.nextDouble(-0.3, 0.3), 0.3, 0.0, 0.0, 0.9, 1.2) }
    }

    /** Chama pequena num bicho que queima. */
    fun brasa(p: Partida, x: Double, y: Double) =
        p.efeitos.soltar("brasa", x + acaso.nextDouble(-0.2, 0.2), y + acaso.nextDouble(-0.2, 0.2), 0.05, 0.0, 0.0, 0.8, 0.4)

    /** Pontos de [id] de (x0, y0) a (x1, y1), de [passo] em [passo] células, à altura do cano. */
    fun trilha(p: Partida, id: String, x0: Double, y0: Double, x1: Double, y1: Double, passo: Double, vida: Double, elev: Double = 0.38) {
        val d = hypot(x1 - x0, y1 - y0)
        val n = (d / passo).toInt().coerceIn(1, 60)
        for (i in 1..n) {
            val t = i / n.toDouble() * d
            p.efeitos.soltar(id, x0 + (x1 - x0) / d * t, y0 + (y1 - y0) / d * t, elev, 0.0, 0.0, 0.0, vida)
        }
    }
}
