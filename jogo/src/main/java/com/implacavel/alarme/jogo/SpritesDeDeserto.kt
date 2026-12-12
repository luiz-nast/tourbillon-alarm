package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.Forma.Companion.capsula
import com.implacavel.alarme.jogo.Forma.Companion.disco
import com.implacavel.alarme.jogo.Forma.Companion.elipse
import com.implacavel.alarme.jogo.Forma.Companion.poligono
import kotlin.math.cos
import kotlin.math.sin

/**
 * O que é só do Deserto: as peles dos bichos que moram nele (o mesmo desenho com a paleta do tema) e os sprites dos objetos
 * (cacto, palmeira, arbusto, coluna quebrada, tenda, ossos gigantes, o farol do marco). Pintados com o [Pincel] de pixel art, como os bichos.
 */
object SpritesDeDeserto {
    /** Quadros dos bichos do tema, por id (a chave de [Tema.peles]): a cor muda (bicho de areia não some na areia), a regra e a voz não. */
    val peles: Map<String, Quadros> = mapOf(
        "rastejo-deserto" to Quadros(0.9, 0.85, DesenhosDeBichos.rastejo(Paleta(0x6A2438, 0xE8B4A4, 0xF0E4C8, 0xFFE02A))),
        "ligeiro-deserto" to Quadros(0.8, 0.8, DesenhosDeBichos.ligeiro(Paleta(0x18B2B0, 0xC4F4E6, 0xF4F0D0, 0xFF3A2A))),
        "cuspidor-deserto" to Quadros(0.95, 1.0, DesenhosDeBichos.cuspidor(Paleta(0x3A4CC8, 0xF0D030, 0xA8C0FF, 0xFFF080))),
        "bolha-deserto" to Quadros(0.85, 0.85, DesenhosDeBichos.bolha(Paleta(0xD82C94, 0xFFC0E0, 0x501030, 0x201018)), DesenhosDeBichos.estouroDaBolha()),
        "chefe-deserto" to Quadros(1.9, 2.1, DesenhosDeBichos.chefe(Paleta(0x382C5C, 0xE8C8A0, 0x1ED0C0, 0xFFE040))),
    )

    private const val ARENITO = 0xD8B87C
    private const val OSSO = 0xEEE6CF
    private const val VERDE = 0x3E8A4C
    private const val MADEIRA = 0x8A5A34
    private const val LONA = 0xE8D8B0
    private val LUZ_DO_FAROL = setOf(0xFFF3B8, 0xFFFBE0)

    private fun desenhar(larg: Double, alt: Double, f: Pincel.() -> Unit) = Pincel().apply(f).sprite(larg, alt)

    /** Os pontos de um arco de elipse (centro, raios, de [a0] a [a1] em graus) ligados por cápsulas que afinam de [r0] a [r1]: costela, galho, chifre. */
    private fun Pincel.arco(cx: Double, cy: Double, rx: Double, ry: Double, a0: Double, a1: Double, r0: Double, r1: Double, cor: Int) {
        val n = 10
        for (i in 0 until n) {
            val t0 = Math.toRadians(a0 + (a1 - a0) * i / n)
            val t1 = Math.toRadians(a0 + (a1 - a0) * (i + 1) / n)
            pintar(capsula(cx + rx * cos(t0), cy + ry * sin(t0), cx + rx * cos(t1), cy + ry * sin(t1), r0 + (r1 - r0) * i / n, r0 + (r1 - r0) * (i + 1) / n), cor)
        }
    }

    /** Uma tenda de feira: gomos de lona de duas cores em volta do mastro, com a porta escura e uma flâmula. */
    private fun tenda(a: Int, b: Int) = desenhar(2.0, 2.0) {
        for (i in 0 until 6) {
            val x0 = 3.0 + i * 9.5
            pintar(poligono(32.0, 10.0, x0, 58.0, x0 + 9.5, 58.0), if (i % 2 == 0) a else b)
        }
        pintar(poligono(27.0, 58.0, 32.0, 38.0, 37.0, 58.0), 0x2A1A14, liso = true)
        risco(32.0, 12.0, 32.0, 1.0, 1.4, 0x5A3A20)
        pintar(poligono(32.0, 1.0, 44.0, 4.0, 32.0, 7.0), 0xD83A2A, liso = true)
    }

    val objetos: Map<String, Sprite> = mapOf(
        "cacto" to desenhar(0.9, 1.7) {
            pintar(capsula(32.0, 59.0, 32.0, 10.0, 7.5, 6.5), VERDE)
            pintar(capsula(32.0, 38.0, 16.0, 38.0, 4.0, 4.0), VERDE)
            pintar(capsula(16.0, 38.0, 16.0, 24.0, 4.0, 3.6), VERDE)
            pintar(capsula(32.0, 30.0, 48.0, 30.0, 4.0, 4.0), VERDE)
            pintar(capsula(48.0, 30.0, 48.0, 15.0, 4.0, 3.6), VERDE)
            for (x in listOf(29.0, 35.0)) risco(x, 52.0, x, 16.0, 1.0, 0x8CC48C)
            pintar(disco(32.0, 8.0, 3.2), 0xF05A9C, liso = true)
        },
        "palmeira" to desenhar(1.9, 3.0) {
            pintar(capsula(30.0, 62.0, 33.0, 40.0, 4.2, 3.4), 0x9C6C44)
            pintar(capsula(33.0, 40.0, 35.0, 24.0, 3.4, 2.8), 0x9C6C44)
            for (y in 28..58 step 6) risco(28.5 + (60 - y) * 0.1, y.toDouble(), 36.0 - (y - 28) * 0.1, y - 1.0, 1.0, 0x5C3C22)
            for ((x, y) in listOf(8.0 to 20.0, 12.0 to 8.0, 26.0 to 2.0, 46.0 to 3.0, 57.0 to 11.0, 60.0 to 24.0)) {
                pintar(capsula(35.0, 24.0, x, y, 2.6, 1.0), 0x2E8B4A)
                pintar(capsula(x, y, x + (x - 35) * 0.25, y + 9.0, 1.2, 0.6), 0x2E8B4A)
            }
            pintar(disco(33.0, 27.0, 2.2), 0x6A4426, liso = true)
            pintar(disco(38.0, 27.0, 2.2), 0x6A4426, liso = true)
        },
        "coluna-quebrada" to desenhar(1.1, 0.8) {
            pintar(poligono(16.0, 54.0, 18.0, 30.0, 23.0, 34.0, 28.0, 24.0, 34.0, 33.0, 38.0, 28.0, 41.0, 56.0), ARENITO)
            for (x in listOf(22.0, 28.0, 34.0)) risco(x, 38.0, x, 54.0, 1.0, 0xA88A58)
            pintar(elipse(50.0, 54.0, 11.0, 6.0), 0xC8A468)
            pintar(elipse(50.0, 52.0, 8.0, 3.0), 0xE4C890, liso = true)
        },
        "estatua" to desenhar(1.0, 2.0) {
            pintar(poligono(16.0, 48.0, 48.0, 48.0, 50.0, 61.0, 14.0, 61.0), 0xC8A468)
            pintar(poligono(22.0, 26.0, 42.0, 26.0, 44.0, 49.0, 20.0, 49.0), ARENITO)
            pintar(poligono(25.0, 11.0, 39.0, 11.0, 42.0, 27.0, 22.0, 27.0), ARENITO)
            pintar(poligono(25.0, 14.0, 22.0, 1.0, 31.0, 11.0), ARENITO)
            pintar(poligono(33.0, 11.0, 42.0, 1.0, 39.0, 14.0), ARENITO)
            pintar(poligono(31.0, 17.0, 31.0, 25.0, 50.0, 24.0), 0xC8A468)
            risco(23.0, 28.0, 41.0, 28.0, 3.0, 0x2AB5AB)
            pintar(disco(30.0, 18.0, 1.6), 0x1C1410, liso = true)
        },
        "tenda-vermelha" to tenda(0xC8322A, LONA),
        "tenda-azul" to tenda(0x1E78B4, LONA),
        "tenda-ocre" to tenda(0xD89A2A, 0x2AA39C),
        "banca" to desenhar(1.2, 1.0) {
            pintar(poligono(7.0, 24.0, 10.0, 24.0, 10.0, 40.0, 7.0, 40.0), MADEIRA, liso = true)
            pintar(poligono(54.0, 24.0, 57.0, 24.0, 57.0, 40.0, 54.0, 40.0), MADEIRA, liso = true)
            pintar(poligono(6.0, 36.0, 58.0, 36.0, 58.0, 58.0, 6.0, 58.0), MADEIRA)
            for ((i, c) in listOf(0xE0502A, 0xF0C030, 0x78B040, 0xE0502A, 0xF0C030).withIndex()) pintar(disco(14.0 + i * 9.0, 33.0, 4.2), c)
            for (i in 0 until 6) pintar(poligono(3.0 + i * 10.0, 10.0, 13.0 + i * 10.0, 10.0, 14.0 + i * 10.0, 24.0, 2.0 + i * 10.0, 24.0), if (i % 2 == 0) 0xC8322A else LONA)
        },
        "jarro" to desenhar(0.5, 0.7) {
            pintar(elipse(32.0, 40.0, 14.0, 17.0), 0xB5532E)
            pintar(elipse(32.0, 20.0, 6.0, 8.0), 0xB5532E)
            pintar(elipse(32.0, 12.0, 9.0, 3.0), 0xD0703E)
            risco(19.0, 38.0, 45.0, 38.0, 3.0, 0x2AB5AB)
        },
        "pedra" to desenhar(1.0, 0.8) {
            pintar(elipse(34.0, 40.0, 25.0, 19.0), 0xB48E5C)
            pintar(elipse(20.0, 46.0, 14.0, 12.0), 0xC8A468)
            risco(30.0, 30.0, 40.0, 44.0, 1.2, 0x7A5A38)
        },
        "costela" to desenhar(3.0, 3.4) {
            arco(32.0, 60.0, 28.0, 58.0, 180.0, 360.0, 5.0, 5.0, 0xC8BC9C)
            arco(32.0, 60.0, 21.0, 47.0, 180.0, 360.0, 4.6, 4.6, 0xDCD2B6)
            arco(32.0, 60.0, 14.0, 35.0, 180.0, 360.0, 4.2, 4.2, OSSO)
            for (x in listOf(4.0, 60.0, 11.0, 53.0, 18.0, 46.0)) pintar(elipse(x, 59.0, 4.5, 3.0), OSSO)
        },
        "cranio" to desenhar(3.4, 2.8) {
            arco(32.0, 30.0, 27.0, 20.0, 195.0, 255.0, 4.5, 2.0, OSSO)
            arco(32.0, 30.0, 27.0, 20.0, 285.0, 345.0, 2.0, 4.5, OSSO)
            pintar(elipse(32.0, 36.0, 22.0, 19.0), OSSO)
            pintar(poligono(17.0, 44.0, 47.0, 44.0, 43.0, 59.0, 21.0, 59.0), 0xDCD2B6)
            for (x in 24..40 step 4) risco(x.toDouble(), 50.0, x.toDouble(), 58.0, 1.0, 0x6A5A44)
            pintar(disco(22.0, 34.0, 6.0), 0x1C1410, liso = true)
            pintar(disco(42.0, 34.0, 6.0), 0x1C1410, liso = true)
            pintar(poligono(29.0, 42.0, 35.0, 42.0, 32.0, 48.0), 0x1C1410, liso = true)
        },
        "vertebra" to desenhar(0.9, 0.6) {
            pintar(elipse(20.0, 44.0, 14.0, 12.0), OSSO)
            pintar(elipse(46.0, 46.0, 14.0, 10.0), 0xDCD2B6)
            pintar(disco(20.0, 44.0, 4.0), 0x6A5A44, liso = true)
            pintar(poligono(18.0, 34.0, 22.0, 34.0, 20.0, 14.0), OSSO)
            pintar(poligono(44.0, 38.0, 48.0, 38.0, 46.0, 22.0), 0xDCD2B6)
        },
        "ossada" to desenhar(0.8, 0.35) {
            pintar(capsula(10.0, 44.0, 52.0, 52.0, 3.5, 3.5), OSSO)
            pintar(capsula(14.0, 54.0, 50.0, 40.0, 3.2, 3.2), 0xDCD2B6)
            pintar(disco(10.0, 44.0, 4.5), OSSO)
            pintar(disco(52.0, 52.0, 4.5), OSSO)
        },
        "arbusto" to desenhar(1.0, 0.8) {
            pintar(elipse(32.0, 42.0, 26.0, 18.0), 0x2F7A3A)
            pintar(elipse(21.0, 44.0, 16.0, 13.0), 0x3E8A4C)
            pintar(elipse(43.0, 40.0, 15.0, 13.0), 0x4C9A56)
            pintar(elipse(32.0, 31.0, 13.0, 10.0), 0x58A862)
            for ((x, y) in listOf(18.0 to 36.0, 44.0 to 34.0, 30.0 to 24.0, 36.0 to 46.0, 24.0 to 48.0)) pintar(disco(x, y, 2.4), 0xF05A9C, liso = true)
        },
        "poco-deserto" to desenhar(1.2, 1.1) {
            pintar(poligono(9.0, 36.0, 55.0, 36.0, 55.0, 58.0, 9.0, 58.0), 0xB8946A)
            for (y in listOf(44.0, 51.0)) risco(10.0, y, 54.0, y, 1.0, 0x7A5A38)
            pintar(elipse(32.0, 36.0, 23.0, 7.0), 0xC8A468)
            pintar(elipse(32.0, 36.0, 17.0, 4.5), 0x18505C, liso = true)
            pintar(poligono(11.0, 36.0, 14.0, 36.0, 14.0, 8.0, 11.0, 8.0), MADEIRA, liso = true)
            pintar(poligono(50.0, 36.0, 53.0, 36.0, 53.0, 8.0, 50.0, 8.0), MADEIRA, liso = true)
            pintar(poligono(8.0, 8.0, 56.0, 8.0, 56.0, 12.0, 8.0, 12.0), MADEIRA, liso = true)
            risco(32.0, 12.0, 32.0, 26.0, 1.0, 0x5A4630)
            pintar(elipse(32.0, 28.0, 4.0, 3.0), 0x6A4426)
        },
        "letreiro" to desenhar(1.4, 3.2) {
            pintar(poligono(30.0, 26.0, 34.0, 26.0, 34.0, 62.0, 30.0, 62.0), 0x6C5A50, liso = true)
            pintar(poligono(6.0, 3.0, 58.0, 3.0, 58.0, 27.0, 6.0, 27.0), 0xE8E0CC)
            pintar(poligono(6.0, 3.0, 58.0, 3.0, 58.0, 12.0, 6.0, 12.0), 0xB8402E, liso = true)
            for (x in 12..48 step 9) risco(x.toDouble(), 18.0, x + 5.0, 18.0, 2.0, 0x4A5060)
            risco(6.0, 14.0, 12.0, 27.0, 1.5, 0x8A5A38)
        },
        // O marco: a pirâmide quebrada (um triângulo largo e alto, que se lê como pirâmide de longe) com a torre do farol saindo do topo. A luz acesa lê-se de longe; a lanterna é o ponto mais claro do mapa. Com 6 de altura (as paredes do núcleo têm 4), o triângulo e a lanterna sobem acima delas e passam da faixa do HUD de 18 células para lá.
        "farol" to desenhar(9.0, 6.0) {
            pintar(poligono(1.0, 63.0, 63.0, 63.0, 38.0, 22.0, 26.0, 22.0), 0xE4D2A4)
            pintar(poligono(32.0, 22.0, 38.0, 22.0, 63.0, 63.0, 32.0, 63.0), 0xC0A672) // a face na sombra
            for (y in listOf(30.0, 38.0, 46.0, 54.0)) { val d = (y - 22) * 0.62; risco(26.0 - d, y, 38.0 + d, y, 1.0, 0x8C7248) } // os degraus
            pintar(poligono(25.0, 22.0, 39.0, 22.0, 39.0, 26.0, 25.0, 26.0), 0x6A4A32)
            pintar(disco(32.0, 12.0, 11.0), 0xFFF3B8, liso = true)
            pintar(poligono(28.0, 8.0, 36.0, 8.0, 36.0, 22.0, 28.0, 22.0), 0xFFFBE0, liso = true)
            pintar(poligono(24.0, 8.0, 32.0, 0.0, 40.0, 8.0), 0x6A4A32)
            for (x in listOf(28.0, 36.0)) risco(x, 8.0, x, 22.0, 0.8, 0x4A3A28)
            for (lado in listOf(-1.0, 1.0)) { // os raios da luz: um para o lado e dois na diagonal, de cada lado da lanterna
                risco(32 + lado * 13, 12.0, 32 + lado * 24, 12.0, 1.2, 0xFFF3B8)
                risco(32 + lado * 11, 5.0, 32 + lado * 19, 0.0, 1.2, 0xFFF3B8)
                risco(32 + lado * 11, 19.0, 32 + lado * 19, 24.0, 1.2, 0xFFF3B8)
            }
            for (i in pixels.indices) if (pixels[i] and 0xFFFFFF in LUZ_DO_FAROL) pixels[i] = pixels[i] and 0xFFFFFF or (Render.BRASA shl 24) // o vidro e os raios brilham: a luz e a névoa não os apagam
        },
    )
}
