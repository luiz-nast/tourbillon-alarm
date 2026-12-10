package com.implacavel.alarme.jogo

import kotlin.math.hypot

/** Quem leva tiro e explosão: bichos e objetos quebráveis. */
interface Alvo {
    val x: Double
    val y: Double
    val raio: Double
    fun levar(dano: Int, p: Partida)
}

/** A fase do bicho: anda até o jogador, avisa (parado), golpeia e recua (parado). */
enum class Fase { ANDAR, AVISO, RECUO }

class Bicho(val tipo: TipoDeBicho, override var x: Double, override var y: Double) : Alvo {
    override val raio get() = tipo.raio
    var vida = tipo.vida
    var fase = Fase.ANDAR
    /** Tempo na [fase], em segundos. */
    var tempo = 0.0
    /** Tempo andando: o quadro de animação sai daqui. */
    var anim = 0.0

    override fun levar(dano: Int, p: Partida) {
        if (vida <= 0) return
        vida -= dano
        if (vida <= 0) p.matar(this) else p.evento(TipoDeEvento.BICHO_FERIDO, tipo.id, x, y)
    }
}

/**
 * Um tipo de bicho: os números e o comportamento por fase. O padrão anda, avisa quando chega a [alcance] do jogador, golpeia
 * ([golpe]) e recua. Um tipo com outro jeito (tiro, salto, explosão) herda e troca [passo] ou [golpe]. O [aviso] e a
 * velocidade são multiplicados pela dificuldade. O sprite vem de [SpritesDeBichos] pelo [id].
 */
open class TipoDeBicho(
    val id: String,
    val vida: Int,
    val velocidade: Double,
    val alcance: Double,
    val aviso: Double,
    val recuo: Double,
    val dano: Int,
    val raio: Double = 0.4,
) {
    val quadros: List<Sprite> by lazy { SpritesDeBichos.todas.getValue(id) }

    /** O que o render desenha: o padrão são os quadros de andar; um tipo com aviso ou aura visível troca. */
    open fun sprite(b: Bicho): Sprite = quadros[(b.anim * 5).toInt() and 1]

    open fun passo(b: Bicho, p: Partida, dt: Double) {
        b.tempo += dt
        val distancia = hypot(p.jogador.x - b.x, p.jogador.y - b.y)
        when (b.fase) {
            Fase.ANDAR -> if (p.escondido) Unit else if (distancia < alcance) {
                b.fase = Fase.AVISO
                b.tempo = 0.0
                p.evento(TipoDeEvento.AVISO_DE_BICHO, id, b.x, b.y)
            } else {
                b.anim += dt
                p.aproximar(b, velocidade * p.dificuldade.velocidade * dt)
            }
            Fase.AVISO -> if (b.tempo >= aviso * p.dificuldade.aviso) {
                golpe(b, p, distancia)
                b.fase = Fase.RECUO
                b.tempo = 0.0
            }
            Fase.RECUO -> if (b.tempo >= recuo) {
                b.fase = Fase.ANDAR
                b.tempo = 0.0
            }
        }
    }

    /** O golpe: acerta quem ainda está perto quando o aviso acaba (dá para recuar a tempo). */
    protected open fun golpe(b: Bicho, p: Partida, distancia: Double) {
        if (distancia < alcance * 1.2) p.ferir(dano.toDouble())
    }
}

val RASTEJO = TipoDeBicho("rastejo", vida = 2, velocidade = 1.8, alcance = 1.0, aviso = 0.6, recuo = 0.9, dano = 10)

/** O chefe do tema de exemplo: um Rastejo grande, com 40 de vida. */
val CHEFE_DO_EXEMPLO = TipoDeBicho("chefe", vida = 40, velocidade = 1.4, alcance = 1.6, aviso = 0.8, recuo = 1.0, dano = 20, raio = 0.8)
