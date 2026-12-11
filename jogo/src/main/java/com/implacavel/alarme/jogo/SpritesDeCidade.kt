package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.Pintura.L
import com.implacavel.alarme.jogo.Pintura.cor
import com.implacavel.alarme.jogo.Pintura.gerar
import com.implacavel.alarme.jogo.Pintura.ruido
import kotlin.math.abs
import kotlin.math.hypot

/** Os objetos da Cidade: o semáforo, o cone, a caçamba, o toldo do mercado, o totem do posto e a torre do marco (acesa e apagada, que a [RegraDaCidade] alterna). */
val OBJETOS_DA_CIDADE = listOf(
    Objeto("semaforo"), Objeto("cone"), Objeto("toldo"), Objeto("cacamba", barra = true), Objeto("totem-posto", barra = true),
    Objeto("torre-acesa", barra = true, marco = true), Objeto("torre-apagada", barra = true, marco = true),
)

/** Os sprites de [OBJETOS_DA_CIDADE]: 64 pontos, e a torre em 128 (alta e fina, ela é vista de longe). */
object SpritesDeCidade {
    private val CONTORNO = cor(24, 20, 28)

    /** Põe o contorno escuro em volta do que foi pintado, para o objeto se ler contra o fundo. */
    private fun contornado(lado: Int, f: (Int, Int) -> Int): IntArray {
        val base = gerar(lado, lado, f)
        return IntArray(base.size) { i ->
            val x = i % lado
            val y = i / lado
            fun opaco(a: Int, b: Int) = a in 0 until lado && b in 0 until lado && base[b * lado + a] != 0
            if (base[i] != 0) base[i] else if (opaco(x + 1, y) || opaco(x - 1, y) || opaco(x, y + 1) || opaco(x, y - 1)) CONTORNO else 0
        }
    }

    private fun aco(x: Int, y: Int, claro: Int = 0) = cor(88 + claro + ruido(x, y, 5), 94 + claro + ruido(x, y, 5), 104 + claro)

    private val semaforo = Sprite(contornado(L) { x, y ->
        when {
            x in 29..34 && y in 30..63 -> aco(x, y, (32 - x) * 3)
            x in 22..41 && y in 4..30 -> when {
                hypot(x - 32.0, y - 10.0) < 4 -> cor(255, 70, 52) // o vermelho aceso
                hypot(x - 32.0, y - 17.0) < 4 -> cor(98, 82, 30)
                hypot(x - 32.0, y - 24.0) < 4 -> cor(30, 84, 44)
                else -> cor(34 + ruido(x, y, 4), 34 + ruido(x, y, 4), 40)
            }
            else -> 0
        }
    }, 0.5, 2.4)

    private val cone = Sprite(contornado(L) { x, y ->
        val meio = abs(x - 32)
        when {
            y in 54..61 && meio < 22 -> cor(60, 60, 66)
            y in 8..54 && meio < 3 + (y - 8) * 14 / 46 -> if (y in 24..32 || y in 40..46) cor(240, 236, 226) else cor(238 + ruido(x, y, 6) / 2, 108 + ruido(x, y, 6), 30)
            else -> 0
        }
    }, 0.4, 0.5)

    private val cacamba = Sprite(contornado(L) { x, y ->
        val n = ruido(x, y, 7)
        when {
            y in 40..62 && x in 6..58 -> if (y in 48..50) cor(34, 66, 56) else cor(48 + n - (y - 40) / 2, 112 + n - (y - 40) / 2, 88 + n)
            y in 28..40 && x in 4..60 -> cor(40 + n, 92 + n, 74 + n) // a tampa, mais clara
            y in 36..39 && x in 4..60 -> cor(200 + n, 190 + n, 120)
            else -> 0
        }
    }, 1.4, 0.9)

    /** O toldo do mercado, verde e branco (a fachada é vermelha e branca), na altura da porta: uma faixa listrada de bico recortado, que as duas folhas somam. */
    private val toldo = Sprite(contornado(L) { x, y ->
        when {
            y in 5..16 -> if (x / 8 % 2 == 0) cor(28 + ruido(x, y, 4), 128, 70) else cor(244, 240, 230)
            y in 17..20 && x % 8 in 1..6 -> cor(20, 70 - (y - 17) * 6, 42) // o bico e a sombra dele
            else -> 0
        }
    }, 1.0, 1.6)

    private val totem = Sprite(contornado(L) { x, y ->
        when {
            x in 29..34 && y in 30..63 -> aco(x, y, 10)
            x in 10..53 && y in 2..32 -> when {
                y < 10 -> cor(214 + ruido(x, y, 4), 44, 38) // a faixa vermelha do alto
                y in 11..19 && x % 8 in 2..5 -> cor(250, 232, 130) // o preço, um risco por dígito
                y in 22..28 && x % 8 in 2..5 -> cor(250, 232, 130)
                else -> cor(24, 32 + ruido(x, y, 3), 60)
            }
            else -> 0
        }
    }, 1.0, 4.2)

    /** A torre: o fuste de concreto que afina para cima, o mirante com as janelas acesas e a antena, com o farol no alto ([acesa]: vermelho e branco com halo; apagada: brasa fraca). */
    private fun torre(acesa: Boolean): Sprite {
        val lado = 128
        return Sprite(contornado(lado) { x, y ->
            val meio = abs(x - 64)
            val n = ruido(x, y, 6)
            when {
                hypot(x - 64.0, y - 12.0) < 7 -> if (acesa) cor(255, 244, 232) else cor(110, 30, 28)
                acesa && hypot(x - 64.0, y - 12.0) < 16 -> if (hypot(x - 64.0, y - 12.0) < 12) cor(255, 40, 30) else cor(190, 30, 36) // o halo do farol aceso
                x in 61..67 && y in 12..40 -> if (y % 14 < 5) cor(230, 70, 60) else cor(210, 206, 198)
                y in 36..46 && meio < 28 - (46 - y) / 2 -> if (y in 39..42 && x % 6 < 4) cor(255, 200, 92) else cor(70 + n, 72 + n, 82 + n) // o mirante
                y in 46..52 && meio < 12 -> cor(96 + n, 98 + n, 108 + n)
                y in 52..127 && meio < 7 + (y - 52) * 15 / 75 -> {
                    val borda = meio >= 6 + (y - 52) * 15 / 75
                    when {
                        y >= 118 -> if (meio < 3 && y >= 121) cor(255, 214, 120) else cor(62 + n, 58 + n, 64 + n) // o embasamento, com a porta acesa
                        borda -> cor(84 + n, 82 + n, 80 + n)
                        y % 9 in 2..6 && x % 6 != 0 -> if (ruido(x / 6, y / 9, 100, 3) > -40) cor(255, 196 + n, 86) else cor(34 + n, 46 + n, 66 + n) // a faixa de janelas de cada andar: acesa ou escura
                        y % 9 == 7 -> cor(70 + n, 68 + n, 72 + n) // a laje do andar
                        else -> cor(132 + n - (x - 64) / 3, 128 + n - (x - 64) / 3, 122 + n - (x - 64) / 3)
                    }
                }
                else -> 0
            }
        }, 3.9, 14.0)
    }

    val todas: Map<String, Sprite> = mapOf(
        "semaforo" to semaforo, "cone" to cone, "toldo" to toldo, "cacamba" to cacamba, "totem-posto" to totem,
        "torre-acesa" to torre(true), "torre-apagada" to torre(false),
    )
}

/** A pele da Cidade: os mesmos desenhos, com cores que se destacam do concreto e das janelas âmbar (rosa-carne, ciano, laranja, ferrugem com faixa de aviso e, no chefe, tijolo em brasa). */
object PelesDaCidade {
    val todas: Map<String, Quadros> = mapOf(
        "rastejo-cidade" to Quadros(0.9, 0.85, DesenhosDeBichos.rastejo(Paleta(0xC8607A, 0xF0C6CC, 0x4A2A38, 0xFFE040))),
        "ligeiro-cidade" to Quadros(0.8, 0.8, DesenhosDeBichos.ligeiro(Paleta(0x28C8E0, 0xD8FAFF, 0xF4F0D0, 0xFF2A6A))),
        "cuspidor-cidade" to Quadros(0.95, 1.0, DesenhosDeBichos.cuspidor(Paleta(0xE8702A, 0xFFD56A, 0x7A2A10, 0x58F0FF))),
        "casco-cidade" to Quadros(1.3, 1.0, DesenhosDeBichos.casco(Paleta(0x8E6A4A, 0xF2C230, 0x2E2A30, 0xFF3040))),
        "chefe-cidade" to Quadros(1.9, 2.1, DesenhosDeBichos.chefe(Paleta(0xA83A1C, 0xFFB347, 0xFFE9B0, 0x40F0FF))),
    )
}
