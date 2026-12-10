package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.Pintura.cor
import com.implacavel.alarme.jogo.Pintura.mancha
import com.implacavel.alarme.jogo.Pintura.ruido
import com.implacavel.alarme.jogo.Pintura.suave
import com.implacavel.alarme.jogo.Pintura.textura
import com.implacavel.alarme.jogo.Pintura.tom
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Paredes, pisos e céu do Deserto (paleta: areia, ocre, terracota, turquesa, osso). Entram em [Paredes] e [Pisos] pelo nome.
 * Tudo ladrilha em 128: as ondas são senos de período inteiro e o ruído grosso é o [suave].
 */
object TexturasDeDeserto {
    private const val VOLTA = 2 * PI / 128

    // ---- pisos

    private fun areia(x: Int, y: Int): Int {
        val onda = sin(VOLTA * (3 * x + y) + suave(x, y, 64, 40, 1) * 0.05) * 5
        val n = suave(x, y, 32, 12, 2) + suave(x, y, 8, 5, 3) + ruido(x, y, 5)
        val seixo = if (mancha(x, y, 32, 9) > 225) -26 else 0
        return tom(cor(224, 184, 122), (onda + n + seixo).toInt())
    }

    private fun areiaClara(x: Int, y: Int): Int {
        val onda = sin(VOLTA * (2 * x - 2 * y) + suave(x, y, 64, 50, 4) * 0.06) * 8
        return tom(cor(240, 212, 156), (onda + suave(x, y, 32, 14, 5) + suave(x, y, 8, 6, 41) + ruido(x, y, 7)).toInt())
    }

    private fun cascalho(x: Int, y: Int): Int {
        val pedra = mancha(x, y, 8, 6)
        val grande = mancha(x, y, 16, 7)
        val base = cor(190, 150, 104)
        return when {
            grande > 70 -> tom(cor(158, 128, 96), grande / 9 + ruido(x, y, 4))
            pedra > 80 -> tom(cor(214, 186, 140), pedra / 14 - 6)
            else -> tom(base, suave(x, y, 16, 10, 8) + ruido(x, y, 8))
        }
    }

    /** O chão batido da rota: terra escura e dura, com as marcas fundas de roda e uns seixos. */
    private fun estrada(x: Int, y: Int): Int {
        val roda = if (abs(x % 128 - 32) < 3 || abs(x % 128 - 96) < 3) -10 else 0
        val seixo = mancha(x, y, 16, 3)
        val c = tom(cor(178, 138, 94), suave(x, y, 32, 12, 6) + suave(x, y, 8, 6, 7) + ruido(x, y, 6) + roda)
        return if (seixo > 150) tom(cor(206, 180, 140), seixo / 12 - 10) else c
    }

    /** Areia movediça: úmida, escura, com anéis em volta de bolhas; a [borda] ganha salpicos de crosta clara. */
    private fun movedica(x: Int, y: Int, borda: Boolean): Int {
        val f = cos(VOLTA * 2 * x) + cos(VOLTA * 2 * y)
        val anel = abs(f - 0.5) < 0.16
        val bolha = mancha(x, y, 16, 11) > 215
        val escuro = cor(110, 74, 40)
        val c = when {
            bolha -> cor(206, 160, 96)
            anel -> cor(84, 54, 30)
            else -> tom(escuro, (f * 8).toInt() + suave(x, y, 16, 10, 9) + ruido(x, y, 5))
        }
        val crosta = borda && mancha(x, y, 8, 12) > 120 // só salpicos, sem moldura no limite do ladrilho: a borda da poça é contínua
        return if (crosta) tom(cor(232, 190, 110), ruido(x, y, 14)) else c
    }

    /** [fundura]: 0 rasa, 1 média (o degrau do meio, para a água não acabar num corte reto), 2 funda. */
    private fun agua(x: Int, y: Int, fundura: Int): Int {
        val rasa = fundura == 0
        val onda = sin(VOLTA * (2 * x + 3 * y) + suave(x, y, 32, 60, 13) * 0.05)
        val brilho = onda > 0.86 || (mancha(x, y, 16, 14) > 235)
        val fundo = when (fundura) { 0 -> cor(104, 204, 196); 1 -> cor(62, 170, 182); else -> cor(22, 138, 164) }
        val areia = if (rasa && ruido(x / 4, y / 4, 100, 15) > 40) tom(cor(226, 196, 140), ruido(x, y, 6)) else 0
        return if (areia != 0) areia else if (brilho) tom(cor(206, 248, 244), ruido(x, y, 8)) else tom(fundo, (onda * 14).toInt() + suave(x, y, 16, 12, 14) + ruido(x, y, 5))
    }

    private fun tufo(x: Int, y: Int): Int {
        val n = suave(x, y, 32, 18, 1) + suave(x, y, 8, 10, 2) + ruido(x, y, 9)
        return cor(70 + n / 2, 138 + n, 50 + n / 2)
    }

    /** A grama que se desfaz na areia: tufos do verde da grama do oásis sobre a [areiaClara], mais tufos quanto menor o [limiar]. */
    private fun gramaRala(x: Int, y: Int, limiar: Int): Int =
        if (suave(x, y, 16, 60, 61) + ruido(x, y, 40, 62) > limiar) tufo(x, y) else areiaClara(x, y)

    /** Pó de osso, pálido, com lascas claras e cinza escura. */
    private fun terraDeOssos(x: Int, y: Int): Int {
        val lasca = mancha(x, y, 16, 17) > 190 || (ruido(x / 2, y / 8, 100, 18) > 82)
        val n = suave(x, y, 32, 16, 19) + suave(x, y, 8, 8, 20) + ruido(x, y, 8)
        return if (lasca) tom(cor(244, 238, 218), ruido(x, y, 8)) else tom(cor(204, 190, 160), n)
    }

    /** Esteira de palha trançada, com uma faixa tingida de vermelho. */
    private fun esteira(x: Int, y: Int): Int {
        val horizontal = (x / 8 + y / 8) % 2 == 0
        val fio = if (horizontal) y % 8 else x % 8
        val faixa = y % 64 in 28..35 || x % 64 in 28..35
        val base = if (faixa) cor(176, 56, 44) else cor(204, 164, 86)
        return tom(base, (if (fio == 0) -26 else if (fio == 7) 10 else 0) + ruido(x, y, 7) + (if (horizontal) 4 else -4))
    }

    /** O forro da tenda visto de baixo: lona suja com as costuras. */
    private fun lona(x: Int, y: Int): Int {
        val costura = x % 32 < 2 || y % 64 < 2
        return tom(if (costura) cor(150, 112, 74) else cor(226, 198, 148), suave(x, y, 32, 12, 21) + ruido(x, y, 5))
    }

    // ---- paredes

    /** Camadas de rocha em quatro tons, com as fronteiras onduladas, um friso claro no alto de cada camada, sulcos de chuva e rachas. */
    private fun rocha(x: Int, y: Int, camadas: IntArray, sal: Int): Int {
        val d = suave(x, y, 32, 22, sal) + suave(x, y, 8, 5, sal + 1)
        val ys = Math.floorMod(y + d, 128)
        val tom0 = camadas[ys / 16 % camadas.size]
        val friso = if (ys % 16 < 2) 16 else if (ys % 16 > 13) -18 else 0
        val sulco = if (ruido(x / 2, 3, 100, sal + 2) > 60 && y % 128 > 30) -16 else 0
        val racha = if (ruido(x, y / 16, 100, sal + 3) > 94 && x % 3 == 0) -44 else 0
        return tom(tom0, friso + sulco + racha + ruido(x, y, 7) + suave(x, y, 16, 8, sal + 4))
    }

    private val ARENITO = intArrayOf(cor(214, 172, 112), cor(196, 140, 84), cor(228, 194, 138), cor(176, 106, 62))
    private val ESCURO = intArrayOf(cor(150, 84, 58), cor(176, 104, 70), cor(126, 66, 50), cor(160, 92, 62))

    /** Reboco de barro feito a mão: manchas, o tijolo cru onde caiu o reboco, e as rachas. */
    private fun adobe(x: Int, y: Int): Int {
        val fila = y / 16
        val xd = (x + fila % 2 * 16) % 32
        val tijolo = (y % 16 < 2 || xd < 2) && suave(x, y, 16, 100, 22) > 24
        val reboco = tom(cor(216, 178, 130), suave(x, y, 32, 16, 23) + suave(x, y, 8, 6, 24) + ruido(x, y, 6))
        val racha = ruido(x, y / 16, 100, 25) > 92 && x % 2 == 0
        return when {
            racha -> cor(120, 82, 54)
            tijolo -> tom(cor(182, 128, 84), ruido(fila, (x + fila % 2 * 16) / 32, 12, 26) + ruido(x, y, 6))
            else -> reboco
        }
    }

    /** O alto da casa de adobe visto de fora (o `telhado=`): barro liso e a fileira de pontas de tronco. */
    private fun terraco(x: Int, y: Int): Int {
        val tronco = y in 40..62 && (x % 24 - 12).let { it * it } + (y - 51).let { it * it } < 60
        val anel = tronco && (x % 24 - 12).let { it * it } + (y - 51).let { it * it } < 24
        return when {
            anel -> cor(176, 124, 78)
            tronco -> cor(120, 82, 52)
            else -> tom(cor(204, 164, 114), suave(x, y, 32, 22, 27) + suave(x, y, 8, 9, 28) + ruido(x, y, 10))
        }
    }

    /** O fuste de uma coluna: estrias, capitel e base, com uma faixa turquesa. */
    private fun coluna(x: Int, y: Int): Int {
        val estria = cos(x * 2 * PI / 16)
        val capitel = y < 14 || y > 118
        val faixa = y in 24..29
        val c = when {
            faixa -> cor(40, 170, 164)
            capitel -> cor(232, 200, 142)
            else -> cor(220, 188, 132)
        }
        return tom(c, (estria * 14).toInt() - (if (y in 14..16 || y in 116..118) 24 else 0) + ruido(x, y, 6) + suave(x, y, 16, 8, 28))
    }

    /** Lona de tenda em listras verticais de duas cores, com o tecido, a costura e a barra de baixo mais suja. */
    private fun lonaDaTenda(x: Int, y: Int, a: Int, b: Int): Int {
        val listra = x / 16 % 2 == 0
        val costura = x % 16 == 0
        val barra = y > 112
        val trama = if ((x + y) % 4 == 0) -6 else 0
        return tom(if (listra) a else b, trama + ruido(x, y, 6) - (if (costura) 30 else 0) - (if (barra) 34 else 0) + suave(x, y, 32, 8, 29))
    }

    /** Osso grande: marfim liso, redondo (o meio claro e as bordas escuras de cada face), fibras compridas, uma junta a cada 64 linhas e raros poros. */
    private fun osso(x: Int, y: Int): Int {
        val redondo = (sin(PI * (x % 128 + 0.5) / 128) * 24).toInt() - 24
        val junta = if (y % 64 < 4) -24 else if (y % 64 > 58) 8 else 0
        val fibra = if (ruido(x / 3, 1, 100, 30) > 62) -9 else 0
        val poro = if (mancha(x, y, 32, 31) > 240) -28 else 0
        return tom(cor(244, 234, 208), redondo + junta + fibra + poro + suave(x, y, 32, 8, 33) + ruido(x, y, 3))
    }

    /** Chapa ondulada de posto velho: nervuras verticais, ferrugem escorrida e umas placas de tinta azul. */
    private fun chapa(x: Int, y: Int): Int {
        val nervura = sin(x * 2 * PI / 16)
        val ferrugem = suave(x, y, 32, 100, 34) + ruido(x / 4, y / 32, 40, 35)
        val placa = suave(x, y, 32, 100, 36) > 55 // a tinta azul fica em poucas placas grandes, não em manchas
        val c = when {
            placa -> cor(58, 118, 140)
            ferrugem > 38 -> cor(160, 78, 40)
            else -> cor(156, 150, 140)
        }
        return tom(c, (nervura * 34).toInt() + ruido(x, y, 6) - (if (y > 116) 20 else 0))
    }

    val paredes: Map<String, IntArray> = mapOf(
        "arenito" to textura { x, y -> rocha(x, y, ARENITO, 40) },
        "arenito-escuro" to textura { x, y -> rocha(x, y, ESCURO, 50) },
        "adobe" to textura(::adobe),
        "terraco" to textura(::terraco),
        "coluna" to textura(::coluna),
        "tenda-vermelha" to textura { x, y -> lonaDaTenda(x, y, cor(196, 54, 44), cor(238, 224, 190)) },
        "tenda-azul" to textura { x, y -> lonaDaTenda(x, y, cor(34, 112, 168), cor(238, 224, 190)) },
        "tenda-ocre" to textura { x, y -> lonaDaTenda(x, y, cor(214, 150, 40), cor(38, 160, 152)) },
        "osso" to textura(::osso),
        "chapa" to textura(::chapa),
    )

    val pisos: Map<String, IntArray> = mapOf(
        "duna" to textura(::areia),
        "areia-clara" to textura(::areiaClara),
        "cascalho" to textura(::cascalho),
        "estrada" to textura(::estrada),
        "areia-movedica" to textura { x, y -> movedica(x, y, borda = false) },
        "areia-movedica-borda" to textura { x, y -> movedica(x, y, borda = true) },
        "agua" to textura { x, y -> agua(x, y, 2) },
        "agua-media" to textura { x, y -> agua(x, y, 1) },
        "agua-rasa" to textura { x, y -> agua(x, y, 0) },
        "grama-rala" to textura { x, y -> gramaRala(x, y, 30) },
        "grama-meia" to textura { x, y -> gramaRala(x, y, -45) },
        "terra-de-ossos" to textura(::terraDeOssos),
        "esteira" to textura(::esteira),
        "lona" to textura(::lona),
    )

    // ---- céu

    private fun mistura(a: Int, b: Int, t: Double): Int {
        val k = t.coerceIn(0.0, 1.0)
        fun canal(s: Int) = (((a shr s) and 255) * (1 - k) + ((b shr s) and 255) * k).toInt()
        return cor(canal(16), canal(8), canal(0))
    }

    /** O topo da silhueta (linhas acima do horizonte) de uma cordilheira de dunas: senos de períodos inteiros, para o panorama dar a volta. */
    private fun duna(x: Int, base: Double, amp: Double, fase: Double) =
        base + amp * (sin(2 * PI * 3 * x / Tema.CEU_L + fase) * 0.55 + sin(2 * PI * 7 * x / Tema.CEU_L + fase * 2) * 0.3 + sin(2 * PI * 13 * x / Tema.CEU_L + fase * 3) * 0.15)

    private const val SOL_X = 90
    private const val SOL_Y = 78

    /**
     * O céu: do turquesa fundo ao creme do horizonte, o sol baixo com o seu halo, fiapos de cirros, e duas fiadas de dunas. O panorama
     * é esticado na tela (cerca de 5 vezes mais largo que alto): por isso o sol e a luz são elipses estreitas.
     */
    fun ceu(x: Int, y: Int): Int {
        val t = y / (Tema.CEU_A - 1.0)
        var c = mistura(mistura(cor(18, 132, 164), cor(110, 206, 204), t * 1.3), cor(246, 226, 176), (t - 0.62) / 0.38)
        val fio = sin((x * 0.045 + y * 0.12)) + sin(x * 0.11 - y * 0.05 + 2) * 0.6 + ruido(x / 3, y / 2, 30, 37) / 60.0
        if (t in 0.1..0.7 && fio > 1.15) c = mistura(c, cor(255, 255, 250), (fio - 1.15) * 0.8 * (1 - abs(t - 0.4) * 2.5).coerceAtLeast(0.0))
        val dx = (x - SOL_X + Tema.CEU_L / 2).mod(Tema.CEU_L) - Tema.CEU_L / 2
        val dsol = (dx * 7.6) * (dx * 7.6) + ((y - SOL_Y) * 1.4) * ((y - SOL_Y) * 1.4)
        if (dsol < 60 * 60) c = mistura(c, cor(255, 250, 214), if (dsol < 22 * 22) 1.0 else (1 - dsol / 3600.0) * 0.55)
        val horizonte = Tema.CEU_A - 1
        if (y > horizonte - duna(x, 9.0, 5.0, 1.0)) c = mistura(cor(232, 196, 142), c, 0.25)
        return if (y > horizonte - duna(x, 4.0, 3.5, 4.0)) tom(cor(206, 160, 100), ruido(x, y, 5, 38)) else c
    }

    /**
     * O marco visto de longe (a [Tema.silhuetaDoMarco]): a pirâmide quebrada com a torre do farol e a lanterna acesa, centrada na coluna
     * [Tema.COLUNA_DO_MARCO]; 0 onde é transparente. O Render a desloca para o rumo real do marco, e a lanterna fica em 54..66 de 128 (a 250..330 de 1080 da tela, abaixo da faixa do HUD) e o
     * corpo passa de 60, acima das paredes de perto; a silhueta tem sempre o tamanho cheio. Panorama esticado: os lados são quase retos.
     */
    fun marco(x: Int, y: Int): Int {
        val dx = x - Tema.COLUNA_DO_MARCO
        val altura = Tema.CEU_A - 1 - y
        val limite = (34 - abs(dx)).coerceAtLeast(0) * 62 / 34
        val corpo = altura in 0..minOf(limite, if (dx < -3) 62 else 46) // o topo partido: a metade da direita perdeu a ponta
        val torre = abs(dx - 7) <= 1 && altura in 40..56
        val lanterna = abs(dx - 7) <= 3 && altura in 54..66
        return when {
            lanterna -> cor(255, 252, 226)
            torre -> cor(228, 208, 160)
            corpo -> tom(if (dx < 0) cor(220, 168, 100) else cor(150, 96, 64), (if (altura % 7 == 0) -22 else 0) + ruido(x, y, 6, 39))
            else -> {
                val r = hypot((dx - 7).toDouble(), (altura - 60).toDouble()) // o halo: um degradê translúcido em volta da lanterna
                if (r < 28) cor(255, 236, 170, (1 - r / 28).let { it * it * 230 }.toInt().coerceAtLeast(1)) else 0
            }
        }
    }
}
