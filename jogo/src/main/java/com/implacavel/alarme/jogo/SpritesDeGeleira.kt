package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.Pintura.cor
import com.implacavel.alarme.jogo.Pintura.ruido
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Os sprites da Geleira: as peles de gelo dos bichos (a mesma [DesenhosDeBichos] com outra [Paleta]) e os objetos do tema
 * (pinheiros com neve, blocos de gelo, cristais, o pico, o farol, o mastro do navio...). Entram em [SpritesDeBichos.todas] e
 * [SpritesDeObjetos.todas] pelo id.
 */
object SpritesDeGeleira {
    /** As peles de gelo: azul-fundo e branco, com o olho vivo. O Espreita é quase branco: some na neve. */
    val peles: Map<String, Quadros> = mapOf(
        "rastejo-gelo" to Quadros(0.9, 0.85, DesenhosDeBichos.rastejo(Paleta(0x3A7EC4, 0xCFEAFA, 0xF4FBFF, 0xFFE24A))),
        "casco-gelo" to Quadros(1.3, 1.0, DesenhosDeBichos.casco(Paleta(0xA6D2EE, 0x25B7D2, 0x1F3E62, 0xFF7A3C))),
        "espreita-gelo" to Quadros(0.8, 1.05, DesenhosDeBichos.espreita(Paleta(0xE2ECF6, 0x9DB4CE, 0xFFFFFF, 0xFF3355))),
        "cuspidor-gelo" to Quadros(0.95, 1.0, DesenhosDeBichos.cuspidor(Paleta(0x3A4CB4, 0x7CFFF0, 0xC8E8FF, 0xFFF58A))),
        "chefe-gelo" to Quadros(1.9, 2.1, DesenhosDeBichos.chefe(Paleta(0x4A86D0, 0xE8F8FF, 0x7DFFB6, 0xFF4A6A, brilho = 0x8CF0FF))),
    )

    private fun pino(neve: Int) = Pincel().apply {
        sombra(32.0, 60.0, 22.0, 3.0)
        pintar(Forma.capsula(32.0, 50.0, 32.0, 61.0, 3.5, 3.5), 0x6B4A32)
        val verde = 0x1F6B58
        for ((topo, base, meia) in listOf(Triple(28.0, 56.0, 28.0), Triple(14.0, 42.0, 23.0), Triple(2.0, 28.0, 17.0))) {
            pintar(Forma.poligono(32.0, topo, 32 - meia, base, 32 + meia, base), verde)
            // a neve pesa no alto de cada nível e pinga em pontas na beira
            val h = (base - topo) * 0.55
            val m = meia * 0.55
            pintar(Forma.poligono(32.0, topo, 32 - m, topo + h, 32 - m * 0.4, topo + h - 3, 32.0, topo + h + 2, 32 + m * 0.4, topo + h - 3, 32 + m, topo + h), neve, liso = true, borda = false)
        }
    }.sprite(1.5, 3.0)

    private fun bloco() = Pincel().apply {
        sombra(32.0, 56.0, 24.0, 4.0)
        pintar(Forma.poligono(10.0, 24.0, 32.0, 10.0, 54.0, 24.0, 32.0, 36.0), 0xE6F6FF)           // o topo
        pintar(Forma.poligono(10.0, 24.0, 32.0, 36.0, 32.0, 58.0, 10.0, 46.0), 0x8CCBEC)             // a face da esquerda
        pintar(Forma.poligono(54.0, 24.0, 32.0, 36.0, 32.0, 58.0, 54.0, 46.0), 0x4C93C8)             // a face da direita
        risco(14.0, 30.0, 26.0, 38.0, 1.6, 0xFFFFFF); risco(14.0, 40.0, 22.0, 45.0, 1.2, 0xD8F2FF); risco(36.0, 48.0, 50.0, 40.0, 1.2, 0x9CD2F0); risco(24.0, 17.0, 40.0, 17.0, 1.4, 0xFFFFFF)
    }.sprite(0.9, 0.9)

    /** Um grupo de três prismas de cristal, o do meio mais alto. */
    private fun cristais(claro: Int, base: Int, escuro: Int) = Pincel().apply {
        sombra(32.0, 59.0, 22.0, 3.0)
        fun prisma(cx: Double, topo: Double, meia: Double, pe: Double, inclina: Double) {
            val ponta = cx + inclina
            pintar(Forma.poligono(ponta, topo, cx - meia, topo + meia * 1.1, cx - meia, pe - meia * 0.6, cx, pe), base)
            pintar(Forma.poligono(ponta, topo, cx + meia, topo + meia * 1.1, cx + meia, pe - meia * 0.6, cx, pe), escuro)
            risco(cx - meia * 0.45, topo + meia * 1.6, cx - meia * 0.45, pe - meia * 1.6, 1.4, claro)
        }
        prisma(18.0, 22.0, 8.0, 60.0, -3.0)
        prisma(46.0, 28.0, 8.0, 60.0, 4.0)
        prisma(32.0, 2.0, 11.0, 62.0, 1.0)
    }.sprite(0.95, 1.5)

    /** Uma agulha de rocha cinzenta, com a luz à esquerda, uma irmã menor e a ponta de cristal azul-claro. */
    private fun estalagmite() = Pincel().apply {
        sombra(32.0, 60.0, 22.0, 3.0)
        pintar(Forma.poligono(46.0, 22.0, 59.0, 60.0, 34.0, 60.0, 38.0, 40.0), 0x585662)
        pintar(Forma.poligono(30.0, 6.0, 42.0, 34.0, 52.0, 60.0, 10.0, 60.0, 20.0, 34.0), 0x75727E)
        pintar(Forma.poligono(30.0, 6.0, 20.0, 34.0, 10.0, 60.0, 28.0, 60.0), 0x9A97A4, liso = true, borda = false)
        pintar(Forma.poligono(30.0, 4.0, 24.0, 20.0, 31.0, 26.0, 37.0, 19.0), 0x7FE0F0)
        pintar(Forma.poligono(30.0, 4.0, 26.0, 16.0, 30.0, 18.0), 0xE4FAFF, liso = true, borda = false)
        pintar(Forma.poligono(14.0, 46.0, 10.0, 58.0, 18.0, 58.0), 0x7FE0F0); pintar(Forma.poligono(52.0, 48.0, 48.0, 58.0, 56.0, 58.0), 0xB48CF0)
    }.sprite(0.8, 1.5)

    private fun fogueira() = Pincel().apply {
        sombra(32.0, 58.0, 24.0, 4.0)
        risco(10.0, 54.0, 52.0, 46.0, 7.0, 0x5C3C28); risco(12.0, 46.0, 54.0, 55.0, 7.0, 0x4A2E1E)
        pintar(Forma.poligono(32.0, 4.0, 14.0, 44.0, 24.0, 54.0, 40.0, 54.0, 50.0, 44.0), 0xFF7A1C, liso = true, borda = false)
        pintar(Forma.poligono(32.0, 20.0, 22.0, 46.0, 28.0, 52.0, 36.0, 52.0, 42.0, 46.0), 0xFFC83C, liso = true, borda = false)
        pintar(Forma.poligono(32.0, 36.0, 28.0, 50.0, 36.0, 50.0), 0xFFF2A0, liso = true, borda = false)
    }.sprite(0.9, 1.0)

    private fun treno() = Pincel().apply {
        sombra(32.0, 56.0, 28.0, 4.0)
        risco(6.0, 52.0, 58.0, 52.0, 3.0, 0x3A2A22); risco(6.0, 52.0, 2.0, 44.0, 3.0, 0x3A2A22)
        pintar(Forma.poligono(10.0, 28.0, 54.0, 28.0, 56.0, 50.0, 8.0, 50.0), 0x9A6A44)
        pintar(Forma.poligono(14.0, 14.0, 34.0, 14.0, 36.0, 30.0, 12.0, 30.0), 0xC8A060)
        pintar(Forma.poligono(38.0, 18.0, 52.0, 18.0, 52.0, 30.0, 38.0, 30.0), 0x4C78A8)
        risco(10.0, 36.0, 54.0, 36.0, 1.4, 0x6A4630)
    }.sprite(1.3, 0.8)

    private fun mastro() = Pincel().apply {
        pintar(Forma.capsula(32.0, 2.0, 32.0, 62.0, 2.8, 3.6), 0x6A4A34)
        risco(6.0, 14.0, 58.0, 14.0, 3.0, 0x5A3E2C)
        pintar(Forma.poligono(9.0, 16.0, 55.0, 16.0, 52.0, 34.0, 44.0, 40.0, 36.0, 33.0, 26.0, 40.0, 14.0, 33.0), 0xCFD6DC) // a vela rasgada, dura de geada
        risco(9.0, 16.0, 14.0, 33.0, 1.0, 0x8A949C); risco(30.0, 16.0, 36.0, 33.0, 1.0, 0x8A949C)
        risco(32.0, 2.0, 12.0, 52.0, 1.0, 0x8A7A6A); risco(32.0, 2.0, 52.0, 52.0, 1.0, 0x8A7A6A)
    }.sprite(1.5, 4.2)

    private fun antena() = Pincel().apply {
        sombra(32.0, 62.0, 18.0, 2.0)
        for (x in listOf(20.0, 44.0)) risco(x, 62.0, 32.0, 4.0, 2.2, 0x9AA4B0)
        for (y in listOf(16.0, 28.0, 40.0, 52.0)) risco(32 - (62 - y) / 58 * 12, y, 32 + (62 - y) / 58 * 12, y, 1.4, 0xC8D0D8)
        pintar(Forma.elipse(32.0, 8.0, 14.0, 6.0, -0.5), 0xE8EEF2)
        risco(32.0, 8.0, 40.0, -2.0, 1.6, 0xD84A3A)
    }.sprite(1.2, 3.6)

    private fun maquina() = Pincel().apply {
        sombra(32.0, 58.0, 24.0, 3.0)
        pintar(Forma.poligono(8.0, 12.0, 56.0, 12.0, 56.0, 58.0, 8.0, 58.0), 0xC4CED6)
        pintar(Forma.poligono(14.0, 18.0, 50.0, 18.0, 50.0, 34.0, 14.0, 34.0), 0x15302E, liso = true)
        risco(17.0, 22.0, 30.0, 22.0, 1.6, 0x6CFFB0); risco(17.0, 26.0, 40.0, 26.0, 1.6, 0x6CFFB0); risco(17.0, 30.0, 24.0, 30.0, 1.6, 0x6CFFB0)
        pintar(Forma.disco(20.0, 46.0, 4.0), 0xD84A3A); pintar(Forma.disco(34.0, 46.0, 4.0), 0xE8C040); pintar(Forma.disco(46.0, 46.0, 4.0), 0x40B070)
    }.sprite(0.9, 1.1)

    /** Um sólido de 128 x 128 desenhado por polígonos (do fundo para a frente), cada um com a luz da esquerda e o lado de lá mais escuro. */
    private class Gigante {
        val px = IntArray(128 * 128)

        fun dentro(v: DoubleArray, x: Double, y: Double): Boolean {
            var dentro = false
            var j = v.size / 2 - 1
            for (i in 0 until v.size / 2) {
                if ((v[2 * i + 1] > y) != (v[2 * j + 1] > y) && x < (v[2 * j] - v[2 * i]) * (y - v[2 * i + 1]) / (v[2 * j + 1] - v[2 * i + 1]) + v[2 * i]) dentro = !dentro
                j = i
            }
            return dentro
        }

        /** Pinta o polígono [v]: [claro] à esquerda de [eixo], [escuro] à direita, mais claro perto de [topo]. */
        fun forma(v: DoubleArray, eixo: Double, claro: Int, escuro: Int, topo: Int = 0) {
            val ys = (0 until v.size / 2).map { v[2 * it + 1] }
            val altura = (ys.max() - ys.min()).coerceAtLeast(1.0)
            for (y in 0 until 128) for (x in 0 until 128) {
                if (!dentro(v, x + 0.5, y + 0.5)) continue
                val borda = !dentro(v, x - 1.5, y + 0.5) || !dentro(v, x + 2.5, y + 0.5) || !dentro(v, x + 0.5, y - 1.5)
                val base = if (x + 0.5 < eixo) claro else escuro
                val t = (y - ys.min()) / altura
                px[y * 128 + x] = if (borda) Pintura.tom(base, -70) else {
                    val c = SpritesDeBichos.mistura(base, topo, (1 - t * 3).coerceIn(0.0, 1.0) * 0.55 - ((x + y) % 9 / 40.0) * (if (x + 0.5 < eixo) 0.0 else 1.0)).or(0xFF shl 24)
                    Pintura.tom(c, ruido(x, y, 7, 3))
                }
            }
        }

        fun sprite(larg: Double, alt: Double) = Sprite(px, larg, alt)
    }

    /** O pico de gelo, o marco: uma agulha de cristal azul-branco com as pontas acesas pelo verde da aurora. */
    private fun pico() = Gigante().apply {
        forma(doubleArrayOf(22.0, 40.0, 40.0, 70.0, 48.0, 127.0, 2.0, 127.0, 8.0, 76.0), 24.0, 0x7FB7E0, 0x3F78B4, 0x9CFFD0)
        forma(doubleArrayOf(104.0, 54.0, 122.0, 88.0, 126.0, 127.0, 84.0, 127.0, 90.0, 84.0), 100.0, 0x7FB7E0, 0x3F78B4, 0x9CFFD0)
        forma(doubleArrayOf(66.0, 1.0, 86.0, 38.0, 98.0, 127.0, 28.0, 127.0, 44.0, 44.0), 62.0, 0xA6D4F2, 0x5A96CC, 0xAFFFD8)
        forma(doubleArrayOf(48.0, 70.0, 68.0, 96.0, 78.0, 127.0, 32.0, 127.0), 54.0, 0xC8E8FA, 0x7EB6DE, 0xFFFFFF)
        forma(doubleArrayOf(80.0, 82.0, 96.0, 104.0, 100.0, 127.0, 70.0, 127.0), 82.0, 0xA6D4F2, 0x5A96CC, 0xFFFFFF)
    }.sprite(5.5, 7.5) // marco: mais alto que as copas, para o pico aparecer sobre os pinheiros

    /** O farol (2 x 6 células, mais alto que o pinheiro: é o marco do lugar): torre afunilada de faixas vermelhas e brancas, galeria, e a lanterna acesa sob o telhado vermelho. */
    private fun farol() = Gigante().apply {
        for (y in 38 until 128) for (x in 0 until 128) {
            val t = (y - 38) / 89.0
            val meia = 26 + 14 * t
            if (abs(x - 64.0) > meia) continue
            val borda = abs(x - 64.0) > meia - 1.5
            val faixa = ((y - 38) / 15) % 2 == 0
            val luz = 1.0 - (x - (64 - meia)) / (2 * meia) * 0.6
            val c = if (faixa) cor(240, 236, 226) else cor(190, 56, 50)
            px[y * 128 + x] = if (borda) cor(60, 40, 40) else Pintura.tom(c, ((luz - 0.7) * 90).toInt() + ruido(x, y, 7, 5))
        }
        forma(doubleArrayOf(34.0, 30.0, 94.0, 30.0, 96.0, 38.0, 32.0, 38.0), 64.0, 0x6A6E78, 0x3A3E48)        // a galeria
        forma(doubleArrayOf(44.0, 10.0, 84.0, 10.0, 86.0, 30.0, 42.0, 30.0), 64.0, 0xFFF0A0, 0xFFC840, 0xFFFFFF) // a lanterna acesa
        forma(doubleArrayOf(64.0, 0.0, 90.0, 10.0, 38.0, 10.0), 64.0, 0xC84438, 0x8A2A24)                       // o telhado
        for (x in 44..84 step 10) for (y in 10 until 30) if (px[y * 128 + x] != 0) px[y * 128 + x] = cor(120, 90, 40)
        for (y in 106 until 128) for (x in 58..70) px[y * 128 + x] = cor(70, 44, 30) // a porta
    }.sprite(2.0, 6.0)

    /** Uma cúpula de blocos de gelo (carreiras de tijolos, neve no topo) com a porta em arco: a despensa da praça ou o iglu da vila. */
    private fun cupula(larg: Double, alt: Double) = Gigante().apply {
        forma(DoubleArray(50) { i -> val a = Math.PI * (1 + i / 2 / 24.0); if (i % 2 == 0) 64 + 62 * cos(a) else 127 + 100 * sin(a) }, 64.0, 0xCFE8F8, 0x8CB8DC, 0xFFFFFF)
        for (y in 20 until 127) for (x in 0 until 128) {
            if (px[y * 128 + x] != 0 && (y % 14 == 0 || (x + (y / 14 % 2) * 14) % 28 == 0)) px[y * 128 + x] = Pintura.tom(px[y * 128 + x], -34)
        }
        for (y in 96 until 127) for (x in 50..78) if (y > 96 + (x - 64) * (x - 64) / 14) px[y * 128 + x] = cor(28, 38, 60) // a porta em arco
    }.sprite(larg, alt)

    private val CUSPE_GELO = DesenhosDeBichos.bolaDeLuz(0x38C8FF, 0xE8FAFF)

    val objetos: Map<String, Sprite> = mapOf(
        "pinheiro-neve" to pino(0xF2FAFF),
        "pinheiro-jovem" to Pincel().apply { pintar(Forma.capsula(32.0, 52.0, 32.0, 61.0, 3.0, 3.0), 0x6B4A32); pintar(Forma.poligono(32.0, 8.0, 10.0, 56.0, 54.0, 56.0), 0x2A7A62); pintar(Forma.poligono(32.0, 8.0, 22.0, 30.0, 42.0, 30.0), 0xF2FAFF, liso = true, borda = false) }.sprite(1.0, 1.7),
        "bloco-de-gelo" to bloco(),
        "cristal-ciano" to cristais(0xE8FFFF, 0x4CD6F0, 0x1C7FB0),
        "cristal-violeta" to cristais(0xF6E4FF, 0xB45CF0, 0x5C2CA8),
        "estalagmite" to estalagmite(),
        "fogueira-gelo" to fogueira(),
        "treno" to treno(),
        "iglu-pequeno" to cupula(2.0, 1.2),
        "iglu-cupula" to cupula(8.0, 4.1),
        "mastro" to mastro(),
        "antena" to antena(),
        "maquina-lab" to maquina(),
        "pico-de-gelo" to pico(),
        "farol-gelo" to farol(),
        "cuspe-gelo" to CUSPE_GELO,
    )
}
