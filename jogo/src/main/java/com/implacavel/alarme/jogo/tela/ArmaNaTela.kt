package com.implacavel.alarme.jogo.tela

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.implacavel.alarme.jogo.ARMAS
import com.implacavel.alarme.jogo.Arte
import com.implacavel.alarme.jogo.Partida
import com.implacavel.alarme.jogo.Pose
import com.implacavel.alarme.jogo.SpritesDeArmas
import kotlin.math.PI

/**
 * Desenha a arma na mão em resolução cheia (a arte tem [SpritesDeArmas.TAM] pixels e a tela a amplia suavizada), por cima do
 * quadro do render e embaixo do HUD: de lado, entrando pela direita de baixo e apontada para a mira, com ~66% da altura da tela,
 * balanço, recuo, troca e o clarão do cano (línguas de fogo, do tamanho do coice da arma). A pose vem pronta de
 * [SpritesDeArmas.pose]; aqui só se obedece. Nada é alocado por quadro.
 */
class ArmaNaTela {
    private class Imagens(val arma: Bitmap, val flashes: List<Bitmap>)

    private val imagens = HashMap<Arte, Imagens>()
    private val pincel = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val area = RectF()
    private val pose = Pose()

    init {
        Thread { ARMAS.forEach { it.arte } }.also { it.isDaemon = true }.start() // gera as artes antes de precisarem delas: sem engasgo no altar
    }

    fun desenhar(c: Canvas, w: Float, h: Float, p: Partida) {
        SpritesDeArmas.pose(p, pose)
        val arte = pose.arma.arte
        val img = imagens.getOrPut(arte) {
            Imagens(
                Bitmap.createBitmap(arte.pixels, SpritesDeArmas.TAM, SpritesDeArmas.TAM, Bitmap.Config.ARGB_8888),
                arte.flashes.map { Bitmap.createBitmap(it, FLASH, FLASH, Bitmap.Config.ARGB_8888) },
            )
        }
        val tam = h * TAMANHO
        val esquerda = w * BOCA_X - arte.bocaX * tam + (pose.dx * tam).toFloat()
        val topo = h - tam * 0.99f + (pose.dy * tam).toFloat()
        c.save()
        c.rotate(Math.toDegrees(pose.giro).toFloat(), esquerda + SpritesDeArmas.PIVO_X * tam, topo + SpritesDeArmas.PIVO_Y * tam)
        area.set(esquerda, topo, esquerda + tam, topo + tam)
        c.drawBitmap(img.arma, null, area, pincel)
        if (pose.flash > 0) {
            val quadro = img.flashes[((1 - pose.flash) * img.flashes.size).toInt().coerceAtMost(img.flashes.size - 1)]
            val k = tam * TAMANHO_DO_FLASH * (0.7f + 0.35f * pose.arma.coice.toFloat()) / FLASH
            c.save()
            c.translate(esquerda + arte.bocaX * tam, topo + arte.bocaY * tam)
            c.rotate(Math.toDegrees(SpritesDeArmas.GIRO - PI / 2).toFloat()) // o fogo sai pela boca, na direção do cano
            c.scale(k, k)
            c.drawBitmap(quadro, -FLASH_X, -FLASH / 2f, pincel)
            c.restore()
        }
        c.restore()
    }

    private companion object {
        /** Lado do desenho, em fração da altura da tela. */
        const val TAMANHO = 0.66f
        /** Onde a boca do cano fica na tela, em fração da largura. */
        const val BOCA_X = 0.57f
        const val TAMANHO_DO_FLASH = 0.5f
        const val FLASH = 128
        const val FLASH_X = 16f
    }
}
