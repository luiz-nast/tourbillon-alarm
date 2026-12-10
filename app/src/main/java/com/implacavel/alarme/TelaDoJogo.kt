// A tela da atividade Game: uma SurfaceView que roda o motor ([Jogo]) numa thread só, escala o quadro de baixa resolução pra
// área sob a faixa do HUD e desenha por cima a mira e os controles de toque. Em paisagem, pra dois polegares: andar à esquerda
// (direcional que nasce onde o dedo toca), virar arrastando a metade direita, atirar nos dois botões (um de cada lado, pra
// atirar com a mão que não vira) e a dificuldade na faixa de cima. A única casca escura do design ([CoresDoGame], sem destaque),
// com a Roboto embutida. O serviço só recebe as mortes e se está andando ([AlarmeService.jogou]).
package com.implacavel.alarme

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.PathParser
import androidx.core.graphics.createBitmap
import androidx.core.view.ViewCompat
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

/** Só pelo cabo ([BalancoPeloCabo]): o jogo joga sozinho (mira no inimigo mais perto e atira), pra testar sem mãos. */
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
    val total = AlarmeService.tocando.value?.corrente?.size ?: (partida.etapa + 1)
    AndroidView(
        factory = { ctx -> JogoView(ctx, partida.mortes, partida.meta, "Step ${partida.etapa + 1} of $total") { mortes, andando -> AlarmeService.jogou(ctx, partida.etapa, mortes, andando) } },
        modifier = Modifier.fillMaxSize(),
    )
}

/**
 * O jogo e os controles. [base] são as mortes que a corrente já tinha quando a tela abriu (o [Jogo] daqui começa do zero),
 * [meta] o que a etapa pede, [etapa] o "Step 3 of 3" da faixa, e [aoJogar] recebe as mortes de tudo e se o jogador anda, a cada mudança.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
private class JogoView(ctx: Context, private val base: Int, private val meta: Int, private val etapa: String, private val aoJogar: (Int, Boolean) -> Unit) :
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

    @Volatile private var virando = false // um dedo arrastando a metade da direita

    private val tinta = Paint(Paint.ANTI_ALIAS_FLAG)
    // Um Paint por peso, com a variação posta uma vez: trocar o peso no laço do desenho cria um Typeface novo a cada chamada
    private val roboto = ResourcesCompat.getFont(ctx, R.font.roboto) ?: Typeface.DEFAULT
    private val texto400 = textoDePeso(400)
    private val texto500 = textoDePeso(500)
    private val corHud = CoresDoGame.hud.toArgb()
    private val corTexto = CoresDoGame.texto.toArgb()
    private val corApagada = CoresDoGame.apagado.toArgb()
    private val corTrilho = CoresDoGame.trilho.toArgb()
    private val corContorno = CoresDoGame.contorno.toArgb()
    private val faixa = FAIXA * dp
    private val semFiltro = Paint().apply { isFilterBitmap = false }
    private val botaoDificuldade = RectF()
    private var esquerda = 24 * dp // a margem de 24 dp de cada lado, mais o recorte da tela (câmera) em paisagem
    private var direita = 24 * dp

    private fun textoDePeso(peso: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = roboto
        fontFeatureSettings = "tnum"
        fontVariationSettings = "'wght' $peso"
    }

    init {
        holder.addCallback(this)
    }

    override fun surfaceCreated(h: SurfaceHolder) = Unit

    override fun surfaceChanged(h: SurfaceHolder, formato: Int, w: Int, alturaTela: Int) {
        sair()
        largura = (ALTURA * w / (alturaTela - faixa)).toInt().coerceAtLeast(ALTURA)
        pixels = IntArray(largura * ALTURA)
        quadro = createBitmap(largura, ALTURA)
        val recorte = ViewCompat.getRootWindowInsets(this)?.getInsets(WindowInsetsCompat.Type.displayCutout())
        esquerda = 24 * dp + (recorte?.left ?: 0)
        direita = 24 * dp + (recorte?.right ?: 0)
        botaoDificuldade.set(w - direita - LARGURA_DA_PILULA * dp, (faixa - 48 * dp) / 2, w - direita, (faixa + 48 * dp) / 2)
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
        var andando = false
        var mortesAvisadas = -1
        var msMotor = 0.0
        var msTela = 0.0
        while (rodando) {
            val inicio = System.nanoTime()
            val dt = ((inicio - antes) / 1e9).coerceAtMost(0.05)
            antes = inicio
            jogo.dificuldade = dificuldade
            jogo.angulo += giro.sumThenReset() // o arrastar vira 1:1, sem o limite do giro do piloto
            val entrada = if (pilotoDeTeste) piloto() else Entrada(andarX, andarY, 0.0, atirando > 0)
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
            c.drawBitmap(bitmap, null, Rect(0, faixa.toInt(), c.width, c.height), semFiltro)
            if (flashDoTiro > 0) pintar(c, 0x33FFE08A, w, h)
            if (flashDoDano > 0) pintar(c, (0x88 * (flashDoDano / 0.3).coerceAtMost(1.0)).toInt() shl 24 or 0xCC0000, w, h)
            if (morto) pintar(c, 0xAA300000.toInt(), w, h)
            if (!morto) mira(c, w / 2, (faixa + h) / 2) // a cruz cortaria o "Back in N s"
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

    /** A faixa game-hud: "Step 3 of 3" e as mortes à esquerda; a vida e a dificuldade (48 dp, raio 28, borda de 2 dp) à direita. */
    private fun hud(c: Canvas, w: Float, h: Float, morto: Boolean) {
        pintar(c, corHud, w, faixa)
        escrever(c, etapa, esquerda, 27 * dp, 14, 400, corApagada)
        escrever(c, "$mortes of $meta kills", esquerda, 53 * dp, 22, 500, corTexto)
        val vidaX = botaoDificuldade.left - 24 * dp - LARGURA_DA_VIDA * dp
        escrever(c, "Health", vidaX, 34 * dp, 16, 500, corTexto)
        escrever(c, "$vida", vidaX + LARGURA_DA_VIDA * dp, 34 * dp, 16, 500, corTexto, Paint.Align.RIGHT)
        val trilho = RectF(vidaX, 48 * dp, vidaX + LARGURA_DA_VIDA * dp, 56 * dp)
        tinta.style = Paint.Style.FILL
        tinta.color = corTrilho
        c.drawRoundRect(trilho, 4 * dp, 4 * dp, tinta)
        tinta.color = corTexto
        c.drawRoundRect(RectF(trilho.left, trilho.top, trilho.left + trilho.width() * vida / Jogo.VIDA_MAX, trilho.bottom), 4 * dp, 4 * dp, tinta)
        tinta.style = Paint.Style.STROKE
        tinta.strokeWidth = 2 * dp
        tinta.color = corContorno
        c.drawRoundRect(RectF(botaoDificuldade).apply { inset(dp, dp) }, 28 * dp, 28 * dp, tinta)
        val nome = jogo.dificuldade.name.lowercase().replaceFirstChar(Char::titlecase)
        escrever(c, nome, botaoDificuldade.centerX(), botaoDificuldade.centerY() + 5.5f * dp, 16, 500, corTexto, Paint.Align.CENTER)
        if (morto) {
            val meio = (faixa + h) * 0.45f
            escrever(c, "You died", w / 2, meio, 44, 500, corTexto, Paint.Align.CENTER, sombra = true)
            escrever(c, "Back in ${ceil(voltandoEm).toInt()} s", w / 2, meio + 40 * dp, 26, 400, corTexto, Paint.Align.CENTER, sombra = true)
        }
    }

    /** Um texto na Roboto, de [tamanho] dp e [peso] (400 ou 500); [sombra] pra ler por cima do jogo. */
    private fun escrever(c: Canvas, s: String, x: Float, y: Float, tamanho: Int, peso: Int, cor: Int, alinhar: Paint.Align = Paint.Align.LEFT, sombra: Boolean = false) {
        val texto = if (peso == 400) texto400 else texto500
        texto.textSize = tamanho * dp
        texto.color = cor
        texto.textAlign = alinhar
        if (sombra) texto.setShadowLayer(3 * dp, 0f, dp, Color.BLACK) else texto.clearShadowLayer()
        c.drawText(s, x, y, texto)
    }

    /** O direcional (nasce onde o dedo toca), virar (a metade da direita, arrastando) e atirar: círculos de borda 2 dp, sem destaque. */
    private fun controles(c: Canvas, w: Float, h: Float) {
        val ativo = andarAtivo
        // Em repouso, Walk, Turn e Fire de baixo têm o centro na mesma linha e os rótulos na mesma linha de base (o anel maior cresce pra cima)
        val fila = h - FILA_DOS_CONTROLES * dp
        val rotulos = fila + RAIO_DO_DIRECIONAL * dp
        val (cx, cy) = if (ativo) centroX to centroY else (esquerda + RAIO_DO_DIRECIONAL * dp) to fila
        circulo(c, cx, cy, RAIO_DO_DIRECIONAL * dp, ativo, FUNDO_DO_DIRECIONAL)
        val px = cx + (if (ativo) andarX else 0.0).toFloat() * RAIO_DO_DIRECIONAL * dp
        val py = cy - (if (ativo) andarY else 0.0).toFloat() * RAIO_DO_DIRECIONAL * dp
        circulo(c, px, py, 28 * dp, ativo, FUNDO_DO_BOTAO)
        icone(c, SETA_CIMA, px, py - 6 * dp, 24)
        icone(c, SETA_BAIXO, px, py + 6 * dp, 24)
        if (!ativo) rotulo(c, "Walk", cx, rotulos)
        val girar = pontoDeGirar(w, h)
        circulo(c, girar.x, girar.y, RAIO_DO_GIRAR * dp, virando, FUNDO_DO_BOTAO)
        icone(c, SETA_ESQUERDA, girar.x - 7 * dp, girar.y, 24)
        icone(c, SETA_DIREITA, girar.x + 7 * dp, girar.y, 24)
        rotulo(c, "Turn", girar.x, rotulos)
        for ((i, b) in botoesDeTiro(w, h).withIndex()) {
            circulo(c, b.x, b.y, RAIO_DO_BOTAO_DE_TIRO * dp, atirando > 0, FUNDO_DO_BOTAO)
            icone(c, MIRA, b.x, b.y, 36)
            rotulo(c, "Fire", b.x, if (i == 0) rotulos else b.y + RAIO_DO_BOTAO_DE_TIRO * dp)
        }
    }

    /** Um círculo translúcido game-hud de borda 2 dp: game-outline, e game-text enquanto [aceso] (um dedo nele). */
    private fun circulo(c: Canvas, x: Float, y: Float, raio: Float, aceso: Boolean, fundo: Int) {
        tinta.style = Paint.Style.FILL
        tinta.color = fundo
        c.drawCircle(x, y, raio, tinta)
        tinta.style = Paint.Style.STROKE
        tinta.strokeWidth = 2 * dp
        tinta.color = if (aceso) corTexto else corContorno
        c.drawCircle(x, y, raio - dp, tinta)
    }

    /** Um ícone vetorial de 24 unidades, de [tamanho] dp, centrado em ([x], [y]). */
    private fun icone(c: Canvas, desenho: Path, x: Float, y: Float, tamanho: Int) {
        val escala = tamanho * dp / 24
        c.save()
        c.translate(x - 12 * escala, y - 12 * escala)
        c.scale(escala, escala)
        tinta.style = Paint.Style.FILL
        tinta.color = corTexto
        c.drawPath(desenho, tinta)
        c.restore()
    }

    /** O nome do controle, 8 dp abaixo da borda de [baixo]. */
    private fun rotulo(c: Canvas, nome: String, x: Float, baixo: Float) = escrever(c, nome, x, baixo + 19 * dp, 14, 500, corTexto, Paint.Align.CENTER, sombra = true)

    /** O Fire de baixo (borda direita na margem, alinhado à pílula) e o de cima (borda esquerda na margem, 24 dp abaixo da faixa). */
    private fun botoesDeTiro(w: Float, h: Float) = listOf(
        PointF(w - direita - RAIO_DO_BOTAO_DE_TIRO * dp, h - FILA_DOS_CONTROLES * dp),
        PointF(esquerda + RAIO_DO_BOTAO_DE_TIRO * dp, faixa + (24 + RAIO_DO_BOTAO_DE_TIRO) * dp),
    )

    /** O "Turn": só a marca do arrastar da direita, ao lado do tiro de baixo, 24 dp entre as bordas. */
    private fun pontoDeGirar(w: Float, h: Float) = PointF(w - direita - (RAIO_DO_BOTAO_DE_TIRO * 2 + 24 + RAIO_DO_GIRAR) * dp, h - FILA_DOS_CONTROLES * dp)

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
                    botaoDificuldade.contains(x, y) -> trocarDificuldade()
                    noTiro(x, y) -> { papeis[id] = Papel.ATIRAR; atirando++ } // antes da faixa: o Fire de cima chega a ela
                    y < faixa -> Unit // a faixa do HUD não anda nem vira
                    x < width * 0.45f -> { papeis[id] = Papel.ANDAR; centroX = x; centroY = y; andarAtivo = true }
                    else -> { papeis[id] = Papel.VIRAR; ultimoX[id] = x }
                }
                virando = papeis.containsValue(Papel.VIRAR)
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
                virando = papeis.containsValue(Papel.VIRAR)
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
        const val RAIO_DO_TIRO = 44f // a área de toque do tiro; o botão desenhado é menor (RAIO_DO_BOTAO_DE_TIRO), o toque não piora
        const val RAIO_DO_BOTAO_DE_TIRO = 32f // Fire de 64 dp; Walk (polegar) e Turn têm 56
        const val FAIXA = 72f // a altura da faixa do HUD, dp
        const val RAIO_DO_GIRAR = 28f
        const val FILA_DOS_CONTROLES = 99f // do pé ao centro de Walk, Turn e Fire: 24 de margem, o rótulo (19) e o raio do direcional (56)
        const val LARGURA_DA_PILULA = 94f // "Normal" (a mais longa) com 16 dp de cada lado
        const val LARGURA_DA_VIDA = 128f
        const val FUNDO_DO_DIRECIONAL = 0x8C17110F.toInt() // game-hud a 55%
        const val FUNDO_DO_BOTAO = 0xCC17110F.toInt() // game-hud a 80%, sobre o direcional
        val SETA_CIMA: Path = PathParser.createPathFromPathData("M7.41 15.41 12 10.83l4.59 4.58L18 14l-6-6-6 6z")
        val SETA_BAIXO: Path = PathParser.createPathFromPathData("M7.41 8.59 12 13.17l4.59-4.58L18 10l-6 6-6-6z")
        val SETA_ESQUERDA: Path = PathParser.createPathFromPathData("M15.41 7.41 14 6l-6 6 6 6 1.41-1.41L10.83 12z")
        val SETA_DIREITA: Path = PathParser.createPathFromPathData("M8.59 16.59 13.17 12 8.59 7.41 10 6l6 6-6 6z")
        val MIRA: Path = PathParser.createPathFromPathData(
            "M12 8c-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4-1.79-4-4-4zm8.94 3A8.994 8.994 0 0 0 13 3.06V1h-2v2.06A8.994 8.994 0 0 0 3.06 11H1v2h2.06A8.994 8.994 0 0 0 11 20.94V23h2v-2.06A8.994 8.994 0 0 0 20.94 13H23v-2h-2.06zM12 19c-3.87 0-7-3.13-7-7s3.13-7 7-7 7 3.13 7 7-3.13 7-7 7z",
        )
        /** Arrastar a largura da tela inteira vira esta volta, em radianos: a metade da tela vira 143 graus. */
        const val RAD_POR_TELA = 5.0
    }
}
