package com.implacavel.alarme.jogo.tela

import android.annotation.SuppressLint
import android.content.Context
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
import com.implacavel.alarme.jogo.ARMAS
import com.implacavel.alarme.jogo.Bicho
import com.implacavel.alarme.jogo.Dificuldade
import com.implacavel.alarme.jogo.Entrada
import com.implacavel.alarme.jogo.Estado
import com.implacavel.alarme.jogo.Mapa
import com.implacavel.alarme.jogo.Medidor
import com.implacavel.alarme.jogo.Partida
import com.implacavel.alarme.jogo.Piloto
import com.implacavel.alarme.jogo.RASTEJO
import com.implacavel.alarme.jogo.Render
import com.implacavel.alarme.jogo.TipoDeEvento
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.DoubleAdder
import kotlin.math.ceil
import kotlin.math.hypot

/**
 * O jogo e os controles. [base] são as mortes que a corrente já tinha quando a tela abriu (a [Partida] conta a partir delas),
 * [meta] o que a etapa pede, [mapa] o id de um mapa de `mapas/` e [aoJogar] recebe as mortes de tudo e se o jogador anda, a
 * cada mudança. [piloto] liga o bot (só para teste), [dificuldade] vale a qualquer momento e [tag] é a do logcat.
 * [encerrar] para o laço e devolve as métricas da partida.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class TelaDoJogoNova(ctx: Context, base: Int, meta: Int, mapa: String, private val aoJogar: (Int, Boolean) -> Unit) :
    SurfaceView(ctx), SurfaceHolder.Callback, Runnable {

    @Volatile var piloto = false
    /** Teste: segura o tiro, como um dedo no FIRE. */
    @Volatile var atirarSempre = false
    /** Teste: congela o jogo (o desenho segue) quando passam tantos ms desde um tiro, para o print pegar o clarão; -1 desliga. */
    @Volatile var congelarMs = -1
    private var congelado = false
    @Volatile var dificuldade = Dificuldade.NORMAL
    var tag = "Jogo"

    private val partida = Partida(Mapa.carregar(mapa), meta, dificuldade, System.nanoTime(), base)
    private val medidor = Medidor(partida)
    private val pedidos = ConcurrentLinkedQueue<(Partida) -> Unit>() // o que outra thread pede à partida: só a do jogo mexe nela
    private val bot = Piloto()
    private var executor = Executors.newSingleThreadExecutor() // trocado em surfaceChanged: sair() o encerra, e a view pode voltar à janela
    private var render = Render(executor, NUCLEOS)
    private val sons = Sons()
    private val armaNaTela = ArmaNaTela()
    private val dp = resources.displayMetrics.density
    private var thread: Thread? = null
    @Volatile private var rodando = false

    private var largura = 0 // do quadro de baixa resolução: a altura é fixa, a largura segue a proporção da tela, pra nada ficar esticado
    private var pixels = IntArray(0)
    private var quadro: Bitmap? = null

    // Toque (a thread principal escreve, a do jogo lê)
    private enum class Papel { ANDAR, VIRAR, ATIRAR }
    private val papeis = mutableMapOf<Int, Papel>()
    @Volatile private var centroX = 0f
    @Volatile private var centroY = 0f
    @Volatile private var andarAtivo = false // um dedo no direcional: o desenho não olha o mapa de dedos, que é da thread principal
    @Volatile private var andarX = 0.0
    @Volatile private var andarY = 0.0
    @Volatile private var atirando = 0 // quantos dedos nos botões de tiro
    private val escolhida = AtomicInteger(-1) // a carta do altar tocada, até a thread do jogo gastar
    private val dirigir = AtomicBoolean(false)
    private val giro = DoubleAdder() // o arrastar da direita, em radianos, até a thread do jogo gastar
    private val ultimoX = HashMap<Int, Float>()

    // O que a thread do jogo guarda entre quadros, pro desenho
    @Volatile private var estado: Estado? = null
    private var flashDoTiro = 0.0
    private var marcaDeAcerto = 0.0
    private var flashDoDano = 0.0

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
        executor = Executors.newFixedThreadPool(NUCLEOS) { Thread(it, "faixa").apply { isDaemon = true } }
        render = Render(executor, NUCLEOS)
        largura = (ALTURA * w / alturaTela.toFloat()).toInt().coerceAtLeast(ALTURA)
        pixels = IntArray(largura * ALTURA)
        quadro = Bitmap.createBitmap(largura, ALTURA, Bitmap.Config.ARGB_8888)
        botaoDificuldade.set(w - 20 * dp - 112 * dp, 14 * dp, w - 20 * dp, 14 * dp + 48 * dp)
        rodando = true
        thread = Thread(this, "jogo").also { it.start() }
    }

    override fun surfaceDestroyed(h: SurfaceHolder) = sair()

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        sair()
        sons.soltar()
    }

    private fun sair() {
        rodando = false
        thread?.join()
        thread = null
        executor.shutdownNow()
    }

    /** Teste: quatro bichos parados à frente e vida sem fim, para ver o leque, a fila furada e o salto do raio. */
    fun cercar() {
        pedidos += { p ->
            p.jogador.vida = 1e9
            listOf(3.0 to 0.0, 4.5 to 0.9, 5.5 to -0.8, 7.0 to 0.3).forEach { (dx, dy) ->
                Bicho(RASTEJO, p.jogador.x + dx, p.jogador.y + dy).also { it.vida = 99; p.bichos += it; p.estados.atordoar(it, 999.0) }
            }
        }
    }

    /** Teste: dá a arma de [id] ao jogador (munição cheia) e a põe na mão. */
    fun darArma(id: String) { pedidos += { p -> ARMAS.first { it.id == id }.let(p::receber) } }

    fun encerrar(): String {
        sair()
        return medidor.resultado().toString()
    }

    /** O laço do jogo, no máximo 60 quadros por segundo; o tempo de cada passo é o real (no máximo 50 ms, pra um engasgo não atravessar parede). */
    override fun run() {
        val bitmap = quadro ?: return
        var antes = System.nanoTime()
        var desde = antes
        var quadros = 0
        var andando = false
        var mortesAvisadas = -1
        var msMotor = 0.0
        var msTela = 0.0
        while (rodando) {
            val inicio = System.nanoTime()
            val dt = ((inicio - antes) / 1e9).coerceAtMost(0.05)
            antes = inicio
            partida.dificuldade = dificuldade
            while (true) (pedidos.poll() ?: break)(partida)
            partida.jogador.angulo += giro.sumThenReset() // o arrastar vira 1:1, sem o limite do giro do piloto
            val entrada = if (piloto) bot.entrada(partida) else Entrada(andarX, andarY, 0.0, atirando > 0 || atirarSempre, dirigir.getAndSet(false), escolhida.getAndSet(-1))
            val e = if (congelado) estado!! else partida.passo(dt, entrada)
            if (!congelado) {
                estado = e
                medidor.passo(dt, e)
                reagir(e, dt)
                congelado = congelarMs >= 0 && partida.desdeOTiro < 1.0 && partida.desdeOTiro * 1000 >= congelarMs
            }
            val mortes = e.mortes
            if (mortes != mortesAvisadas || e.andando != andando) {
                mortesAvisadas = mortes
                andando = e.andando
                aoJogar(mortes, andando)
            }
            val t0 = System.nanoTime()
            render.renderizar(pixels, largura, ALTURA, partida)
            bitmap.setPixels(pixels, 0, largura, 0, 0, largura, ALTURA)
            val t1 = System.nanoTime()
            desenhar(bitmap, e)
            msMotor += (t1 - t0) / 1e6; msTela += (System.nanoTime() - t1) / 1e6
            quadros++
            if (inicio - desde >= 5_000_000_000L) {
                Log.i(tag, "Jogo: ${"%.1f".format(quadros * 1e9 / (inicio - desde))} quadros por segundo (motor ${"%.1f".format(msMotor / quadros)} ms, tela ${"%.1f".format(msTela / quadros)} ms por quadro)")
                desde = inicio
                quadros = 0
                msMotor = 0.0
                msTela = 0.0
            }
            val sobra = QUADRO_NS - (System.nanoTime() - inicio)
            if (sobra > 1_000_000) Thread.sleep(sobra / 1_000_000)
        }
    }

    private fun reagir(e: Estado, dt: Double) {
        flashDoTiro -= dt
        marcaDeAcerto -= dt
        flashDoDano -= dt
        for (ev in e.eventos) {
            sons.tocar(ev)
            when (ev.tipo) {
                TipoDeEvento.TIRO -> flashDoTiro = 0.07
                TipoDeEvento.ACERTO -> marcaDeAcerto = 0.18
                TipoDeEvento.DANO -> flashDoDano = 0.3
                TipoDeEvento.MORREU -> flashDoDano = 0.6
                else -> Unit
            }
        }
    }

    // ---- desenho

    private fun desenhar(bitmap: Bitmap, e: Estado) {
        val c = holder.lockHardwareCanvas() ?: return
        try {
            val w = c.width.toFloat()
            val h = c.height.toFloat()
            c.drawBitmap(bitmap, null, Rect(0, 0, c.width, c.height), semFiltro)
            armaNaTela.desenhar(c, w, h, partida)
            if (flashDoTiro > 0) pintar(c, 0x33FFE08A, w, h)
            if (flashDoDano > 0) pintar(c, (0x88 * (flashDoDano / 0.3).coerceAtMost(1.0)).toInt() shl 24 or 0xCC0000, w, h)
            if (e.morto) pintar(c, 0xAA300000.toInt(), w, h) else mira(c, w / 2, h / 2) // a cruz cortaria o "Back in N s"
            hud(c, w, h, e)
            controles(c, w, h, e)
            e.escolha?.let { cartas(c, w, h, it.map { m -> m.nome to m.custo }) }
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

    /** O HUD mínimo: mortes / meta, a barra de vida, a dificuldade e o "You died". O HUD bom é de uma fatia própria. */
    private fun hud(c: Canvas, w: Float, h: Float, e: Estado) {
        texto.textAlign = Paint.Align.LEFT
        texto.color = Color.WHITE
        texto.textSize = 30 * dp
        c.drawText("${e.mortes} / ${partida.meta}", 24 * dp, 48 * dp, texto)
        val fracao = (e.vida / e.vidaMax.toFloat()).coerceIn(0f, 1f)
        val barra = RectF(24 * dp, 60 * dp, 24 * dp + 160 * dp, 74 * dp)
        tinta.style = Paint.Style.FILL
        tinta.color = 0x99000000.toInt()
        c.drawRoundRect(barra, 7 * dp, 7 * dp, tinta)
        tinta.color = Color.rgb((255 * (1 - fracao)).toInt().coerceAtLeast(60), (220 * fracao).toInt().coerceAtLeast(40), 40)
        c.drawRoundRect(RectF(barra.left, barra.top, barra.left + barra.width() * fracao, barra.bottom), 7 * dp, 7 * dp, tinta)
        tinta.color = 0xAA1E1A2E.toInt()
        c.drawRoundRect(botaoDificuldade, 24 * dp, 24 * dp, tinta)
        texto.textAlign = Paint.Align.CENTER
        texto.textSize = 18 * dp
        c.drawText(partida.dificuldade.name, botaoDificuldade.centerX(), botaoDificuldade.centerY() + 6.5f * dp, texto)
        if (e.morto) {
            texto.textSize = 44 * dp
            c.drawText("You died", w / 2, h * 0.4f, texto)
            texto.textSize = 26 * dp
            c.drawText("Back in ${ceil(e.voltandoEm).toInt()} s", w / 2, h * 0.4f + 40 * dp, texto)
        }
    }

    private fun controles(c: Canvas, w: Float, h: Float, e: Estado) {
        tinta.style = Paint.Style.FILL
        val ativo = andarAtivo
        val (cx, cy) = if (ativo) centroX to centroY else (120 * dp) to (h - 110 * dp)
        tinta.color = if (ativo) 0x55FFFFFF else 0x22FFFFFF
        c.drawCircle(cx, cy, RAIO_DO_DIRECIONAL * dp, tinta)
        tinta.color = if (ativo) 0xAAFFFFFF.toInt() else 0x44FFFFFF
        c.drawCircle(cx + (if (ativo) andarX else 0.0).toFloat() * RAIO_DO_DIRECIONAL * dp, cy - (if (ativo) andarY else 0.0).toFloat() * RAIO_DO_DIRECIONAL * dp, 30 * dp, tinta)
        texto.textAlign = Paint.Align.CENTER
        texto.textSize = 20 * dp
        for (b in botoesDeTiro(w, h)) {
            tinta.color = if (atirando > 0) 0xCCFF5A3C.toInt() else 0x88FF5A3C.toInt()
            c.drawCircle(b.x, b.y, RAIO_DO_TIRO * dp, tinta)
            c.drawText("FIRE", b.x, b.y + 7 * dp, texto)
        }
        if (e.podeDirigir) {
            val b = botaoDirigir(w, h)
            tinta.color = 0xCC3C9AFF.toInt()
            c.drawCircle(b.x, b.y, RAIO_DO_TIRO * dp, tinta)
            c.drawText("DRIVE", b.x, b.y + 7 * dp, texto)
        }
    }

    /** As duas cartas do altar, grandes: nome e, em baixo, o custo. */
    private fun cartas(c: Canvas, w: Float, h: Float, cartas: List<Pair<String, String?>>) {
        texto.textAlign = Paint.Align.CENTER
        cartas.forEachIndexed { i, (nome, custo) ->
            val r = carta(i, w, h)
            tinta.style = Paint.Style.FILL
            tinta.color = 0xEE1E1A2E.toInt()
            c.drawRoundRect(r, 20 * dp, 20 * dp, tinta)
            texto.textSize = 20 * dp
            c.drawText(nome, r.centerX(), r.centerY(), texto)
            if (custo != null) {
                texto.textSize = 16 * dp
                c.drawText(custo, r.centerX(), r.bottom - 24 * dp, texto)
            }
        }
    }

    private fun carta(i: Int, w: Float, h: Float) = RectF(w * (0.1f + 0.42f * i), h * 0.25f, w * (0.48f + 0.42f * i), h * 0.75f)

    private fun botoesDeTiro(w: Float, h: Float) = listOf(PointF(w - 96 * dp, h - 96 * dp), PointF(72 * dp, h * 0.32f))

    private fun botaoDirigir(w: Float, h: Float) = PointF(w - 96 * dp, h - 210 * dp)

    // ---- toque

    private fun noTiro(x: Float, y: Float) = botoesDeTiro(width.toFloat(), height.toFloat()).any { hypot(x - it.x, y - it.y) <= (RAIO_DO_TIRO + 8) * dp }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                val id = e.getPointerId(i)
                val x = e.getX(i)
                val y = e.getY(i)
                val carta = estado?.escolha?.indices?.firstOrNull { carta(it, width.toFloat(), height.toFloat()).contains(x, y) }
                val drive = botaoDirigir(width.toFloat(), height.toFloat()).let { hypot(x - it.x, y - it.y) <= RAIO_DO_TIRO * dp }
                when {
                    carta != null -> escolhida.set(carta)
                    drive && estado?.podeDirigir == true -> dirigir.set(true)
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
        Log.i(tag, "Jogo: dificuldade $dificuldade")
    }

    private companion object {
        const val ALTURA = 180
        const val QUADRO_NS = 1_000_000_000L / 60
        val NUCLEOS = Runtime.getRuntime().availableProcessors().coerceIn(1, 6)
        const val RAIO_DO_DIRECIONAL = 56f
        const val RAIO_DO_TIRO = 44f
        /** Arrastar a largura da tela inteira vira esta volta, em radianos: a metade da tela vira 143 graus. */
        const val RAD_POR_TELA = 5.0
    }
}
