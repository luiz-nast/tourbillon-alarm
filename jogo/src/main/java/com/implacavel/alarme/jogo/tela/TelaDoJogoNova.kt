package com.implacavel.alarme.jogo.tela

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import android.util.Log
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowInsets
import com.implacavel.alarme.jogo.Arma
import com.implacavel.alarme.jogo.Dificuldade
import com.implacavel.alarme.jogo.Entrada
import com.implacavel.alarme.jogo.Estado
import com.implacavel.alarme.jogo.Mapa
import com.implacavel.alarme.jogo.Medidor
import com.implacavel.alarme.jogo.Partida
import com.implacavel.alarme.jogo.Piloto
import com.implacavel.alarme.jogo.Render
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.atomic.DoubleAdder
import kotlin.math.hypot

/**
 * O jogo e os controles. [base] são as mortes que a corrente já tinha quando a tela abriu (a [Partida] conta a partir delas),
 * [meta] o que a etapa pede, [etapa] o "Step 2 of 3" do HUD (nulo com uma etapa só), [peReservado] os dp do pé que o app cobre por cima (as cartas do altar ficam acima), [mapa] o id de um mapa de `mapas/` (sem ele, o sorteio de [MapaSorteado]) e [aoJogar] recebe as mortes de tudo e se o jogador anda, a
 * cada mudança. [piloto] liga o bot (só para teste), [dificuldade] vale a qualquer momento e [tag] é a do logcat.
 * [aoFalhar] recebe o que quebrar o laço do jogo (sem ele, a exceção sobe e derruba o processo). [encerrar] para o laço e devolve as métricas da partida.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class TelaDoJogoNova(ctx: Context, base: Int, meta: Int, mapa: String? = null, etapa: String? = null, private val peReservado: Int = 0, private val aoFalhar: (Throwable) -> Unit = { throw it }, private val aoJogar: (Int, Boolean) -> Unit) :
    SurfaceView(ctx), SurfaceHolder.Callback, Runnable {

    @Volatile var piloto = false
    /** Só para teste (`:jogoteste`): muda a entrada de cada quadro, na thread do jogo. */
    @Volatile var entradaDeTeste: ((Partida, Entrada) -> Entrada)? = null
    /** Só para teste: congela o jogo (o desenho segue), para o print pegar o clarão. */
    @Volatile var congelado = false
    @Volatile var dificuldade = Dificuldade.NORMAL
    var tag = "Jogo"
    /** Gancho de teste (o `:jogoteste` usa): roda na thread do jogo antes de cada passo e devolve a [Entrada] do quadro, ou nulo para congelar a cena (o laço segue desenhando o mesmo quadro). */
    @Volatile var roteiro: ((Partida) -> Entrada?)? = null

    val partida = Partida(Mapa.carregar(mapa ?: MapaSorteado.sortear(ctx)), meta, dificuldade, System.nanoTime(), base)
    private val medidor = Medidor(partida)
    private val pedidos = ConcurrentLinkedQueue<(Partida) -> Unit>() // o que outra thread pede à partida: só a do jogo mexe nela
    private val bot = Piloto()
    /** Só para teste: o bot entra num veículo e o dirige. */
    var pilotoDirige by bot::dirige
    private var executor = Executors.newSingleThreadExecutor() // trocado em surfaceChanged: sair() o encerra, e a view pode voltar à janela
    private var render = Render(executor, NUCLEOS)
    private val mesa = Misturador()
    private val sons = Sons(mesa)
    private val saida = Saida(mesa)
    /** Calado (o `--ez mudo true` do cabo): o jogo toca, mas não se ouve. */
    var mudo by saida::mudo
    private val armaNaTela = ArmaNaTela()
    private val dp = resources.displayMetrics.density
    private var thread: Thread? = null
    @Volatile private var rodando = false

    private var largura = 0 // do quadro de baixa resolução: a altura é fixa, a largura segue a proporção da tela, pra nada ficar esticado
    private var pixels = IntArray(0)
    private var quadro: Bitmap? = null

    // Toque (a thread principal escreve, a do jogo lê)
    private enum class Papel { ANDAR, VIRAR, ATIRAR, ICONE, CARTA }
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
    private val cartaDoDedo = HashMap<Int, Int>() // a carta em que cada dedo desceu: só vale se ele subir nela
    @Volatile private var escolhaDesde = 0L // ms em que a escolha do altar abriu (0 = fechada): os toques dos primeiros instantes são do jogo, não da carta

    // O que a thread do jogo guarda entre quadros, pro desenho e pro toque
    @Volatile private var estado: Estado? = null
    private var nsPostar = 0L // quanto do desenho é o unlockCanvasAndPost: onde a tela espera o vsync e o compositor
    @Volatile private var outras: List<Arma> = emptyList() // as armas do jogador fora da mão, para a fileira (o toque as lê da thread principal)
    private var armaDaLista: Arma? = null
    private var totalDeArmas = 0
    private val toque = Toque()
    @Volatile private var jaAndou = false // o primeiro toque na metade esquerda apaga a dica do direcional
    @Volatile private var jaVirou = false // e o da direita, a do virar

    private val tela = Rect()
    private val semFiltro = Paint().apply { isFilterBitmap = false }
    private val hud = Hud(ctx, etapa)
    private val gesto = GestoDaArma()
    private val trocarArma = AtomicBoolean(false)
    private val armaEscolhida = AtomicReference<String?>(null)
    @Volatile private var layout = Layout(0f, 0f, dp)

    init {
        Banco.aquecer()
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
        layout = criarLayout(w.toFloat(), alturaTela.toFloat())
        saida.retomar()
        rodando = true
        thread = Thread(this, "jogo").also { it.start() }
    }

    override fun surfaceDestroyed(h: SurfaceHolder) {
        saida.pausar()
        sair()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        sair()
        saida.soltar()
    }

    private fun sair() {
        rodando = false
        thread?.join()
        thread = null
        executor.shutdownNow()
    }

    /** Põe o jogador em (x, y) olhando para [angulo] (radianos); só antes de a tela abrir (o gancho de teste usa). */
    fun posicionar(x: Double, y: Double, angulo: Double) = partida.jogador.run { this.x = x; this.y = y; this.angulo = angulo }

    /** Pede à [Partida] que faça [f] no próximo quadro: só a thread do jogo mexe nela (ganchos de teste). */
    fun pedir(f: (Partida) -> Unit) { pedidos += f }

    /** Só para teste: os veículos parados começam com esta fração da vida (para ver a fumaça e o fogo). */
    fun avariarVeiculos(fracao: Double) = partida.veiculos.forEach { it.vida = it.tipo.vida * fracao }

    fun encerrar(): String {
        sair()
        return medidor.resultado().toString()
    }

    /** O laço do jogo, no máximo 60 quadros por segundo; o tempo de cada passo é o real (no máximo 50 ms, pra um engasgo não atravessar parede). */
    override fun run() = try { jogar() } catch (t: Throwable) { Log.e(tag, "Jogo: o laço caiu", t); rodando = false; aoFalhar(t) }

    private fun jogar() {
        val bitmap = quadro ?: return
        partida.prepararSprites()
        var antes = System.nanoTime()
        var desde = antes
        var quadros = 0
        var andando = false
        var mortesAvisadas = -1
        var msMotor = 0.0
        var msCopia = 0.0
        var msTela = 0.0
        while (rodando) {
            val inicio = System.nanoTime()
            val dt = ((inicio - antes) / 1e9).coerceAtMost(0.05)
            antes = inicio
            partida.dificuldade = dificuldade
            while (true) (pedidos.poll() ?: break)(partida)
            gesto.passo(inicio / 1_000_000)
            if (trocarArma.getAndSet(false)) partida.trocarArma()
            armaEscolhida.getAndSet(null)?.let(partida::escolherArma)
            partida.jogador.angulo += giro.sumThenReset() * partida.atrito // o arrastar vira 1:1 (menos, de leve, com bicho na mira), sem o limite do giro do piloto
            val gancho = roteiro
            val bruta = if (gancho != null) gancho(partida) else if (piloto) bot.entrada(partida) else Entrada(andarX, andarY, 0.0, atirando > 0, dirigir.getAndSet(false), escolhida.getAndSet(-1))
            val entrada = bruta?.let { entradaDeTeste?.invoke(partida, it) ?: it }
            val e = if (congelado) estado!! else entrada?.let { partida.passo(dt, it) } ?: estado ?: partida.passo(0.0, Entrada()) // sem entrada, o gancho congelou a cena
            if (!congelado && entrada != null) {
                estado = e
                val j = partida.jogador
                if (j.arma !== armaDaLista || j.armas.size != totalDeArmas) {
                    armaDaLista = j.arma
                    totalDeArmas = j.armas.size
                    outras = j.armas.filter { it !== j.arma }
                }
                if (e.escolha == null) escolhaDesde = 0 else if (escolhaDesde == 0L) escolhaDesde = System.nanoTime() / 1_000_000
                medidor.passo(dt, e)
                sons.passo(partida, dt)
                e.eventos.forEach { sons.tocar(it, partida.jogador) }
                hud.passo(partida, e, dt)
            }
            val mortes = e.mortes
            if (mortes != mortesAvisadas || e.andando != andando) {
                mortesAvisadas = mortes
                andando = e.andando
                aoJogar(mortes, andando)
            }
            val t0 = System.nanoTime()
            render.renderizar(pixels, largura, ALTURA, partida)
            val t1 = System.nanoTime()
            bitmap.setPixels(pixels, 0, largura, 0, 0, largura, ALTURA)
            val t2 = System.nanoTime()
            desenhar(bitmap, e)
            msMotor += (t1 - t0) / 1e6; msCopia += (t2 - t1) / 1e6; msTela += (System.nanoTime() - t2) / 1e6
            quadros++
            if (inicio - desde >= 5_000_000_000L) {
                Log.i(tag, "Jogo: ${"%.1f".format(quadros * 1e9 / (inicio - desde))} quadros por segundo (motor ${"%.1f".format(msMotor / quadros)} ms, cópia ${"%.1f".format(msCopia / quadros)} ms, tela ${"%.1f".format(msTela / quadros)} ms, dos quais ${"%.1f".format(nsPostar / 1e6 / quadros)} no unlockCanvasAndPost, por quadro; motor: ${render.resumoDasFases()})")
                desde = inicio
                quadros = 0
                msMotor = 0.0
                msCopia = 0.0
                msTela = 0.0
                nsPostar = 0
            }
            val sobra = QUADRO_NS - (System.nanoTime() - inicio)
            if (sobra > 1_000_000) Thread.sleep(sobra / 1_000_000)
        }
    }

    private fun desenhar(bitmap: Bitmap, e: Estado) {
        val c = holder.lockHardwareCanvas() ?: return
        try {
            tela.set(0, 0, c.width, c.height)
            c.drawBitmap(bitmap, null, tela, semFiltro)
            toque.dicaDeVirar = !jaVirou
            if (e.escolha == null) hud.dicaDeVirar(c, layout, toque)
            if (partida.dirigindo == null) armaNaTela.desenhar(c, c.width.toFloat(), c.height.toFloat(), partida) // dentro do veículo, o capô (no render) toma o lugar da arma
            toque.andarAtivo = andarAtivo; toque.centroX = centroX; toque.centroY = centroY; toque.andarX = andarX; toque.andarY = andarY
            toque.atirando = atirando > 0; toque.fileiraAberta = gesto.aberta
            toque.dicaDeAndar = !jaAndou
            hud.desenhar(c, layout, partida, e, toque, outras)
        } finally {
            val t = System.nanoTime()
            holder.unlockCanvasAndPost(c)
            nsPostar += System.nanoTime() - t
        }
    }

    /** A geometria do HUD, com o recorte da câmera (a área segura) quando o aparelho tem um. */
    private fun criarLayout(w: Float, h: Float): Layout {
        val seguras = if (Build.VERSION.SDK_INT >= 28) rootWindowInsets?.displayCutout?.let { floatArrayOf(it.safeInsetLeft.toFloat(), it.safeInsetRight.toFloat(), it.safeInsetTop.toFloat()) } else null
        return Layout(w, h, dp, seguras?.get(0) ?: 0f, seguras?.get(1) ?: 0f, seguras?.get(2) ?: 0f, peReservado * dp)
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        if (width > 0) layout = criarLayout(width.toFloat(), height.toFloat())
        return super.onApplyWindowInsets(insets)
    }

    // ---- toque

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val l = layout
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                val id = e.getPointerId(i)
                val x = e.getX(i)
                val y = e.getY(i)
                val carta = cartaEm(l, x, y, depoisDaCarenciaDoAltar = true)
                val naFileira = if (gesto.aberta) l.fileira.take(outras.size).indexOfFirst { it.contem(x, y) } else -1
                when {
                    carta != null -> { papeis[id] = Papel.CARTA; cartaDoDedo[id] = carta }
                    naFileira >= 0 -> { armaEscolhida.set(outras[naFileira].id); gesto.fechar() }
                    l.icone.contem(x, y) -> if (gesto.aberta) gesto.fechar() else { papeis[id] = Papel.ICONE; gesto.apertou(System.nanoTime() / 1_000_000) }
                    estado?.podeDirigir == true && !gesto.aberta && l.dirigir.contem(x, y) -> dirigir.set(true)
                    else -> {
                        gesto.fechar() // tocar fora da fileira a fecha, e o toque segue o seu papel
                        when {
                            l.tiroD.contem(x, y, l.alcanceDoTiro - l.tiroD.r) || l.tiroE.contem(x, y, l.alcanceDoTiro - l.tiroE.r) -> { papeis[id] = Papel.ATIRAR; atirando++ } // antes da faixa: o Fire de cima chega a ela
                            l.dificuldade.contem(x, y) -> trocarDificuldade()
                            x < width * 0.45f -> { papeis[id] = Papel.ANDAR; centroX = x; centroY = y; andarAtivo = true; jaAndou = true }
                            else -> { papeis[id] = Papel.VIRAR; ultimoX[id] = x; jaVirou = true }
                        }
                    }
                }
            }
            MotionEvent.ACTION_MOVE -> for (i in 0 until e.pointerCount) {
                val id = e.getPointerId(i)
                when (papeis[id]) {
                    Papel.ANDAR -> {
                        val dx = (e.getX(i) - centroX) / l.direcional.r
                        val dy = (centroY - e.getY(i)) / l.direcional.r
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
                    Papel.CARTA -> {
                        val carta = cartaDoDedo.remove(id)
                        if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_POINTER_UP) {
                            if (carta != null && carta == cartaEm(l, e.getX(e.actionIndex), e.getY(e.actionIndex), depoisDaCarenciaDoAltar = false)) escolhida.set(carta)
                        }
                    }
                    Papel.ICONE -> if (e.actionMasked == MotionEvent.ACTION_CANCEL) gesto.cancelar() else if (gesto.soltou(System.nanoTime() / 1_000_000)) trocarArma.set(true)
                    else -> Unit
                }
                ultimoX.remove(id)
                if (e.actionMasked == MotionEvent.ACTION_CANCEL) { papeis.clear(); cartaDoDedo.clear(); atirando = 0; andarX = 0.0; andarY = 0.0; andarAtivo = false; gesto.cancelar() }
            }
        }
        return true
    }

    /** A carta do altar sob o dedo, se a escolha está aberta. Um dedo que desce nos primeiros [CARENCIA_DO_ALTAR_MS] ms é do jogo (Fire, andar), não da carta. */
    private fun cartaEm(l: Layout, x: Float, y: Float, depoisDaCarenciaDoAltar: Boolean): Int? {
        val desde = escolhaDesde
        if (estado?.escolha == null || desde == 0L) return null
        if (depoisDaCarenciaDoAltar && System.nanoTime() / 1_000_000 - desde < CARENCIA_DO_ALTAR_MS) return null
        return l.cartas.indices.firstOrNull { l.cartas[it].contem(x, y) }
    }

    private fun trocarDificuldade() {
        val todas = Dificuldade.entries
        dificuldade = todas[(dificuldade.ordinal + 1) % todas.size]
        Log.i(tag, "Jogo: dificuldade $dificuldade")
    }

    private companion object {
        const val CARENCIA_DO_ALTAR_MS = 400L
        const val ALTURA = 180
        const val QUADRO_NS = 1_000_000_000L / 60
        val NUCLEOS = Runtime.getRuntime().availableProcessors().coerceIn(1, 6)
        /** Arrastar a largura da tela inteira vira esta volta, em radianos: a metade da tela vira 143 graus. */
        const val RAD_POR_TELA = 5.0
    }
}
