package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.Pintura.cor
import com.implacavel.alarme.jogo.Pintura.mancha
import com.implacavel.alarme.jogo.Pintura.ruido
import com.implacavel.alarme.jogo.Pintura.suave
import com.implacavel.alarme.jogo.Pintura.textura
import com.implacavel.alarme.jogo.Pintura.tom
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Paredes, pisos e céu da Cidade, ao cair da noite. A paleta tem oito cores: concreto (0x9A968C), asfalto (0x45474F), azul-noite
 * (0x14183A), âmbar das janelas (0xFFC24A), magenta do poente (0xC2417A), azul-vidro (0x2D7F8F), vermelho do farol (0xFF3B30) e
 * o branco sujo da faixa. Entram em [Paredes] e [Pisos] pelo nome; tudo ladrilha (períodos que dividem 128).
 */
object TexturasDeCidade {
    private fun asfalto(x: Int, y: Int): Int {
        val n = suave(x, y, 32, 7, 1) + ruido(x, y, 8) + (if (mancha(x, y, 8, 4) > 190) 14 else 0)
        return cor(62 + n, 64 + n, 72 + n)
    }

    private val BRANCO = cor(226, 224, 214)

    /** Asfalto com uma faixa branca tracejada no meio da célula, correndo de leste a oeste. */
    private fun pontilhada(x: Int, y: Int): Int =
        if (abs(y - 64) < 3 && x % 64 < 40) tom(BRANCO, ruido(x, y, 10) - (if (mancha(x, y, 8, 6) > 200) 36 else 0)) else asfalto(x, y)

    private fun zebraH(x: Int, y: Int) = if (y % 32 < 16 && ruido(x, y, 100, 3) > -95) tom(BRANCO, ruido(x, y, 12) - suave(x, y, 16, 30, 8)) else asfalto(x, y)

    /** O canteiro da avenida: arbustos de ponta a ponta, sem meio-fio (o meio-fio de cada célula listrava o miolo e fazia degrau a cada emenda). */
    private fun canteiro(x: Int, y: Int): Int {
        val moita = suave(x, y, 16, 60, 6) + suave(x, y, 8, 30, 7)
        val folha = if (mancha(x, y, 16, 3) > 90) 18 else 0
        return cor(34 + moita / 4 + folha / 2, 92 + moita / 2 + folha, 44 + moita / 4)
    }

    /** O piso da praça: lajotas grandes em xadrez de areia e barro, rejuntadas, com um bisel. */
    private fun praca(x: Int, y: Int): Int {
        val lx = x % 32
        val ly = y % 32
        if (lx < 2 || ly < 2) return cor(112 + ruido(x, y, 4), 100 + ruido(x, y, 4), 92)
        val claro = (x / 32 + y / 32) % 2 == 0
        val bisel = if (lx < 5 || ly < 5) 10 else if (lx > 28 || ly > 28) -12 else 0
        return tom(if (claro) cor(218, 200, 166) else cor(184, 130, 100), bisel + ruido(x / 32, y / 32, 6, 3) + ruido(x, y, 5) - suave(x, y, 16, 10, 4))
    }

    /** Paralelepípedo do beco: pedras redondas e irregulares, escuras e úmidas, com o rejunte fundo. */
    private fun paralelepipedo(x: Int, y: Int): Int {
        val pedra = mancha(x, y, 16, 5)
        val lodo = suave(x, y, 16, 40, 8) > 14
        if (pedra < 30) return cor(34 + ruido(x, y, 4), 34 + ruido(x, y, 4), 40)
        val brilho = pedra / 8 + ruido(x, y, 8) + ruido(x / 16, y / 16, 14, 2)
        return if (lodo) cor(58 + brilho / 2, 84 + brilho / 2, 66 + brilho / 3) else cor(86 + brilho, 88 + brilho, 98 + brilho)
    }

    /** O estacionamento: cimento claro e riscado, com a [linha] da vaga (1: de norte a sul no meio da célula; 0: sem linha). */
    private fun vaga(x: Int, y: Int, linha: Int): Int {
        val n = suave(x, y, 32, 7, 2) + ruido(x, y, 7)
        val oleo = if (mancha(x, y, 32, 9) > 150) -22 else 0
        val traco = linha == 1 && x in 62..65
        return if (traco) tom(BRANCO, ruido(x, y, 10)) else cor(92 + n + oleo, 94 + n + oleo + ruido(x, y, 4, 3), 102 + n + oleo + ruido(x, y, 6, 4))
    }

    /** A quadra da escola: borracha azul-petróleo gasta, com a linha branca de um lado da célula (a quadra se faz emendando). */
    private fun quadra(x: Int, y: Int): Int {
        val n = suave(x, y, 16, 9, 1) + ruido(x, y, 7)
        val gasto = if (mancha(x, y, 16, 3) > 170) 18 else 0
        return cor(34 + n + gasto, 104 + n + gasto + ruido(x, y, 4, 5), 120 + n + gasto + ruido(x, y, 6, 6))
    }

    // ---- paredes

    /** Cortina de vidro: painéis de 32 pontos entre montantes de aço, o poente refletido em diagonal e uma sala acesa aqui e ali. */
    private fun vidro(x: Int, y: Int): Int {
        val mx = x % 32
        val my = y % 32
        if (mx < 2 || my < 2) return cor(64 + ruido(x, y, 4), 70 + ruido(x, y, 4), 80)
        if (ruido(x / 32, y / 32, 100, 5) > 52) return cor(255 - my * 2 + ruido(x, y, 8), 196 - my * 2 + ruido(x, y, 8), 100 - my) // sala acesa
        val reflexo = (x + y * 2) % 64 < 9
        val fundo = 22 + my * 3 / 2
        return cor(fundo + (if (reflexo) 90 else 0) + ruido(x, y, 5), 78 + fundo / 2 + (if (reflexo) 50 else 0) + ruido(x, y, 5), 96 + fundo / 2 + (if (reflexo) 8 else 0))
    }

    /** Prédio de apartamentos: concreto escurecido pela chuva e janelas de 18 x 22 pontos, algumas acesas, com a laje de cada andar. */
    private fun apartamento(x: Int, y: Int): Int {
        val mx = x % 32
        val my = y % 32
        val sujo = suave(x, y, 32, 12, 3) + ruido(x, y, 6) + (if (my > 27) -16 else 0)
        val laje = my >= 28
        if (laje) return cor(120 + sujo, 116 + sujo, 108 + sujo)
        val janela = mx in 7..24 && my in 5..26
        if (!janela) return cor(158 + sujo, 152 + sujo, 142 + sujo)
        val moldura = mx < 9 || mx > 22 || my < 7 || my > 24
        if (moldura) return cor(70, 68, 72)
        val acesa = ruido(x / 32, y / 32, 100, 7) > 8
        return if (acesa) cor(250 - (my - 7) * 3, 190 - (my - 7) * 3, 84 - (my - 7) + ruido(x, y, 6)) else cor(32 + (my - 7), 40 + (my - 7), 62 + (my - 7) * 2)
    }

    private fun tijoloDoBeco(x: Int, y: Int): Int {
        val fila = y / 8
        val xx = (x + if (fila % 2 == 0) 0 else 8) % 16
        val junta = y % 8 == 0 || xx == 0
        val n = ruido(x, y, 8) + ruido((x + if (fila % 2 == 0) 0 else 8) / 16, fila, 14, 4)
        val suja = suave(x, y, 32, 14, 6) - (y % 128) / 10
        return if (junta) cor(52 + n / 2, 50 + n / 2, 54) else cor(112 + n + suja, 58 + n / 2 + suja / 2, 44 + n / 3)
    }

    /** O muro do beco: o mesmo tijolo, com riscos de tinta em três cores que dão a volta no miolo. */
    private fun grafite(x: Int, y: Int): Int {
        val base = tijoloDoBeco(x, y)
        fun tinta(cx: Int, amp: Double, f: Double, c: Int): Int? =
            if (abs(y - (cx + (sin(x * f) * amp).toInt())) < 2 && x in 8..119) c else null
        val traco = tinta(44, 9.0, 0.16, cor(226, 64, 140)) ?: tinta(72, 7.0, 0.11, cor(52, 214, 224)) ?: tinta(98, 5.0, 0.2, cor(250, 214, 60))
        val estrela = hypot((x - 96).toDouble(), (y - 28).toDouble()) < 6 && (x + y) % 3 != 0
        return traco ?: if (estrela) cor(250, 214, 60) else base
    }

    /** Tela de arame: losangos finos de aço claro sobre o escuro, com um poste a cada 64 pontos. */
    private fun alambrado(x: Int, y: Int): Int {
        if (x % 64 < 4) return cor(96 + ruido(x, y, 12), 100 + ruido(x, y, 12), 108 + ruido(x, y, 6))
        val malha = (x + y) % 16 < 2 || (x - y + 128) % 16 < 2
        return if (malha) cor(150 + ruido(x, y, 24), 156 + ruido(x, y, 24), 166 + ruido(x, y, 12)) else cor(30 + ruido(x, y, 16), 32 + ruido(x, y, 16), 40 + ruido(x, y, 8))
    }

    /** O topo de uma laje, visto de fora: piche com cascalho e a borda clara da platibanda. */
    private fun laje(x: Int, y: Int): Int {
        val n = suave(x, y, 16, 12, 5) + ruido(x, y, 9) + (if (mancha(x, y, 8, 2) > 180) 14 else 0)
        return if (y < 14 || y > 118) cor(160 + n / 2, 156 + n / 2, 148 + n / 2) else cor(70 + n, 72 + n, 78 + n)
    }

    /** Reboco pintado de casa: a cor da fachada com tábuas de friso a cada 32 pontos e a sujeira da chuva (a parede passa de 1 volta de textura: sem beiral nem rodapé). */
    private fun reboco(r: Int, g: Int, b: Int): (Int, Int) -> Int = { x, y ->
        val chuva = suave(x, y, 32, 10, 3) + ruido(x, y, 5)
        if (y % 32 < 2) cor(r - 40 + chuva, g - 40 + chuva, b - 40 + chuva) else cor(r + chuva, g + chuva, b + chuva)
    }

    /** O quiosque da praça: azulejo verde-água de 16 pontos com juntas creme e uma fiada de listras mais escura a cada 64. */
    private fun quiosque(x: Int, y: Int): Int {
        val n = ruido(x, y, 14) + ruido(x / 3, y / 3, 12)
        return when {
            x % 16 == 0 || y % 16 == 0 -> cor(236 + n / 4, 230 + n / 4, 208 + n / 4)
            y % 64 in 24..39 -> cor(26 + n, 104 + n, 100 + n)
            else -> cor(70 + n, 176 + n, 164 + n)
        }
    }

    /** O portão de ferro da escola (64 x 64): barras verdes de ponta de lança, uma travessa amarela a cada 32 pontos. */
    private fun portaoDaEscola(x: Int, y: Int): Int {
        val n = ruido(x, y, 16)
        return when {
            x < 4 || x > 59 || x in 30..33 -> cor(26 + n, 62 + n, 40 + n)
            y % 32 in 14..17 -> cor(250 + n / 4, 214 + n / 2, 60 + n)
            x % 8 in 2..4 -> if (y % 32 < 4 && x % 8 == 3) cor(150, 200, 150) else cor(34 + n, 110 + n, 62 + n)
            else -> cor(14 + n / 2, 18 + n / 2, 22 + n / 2)
        }
    }

    /** A porta giratória do escritório (64 x 64): aro dourado, vidro fumê e as pás em X, a cada 32 pontos. */
    private fun portaGiratoria(x: Int, y: Int): Int {
        val dx = abs(x % 32 - 16)
        val dy = abs(y % 32 - 16)
        return when {
            x < 3 || x > 60 || x in 30..33 -> cor(204, 164, 64)
            abs(dx - dy) < 2 -> cor(214, 218, 226)
            else -> cor(40 + (x + y) % 24, 92 + (x + y) % 24, 110 + ruido(x, y, 8))
        }
    }

    /** A porta de vidro do mercado (64 x 64): caixilho vermelho e vidro. */
    private fun portaDeVidro(x: Int, y: Int): Int =
        if (x < 4 || x > 59 || x in 30..33 || y in 30..33) cor(206, 48, 44) else cor(110 + abs(y - 32) / 3, 170 + abs(y - 32) / 3, 214 + suave(x * 2, y * 2, 16, 14, 8)) // abs e suave: o vidro fecha na emenda

    /** O toldo do mercado (o `telhado=` da porta, visto de fora): listras verdes e brancas e o bico recortado, com o vidro escuro por baixo. */
    private fun toldo(x: Int, y: Int): Int {
        val bico = 120 - abs(x % 16 - 8) * 3
        return when {
            y < bico - 4 -> if (x / 16 % 2 == 0) cor(28 + ruido(x, y, 4), 128, 70) else cor(244, 240, 230)
            y < bico -> cor(20, 70, 42) // a sombra do bico
            else -> tom(portaDeVidro(x / 2, y / 2), -70)
        }
    }

    val paredes: Map<String, IntArray> = mapOf(
        "casa-azul" to textura(reboco(96, 138, 178)),
        "casa-ocre" to textura(reboco(206, 170, 96)),
        "casa-verde" to textura(reboco(120, 160, 112)),
        "quiosque" to textura(::quiosque),
        "portao-escola" to textura { x, y -> portaoDaEscola(x / 2, y / 2) },
        "porta-giratoria" to textura { x, y -> portaGiratoria(x / 2, y / 2) },
        "porta-toldo" to textura { x, y -> portaDeVidro(x / 2, y / 2) },
        "toldo" to textura(::toldo),
        "predio-vidro" to textura(::vidro),
        "predio-apto" to textura(::apartamento),
        "beco-tijolo" to textura(::tijoloDoBeco),
        "beco-grafite" to textura(::grafite),
        "alambrado" to textura(::alambrado),
        "laje" to textura(::laje),
    )

    val pisos: Map<String, IntArray> = mapOf(
        "av-pontilhada-h" to textura { x, y -> pontilhada(x, y) },
        "zebra-h" to textura(::zebraH),
        "canteiro" to textura(::canteiro),
        "praca" to textura(::praca),
        "paralelepipedo" to textura(::paralelepipedo),
        "vaga" to textura { x, y -> vaga(x, y, 0) },
        "vaga-v" to textura { x, y -> vaga(x, y, 1) },
        "quadra" to textura(::quadra),
    )

    /**
     * O céu ao cair da noite, num panorama de 512 x 128: índigo no alto com estrelas e uma lua, violeta no meio, o poente em brasa
     * no horizonte e, por cima do brilho, o contorno dos prédios com as janelas acesas (a torre do marco é um sprite, não parte do céu).
     */
    fun ceu(x: Int, y: Int): Int {
        val t = y / (Tema.CEU_A - 1.0)
        val brasa = t * t * t
        var r = 16 + 40 * t * t + 190 * brasa
        var g = 20 + 24 * t * t + 90 * brasa
        var b = 58 + 62 * t - 6 * brasa
        val estrela = y < 72 && ruido(x, y, 100, 21) > 98 && ruido(x / 3, y / 3, 100, 22) > -20
        if (estrela) { r += 70 * (1 - t); g += 70 * (1 - t); b += 66 * (1 - t) }
        val lua = hypot((x - 380.0), (y - 34.0))
        if (lua < 9) return if (hypot(x - 383.0, y - 32.0) < 8) cor(238, 232, 210) else cor(200, 196, 180)
        if (lua < 15) { val k = (15 - lua) / 6; r += 40 * k; g += 38 * k; b += 30 * k }
        val topo = alturaDoHorizonte(x)
        if (y >= Tema.CEU_A - 1 - topo) {
            val de = Tema.CEU_A - 1 - y
            val janela = x % 4 in 1..2 && de % 5 in 1..3 && ruido(x / 4, de / 5, 100, 9) > 0 && de < topo - 3
            return if (janela) cor(250, 190, 80) else cor(14 + de / 4, 14 + de / 5, 28 + de / 4)
        }
        return cor(r.toInt(), g.toInt(), b.toInt())
    }

    /** A altura (em linhas do panorama) do contorno dos prédios em [x]: blocos de 10 a 26 colunas, com quatro antenas de rádio (uma a cada 128 colunas). */
    private fun alturaDoHorizonte(x: Int): Int {
        val bloco = x / 14
        val forma = 8 + (ruido(bloco, 3, 100, 31) + 100) * 22 / 200 + (if (ruido(bloco, 4, 100, 32) > 70) 12 else 0)
        val antena = if (x % 128 in 60..62) 20 else 0
        return forma + antena
    }
}
