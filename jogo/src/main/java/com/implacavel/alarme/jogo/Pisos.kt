package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.Pintura.cor
import com.implacavel.alarme.jogo.Pintura.mancha
import com.implacavel.alarme.jogo.Pintura.ruido
import com.implacavel.alarme.jogo.Pintura.suave
import com.implacavel.alarme.jogo.Pintura.textura
import com.implacavel.alarme.jogo.Pintura.tom
import kotlin.math.abs
import kotlin.math.sin

/** Texturas de piso (128 x 128, ladrilham) por nome, o que a legenda do mapa chama em `piso=` e `teto=`. Uma fatia nova acrescenta uma linha. */
object Pisos {
    private fun grama(x: Int, y: Int): Int {
        val lamina = if (ruido(x, y / 5, 100, 7) > 62) 16 else 0
        val n = suave(x, y, 32, 18, 1) + suave(x, y, 8, 10, 2) + ruido(x, y, 9)
        val flor = if (ruido(x / 32, y / 32, 100, 13) > 78) mancha(x, y, 32, 12) else 0
        val c = cor(70 + n / 2 + lamina / 2, 138 + n + lamina, 50 + n / 2)
        return if (flor > 238) cor(244, 240, 214) else c
    }

    private fun terra(x: Int, y: Int): Int {
        val n = suave(x, y, 32, 14, 1) + suave(x, y, 8, 8, 2) + ruido(x, y, 9)
        val seixo = mancha(x, y, 16, 5)
        val c = cor(140 + n, 104 + n, 70 + n)
        return if (seixo > 40) cor(116 + seixo / 7 + n / 2, 110 + seixo / 7 + n / 2, 100 + seixo / 8) else c
    }

    private fun caminho(x: Int, y: Int): Int {
        val fila = y / 16
        val xo = x + (fila % 2) * 16 // cada fileira desloca meia pedra
        val xd = xo % 32
        val yd = y % 16
        val peca = ruido(xo / 32 % 4, fila, 20, 3)
        val n = ruido(x, y, 7)
        val borda = minOf(xd, 31 - xd, yd, 15 - yd)
        return if (borda < 2) cor(112 + n, 100 + n, 84 + n) else tom(cor(206, 190, 154), peca + n + minOf(borda, 4) * 3 - 8)
    }

    private fun lava(x: Int, y: Int): Int {
        val r = abs(suave(x, y, 32, 100, 3)) + abs(suave(x, y, 16, 60, 4)) / 2
        val quente = 255 - (r * 6).coerceAtMost(255)
        val crosta = suave(x, y, 8, 12, 5) + ruido(x, y, 6)
        return if (quente > 120) cor(255, 120 + quente / 2, 20 + (quente - 120)) else cor(60 + crosta + quente / 3, 22 + crosta / 2, 16 + crosta / 3)
    }

    private fun asfaltoBase(x: Int, y: Int): Int {
        val n = suave(x, y, 32, 7, 1) + ruido(x, y, 8) + (if (mancha(x, y, 8, 4) > 190) 16 else 0)
        return cor(66 + n + suave(x, y, 64, 6, 7), 66 + n + suave(x, y, 64, 6, 7), 72 + n)
    }

    /** Asfalto com uma faixa de 6 pixels no meio (tracejada), na vertical ou na horizontal. */
    private fun faixa(x: Int, y: Int, vertical: Boolean): Int {
        val eixo = if (vertical) x else y
        val ao = if (vertical) y else x
        val tinta = abs(eixo - 64) < 3 && ao % 64 < 40
        return if (tinta) tom(cor(236, 226, 150), ruido(x, y, 12) - (if (mancha(x, y, 8, 6) > 200) 40 else 0)) else asfaltoBase(x, y)
    }

    private fun zebra(x: Int, y: Int) =
        if (x % 32 < 16 && ruido(x, y, 100, 3) > -95) tom(cor(232, 232, 228), ruido(x, y, 12) - suave(x, y, 16, 30, 8)) else asfaltoBase(x, y)

    private fun calcada(x: Int, y: Int): Int {
        val lx = x % 64
        val ly = y % 64
        val peca = ruido(x / 64, y / 64, 14, 3)
        val n = suave(x, y, 16, 8, 2) + ruido(x, y, 7)
        if (lx < 2 || ly < 2) return cor(96 + ruido(x, y, 4), 96 + ruido(x, y, 4), 98)
        val mancha1 = mancha(x, y, 32, 8) / 14
        return tom(cor(176, 174, 168), peca + n - mancha1 + minOf(minOf(lx - 2, ly - 2), 3) * 2 - 4)
    }

    private fun assoalho(x: Int, y: Int): Int {
        val tabua = y / 16
        val xd = (x + tabua * 47) % 128
        val yd = y % 16
        val peca = ruido(xd / 64 + tabua * 3, tabua, 18, 5)
        val veio = (sin(xd * 0.07 + tabua * 3.0 + suave(x, y, 32, 40, tabua) * 0.12) * 7).toInt()
        val emenda = xd % 64 < 1 || yd < 1
        val prego = (xd % 64 in 4..6 || xd % 64 in 58..60) && yd in 7..9
        val brilho = if (yd in 2..3) 8 else 0
        return when {
            emenda -> cor(118, 74, 44)
            prego -> cor(96, 66, 46)
            else -> tom(cor(176, 120, 72), peca + veio + brilho + ruido(x, y / 3, 6) - yd / 2)
        }
    }

    /** Ladrilhos de 16 pixels em xadrez, cada um com o seu tom e um bisel claro em cima e à esquerda; sem motivo, só o rejunte. */
    private fun azulejo(x: Int, y: Int): Int {
        val lx = x % 16
        val ly = y % 16
        val par = (x / 16 + y / 16) % 2 == 0
        if (lx == 0 || ly == 0) return cor(150 + ruido(x, y, 4), 150 + ruido(x, y, 4), 142)
        val peca = ruido(x / 16, y / 16, 5, 3)
        val bisel = if (lx < 3 || ly < 3) 10 else if (lx > 13 || ly > 13) -12 else 0
        val brilho = 8 - (lx + ly) / 4 + bisel + peca
        return if (par) tom(cor(226, 224, 212), brilho) else tom(cor(54, 132, 140), brilho)
    }

    private fun forro(x: Int, y: Int): Int {
        val viga = x % 64 < 4 || y % 64 < 4
        val n = suave(x, y, 32, 8, 1) + ruido(x, y, 6) + (if (mancha(x, y, 8, 12) > 190) -12 else 0) // furinhos da placa
        val mofo = mancha(x, y, 64, 9) / 30
        return if (viga) tom(cor(176, 160, 138), ruido(x, y, 6) + (if (x % 64 < 1 || y % 64 < 1) -14 else 0)) else tom(cor(208, 202, 188), n - mofo)
    }

    val todas: Map<String, IntArray> = mapOf(
        "grama" to textura(::grama),
        "terra" to textura(::terra),
        "caminho" to textura(::caminho),
        "lava" to textura(::lava),
        "asfalto" to textura(::asfaltoBase),
        "faixa" to textura { x, y -> faixa(x, y, vertical = true) },
        "faixa-h" to textura { x, y -> faixa(x, y, vertical = false) },
        "zebra" to textura(::zebra),
        "calcada" to textura(::calcada),
        "assoalho" to textura(::assoalho),
        "azulejo" to textura(::azulejo),
        "forro" to textura(::forro),
    ) + Predios.pisos + TexturasDeFloresta.pisos + TexturasDeFornalha.pisos + TexturasDeCidade.pisos + TexturasDeGeleira.pisos + TexturasDeDeserto.pisos
}
