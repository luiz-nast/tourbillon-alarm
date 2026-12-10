package com.implacavel.alarme.jogo

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.random.Random
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.round
import kotlin.math.sin

/**
 * Um tipo de veículo (a legenda do mapa diz `objeto=<id>`). [vida] é só dele: os bichos atacam o veículo, e ele explode ao
 * chegar a zero. [velocidade] máxima e [aceleracao] em células por segundo (ao quadrado); [aderencia] é a pressa com que a
 * derrapagem some (menor = desliza mais); [giro] é a esterçada máxima em rad/s; [raio] é o corpo na colisão; [olho] é a
 * altura da câmera lá dentro; [cor] é a tinta do capô. Os 8 sprites de fora vêm de [SpritesDeVeiculos] pelo [id].
 */
class Veiculo(
    val id: String,
    val vida: Double,
    val velocidade: Double,
    val aceleracao: Double,
    val aderencia: Double,
    val giro: Double,
    val raio: Double,
    val olho: Double,
    val cor: Int,
) {
    val sprites: List<Sprite> by lazy { SpritesDeVeiculos.de(id) }
}

/** O carro da cidade: pesado, agarra bem. */
val CARRO = Veiculo("carro", vida = 140.0, velocidade = 9.0, aceleracao = 7.0, aderencia = 5.0, giro = 2.4, raio = 0.5, olho = 0.62, cor = 0xC82832)

/** O buggy do deserto: mais leve, a areia o faz derrapar. */
val BUGGY = Veiculo("buggy", vida = 100.0, velocidade = 8.0, aceleracao = 6.0, aderencia = 2.8, giro = 2.8, raio = 0.45, olho = 0.58, cor = 0xECBC22)

/** Os veículos que a legenda do mapa pode pôr. Uma fatia nova acrescenta uma linha. */
val VEICULOS = listOf(CARRO, BUGGY)

/** Um ponto de estacionamento do mapa (cada `objeto=<veículo>` da grade): é onde um veículo destruído volta a aparecer. */
class Vaga(val tipo: Veiculo, val x: Double, val y: Double, val angulo: Double)

/** As vagas fixas do [mapa] e os veículos destruídos esperando para voltar. */
class Frota(private val mapa: Mapa, private val sorteio: Random) {
    private val vagas = mutableListOf<Vaga>()
    private class Pendente(val tipo: Veiculo, var falta: Double)
    private val pendentes = mutableListOf<Pendente>()

    /** Põe a vaga de [tipo] na célula (cx, cy) e devolve o veículo que nasce nela. */
    fun vaga(tipo: Veiculo, cx: Int, cy: Int): VeiculoNoMapa {
        val vaga = Vaga(tipo, cx + 0.5, cy + 0.5, rumoDaVaga(cx, cy))
        vagas += vaga
        return VeiculoNoMapa(tipo, vaga.x, vaga.y, vaga.angulo)
    }

    /** Um veículo de [tipo] foi destruído: outro volta daqui a [TEMPO_DE_REAPARECER] s. */
    fun destruido(tipo: Veiculo) { pendentes += Pendente(tipo, TEMPO_DE_REAPARECER) }

    /** Passa [dt]; o que venceu volta numa vaga livre longe de (jx, jy), em [parados] (sem vaga longe, espera). */
    fun reaparecer(dt: Double, jx: Double, jy: Double, parados: MutableList<VeiculoNoMapa>) {
        if (pendentes.isEmpty()) return
        pendentes.removeAll { pendente ->
            pendente.falta -= dt
            if (pendente.falta > 0) return@removeAll false
            val vaga = vagas.filter { v ->
                v.tipo === pendente.tipo && hypot(v.x - jx, v.y - jy) >= DISTANCIA_DE_REAPARECER && parados.none { hypot(it.x - v.x, it.y - v.y) < 1.0 }
            }.randomOrNull(sorteio)
            vaga?.let { parados += VeiculoNoMapa(it.tipo, it.x, it.y, it.angulo) } != null
        }
    }

    /** O nariz do veículo da célula (cx, cy) aponta para onde há mais chão do mesmo piso (a rua), até 12 células; empate resolvido pela paridade da célula. */
    private fun rumoDaVaga(cx: Int, cy: Int): Double {
        val rua = mapa.celula(cx, cy).piso
        val livres = listOf(1 to 0, 0 to 1, -1 to 0, 0 to -1).map { (dx, dy) -> (1..12).takeWhile { mapa.celula(cx + it * dx, cy + it * dy).let { c -> c.passavel && c.piso == rua } }.size }
        val melhores = livres.indices.filter { livres[it] == livres.max() }
        return melhores[(cx + cy) % melhores.size] * PI / 2
    }

    private companion object {
        const val TEMPO_DE_REAPARECER = 30.0
        const val DISTANCIA_DE_REAPARECER = 24.0
    }
}

/** Um veículo no mapa: parado esperando o jogador, ou levando-o ([Partida.dirigindo]). O [angulo] é o rumo do nariz; (vx, vy) a velocidade real, que fica atrás do rumo na derrapagem. */
class VeiculoNoMapa(val tipo: Veiculo, var x: Double, var y: Double, var angulo: Double) {
    var vida = tipo.vida
    var vx = 0.0
    var vy = 0.0
    /** Segundos dirigidos e metros rodados: o capô balança e a fumaça anda com eles. */
    var tempo = 0.0
    var rodado = 0.0

    val velocidade get() = hypot(vx, vy)

    /** Velocidade ao longo do nariz (negativa na ré). */
    val frente get() = vx * cos(angulo) + vy * sin(angulo)

    /** Dos 8 sprites, o que se vê de (desdeX, desdeY): 0 = de trás, 2 = de lado com o nariz à direita, 4 = de frente, 6 = nariz à esquerda; os ímpares são as diagonais. */
    fun sprite(desdeX: Double, desdeY: Double): Sprite =
        tipo.sprites[Math.floorMod(round((angulo - atan2(y - desdeY, x - desdeX)) / (PI / 4)).toInt(), 8)]

    /**
     * Um passo de direção: [acelera] (-1 ré, 1 frente) e [vira] (-1 esquerda, 1 direita; vira mais com a velocidade, e ao
     * contrário na ré). O carro tem inércia: a parte da velocidade de lado some com a [Veiculo.aderencia], então uma curva
     * forte derrapa. Anda em passos curtos e não atravessa parede nem veículo parado: onde bate, aquele eixo volta com 30% da
     * velocidade, ao contrário. Devolve a maior velocidade de impacto (célula/s), 0 se não bateu.
     */
    fun conduzir(p: Partida, dt: Double, acelera: Double, vira: Double): Double {
        tempo += dt
        angulo += vira * tipo.giro * (frente / 3).coerceIn(-1.0, 1.0) * dt
        val c = cos(angulo)
        val s = sin(angulo)
        val teto = tipo.velocidade * p.jogador.multVelocidade * p.multChao
        var f = frente
        var lado = -vx * s + vy * c
        f = if (acelera == 0.0) f * exp(-ATRITO * dt) else f + acelera * tipo.aceleracao * (if (acelera * f < 0) 2.0 else 1.0) * dt
        f = f.coerceIn(-teto * RE, teto)
        lado *= exp(-tipo.aderencia * dt)
        vx = f * c - lado * s
        vy = f * s + lado * c
        rodado += abs(f) * dt
        var impacto = 0.0
        val passos = ceil(velocidade * dt / PASSO_MAX).toInt().coerceAtLeast(1)
        repeat(passos) {
            val h = dt / passos
            if (p.livre(x + vx * h, y, tipo.raio)) x += vx * h else { impacto = maxOf(impacto, abs(vx)); vx *= -0.3 }
            if (p.livre(x, y + vy * h, tipo.raio)) y += vy * h else { impacto = maxOf(impacto, abs(vy)); vy *= -0.3 }
        }
        return impacto
    }

    private companion object {
        /** Sem acelerar, o carro perde esta fração da velocidade por segundo (por exp(-k t)). */
        const val ATRITO = 1.2
        /** A ré chega a esta fração da velocidade máxima. */
        const val RE = 0.35
        /** Maior deslocamento por passo de colisão, em células (a parede tem 1). */
        const val PASSO_MAX = 0.2
    }
}
