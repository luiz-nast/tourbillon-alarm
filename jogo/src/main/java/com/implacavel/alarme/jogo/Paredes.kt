package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.Pintura.cor
import com.implacavel.alarme.jogo.Pintura.mancha
import com.implacavel.alarme.jogo.Pintura.ruido
import com.implacavel.alarme.jogo.Pintura.suave
import com.implacavel.alarme.jogo.Pintura.textura
import com.implacavel.alarme.jogo.Pintura.tom
import kotlin.math.abs
import kotlin.math.sin

/** Texturas de parede (128 x 128, ladrilham) por nome, o que a legenda do mapa chama em `parede=` e `telhado=`. Uma fatia nova acrescenta uma linha. */
object Paredes {
    /** Chanfro de uma peça: +claro perto da borda de cima/esquerda, escuro perto da de baixo/direita (as distâncias, em pixels, até cada borda). */
    private fun chanfro(esq: Int, cima: Int, dir: Int, baixo: Int, fundo: Int = 3) =
        (if (minOf(esq, cima) < fundo) 22 - minOf(esq, cima) * 6 else 0) - (if (minOf(dir, baixo) < fundo) 26 - minOf(dir, baixo) * 7 else 0)

    private val LAYOUT_PEDRA = listOf(intArrayOf(0, 48, 88), intArrayOf(0, 32, 96), intArrayOf(0, 60, 92), intArrayOf(0, 40, 84))

    private fun pedra(x: Int, y: Int): Int {
        val fila = y / 32
        val marcas = LAYOUT_PEDRA[fila]
        var b = marcas.size - 1
        while (marcas[b] > x) b--
        val x0 = marcas[b]
        val x1 = if (b + 1 < marcas.size) marcas[b + 1] else 128
        val tom = ruido(b, fila, 18, 4) + suave(x, y, 16, 10, 3)
        val junta = x - x0 < 2 || y % 32 < 2
        if (junta) return cor(46 + ruido(x, y, 4), 48 + ruido(x, y, 4), 52)
        val mofo = if (y % 32 > 20 && suave(x, y, 8, 100, 5) > 30) 1 else 0
        val cova = if (mancha(x, y, 16, 9) > 150) -26 else 0
        val base = 128 + tom + chanfro(x - x0 - 2, y % 32 - 2, x1 - 1 - x, 31 - y % 32) + cova + ruido(x, y, 7)
        return if (mofo == 1) cor(base - 54, base - 6, base - 62) else cor(base, base + 2, base + 5)
    }

    private fun tijolo(x: Int, y: Int): Int {
        val fila = y / 16
        val xd = (x + if (fila % 2 == 0) 0 else 16) % 32
        val yd = y % 16
        val n = ruido(x, y, 12)
        if (xd < 2 || yd < 2) return cor(150 + n / 2, 142 + n / 2, 130 + n / 2) // argamassa
        val peca = ruido((x + if (fila % 2 == 0) 0 else 16) / 32, fila, 20, 7)
        val queimado = ruido((x + if (fila % 2 == 0) 0 else 16) / 32, fila, 100, 9) > 80
        val suja = suave(x, y, 32, 14, 4) - (y - 64) / 14
        val cor0 = tom(if (queimado) cor(110, 58, 50) else cor(176, 82, 56), peca + n + suja + chanfro(xd - 2, yd - 2, 31 - xd, 15 - yd, 2))
        return if (mancha(x, y, 8, 3) > 200) tom(cor0, -22) else cor0
    }

    private fun madeira(x: Int, y: Int): Int {
        val tabua = x / 16
        val xd = x % 16
        if (xd < 1) return cor(52, 32, 20)
        val veio = (sin((y + tabua * 37) * 0.09 + suave(x, y, 32, 40, tabua) * 0.15 + xd * 0.55) * 9).toInt()
        val nozinho = if (ruido(x / 32, y / 32, 100, 17 + tabua) > 70) mancha(x, y, 32, 11 + tabua) else 0
        val base = 152 + ruido(tabua, 3, 18, 2) + veio + ruido(x, y / 7, 6, tabua) - (if (xd > 13) 14 else 0) + (if (xd in 1..2) 10 else 0)
        val c = cor(base, base * 2 / 3 + 4, base * 5 / 12 + 2)
        return if (nozinho > 90) tom(c, -(nozinho / 8)) else if (y % 64 in 2..3 && xd in 6..9) cor(70, 66, 62) else c
    }

    /** Placas de 64 x 32 desencontradas (cada fileira desloca meia placa), cada uma com o seu tom; furinhos de forma e escorrimento vertical. */
    private fun concreto(x: Int, y: Int): Int {
        val fila = y / 32
        val xo = (x + if (fila % 2 == 0) 0 else 32) % 128
        val xd = xo % 64
        val yd = y % 32
        val placa = xo / 64 + fila * 2
        if (xd < 2 || yd < 2) return cor(92 + ruido(x, y, 4), 92 + ruido(x, y, 4), 96)
        val escorre = if (ruido(xo / 3, 5, 100) > 40) yd * (60 + ruido(xo / 3, 6, 40)) / 32 else 0 // faixas verticais, mais escuras embaixo da placa
        val base = 154 + ruido(placa, 3, 16, 4) + suave(x, y, 32, 10, 1) + suave(x, y, 8, 6, 2) + ruido(x, y, 5) - escorre / 3
        val furo = ruido(x, y, 100, 9) > 96 && yd > 3
        return if (furo) cor(66, 66, 70) else cor(base, base + 1, base + 4)
    }

    private fun porta(x: Int, y: Int): Int {
        val n = ruido(x, y, 6)
        val borda = minOf(x, 127 - x, y, 127 - y)
        val veio = (sin(y * 0.12 + (x / 16) * 1.9) * 5).toInt()
        val painel = (x in 22..105 && (y in 14..58 || y in 70..114)) && (x in 26..101 && (y in 18..54 || y in 74..110))
        return when {
            (x - 100) * (x - 100) + (y - 66) * (y - 66) <= 28 -> cor(244 + n, 206 + n, 84 + n) // a maçaneta
            (x - 100) * (x - 100) + (y - 66) * (y - 66) <= 52 -> cor(60, 42, 20)
            borda < 6 -> cor(58 + n, 34 + n, 20 + n)
            y in 22..26 || y in 100..104 -> if (x < 20 || x > 108) cor(64, 62, 70) else cor(112 + veio + n, 66 + veio + n, 38 + n) // as dobradiças
            painel -> cor(92 + veio + n - (if (x < 30 || y < 22 || y in 70..74) 12 else 0), 54 + veio + n, 30 + n)
            x % 16 == 0 -> cor(70, 40, 24)
            else -> cor(124 + veio + n, 74 + veio + n, 42 + n)
        }
    }

    /** Telha de barro, mais escura e mais terracota que o tijolo: fileiras com a borda de baixo em arco (o arco deixa ver, em sombra, a fileira de baixo) e a cumeeira clara no alto. */
    private fun telha(x: Int, y: Int): Int {
        if (y < 8) return if (y < 5) tom(cor(232, 204, 168), ruido(x, y, 6) - y * 4) else cor(54, 24, 20) // a cumeeira e a sombra dela
        val fila = y / 16
        val ty = y % 16
        fun peca(f: Int, px: Int) = ruido((px + if (f % 2 == 0) 0 else 16) / 32, f, 16, 6)
        val tx = (x + if (fila % 2 == 0) 0 else 16) % 32
        val fundo = 9 + 7 * (256 - (tx - 16) * (tx - 16)) / 256
        val c = cor(132, 52, 38)
        if (ty > fundo) {
            val abaixo = (x + if ((fila + 1) % 2 == 0) 0 else 16) % 32
            return tom(c, peca(fila + 1, x) - 66 + ruido(x, y, 5) - (abaixo - 16).let { it * it } / 40)
        }
        return when {
            ty > fundo - 2 -> tom(c, peca(fila, x) - 48)
            ty < 2 -> tom(c, peca(fila, x) + 34)
            else -> tom(c, peca(fila, x) + ruido(x, y, 6) - ty * 2 + (if (tx in 12..20) 18 - abs(tx - 16) * 3 else 0))
        }
    }

    val todas: Map<String, IntArray> = mapOf(
        "pedra" to textura(::pedra),
        "tijolo" to textura(::tijolo),
        "madeira" to textura(::madeira),
        "concreto" to textura(::concreto),
        "porta" to textura(::porta),
        "telha" to textura(::telha),
    ) + Predios.paredes + TexturasDeFloresta.paredes + TexturasDeFornalha.paredes + TexturasDeCidade.paredes + TexturasDeGeleira.paredes + TexturasDeDeserto.paredes
}
