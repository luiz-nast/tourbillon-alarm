package com.implacavel.alarme.jogo.tela

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.tanh

/** Volume e lado de um som que aconteceu a (dx, dy) células do jogador, que olha para [angulo]. Sem Android: testável. */
object Espaco {
    /** Além disto (em células) o som nem toca. */
    const val ALCANCE = 28.0

    /** 1 colado no jogador, ~0,39 a 6 células, ~0,11 a 12, e 0 em [ALCANCE]. */
    fun ganho(distancia: Double) = if (distancia >= ALCANCE) 0.0 else 1.0 / (1.0 + distancia * distancia / 36.0) * (1 - distancia / ALCANCE)

    /** -1 (esquerda) a 1 (direita), pelo ângulo do som em relação a quem olha; colado no jogador fica no meio. */
    fun lado(dx: Double, dy: Double, angulo: Double): Double {
        val distancia = hypot(dx, dy)
        return sin(atan2(dy, dx) - angulo) * (distancia / 2).coerceAtMost(1.0)
    }
}

/**
 * A mesa de mistura: um limite de [VOZES] vozes, mais dois laços (ambiente e motor). Quando faltam vozes, entra quem tem
 * prioridade maior ou igual à da mais fraca (a mais velha de empate); o mesmo som não empilha além de [IGUAIS]. Tudo é preenchido
 * uma vez; [misturar] não aloca nada. Chamada pela thread do jogo ([tocar], [laco]) e pela thread do áudio ([misturar]).
 */
class Misturador {
    private class Voz {
        var som: Som? = null
        var posicao = 0.0
        var passo = 1.0
        var esquerda = 0f
        var direita = 0f
        var alvoEsquerda = 0f
        var alvoDireita = 0f
        var alvoPasso = 1.0
        var idade = 0L
        var inicio = 0L
        /** O som que o laço quer tocar; enquanto [som] for outro, o volume desce a zero e só então ele troca. */
        var alvoSom: Som? = null
    }

    private val vozes = Array(VOZES) { Voz() }
    private val lacos = Array(LACOS) { Voz() }
    private var relogio = 0L
    private var quadros = 0L

    /** Quantas vozes de disparo estão tocando agora. */
    val ativas get() = synchronized(this) { vozes.count { it.som != null } }

    /** Toca [som] do começo, com volume [ganho] (já pela distância), [lado] -1..1 e [passo] (1 = tom original). false se não coube ou se o mesmo som começou há menos de [minimo] quadros. */
    fun tocar(som: Som, ganho: Double, lado: Double, passo: Double = 1.0, minimo: Int = 0): Boolean {
        val volume = ganho * som.ganho
        if (volume < MUDO) return false
        synchronized(this) {
            var igual: Voz? = null // laços simples, sem coleções: o jogo não aloca por quadro
            var iguais = 0
            var livre: Voz? = null
            var fraca: Voz? = null
            for (x in vozes) {
                val s = x.som
                if (s == null) { if (livre == null) livre = x; continue }
                if (s === som) { if (quadros - x.inicio < minimo) return false; iguais++; if (igual == null || x.idade < igual.idade) igual = x }
                val f = fraca?.som
                if (f == null || s.prioridade < f.prioridade || (s.prioridade == f.prioridade && x.idade < fraca.idade)) fraca = x
            }
            val v = if (iguais >= IGUAIS) igual!! else livre ?: fraca!!
            if (v.som != null && v.som!!.prioridade > som.prioridade) return false
            v.som = som
            v.posicao = 0.0
            v.idade = ++relogio
            v.inicio = quadros
            v.passo = passo
            v.alvoPasso = passo
            definir(v, volume, lado)
            v.esquerda = v.alvoEsquerda
            v.direita = v.alvoDireita
        }
        return true
    }

    /** Liga (ou ajusta) o laço do [slot]: ele muda de volume e tom aos poucos, sem estalo. [som] nulo o desliga; trocar ou desligar baixa o volume antes (sem corte seco). */
    fun laco(slot: Int, som: Som?, ganho: Double, lado: Double = 0.0, passo: Double = 1.0) {
        synchronized(this) {
            val v = lacos[slot]
            v.alvoSom = som
            if (v.som == null && som != null) { v.som = som; v.posicao = 0.0; v.esquerda = 0f; v.direita = 0f; v.passo = passo }
            v.alvoPasso = passo
            definir(v, if (som == null || som !== v.som) 0.0 else ganho * som.ganho, lado)
        }
    }

    private fun definir(v: Voz, volume: Double, lado: Double) {
        val angulo = (lado.coerceIn(-1.0, 1.0) + 1) * PI / 4 // potência igual: o meio é -3 dB nos dois lados
        v.alvoEsquerda = (volume * MESTRE * cos(angulo)).toFloat()
        v.alvoDireita = (volume * MESTRE * sin(angulo)).toFloat()
    }

    /** Escreve [quadros] quadros estéreo intercalados em [saida] (de 0 a 32767 por canal) e avança as vozes. */
    fun misturar(saida: ShortArray, quadros: Int) {
        synchronized(this) {
            for (q in 0 until quadros) {
                var e = 0f
                var d = 0f
                for (v in vozes) if (v.som != null) { val a = amostra(v); e += a * v.esquerda; d += a * v.direita }
                for (v in lacos) if (v.som != null) {
                    if (v.som !== v.alvoSom && abs(v.esquerda) < MUDO_DO_LACO && abs(v.direita) < MUDO_DO_LACO) { // já calou: troca ou solta
                        v.som = v.alvoSom; v.posicao = 0.0; v.esquerda = 0f; v.direita = 0f; v.passo = v.alvoPasso
                        continue
                    }
                    v.esquerda += (v.alvoEsquerda - v.esquerda) * SUAVE // o volume e o tom andam aos poucos: sem estalo nem degrau
                    v.direita += (v.alvoDireita - v.direita) * SUAVE
                    v.passo += (v.alvoPasso - v.passo) * SUAVE
                    val a = amostra(v)
                    e += a * v.esquerda
                    d += a * v.direita
                }
                saida[2 * q] = ceder(e)
                saida[2 * q + 1] = ceder(d)
            }
            this.quadros += quadros
            for (v in vozes) if (v.som != null && v.posicao >= v.som!!.amostras.size - 1) v.som = null
        }
    }

    /** A amostra atual da voz, interpolada, e avança a posição (laço dá a volta). */
    private fun amostra(v: Voz): Float {
        val a = v.som!!.amostras
        val i = v.posicao.toInt()
        if (i >= a.size) return 0f // a voz passou do fim no meio do bloco; sai no fim dele
        val f = (v.posicao - i).toFloat()
        val proxima = if (i + 1 < a.size) a[i + 1] else if (v.som!!.laco) a[0] else 0f
        val valor = a[i] + (proxima - a[i]) * f
        v.posicao += v.passo
        if (v.som!!.laco && v.posicao >= a.size) v.posicao -= a.size
        return valor
    }

    /** O limitador: até 0,7 passa inteiro; acima, dobra suave e nunca passa de 1. */
    private fun ceder(x: Float): Short {
        val m = abs(x)
        val y = if (m < LIMIAR) m else LIMIAR + (1 - LIMIAR) * tanh((m - LIMIAR) / (1 - LIMIAR)).toFloat()
        return (if (x < 0) -y * Short.MAX_VALUE else y * Short.MAX_VALUE).toInt().toShort()
    }

    companion object {
        const val VOZES = 10
        const val LACOS = 2
        const val IGUAIS = 3
        const val MUDO = 0.02
        private const val LIMIAR = 0.7f
        private const val MUDO_DO_LACO = 1e-4f
        private const val SUAVE = 0.001f
        /** O volume de tudo: moderado, para o jogo nunca cobrir o bipe do alarme. */
        private const val MESTRE = 0.7
    }
}
