package com.implacavel.alarme.jogo

/** Texturas 64x64 geradas por código (ARGB). Tudo original: tons de ferrugem, aço azulado e um bicho roxo. */
object Texturas {
    const val LADO = 64

    /** Índice 0 = parede tipo 1 (tijolo), 1 = tipo 2 (placa de aço). */
    val paredes: List<IntArray> = listOf(tijolo(), placa())
    val inimigo: IntArray = bicho()

    private fun cor(r: Int, g: Int, b: Int, a: Int = 255) = (a shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    /** Ruído fixo por pixel, -amp..amp, para a textura não parecer plástico. */
    private fun ruido(x: Int, y: Int, amp: Int): Int {
        var h = x * 374761393 + y * 668265263
        h = (h xor (h ushr 13)) * 1274126177
        return ((h xor (h ushr 16)) and 0xFF) * (2 * amp + 1) / 256 - amp
    }

    private fun tijolo() = IntArray(LADO * LADO) { i ->
        val x = i % LADO
        val y = i / LADO
        val deslocamento = if ((y / 8) % 2 == 0) 0 else 16
        val juntaV = (x + deslocamento) % 32 == 0
        val n = ruido(x, y, 14)
        if (y % 8 == 0 || juntaV) cor(66 + n / 2, 58 + n / 2, 54 + n / 2) else cor(158 + n, 66 + n, 44 + n)
    }

    private fun placa() = IntArray(LADO * LADO) { i ->
        val x = i % LADO
        val y = i / LADO
        val n = ruido(x, y, 8)
        val borda = x % 32 == 0 || y % 32 == 0 || x % 32 == 31 || y % 32 == 31
        val rebite = x % 32 in 3..5 && y % 32 in 3..5
        when {
            rebite -> cor(170 + n, 190 + n, 195 + n)
            borda -> cor(28 + n, 52 + n, 60 + n)
            else -> cor(56 + n, 100 + n, 112 + n)
        }
    }

    /** Corpo oval, cabeça redonda, dois olhos amarelos, boca e braços; o resto é transparente (alfa 0). */
    private fun bicho() = IntArray(LADO * LADO) { i ->
        val x = i % LADO
        val y = i / LADO
        fun elipse(cx: Int, cy: Int, rx: Int, ry: Int) = (x - cx) * (x - cx) * ry * ry + (y - cy) * (y - cy) * rx * rx <= rx * rx * ry * ry
        val n = ruido(x, y, 10)
        when {
            elipse(27, 15, 3, 3) || elipse(37, 15, 3, 3) -> cor(250, 220, 40)
            x in 27..37 && y in 21..23 -> cor(30, 10, 40)
            elipse(32, 16, 11, 11) -> cor(215 + n, 110 + n, 235 + n)
            elipse(32, 42, 16, 20) -> cor(180 + n, 80 + n, 215 + n)
            (x in 10..16 || x in 48..54) && y in 28..52 -> cor(200 + n, 95 + n, 225 + n)
            else -> 0
        }
    }
}
