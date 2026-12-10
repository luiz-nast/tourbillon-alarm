package com.implacavel.alarme.jogo.tela

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout.Alignment
import android.text.StaticLayout
import android.text.TextPaint
import com.implacavel.alarme.jogo.Arma
import com.implacavel.alarme.jogo.Combo
import com.implacavel.alarme.jogo.Estado
import com.implacavel.alarme.jogo.Partida
import com.implacavel.alarme.jogo.R
import com.implacavel.alarme.jogo.TipoDeEvento
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/** O que a tela diz ao HUD sobre os dedos: o direcional, os tiros, o arrastar e a fileira de armas. */
class Toque(
    val andarAtivo: Boolean, val centroX: Float, val centroY: Float, val andarX: Double, val andarY: Double,
    val atirando: Boolean, val virando: Boolean, val fileiraAberta: Boolean,
)

/**
 * O HUD e os controles desenhados por cima do quadro do jogo, na linguagem do design do alarme (Roboto, game-hud, bordas de 2 dp,
 * sem destaque). Guarda só os tempos da animação (marca de acerto, nome do lugar, combo); o que o jogo sabe vem da [Partida].
 * Tudo roda na thread do jogo.
 */
class Hud(ctx: Context) {
    private val roboto = ctx.resources.getFont(R.font.roboto)
    // Um Paint por peso, com a variação posta uma vez: trocar o peso no laço do desenho cria um Typeface novo a cada chamada
    private val t400 = textoDePeso(400)
    private val t500 = textoDePeso(500)
    private val t700 = textoDePeso(700)
    private val tinta = Paint(Paint.ANTI_ALIAS_FLAG)
    private val suave = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = true }
    private val caminho = Path()
    private val retf = RectF()
    private val icones = HashMap<String, Bitmap?>()

    private var flashDoTiro = 0.0
    private var flashDoDano = 0.0
    private var marcaDeAcerto = 0.0
    private var naMira = false
    private var lugarVisto: String? = null
    private var nomeDoLugar = ""
    private var tempoDoNome = 0.0
    private var sequenciaVista = 0
    private var popDoCombo = 0.0

    private fun textoDePeso(peso: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(roboto, Typeface.NORMAL)
        fontFeatureSettings = "tnum"
        fontVariationSettings = "'wght' $peso"
    }

    /** Avança os tempos de um quadro e lê os eventos: tiro, acerto, dano; e, na [partida], o lugar, o combo e o alvo na mira. */
    fun passo(p: Partida, e: Estado, dt: Double) {
        flashDoTiro -= dt
        flashDoDano -= dt
        marcaDeAcerto -= dt
        tempoDoNome -= dt
        popDoCombo -= dt
        for (ev in e.eventos) when (ev.tipo) {
            TipoDeEvento.TIRO -> flashDoTiro = 0.07
            TipoDeEvento.ACERTO -> marcaDeAcerto = 0.2
            TipoDeEvento.DANO -> flashDoDano = 0.3
            TipoDeEvento.MORREU -> flashDoDano = 0.6
            else -> Unit
        }
        naMira = !e.morto && p.alvoNaMira(p.jogador.arma) != null
        val lugar = p.lugar?.nome
        if (lugar != lugarVisto) {
            lugarVisto = lugar
            if (lugar != null) { nomeDoLugar = lugar; tempoDoNome = TEMPO_DO_NOME }
        }
        val sequencia = p.combo.sequencia
        if (sequencia > sequenciaVista && p.combo.multiplicador >= 2) popDoCombo = 0.25
        sequenciaVista = sequencia
    }

    fun desenhar(c: Canvas, l: Layout, p: Partida, e: Estado, toque: Toque, armas: List<Arma>) {
        if (flashDoTiro > 0) preencher(c, 0x33FFE08A, l)
        if (flashDoDano > 0) preencher(c, (0x88 * (flashDoDano / 0.3).coerceAtMost(1.0)).toInt() shl 24 or 0xCC0000, l)
        if (e.morto) preencher(c, 0xAA300000.toInt(), l) else mira(c, l.w / 2, l.h / 2, l.dp)
        if (!e.morto) {
            p.destino?.let { setaNaBorda(c, l, p, it.x, it.y) }
            combo(c, l, p)
        }
        faixa(c, l, p, e)
        if (e.escolha == null) nomeDoLugar(c, l)
        controles(c, l, p, e, toque)
        if (toque.fileiraAberta) fileira(c, l, p, armas)
        e.escolha?.let { altar(c, l, it.map { m -> m.nome to m.custo }) }
        if (e.morto) voltando(c, l, e)
    }

    private fun preencher(c: Canvas, cor: Int, l: Layout) {
        tinta.style = Paint.Style.FILL
        tinta.color = cor
        c.drawRect(0f, 0f, l.w, l.h, tinta)
    }

    // ---- a mira

    /** A cruz com borda preta (lê em qualquer fundo): branca, [CoresDoHud.ALERTA] com bicho na linha do tiro; ao acertar, ganha um X. */
    private fun mira(c: Canvas, x: Float, y: Float, dp: Float) {
        val cor = if (naMira) CoresDoHud.ALERTA else CoresDoHud.TEXTO
        val folga = (if (naMira) 5 else 7) * dp
        val ponta = 18 * dp
        tinta.style = Paint.Style.STROKE
        tinta.strokeCap = Paint.Cap.ROUND
        for ((largura, tom) in listOf(5 * dp to 0xFF000000.toInt(), 2.5f * dp to cor)) {
            tinta.strokeWidth = largura
            tinta.color = tom
            c.drawLine(x - ponta, y, x - folga, y, tinta)
            c.drawLine(x + folga, y, x + ponta, y, tinta)
            c.drawLine(x, y - ponta, x, y - folga, tinta)
            c.drawLine(x, y + folga, x, y + ponta, tinta)
        }
        if (marcaDeAcerto > 0) {
            val expande = (1 - marcaDeAcerto / 0.2).toFloat() * 6 * dp
            val de = 11 * dp + expande
            val ate = 21 * dp + expande
            for ((largura, tom) in listOf(5 * dp to 0xFF000000.toInt(), 2.5f * dp to CoresDoHud.TEXTO)) {
                tinta.strokeWidth = largura
                tinta.color = tom
                for (sx in listOf(-1, 1)) for (sy in listOf(-1, 1)) c.drawLine(x + sx * de * 0.7071f, y + sy * de * 0.7071f, x + sx * ate * 0.7071f, y + sy * ate * 0.7071f, tinta)
            }
        }
        tinta.strokeCap = Paint.Cap.BUTT
    }

    /** O ×2 / ×3 ao lado da mira: nasce grande e assenta; uma barrinha mostra o tempo que falta para a sequência zerar. */
    private fun combo(c: Canvas, l: Layout, p: Partida) {
        val m = p.combo.multiplicador
        if (m < 2) return
        val x = l.w / 2 + 52 * l.dp
        val y = l.h / 2 + 4 * l.dp
        val escala = 1f + (popDoCombo.coerceAtLeast(0.0) / 0.25).toFloat() * 0.5f
        c.save()
        c.scale(escala, escala, x, y)
        escrever(c, "×$m", x, y, 34f, t700, CoresDoHud.TEXTO, Paint.Align.LEFT, sombra = true, dp = l.dp)
        c.restore()
        val largura = 44 * l.dp * (p.combo.resta / Combo.JANELA).toFloat().coerceIn(0f, 1f)
        tinta.style = Paint.Style.FILL
        tinta.color = CoresDoHud.TEXTO
        c.drawRoundRect(x, y + 8 * l.dp, x + largura, y + 11 * l.dp, 2 * l.dp, 2 * l.dp, tinta)
    }

    // ---- a faixa: mortes, bússola, vida, dificuldade

    private fun faixa(c: Canvas, l: Layout, p: Partida, e: Estado) {
        val dp = l.dp
        preencher(c, CoresDoHud.com(CoresDoHud.HUD, 0.94f), l.faixa)
        escrever(c, "Kills", l.margemE, l.topo + 27 * dp, 14f, t400, CoresDoHud.APAGADO, dp = dp)
        escrever(c, "${e.mortes} of ${p.meta}", l.margemE, l.topo + 53 * dp, 22f, t500, CoresDoHud.TEXTO, dp = dp)
        bussola(c, l, p)
        val v = l.vida
        escrever(c, "Health", v.e, l.topo + 34 * dp, 16f, t500, CoresDoHud.TEXTO, dp = dp)
        escrever(c, "${e.vida}", v.d, l.topo + 34 * dp, 16f, t500, CoresDoHud.TEXTO, Paint.Align.RIGHT, dp = dp)
        retf.set(v.e, l.topo + 44 * dp, v.d, l.topo + 52 * dp)
        tinta.style = Paint.Style.FILL
        tinta.color = CoresDoHud.TRILHO
        c.drawRoundRect(retf, 4 * dp, 4 * dp, tinta)
        tinta.color = CoresDoHud.TEXTO
        retf.right = v.e + v.larg * (e.vida.toFloat() / e.vidaMax).coerceIn(0f, 1f)
        c.drawRoundRect(retf, 4 * dp, 4 * dp, tinta)
        val d = l.dificuldade
        tinta.style = Paint.Style.STROKE
        tinta.strokeWidth = 2 * dp
        tinta.color = CoresDoHud.CONTORNO
        retf.set(d.e + dp, d.t + dp, d.d - dp, d.b - dp)
        c.drawRoundRect(retf, 28 * dp, 28 * dp, tinta)
        escrever(c, p.dificuldade.name.lowercase().replaceFirstChar(Char::titlecase), d.cx, d.cy + 5.5f * dp, 16f, t500, CoresDoHud.TEXTO, Paint.Align.CENTER, dp = dp)
    }

    private fun preencher(c: Canvas, cor: Int, r: Ret) {
        tinta.style = Paint.Style.FILL
        tinta.color = cor
        c.drawRect(r.e, r.t, r.d, r.b, tinta)
    }

    /** A fita: marcas a cada 15 graus em volta do rumo do jogador (a do meio é o rumo) e um losango no destino; embaixo, o nome e a distância. */
    private fun bussola(c: Canvas, l: Layout, p: Partida) {
        val d = p.destino ?: return
        val dp = l.dp
        val b = l.bussola
        val erro = erroAte(p, d.x, d.y)
        val metade = b.larg / 2
        tinta.style = Paint.Style.STROKE
        tinta.strokeWidth = 2 * dp
        tinta.strokeCap = Paint.Cap.ROUND
        for (k in -6..6) {
            val x = b.cx + k * (PI / 12).toFloat() / (PI / 2).toFloat() * metade
            tinta.color = if (k == 0) CoresDoHud.TEXTO else CoresDoHud.com(CoresDoHud.APAGADO, 0.7f)
            c.drawLine(x, l.topo + 22 * dp - (if (k == 0) 5 else 0) * dp, x, l.topo + 30 * dp, tinta)
        }
        tinta.strokeCap = Paint.Cap.BUTT
        val x = b.cx + (erro / (PI / 2)).coerceIn(-1.0, 1.0).toFloat() * metade
        losango(c, x, l.topo + 20 * dp, if (d.altar) 9 * dp else 7 * dp, d.altar)
        val metros = hypot(d.x - p.jogador.x, d.y - p.jogador.y).toInt()
        escrever(c, "${d.nome}  $metros m", b.cx, l.topo + 53 * dp, 14f, t500, CoresDoHud.TEXTO, Paint.Align.CENTER, dp = dp)
    }

    /** Losango cheio (o lugar) ou vazado (o altar), de meia diagonal [r]. */
    private fun losango(c: Canvas, x: Float, y: Float, r: Float, vazado: Boolean) {
        caminho.rewind()
        caminho.moveTo(x, y - r); caminho.lineTo(x + r, y); caminho.lineTo(x, y + r); caminho.lineTo(x - r, y); caminho.close()
        tinta.color = CoresDoHud.TEXTO
        tinta.style = if (vazado) Paint.Style.STROKE else Paint.Style.FILL
        tinta.strokeWidth = 2.5f * (r / 9)
        c.drawPath(caminho, tinta)
    }

    /** O ângulo do destino em relação ao rumo do jogador, de -pi a pi (positivo = à direita). */
    private fun erroAte(p: Partida, x: Double, y: Double) =
        (atan2(y - p.jogador.y, x - p.jogador.x) - p.jogador.angulo + PI).mod(2 * PI) - PI

    /** Fora do campo de visão, uma seta na borda da tela aponta de que lado fica o destino. */
    private fun setaNaBorda(c: Canvas, l: Layout, p: Partida, x: Double, y: Double) {
        val erro = erroAte(p, x, y)
        if (abs(erro) < CAMPO) return
        val dp = l.dp
        val direita = erro > 0
        val cx = if (direita) l.w - l.seguraD - 28 * dp else l.seguraE + 28 * dp
        val cy = l.h * 0.5f
        tinta.style = Paint.Style.FILL
        tinta.color = CoresDoHud.com(CoresDoHud.HUD, 0.8f)
        c.drawCircle(cx, cy, 20 * dp, tinta)
        tinta.style = Paint.Style.STROKE
        tinta.strokeWidth = 2 * dp
        tinta.color = CoresDoHud.CONTORNO
        c.drawCircle(cx, cy, 19 * dp, tinta)
        val s = if (direita) 1 else -1
        tinta.color = CoresDoHud.TEXTO
        tinta.strokeCap = Paint.Cap.ROUND
        tinta.strokeJoin = Paint.Join.ROUND
        caminho.rewind()
        caminho.moveTo(cx - s * 4 * dp, cy - 8 * dp); caminho.lineTo(cx + s * 4 * dp, cy); caminho.lineTo(cx - s * 4 * dp, cy + 8 * dp)
        c.drawPath(caminho, tinta)
        tinta.strokeCap = Paint.Cap.BUTT
        tinta.strokeJoin = Paint.Join.MITER
    }

    /** O nome do lugar ao entrar: aparece de uma vez e some em fade até completar [TEMPO_DO_NOME] s. */
    private fun nomeDoLugar(c: Canvas, l: Layout) {
        if (tempoDoNome <= 0) return
        val alfa = (tempoDoNome / FADE_DO_NOME).toFloat().coerceIn(0f, 1f)
        val dp = l.dp
        val y = l.faixa.b + 44 * dp
        escrever(c, "Now entering", l.w / 2, y - 30 * dp, 14f, t500, CoresDoHud.com(CoresDoHud.APAGADO, alfa), Paint.Align.CENTER, dp = dp, sombra = true)
        escrever(c, nomeDoLugar, l.w / 2, y, 28f, t500, CoresDoHud.com(CoresDoHud.TEXTO, alfa), Paint.Align.CENTER, dp = dp, sombra = true)
    }

    // ---- os controles

    private fun controles(c: Canvas, l: Layout, p: Partida, e: Estado, t: Toque) {
        val dp = l.dp
        val ativo = t.andarAtivo
        val dir = l.direcional
        val (cx, cy) = if (ativo) t.centroX to t.centroY else dir.x to dir.y
        circulo(c, dp, cx, cy, dir.r, ativo, FUNDO_DO_DIRECIONAL)
        val px = cx + (if (ativo) t.andarX else 0.0).toFloat() * dir.r
        val py = cy - (if (ativo) t.andarY else 0.0).toFloat() * dir.r
        circulo(c, dp, px, py, 28 * dp, ativo, FUNDO_DO_BOTAO)
        seta(c, px, py - 6 * dp, dp, 0f, -1f)
        seta(c, px, py + 6 * dp, dp, 0f, 1f)
        if (!ativo) rotulo(c, l, "Walk", cx, cy + dir.r)
        val v = l.virar
        circulo(c, dp, v.x, v.y, v.r, t.virando, FUNDO_DO_BOTAO)
        seta(c, v.x - 7 * dp, v.y, dp, -1f, 0f)
        seta(c, v.x + 7 * dp, v.y, dp, 1f, 0f)
        rotulo(c, l, "Turn", v.x, v.y + l.tiroD.r) // na linha do Fire, que é maior
        for (b in listOf(l.tiroD, l.tiroE)) {
            circulo(c, dp, b.x, b.y, b.r, t.atirando, FUNDO_DO_BOTAO)
            alvoDoTiro(c, b.x, b.y, dp)
            rotulo(c, l, "Fire", b.x, b.y + b.r)
        }
        icone(c, l, p)
        if (e.podeDirigir && !t.fileiraAberta) {
            val d = l.dirigir
            circulo(c, dp, d.x, d.y, d.r, false, FUNDO_DO_BOTAO)
            volante(c, d.x, d.y, dp)
            rotulo(c, l, "Drive", d.x, d.y + d.r)
        }
    }

    /** Um círculo translúcido game-hud de borda 2 dp: game-outline, e game-text enquanto [aceso] (um dedo nele). */
    private fun circulo(c: Canvas, dp: Float, x: Float, y: Float, raio: Float, aceso: Boolean, fundo: Int) {
        tinta.style = Paint.Style.FILL
        tinta.color = fundo
        c.drawCircle(x, y, raio, tinta)
        tinta.style = Paint.Style.STROKE
        tinta.strokeWidth = 2 * dp
        tinta.color = if (aceso) CoresDoHud.TEXTO else CoresDoHud.CONTORNO
        c.drawCircle(x, y, raio - dp, tinta)
    }

    /** Uma ponta de seta (>) de 5 dp apontando para ([dx], [dy]), centrada em ([x], [y]). */
    private fun seta(c: Canvas, x: Float, y: Float, dp: Float, dx: Float, dy: Float) {
        tinta.style = Paint.Style.STROKE
        tinta.strokeWidth = 2.2f * dp
        tinta.strokeCap = Paint.Cap.ROUND
        tinta.strokeJoin = Paint.Join.ROUND
        tinta.color = CoresDoHud.TEXTO
        val a = 5 * dp
        caminho.rewind()
        caminho.moveTo(x - dx * a / 2 - dy * a * 0.8f, y - dy * a / 2 + dx * a * 0.8f)
        caminho.lineTo(x + dx * a / 2, y + dy * a / 2)
        caminho.lineTo(x - dx * a / 2 + dy * a * 0.8f, y - dy * a / 2 - dx * a * 0.8f)
        c.drawPath(caminho, tinta)
        tinta.strokeCap = Paint.Cap.BUTT
        tinta.strokeJoin = Paint.Join.MITER
    }

    /** O desenho do tiro: um alvo de mira (anel, quatro pontas e o centro). */
    private fun alvoDoTiro(c: Canvas, x: Float, y: Float, dp: Float) {
        tinta.style = Paint.Style.STROKE
        tinta.strokeWidth = 2 * dp
        tinta.strokeCap = Paint.Cap.ROUND
        tinta.color = CoresDoHud.TEXTO
        c.drawCircle(x, y, 9 * dp, tinta)
        for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) c.drawLine(x + dx * 12 * dp, y + dy * 12 * dp, x + dx * 17 * dp, y + dy * 17 * dp, tinta)
        tinta.style = Paint.Style.FILL
        c.drawCircle(x, y, 2.5f * dp, tinta)
        tinta.strokeCap = Paint.Cap.BUTT
    }

    /** O volante do DRIVE: aro, miolo e três raios. */
    private fun volante(c: Canvas, x: Float, y: Float, dp: Float) {
        tinta.style = Paint.Style.STROKE
        tinta.strokeWidth = 2.2f * dp
        tinta.strokeCap = Paint.Cap.ROUND
        tinta.color = CoresDoHud.TEXTO
        c.drawCircle(x, y, 13 * dp, tinta)
        for (g in listOf(PI, 0.0, PI / 2)) c.drawLine(x + cos(g).toFloat() * 3 * dp, y + sin(g).toFloat() * 3 * dp, x + cos(g).toFloat() * 13 * dp, y + sin(g).toFloat() * 13 * dp, tinta)
        tinta.style = Paint.Style.FILL
        c.drawCircle(x, y, 3 * dp, tinta)
        tinta.strokeCap = Paint.Cap.BUTT
    }

    /** O nome do controle, 8 dp abaixo da borda de [baixo]. */
    private fun rotulo(c: Canvas, l: Layout, nome: String, x: Float, baixo: Float) =
        escrever(c, nome, x, baixo + 19 * l.dp, 14f, t500, CoresDoHud.TEXTO, Paint.Align.CENTER, sombra = true, dp = l.dp)

    // ---- a arma na mão

    private fun icone(c: Canvas, l: Layout, p: Partida) {
        val j = p.jogador
        caixaDaArma(c, l, l.icone, j.arma, p, destacada = false)
    }

    private fun fileira(c: Canvas, l: Layout, p: Partida, armas: List<Arma>) {
        val rets = l.fileira(armas.size)
        armas.forEachIndexed { i, a -> caixaDaArma(c, l, rets[i], a, p, destacada = a === p.jogador.arma) }
    }

    /** A caixa de uma arma: o desenho dela e, embaixo, a munição ("∞" quando não gasta). Contorno claro na que está na mão. */
    private fun caixaDaArma(c: Canvas, l: Layout, r: Ret, a: Arma, p: Partida, destacada: Boolean) {
        val dp = l.dp
        retf.set(r.e, r.t, r.d, r.b)
        tinta.style = Paint.Style.FILL
        tinta.color = CoresDoHud.com(CoresDoHud.HUD, 0.85f)
        c.drawRoundRect(retf, 12 * dp, 12 * dp, tinta)
        tinta.style = Paint.Style.STROKE
        tinta.strokeWidth = 2 * dp
        tinta.color = if (destacada || r === l.icone) CoresDoHud.TEXTO else CoresDoHud.CONTORNO
        retf.inset(dp, dp)
        c.drawRoundRect(retf, 12 * dp, 12 * dp, tinta)
        icones.getOrPut(a.id) { recortar(a.sprite) }?.let { b ->
            val area = 34 * dp
            val escala = minOf(area / b.width, area / b.height)
            val w = b.width * escala
            val h = b.height * escala
            c.drawBitmap(b, null, RectF(r.cx - w / 2, r.t + 6 * dp + (area - h) / 2, r.cx + w / 2, r.t + 6 * dp + (area + h) / 2), suave)
        }
        val municao = if (a.municao < 0) "∞" else "${p.jogador.municao[a.id] ?: 0}"
        escrever(c, municao, r.cx, r.b - 6 * dp, 14f, t500, CoresDoHud.TEXTO, Paint.Align.CENTER, dp = dp)
    }

    /** O sprite da mão sem a margem transparente, para caber inteiro no ícone. */
    private fun recortar(pixels: IntArray): Bitmap? {
        val lado = sqrt(pixels.size.toDouble()).toInt()
        val caixa = Rect(lado, lado, -1, -1)
        for (i in pixels.indices) if (pixels[i] ushr 24 != 0) {
            val x = i % lado
            val y = i / lado
            caixa.set(minOf(caixa.left, x), minOf(caixa.top, y), maxOf(caixa.right, x), maxOf(caixa.bottom, y))
        }
        if (caixa.right < caixa.left) return null
        val w = caixa.right - caixa.left + 1
        val h = caixa.bottom - caixa.top + 1
        return Bitmap.createBitmap(pixels, caixa.top * lado + caixa.left, lado, w, h, Bitmap.Config.ARGB_8888)
    }

    // ---- o altar e a morte

    /** O título e as duas cartas do altar: o nome em cima, o que muda no meio e, embaixo, o preço. */
    private fun altar(c: Canvas, l: Layout, cartas: List<Pair<String, String?>>) {
        val dp = l.dp
        escrever(c, "Choose one", l.w / 2, l.faixa.b + 30 * dp, 22f, t500, CoresDoHud.TEXTO, Paint.Align.CENTER, sombra = true, dp = dp)
        cartas.forEachIndexed { i, (nome, custo) ->
            val r = l.carta(i)
            retf.set(r.e, r.t, r.d, r.b)
            tinta.style = Paint.Style.FILL
            tinta.color = CoresDoHud.com(CoresDoHud.HUD, 0.97f)
            c.drawRoundRect(retf, 12 * dp, 12 * dp, tinta)
            tinta.style = Paint.Style.STROKE
            tinta.strokeWidth = 2 * dp
            tinta.color = CoresDoHud.CONTORNO
            retf.inset(dp, dp)
            c.drawRoundRect(retf, 12 * dp, 12 * dp, tinta)
            val largura = (r.larg - 48 * dp).toInt()
            val titulo = bloco(nome.substringBefore(": "), t500, 24f * dp, CoresDoHud.TEXTO, largura)
            val detalhe = bloco(nome.substringAfter(": ", ""), t400, 18f * dp, CoresDoHud.APAGADO, largura)
            val preco = bloco(custo?.let { "Trade-off: $it" } ?: "No trade-off", t400, 14f * dp, CoresDoHud.APAGADO, largura)
            val alto = titulo.height + 8 * dp + detalhe.height
            var y = r.t + (r.alt - preco.height - 24 * dp - alto) / 2 + 12 * dp
            for (b in listOf(titulo, detalhe)) {
                c.save(); c.translate(r.cx - largura / 2f, y); b.draw(c); c.restore()
                y += b.height + 8 * dp
            }
            tinta.style = Paint.Style.STROKE
            tinta.strokeWidth = dp
            tinta.color = CoresDoHud.TRILHO
            c.drawLine(r.e + 24 * dp, r.b - 24 * dp - preco.height - 12 * dp, r.d - 24 * dp, r.b - 24 * dp - preco.height - 12 * dp, tinta)
            c.save(); c.translate(r.cx - largura / 2f, r.b - 24 * dp - preco.height); preco.draw(c); c.restore()
        }
    }

    private fun bloco(s: String, t: TextPaint, tamanho: Float, cor: Int, largura: Int): StaticLayout {
        t.textSize = tamanho
        t.color = cor
        t.textAlign = Paint.Align.LEFT
        t.clearShadowLayer()
        return StaticLayout.Builder.obtain(s, 0, s.length, t, largura).setAlignment(Alignment.ALIGN_CENTER).build()
    }

    private fun voltando(c: Canvas, l: Layout, e: Estado) {
        val dp = l.dp
        val meio = (l.faixa.b + l.h) * 0.45f
        escrever(c, "You died", l.w / 2, meio, 44f, t500, CoresDoHud.TEXTO, Paint.Align.CENTER, sombra = true, dp = dp)
        escrever(c, "Back in ${ceil(e.voltandoEm).toInt()} s", l.w / 2, meio + 40 * dp, 26f, t400, CoresDoHud.TEXTO, Paint.Align.CENTER, sombra = true, dp = dp)
    }

    /** Um texto de [tamanho] dp; [sombra] para ler por cima do jogo. */
    private fun escrever(c: Canvas, s: String, x: Float, y: Float, tamanho: Float, t: TextPaint, cor: Int, alinhar: Paint.Align = Paint.Align.LEFT, sombra: Boolean = false, dp: Float) {
        t.textSize = tamanho * dp
        t.color = cor
        t.textAlign = alinhar
        if (sombra) t.setShadowLayer(3 * dp, 0f, dp, 0xFF000000.toInt()) else t.clearShadowLayer()
        c.drawText(s, x, y, t)
    }

    private companion object {
        const val TEMPO_DO_NOME = 2.0
        const val FADE_DO_NOME = 1.5
        /** Meio campo de visão do render (atan 0,75): fora dele o destino ganha a seta na borda. */
        const val CAMPO = 0.64
        const val FUNDO_DO_DIRECIONAL = 0x8C17110F.toInt() // game-hud a 55%
        const val FUNDO_DO_BOTAO = 0xCC17110F.toInt() // game-hud a 80%, sobre o direcional
    }
}
