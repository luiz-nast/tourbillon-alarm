package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.Pintura.L
import com.implacavel.alarme.jogo.Pintura.cor
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * As cores de um bicho: [pele] (o corpo), [ventre] (a parte clara), [detalhe] (garra, chifre, casco) e [olho]. Uma pele de tema é
 * uma [Paleta] nova passada ao mesmo desenho: o gancho para os chefes (e qualquer bicho) trocarem de cor por mapa. O [brilho] é a cor
 * em que o corpo do chefe acende antes da rajada.
 */
class Paleta(val pele: Int, val ventre: Int, val detalhe: Int, val olho: Int, val brilho: Int = 0xFF4F8A)

/**
 * O que o bicho faz neste quadro. [passo] 0..1 é a volta do ciclo de andar; [aviso] 0..1 é quanto ele se arma (garras
 * erguidas, boca aberta, corpo aceso); [golpe] 1 é o instante do golpe.
 */
class Pose(val passo: Double = 0.0, val aviso: Double = 0.0, val golpe: Double = 0.0)

/** Um quadro pronto, com as variantes que a tela usa sem recalcular: o piscar branco da dor e a aura do elite (dois tamanhos que pulsam). */
class Quadro(val normal: Sprite) {
    val dor: Sprite by lazy { variante(SpritesDeBichos.branco(normal.pixels)) }
    val aura: List<Sprite> by lazy { List(2) { variante(SpritesDeBichos.comAura(normal.pixels, it)) } }

    /** Gera a dor e a aura agora, fora do quadro de desenho. */
    fun preparar() { dor; aura }

    private fun variante(pixels: IntArray) = Sprite(pixels, normal.larg, normal.alt)
}

/**
 * Todos os quadros de um tipo, gerados na primeira vez que o tipo aparece: 4 de andar, 2 de aviso (alternam, para pulsar), 1 de
 * golpe e 3 de morte. [larg] e [alt] são o tamanho em células; [desenho] pinta uma [Pose]; [morte] pinta o quadro de morte
 * de índice 0..2 (sem ele, o bicho tomba e escurece).
 */
class Quadros(private val larg: Double, private val alt: Double, private val desenho: (Pincel, Pose) -> Unit, private val morte: ((Int) -> Pincel)? = null) {
    private fun quadro(pose: Pose) = Quadro(Pincel().also { desenho(it, pose) }.sprite(larg, alt))

    val andar: List<Quadro> by lazy { List(4) { quadro(Pose(passo = it / 4.0)) } }
    val aviso: List<Quadro> by lazy { listOf(0.7, 1.0).map { quadro(Pose(aviso = it)) } }
    val golpe: Quadro by lazy { quadro(Pose(golpe = 1.0)) }
    /** Gera os quadros, com dor e aura, agora (a [Partida] chama ao nascer), para não engasgar quando o tipo aparece no meio da luta. */
    fun preparar() {
        (andar + aviso + golpe).forEach { it.preparar() }
        mortos
    }

    val mortos: List<Quadro> by lazy {
        List(3) { etapa ->
            morte?.let { Quadro(it(etapa).sprite(larg, alt)) }
                ?: Quadro(Sprite(SpritesDeBichos.tombar(golpe.normal.pixels, ETAPAS_DA_QUEDA[etapa]), larg, alt))
        }
    }

    private companion object {
        /** Graus, achatamento e escurecimento de cada quadro da queda. */
        val ETAPAS_DA_QUEDA = listOf(doubleArrayOf(28.0, 1.0, 1.0), doubleArrayOf(62.0, 0.8, 0.85), doubleArrayOf(90.0, 0.55, 0.65))
    }
}

/** Os sprites dos bichos, por id do [TipoDeBicho]: o desenho vive em [DesenhosDeBichos]; aqui moram a lista, a pele e os efeitos (dor, aura, queda). */
object SpritesDeBichos {
    /** Nada para desenhar: o Espreita escondido na moita. */
    val VAZIO = Sprite(IntArray(L * L), 0.1, 0.1)

    private val PELE_DO_CHEFE = Paleta(0x2C9C96, 0xBFE8D8, 0xF0E4B8, 0xFF5AA0)

    /** Uma linha por tipo; uma pele de tema é uma linha nova com o mesmo desenho e outra [Paleta] (`"chefe-lava" to Quadros(1.9, 2.1, DesenhosDeBichos.chefe(...))`). */
    val todas: Map<String, Quadros> = mapOf(
        "rastejo" to Quadros(0.9, 0.85, DesenhosDeBichos.rastejo(Paleta(0xDB7A24, 0xF2D49A, 0xEFE3C4, 0xFFC21E))),
        "ligeiro" to Quadros(0.8, 0.8, DesenhosDeBichos.ligeiro(Paleta(0xB8D62E, 0xEEF5A6, 0xF4F0D0, 0xFF3A2A))),
        "cuspidor" to Quadros(0.95, 1.0, DesenhosDeBichos.cuspidor(Paleta(0x7C3FB0, 0xB4DC3C, 0xD8A0E8, 0xF4F078))),
        "casco" to Quadros(1.3, 1.0, DesenhosDeBichos.casco(Paleta(0x6C86A8, 0xF0702A, 0x3C4458, 0xFF4030))),
        "bolha" to Quadros(0.85, 0.85, DesenhosDeBichos.bolha(Paleta(0xE8405A, 0xFFB0A0, 0x52202E, 0x201018)), DesenhosDeBichos.estouroDaBolha()),
        "espreita" to Quadros(0.8, 1.05, DesenhosDeBichos.espreita(Paleta(0x5E6E80, 0xA8B4C0, 0xE8E4C0, 0xD8FF40))),
        "chefe" to Quadros(1.9, 2.1, DesenhosDeBichos.chefe(PELE_DO_CHEFE)),
    ) + PelesDaFloresta.quadros + PelesDeFornalha.todas + PelesDaCidade.todas + SpritesDeGeleira.peles + SpritesDeDeserto.peles

    /** Os projéteis dos bichos (o `sprite` do `Projetil`): a bola do Cuspidor e a rajada do Chefe. Entram em `SpritesDeObjetos.todas`. */
    val projeteis: Map<String, Sprite> = mapOf(
        "cuspe" to DesenhosDeBichos.bolaDeLuz(0x9CE82C, 0xE8FF8C),
        "rajada" to DesenhosDeBichos.bolaDeLuz(0xE8305A, 0xFFC8D0),
    ) + PelesDeFornalha.projeteis

    /** O quadro todo em branco (com um fiapo da cor), para o piscar de quando leva dano. */
    fun branco(pixels: IntArray) = IntArray(pixels.size) {
        val c = pixels[it]
        if (c ushr 24 == 0) 0 else cor(((c shr 16) and 255) / 5 + 204, ((c shr 8) and 255) / 5 + 204, (c and 255) / 5 + 204)
    }

    /**
     * A aura do elite: um halo dourado em volta da silhueta, cheio perto e pontilhado longe (o render não mistura transparência).
     * [pulso] 0 ou 1 muda o alcance do pontilhado, e a tela alterna os dois.
     */
    fun comAura(pixels: IntArray, pulso: Int): IntArray {
        val alcance = 4.2 + pulso * 1.6
        return IntArray(pixels.size) { i ->
            if (pixels[i] ushr 24 != 0) return@IntArray pixels[i]
            val x = i % L
            val y = i / L
            // Os deslocamentos já vêm do mais perto ao mais longe: o primeiro que cai no corpo é a distância.
            var perto = Double.MAX_VALUE
            for (k in DX.indices) {
                if (DIST[k] > alcance) break
                val xx = x + DX[k]
                val yy = y + DY[k]
                if (xx in 0 until L && yy in 0 until L && pixels[yy * L + xx] ushr 24 != 0) { perto = DIST[k]; break }
            }
            when {
                perto <= 2.0 -> cor(255, 222, 110)
                perto <= alcance && (x + y + pulso) and 1 == 0 -> cor(255, 170, 50)
                else -> 0
            }
        }
    }

    /** Os deslocamentos de até o maior alcance da aura, do mais perto ao mais longe. */
    private val DESLOCAMENTOS = (-6..6).flatMap { dy -> (-6..6).map { dx -> dx to dy } }.sortedBy { (dx, dy) -> hypot(dx.toDouble(), dy.toDouble()) }
    private val DX = IntArray(DESLOCAMENTOS.size) { DESLOCAMENTOS[it].first }
    private val DY = IntArray(DESLOCAMENTOS.size) { DESLOCAMENTOS[it].second }
    private val DIST = DoubleArray(DESLOCAMENTOS.size) { hypot(DX[it].toDouble(), DY[it].toDouble()) }

    /** O quadro tombado: gira [etapa][0] graus em volta do meio do corpo, achata no chão ([1]) e escurece ([2]). */
    fun tombar(pixels: IntArray, etapa: DoubleArray): IntArray {
        val a = Math.toRadians(etapa[0])
        val c = cos(a)
        val s = sin(a)
        return IntArray(pixels.size) { i ->
            val dx = i % L + 0.5 - 32
            val dy = (i / L + 0.5 - 60) / etapa[1] + 60 - 40
            val sx = (dx * c + dy * s + 32).toInt()
            val sy = (-dx * s + dy * c + 40).toInt()
            val p = if (sx in 0 until L && sy in 0 until L) pixels[sy * L + sx] else 0
            if (p ushr 24 == 0) 0 else cor((((p shr 16) and 255) * etapa[2]).toInt(), (((p shr 8) and 255) * etapa[2]).toInt(), ((p and 255) * etapa[2]).toInt())
        }
    }

    /** Mistura as cores [a] e [b] (RGB) em [t] de 0 a 1. */
    fun mistura(a: Int, b: Int, t: Double): Int {
        fun canal(s: Int) = (((a shr s) and 255) + (((b shr s) and 255) - ((a shr s) and 255)) * t.coerceIn(0.0, 1.0)).toInt()
        return (canal(16) shl 16) or (canal(8) shl 8) or canal(0)
    }
}
