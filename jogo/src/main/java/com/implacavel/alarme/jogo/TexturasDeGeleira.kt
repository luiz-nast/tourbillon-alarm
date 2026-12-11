package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.Pintura.cor
import com.implacavel.alarme.jogo.Pintura.mancha
import com.implacavel.alarme.jogo.Pintura.ruido
import com.implacavel.alarme.jogo.Pintura.suave
import com.implacavel.alarme.jogo.Pintura.textura
import com.implacavel.alarme.jogo.Pintura.tom
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Paredes, pisos e céu da Geleira (azuis, branco e o verde da aurora). Entram em [Paredes] e [Pisos] pelo nome, como as
 * peças de [Predios]; todas ladrilham em 128 (ruído `suave` e padrões de período inteiro).
 */
object TexturasDeGeleira {
    private fun mistura(a: Int, b: Int, t: Double) = SpritesDeBichos.mistura(a, b, t) or (0xFF shl 24)

    // ---- pisos

    private fun neve(x: Int, y: Int): Int {
        val duna = suave(x, y, 32, 12, 1) + suave(x, y, 8, 5, 2)
        val vento = sin((3 * x + 2 * y) * 2 * Math.PI / 128) * 3
        val grao = if (ruido(x, y, 100, 4) > 94) 26 else 0
        val covas = if (duna < -6) 1 else 0
        return cor(220 + duna + vento.toInt() + grao - covas * 14, 232 + duna + vento.toInt() + grao - covas * 8, 246 + duna / 2 + grao / 2)
    }

    private fun nevePisada(x: Int, y: Int): Int {
        val n = suave(x, y, 16, 10, 3) + suave(x, y, 4, 6, 15) + ruido(x, y, 8)
        val trilho = if (x in 30..33 || x in 94..97) -14 else 0 // as marcas de trenó
        return cor(204 + n + trilho, 215 + n + trilho, 234 + n / 2 + trilho / 2)
    }

    /** A parede dos montes de neve: o vento riscou a crista em ondas e o fundo de cada sulco é azulado. */
    private fun monteDeNeve(x: Int, y: Int): Int {
        val onda = sin((x + 2 * suave(x, y, 32, 8, 17)) * 2 * Math.PI / 32 + y * 2 * Math.PI / 64) * 7
        val n = suave(x, y, 16, 8, 18) + ruido(x, y, 4)
        return cor(228 + n + onda.toInt(), 238 + n + onda.toInt(), 250 + n / 2)
    }

    /** A neve funda: morros azulados com a sombra dentro, de onde o Espreita surge. */
    private fun neveFunda(x: Int, y: Int): Int {
        val morro = suave(x, y, 16, 26, 4) + suave(x, y, 8, 10, 5)
        val c = cor(176 + morro, 194 + morro, 222 + morro / 2)
        return if (morro < -14) tom(c, -22) else if (morro > 16) tom(c, 20) else c
    }

    /** Gelo de lago: azul fundo, veias brancas de rachadura, bolhas presas e brilhos em diagonal. */
    private fun gelo(x: Int, y: Int, fundo: Double): Int {
        val profundidade = (suave(x, y, 64, 100, 6) + 100) / 200.0
        val base = mistura(cor((70 * fundo + 120 * (1 - fundo)).toInt(), (130 * fundo + 192 * (1 - fundo)).toInt(), (184 * fundo + 224 * (1 - fundo)).toInt()), cor(40, 96, 160), profundidade * 0.5 * fundo)
        val veia = minOf(abs(suave(x, y, 32, 64, 7)), abs(suave(x, y, 64, 64, 8)) + 1)
        val bolha = mancha(x, y, 16, 9)
        val brilho = if ((x + y) % 64 < 2 && suave(x, y, 16, 100, 2) > 0) 34 else 0
        return when {
            veia < 2 -> cor(226, 244, 252)
            veia < 4 -> tom(base, -24)
            bolha > 214 -> tom(base, 46)
            else -> tom(base, suave(x, y, 8, 10, 9) + ruido(x, y, 6) + brilho)
        }
    }

    /** Gelo fosco: placa clara cheia de geada, com poucas veias azuis. */
    private fun geloBranco(x: Int, y: Int): Int {
        val geada = suave(x, y, 16, 24, 10) + suave(x, y, 4, 12, 11)
        val veia = abs(suave(x, y, 32, 64, 12))
        val c = cor(196 + geada, 224 + geada, 244 + geada / 2)
        return if (veia < 2) cor(120, 172, 214) else if (mancha(x, y, 16, 3) > 200) tom(c, 22) else tom(c, ruido(x, y, 5))
    }

    private fun rochaGelada(x: Int, y: Int): Int {
        val n = suave(x, y, 32, 14, 13) + suave(x, y, 8, 8, 14) + ruido(x, y, 7)
        val poca = suave(x, y, 32, 100, 15) + suave(x, y, 8, 20, 16)
        val brilho = if (ruido(x, y, 100, 16) > 96) 70 else 0
        return when {
            poca > 52 -> cor(120 + n, 186 + n, 224 + n)           // gelo fino de poça
            poca > 40 -> cor(70 + n, 118 + n, 160 + n)            // a margem molhada
            else -> cor(46 + n + brilho, 56 + n + brilho, 90 + n + brilho)
        }
    }

    /** O teto da gruta: rocha escura pingando gelo, com brilhos esparsos de cristal. */
    private fun tetoDeGruta(x: Int, y: Int): Int {
        val n = suave(x, y, 32, 12, 17) + suave(x, y, 8, 8, 18) + ruido(x, y, 8)
        val brilho = ruido(x, y, 100, 19)
        val gota = suave(x, y, 16, 100, 20) > 60 && ruido(x / 2, y / 2, 100, 21) > 20
        return when {
            brilho > 94 -> cor(160, 236, 255)
            gota -> cor(110 + n, 160 + n, 206 + n)
            else -> cor(34 + n, 42 + n, 76 + n)
        }
    }

    private fun tetoDeGelo(x: Int, y: Int): Int {
        val bloco = if (x % 32 < 2 || y % 32 < 2) -26 else 0
        return tom(cor(206, 230, 248), bloco + suave(x, y, 16, 12, 19) + ruido(x, y, 5))
    }

    /** O convés: tábuas gastas, cinzentas, com geada nos veios e pregos. */
    private fun conves(x: Int, y: Int): Int {
        val tabua = y / 16
        val xd = (x + tabua * 53) % 128
        if (y % 16 == 0 || xd % 64 == 0) return cor(52, 40, 34)
        val veio = (sin(xd * 0.09 + tabua * 2.0) * 6).toInt()
        val peca = ruido(xd / 64 + tabua * 2, tabua, 14, 5)
        val geada = if (suave(x, y, 16, 100, 20) > 40) 1 else 0
        val base = tom(cor(118, 96, 76), peca + veio + ruido(x, y / 4, 6))
        val prego = (xd % 64 in 5..6 || xd % 64 in 57..58) && y % 16 in 7..8
        return if (prego) cor(70, 66, 66) else if (geada == 1) mistura(base, cor(222, 236, 248), 0.55) else base
    }

    private fun labPiso(x: Int, y: Int): Int {
        val lx = x % 32
        val ly = y % 32
        if (lx < 2 || ly < 2) return cor(120, 176, 190)
        val par = (x / 32 + y / 32) % 2 == 0
        val c = if (par) cor(222, 230, 234) else cor(204, 214, 220)
        return tom(c, ruido(x, y, 6, 3) + suave(x, y, 8, 7, 18) + (if (lx < 4 || ly < 4) 8 else 0) - (if (mancha(x, y, 32, 4) > 200) 14 else 0))
    }

    // ---- paredes

    /** A parede de geleira: camadas de gelo azul e branco, riscas verticais e rachaduras fundas. */
    private fun geloGlacial(x: Int, y: Int): Int {
        val estria = ruido(x / 3, 5, 20, 21) + suave(x, y, 64, 16, 22) + suave(x, y, 16, 8, 23)
        val camada = if (y % 64 in 0..2) 22 else if (y % 64 in 3..5) -12 else 0
        // fendas fundas: riscos verticais de comprimento irregular
        val fenda = x % 32 in 14..15 && ruido(x / 32, y / 24, 100, 24) > 25 && ruido(x / 32, 3, 100, 25) > -30
        val c = cor(146 + estria + camada, 196 + estria + camada, 232 + estria / 2 + camada)
        return if (fenda) cor(52, 100, 168) else tom(c, ruido(x, y, 6))
    }

    /** Rocha escura de penhasco: degraus de pedra azulada com neve acumulada na beira de cada um. */
    private fun rochaNevada(x: Int, y: Int): Int {
        val degrau = y % 32
        val borda = 5 + ruido(x / 4, y / 32, 4, 43)
        val n = suave(x, y, 32, 14, 44) + suave(x, y, 8, 8, 45) + ruido(x, y, 8)
        val rocha = cor(66 + n, 76 + n, 100 + n)
        return when {
            degrau < borda -> tom(cor(232, 240, 250), ruido(x, y, 8, 46) - degrau * 3)
            degrau < borda + 2 -> cor(34, 42, 64)
            else -> if (ruido(x / 6, y / 6, 100, 47) > 70) tom(rocha, 22) else tom(rocha, -(degrau - borda) / 2)
        }
    }

    /**
     * O cristal: rocha escura com cachos de pontas de tamanhos muito diferentes (um grande e três pequenos por ladrilho de 128), cada ponta
     * de comprimento, inclinação, largura e cor (ciano, violeta, verde-água) próprios; a luz vem da esquerda e a ponta brilha.
     */
    private fun cristal(x: Int, y: Int): Int {
        val rocha = cor(24 + suave(x, y, 32, 10, 26), 28 + suave(x, y, 32, 10, 27), 56 + suave(x, y, 32, 14, 28))
        var c = tom(rocha, ruido(x, y, 5))
        // (centro, pé, escala): o grande primeiro, os pequenos por cima; o centro dá a volta em 128
        for ((g, cacho) in listOf(Triple(38, 112, 2.0), Triple(106, 104, 1.1), Triple(92, 118, 0.8), Triple(10, 80, 0.7)).withIndex()) {
            val (centro, pe, esc) = cacho
            val dxc = (x - centro + 64).mod(128) - 64
            c = tom(c, (exp(-hypot(dxc.toDouble(), y - (pe - 22 * esc)) / (22 * esc)) * 20).toInt()) // o brilho em volta do cacho
            val n = 3 + (ruido(g, 7, 100, 30) + 100) / 67
            val principal = -Math.PI / 2 + ruido(g, 7, 10, 35) / 30.0
            for (i in 0 until n) {
                val f = i - (n - 1) / 2.0
                val sorte = { sal: Int, amp: Int -> ruido(g * 8 + i, 7, amp, sal) }
                val a = principal + (f * 0.3 + sorte(36, 10) / 40.0).coerceIn(-0.9, 0.9)
                val comprimento = (22 + (sorte(37, 100) + 100) / 9) * (1 - abs(f) * 0.15) * esc
                val largura = (4.8 + (sorte(38, 100) + 100) / 35.0) * esc
                val dx = dxc - f * 7.0 * esc
                val dy = y - pe.toDouble()
                val t = (dx * cos(a) + dy * sin(a)) / comprimento
                val lado = -dx * sin(a) + dy * cos(a)
                val meia = largura * (1 - t)
                if (t < 0 || t > 1 || abs(lado) > meia) continue
                val matiz = sorte(31, 100)
                val base = if (matiz > 35) cor(190, 90, 230) else if (matiz < -35) cor(60, 230, 190) else cor(80, 210, 250)
                val luz = (if (lado < 0) 34 else -30) + (if (abs(lado) < 1.5) 46 else 0) + (if (t > 0.8) 34 else 0) - ((1 - t) * 22).toInt() - (if (meia - abs(lado) < 1.6) 50 else 0)
                c = tom(base, luz + ruido(x, y, 6))
            }
        }
        return c
    }

    /** O costado: tábuas longas na horizontal, sem junta vertical, uma linha d'água vermelha e o gelo subindo pelo casco. */
    private fun navioCasco(x: Int, y: Int): Int {
        val tabua = y / 16
        val yd = y % 16
        // a linha d'água e o gelo que sobe pelo casco: o gelo continua nas primeiras linhas para a textura ladrilhar na vertical
        val gelo = if (y > 105) (y - 105) / 22.0 else if (y < 12) (12 - y) / 12.0 else 0.0
        if (yd == 0 && gelo == 0.0) return cor(26, 18, 18)
        val veio = (sin(x * 2 * Math.PI * 3 / 128 + tabua * 1.7) * 5).toInt()
        val base = tom(cor(78, 62, 60), ruido(tabua, 1, 12, 32) + veio + ruido(x, y / 5, 6) - (if (yd > 13) 12 else 0))
        val rebite = x % 32 in 6..7 && yd in 7..8
        return when {
            rebite -> cor(160, 150, 130)
            y in 100..105 -> cor(150, 44, 38)
            gelo > 0 -> mistura(base, cor(226, 238, 250), (gelo + suave(x, y, 16, 100, 33) / 400.0).coerceIn(0.0, 1.0))
            else -> base
        }
    }

    /** A parede do iglu: os blocos de gelo de [Predios] com neve lisa acumulada no alto (e no pé, para ladrilhar), a cúpula vista de fora. */
    private fun igluNeve(x: Int, y: Int): Int {
        val neve = 30 + 8 * sin(x * 2 * Math.PI * 2 / 128) + suave(x, y, 16, 6, 48)
        return if (y < neve || y > 118 + suave(x, 0, 16, 5, 49)) tom(cor(236, 244, 252), suave(x, y, 32, 14, 48) + ruido(x, y, 8)) else Predios.paredes.getValue("iglu")[y * 128 + x]
    }

    private fun navioCabine(x: Int, y: Int): Int {
        val tabua = x / 16
        val xd = x % 16
        if (xd == 0) return cor(86, 74, 62)
        if (y % 64 in 0..5 || y % 64 in 60..63) return tom(cor(44, 84, 124), ruido(x, y, 5, 34))
        val base = tom(cor(204, 192, 164), ruido(tabua, 4, 12, 35) + ruido(x / 3, y, 6, 36) - (if (xd > 13) 10 else 0))
        return if (suave(x, y, 16, 100, 37) > 62) mistura(base, cor(232, 242, 250), 0.6) else base
    }

    /** O prédio da estação: painéis brancos de metal com a faixa laranja, ondulados na vertical. */
    private fun estacao(x: Int, y: Int): Int {
        val xd = x % 8
        val painel = y % 64
        if (painel < 2 || x % 64 < 2) return cor(112, 120, 130)
        val onda = if (xd < 2) 14 else if (xd > 5) -16 else 0
        val faixa = y in 44..64
        val base = if (faixa) cor(224, 104, 36) else cor(228, 234, 238)
        val rebite = (x % 64 in 5..6 || x % 64 in 57..58) && (painel in 6..7 || painel in 56..57)
        return if (rebite) cor(110, 116, 124) else tom(base, onda + ruido(x, y, 5) - painel / 12)
    }

    val paredes: Map<String, IntArray> = mapOf(
        "gelo-glacial" to textura(::geloGlacial),
        "rocha-nevada" to textura(::rochaNevada),
        "cristal" to textura(::cristal),
        "navio-casco" to textura(::navioCasco),
        "navio-cabine" to textura(::navioCabine),
        "estacao" to textura(::estacao),
        "monte-de-neve" to textura(::monteDeNeve),
        "iglu-neve" to textura(::igluNeve),
    )

    val pisos: Map<String, IntArray> = mapOf(
        "neve" to textura(::neve),
        "neve-pisada" to textura(::nevePisada),
        "neve-funda" to textura(::neveFunda),
        "gelo" to textura { x, y -> gelo(x, y, 0.0) },
        "gelo-escuro" to textura { x, y -> gelo(x, y, 1.0) },
        "gelo-branco" to textura(::geloBranco),
        "rocha-gelada" to textura(::rochaGelada),
        "teto-gruta" to textura(::tetoDeGruta),
        "teto-gelo" to textura(::tetoDeGelo),
        "conves" to textura(::conves),
        "lab-piso" to textura(::labPiso),
    )

    // ---- céu

    /** A volta do panorama: a distância (em pixels, com sinal) entre [x] e [centro], pelo caminho mais curto. */
    private fun volta(x: Int, centro: Int) = (x - centro + Tema.CEU_L / 2).mod(Tema.CEU_L) - Tema.CEU_L / 2

    /** O pico do céu é só pano de fundo: o panorama é fixo e o céu não tem paralaxe, então ele não aponta para o Aurora Peak de verdade (a bússola aponta). [PICO] é o pixel do panorama. */
    const val PICO = 320

    /** A altura (pixels acima do horizonte) da serra em [x]: montes baixos em volta e, em [PICO], o pico gigante com um ombro do lado direito. */
    internal fun serra(x: Int): Double {
        val d = volta(x, PICO)
        val baixa = 8 + 6 * sin(x * 2 * Math.PI * 5 / Tema.CEU_L) + 5 * sin(x * 2 * Math.PI * 13 / Tema.CEU_L + 1)
        val pico = if (abs(d) < 64) 66 * Math.pow(1 - abs(d) / 64.0, 1.7) else 0.0
        val ombro = (volta(x, PICO + 46)).let { if (abs(it) < 26) 34 * (1 - abs(it) / 26.0) else 0.0 }
        val irmao = (volta(x, PICO - 92)).let { if (abs(it) < 30) 28 * (1 - abs(it) / 30.0) else 0.0 }
        // o contorno é liso: só as cristas laterais dão o recorte
        return maxOf(baixa, pico, ombro, irmao) + 2.5 * sin(x * 0.9) * (if (abs(d) < 64) abs(d) / 64.0 else 0.0)
    }

    /**
     * O céu do crepúsculo polar: do azul-noite do zênite ao horizonte pálido da névoa, estrelas no alto, as cortinas verdes e violeta da
     * aurora e a serra com o pico gigante (o marco) recortada contra elas.
     */
    fun ceu(x: Int, y: Int): Int {
        val tc = y / (Tema.CEU_A - 1.0)
        val base = mistura(mistura(cor(8, 12, 40), cor(30, 64, 124), (tc * 1.5).coerceAtMost(1.0)), cor(200, 220, 236), tc * tc * tc * tc)
        var r = (base shr 16) and 255
        var g = (base shr 8) and 255
        var b = base and 255
        if (y < 82 && ruido(x, y, 100, 50) > 95) { val e = 110 + ruido(x, y + 1, 60, 51); r = e; g = e; b = e + 30 }
        // as cortinas: a borda de baixo é nítida, a de cima se desfaz em raios verticais; verde embaixo e violeta no alto
        fun cortina(centro: Double, onda: Int, fase: Double, forca: Double) {
            val a = x * 2 * Math.PI / Tema.CEU_L
            val c = centro + 8 * sin(a * onda + fase) + 4 * sin(a * (onda * 2 + 1) + fase * 2)
            val acima = c - y
            val perfil = if (acima < 0) exp(-(acima * acima) / 12.0) else exp(-acima / 15.0)
            val raios = 0.55 + 0.45 * sin(a * 41 + 2.4 * sin(a * 3 + fase) + suave(x, 0, 64, 40, 5) / 30.0)
            val brilho = perfil * forca * raios * (1 - tc * 0.8)
            val alto = (acima / 30.0).coerceIn(0.0, 1.0)
            r += (brilho * (70 + 130 * alto)).toInt(); g += (brilho * (255 - 120 * alto)).toInt(); b += (brilho * (120 + 130 * alto)).toInt()
        }
        // o alto do céu (até y ~ 50) fica sob a barra do HUD: as cortinas vivem no meio, entre ela e a serra
        cortina(80.0, 2, 0.4, 1.0)
        cortina(64.0, 3, 2.4, 0.7)
        cortina(92.0, 5, 4.1, 0.5)
        val h = 127 - y
        val alturaDaSerra = serra(x)
        if (h <= alturaDaSerra) {
            val d = volta(x, PICO)
            val alto = h / alturaDaSerra
            // a luz vem da esquerda: o lado de lá do pico fica na sombra azul e cada crista pega mais ou menos dela; a linha da neve é irregular
            val luz = (if (d < 0) 0.85 else 0.3) + sin((d * 0.5 + h * 0.45) * 0.5 + sin(d * 0.09) * 2) * 0.17 - (1 - alto) * 0.12
            val neve = alto > 0.42 + 0.06 * sin(d * 0.35 + h * 0.2) + (if (d > 0) 0.08 else 0.0)
            val rocha = mistura(cor(28, 40, 74), cor(84, 112, 156), luz)
            val cume = mistura(cor(120, 148, 192), cor(240, 248, 255), luz)
            // a rocha e a neve do pico valem em todo o |d| < 24 e se misturam com o monte pálido até |d| = 64: a base se abre em encosta, sem corte
            val c = mistura(mistura(cor(58, 84, 126), cor(200, 220, 236), 0.35 + 0.4 * tc), if (neve) cume else rocha, ((64 - abs(d)) / 40.0).coerceIn(0.0, 1.0))
            r = (c shr 16) and 255; g = (c shr 8) and 255; b = c and 255
        }
        return cor(r, g, b)
    }
}
