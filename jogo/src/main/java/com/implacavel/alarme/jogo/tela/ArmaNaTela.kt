package com.implacavel.alarme.jogo.tela

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.implacavel.alarme.jogo.ARMAS
import com.implacavel.alarme.jogo.Arte
import com.implacavel.alarme.jogo.Partida
import com.implacavel.alarme.jogo.SpritesDeArmas
import kotlin.math.hypot

/**
 * Desenha a arma na mão em resolução cheia (a arte tem [SpritesDeArmas.TAM] pixels e a tela a amplia suavizada), por cima do
 * quadro do render e embaixo do HUD: um pouco à direita do centro, com ~42% da altura da tela, balanço, recuo, troca e o
 * flash do cano. A pose vem pronta de [SpritesDeArmas.pose]; aqui só se obedece.
 */
class ArmaNaTela {
    private val bitmaps = HashMap<Arte, Bitmap>()
    private val pincel = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val luz = Paint(Paint.ANTI_ALIAS_FLAG)
    private val area = RectF()

    init {
        Thread { ARMAS.forEach { it.arte } }.also { it.isDaemon = true }.start() // gera as artes antes de precisarem delas: sem engasgo no altar
    }

    fun desenhar(c: Canvas, w: Float, h: Float, p: Partida) {
        val pose = SpritesDeArmas.pose(p)
        val arte = pose.arma.arte
        val bitmap = bitmaps.getOrPut(arte) { Bitmap.createBitmap(arte.pixels, SpritesDeArmas.TAM, SpritesDeArmas.TAM, Bitmap.Config.ARGB_8888) }
        val tam = h * TAMANHO
        val boca = w * 0.5f + tam * 0.1f // onde o cano aparece na tela, no eixo x
        val esquerda = boca - arte.bocaX * tam + (pose.dx * tam).toFloat()
        val topo = h - tam * 0.99f + (pose.dy * tam).toFloat()
        c.save()
        c.rotate(Math.toDegrees(pose.giro).toFloat(), esquerda + tam * 0.58f, topo + tam)
        area.set(esquerda, topo, esquerda + tam, topo + tam)
        c.drawBitmap(bitmap, null, area, pincel)
        if (pose.flash > 0) flash(c, esquerda + arte.bocaX * tam, topo + arte.bocaY * tam, tam, pose.flash.toFloat(), arte.flash)
        c.restore()
    }

    /** O clarão do tiro na boca do cano: brilho redondo, miolo branco e quatro pontas. */
    private fun flash(c: Canvas, x: Float, y: Float, tam: Float, f: Float, cor: Int) {
        val r = tam * (0.1f + 0.14f * f)
        luz.shader = RadialGradient(x, y, r * 1.5f, intArrayOf(Color.argb(235, 255, 255, 240), cor and 0xFFFFFF or (200 shl 24), cor and 0xFFFFFF), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(x, y, r * 1.5f, luz)
        luz.shader = null
        luz.color = cor or 0xFF000000.toInt()
        luz.style = Paint.Style.STROKE
        luz.strokeWidth = tam * 0.012f
        for (a in 0 until 4) {
            val ang = a * Math.PI / 2 + 0.4
            c.drawLine(x, y, x + (Math.cos(ang) * r * 2.2).toFloat(), y + (Math.sin(ang) * r * 2.2).toFloat(), luz)
        }
        luz.style = Paint.Style.FILL
    }

    private companion object {
        /** Lado do desenho, em fração da altura da tela: a arma em si ocupa uns 42% dela. */
        const val TAMANHO = 0.43f
    }
}
