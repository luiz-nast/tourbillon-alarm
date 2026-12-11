package com.implacavel.alarme.jogo.tela

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.implacavel.alarme.jogo.ARMAS
import com.implacavel.alarme.jogo.Arte
import com.implacavel.alarme.jogo.Partida
import com.implacavel.alarme.jogo.PoseDaArma
import com.implacavel.alarme.jogo.Render
import com.implacavel.alarme.jogo.SpritesDeArmas
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Desenha a arma na mão em resolução cheia (a arte tem [SpritesDeArmas.TAM] pixels e a tela a amplia suavizada), por cima do
 * quadro do render e embaixo do HUD: de lado, entrando pela direita de baixo e apontada para a mira, com ~66% da altura da tela,
 * balanço, recuo, troca e o clarão do cano (o formato de cada arma, do tamanho do coice dela). Também desenha, em resolução cheia e
 * sem pixels grandes, o que é traço e não sprite: o jato de fogo contínuo do Lança-chamas e o arco do Raio (a linha quebrada que
 * liga os bichos atingidos, projetados na tela). A pose vem pronta de [SpritesDeArmas.pose]; aqui só se obedece. Nada é alocado por quadro.
 */
class ArmaNaTela {
    private class Imagens(val arma: Bitmap, val vazia: Bitmap?, val flashes: List<Bitmap>)

    private val imagens = HashMap<Arte, Imagens>()
    private val pincel = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val area = RectF()
    private val pose = PoseDaArma()
    private val fogo = Paint(Paint.ANTI_ALIAS_FLAG)
    private val traco = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val lingua = Path().apply { // a língua de fogo, de comprimento 1 e meia-largura ~1: larga perto do bico, fina e curva na ponta
        moveTo(0f, -0.35f); cubicTo(0.3f, -1.1f, 0.75f, -0.7f, 1f, 0f); cubicTo(0.75f, 0.7f, 0.3f, 1.1f, 0f, 0.35f); close()
    }
    private val arco = Path()
    private val ponto = FloatArray(2)
    private val corte = FloatArray(2 * 8)

    init {
        Thread { ARMAS.forEach { it.arte } }.also { it.isDaemon = true }.start() // gera as artes antes de precisarem delas: sem engasgo no altar
    }

    fun desenhar(c: Canvas, w: Float, h: Float, p: Partida) {
        SpritesDeArmas.pose(p, pose)
        val arte = pose.arma.arte
        val img = imagens.getOrPut(arte) {
            Imagens(
                Bitmap.createBitmap(arte.pixels, SpritesDeArmas.TAM, SpritesDeArmas.TAM, Bitmap.Config.ARGB_8888),
                arte.vazia?.let { Bitmap.createBitmap(it, SpritesDeArmas.TAM, SpritesDeArmas.TAM, Bitmap.Config.ARGB_8888) },
                arte.flashes.map { Bitmap.createBitmap(it, FLASH, FLASH, Bitmap.Config.ARGB_8888) },
            )
        }
        val tam = h * TAMANHO
        val esquerda = w * BOCA_X - arte.bocaX * tam + (pose.dx * tam).toFloat()
        val topo = h - tam * 0.99f + (pose.dy * tam).toFloat()
        c.save()
        c.rotate(Math.toDegrees(pose.giro).toFloat(), esquerda + SpritesDeArmas.PIVO_X * tam, topo + SpritesDeArmas.PIVO_Y * tam)
        area.set(esquerda, topo, esquerda + tam, topo + tam)
        c.drawBitmap(if (pose.carregada) img.arma else img.vazia ?: img.arma, null, area, pincel)
        if (pose.flash > 0 && img.flashes.isEmpty()) {
            c.save()
            c.translate(esquerda + arte.bocaX * tam, topo + arte.bocaY * tam)
            c.rotate(Math.toDegrees(SpritesDeArmas.GIRO - PI / 2).toFloat()) // o eixo x do jato segue o cano
            jato(c, tam, (pose.flash * 2).toFloat().coerceAtMost(1f))
            c.restore()
        } else if (pose.flash > 0) {
            val quadro = img.flashes[((1 - pose.flash) * img.flashes.size).toInt().coerceAtMost(img.flashes.size - 1)]
            val k = tam * TAMANHO_DO_FLASH * (0.7f + 0.35f * pose.arma.coice.toFloat()) / FLASH
            c.save()
            c.translate(esquerda + arte.bocaX * tam, topo + arte.bocaY * tam)
            c.rotate(Math.toDegrees(SpritesDeArmas.GIRO - PI / 2).toFloat()) // o fogo sai pela boca, na direção do cano
            c.scale(k, k)
            c.drawBitmap(quadro, -FLASH_X, -FLASH / 2f, pincel)
            c.restore()
        } else if (pose.arma.id == "lanca-chamas") { // a chama piloto acesa no bico, com um brilho sem contorno
            c.save()
            c.translate(esquerda + arte.bocaX * tam, topo + arte.bocaY * tam)
            c.rotate(Math.toDegrees(SpritesDeArmas.GIRO - PI / 2).toFloat())
            val pulso = 1 + 0.1f * sin((System.nanoTime() / 1_000_000 % 100_000) / 100f)
            halo(c, tam * 0.06f, 0f, tam * 0.1f * pulso, 0xFF8A1E, 0.08f)
            for (k in intArrayOf(1, 3)) { // uma gota de fogo para fora do bico: laranja por fora, miolo claro
                fogo.color = CAMADAS[k]
                c.save()
                c.scale(tam * (0.13f - k * 0.025f) * pulso, tam * (0.05f - k * 0.01f) * pulso)
                c.drawPath(lingua, fogo)
                c.restore()
            }
            c.restore()
        }
        c.restore()
        val relampago = p.efeitos.relampago
        if (relampago.vivo) relampago(c, w, h, p, esquerda + arte.bocaX * tam, topo + arte.bocaY * tam)
    }

    /** Cor ARGB com o alfa trocado: `cor(0xFF6A14, 0.9f)`. */
    private fun cor(rgb: Int, alfa: Float) = ((alfa.coerceIn(0f, 1f) * 255).toInt() shl 24) or rgb

    /** Um número de 0 a 1 que muda com [a] e [b] (sem sorteio, sem alocar): o tremor do fogo e do raio. */
    private fun acaso(a: Int, b: Int): Float = sin(a * 12.9898f + b * 78.233f).let { it * 43758.547f - floor(it * 43758.547f) }

    /**
     * O jato do Lança-chamas, no eixo x que sai do bico (a origem), com [forca] 0..1: fumaça na ponta e sete línguas contínuas e
     * opacas, abertas em cone, cada uma em quatro camadas (vermelho, laranja, amarelo, núcleo quase branco) que tremem a cada quadro.
     */
    private fun jato(c: Canvas, tam: Float, forca: Float) {
        val agora = (System.nanoTime() / 1_000_000 % 100_000).toInt()
        val t = agora / 1000f
        val comp = tam * 0.8f * forca
        fogo.style = Paint.Style.FILL
        halo(c, tam * 0.01f, 0f, tam * 0.11f, 0xFF8A1E, 0.1f)
        for (i in 0 until LINGUAS) {
            val f = i / (LINGUAS - 1f) - 0.5f
            val a = f * 0.66f + (acaso(i, agora / 45) - 0.5f) * 0.1f
            val len = comp * (0.7f + 0.3f * acaso(i + 9, agora / 60)) * (1 - abs(f) * 0.4f)
            val larg = tam * 0.11f * (1 - abs(f) * 0.55f)
            c.save()
            c.rotate(Math.toDegrees(a.toDouble()).toFloat())
            for (k in 0 until CAMADAS.size) {
                val e = 1 - k * 0.24f
                fogo.color = CAMADAS[k]
                c.save()
                c.scale(len * e, larg * e)
                c.drawPath(lingua, fogo)
                c.restore()
            }
            c.restore()
        }
        for (i in 0 until 6) {
            val a = (i - 2.5f) * 0.08f + sin(t * 4 + i) * 0.04f
            val d = comp * (0.95f + 0.1f * ((i * 7 + agora / 90) % 5) / 4f) // nasce na ponta das línguas, num feixe estreito
            // Cada baforada nasce pequena, sobe (o "para cima" da tela, visto no eixo girado do cano) e se desfaz: um halo maior e mais fraco amolece a borda.
            val vida = ((agora / 7 + i * 61) % 100) / 100f
            val sobe = vida * tam * 0.07f
            val x = cos(a) * d + sobe * cos(SpritesDeArmas.GIRO).toFloat()
            val y = sin(a) * d - sobe * sin(SpritesDeArmas.GIRO).toFloat()
            val r = tam * (0.02f + 0.03f * acaso(i, 3)) * (1 + 1.2f * vida)
            fogo.color = cor(0x4A4440, 0.35f * (1 - vida)) // discos sobrepostos e deslocados, com o alfa subindo para o miolo: uma nuvem, não um alvo
            c.drawCircle(x - r * 0.5f, y + r * 0.3f, r * 1.5f, fogo)
            fogo.color = cor(0x5A5450, 0.5f * (1 - vida))
            c.drawCircle(x, y, r, fogo)
            fogo.color = cor(0x6A6460, 0.6f * (1 - vida))
            c.drawCircle(x + r * 0.6f, y - r * 0.4f, r * 0.6f, fogo)
        }
    }

    /** Um brilho sem contorno: cinco discos concêntricos e fracos, de [r] até o miolo, que se somam num degradê. */
    private fun halo(c: Canvas, x: Float, y: Float, r: Float, rgb: Int, alfa: Float) {
        fogo.style = Paint.Style.FILL
        fogo.color = cor(rgb, alfa)
        for (k in 0 until 5) c.drawCircle(x, y, r * (1 - k * 0.2f), fogo)
    }

    /**
     * O arco do Raio: do cano, projetado (`Render.paraTela`) por cada bicho atingido, numa linha quebrada que treme a cada quadro:
     * halo ciano, miolo azul-claro e núcleo branco, mais um brilho em cada ponto atingido. Some em 0,2 s.
     */
    private fun relampago(c: Canvas, w: Float, h: Float, p: Partida, boca: Float, bocaY: Float) {
        val r = p.efeitos.relampago
        corte[0] = boca; corte[1] = bocaY
        var n = 1
        for (i in 1 until r.n) {
            if (!Render.paraTela(p.jogador, r.x[i], r.y[i], ALTURA_DO_PEITO, w, h, ponto)) break
            corte[2 * n] = ponto[0]; corte[2 * n + 1] = ponto[1]; n++
        }
        val semente = (r.idade * 60).toInt()
        val dp = w / 800f
        arco.reset()
        arco.moveTo(corte[0], corte[1])
        for (i in 1 until n) {
            val dx = corte[2 * i] - corte[2 * i - 2]
            val dy = corte[2 * i + 1] - corte[2 * i - 1]
            val comp = hypot(dx, dy).coerceAtLeast(1f)
            val passos = (comp / (22 * dp)).toInt().coerceIn(3, 14)
            for (k in 1..passos) {
                val tremor = if (k == passos) 0f else (acaso(i * 31 + k, semente) - 0.5f) * 2f * minOf(comp * 0.09f, 18 * dp)
                arco.lineTo(corte[2 * i - 2] + dx * k / passos - dy / comp * tremor, corte[2 * i - 1] + dy * k / passos + dx / comp * tremor)
            }
        }
        val vida = 1f - r.fase.toFloat()
        for (k in 0 until 3) {
            traco.strokeWidth = LARGURA_DO_ARCO[k] * dp
            traco.color = cor(COR_DO_ARCO[k], ALFA_DO_ARCO[k] * vida)
            c.drawPath(arco, traco)
        }
        fogo.style = Paint.Style.FILL
        for (i in 1 until n) {
            fogo.color = cor(0x59C8FF, 0.35f * vida)
            c.drawCircle(corte[2 * i], corte[2 * i + 1], 30 * dp, fogo)
            fogo.color = cor(0xFFFFFF, 0.8f * vida)
            c.drawCircle(corte[2 * i], corte[2 * i + 1], 12 * dp, fogo)
        }
    }

    private companion object {
        const val LINGUAS = 7
        val CAMADAS = intArrayOf(0xE0D2281E.toInt(), 0xF0FF6A14.toInt(), 0xF5FFB41E.toInt(), 0xFFFFF2C8.toInt())
        /** O halo, o miolo e o núcleo do arco: largura (em dp de uma tela de 800), cor e alfa. */
        val LARGURA_DO_ARCO = floatArrayOf(26f, 11f, 4f)
        val COR_DO_ARCO = intArrayOf(0x3C9BFF, 0x59C8FF, 0xFFFFFF)
        val ALFA_DO_ARCO = floatArrayOf(0.35f, 0.9f, 1f)
        /** A altura, em células, do peito de um bicho: onde o arco o toca. */
        const val ALTURA_DO_PEITO = 0.45
        /** Lado do desenho, em fração da altura da tela. */
        const val TAMANHO = 0.66f
        /** Onde a boca do cano fica na tela, em fração da largura. */
        const val BOCA_X = 0.57f
        const val TAMANHO_DO_FLASH = 0.5f
        const val FLASH = 128
        const val FLASH_X = 16f
    }
}
