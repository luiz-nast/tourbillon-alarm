package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.Pintura.L
import com.implacavel.alarme.jogo.Pintura.cor
import com.implacavel.alarme.jogo.Pintura.gerar
import com.implacavel.alarme.jogo.Pintura.ruido
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A arma na mão, pronta para a tela: [pixels] ARGB quadrados ([SpritesDeArmas.TAM]), com a boca do cano em ([bocaX], [bocaY])
 * (0..1 da imagem) e a cor do [flash] do tiro.
 */
class Arte(val pixels: IntArray, val bocaX: Float, val bocaY: Float, val flash: Int)

/** Como a arma está desenhada na hora: a [arma] (na troca, a que sai ou a que entra), o deslocamento em frações do tamanho do desenho, o giro e o [flash] (1..0). Mutável: a tela reaproveita um só. */
class Pose(var arma: Arma = PISTOLA, var dx: Double = 0.0, var dy: Double = 0.0, var giro: Double = 0.0, var flash: Double = 0.0)

/**
 * As armas na mão (gerados por código: nada de arquivo) e os desenhos das armas no mundo. Cada arma é desenhada em 2x, com
 * sombreado de metal, brilho, detalhes, contorno e a mão enluvada, e reduzida (suaviza as bordas). A vista é de trás, cano para
 * cima e inclinado para o centro da tela; todas têm silhueta própria.
 */
object SpritesDeArmas {
    const val TAM = 256
    private const val HI = TAM * 2

    private val cache = ConcurrentHashMap<String, Arte>()

    /** A arte de [id], gerada na primeira vez (uns 30 ms por arma). */
    fun arte(id: String): Arte = cache.getOrPut(id) {
        val p = Pincel()
        receitas.getValue(id)(p)
        val (bx, by) = bocas.getValue(id).let { p.ponto(it.first, it.second) }
        Arte(p.pronto(), bx, by, flash.getValue(id))
    }

    // ---- a pose (a tela só obedece)

    private const val DURACAO_DO_COICE = 0.2
    /** O clarão dura mais nas armas lentas, de tiro forte: 0,1 s; nas rápidas, 0,07 s. */
    fun duracaoDoFlash(a: Arma) = if (a.intervalo >= 0.5) 0.1 else 0.07

    /** O balanço ao andar, o recuo do tiro, o flash do cano e a troca (a que estava desce em 0,15 s; a nova sobe em 0,15 s). */
    fun pose(p: Partida, saida: Pose = Pose()): Pose {
        val a = p.jogador.arma
        val fase = p.caminhado * 2.6
        var dx = sin(fase) * 0.022 * p.balanco
        var dy = abs(cos(fase)) * 0.025 * p.balanco
        val r = (1 - p.desdeOTiro / DURACAO_DO_COICE).coerceIn(0.0, 1.0)
        dy += r * r * 0.07 * a.coice
        dx -= r * r * 0.012 * a.coice
        var giro = -r * r * 0.05 * a.coice + sin(fase) * 0.012 * p.balanco
        var mostrada = a
        val s = p.desdeATroca / Partida.TEMPO_DA_TROCA
        if (s < 1) {
            val descida = if (s < 0.5) (s * 2).pow(2) else (1 - (s - 0.5) * 2).pow(2)
            if (s < 0.5) mostrada = p.armaSaindo
            dy += descida * 1.05
            giro += descida * 0.25
        }
        return saida.also {
            it.arma = mostrada; it.dx = dx; it.dy = dy; it.giro = giro
            it.flash = if (mostrada === a) (1 - p.desdeOTiro / duracaoDoFlash(a)).coerceIn(0.0, 1.0) else 0.0
        }
    }

    // ---- as receitas das armas (coordenadas da arma: u de lado, v de cima para baixo, 0..1; o cano fica em u = 0,5)

    private val ACO = cor(78, 86, 100)
    private val ACO_ESCURO = cor(44, 48, 58)
    private val ACO_CLARO = cor(128, 138, 154)
    private val BRONZE = cor(190, 140, 62)
    private val MADEIRA = cor(124, 76, 40)
    private val OLIVA = cor(92, 104, 62)
    private val POLIMERO = cor(40, 42, 50)

    private val receitas: Map<String, (Pincel) -> Unit> = mapOf(
        "pistola" to { p ->
            p.escala = 1.2
            p.tubo(0.5, 0.045, 0.19, 0.05, 0.3, ACO_CLARO)                                       // o cano que sai da massa
            p.boca(0.5, 0.2, 0.045)
            p.caixa(listOf(0.42, 0.28, 0.58, 0.28, 0.595, 0.64, 0.405, 0.64), ACO)             // o ferrolho
            p.caixa(listOf(0.455, 0.285, 0.545, 0.285, 0.55, 0.64, 0.45, 0.64), ACO_CLARO)      // o topo, que pega a luz
            repeat(6) { p.linha(0.42, 0.5 + it * 0.022, 0.455, 0.5 + it * 0.022, 0.008, ACO_ESCURO); p.linha(0.545, 0.5 + it * 0.022, 0.58, 0.5 + it * 0.022, 0.008, ACO_ESCURO) }
            p.caixa(listOf(0.488, 0.215, 0.512, 0.215, 0.512, 0.3, 0.488, 0.3), ACO_ESCURO)    // a massa de mira
            p.caixa(listOf(0.425, 0.6, 0.47, 0.6, 0.47, 0.645, 0.425, 0.645), ACO_ESCURO)      // a alça de mira
            p.caixa(listOf(0.53, 0.6, 0.575, 0.6, 0.575, 0.645, 0.53, 0.645), ACO_ESCURO)
            p.caixa(listOf(0.43, 0.64, 0.57, 0.64, 0.585, 1.02, 0.415, 1.02), POLIMERO)         // a empunhadura
            p.elipse(0.5, 0.685, 0.022, 0.016, BRONZE)                                           // o cão
            p.maoAtras(0.5, 0.78, 0.085)
        },
        "escopeta" to { p ->
            p.tubo(0.447, 0.05, 0.03, 0.058, 0.62, ACO)                                           // os dois canos
            p.tubo(0.553, 0.05, 0.03, 0.058, 0.62, ACO)
            p.caixa(listOf(0.488, 0.04, 0.512, 0.04, 0.518, 0.6, 0.482, 0.6), ACO_CLARO)        // a ventilação entre eles
            p.boca(0.447, 0.04, 0.04)
            p.boca(0.553, 0.04, 0.04)
            p.caixa(listOf(0.488, 0.02, 0.512, 0.02, 0.512, 0.055, 0.488, 0.055), BRONZE)        // a massa de mira, de bronze
            p.madeira(listOf(0.385, 0.4, 0.615, 0.4, 0.635, 0.66, 0.365, 0.66))                  // a alça de madeira
            repeat(5) { p.linha(0.4, 0.43 + it * 0.045, 0.6, 0.43 + it * 0.045, 0.006, cor(64, 36, 18)) }
            p.caixa(listOf(0.40, 0.61, 0.6, 0.61, 0.62, 0.68, 0.38, 0.68), ACO)                 // o ferrolho
            p.elipse(0.5, 0.645, 0.05, 0.016, BRONZE)                                            // a trava de bronze
            p.madeira(listOf(0.43, 0.68, 0.57, 0.68, 0.6, 1.02, 0.4, 1.02))                       // a coronha
            p.maoApoio(0.5, 0.5, 0.15)
            p.maoAtras(0.5, 0.86, 0.1)
        },
        "metralha" to { p ->
            p.tubo(0.5, 0.04, 0.2, 0.045, 0.36, ACO_ESCURO)                                       // o cano nu na ponta
            p.boca(0.5, 0.205, 0.04)
            p.tubo(0.5, 0.11, 0.34, 0.125, 0.66, ACO)                                            // o tubo furado
            repeat(5) { i -> repeat(2) { l -> p.elipse(0.5 + (l - 0.5) * 0.06, 0.4 + i * 0.045, 0.018, 0.014, cor(10, 10, 14)) } }
            p.caixa(listOf(0.40, 0.64, 0.6, 0.64, 0.615, 0.84, 0.385, 0.84), ACO_ESCURO)       // a caixa do mecanismo
            p.caixa(listOf(0.435, 0.655, 0.565, 0.655, 0.575, 0.7, 0.425, 0.7), ACO)
            p.caixa(listOf(0.6, 0.55, 0.78, 0.62, 0.79, 0.9, 0.61, 0.9), ACO)                     // o carregador de lado
            p.caixa(listOf(0.625, 0.62, 0.76, 0.68, 0.765, 0.88, 0.625, 0.88), cor(60, 66, 80))
            p.caixa(listOf(0.485, 0.31, 0.515, 0.31, 0.515, 0.4, 0.485, 0.4), ACO_CLARO)         // o trilho de mira
            p.caixa(listOf(0.43, 0.84, 0.57, 0.84, 0.585, 1.02, 0.415, 1.02), POLIMERO)
            p.elipse(0.5, 0.62, 0.05, 0.02, BRONZE)
            p.maoApoio(0.5, 0.5, 0.16)
            p.maoAtras(0.5, 0.92, 0.1)
        },
        "arpao" to { p ->
            p.farpa()
            p.tubo(0.5, 0.032, 0.23, 0.04, 0.7, cor(70, 120, 126))                                // o tubo comprido de latão azulado
            repeat(3) { p.caixa(listOf(0.455, 0.38 + it * 0.1, 0.545, 0.38 + it * 0.1, 0.55, 0.405 + it * 0.1, 0.45, 0.405 + it * 0.1), BRONZE) } // as cintas
            p.tubo(0.64, 0.085, 0.5, 0.09, 0.86, cor(150, 54, 46))                                // o tanque de pressão
            p.elipse(0.64, 0.5, 0.085, 0.022, cor(190, 80, 64))
            p.disco(0.5, 0.62, 0.055, cor(228, 226, 214))                                         // o manômetro
            p.disco(0.5, 0.62, 0.04, cor(20, 24, 30))
            p.linha(0.5, 0.62, 0.52, 0.595, 0.01, cor(240, 70, 50))
            p.caixa(listOf(0.42, 0.66, 0.58, 0.66, 0.6, 0.88, 0.4, 0.88), ACO)
            p.caixa(listOf(0.435, 0.87, 0.565, 0.87, 0.58, 1.02, 0.42, 1.02), POLIMERO)
            p.maoApoio(0.5, 0.45, 0.14)
            p.maoAtras(0.5, 0.94, 0.1)
        },
        "morteiro" to { p ->
            p.granadaNoCano()
            p.tubo(0.5, 0.2, 0.17, 0.25, 0.7, OLIVA)                                              // o tubo grosso
            p.elipse(0.5, 0.17, 0.2, 0.05, cor(60, 70, 44))                                      // a boca larga
            p.elipse(0.5, 0.175, 0.15, 0.036, cor(10, 10, 12))
            repeat(2) { p.caixa(listOf(0.3, 0.32 + it * 0.2, 0.7, 0.32 + it * 0.2, 0.705, 0.355 + it * 0.2, 0.295, 0.355 + it * 0.2), ACO_ESCURO) } // as cintas
            repeat(6) { p.disco(0.33 + it * 0.068, 0.337, 0.009, ACO_CLARO); p.disco(0.33 + it * 0.068, 0.537, 0.009, ACO_CLARO) } // os rebites
            p.caixa(listOf(0.41, 0.68, 0.59, 0.68, 0.62, 0.78, 0.38, 0.78), ACO)                 // o pé da arma
            p.caixa(listOf(0.2, 0.46, 0.3, 0.46, 0.3, 0.52, 0.2, 0.52), ACO_ESCURO)             // as alças
            p.caixa(listOf(0.7, 0.46, 0.8, 0.46, 0.8, 0.52, 0.7, 0.52), ACO_ESCURO)
            p.caixa(listOf(0.435, 0.78, 0.565, 0.78, 0.58, 1.02, 0.42, 1.02), POLIMERO)
            p.maoApoio(0.25, 0.54, 0.14)
            p.maoAtras(0.5, 0.92, 0.1)
        },
        "raio" to { p ->
            p.tubo(0.5, 0.036, 0.2, 0.05, 0.7, cor(96, 62, 138))                                 // a haste
            repeat(5) { i ->                                                                      // as bobinas de cobre
                val v = 0.3 + i * 0.075
                val l = 0.12 - i * 0.012
                p.elipse(0.5, v, l, 0.026, BRONZE)
                p.elipse(0.5, v - 0.008, l - 0.02, 0.016, cor(238, 192, 112))
            }
            p.orbe(0.5, 0.17, 0.075)
            p.caixa(listOf(0.4, 0.66, 0.6, 0.66, 0.62, 0.84, 0.38, 0.84), cor(74, 56, 112))      // a carcaça
            p.caixa(listOf(0.44, 0.69, 0.56, 0.69, 0.57, 0.74, 0.43, 0.74), cor(110, 232, 255))  // a janela da carga
            p.caixa(listOf(0.435, 0.84, 0.565, 0.84, 0.58, 1.02, 0.42, 1.02), POLIMERO)
            p.maoApoio(0.5, 0.5, 0.11)
            p.maoAtras(0.5, 0.92, 0.1)
        },
        "lanca-chamas" to { p ->
            p.piloto()
            p.tubo(0.5, 0.045, 0.2, 0.065, 0.44, ACO_ESCURO)                                     // o bico
            p.tubo(0.5, 0.1, 0.44, 0.1, 0.68, ACO)                                                // o cano de vazão
            p.caixa(listOf(0.44, 0.46, 0.56, 0.46, 0.56, 0.5, 0.44, 0.5), BRONZE)
            p.tubo(0.7, 0.13, 0.4, 0.13, 0.92, cor(190, 60, 40))                                  // o tanque grande, vermelho
            p.elipse(0.7, 0.4, 0.13, 0.03, cor(222, 96, 70))
            p.caixa(listOf(0.57, 0.55, 0.83, 0.55, 0.83, 0.6, 0.57, 0.6), cor(250, 214, 80))      // a faixa de aviso
            p.linha(0.6, 0.6, 0.55, 0.68, 0.016, POLIMERO)                                        // a mangueira
            p.caixa(listOf(0.42, 0.68, 0.58, 0.68, 0.6, 0.86, 0.4, 0.86), ACO)
            p.caixa(listOf(0.435, 0.86, 0.565, 0.86, 0.58, 1.02, 0.42, 1.02), POLIMERO)
            p.maoApoio(0.5, 0.52, 0.12)
            p.maoAtras(0.5, 0.94, 0.1)
        },
        "rifle" to { p ->
            p.tubo(0.5, 0.026, 0.08, 0.03, 0.7, ACO_ESCURO)                                       // o cano fino e longo
            p.boca(0.5, 0.085, 0.026)
            p.caixa(listOf(0.488, 0.06, 0.512, 0.06, 0.512, 0.13, 0.488, 0.13), ACO_CLARO)
            p.madeira(listOf(0.455, 0.52, 0.545, 0.52, 0.56, 0.78, 0.44, 0.78))                   // a coronha e o guarda-mão
            p.caixa(listOf(0.44, 0.4, 0.56, 0.4, 0.565, 0.54, 0.435, 0.54), ACO)                 // o ferrolho
            p.tubo(0.5, 0.075, 0.28, 0.075, 0.48, cor(48, 54, 60))                                // a luneta
            p.elipse(0.5, 0.28, 0.08, 0.03, cor(70, 76, 86))                                     // o aro da frente
            p.elipse(0.5, 0.283, 0.062, 0.022, cor(20, 40, 70))
            p.disco(0.485, 0.277, 0.012, cor(230, 244, 255))                                      // o brilho da lente
            p.caixa(listOf(0.43, 0.3, 0.45, 0.3, 0.45, 0.43, 0.43, 0.43), ACO_ESCURO)           // as torres de ajuste
            p.caixa(listOf(0.55, 0.3, 0.57, 0.3, 0.57, 0.43, 0.55, 0.43), ACO_ESCURO)
            p.linha(0.57, 0.6, 0.66, 0.66, 0.018, ACO_CLARO)                                     // a alavanca do ferrolho
            p.disco(0.665, 0.665, 0.026, ACO_CLARO)
            p.madeira(listOf(0.435, 0.78, 0.565, 0.78, 0.6, 1.02, 0.4, 1.02))
            p.maoApoio(0.5, 0.62, 0.11)
            p.maoAtras(0.5, 0.93, 0.095)
        },
    )

    /** A boca do cano de cada arma, nas coordenadas da arma (u, v). */
    private val bocas = mapOf(
        "pistola" to (0.5 to 0.19), "escopeta" to (0.5 to 0.03), "metralha" to (0.5 to 0.2), "arpao" to (0.5 to 0.0),
        "morteiro" to (0.5 to 0.0), "raio" to (0.5 to 0.1), "lanca-chamas" to (0.5 to 0.06), "rifle" to (0.5 to 0.08),
    )

    private val flash = mapOf(
        "pistola" to cor(255, 224, 140), "escopeta" to cor(255, 190, 90), "metralha" to cor(255, 220, 130), "arpao" to cor(160, 240, 255),
        "morteiro" to cor(255, 170, 70), "raio" to cor(150, 230, 255), "lanca-chamas" to cor(255, 150, 40), "rifle" to cor(255, 236, 170),
    )

    // ---- o pincel

    private class Forma(val contem: (Double, Double) -> Boolean, val u0: Double, val v0: Double, val u1: Double, val v1: Double)

    /** (u, v, t, s, borda) -> cor: [t] e [s] vão de 0 a 1 na caixa da forma (de lado e de cima para baixo); [borda] é 1 no canto de cima/esquerda (luz), -1 no de baixo/direita (sombra). */
    private fun interface Tinta { fun cor(u: Double, v: Double, t: Double, s: Double, borda: Int): Int }

    private class Pincel {
        val px = IntArray(HI * HI)
        // A arma fica inclinada: o cano aponta um pouco para o centro da tela.
        private val giro = -0.14
        private val cs = cos(giro)
        private val sn = sin(giro)
        private val pivoX = 0.58
        private val pivoY = 1.02
        /** Aumenta a arma toda em torno do pulso (a Pistola, pequena, ganha corpo). */
        var escala = 1.0

        private fun paraTela(u: Double, v: Double) = doubleArrayOf(pivoX + ((u - 0.5) * cs - (v - 1.0) * sn) * escala, pivoY + ((u - 0.5) * sn + (v - 1.0) * cs) * escala)

        fun desenhar(f: Forma, tinta: Tinta) {
            val cantos = listOf(f.u0 to f.v0, f.u1 to f.v0, f.u0 to f.v1, f.u1 to f.v1).map { paraTela(it.first, it.second) }
            val x0 = (cantos.minOf { it[0] } * HI).toInt().coerceIn(0, HI - 1)
            val x1 = (cantos.maxOf { it[0] } * HI).toInt().coerceIn(0, HI - 1)
            val y0 = (cantos.minOf { it[1] } * HI).toInt().coerceIn(0, HI - 1)
            val y1 = (cantos.maxOf { it[1] } * HI).toInt().coerceIn(0, HI - 1)
            val folga = 0.006 // em unidades da arma
            for (y in y0..y1) for (x in x0..x1) {
                val dx = (x + 0.5) / HI - pivoX
                val dy = (y + 0.5) / HI - pivoY
                val u = (dx * cs + dy * sn) / escala + 0.5
                val v = (-dx * sn + dy * cs) / escala + 1.0
                if (!f.contem(u, v)) continue
                val borda = if (!f.contem(u - folga, v - folga)) 1 else if (!f.contem(u + folga, v + folga)) -1 else 0
                val t = ((u - f.u0) / (f.u1 - f.u0)).coerceIn(0.0, 1.0)
                val s = ((v - f.v0) / (f.v1 - f.v0)).coerceIn(0.0, 1.0)
                val c = tinta.cor(u, v, t, s, borda)
                val n = ruido(x, y, 3)
                px[y * HI + x] = cor(((c shr 16) and 255) + n, ((c shr 8) and 255) + n, (c and 255) + n)
            }
        }

        // formas

        private fun poligono(p: List<Double>): Forma {
            val n = p.size / 2
            return Forma(
                { u, v ->
                    var dentro = false
                    var j = n - 1
                    for (i in 0 until n) {
                        val yi = p[2 * i + 1]; val yj = p[2 * j + 1]
                        if ((yi > v) != (yj > v) && u < (p[2 * j] - p[2 * i]) * (v - yi) / (yj - yi) + p[2 * i]) dentro = !dentro
                        j = i
                    }
                    dentro
                },
                (0 until n).minOf { p[2 * it] }, (0 until n).minOf { p[2 * it + 1] }, (0 until n).maxOf { p[2 * it] }, (0 until n).maxOf { p[2 * it + 1] },
            )
        }

        private fun elipseF(cu: Double, cv: Double, ru: Double, rv: Double) =
            Forma({ u, v -> ((u - cu) / ru).pow(2) + ((v - cv) / rv).pow(2) <= 1 }, cu - ru, cv - rv, cu + ru, cv + rv)

        private fun capsula(u0: Double, v0: Double, u1: Double, v1: Double, l: Double): Forma {
            val dx = u1 - u0; val dy = v1 - v0
            val q = dx * dx + dy * dy
            return Forma(
                { u, v ->
                    val k = (((u - u0) * dx + (v - v0) * dy) / q).coerceIn(0.0, 1.0)
                    hypot(u - (u0 + k * dx), v - (v0 + k * dy)) <= l / 2
                },
                min(u0, u1) - l / 2, min(v0, v1) - l / 2, max(u0, u1) + l / 2, max(v0, v1) + l / 2,
            )
        }

        // tintas

        private fun cilindro(base: Int) = Tinta { _, _, t, _, b -> borda(cilindroCor(base, t), b) }

        private fun plana(base: Int) = Tinta { _, _, _, s, b -> borda(mod(base, 1.12 - 0.3 * s), b) }

        private fun borda(c: Int, b: Int) = when (b) { 1 -> mod(c, 1.4); -1 -> mod(c, 0.55); else -> c }

        // peças

        /** Um tubo (cilindro) vertical em [u], de [v0] (meia-largura [l0]) a [v1] (meia-largura [l1]): o brilho corre ao longo dele. */
        fun tubo(u: Double, l0: Double, v0: Double, l1: Double, v1: Double, base: Int) = desenhar(poligono(listOf(u - l0, v0, u + l0, v0, u + l1, v1, u - l1, v1)), cilindro(base))

        fun caixa(pts: List<Double>, base: Int) = desenhar(poligono(pts), plana(base))

        fun madeira(pts: List<Double>) = desenhar(poligono(pts), Tinta { u, v, t, s, b ->
            val veio = sin(v * 70 + sin(u * 40) * 2.0) * 0.5 + 0.5
            borda(cilindroCor(mix(MADEIRA, cor(70, 38, 18), veio * 0.55), 0.2 + t * 0.6, 0.15), b)
        })

        fun elipse(cu: Double, cv: Double, ru: Double, rv: Double, base: Int) = desenhar(elipseF(cu, cv, ru, rv), Tinta { _, _, t, s, b -> borda(cilindroCor(base, t * 0.8 + 0.1), b) })

        fun disco(cu: Double, cv: Double, r: Double, base: Int) = desenhar(elipseF(cu, cv, r, r), Tinta { _, _, t, s, b ->
            borda(mod(base, 1.25 - 0.55 * hypot(t - 0.38, s - 0.38) * 2), b)
        })

        /** Uma cápsula (dedo, cabo, tubo fino) de eixo qualquer, sombreada como cilindro ao longo do eixo. */
        fun dedo(u0: Double, v0: Double, u1: Double, v1: Double, l: Double, base: Int) {
            val dx = u1 - u0; val dy = v1 - v0
            val comp = hypot(dx, dy)
            desenhar(capsula(u0, v0, u1, v1, l), Tinta { u, v, _, _, b -> borda(cilindroCor(base, (((u - u0) * dy - (v - v0) * dx) / comp / (l / 2) + 1) / 2, 0.3), b) })
        }

        fun linha(u0: Double, v0: Double, u1: Double, v1: Double, l: Double, base: Int) = desenhar(capsula(u0, v0, u1, v1, l), Tinta { _, _, _, s, b -> borda(mod(base, 1.2 - 0.4 * s), b) })

        /** A boca de um cano: um aro de aço com o furo escuro e um reflexo. */
        fun boca(u: Double, v: Double, r: Double) {
            elipse(u, v, r * 1.35, r * 0.62, ACO_CLARO)
            elipse(u, v + r * 0.04, r * 0.95, r * 0.44, cor(6, 6, 9))
            elipse(u - r * 0.3, v + r * 0.1, r * 0.2, r * 0.1, cor(40, 44, 54))
        }

        /** A mão que segura a empunhadura, de costas: palma, quatro dedos, polegar, a tira do pulso e a manga. */
        fun maoAtras(u: Double, v: Double, l: Double) {
            val couro = cor(70, 54, 44)
            val manga = cor(38, 58, 84)
            caixa(listOf(u - l * 1.3, v + 0.14, u + l * 1.3, v + 0.14, u + l * 1.7, 1.2, u - l * 1.7, 1.2), manga)             // a manga
            linha(u - l * 1.25, v + 0.2, u + l * 1.25, v + 0.2, 0.008, mod(manga, 0.6))
            elipse(u, v + 0.065, l * 1.3, 0.1, couro)                                                                       // as costas da mão
            caixa(listOf(u - l * 1.15, v + 0.1, u + l * 1.15, v + 0.1, u + l * 1.25, v + 0.145, u - l * 1.25, v + 0.145), cor(150, 120, 80)) // a tira do pulso
            disco(u, v + 0.122, 0.012, ACO_CLARO)
            for (i in 0 until 4) dedo(u - l * 0.93 + i * l * 0.62, v + 0.06, u - l * 0.93 + i * l * 0.62, v - 0.012, l * 0.6, mod(couro, 1.1 + 0.05 * (i % 2)))
            dedo(u - l * 1.2, v + 0.09, u - l * 0.75, v + 0.0, l * 0.5, mod(couro, 1.15))                                   // o polegar
            repeat(4) { disco(u - l * 0.93 + it * l * 0.62, v + 0.012, l * 0.13, mod(couro, 1.55)) }                           // o brilho dos nós
        }

        /** A mão de apoio, de lado, com os dedos enrolados no cano ou na caixa: dedos de comprimentos diferentes, polegar e manga. */
        fun maoApoio(u: Double, v: Double, l: Double) {
            val couro = cor(74, 58, 46)
            caixa(listOf(u - l * 0.95, v - 0.01, u - l * 0.95, v + 0.11, u - l * 3.4, v + 0.6, u - l * 3.4, v + 0.4), cor(38, 58, 84))   // o braço, para baixo e para a esquerda
            elipse(u - l * 0.7, v + 0.04, l * 0.55, 0.06, couro)                                                             // a palma
            for (i in 0 until 4) dedo(u - l * 0.45, v - 0.045 + i * 0.03, u + l * (0.5 + 0.1 * (i % 3 == 1).compareTo(false)), v - 0.04 + i * 0.03, 0.03, mod(couro, 1.15 - 0.05 * i))
            dedo(u - l * 0.9, v - 0.045, u - l * 0.25, v - 0.075, 0.028, mod(couro, 1.3))                                    // o polegar por cima
            for (i in 0 until 3) linha(u - l * 0.2, v - 0.03 + i * 0.03, u + l * 0.45, v - 0.03 + i * 0.03, 0.004, mod(couro, 0.45))
        }

        // peças de uma arma só

        fun farpa() {
            val ferro = cor(172, 190, 204)
            caixa(listOf(0.5, 0.0, 0.54, 0.075, 0.51, 0.07, 0.51, 0.12, 0.49, 0.12, 0.49, 0.07, 0.46, 0.075), ferro)      // a ponta de arpão, com farpas
            caixa(listOf(0.5, 0.012, 0.525, 0.07, 0.5, 0.062, 0.475, 0.07), mod(ferro, 1.2))
            tubo(0.5, 0.012, 0.1, 0.014, 0.24, mod(ferro, 0.85))                                                  // a haste, com a corda enrolada
            repeat(3) { linha(0.485, 0.15 + it * 0.025, 0.515, 0.17 + it * 0.025, 0.012, cor(226, 200, 150)) }
        }

        fun granadaNoCano() {
            tubo(0.5, 0.075, 0.05, 0.09, 0.2, cor(60, 66, 44))                                                     // a ponta da granada saindo da boca
            elipse(0.5, 0.01, 0.075, 0.03, cor(150, 72, 50))
            caixa(listOf(0.425, 0.1, 0.575, 0.1, 0.58, 0.125, 0.42, 0.125), BRONZE)
        }

        fun orbe(cu: Double, cv: Double, r: Double) {
            elipse(cu, cv, r * 1.8, r * 1.8, cor(70, 200, 240))
            desenhar(elipseF(cu, cv, r * 1.5, r * 1.5), Tinta { _, _, t, s, _ -> mix(cor(220, 255, 255), cor(60, 170, 235), hypot(t - 0.5, s - 0.5) * 2) })
            desenhar(elipseF(cu, cv, r, r), Tinta { _, _, t, s, _ -> mix(cor(255, 255, 255), cor(150, 240, 255), hypot(t - 0.45, s - 0.45) * 1.8) })
        }

        fun piloto() {
            elipse(0.5, 0.085, 0.02, 0.035, cor(255, 150, 40))                                                          // a chama piloto
            desenhar(elipseF(0.5, 0.095, 0.011, 0.024), Tinta { _, _, _, s, _ -> mix(cor(255, 250, 200), cor(255, 190, 60), s) })
            caixa(listOf(0.486, 0.115, 0.514, 0.115, 0.516, 0.215, 0.484, 0.215), BRONZE)
        }

        // acabamento

        /** O contorno escuro à volta de tudo, e a redução de 2x para o tamanho final. */
        fun pronto(): IntArray {
            val contorno = cor(12, 12, 18)
            val r = 3
            val com = px.copyOf()
            for (y in 0 until HI) for (x in 0 until HI) if (px[y * HI + x] ushr 24 == 0) {
                var perto = false
                loop@ for (dy in -r..r) for (dx in -r..r) {
                    if (dx * dx + dy * dy > r * r) continue
                    val xx = x + dx; val yy = y + dy
                    if (xx in 0 until HI && yy in 0 until HI && px[yy * HI + xx] ushr 24 != 0) { perto = true; break@loop }
                }
                if (perto) com[y * HI + x] = contorno
            }
            return IntArray(TAM * TAM) { i ->
                val x = (i % TAM) * 2
                val y = (i / TAM) * 2
                var a = 0; var rr = 0; var g = 0; var b = 0
                for ((dx, dy) in listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1)) {
                    val c = com[(y + dy) * HI + x + dx]
                    if (c ushr 24 != 0) { a++; rr += (c shr 16) and 255; g += (c shr 8) and 255; b += c and 255 }
                }
                if (a == 0) 0 else cor(rr / a, g / a, b / a, a * 255 / 4)
            }
        }

        /** Onde fica a boca do cano na imagem final, de [u], [v] da arma. */
        fun ponto(u: Double, v: Double) = paraTela(u, v).let { it[0].toFloat() to it[1].toFloat() }

    }

    // ---- cores

    private fun mod(c: Int, k: Double) = cor((((c shr 16) and 255) * k).toInt(), (((c shr 8) and 255) * k).toInt(), ((c and 255) * k).toInt())

    private fun mix(a: Int, b: Int, t: Double) = cor(
        (((a shr 16) and 255) * (1 - t) + ((b shr 16) and 255) * t).toInt(),
        (((a shr 8) and 255) * (1 - t) + ((b shr 8) and 255) * t).toInt(),
        ((a and 255) * (1 - t) + (b and 255) * t).toInt(),
    )

    /** Metal de um cilindro: [t] 0..1 de um lado ao outro, luz vinda de cima à esquerda, brilho estreito e as bordas escuras. */
    private fun cilindroCor(base: Int, t: Double, metal: Double = 0.75): Int {
        val nx = 2 * t - 1
        val nz = sqrt(max(0.0, 1 - nx * nx))
        val difuso = 0.32 + 0.78 * max(0.0, -0.5 * nx + 0.85 * nz)
        val brilho = max(0.0, -0.3 * nx + 0.95 * nz).pow(22.0) * metal
        val c = mod(base, difuso * (if (abs(nx) > 0.9) 0.7 else 1.0))
        val add = (230 * brilho).toInt()
        return cor(((c shr 16) and 255) + add, ((c shr 8) and 255) + add, (c and 255) + add)
    }

    // ---- os desenhos que as armas soltam no mundo (64 x 64, de [Efeito]); o alfa é tudo ou nada

    /** Uma bolha de [raio] px; [vazada] deixa só metade dos pixels (xadrez), que lê como translúcido sem alfa no render. */
    private fun bolha(quadro: Int, raio: Int, cores: (Double) -> Int, larg: Double, sal: Int, vazada: Boolean = false) = Sprite(
        gerar(L, L) { x, y ->
            val d = hypot(x - 31.5, y - 31.5)
            val r = raio * (0.78 + ruido(x, y, 50, sal + quadro) / 100.0)
            if (d <= r && !(vazada && (x + y) % 2 == 0)) cores(d / raio) else 0
        },
        larg, larg,
    )

    private val QUENTE = { t: Double -> if (t < 0.4) cor(255, 244, 170) else if (t < 0.75) cor(255, 160, 50) else cor(214, 70, 30) }

    val efeitos: Map<String, List<Sprite>> = mapOf(
        "chama" to List(4) { k -> bolha(k, 9 + k * 4, { t -> mix(QUENTE(t), cor(150, 50, 24), k / 4.0) }, 0.2 + 0.07 * k, 3, vazada = true) },
        "brasa" to List(3) { k -> bolha(k, 8 + k * 2, { t -> mix(QUENTE(t), cor(150, 50, 24), k / 3.0) }, 0.2, 3, vazada = true) },
        "raio" to List(3) { k -> bolha(k, 10 - k * 2, { t -> if (t < 0.5) cor(240, 255, 255) else cor(110, 200, 255) }, 0.3, 7) },
        "traco" to List(2) { k -> bolha(k, 6 - k, { t -> if (t < 0.5) cor(255, 250, 210) else cor(255, 214, 110) }, 0.16, 9) },
        "arpao" to List(3) { k -> bolha(k, 9 - k * 2, { t -> if (t < 0.5) cor(230, 255, 255) else cor(90, 200, 220) }, 0.24, 11) },
        "granada" to listOf(
            Sprite(
                gerar(L, L) { x, y ->
                    val n = ruido(x, y, 8)
                    when {
                        hypot(x - 31.5, y - 31.5) > 20 -> 0
                        y in 28..34 -> cor(200 + n, 150 + n, 70)
                        else -> cor(84 + n - (x - 12) / 3, 96 + n - (x - 12) / 3, 60 + n)
                    }
                },
                0.36, 0.36,
            ),
        ),
    )
}
