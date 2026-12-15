package com.implacavel.alarme.jogo.tela

import kotlin.math.hypot

/** Um retângulo em pixels. Sem `android.graphics`, para o desenho ser testado na JVM. */
class Ret(val e: Float, val t: Float, val d: Float, val b: Float) {
    val cx get() = (e + d) / 2
    val cy get() = (t + b) / 2
    val larg get() = d - e
    val alt get() = b - t
    fun contem(x: Float, y: Float) = x in e..d && y in t..b
}

/** Até 3 dígitos de vida cabem no texto do HUD; mais que isso (o gancho de teste dá um bilhão) aparece como "∞", para não passar da caixa. */
internal fun cabeNoTexto(vida: Int) = vida in 0..999

class Circulo(val x: Float, val y: Float, val r: Float) {
    fun contem(px: Float, py: Float, folga: Float = 0f) = hypot(px - x, py - y) <= r + folga
}

/**
 * Onde cada peça do HUD e dos controles fica numa tela de [w] x [h] px, com [dp] px por dp. [seguraE], [seguraD] e [seguraT] são os
 * recuos da área segura (o recorte da câmera): nada que se toca ou se lê entra neles. Os alvos de toque têm 48 dp ou mais.
 * [pe] é a altura (px) que o app reserva no pé, por cima do jogo (o popup do degrau e os botões do teste): as cartas do altar não descem até ela.
 */
class Layout(val w: Float, val h: Float, val dp: Float, val seguraE: Float = 0f, val seguraD: Float = 0f, val seguraT: Float = 0f, val pe: Float = 0f) {
    val margemE = seguraE + 24 * dp
    val margemD = seguraD + 24 * dp
    val faixa = Ret(0f, 0f, w, seguraT + 72 * dp)
    val topo = seguraT

    /** A dificuldade, sempre à mão: pílula de 112 x 48 dp, raio 28. */
    val dificuldade = Ret(w - margemD - 112 * dp, topo + 12 * dp, w - margemD, topo + 60 * dp)
    val vida = Ret(dificuldade.e - 28 * dp - 120 * dp, topo + 10 * dp, dificuldade.e - 28 * dp, topo + 62 * dp)

    /** O tiro da direita (o polegar), o da esquerda (a mão que anda) e a área de toque dos dois. */
    val tiroD = Circulo(w - seguraD - 96 * dp, h - 96 * dp, 32 * dp)
    val tiroE = Circulo(seguraE + 72 * dp, maxOf(h * 0.32f, faixa.b + 52 * dp), 32 * dp)
    val alcanceDoTiro = 52 * dp

    /** O minimapa: a pastilha de [LARGURA_DO_MINIMAPA] x [ALTURA_DO_MINIMAPA] dp, 8 dp abaixo da pastilha das mortes e à direita do tiro da esquerda (fora do alcance do toque, longe da mira e do direcional); o mapa em cima e o destino no rodapé dela. */
    val minimapa = Ret(tiroE.x + alcanceDoTiro + 8 * dp, topo + 72 * dp, tiroE.x + alcanceDoTiro + (8 + LARGURA_DO_MINIMAPA) * dp, topo + (72 + ALTURA_DO_MINIMAPA) * dp)

    /** A largura máxima do banner do nome do lugar, no centro: a 16 dp do minimapa dos dois lados. */
    val larguraDoNome = w - 2 * (minimapa.d + 16 * dp)

    /** A marca do arrastar que vira: só uma dica até o primeiro toque, acima da arma na mão (que ocupa o canto de baixo) e abaixo da faixa. */
    val virar = Circulo(tiroD.x - 84 * dp, tiroD.y - 160 * dp, 28 * dp)

    /** O botão DRIVE, a 24 dp do rótulo "Turn" da dica de virar (para ele não parecer o do volante), longe do tiro. */
    val dirigir = Circulo(tiroD.x - 84 * dp, tiroD.y - 56 * dp, 32 * dp)

    /** O ícone da arma na mão (sprite, nome e munição), acima do tiro da direita. */
    val icone = Ret(tiroD.x - 28 * dp, tiroD.y - 144 * dp, tiroD.x + 28 * dp, tiroD.y - 76 * dp)

    /**
     * A fileira com as outras armas, para a esquerda do ícone, em duas linhas (a caixa [k] é a k-ésima a partir dele): [NA_LINHA_DO_ICONE]
     * na altura do ícone, as demais numa linha sobre ela. Nenhuma cobre o meio da tela, onde fica a mira.
     */
    val fileira = Array(ARMAS_NA_FILEIRA) { k ->
        val acima = k >= NA_LINHA_DO_ICONE
        val d = icone.e - 4 * dp - (if (acima) k - NA_LINHA_DO_ICONE else k) * 56 * dp
        val t = if (acima) icone.t - 72 * dp else icone.t
        Ret(d - 52 * dp, t, d, t + icone.alt)
    }

    /** O direcional que nasce onde o dedo toca: onde fica desenhado em repouso e o raio. */
    val direcional = Circulo(seguraE + 120 * dp, h - 110 * dp, 56 * dp)

    /** As duas cartas do altar, grandes, abaixo do título. */
    val cartas = Array(2) { i ->
        val e = maxOf(w * 0.1f, margemE)
        val d = minOf(w * 0.9f, w - margemD)
        val larg = (d - e - 24 * dp) / 2
        Ret(e + i * (larg + 24 * dp), faixa.b + 40 * dp, e + i * (larg + 24 * dp) + larg, h - pe - 8 * dp)
    }

    companion object {
        /** Uma arma fica na mão, as outras vão para a fileira. */
        const val ARMAS_NA_FILEIRA = 7
        const val NA_LINHA_DO_ICONE = 3
        const val LARGURA_DO_MINIMAPA = 96
        const val ALTURA_DO_MINIMAPA = 112
    }
}
