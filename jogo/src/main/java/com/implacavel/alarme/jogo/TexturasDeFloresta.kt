package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.Pintura.cor
import com.implacavel.alarme.jogo.Pintura.mancha
import com.implacavel.alarme.jogo.Pintura.ruido
import com.implacavel.alarme.jogo.Pintura.suave
import com.implacavel.alarme.jogo.Pintura.textura
import com.implacavel.alarme.jogo.Pintura.tom
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/**
 * Paredes, pisos e céu da Floresta (128 x 128, ladrilham). A paleta do tema, em poucas cores: folha escura e folha viva, musgo,
 * casca, névoa dourada, o vermelho do marco e o azul-esverdeado do que brilha. `paredes` e `pisos` entram nas listas comuns.
 */
object TexturasDeFloresta {
    // ---- paredes

    /** A mata fechada: tufos de folha em três escalas, escura no fundo e com a luz do sol salpicando por cima. */
    private fun mata(x: Int, y: Int): Int {
        val v = suave(x, y, 32, 40, 2) + suave(x, y, 16, 46, 4) + suave(x, y, 8, 34, 6) + ruido(x, y, 12)
        val tufo = mancha(x, y, 16, 5)
        val base = when {
            v < -42 -> cor(16, 40, 26)
            v < -6 -> cor(28, 70, 38)
            v < 32 -> cor(48, 108, 50)
            else -> cor(92, 152, 64)
        }
        val luz = if (tufo > 190) 26 else if (tufo in 1..40) -22 else 0
        val sol = mancha(x, y, 8, 9) > 232 && v > 0
        return if (sol) cor(214, 214, 104) else tom(base, luz + ruido(x, y, 6, 3))
    }

    /** Casca vermelha de árvore velha: sulcos verticais, musgo na sombra de baixo. */
    private fun casca(x: Int, y: Int): Int {
        val sulco = abs(Math.floorMod(x * 3 + suave(x, y, 32, 40, 1), 24) - 12)
        val n = ruido(x, y / 16, 14, 2) + ruido(x, y, 6)
        val base = tom(cor(126, 66, 48), n + sulco * 3 - 18)
        val musgo = suave(x, y, 16, 100, 5) > 38 && sulco > 6
        return if (musgo) tom(cor(70, 112, 58), n / 2) else base
    }

    /** Rocha da floresta: camadas de cinza, rachaduras e musgo nas bordas das camadas. */
    private fun rocha(x: Int, y: Int): Int {
        val h = y + suave(x, y, 64, 18, 3)
        val camada = Math.floorMod(Math.floorDiv(h, 32), 4)
        val n = ruido(camada, 3, 16, 5) + suave(x, y, 16, 10, 2) + ruido(x, y, 8)
        val fenda = abs(suave(x, y, 32, 100, 7)) < 2
        val borda = Math.floorMod(h, 32)
        val musgo = borda < 5 && suave(x, y, 16, 100, 8) > -20
        return when {
            fenda -> cor(46, 48, 50)
            musgo -> tom(cor(76, 118, 62), n / 2 + 4 - borda * 4)
            else -> tom(cor(122, 126, 122), n - (if (borda > 26) 18 else 0))
        }
    }

    /** Pedra talhada com musgo: blocos de 64 x 32 desencontrados, a franja verde crescendo da junta de baixo. */
    private fun pedraMusgo(x: Int, y: Int): Int {
        val fila = y / 32
        val xo = (x + if (fila % 2 == 0) 0 else 32) % 128
        val xd = xo % 64
        val yd = y % 32
        val peca = ruido(xo / 64 + fila * 2, fila, 18, 6)
        if (xd < 2 || yd < 2) return cor(44 + ruido(x, y, 4), 52 + ruido(x, y, 4), 46)
        val franja = yd > 22 && suave(x, y, 8, 100, 9) > 100 - (yd - 22) * 14
        val base = tom(cor(142, 146, 140), peca + suave(x, y, 16, 12, 4) + ruido(x, y, 7) + minOf(minOf(xd - 2, yd - 2), 3) * 3 - 8)
        return if (franja) tom(cor(66, 120, 60), ruido(x, y, 12)) else base
    }

    /** Palanque de troncos redondos, de 16 pontos de largura: a luz corre pelo cilindro, e uma corda amarra no alto e embaixo. */
    private fun palicada(x: Int, y: Int): Int {
        val xd = x % 16
        val tronco = x / 16
        val cilindro = 30 - abs(xd - 6) * 7
        val casca = ruido(x, y / 16, 14, 4 + tronco) + ruido(x, y, 6)
        val corda = y % 64 in 22..29 || y % 64 in 52..57
        return when {
            xd == 0 || xd == 15 -> cor(30, 20, 14)
            corda -> tom(cor(196, 170, 112), ruido(x, y, 10) + (if ((x + y) % 6 < 2) -26 else 0))
            else -> tom(cor(120, 82, 52), cilindro + casca)
        }
    }

    /** Tábuas em pé, curtidas pelo tempo, com vãos escuros, pregos e duas vigas. */
    private fun serraria(x: Int, y: Int): Int {
        val xd = x % 16
        val tabua = x / 16
        val viga = y % 64 < 8
        val veio = (sin((y + tabua * 29) * 0.11 + suave(x, y, 32, 40, tabua) * 0.2) * 7).toInt()
        val prego = viga && xd in 7..8 && y % 64 in 3..4
        return when {
            xd == 0 -> cor(30, 24, 20)
            prego -> cor(40, 38, 40)
            viga -> tom(cor(96, 70, 46), veio + ruido(x, y / 4, 8))
            else -> tom(cor(168, 146, 110), veio + ruido(tabua, 5, 16, 3) + ruido(x, y / 5, 8) - (if (xd > 13) 12 else 0))
        }
    }

    /** O interior das cabanas: tábuas deitadas cor de mel, de 16 pontos de altura. */
    private fun tabuaParede(x: Int, y: Int): Int {
        val yd = y % 16
        val tabua = y / 16
        val veio = (sin((x + tabua * 41) * 0.08 + suave(x, y, 32, 40, tabua) * 0.2) * 6).toInt()
        return if (yd == 0) cor(92, 58, 34) else tom(cor(190, 140, 84), veio + ruido(tabua, 3, 14, 2) + ruido(x / 6, y, 7) + (if (yd in 1..2) 10 else 0))
    }

    /** Telhado de tábuas: fileiras de 16 com o pé arredondado, a cumeeira clara no alto (o `telhado=` usa os 25% de cima). */
    private fun telhaDeMadeira(x: Int, y: Int): Int {
        if (y < 8) return if (y < 5) tom(cor(196, 160, 112), ruido(x, y, 6) - y * 4) else cor(40, 26, 20)
        val fila = y / 16
        val ty = y % 16
        val tx = (x + if (fila % 2 == 0) 0 else 8) % 16
        val peca = ruido((x + if (fila % 2 == 0) 0 else 8) / 16, fila, 18, 6)
        val c = cor(112, 84, 60)
        return when {
            tx == 0 -> tom(c, -52)
            ty > 12 + (if (tx in 4..11) 2 else 0) -> tom(c, peca - 56)
            ty < 2 -> tom(c, peca + 24)
            else -> tom(c, peca + ruido(x, y, 8) - ty * 2)
        }
    }

    /** Cerca baixa de troncos: poste a cada 32 e dois travessões, com o mato escuro por trás. */
    private fun cercaRustica(x: Int, y: Int): Int {
        val poste = x % 32 in 12..19
        val trave = y in 24..43 || y in 72..91
        return when {
            poste -> tom(cor(104, 72, 46), (if (x % 32 < 15) 14 else -10) + ruido(x, y / 8, 8))
            trave -> tom(cor(128, 90, 58), (if (y % 48 < 28) 12 else -14) + ruido(x / 8, y, 8))
            else -> tom(cor(34, 62, 36), ruido(x, y, 12))
        }
    }

    /** A água vista de lado (o lago, de parede baixa): o mesmo desenho do piso, um pouco mais escuro, para a margem não aparecer como uma parede. */
    private fun aguaDeParede(x: Int, y: Int): Int = tom(agua(x, y), -8)

    // ---- pisos

    /** Pontinhos soltos (grupos de [t] x [t] pixels) onde o ruído passa de [limiar]: folha, seixo, esporo, sem formar grade. */
    private fun pinta(x: Int, y: Int, t: Int, limiar: Int, sal: Int) = ruido(x / t, y / t, 100, sal) > limiar

    /** O chão da mata: folhas ocre, marrons e ferrugem sobre verde-oliva, com manchas de musgo. */
    private fun folhagem(x: Int, y: Int): Int {
        val n = suave(x, y, 32, 14, 1) + suave(x, y, 8, 9, 2) + ruido(x, y, 8)
        return when {
            pinta(x, y, 2, 80, 5) -> tom(cor(156, 112, 52), n / 2 + ruido(x / 2, y / 2, 14, 6))
            pinta(x, y, 2, 84, 7) -> tom(cor(110, 76, 44), n / 2)
            suave(x, y, 16, 100, 4) > 40 -> tom(cor(56, 100, 50), n)
            else -> tom(cor(76, 92, 46), n)
        }
    }

    /** O campo aberto: relva de um verde fundo e fosco, com pontinhos de luz e uma flor aqui e ali. */
    private fun relva(x: Int, y: Int): Int {
        val n = suave(x, y, 32, 14, 1) + suave(x, y, 8, 10, 2) + ruido(x, y, 8)
        return when {
            pinta(x, y, 4, 96, 3) -> cor(238, 230, 190)
            pinta(x, y, 2, 70, 5) -> tom(cor(118, 150, 70), n / 2)
            pinta(x, y, 2, 76, 9) -> tom(cor(52, 92, 44), n / 2)
            else -> tom(cor(72, 116, 54), n)
        }
    }

    private fun musgo(x: Int, y: Int): Int {
        val n = suave(x, y, 32, 16, 1) + suave(x, y, 8, 12, 2) + ruido(x, y, 9)
        val tufo = suave(x, y, 16, 22, 6)
        return if (pinta(x, y, 2, 80, 3)) tom(cor(120, 178, 90), n / 2) else tom(cor(58, 116, 60), n + tufo)
    }

    /** A trilha de terra batida: seixos soltos e uns pedaços de folha. */
    private fun trilha(x: Int, y: Int): Int {
        val n = suave(x, y, 32, 12, 1) + suave(x, y, 8, 8, 2) + ruido(x, y, 9)
        return when {
            pinta(x, y, 3, 84, 7) -> tom(cor(128, 120, 106), n / 2 + ruido(x, y, 12))
            pinta(x, y, 2, 88, 3) -> tom(cor(168, 110, 46), n / 2)
            else -> tom(cor(136, 110, 80), n)
        }
    }

    private fun areiaDoLago(x: Int, y: Int): Int {
        val n = suave(x, y, 32, 10, 1) + ruido(x, y, 8)
        val onda = Math.floorMod(y + suave(x, y, 32, 18, 3), 16) < 2 && suave(x, y, 16, 100, 4) > 0
        return when {
            pinta(x, y, 3, 82, 4) -> cor(132 + n, 126 + n, 116 + n)
            onda -> tom(cor(150, 134, 98), n)
            else -> tom(cor(188, 170, 124), n)
        }
    }

    /** O lago: azul-esverdeado fundo, com riscos de luz deitados que correm (as ondas). */
    private fun agua(x: Int, y: Int): Int {
        val fundo = suave(x, y, 64, 26, 1) + suave(x, y, 32, 14, 2)
        val v = y + 7 + suave(x, y, 32, 22, 3)
        val risco = Math.floorMod(v, 16) < 2 && suave(x, y, 16, 100, 5) > 10
        val brilho = Math.floorMod(v + 8, 32) < 1 && suave(x, y, 8, 100, 6) > 30
        val base = tom(cor(36, 96, 114), fundo)
        return when {
            brilho -> cor(200, 238, 236)
            risco -> tom(cor(110, 170, 180), ruido(x, y, 10) + fundo / 2)
            else -> tom(base, ruido(x, y, 5))
        }
    }

    /** O vau: água rasa e clara, com o fundo de seixos à vista. */
    private fun aguaRasa(x: Int, y: Int): Int {
        val v = y + 7 + suave(x, y, 32, 18, 6)
        val risco = Math.floorMod(v, 16) < 2 && suave(x, y, 16, 100, 7) > 0
        return when {
            pinta(x, y, 4, 70, 8) -> tom(cor(168, 164, 140), ruido(x, y, 10))
            risco -> tom(cor(190, 232, 226), ruido(x, y, 8))
            else -> tom(cor(86, 164, 160), suave(x, y, 32, 14, 2) + ruido(x, y, 6))
        }
    }

    /** O tabuado da ponte e do píer: tábuas cinzentas do relento, com vão escuro e prego. */
    private fun deck(x: Int, y: Int): Int {
        val yd = y % 16
        val tabua = y / 16
        val xt = (x + tabua * 53) % 64
        val corte = xt < 2
        val prego = yd in 7..8 && xt in 8..9
        return when {
            yd == 0 || corte -> cor(40, 30, 24)
            prego -> cor(60, 58, 60)
            else -> tom(cor(132, 108, 80), ruido(tabua, 3, 18, 4) + ruido(x / 5, y, 8) + suave(x, y, 16, 10, 2) + (if (yd in 1..2) 8 else 0))
        }
    }

    /** A laje da ponte de pedra: placas gastas, com musgo nas juntas. */
    private fun lajeDaPonte(x: Int, y: Int): Int {
        val lx = x % 64
        val ly = y % 64
        val peca = ruido(x / 64, y / 64, 14, 3)
        val junta = lx < 3 || ly < 3
        val musgo = suave(x, y, 16, 100, 7) > 10 && (lx < 8 || ly < 8)
        return when {
            junta && musgo -> tom(cor(56, 100, 52), ruido(x, y, 10))
            junta -> cor(68 + ruido(x, y, 5), 66 + ruido(x, y, 5), 62)
            else -> tom(cor(158, 156, 146), peca + suave(x, y, 16, 10, 2) + ruido(x, y, 7))
        }
    }

    private fun serragem(x: Int, y: Int): Int {
        val n = suave(x, y, 32, 10, 1) + ruido(x, y, 10)
        return when {
            pinta(x, y, 2, 76, 4) -> tom(cor(128, 88, 52), n / 2)
            pinta(x, y, 2, 66, 8) -> tom(cor(234, 210, 156), n / 2)
            else -> tom(cor(198, 168, 116), n)
        }
    }

    /** O chão da clareira: musgo quase preto com veios finos e esporos que brilham em azul-esverdeado. */
    private fun micelio(x: Int, y: Int): Int {
        val n = suave(x, y, 32, 8, 1) + ruido(x, y, 5)
        val veio = abs(suave(x, y, 32, 100, 6)) < 3 || abs(suave(x, y, 16, 100, 8)) < 2
        return when {
            pinta(x, y, 2, 88, 11) -> cor(196, 255, 240)
            veio -> cor(70 + n, 214 + n, 190 + n)
            suave(x, y, 16, 100, 4) > 40 -> tom(cor(30, 74, 62), n)
            else -> tom(cor(16, 36, 38), n)
        }
    }

    val paredes: Map<String, IntArray> = mapOf(
        "mata" to textura(::mata),
        "casca" to textura(::casca),
        "rocha" to textura(::rocha),
        "pedra-musgo" to textura(::pedraMusgo),
        "palicada" to textura(::palicada),
        "serraria" to textura(::serraria),
        "tabua-parede" to textura(::tabuaParede),
        "telha-madeira" to textura(::telhaDeMadeira),
        "cerca-rustica" to textura(::cercaRustica),
        "agua" to textura(::aguaDeParede),
    )

    val pisos: Map<String, IntArray> = mapOf(
        "folhagem" to textura(::folhagem),
        "relva" to textura(::relva),
        "musgo" to textura(::musgo),
        "trilha" to textura(::trilha),
        "areia-do-lago" to textura(::areiaDoLago),
        "agua" to textura(::agua),
        "agua-rasa" to textura(::aguaRasa),
        "deck" to textura(::deck),
        "laje-da-ponte" to textura(::lajeDaPonte),
        "serragem" to textura(::serragem),
        "micelio" to textura(::micelio),
    )

    // ---- céu

    /** Soma de ondas que fecham a volta do panorama (frequências inteiras de 512), de -1 a 1 mais ou menos. */
    private fun relevo(x: Int, sal: Int, vararg ondas: Int): Double =
        ondas.indices.sumOf { sin(2 * PI * ondas[it] * x / Tema.CEU_L + sal * 1.7 + it * 2.3) / (1 + it * 0.6) } / 1.8

    /**
     * A hora dourada: do azul-petróleo do alto ao dourado enevoado do horizonte, o sol baixo a 120 pontos do começo do panorama, nuvens
     * acesas por baixo e duas fileiras de mata no horizonte (a de trás azulada de névoa, a da frente em agulhas de pinheiro).
     */
    fun ceu(x: Int, y: Int): Int {
        val t = y / (Tema.CEU_A - 1.0)
        val k = t * t
        var r = 54 + (232 - 54) * k
        var g = 100 + (214 - 100) * k
        var b = 124 + (156 - 124) * k
        val dx = (((x - 120 + Tema.CEU_L / 2) % Tema.CEU_L + Tema.CEU_L) % Tema.CEU_L - Tema.CEU_L / 2) / 90.0
        val dy = (y - 112) / 52.0
        val sol = exp(-(dx * dx + dy * dy) * 2.2)
        r += 70 * sol; g += 46 * sol; b -= 14 * sol
        val nuvem = (relevo(x, 3, 3, 8, 19) + relevo(y * 4, 5, 2, 5) * 0.5 + ruido(x / 3, y / 2, 30, 11) / 90.0 - 0.45).coerceIn(0.0, 1.0) * (1 - k) * (if (t > 0.15) 1.0 else t / 0.15)
        val acesa = 0.3 + 0.7 * exp(-dx * dx * 0.7)
        r += (255 - r) * nuvem * 0.7 * acesa; g += (214 - g) * nuvem * 0.6 * acesa + 30 * nuvem * (1 - acesa); b += (178 - b) * nuvem * 0.6 * acesa + 26 * nuvem * (1 - acesa)
        val longe = 104 + 14 * relevo(x, 9, 2, 5, 11)
        // a mata da frente: copas de pinheiro em agulha (16 pontos de largura, cada uma com a sua altura)
        val copa = x % 16
        val agulha = (1 - abs(copa - 8) / 8.0) * (5 + 9 * (ruido(x / 16, 2, 100, 4) + 100) / 200.0)
        val perto = 121 - agulha + 3 * relevo(x, 4, 7, 19)
        return when {
            y >= perto -> cor((38 + 30 * sol).toInt(), (70 + 20 * k).toInt(), 56)
            y >= longe -> cor((70 + 60 * k + 20 * sol).toInt(), (104 + 50 * k).toInt(), (112 + 20 * k).toInt())
            else -> cor(r.toInt(), g.toInt(), b.toInt())
        }
    }
}
