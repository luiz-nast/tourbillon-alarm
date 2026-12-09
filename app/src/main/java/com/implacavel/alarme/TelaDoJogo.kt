// A tela da atividade Game: uma SurfaceView que roda o motor ([Jogo]) numa thread só, escala o quadro de baixa resolução pra
// tela inteira e desenha por cima a mira, o HUD e os controles de toque. Em paisagem, pra dois polegares: andar à esquerda
// (direcional que nasce onde o dedo toca), virar arrastando a metade direita, atirar nos dois botões (um de cada lado, pra
// atirar com a mão que não vira) e a dificuldade no canto de cima. O serviço só recebe as mortes e se está andando ([AlarmeService.jogou]).
package com.implacavel.alarme

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.util.Log
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.createBitmap
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.implacavel.alarme.jogo.Dificuldade
import com.implacavel.alarme.jogo.DetectorDeMovimento
import com.implacavel.alarme.jogo.Entrada
import com.implacavel.alarme.jogo.Evento
import com.implacavel.alarme.jogo.Jogo
import java.util.concurrent.atomic.DoubleAdder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot

/** Só pelo cabo ([JogoPeloCabo]): o jogo joga sozinho (mira no inimigo mais perto e atira), pra testar sem mãos. */
@Volatile var pilotoDeTeste = false

/** A etapa Game: o jogo em tela cheia e em paisagem, com as barras do sistema escondidas; o que era antes volta ao sair. */
@Composable
fun EtapaJogo(partida: Partida) {
    val atividade = LocalActivity.current
    DisposableEffect(atividade) {
        atividade?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val barras = atividade?.let { WindowCompat.getInsetsController(it.window, it.window.decorView) }
        barras?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        barras?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            barras?.show(WindowInsetsCompat.Type.systemBars())
            atividade?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    AndroidView(
        factory = { ctx -> JogoView(ctx, partida.mortes, partida.meta) { mortes, andando -> AlarmeService.jogou(ctx, mortes, andando) } },
        modifier = Modifier.fillMaxSize(),
    )
}

/**
 * O jogo e os controles. [base] são as mortes que a corrente já tinha quando a tela abriu (o [Jogo] daqui começa do zero),
 * [meta] o que a etapa pede, e [aoJogar] recebe as mortes de tudo e se o jogador anda, a cada mudança.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
private class JogoView(ctx: Context, private val base: Int, private val meta: Int, private val aoJogar: (Int, Boolean) -> Unit) :
    SurfaceView(ctx), SurfaceHolder.Callback, Runnable {

    private val jogo = Jogo()
    private val detector = DetectorDeMovimento()
    private val sons = SonsDoJogo(ctx)
    private val dp = resources.displayMetrics.density
    private var thread: Thread? = null
    @Volatile private var rodando = false

    private var largura = 0 // do quadro de baixa resolução: a altura é fixa, a largura segue a proporção da tela, pra nada ficar esticado
    private var pixels = IntArray(0)
    private var quadro: Bitmap? = null

    // Toque (thread principal escreve, a do jogo lê)
    private enum class Papel { ANDAR, VIRAR, ATIRAR }
    private val papeis = mutableMapOf<Int, Papel>()
    @Volatile private var centroX = 0f
    @Volatile private var centroY = 0f
    @Volatile private var andarAtivo = false // um dedo no direcional: o desenho não olha o mapa de dedos, que é da thread principal
    @Volatile private var dificuldade = jogo.dificuldade // a thread do jogo aplica no começo do laço: o Jogo é só dela
    @Volatile private var andarX = 0.0
    @Volatile private var andarY = 0.0
    @Volatile private var atirando = 0 // quantos dedos nos botões de tiro
    private val giro = DoubleAdder() // o arrastar da direita, em radianos, até a thread do jogo gastar
    private val ultimoX = HashMap<Int, Float>()

    // O que a thread do jogo guarda entre quadros, pro desenho
    private var flashDoTiro = 0.0
    private var marcaDeAcerto = 0.0
    private var flashDoDano = 0.0
    private var vida = Jogo.VIDA_MAX
    private var voltandoEm = 0.0
    private var mortes = 0

    private val tinta = Paint(Paint.ANTI_ALIAS_FLAG)
    private val texto = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; setShadowLayer(4f, 0f, 2f, Color.BLACK) }
    private val semFiltro = Paint().apply { isFilterBitmap = false }
    private val botaoDificuldade = RectF()

    init {
        holder.addCallback(this)
    }

    override fun surfaceCreated(h: SurfaceHolder) = Unit

    override fun surfaceChanged(h: SurfaceHolder, formato: Int, w: Int, alturaTela: Int) {
        sair()
        largura = (ALTURA * w / alturaTela.toFloat()).toInt().coerceAtLeast(ALTURA)
        pixels = IntArray(largura * ALTURA)
        quadro = createBitmap(largura, ALTURA)
        val tamanhoDoBotao = 48 * dp
        botaoDificuldade.set(w - 20 * dp - 112 * dp, 14 * dp, w - 20 * dp, 14 * dp + tamanhoDoBotao)
        rodando = true
        thread = Thread(this, "jogo").also { it.start() }
    }

    override fun surfaceDestroyed(h: SurfaceHolder) = sair()

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        sons.soltar()
    }

    private fun sair() {
        rodando = false
        thread?.join()
        thread = null
    }

    /** O laço do jogo, no máximo 60 quadros por segundo; o tempo de cada passo é o real (no máximo 50 ms, pra um engasgo não atravessar parede). */
    override fun run() {
        val bitmap = quadro ?: return
        var antes = System.nanoTime()
        var desde = antes
        var quadros = 0
        var pendente = 0.0
        var andando = false
        var mortesAvisadas = -1
        var msMotor = 0.0
        var msTela = 0.0
        while (rodando) {
            val inicio = System.nanoTime()
            val dt = ((inicio - antes) / 1e9).coerceAtMost(0.05)
            antes = inicio
            jogo.dificuldade = dificuldade
            pendente += giro.sumThenReset()
            val virar = (pendente / (Jogo.GIRO * dt)).coerceIn(-1.0, 1.0).takeIf { dt > 0 } ?: 0.0
            pendente -= virar * Jogo.GIRO * dt
            val entrada = if (pilotoDeTeste) piloto() else Entrada(andarX, andarY, virar, atirando > 0)
            val estado = jogo.passo(dt, entrada)
            reagir(estado.eventos, dt)
            vida = estado.vida
            voltandoEm = estado.voltandoEm
            mortes = base + estado.mortes
            val agora = detector.passo(dt, jogo.x, jogo.y)
            if (mortes != mortesAvisadas || agora != andando) {
                mortesAvisadas = mortes
                andando = agora
                aoJogar(mortes, andando)
            }
            val t0 = System.nanoTime()
            jogo.renderizar(pixels, largura, ALTURA)
            bitmap.setPixels(pixels, 0, largura, 0, 0, largura, ALTURA)
            val t1 = System.nanoTime()
            desenhar(bitmap, estado.morto)
            msMotor += (t1 - t0) / 1e6; msTela += (System.nanoTime() - t1) / 1e6
            quadros++
            if (inicio - desde >= 5_000_000_000L) {
                Log.i(TAG, "Jogo: ${"%.1f".format(quadros * 1e9 / (inicio - desde))} quadros por segundo (motor ${"%.1f".format(msMotor / quadros)} ms, tela ${"%.1f".format(msTela / quadros)} ms por quadro)")
                desde = inicio
                quadros = 0
                msMotor = 0.0
                msTela = 0.0
            }
            val sobra = QUADRO_NS - (System.nanoTime() - inicio)
            if (sobra > 1_000_000) Thread.sleep(sobra / 1_000_000)
        }
    }

    private fun reagir(eventos: List<Evento>, dt: Double) {
        flashDoTiro -= dt
        marcaDeAcerto -= dt
        flashDoDano -= dt
        for (e in eventos) when (e) {
            Evento.TIRO -> { flashDoTiro = 0.07; sons.tiro() }
            Evento.ACERTO -> { marcaDeAcerto = 0.18; sons.acerto() }
            Evento.INIMIGO_MORREU -> sons.inimigoMorreu()
            Evento.DANO -> { flashDoDano = 0.3; sons.dano() }
            Evento.MORREU -> { flashDoDano = 0.6; sons.dano() }
            Evento.VOLTOU -> detector.reiniciar() // o salto até o ponto seguro não é andar
        }
    }

    /** O piloto do teste pelo cabo: vira pro inimigo mais perto e atira quando está na mira; sem inimigo, anda em arco. */
    private fun piloto(): Entrada {
        val alvo = jogo.inimigos.minByOrNull { hypot(it.x - jogo.x, it.y - jogo.y) } ?: return Entrada(andarY = 1.0, virar = 0.35)
        var erro = atan2(alvo.y - jogo.y, alvo.x - jogo.x) - jogo.angulo
        erro -= 2 * PI * floor((erro + PI) / (2 * PI))
        val distancia = hypot(alvo.x - jogo.x, alvo.y - jogo.y)
        return Entrada(andarY = if (distancia > 3) 1.0 else 0.0, virar = (erro * 4).coerceIn(-1.0, 1.0), atirar = abs(erro) < 0.06)
    }

    // ---- desenho

    private fun desenhar(bitmap: Bitmap, morto: Boolean) {
        val c = holder.lockHardwareCanvas() ?: return
        try {
            val w = c.width.toFloat()
            val h = c.height.toFloat()
            c.drawBitmap(bitmap, null, Rect(0, 0, c.width, c.height), semFiltro)
            if (flashDoTiro > 0) pintar(c, 0x33FFE08A, w, h)
            if (flashDoDano > 0) pintar(c, (0x88 * (flashDoDano / 0.3).coerceAtMost(1.0)).toInt() shl 24 or 0xCC0000, w, h)
            if (morto) pintar(c, 0xAA300000.toInt(), w, h)
            if (!morto) mira(c, w / 2, h / 2) // a cruz cortaria o "Back in N s"
            hud(c, w, h, morto)
            controles(c, w, h)
        } finally {
            holder.unlockCanvasAndPost(c)
        }
    }

    private fun pintar(c: Canvas, cor: Int, w: Float, h: Float) {
        tinta.style = Paint.Style.FILL
        tinta.color = cor
        c.drawRect(0f, 0f, w, h, tinta)
    }

    /** Uma cruz branca com borda preta (aparece em qualquer fundo), que fica vermelha e maior quando o tiro acerta. */
    private fun mira(c: Canvas, x: Float, y: Float) {
        val acertou = marcaDeAcerto > 0
        val folga = (if (acertou) 12 else 7) * dp
        val ponta = (if (acertou) 28 else 20) * dp
        for ((largura, cor) in listOf(5 * dp to Color.BLACK, 2.5f * dp to if (acertou) Color.rgb(255, 60, 60) else Color.WHITE)) {
            tinta.style = Paint.Style.STROKE
            tinta.strokeWidth = largura
            tinta.color = cor
            c.drawLine(x - ponta, y, x - folga, y, tinta)
            c.drawLine(x + folga, y, x + ponta, y, tinta)
            c.drawLine(x, y - ponta, x, y - folga, tinta)
            c.drawLine(x, y + folga, x, y + ponta, tinta)
        }
    }

    private fun hud(c: Canvas, w: Float, h: Float, morto: Boolean) {
        texto.textAlign = Paint.Align.LEFT
        texto.color = Color.WHITE
        texto.textSize = 30 * dp
        c.drawText("$mortes / $meta", 24 * dp, 48 * dp, texto)
        // Vida: barra que vai do verde ao vermelho
        val fracao = vida / Jogo.VIDA_MAX.toFloat()
        val barra = RectF(24 * dp, 60 * dp, 24 * dp + 160 * dp, 74 * dp)
        tinta.style = Paint.Style.FILL
        tinta.color = 0x99000000.toInt()
        c.drawRoundRect(barra, 7 * dp, 7 * dp, tinta)
        tinta.color = Color.rgb((255 * (1 - fracao)).toInt().coerceAtLeast(60), (220 * fracao).toInt().coerceAtLeast(40), 40)
        c.drawRoundRect(RectF(barra.left, barra.top, barra.left + barra.width() * fracao, barra.bottom), 7 * dp, 7 * dp, tinta)
        // Dificuldade
        tinta.color = 0xAA1E1A2E.toInt()
        c.drawRoundRect(botaoDificuldade, 24 * dp, 24 * dp, tinta)
        texto.textAlign = Paint.Align.CENTER
        texto.textSize = 18 * dp
        c.drawText(jogo.dificuldade.name, botaoDificuldade.centerX(), botaoDificuldade.centerY() + 6.5f * dp, texto)
        if (morto) {
            texto.textSize = 44 * dp
            c.drawText("You died", w / 2, h * 0.4f, texto)
            texto.textSize = 26 * dp
            c.drawText("Back in ${ceil(voltandoEm).toInt()} s", w / 2, h * 0.4f + 40 * dp, texto)
        }
    }

    private fun controles(c: Canvas, w: Float, h: Float) {
        tinta.style = Paint.Style.FILL
        val ativo = andarAtivo
        val (cx, cy) = if (ativo) centroX to centroY else (120 * dp) to (h - 110 * dp)
        tinta.color = if (ativo) 0x55FFFFFF else 0x22FFFFFF
        c.drawCircle(cx, cy, RAIO_DO_DIRECIONAL * dp, tinta)
        tinta.color = if (ativo) 0xAAFFFFFF.toInt() else 0x44FFFFFF
        c.drawCircle(cx + (if (ativo) andarX else 0.0).toFloat() * RAIO_DO_DIRECIONAL * dp, cy - (if (ativo) andarY else 0.0).toFloat() * RAIO_DO_DIRECIONAL * dp, 30 * dp, tinta)
        for (b in botoesDeTiro(w, h)) {
            tinta.color = if (atirando > 0) 0xCCFF5A3C.toInt() else 0x88FF5A3C.toInt()
            c.drawCircle(b.x, b.y, RAIO_DO_TIRO * dp, tinta)
            texto.textSize = 20 * dp
            texto.textAlign = Paint.Align.CENTER
            c.drawText("FIRE", b.x, b.y + 7 * dp, texto)
        }
    }

    private fun botoesDeTiro(w: Float, h: Float) = listOf(PointF(w - 96 * dp, h - 96 * dp), PointF(72 * dp, h * 0.32f))

    // ---- toque

    private fun noTiro(x: Float, y: Float) = botoesDeTiro(width.toFloat(), height.toFloat()).any { hypot(x - it.x, y - it.y) <= (RAIO_DO_TIRO + 8) * dp }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                val id = e.getPointerId(i)
                val x = e.getX(i)
                val y = e.getY(i)
                when {
                    noTiro(x, y) -> { papeis[id] = Papel.ATIRAR; atirando++ }
                    botaoDificuldade.contains(x, y) -> trocarDificuldade()
                    x < width * 0.45f -> { papeis[id] = Papel.ANDAR; centroX = x; centroY = y; andarAtivo = true }
                    else -> { papeis[id] = Papel.VIRAR; ultimoX[id] = x }
                }
            }
            MotionEvent.ACTION_MOVE -> for (i in 0 until e.pointerCount) {
                val id = e.getPointerId(i)
                when (papeis[id]) {
                    Papel.ANDAR -> {
                        val dx = (e.getX(i) - centroX) / (RAIO_DO_DIRECIONAL * dp)
                        val dy = (centroY - e.getY(i)) / (RAIO_DO_DIRECIONAL * dp)
                        val tamanho = hypot(dx, dy).coerceAtLeast(1f)
                        andarX = (dx / tamanho).toDouble()
                        andarY = (dy / tamanho).toDouble()
                    }
                    Papel.VIRAR -> {
                        giro.add((e.getX(i) - (ultimoX[id] ?: e.getX(i))).toDouble() / width * RAD_POR_TELA)
                        ultimoX[id] = e.getX(i)
                    }
                    else -> Unit
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                val id = e.getPointerId(e.actionIndex)
                when (papeis.remove(id)) {
                    Papel.ANDAR -> { andarX = 0.0; andarY = 0.0; andarAtivo = false }
                    Papel.ATIRAR -> atirando--
                    else -> Unit
                }
                ultimoX.remove(id)
                if (e.actionMasked == MotionEvent.ACTION_CANCEL) { papeis.clear(); atirando = 0; andarX = 0.0; andarY = 0.0; andarAtivo = false }
            }
        }
        return true
    }

    private fun trocarDificuldade() {
        val todas = Dificuldade.entries
        dificuldade = todas[(dificuldade.ordinal + 1) % todas.size]
        Log.i(TAG, "Jogo: dificuldade $dificuldade")
    }

    private companion object {
        const val ALTURA = 180
        const val QUADRO_NS = 1_000_000_000L / 60
        const val RAIO_DO_DIRECIONAL = 56f
        const val RAIO_DO_TIRO = 44f
        /** Arrastar a largura da tela inteira vira esta volta, em radianos: a metade da tela vira 143 graus. */
        const val RAD_POR_TELA = 5.0
    }
}
