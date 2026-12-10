package com.implacavel.alarme.jogo.tela

import kotlin.math.hypot

/** Um retângulo em pixels. Sem `android.graphics`, para o desenho ser testado na JVM. */
class Ret(val e: Float, val t: Float, val d: Float, val b: Float) {
    val cx get() = (e + d) / 2
    val cy get() = (t + b) / 2
    val larg get() = d - e
    val alt get() = b - t
    fun contem(x: Float, y: Float) = x in e..d && y in t..b
    fun cruza(o: Ret) = e < o.d && o.e < d && t < o.b && o.t < b
}

class Circulo(val x: Float, val y: Float, val r: Float) {
    fun contem(px: Float, py: Float, folga: Float = 0f) = hypot(px - x, py - y) <= r + folga
    val ret get() = Ret(x - r, y - r, x + r, y + r)
}

/**
 * Onde cada peça do HUD e dos controles fica numa tela de [w] x [h] px, com [dp] px por dp. [seguraE], [seguraD] e [seguraT] são os
 * recuos da área segura (o recorte da câmera): nada que se toca ou se lê entra neles. Os alvos de toque têm 48 dp ou mais.
 */
class Layout(val w: Float, val h: Float, val dp: Float, val seguraE: Float = 0f, val seguraD: Float = 0f, val seguraT: Float = 0f) {
    val margemE = seguraE + 24 * dp
    val margemD = seguraD + 24 * dp
    val faixa = Ret(0f, 0f, w, seguraT + 72 * dp)
    val topo = seguraT

    /** A dificuldade, sempre à mão: pílula de 112 x 48 dp, raio 28. */
    val dificuldade = Ret(w - margemD - 112 * dp, topo + 12 * dp, w - margemD, topo + 60 * dp)
    val vida = Ret(dificuldade.e - 24 * dp - 128 * dp, topo + 10 * dp, dificuldade.e - 24 * dp, topo + 62 * dp)

    /** A fita da bússola, no meio da faixa, entre as mortes e a vida. */
    val bussola: Ret = run {
        val livreE = margemE + 150 * dp + 16 * dp
        val livreD = vida.e - 16 * dp
        val larg = minOf(220 * dp, livreD - livreE)
        val e = (w / 2 - larg / 2).coerceIn(livreE, maxOf(livreE, livreD - larg))
        Ret(e, topo + 10 * dp, e + larg, topo + 62 * dp)
    }

    /** O tiro da direita (o polegar), o da esquerda (a mão que anda) e a área de toque dos dois. */
    val tiroD = Circulo(w - seguraD - 96 * dp, h - 96 * dp, 32 * dp)
    val tiroE = Circulo(seguraE + 72 * dp, maxOf(h * 0.32f, faixa.b + 52 * dp), 32 * dp)
    val alcanceDoTiro = 52 * dp

    /** A marca do arrastar que vira, ao lado do tiro. */
    val virar = Circulo(tiroD.x - 84 * dp, tiroD.y, 28 * dp)

    /** O botão DRIVE, em diagonal acima do "virar", longe do tiro. */
    val dirigir = Circulo(tiroD.x - 84 * dp, tiroD.y - 84 * dp, 32 * dp)

    /** O ícone da arma na mão, acima do tiro da direita. */
    val icone = Ret(tiroD.x - 28 * dp, tiroD.y - 132 * dp, tiroD.x + 28 * dp, tiroD.y - 76 * dp)

    /** A fileira com todas as armas, para a esquerda do ícone. */
    fun fileira(n: Int) = List(n) { i ->
        val d = icone.e - 4 * dp - (n - 1 - i) * 56 * dp
        Ret(d - 52 * dp, icone.t, d, icone.b)
    }

    /** O direcional que nasce onde o dedo toca: onde fica desenhado em repouso e o raio. */
    val direcional = Circulo(seguraE + 120 * dp, h - 110 * dp, 56 * dp)

    /** As duas cartas do altar, grandes, abaixo do título. */
    fun carta(i: Int): Ret {
        val e = maxOf(w * 0.1f, margemE)
        val d = minOf(w * 0.9f, w - margemD)
        val larg = (d - e - 24 * dp) / 2
        return Ret(e + i * (larg + 24 * dp), faixa.b + 64 * dp, e + i * (larg + 24 * dp) + larg, h - 40 * dp)
    }

    /** Todo alvo de toque do HUD (para os testes de tamanho e de área segura). */
    fun alvos(armas: Int = 8) = listOf(dificuldade, tiroD.ret, tiroE.ret, dirigir.ret, icone, carta(0), carta(1)) + fileira(armas)
}
