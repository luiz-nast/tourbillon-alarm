package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.Pintura.L
import com.implacavel.alarme.jogo.Pintura.cor
import com.implacavel.alarme.jogo.Pintura.gerar
import com.implacavel.alarme.jogo.Pintura.ruido
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A arma na mão, pronta para a tela: [pixels] ARGB quadrados ([SpritesDeArmas.TAM]), com a boca do cano em ([bocaX], [bocaY])
 * (0..1 da imagem) e os [flashes] do tiro (três quadros, do maior ao menor, apontando para a direita da imagem; cada arma tem o seu
 * formato; vazio no Lança-chamas, que a tela desenha como jato). [vazia] é a mesma arte sem o projétil montado (Arpão e Morteiro
 * depois do tiro, até recarregar), ou null nas armas sem projétil.
 */
class Arte(val pixels: IntArray, val bocaX: Float, val bocaY: Float, val flashes: List<IntArray>, val vazia: IntArray? = null)

/** Como a arma está desenhada na hora: a [arma] (na troca, a que sai ou a que entra), o deslocamento em frações do tamanho do desenho, o giro, o [flash] (1..0) e se a [carregada] mostra o projétil montado. Mutável: a tela reaproveita um só. */
class PoseDaArma(var arma: Arma = PISTOLA, var dx: Double = 0.0, var dy: Double = 0.0, var giro: Double = 0.0, var flash: Double = 0.0, var carregada: Boolean = true)

/**
 * As armas na mão (geradas por código: nada de arquivo) e os desenhos das armas no mundo. A vista é de três quartos: a arma entra
 * pela direita de baixo, de lado e inclinada para a mira, com perspectiva (o cabo é mais grosso que o cano), o antebraço de manga
 * sombreada e a mão enluvada. Cada arma é desenhada em 2x, com sombreado de metal, brilho, detalhes e contorno, e reduzida.
 */
object SpritesDeArmas {
    const val TAM = 320
    private const val HI = TAM * 2

    /** Onde o pulso fica na imagem (0..1): a tela gira a arma em torno dele. */
    const val PIVO_X = 0.6f
    const val PIVO_Y = 1.12f

    /** O giro da arma na imagem: o cano aponta para cima e para a esquerda. */
    const val GIRO = -1.0

    private val cache = ConcurrentHashMap<String, Arte>()

    /** A arte de [id], gerada na primeira vez. */
    fun arte(id: String): Arte = cache.getOrPut(id) {
        val p = Pincel(true).also(receitas.getValue(id))
        val (bx, by) = bocas.getValue(id).let { p.ponto(it.first, it.second) }
        val vazia = if (p.temProjetil) Pincel(false).also(receitas.getValue(id)).pronto() else null
        Arte(p.pronto(), bx, by, clarao(id), vazia)
    }

    // ---- a pose (a tela só obedece)

    private const val DURACAO_DO_COICE = 0.2

    /** Depois do tiro o Arpão e o Morteiro ficam sem o projétil até esta fração do intervalo entre tiros: o dono vê a recarga. */
    private const val RECARGA_DO_PROJETIL = 0.85

    /** O clarão dura mais nas armas lentas, de tiro forte: 0,1 s; nas rápidas, 0,07 s; o jato do Lança-chamas (tiro a cada 0,12 s) dura até o próximo, para não piscar. */
    fun duracaoDoFlash(a: Arma) = if (a.intervalo >= 0.5) 0.1 else if (a.id == "lanca-chamas") 0.2 else 0.07

    /** O balanço ao andar, o recuo do tiro, o flash do cano e a troca (a que estava desce em 0,15 s; a nova sobe em 0,15 s). Escreve em [saida]. */
    fun pose(p: Partida, saida: PoseDaArma = PoseDaArma()): PoseDaArma {
        val a = p.jogador.arma
        val fase = p.caminhado * 2.6
        var dx = sin(fase) * 0.022 * p.balanco
        var dy = abs(cos(fase)) * 0.025 * p.balanco
        val r = (1 - p.desdeOTiro / DURACAO_DO_COICE).coerceIn(0.0, 1.0)
        dy += r * r * 0.07 * a.coice
        dx += r * r * 0.012 * a.coice // o coice empurra a arma para trás: para a direita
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
            it.carregada = mostrada !== a || p.desdeOTiro >= RECARGA_DO_PROJETIL * a.intervalo
            it.flash = if (mostrada === a) (1 - p.desdeOTiro / duracaoDoFlash(a)).coerceIn(0.0, 1.0) else 0.0
        }
    }

    // ---- o clarão do cano: 3 quadros de 128 x 128, o cano em (16, 64) e o clarão para a direita; cada tipo de arma tem o seu formato

    private const val F = 128

    /** O clarão de [id]: estrela de línguas (pistola, metralha, rifle), leque largo (escopeta), sopro de fumaça (morteiro), estalo de ar (arpão), faíscas (raio); o lança-chamas não tem (a tela desenha o jato). */
    private fun clarao(id: String): List<IntArray> = when (id) {
        "pistola" -> List(3) { estrela(it, cor(255, 200, 90), 1.0, listOf(Triple(0.0, 1.0, 1.0), Triple(0.42, 0.62, 0.6), Triple(-0.42, 0.62, 0.6), Triple(0.85, 0.36, 0.6), Triple(-0.85, 0.36, 0.6))) }
        "metralha" -> List(3) { estrela(it, cor(255, 200, 100), 0.8, listOf(Triple(0.0, 1.0, 0.8), Triple(0.3, 0.55, 0.6), Triple(-0.3, 0.55, 0.6))) }
        "rifle" -> List(3) { estrela(it, cor(255, 215, 120), 1.1, listOf(Triple(0.0, 1.25, 0.7), Triple(0.18, 0.4, 0.5), Triple(-0.18, 0.4, 0.5))) }
        "escopeta" -> List(3) { estrela(it, cor(255, 170, 60), 0.85, listOf(Triple(0.0, 0.8, 1.2), Triple(0.35, 0.72, 0.8), Triple(-0.35, 0.72, 0.8), Triple(0.7, 0.55, 0.7), Triple(-0.7, 0.55, 0.7), Triple(1.05, 0.38, 0.6), Triple(-1.05, 0.38, 0.6))) }
        "morteiro" -> List(3) { fumaca(it) }
        "arpao" -> List(3) { estalo(it, cor(140, 230, 255)) }
        "raio" -> List(3) { faiscas(it, cor(110, 190, 255)) }
        else -> emptyList()
    }

    /** Línguas de fogo abertas em leque; cada uma é (ângulo, comprimento, largura) relativos à central: um fuso, largo perto do cano e fino na ponta. */
    private fun estrela(k: Int, c: Int, comp0: Double, linguas: List<Triple<Double, Double, Double>>): IntArray {
        val comp = (108 - k * 26.0) * comp0
        val larg = 17 - k * 3.0
        return gerar(F, F) { x, y ->
            val dx = x - 16.0
            val dy = y - 64.0
            var melhor = -1.0
            for ((i, l) in linguas.withIndex()) {
                val len = comp * l.second
                val u = dx * cos(l.first) + dy * sin(l.first)
                val v = -dx * sin(l.first) + dy * cos(l.first)
                if (u < -6 || u > len) continue
                val t = (u / len).coerceIn(0.0, 1.0)
                val meia = larg * l.third * (1 - t).pow(0.8) * (0.9 + 0.25 * sin(t * 9 + i * 2.0 + k))
                if (abs(v) <= meia) melhor = max(melhor, 1 - abs(v) / meia * 0.6 - t * 0.3)
            }
            when {
                melhor < 0 -> 0
                melhor > 0.78 -> cor(255, 255, 235)
                melhor > 0.5 -> mix(cor(255, 245, 200), c, 0.25)
                else -> c
            }
        }
    }

    /** O sopro do morteiro: nuvens de fumaça cinza que crescem e clareiam, com brasa laranja no primeiro quadro. */
    private fun fumaca(k: Int): IntArray = gerar(F, F) { x, y ->
        var melhor = 0
        for (q in 0 until 6) {
            val cx = 22.0 + q * 13 + k * 8
            val cy = 64 + sin(q * 2.1 + k) * (4 + q * 3)
            val r = 9.0 + q * 3 + k * 4
            val d = hypot(x - cx, y - cy) / r
            if (d > 1 + ruido(x, y, 12, q) / 100.0) continue
            val brasa = k == 0 && q < 3 && d < 0.6
            val cinza = 235 - q * 18 - (d * 50).toInt()
            melhor = if (brasa) cor(255, 190 - q * 40, 70) else cor(cinza, cinza - 6, cinza - 14, 235 - k * 50)
        }
        melhor
    }

    /** O estalo de ar do arpão: arcos finos de onda que se abrem do cano, claros e azulados, e um brilho no centro. */
    private fun estalo(k: Int, c: Int): IntArray = gerar(F, F) { x, y ->
        val dx = x - 16.0
        val dy = y - 64.0
        val d = hypot(dx, dy)
        val ang = abs(atan2(dy, dx))
        val brilho = d < 12 - k * 3
        var onda = false
        for (n in 0..1) {
            val raio = 26.0 + n * 26 + k * 20
            if (abs(d - raio) < 3.2 - k * 0.7 && ang < 1.05 - n * 0.2) onda = true
        }
        when {
            brilho -> cor(255, 255, 255)
            onda -> if (ang < 0.5) cor(235, 252, 255, 255 - k * 40) else mix(c, cor(255, 255, 255), 0.3)
            else -> 0
        }
    }

    /** As faíscas do raio: seis fiapos quebrados que saem do cano, com núcleo branco e halo azul. */
    private fun faiscas(k: Int, c: Int): IntArray {
        val fiapos = List(6) { i ->
            var x = 16.0
            var y = 64.0
            val dir = (i - 2.5) * 0.4
            List(5) { j ->
                val passo = (14.0 + (ruido(i, j, 40, k) + 40) / 5.0) * (1 - k * 0.2)
                x += cos(dir + ruido(j, i, 40, 3 + k) / 90.0) * passo
                y += sin(dir + ruido(j, i, 40, 3 + k) / 90.0) * passo
                x to y
            }
        }
        return gerar(F, F) { px, py ->
            var menor = 99.0
            for (f in fiapos) {
                var ax = 16.0
                var ay = 64.0
                for ((bx, by) in f) {
                    val vx = bx - ax; val vy = by - ay
                    val t = (((px - ax) * vx + (py - ay) * vy) / (vx * vx + vy * vy)).coerceIn(0.0, 1.0)
                    menor = min(menor, hypot(px - (ax + t * vx), py - (ay + t * vy)))
                    ax = bx; ay = by
                }
            }
            when {
                menor < 1.6 -> cor(255, 255, 255)
                menor < 4.5 -> c
                menor < 6.5 -> cor(((c shr 16) and 255) / 2, ((c shr 8) and 255) / 2, 255, 130)
                else -> 0
            }
        }
    }

    // ---- as receitas das armas (s: do cano, 0, para trás, ~1; h: altura sobre o eixo do cano, para cima)

    private val ACO = cor(78, 86, 100)
    private val ACO_ESCURO = cor(44, 48, 58)
    private val ACO_CLARO = cor(128, 138, 154)
    private val BRONZE = cor(190, 140, 62)
    private val MADEIRA = cor(124, 76, 40)
    private val OLIVA = cor(92, 104, 62)
    private val POLIMERO = cor(40, 42, 50)
    private val FURO = cor(8, 8, 12)

    private val receitas: Map<String, (Pincel) -> Unit> = mapOf(
        "pistola" to { p ->
            p.escala = 1.1
            p.ancora(0.58, -0.22)
            p.cano(-0.05, 0.08, 0.045, 0.034, 0.034, ACO_CLARO)                                    // a ponta do cano, que sai da massa
            p.placa(listOf(0.04, -0.01, 0.04, -0.06, 0.3, -0.06, 0.34, -0.12, 0.66, -0.12, 0.7, -0.01), ACO_ESCURO) // o quadro
            p.placa(listOf(0.0, 0.0, 0.0, 0.13, 0.66, 0.15, 0.72, 0.12, 0.72, 0.0), ACO)           // o ferrolho
            p.cano(0.03, 0.66, 0.152, 0.01, 0.01, ACO_CLARO)
            p.placa(listOf(0.28, 0.04, 0.28, 0.11, 0.46, 0.11, 0.46, 0.04), cor(14, 14, 18))       // a janela de ejeção
            repeat(5) { p.linha(0.56 + it * 0.025, 0.01, 0.56 + it * 0.025, 0.12, 0.008, ACO_ESCURO) } // o serrilhado
            p.placa(listOf(0.02, 0.13, 0.02, 0.18, 0.07, 0.18, 0.09, 0.13), ACO_ESCURO)            // a massa de mira
            p.placa(listOf(0.64, 0.15, 0.64, 0.2, 0.72, 0.2, 0.72, 0.14), ACO_ESCURO)              // a alça
            p.guardaMato(0.33, -0.1, 0.52, -0.21)
            p.placa(listOf(0.5, -0.08, 0.72, -0.08, 0.78, -0.38, 0.56, -0.4), POLIMERO)            // a empunhadura
            p.disco(0.73, 0.08, 0.022, BRONZE)                                                     // o cão
            p.maoDireita(0.62, -0.23)
        },
        "escopeta" to { p ->
            p.escala = 1.0
            p.ancora(0.72, -0.45)
            p.cano(0.0, 0.5, -0.075, 0.056, 0.058, ACO_ESCURO)                                     // o cano de baixo
            p.cano(0.0, 0.5, 0.105, 0.056, 0.058, ACO_CLARO)                                       // o de cima: o par grosso é a cara da escopeta
            p.linha(0.0, 0.015, 0.5, 0.015, 0.03, FURO)                                            // a fresta escura entre os dois canos
            p.linha(0.0, 0.175, 0.5, 0.175, 0.014, BRONZE)                                         // a quilha de latão em cima
            repeat(2) { p.disco(0.0, -0.075 + it * 0.18, 0.058, ACO_CLARO); p.disco(0.0, -0.075 + it * 0.18, 0.04, FURO) } // as duas bocas redondas
            p.cano(0.4, 0.46, 0.015, 0.14, 0.14, ACO_CLARO)                                        // o aro que prende os canos
            p.disco(0.08, 0.2, 0.016, BRONZE)                                                      // a massa de mira
            p.madeira(listOf(0.1, -0.24, 0.1, -0.12, 0.44, -0.12, 0.46, -0.26))                    // o guarda-mão de madeira, grosso
            repeat(4) { p.linha(0.17 + it * 0.06, -0.23, 0.17 + it * 0.06, -0.13, 0.012, cor(60, 34, 16)) }
            p.placa(listOf(0.46, -0.12, 0.46, 0.16, 0.7, 0.17, 0.72, -0.12), ACO_CLARO)            // a caixa da culatra, de aço claro
            p.placa(listOf(0.52, 0.0, 0.52, 0.08, 0.64, 0.08, 0.64, 0.0), cor(14, 14, 18))         // a janela
            p.madeira(listOf(0.58, -0.12, 0.7, -0.12, 0.74, -0.4, 0.62, -0.42))                    // a empunhadura de madeira
            p.madeira(listOf(0.7, 0.17, 0.96, 0.14, 1.0, -0.3, 0.84, -0.34, 0.74, -0.2, 0.7, -0.1)) // a coronha, grossa, aparece abaixo da mão direita
            p.guardaMato(0.46, -0.12, 0.64, -0.23)
            p.maoApoio(0.3, -0.2)
            p.maoDireita(0.66, -0.26)
        },
        "metralha" to { p ->
            p.escala = 0.95
            p.ancora(0.82, -0.2)
            p.cano(0.0, 0.2, 0.03, 0.026, 0.028, ACO_ESCURO)                                        // o cano nu, longo
            p.cano(-0.03, 0.05, 0.03, 0.05, 0.05, ACO_CLARO)                                       // o quebra-chamas
            p.cano(0.16, 0.6, 0.03, 0.062, 0.066, ACO)                                             // a camisa do cano, com fendas
            repeat(7) { p.linha(0.2 + it * 0.054, 0.0, 0.2 + it * 0.054, 0.06, 0.012, FURO) }
            p.placa(listOf(0.58, -0.06, 0.58, 0.12, 0.92, 0.14, 0.94, -0.06), ACO_ESCURO)         // a caixa do mecanismo
            p.placa(listOf(0.6, 0.1, 0.6, 0.13, 0.9, 0.15, 0.9, 0.11), ACO_CLARO)                 // a tampa
            p.linha(0.64, 0.17, 0.86, 0.17, 0.016, ACO_CLARO)                                      // a alça de transporte
            p.linha(0.64, 0.13, 0.64, 0.17, 0.016, ACO_CLARO)
            p.linha(0.86, 0.13, 0.86, 0.17, 0.016, ACO_CLARO)
            p.disco(0.5, -0.24, 0.2, ACO_ESCURO)                                                   // o tambor de munição, o que a distingue
            p.disco(0.5, -0.24, 0.155, cor(62, 70, 86))
            repeat(8) { val a = it * Math.PI / 4; p.linha(0.5 + cos(a) * 0.04, -0.24 + sin(a) * 0.04, 0.5 + cos(a) * 0.15, -0.24 + sin(a) * 0.15, 0.016, ACO_ESCURO) }
            p.disco(0.5, -0.24, 0.045, BRONZE)
            p.disco(0.5, -0.24, 0.02, ACO_ESCURO)
            p.placa(listOf(0.8, -0.06, 0.94, -0.06, 0.98, -0.34, 0.84, -0.36), POLIMERO)          // a empunhadura
            p.placa(listOf(0.92, 0.0, 1.0, -0.02, 1.02, -0.12, 0.94, -0.12), POLIMERO)            // a coronha curta
            p.maoApoio(0.24, 0.0)
            p.maoDireita(0.88, -0.2)
        },
        "arpao" to { p ->
            p.escala = 0.88
            p.ancora(0.78, -0.2)
            p.farpa()                                                                              // a haste do arpão, com a ponta saindo do trilho
            p.cano(0.0, 0.86, 0.0, 0.034, 0.038, cor(70, 120, 126))                                // o trilho de latão azulado
            p.cano(0.0, 0.86, 0.06, 0.016, 0.018, cor(172, 190, 204))                              // a haste, deitada no trilho
            p.arco(0.22)                                                                           // o arco com a corda
            p.carretel(0.62, 0.17)                                                                 // o carretel de corda
            p.madeira(listOf(0.5, -0.04, 0.5, 0.05, 1.0, 0.08, 1.04, -0.04, 1.0, -0.12, 0.74, -0.1)) // o corpo de madeira
            p.placa(listOf(0.7, -0.08, 0.86, -0.08, 0.9, -0.34, 0.74, -0.36), POLIMERO)           // a empunhadura
            p.guardaMato(0.54, -0.1, 0.72, -0.22)
            p.maoApoio(0.42, -0.05)
            p.maoDireita(0.82, -0.2)
        },
        "morteiro" to { p ->
            p.escala = 0.8
            p.ancora(0.76, -0.34)
            p.granada()                                                                            // a granada saindo da boca
            p.cano(0.04, 0.8, 0.02, 0.21, 0.24, OLIVA)                                             // o tubo largo
            p.cano(0.0, 0.12, 0.02, 0.27, 0.27, cor(70, 80, 50))                                   // a boca em sino
            repeat(2) { p.placa(listOf(0.3 + it * 0.26, -0.24, 0.3 + it * 0.26, 0.28, 0.35 + it * 0.26, 0.28, 0.35 + it * 0.26, -0.24), ACO_ESCURO) } // as cintas
            repeat(4) { p.disco(0.2 + it * 0.17, 0.16, 0.014, ACO_CLARO) }                         // os rebites
            p.placa(listOf(0.7, -0.2, 0.7, 0.24, 0.9, 0.22, 0.92, -0.18), ACO)                    // a culatra
            p.placa(listOf(0.58, -0.23, 0.58, -0.32, 0.8, -0.32, 0.8, -0.23), ACO_ESCURO)         // a base
            p.placa(listOf(0.66, -0.32, 0.82, -0.32, 0.86, -0.54, 0.7, -0.56), POLIMERO)          // a empunhadura
            p.maoApoio(0.34, -0.23)
            p.maoDireita(0.76, -0.4)
        },
        "raio" to { p ->
            p.escala = 0.95
            p.ancora(0.76, -0.2)
            p.cano(0.0, 0.78, 0.0, 0.03, 0.036, cor(96, 62, 138))                                  // a haste
            repeat(5) { i ->                                                                       // as bobinas de cobre, em anéis, cada uma com o seu brilho
                val s = 0.14 + i * 0.1
                val r = 0.075 + i * 0.012
                p.elipse(s, 0.0, 0.05, r + 0.04, cor(90, 230, 255))                                // o halo que acende
                p.elipse(s, 0.0, 0.03, r, BRONZE)
                p.elipse(s - 0.006, 0.01, 0.014, r - 0.02, cor(238, 192, 112))
                if (i < 4) {                                                                       // o arco entre uma bobina e a próxima
                    val a = s + 0.02
                    val b = s + 0.08
                    repeat(2) { n ->                                                               // primeiro o halo ciano, depois o fio branco por cima
                        val l = if (n == 0) 0.06 else 0.03
                        val c = if (n == 0) cor(70, 200, 255) else cor(235, 252, 255)
                        p.linha(a, r, a + 0.03, r + 0.035, l, c)
                        p.linha(a + 0.03, r + 0.035, b - 0.02, r - 0.003, l, c)
                    }
                }
            }
            p.orbe(0.0, 0.0, 0.07)                                                                 // a esfera de carga na ponta
            p.placa(listOf(0.62, -0.1, 0.62, 0.14, 0.92, 0.12, 0.94, -0.1), cor(74, 56, 112))     // a carcaça
            p.placa(listOf(0.68, 0.0, 0.68, 0.07, 0.84, 0.07, 0.84, 0.0), cor(110, 232, 255))     // a janela da carga
            p.placa(listOf(0.7, -0.1, 0.9, -0.1, 0.94, -0.34, 0.76, -0.36), POLIMERO)             // a empunhadura
            p.guardaMato(0.52, -0.1, 0.7, -0.22)
            p.maoApoio(0.42, -0.06)
            p.maoDireita(0.82, -0.22)
        },
        "lanca-chamas" to { p ->
            p.escala = 0.84
            p.ancora(0.84, -0.22)
            p.placa(listOf(0.0, 0.0, -0.03, 0.09, 0.12, 0.05, 0.14, 0.0, 0.12, -0.05, -0.03, -0.09), ACO_ESCURO) // o bico aberto em funil
            p.piloto()
            p.cano(0.1, 0.8, 0.0, 0.05, 0.06, ACO)                                                 // o cano de vazão
            p.placa(listOf(0.3, -0.07, 0.3, 0.08, 0.36, 0.08, 0.36, -0.07), BRONZE)
            p.disco(0.5, -0.3, 0.22, cor(190, 60, 40))                                             // o tanque redondo, que se vê à frente
            p.disco(0.5, -0.3, 0.17, cor(214, 84, 58))
            p.placa(listOf(0.3, -0.26, 0.7, -0.26, 0.7, -0.35, 0.3, -0.35), cor(250, 214, 80))      // a faixa de aviso
            p.placa(listOf(0.46, -0.08, 0.46, -0.12, 0.54, -0.12, 0.54, -0.08), BRONZE)            // a válvula
            p.linha(0.5, -0.1, 0.4, 0.0, 0.018, POLIMERO)                                          // a mangueira
            p.placa(listOf(0.74, -0.07, 0.74, 0.1, 0.94, 0.1, 0.96, -0.07), ACO_ESCURO)
            p.placa(listOf(0.78, -0.07, 0.94, -0.07, 0.98, -0.36, 0.82, -0.38), POLIMERO)         // a empunhadura
            p.maoApoio(0.2, -0.04)
            p.maoDireita(0.88, -0.22)
        },
        "rifle" to { p ->
            p.escala = 0.98
            p.ancora(0.74, -0.18)
            p.cano(-0.05, 0.62, 0.03, 0.02, 0.026, ACO_ESCURO)                                     // o cano longo e fino
            p.cano(-0.07, 0.05, 0.03, 0.036, 0.036, ACO_CLARO)                                     // o freio de boca
            p.madeira(listOf(0.12, -0.05, 0.12, 0.01, 0.58, 0.02, 0.6, -0.08))                    // o guarda-mão
            p.placa(listOf(0.58, -0.07, 0.58, 0.1, 0.84, 0.1, 0.86, -0.07), ACO)                 // a caixa da culatra
            p.placa(listOf(0.3, 0.08, 0.3, 0.14, 0.36, 0.14, 0.36, 0.08), ACO_ESCURO)             // os suportes da luneta
            p.placa(listOf(0.6, 0.08, 0.6, 0.14, 0.66, 0.14, 0.66, 0.08), ACO_ESCURO)
            p.cano(0.22, 0.34, 0.2, 0.09, 0.075, cor(40, 44, 52))                                  // a luneta: sino da objetiva, tubo e ocular
            p.cano(0.34, 0.62, 0.2, 0.056, 0.056, cor(58, 64, 74))
            p.cano(0.62, 0.74, 0.2, 0.075, 0.09, cor(40, 44, 52))
            p.linha(0.45, 0.14, 0.45, 0.27, 0.02, ACO_CLARO)                                       // o anel de ajuste
            p.disco(0.5, 0.2, 0.028, ACO_CLARO)                                                    // a torre de ajuste
            p.linha(0.74, 0.05, 0.84, 0.14, 0.016, ACO_CLARO)                                      // a alavanca do ferrolho
            p.disco(0.85, 0.15, 0.024, ACO_CLARO)
            p.madeira(listOf(0.74, -0.05, 0.74, -0.34, 0.9, -0.36, 0.9, -0.05))                   // a empunhadura de madeira
            p.madeira(listOf(0.86, 0.06, 1.0, 0.03, 1.04, -0.16, 0.9, -0.1))                      // a coronha
            p.guardaMato(0.58, -0.07, 0.75, -0.2)
            p.maoApoio(0.4, -0.07)
            p.maoDireita(0.8, -0.2)
        },
    )

    /** A boca do cano de cada arma, em (s, h). */
    private val bocas = mapOf(
        "pistola" to (-0.05 to 0.045), "escopeta" to (-0.04 to 0.015), "metralha" to (-0.05 to 0.03), "arpao" to (-0.16 to 0.0),
        "morteiro" to (-0.16 to 0.02), "raio" to (-0.06 to 0.0), "lanca-chamas" to (-0.04 to 0.0), "rifle" to (-0.09 to 0.03),
    )

    // ---- o pincel

    private class Forma(val contem: (Double, Double) -> Boolean, val u0: Double, val v0: Double, val u1: Double, val v1: Double)

    /** (t, s, borda) -> cor: [t] vai de 0 (embaixo) a 1 (em cima) na caixa da forma, [s] de 0 (cano) a 1 (culatra); [borda] é 1 na borda de cima (luz) e -1 na de baixo (sombra). */
    private fun interface Tinta { fun cor(u: Double, v: Double, t: Double, s: Double, borda: Int): Int }

    private class Pincel(val carregada: Boolean) {
        /** A arma desenhou um projétil montado ([farpa], [granada]): então há uma arte [carregada] e outra sem ele. */
        var temProjetil = false
            private set

        val px = IntArray(HI * HI)
        private val cs = cos(GIRO)
        private val sn = sin(GIRO)
        /** Aumenta a arma toda em torno do pulso (a Pistola, pequena, ganha corpo). */
        var escala = 1.0
        /** O pulso, em (s, h): é o ponto da arma que fica em ([PIVO_X], [PIVO_Y]). */
        private var traseira = 0.8
        private var pulso = -0.2

        /** A perspectiva: o que está perto (a culatra e a mão) é mais largo que o cano. */
        private fun larg(v: Double) = 0.7 + 0.5 * v

        fun ancora(s: Double, h: Double) { traseira = s + 0.06; pulso = h - 0.14 }

        private fun paraTela(u: Double, v: Double): DoubleArray {
            val du = (u - 0.5) * larg(v) - pulso * larg(traseira)
            val dv = v - traseira
            return doubleArrayOf(PIVO_X + (du * cs - dv * sn) * escala, PIVO_Y + (du * sn + dv * cs) * escala)
        }

        fun desenhar(f: Forma, tinta: Tinta) {
            val cantos = listOf(f.u0 to f.v0, f.u1 to f.v0, f.u0 to f.v1, f.u1 to f.v1).map { paraTela(it.first, it.second) }
            val x0 = (cantos.minOf { it[0] } * HI).toInt().coerceIn(0, HI - 1)
            val x1 = (cantos.maxOf { it[0] } * HI).toInt().coerceIn(0, HI - 1)
            val y0 = (cantos.minOf { it[1] } * HI).toInt().coerceIn(0, HI - 1)
            val y1 = (cantos.maxOf { it[1] } * HI).toInt().coerceIn(0, HI - 1)
            val folga = 0.006
            val aTras = pulso * larg(traseira)
            for (y in y0..y1) for (x in x0..x1) {
                val dx = (x + 0.5) / HI - PIVO_X
                val dy = (y + 0.5) / HI - PIVO_Y
                val du = (dx * cs + dy * sn) / escala + aTras
                val v = (-dx * sn + dy * cs) / escala + traseira
                val u = 0.5 + du / larg(v)
                if (!f.contem(u, v)) continue
                val borda = if (!f.contem(u + folga, v)) 1 else if (!f.contem(u - folga, v)) -1 else 0
                val t = ((u - f.u0) / (f.u1 - f.u0)).coerceIn(0.0, 1.0)
                val s = ((v - f.v0) / (f.v1 - f.v0)).coerceIn(0.0, 1.0)
                val c = tinta.cor(u, v, t, s, borda)
                val n = ruido(x, y, 3)
                px[y * HI + x] = cor(((c shr 16) and 255) + n, ((c shr 8) and 255) + n, (c and 255) + n)
            }
        }

        // formas (em u, v: u = 0,5 + h; v = s)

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

        /** Pares (s, h) viram pares (u, v). */
        private fun sh(p: List<Double>) = p.chunked(2).flatMap { listOf(0.5 + it[1], it[0]) }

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

        // tintas (a luz vem de cima: t alto)

        private fun cilindro(base: Int, metal: Double = 0.75) = Tinta { _, _, t, _, b -> borda(cilindroCor(base, 1 - t, metal), b) }

        private fun plana(base: Int) = Tinta { _, _, t, _, b -> borda(mod(base, 0.78 + 0.4 * t), b) }

        private fun borda(c: Int, b: Int) = when (b) { 1 -> mod(c, 1.4); -1 -> mod(c, 0.55); else -> c }

        // peças, em (s, h)

        fun placa(pts: List<Double>, base: Int) = desenhar(poligono(sh(pts)), plana(base))

        /** Um cilindro deitado, de [s0] (meia-espessura [r0]) a [s1] ([r1]), com o eixo na altura [h]; o brilho corre ao longo dele. */
        fun cano(s0: Double, s1: Double, h: Double, r0: Double, r1: Double, base: Int) =
            desenhar(poligono(sh(listOf(s0, h - r0, s1, h - r1, s1, h + r1, s0, h + r0))), cilindro(base))

        fun madeira(pts: List<Double>) = desenhar(poligono(sh(pts)), Tinta { u, v, t, _, b ->
            val veio = sin(v * 70 + sin(u * 40) * 2.0) * 0.5 + 0.5
            borda(cilindroCor(mix(MADEIRA, cor(70, 38, 18), veio * 0.55), 0.8 - t * 0.6, 0.15), b)
        })

        fun elipse(s: Double, h: Double, rs: Double, rh: Double, base: Int, metal: Double = 0.75) = desenhar(elipseF(0.5 + h, s, rh, rs), cilindro(base, metal))

        fun disco(s: Double, h: Double, r: Double, base: Int) = desenhar(elipseF(0.5 + h, s, r, r), Tinta { _, _, t, q, b ->
            borda(mod(base, 1.25 - 0.55 * hypot(t - 0.62, q - 0.38) * 2), b)
        })

        /** Uma cápsula (dedo, cabo, manga) de eixo qualquer, sombreada como cilindro ao longo do eixo. */
        fun dedo(s0: Double, h0: Double, s1: Double, h1: Double, l: Double, base: Int) {
            val u0 = 0.5 + h0; val u1 = 0.5 + h1
            val dx = u1 - u0; val dy = s1 - s0
            val comp = hypot(dx, dy)
            desenhar(capsula(u0, s0, u1, s1, l), Tinta { u, v, _, _, b -> borda(cilindroCor(base, (((u - u0) * dy - (v - s0) * dx) / comp / (l / 2) + 1) / 2, 0.3), b) })
        }

        fun linha(s0: Double, h0: Double, s1: Double, h1: Double, l: Double, base: Int) = desenhar(capsula(0.5 + h0, s0, 0.5 + h1, s1, l), Tinta { _, _, t, _, b -> borda(mod(base, 0.8 + 0.4 * t), b) })

        // mãos: luva de couro, dedos que afinam, cada um com o seu contorno (é o que os separa e os faz ler como dedos)

        private val luva = cor(210, 154, 108)
        private val couro = cor(96, 56, 34)
        private val manga = cor(46, 68, 96)

        /** Uma cápsula que afina de [l0] a [l1] de largura, do ponto (u0, v0) ao (u1, v1). */
        private fun afilada(u0: Double, v0: Double, u1: Double, v1: Double, l0: Double, l1: Double): Forma {
            val dx = u1 - u0; val dy = v1 - v0
            val q = dx * dx + dy * dy
            val m = max(l0, l1) / 2
            return Forma(
                { u, v ->
                    val k = (((u - u0) * dx + (v - v0) * dy) / q).coerceIn(0.0, 1.0)
                    hypot(u - (u0 + k * dx), v - (v0 + k * dy)) <= (l0 + (l1 - l0) * k) / 2
                },
                min(u0, u1) - m, min(v0, v1) - m, max(u0, u1) + m, max(v0, v1) + m,
            )
        }

        /** Um dedo (ou o polegar) de luva, da raiz ([s0], [h0]) à ponta ([s1], [h1]): contorno escuro, couro fosco sombreado pelo través e a ponta mais clara. */
        private fun dedoDeLuva(s0: Double, h0: Double, s1: Double, h1: Double, l0: Double, l1: Double) {
            val u0 = 0.5 + h0; val u1 = 0.5 + h1
            val dx = u1 - u0; val dy = s1 - s0
            val comp = hypot(dx, dy)
            desenhar(afilada(u0, s0, u1, s1, l0 + 0.018, l1 + 0.018), Tinta { _, _, _, _, _ -> couro })
            desenhar(afilada(u0, s0, u1, s1, l0, l1), Tinta { u, v, _, _, _ ->
                val k = (((u - u0) * dx + (v - s0) * dy) / (comp * comp)).coerceIn(0.0, 1.0)
                val lado = (((u - u0) * dy - (v - s0) * dx) / comp / ((l0 + (l1 - l0) * k) / 2)).coerceIn(-1.0, 1.0)
                mod(luva, 1.08 - 0.34 * (lado + 1) / 2 + 0.16 * k)
            })
        }

        /** A manga: uma cápsula longa e sombreada que sai do pulso, com a faixa do punho e duas dobras. */
        private fun antebraco(s: Double, h: Double, ds: Double, dh: Double, l: Double) {
            dedo(s, h, s + ds, h + dh, l, manga)
            val n = hypot(ds, dh)
            for (k in 1..2) {
                val a = 0.25 + k * 0.25
                val cx = s + ds * a; val cy = h + dh * a
                linha(cx - dh / n * l * 0.4, cy + ds / n * l * 0.4, cx + dh / n * l * 0.4, cy - ds / n * l * 0.4, 0.012, mod(manga, 0.45))
            }
            dedo(s - 0.01, h + 0.0, s + 0.04, h - 0.015, l * 1.04, couro) // o punho da luva
        }

        /**
         * A mão da empunhadura, vista da esquerda, centrada no cabo em ([s], [h]): o dorso e o punho atrás, quatro dedos que dão a volta
         * no cabo (do mais comprido, o médio, ao mínimo), o indicador esticado até o gatilho, o polegar por cima, e a manga.
         */
        fun maoDireita(s: Double, h: Double) {
            antebraco(s + 0.1, h - 0.08, 0.85, -0.3, 0.27)
            desenhar(elipseF(0.5 + h, s + 0.1, 0.155, 0.095), Tinta { _, _, t, _, _ -> mod(luva, 0.7 + 0.35 * t) })   // o dorso da mão
            dedoDeLuva(s + 0.08, h + 0.1, s - 0.25, h + 0.105, 0.074, 0.058)                           // o indicador, no gatilho
            dedoDeLuva(s + 0.07, h + 0.025, s - 0.11, h + 0.03, 0.08, 0.068)                           // o médio
            dedoDeLuva(s + 0.07, h - 0.05, s - 0.1, h - 0.052, 0.078, 0.066)                           // o anular
            dedoDeLuva(s + 0.07, h - 0.12, s - 0.065, h - 0.122, 0.07, 0.058)                          // o mínimo, menor
            dedoDeLuva(s + 0.15, h + 0.19, s - 0.12, h + 0.215, 0.088, 0.066)                          // o polegar, por cima
            disco(s - 0.105, h + 0.217, 0.017, cor(250, 216, 184))                                      // a unha
            repeat(4) { disco(s + 0.045, h + 0.025 - it * 0.073, 0.014, mod(luva, 1.3)) }               // os nós dos dedos
        }

        /** A mão de apoio sob o cano ou o guarda-mão (a parte de baixo em ([s], [h])): o dorso, quatro dedos que sobem e abraçam, o polegar à frente, e a manga que desce. */
        fun maoApoio(s: Double, h: Double) {
            antebraco(s + 0.05, h - 0.1, 0.12, -0.85, 0.24)
            desenhar(elipseF(0.5 + h - 0.05, s + 0.02, 0.095, 0.155), Tinta { _, _, t, _, _ -> mod(luva, 0.7 + 0.35 * t) })
            for (i in 0 until 4) dedoDeLuva(s - 0.09 + i * 0.068, h - 0.1, s - 0.108 + i * 0.068, h + 0.05 - (if (i == 3) 0.03 else 0.0), 0.07 - i * 0.003, 0.056 - i * 0.003)
            dedoDeLuva(s + 0.13, h - 0.03, s - 0.15, h + 0.01, 0.07, 0.054)                                // o polegar, à frente
            disco(s - 0.135, h + 0.012, 0.015, cor(250, 216, 184))
        }

        /** O guarda-mato, um aro com espessura sob a caixa: do alto à frente ([s0], [h0]) ao alto atrás ([s1], [h0]), descendo até [h1]; com o gatilho dentro. */
        fun guardaMato(s0: Double, h0: Double, s1: Double, h1: Double) {
            linha(s0, h0, s0 + 0.04, h1, 0.03, ACO_ESCURO)
            linha(s0 + 0.04, h1, s1 - 0.03, h1, 0.03, ACO_ESCURO)
            linha(s1 - 0.03, h1, s1, h0, 0.03, ACO_ESCURO)
            linha(s0 + 0.13, h0, s0 + 0.11, h0 - 0.07, 0.016, ACO_CLARO)                           // o gatilho
        }

        // peças de uma arma só

        fun farpa() {
            temProjetil = true
            if (!carregada) return
            val ferro = cor(172, 190, 204)
            placa(listOf(-0.17, 0.06, -0.05, 0.12, -0.07, 0.06, -0.01, 0.06, -0.01, 0.02, -0.07, 0.02, -0.05, 0.0), ferro)   // a ponta, com farpas
            cano(-0.07, 0.04, 0.06, 0.012, 0.016, mod(ferro, 0.85))
            repeat(3) { linha(0.0 + it * 0.04, 0.045, 0.03 + it * 0.04, 0.08, 0.012, cor(226, 200, 150)) }                    // a corda enrolada
        }

        fun arco(s: Double) {
            val verniz = cor(120, 78, 44)
            linha(s, 0.0, s - 0.1, 0.22, 0.036, verniz)
            linha(s - 0.1, 0.22, s - 0.16, 0.34, 0.028, verniz)
            linha(s, 0.0, s - 0.1, -0.22, 0.036, verniz)
            linha(s - 0.1, -0.22, s - 0.16, -0.34, 0.028, verniz)
            linha(s - 0.16, 0.34, s + 0.12, 0.05, 0.007, cor(236, 226, 196))
            linha(s - 0.16, -0.34, s + 0.12, 0.05, 0.007, cor(236, 226, 196))
            placa(listOf(s - 0.03, -0.06, s - 0.03, 0.06, s + 0.04, 0.06, s + 0.04, -0.06), BRONZE)
        }

        fun carretel(s: Double, h: Double) {
            disco(s, h, 0.1, cor(170, 120, 56))
            disco(s, h, 0.065, cor(226, 200, 150))
            disco(s, h, 0.025, mod(BRONZE, 0.5))
            repeat(4) { val a = it * Math.PI / 2 + 0.4; linha(s + cos(a) * 0.025, h + sin(a) * 0.025, s + cos(a) * 0.095, h + sin(a) * 0.095, 0.012, mod(BRONZE, 0.7)) }
        }

        fun granada() {
            temProjetil = true
            if (!carregada) return
            cano(-0.22, 0.04, 0.02, 0.07, 0.09, cor(60, 66, 44))                                                                // a granada saindo da boca
            elipse(-0.24, 0.02, 0.04, 0.07, cor(150, 72, 50))
            placa(listOf(-0.12, -0.08, -0.12, 0.12, -0.09, 0.12, -0.09, -0.08), BRONZE)
        }

        fun orbe(s: Double, h: Double, r: Double) {
            disco(s - 0.02, h, r * 1.7, cor(70, 200, 240))
            desenhar(elipseF(0.5 + h, s - 0.02, r * 1.4, r * 1.4), Tinta { _, _, t, q, _ -> mix(cor(220, 255, 255), cor(60, 170, 235), hypot(t - 0.5, q - 0.5) * 2) })
            desenhar(elipseF(0.5 + h, s - 0.02, r, r), Tinta { _, _, t, q, _ -> mix(cor(255, 255, 255), cor(150, 240, 255), hypot(t - 0.55, q - 0.45) * 1.8) })
        }

        fun piloto() {
            elipse(-0.08, 0.0, 0.06, 0.04, cor(255, 120, 30))                                                                   // a chama piloto: uma gota de fogo à frente do bico
            elipse(-0.075, 0.0, 0.04, 0.026, cor(255, 190, 60))
            desenhar(elipseF(0.5, -0.07, 0.016, 0.034), Tinta { _, _, _, q, _ -> mix(cor(255, 250, 215), cor(255, 200, 80), q) })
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

        /** Onde fica a boca do cano na imagem final, de ([s], [h]) da arma. */
        fun ponto(s: Double, h: Double) = paraTela(0.5 + h, s).let { it[0].toFloat() to it[1].toFloat() }
    }

    // ---- cores

    private fun mod(c: Int, k: Double) = cor((((c shr 16) and 255) * k).toInt(), (((c shr 8) and 255) * k).toInt(), ((c and 255) * k).toInt())

    private fun mix(a: Int, b: Int, t: Double) = cor(
        (((a shr 16) and 255) * (1 - t) + ((b shr 16) and 255) * t).toInt(),
        (((a shr 8) and 255) * (1 - t) + ((b shr 8) and 255) * t).toInt(),
        ((a and 255) * (1 - t) + (b and 255) * t).toInt(),
    )

    /** Metal de um cilindro: [t] 0..1 de um lado ao outro, luz vinda do lado 0, brilho estreito e as bordas escuras. */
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
        "chama" to List(4) { k -> bolha(k, 15 + k * 4, { t -> mix(QUENTE(t), cor(150, 50, 24), k / 4.0) }, 0.3 + 0.06 * k, 3) },
        "brasa" to List(3) { k -> bolha(k, 8 + k * 2, { t -> mix(QUENTE(t), cor(150, 50, 24), k / 3.0) }, 0.2, 3, vazada = true) },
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
