package com.implacavel.alarme.jogo

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * O que se vê de dentro do veículo, no lugar da arma: o capô (ou, no buggy, o focinho, o volante e a gaiola de tubos) embaixo,
 * as colunas e o teto do carro, e no painel duas barras, a vida do veículo e a velocidade. Tudo desenhado por código, direto no
 * quadro. O capô balança com o chão que passa e o veículo fumega (e pega fogo) quando está acabando.
 */
object Capo {
    fun desenhar(buf: IntArray, w: Int, h: Int, p: Partida) {
        val v = p.dirigindo ?: return
        val balanco = (sin(v.rodado * 5.0) * (v.velocidade / v.tipo.velocidade).coerceIn(0.0, 1.0) * h * 0.012).roundToInt()
        val topo = if (v.tipo === BUGGY) focinho(buf, w, h, v, balanco) else capo(buf, w, h, v, balanco)
        fumaca(buf, w, h, v, topo)
        painel(buf, w, h, v)
    }

    private fun misturar(buf: IntArray, w: Int, h: Int, x: Int, y: Int, cor: Int, alfa: Double) {
        if (x !in 0 until w || y !in 0 until h) return
        val i = y * w + x
        val f = (alfa * 256).toInt().coerceIn(0, 256)
        val a = buf[i]
        buf[i] = (255 shl 24) or ((((a shr 16) and 255) * (256 - f) + ((cor shr 16) and 255) * f) shr 8 shl 16) or
            ((((a shr 8) and 255) * (256 - f) + ((cor shr 8) and 255) * f) shr 8 shl 8) or (((a and 255) * (256 - f) + (cor and 255) * f) shr 8)
    }

    private fun tom(cor: Int, k: Double) = ((((cor shr 16) and 255) * k).toInt().coerceIn(0, 255) shl 16) or ((((cor shr 8) and 255) * k).toInt().coerceIn(0, 255) shl 8) or ((cor and 255) * k).toInt().coerceIn(0, 255)

    /** O capô do carro: um trapézio de tinta que sobe no meio, com brilho de céu, vinco e sombra nos cantos; colunas e teto em volta. Devolve o y do topo no meio. */
    private fun capo(buf: IntArray, w: Int, h: Int, v: VeiculoNoMapa, balanco: Int): Int {
        val meio = w / 2
        val topoMeio = (h * 0.73).toInt() + balanco
        for (x in 0 until w) {
            val dx = abs(x - meio) / (w / 2.0)
            val topo = topoMeio + (h * 0.13 * dx.pow(1.7)).toInt()
            for (y in topo until h) {
                val fundo = (y - topo) / (h - topo).coerceAtLeast(1).toDouble()
                val brilho = 1.15 - 0.55 * fundo - 0.5 * dx * dx + 0.35 * (1 - ((x - meio * 0.7) / (w * 0.14)).pow(2)).coerceAtLeast(0.0) * (1 - fundo)
                var k = brilho
                if (y - topo < 2) k += 0.5 // a borda do capô pega o céu
                val vinco = abs(abs(x - meio) - (w * 0.15 * (1 + fundo * 1.4))).let { it < 1.2 } || abs(x - meio) < 1
                if (vinco) k *= 0.7
                misturar(buf, w, h, x, y, tom(v.tipo.cor, k.coerceIn(0.2, 1.6)), 1.0)
            }
        }
        for (y in 0 until (h * 0.86).toInt()) {
            val e = 1 - y / (h * 0.86)
            val coluna = (w * (0.012 + 0.075 * e)).toInt()
            for (x in coluna - (w * 0.035).toInt() until coluna) { misturar(buf, w, h, x, y, 0x121216, 0.93); misturar(buf, w, h, w - 1 - x, y, 0x121216, 0.93) }
        }
        for (y in 0 until (h * 0.06).toInt()) for (x in 0 until w) misturar(buf, w, h, x, y, 0x101014, 0.95 - y * 0.95 / (h * 0.06))
        return topoMeio
    }

    /** O buggy: focinho estreito, volante e a gaiola de tubos. */
    private fun focinho(buf: IntArray, w: Int, h: Int, v: VeiculoNoMapa, balanco: Int): Int {
        val meio = w / 2
        val topoMeio = (h * 0.8).toInt() + balanco
        for (x in (meio - w * 0.34).toInt() until (meio + w * 0.34).toInt()) {
            val dx = abs(x - meio) / (w * 0.34)
            val topo = topoMeio + (h * 0.07 * dx.pow(2)).toInt()
            for (y in topo until h) {
                val k = 1.1 - 0.5 * ((y - topo) / (h - topo).coerceAtLeast(1).toDouble()) - 0.45 * dx * dx + (if (y - topo < 2) 0.45 else 0.0)
                misturar(buf, w, h, x, y, tom(v.tipo.cor, k.coerceIn(0.2, 1.5)), 1.0)
            }
        }
        // O volante: um aro grosso com raios, aparecendo por baixo
        val vx = meio.toDouble()
        val vy = h * 1.0
        val r = h * 0.2
        for (y in (vy - r - 3).toInt() until h) for (x in (vx - r - 3).toInt()..(vx + r + 3).toInt()) {
            val d = hypot(x - vx, y - vy)
            if (abs(d - r) < h * 0.014) misturar(buf, w, h, x, y, 0x0E0E12, 1.0)
            else if (abs(d - r) < h * 0.022) misturar(buf, w, h, x, y, 0x3C3C44, 0.8)
        }
        // A gaiola, fora do HUD: pilares colados nas bordas, a barra do teto no limite de cima e dois escoras curtas
        val tubo = h * 0.014
        for (lado in -1..1 step 2) tubo(buf, w, h, meio + lado * w * 0.495, h * 1.0, meio + lado * w * 0.49, 0.0, tubo * 1.3)
        tubo(buf, w, h, 0.0, 0.0, w.toDouble(), 0.0, tubo * 1.4)
        for (lado in -1..1 step 2) tubo(buf, w, h, meio + lado * w * 0.17, 0.0, meio + lado * w * 0.24, h * 0.3, tubo * 0.7)
        return topoMeio
    }

    /** Um tubo preto com a luz batendo de um lado, de (x0, y0) a (x1, y1), de [r] de meia largura. */
    private fun tubo(buf: IntArray, w: Int, h: Int, x0: Double, y0: Double, x1: Double, y1: Double, r: Double) {
        val dx = x1 - x0
        val dy = y1 - y0
        val len2 = dx * dx + dy * dy
        for (y in (minOf(y0, y1) - r - 1).toInt().coerceAtLeast(0)..(maxOf(y0, y1) + r + 1).toInt().coerceAtMost(h - 1)) {
            for (x in (minOf(x0, x1) - r - 1).toInt().coerceAtLeast(0)..(maxOf(x0, x1) + r + 1).toInt().coerceAtMost(w - 1)) {
                val t = (((x - x0) * dx + (y - y0) * dy) / len2).coerceIn(0.0, 1.0)
                val d = hypot(x - (x0 + t * dx), y - (y0 + t * dy))
                if (d < r) misturar(buf, w, h, x, y, if (d > r * 0.45 && (x - x0 - t * dx) < 0) 0x6C6C78 else 0x2C2C34, 1.0)
            }
        }
    }

    /** Fumaça cinza quando a vida cai abaixo de 40% e labaredas abaixo de 20%, saindo do capô. */
    private fun fumaca(buf: IntArray, w: Int, h: Int, v: VeiculoNoMapa, topo: Int) {
        val estado = v.vida / v.tipo.vida
        if (estado > 0.4) return
        val fogo = estado < 0.2
        for (k in 0 until 7) {
            val idade = ((v.tempo * 0.9 + k * 0.143) % 1.0)
            val cx = w / 2 + sin(v.tempo * 1.7 + k * 2.3) * w * 0.07 * (0.4 + idade)
            val cy = topo - idade * h * 0.28
            val r = h * (0.04 + 0.1 * idade)
            val cor = if (fogo && idade < 0.45) 0xFF8A1E else 0x5A5A60
            for (y in (cy - r).toInt()..(cy + r).toInt()) for (x in (cx - r).toInt()..(cx + r).toInt()) {
                val d = hypot(x - cx, y - cy) / r
                if (d < 1) misturar(buf, w, h, x, y, cor, (1 - d.pow(2)) * (1 - idade * 0.6))
            }
        }
    }

    /** No painel, embaixo: a vida do veículo à esquerda (verde que vira vermelho, com um carrinho de marca) e a velocidade à direita (ciano, com setas). */
    private fun painel(buf: IntArray, w: Int, h: Int, v: VeiculoNoMapa) {
        val larg = (w * 0.17).toInt()
        val esq = w / 2 - (w * 0.03).toInt() - larg
        val dir = w / 2 + (w * 0.03).toInt()
        for (y in (h * 0.925).toInt() until h) for (x in w / 2 - larg - (w * 0.075).toInt() until w / 2 + larg + (w * 0.075).toInt()) misturar(buf, w, h, x, y, 0x0C0C10, 0.92)
        val vida = (v.vida / v.tipo.vida).coerceIn(0.0, 1.0)
        barra(buf, w, h, esq, larg, vida, ((255 * (1 - vida)).toInt().coerceAtLeast(60) shl 16) or ((210 * vida).toInt().coerceAtLeast(40) shl 8) or 40)
        barra(buf, w, h, dir, larg, (v.velocidade / v.tipo.velocidade).coerceIn(0.0, 1.0), 0x30D0E8)
        val y1 = (h * 0.975).toInt()
        val u = ((y1 - (h * 0.945).toInt()) / 2).coerceAtLeast(2)
        // o carrinho: corpo, cabine e duas rodas
        val cx = esq - 5 * u
        for (y in y1 - 2 * u..y1) for (x in cx..cx + 4 * u) misturar(buf, w, h, x, y, 0xE8E8EC, 1.0)
        for (y in y1 - 3 * u until y1 - 2 * u) for (x in cx + u..cx + 3 * u) misturar(buf, w, h, x, y, 0xE8E8EC, 1.0)
        for (k in 0..1) for (y in y1 - u / 2..y1 + u / 2) for (dx in 0 until u) misturar(buf, w, h, cx + k * 3 * u + dx, y, 0x050507, 1.0)
        // as setas da velocidade: dois chevrons para a direita
        for (k in 0..1) for (i in 0..2 * u) {
            val x = dir + larg + 2 * u + k * 2 * u + minOf(i, 2 * u - i)
            misturar(buf, w, h, x, y1 - 3 * u + i, 0x30D0E8, 1.0)
        }
    }

    /** Uma barra de [larg] a partir de [x0], cheia até [frac], da [cor], com o fundo escuro. */
    private fun barra(buf: IntArray, w: Int, h: Int, x0: Int, larg: Int, frac: Double, cor: Int) {
        val y0 = (h * 0.945).toInt()
        val y1 = (h * 0.975).toInt()
        for (y in y0 - 1..y1 + 1) for (x in x0 - 1..x0 + larg) misturar(buf, w, h, x, y, 0x050507, 0.85)
        for (y in y0..y1) for (x in x0 until x0 + (larg * frac).toInt()) misturar(buf, w, h, x, y, tom(cor, if (y == y0) 1.3 else 1.0), 1.0)
    }
}
