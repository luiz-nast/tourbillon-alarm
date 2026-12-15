package com.implacavel.alarme.jogo.tela

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout.Alignment
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.implacavel.alarme.jogo.Arma
import com.implacavel.alarme.jogo.Combo
import com.implacavel.alarme.jogo.Destino
import com.implacavel.alarme.jogo.Dificuldade
import com.implacavel.alarme.jogo.Estado
import com.implacavel.alarme.jogo.Fase
import com.implacavel.alarme.jogo.MELHORIAS_GERAIS
import com.implacavel.alarme.jogo.Mapa
import com.implacavel.alarme.jogo.Melhoria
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

/** O que a tela diz ao HUD sobre os dedos: o direcional, os tiros, o arrastar e a fileira de armas. Um só, reescrito a cada quadro. */
class Toque {
    var andarAtivo = false
    var centroX = 0f
    var centroY = 0f
    var andarX = 0.0
    var andarY = 0.0
    var atirando = false
    var fileiraAberta = false
    /** Ainda ninguém tocou a metade esquerda (anda) ou a direita (vira): a dica discreta do gesto segue na tela até o primeiro toque. */
    var dicaDeAndar = true
    var dicaDeVirar = true
}

/** Uma string refeita só quando a [chave] (o valor que a define) muda: o desenho não aloca a cada quadro. */
private class TextoEmCache {
    private var chave = Long.MIN_VALUE
    private var texto = ""
    inline fun obter(k: Long, fazer: () -> String): String {
        if (k != chave) { chave = k; texto = fazer() }
        return texto
    }
}

/** As linhas de uma carta do altar, já medidas: o nome, a que arma vale, o que muda e o preço (só se a melhoria custa algo). */
private class CartaPronta(val titulo: StaticLayout, val contexto: StaticLayout, val detalhe: StaticLayout, val preco: StaticLayout?)

/**
 * O HUD e os controles desenhados por cima do quadro do jogo, na linguagem do design do alarme (Roboto, game-hud, bordas de 2 dp,
 * sem destaque). [etapa] (o "Step 2 of 3", quando a corrente tem mais de uma) ocupa a linha de cima da pastilha das mortes. Guarda só os tempos da animação (marca de acerto, nome do lugar, combo); o que o jogo sabe vem da [Partida].
 * Tudo roda na thread do jogo.
 */
class Hud(ctx: Context, private val etapa: String? = null) {
    private val roboto = ctx.resources.getFont(R.font.roboto)
    // Um Paint por peso, com a variação posta uma vez: trocar o peso no laço do desenho cria um Typeface novo a cada chamada
    private val t400 = textoDePeso(400)
    private val t500 = textoDePeso(500)
    private val t700 = textoDePeso(700)
    private val tinta = Paint(Paint.ANTI_ALIAS_FLAG)
    private val suave = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = true }
    private val chao = Paint(Paint.FILTER_BITMAP_FLAG) // o relevo gira com o jogador: o filtro só suaviza o giro
    private val filtroDaCheia = PorterDuffColorFilter(CoresDoHud.CONTORNO, PorterDuff.Mode.SRC_IN)
    private val filtroDaLimpa = PorterDuffColorFilter(CoresDoHud.com(CoresDoHud.TRILHO, 0.6f), PorterDuff.Mode.SRC_IN)
    private val caminho = Path()
    private val retf = RectF()
    private val icones = HashMap<String, Bitmap?>()
    private val retDoIcone = RectF()
    private val retDoMapa = Rect()
    private val numeros = Array(1000) { it.toString() }
    private val nomesDaDificuldade = Dificuldade.entries.map { it.name.lowercase().replaceFirstChar(Char::titlecase) }
    private val textoDasMortes = TextoEmCache()
    private val textoDoDestino = TextoEmCache()
    private val textoDoRetorno = TextoEmCache()
    private val textoDoRumo = TextoEmCache()
    private val textoDoNome = TextoEmCache()
    private var cartasDe: List<Melhoria>? = null
    private var layoutDasCartas: Layout? = null
    private var cartasProntas = emptyList<CartaPronta>()

    private var marcaDeAcerto = 0.0
    private var naMira = false
    private var destino: Destino? = null
    private var proximo: Destino? = null
    /** O relevo do [relevoDe]: [PX_DO_RELEVO] pixels por célula, o chão claro e a parede vazada; feito uma vez por mapa. */
    private var relevo: Bitmap? = null
    private var relevoDe: Mapa? = null
    private var lugarVisto: String? = null
    private var destinoVisto: Destino? = null
    /** Segundos que faltam do nome do destino novo no rodapé do minimapa: [TEMPO_DO_NOME] cheio, depois o fade. */
    private var tempoDoRumo = 0.0
    private var nomeDoLugar = ""
    private var tempoDoNome = 0.0
    private var tempoDoMapa = TEMPO_DO_NOME + FADE_DO_NOME // o nome do mapa ao abrir a partida: TEMPO_DO_NOME s cheio, depois o fade
    private var sequenciaVista = 0
    private var popDoCombo = 0.0

    private fun textoDePeso(peso: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(roboto, Typeface.NORMAL)
        fontFeatureSettings = "tnum"
        fontVariationSettings = "'wght' $peso"
    }

    /** Avança os tempos de um quadro e lê os eventos (o acerto); e, na [partida], o lugar, o combo e o alvo na mira. */
    fun passo(p: Partida, e: Estado, dt: Double) {
        marcaDeAcerto -= dt
        tempoDoMapa -= dt
        if (tempoDoMapa <= 0) tempoDoNome -= dt // o nome do lugar espera o do mapa
        popDoCombo -= dt
        for (ev in e.eventos) when (ev.tipo) {
            TipoDeEvento.ACERTO -> marcaDeAcerto = 0.2
            else -> Unit
        }
        naMira = p.bichoNaMira
        destino = p.destino
        if (tempoDoMapa <= 0 && tempoDoNome <= 0) tempoDoRumo -= dt // um nome de lugar por vez: o do destino espera o do mapa e o do lugar
        if (destino !== destinoVisto) { destinoVisto = destino; tempoDoRumo = TEMPO_DO_NOME + FADE_DO_NOME }
        proximo = p.lugarSeguinte
        // Só o lugar diferente do último mostrado ganha o nome: quem oscila na borda do raio não o vê de novo a cada passo
        val lugar = p.lugar?.nome
        if (lugar != null && lugar != lugarVisto) {
            lugarVisto = lugar
            nomeDoLugar = lugar
            tempoDoNome = TEMPO_DO_NOME
        }
        val sequencia = p.combo.sequencia
        if (sequencia > sequenciaVista && p.combo.multiplicador >= 2) popDoCombo = 0.25
        sequenciaVista = sequencia
    }

    /** [outras] são as armas do jogador que não estão na mão: a fileira. Com a escolha do altar aberta, só ela e a faixa ficam por cima do véu. */
    fun desenhar(c: Canvas, l: Layout, p: Partida, e: Estado, toque: Toque, outras: List<Arma>) {
        val escolha = if (e.morto) null else e.escolha
        if (e.morto) preencher(c, 0xAA300000.toInt(), l)
        else if (escolha != null) preencher(c, VEU_DO_ALTAR, l)
        else {
            mira(c, l.w / 2, l.h / 2, l.dp)
            destino?.let { setaNaBorda(c, l, p, it.x, it.y) }
            combo(c, l, p)
            if (p.escondido) escrever(c, "Hidden", l.w / 2, l.h / 2 + 44 * l.dp, 16f, t500, CoresDoHud.TEXTO, Paint.Align.CENTER, dp = l.dp, sombra = true)
        }
        faixa(c, l, p, e)
        if (escolha != null) altar(c, l, escolha, p.jogador.arma.nome)
        else {
            nomeDoLugar(c, l, p.mapa.nome)
            minimapa(c, l, p)
            controles(c, l, p, e, toque)
            if (toque.fileiraAberta) fileira(c, l, p, outras)
        }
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
        for (passe in 0..1) {
            tinta.strokeWidth = (if (passe == 0) 5f else 2.5f) * dp
            tinta.color = if (passe == 0) PRETO else cor
            c.drawLine(x - ponta, y, x - folga, y, tinta)
            c.drawLine(x + folga, y, x + ponta, y, tinta)
            c.drawLine(x, y - ponta, x, y - folga, tinta)
            c.drawLine(x, y + folga, x, y + ponta, tinta)
        }
        if (marcaDeAcerto > 0) {
            val expande = (1 - marcaDeAcerto / 0.2).toFloat() * 6 * dp
            val de = 11 * dp + expande
            val ate = 21 * dp + expande
            for (passe in 0..1) {
                tinta.strokeWidth = (if (passe == 0) 5f else 2.5f) * dp
                tinta.color = if (passe == 0) PRETO else CoresDoHud.TEXTO
                for (sx in SINAIS) for (sy in SINAIS) c.drawLine(x + sx * de * 0.7071f, y + sy * de * 0.7071f, x + sx * ate * 0.7071f, y + sy * ate * 0.7071f, tinta)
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
        escrever(c, if (m == 2) "×2" else "×3", x, y, 34f, t700, CoresDoHud.TEXTO, Paint.Align.LEFT, sombra = true, dp = l.dp)
        c.restore()
        val largura = 44 * l.dp * (p.combo.resta / Combo.JANELA).toFloat().coerceIn(0f, 1f)
        tinta.style = Paint.Style.FILL
        tinta.color = CoresDoHud.TEXTO
        c.drawRoundRect(x, y + 8 * l.dp, x + largura, y + 11 * l.dp, 2 * l.dp, 2 * l.dp, tinta)
    }

    // ---- a faixa: mortes, vida, dificuldade

    private fun faixa(c: Canvas, l: Layout, p: Partida, e: Estado) {
        val dp = l.dp
        // Sem barra de lado a lado: cada bloco tem a sua pastilha game-hud a 85%, e a cena aparece inteira entre elas
        val rotuloDasMortes = etapa ?: "Kills"
        val mortes = textoDasMortes.obter(e.mortes.toLong() shl 32 or p.meta.toLong()) { "${e.mortes} of ${p.meta}${if (etapa != null) " kills" else ""}" } // com a etapa na linha de cima, o número diz o que conta
        t400.textSize = 14 * dp
        t500.textSize = 22 * dp
        val larguraDoTexto = maxOf(t400.measureText(rotuloDasMortes), t500.measureText(mortes))
        pastilha(c, dp, l.margemE - 16 * dp, l.topo + 8 * dp, l.margemE + larguraDoTexto + 16 * dp, l.topo + 64 * dp)
        escrever(c, rotuloDasMortes, l.margemE, l.topo + 27 * dp, 14f, t400, CoresDoHud.APAGADO, dp = dp)
        escrever(c, mortes, l.margemE, l.topo + 53 * dp, 22f, t500, CoresDoHud.TEXTO, dp = dp)
        val v = l.vida
        pastilha(c, dp, v.e - 16 * dp, l.topo + 8 * dp, v.d + 16 * dp, l.topo + 64 * dp)
        // Dentro do veículo quem apanha é ele: a pastilha passa a mostrar a vida dele
        val carro = p.dirigindo
        val vida = carro?.let { ceil(it.vida).toInt() } ?: e.vida
        val cheia = if (carro != null) (carro.vida / carro.tipo.vida).toFloat() else e.vida.toFloat() / e.vidaMax
        escrever(c, if (carro != null) "Vehicle" else "Health", v.e, l.topo + 34 * dp, 16f, t500, CoresDoHud.TEXTO, dp = dp)
        escrever(c, if (cabeNoTexto(vida)) numero(vida) else "∞", v.d, l.topo + 34 * dp, 16f, t500, CoresDoHud.TEXTO, Paint.Align.RIGHT, dp = dp)
        retf.set(v.e, l.topo + 44 * dp, v.d, l.topo + 52 * dp)
        tinta.style = Paint.Style.FILL
        tinta.color = CoresDoHud.TRILHO
        c.drawRoundRect(retf, 4 * dp, 4 * dp, tinta)
        tinta.color = CoresDoHud.TEXTO
        retf.right = v.e + v.larg * cheia.coerceIn(0f, 1f)
        c.drawRoundRect(retf, 4 * dp, 4 * dp, tinta)
        val d = l.dificuldade
        pastilha(c, dp, d.e, d.t, d.d, d.b, 24 * dp)
        tinta.style = Paint.Style.STROKE
        tinta.strokeWidth = 2 * dp
        tinta.color = CoresDoHud.CONTORNO
        retf.set(d.e + dp, d.t + dp, d.d - dp, d.b - dp)
        c.drawRoundRect(retf, 28 * dp, 28 * dp, tinta)
        escrever(c, nomesDaDificuldade[p.dificuldade.ordinal], d.cx, d.cy + 5.5f * dp, 16f, t500, CoresDoHud.TEXTO, Paint.Align.CENTER, dp = dp)
    }

    /** O fundo translúcido (game-hud a 85%) só atrás de um bloco de texto do topo. */
    private fun pastilha(c: Canvas, dp: Float, e: Float, t: Float, d: Float, b: Float, raio: Float = 12 * dp) {
        retf.set(e, t, d, b)
        tinta.style = Paint.Style.FILL
        tinta.color = FUNDO_DA_PASTILHA
        c.drawRoundRect(retf, raio, raio, tinta)
    }

    /**
     * O minimapa, com o rumo do jogador em cima, numa janela de [JANELA_DO_MAPA] células em volta dele: o chão do relevo em [CoresDoHud.CONTORNO] nas regiões ainda cheias (a figura) e em [CoresDoHud.TRILHO] a 60% nas limpas (o fundo apagado),
     * os bichos a até [RAIO_DOS_PONTOS] células, o altar (vazado) e o próximo lugar (cheio, afastado do altar se estão juntos), e o jogador (a seta fixa para cima) por cima de tudo; os alvos presos à borda, esmaecidos, se a janela não os alcança.
     * Sem nenhuma região cheia na janela, uma ponta [CoresDoHud.ALERTA] na borda aponta a mais perto. No rodapé da pastilha, o glifo do destino e a distância; ao mudar o lugar, o nome (com reticências) no lugar da distância por [TEMPO_DO_NOME] s.
     */
    private fun minimapa(c: Canvas, l: Layout, p: Partida) {
        val dp = l.dp
        val m = l.minimapa
        val mapa = p.mapa
        pastilha(c, dp, m.e, m.t, m.d, m.b)
        val lado = m.larg - 12 * dp
        val cx = m.cx
        val cy = m.t + 6 * dp + lado / 2 // a moldura é de 6 dp em volta do mapa; o rodapé fica sob ele
        val esc = lado / JANELA_DO_MAPA
        if (relevoDe !== mapa) { // cada célula, PX_DO_RELEVO por PX_DO_RELEVO: as bordas seguem nítidas ao ampliar e girar
            relevoDe = mapa
            val larg = mapa.largura * PX_DO_RELEVO
            relevo = Bitmap.createBitmap(IntArray(larg * mapa.altura * PX_DO_RELEVO) { if (mapa.celula(it % larg / PX_DO_RELEVO, it / larg / PX_DO_RELEVO).andavel) 0xFFFFFFFF.toInt() else 0 }, larg, mapa.altura * PX_DO_RELEVO, Bitmap.Config.ARGB_8888)
        }
        val jx = p.jogador.x
        val jy = p.jogador.y
        val giro = -(p.jogador.angulo + PI / 2) // o rumo do jogador vira o de cima
        val cg = cos(giro).toFloat()
        val sg = sin(giro).toFloat()
        // em pixels: o jogador no centro e o rumo dele em cima
        fun sx(x: Double, y: Double) = cx + ((x - jx) * cg - (y - jy) * sg).toFloat() * esc
        fun sy(x: Double, y: Double) = cy + ((x - jx) * sg + (y - jy) * cg).toFloat() * esc
        caminho.rewind()
        caminho.addRoundRect(cx - lado / 2, cy - lado / 2, cx + lado / 2, cy + lado / 2, 6 * dp, 6 * dp, Path.Direction.CW) // o raio 12 da pastilha menos a moldura de 6 dp
        c.save()
        c.clipPath(caminho)
        tinta.style = Paint.Style.FILL
        tinta.color = CoresDoHud.HUD
        c.drawRect(cx - lado / 2, cy - lado / 2, cx + lado / 2, cy + lado / 2, tinta)
        c.translate(cx, cy)
        c.rotate(Math.toDegrees(giro).toFloat())
        c.scale(esc, esc)
        c.translate(-jx.toFloat(), -jy.toFloat())
        val r = Partida.REGIAO
        val linhas = p.cargas.size / p.colunas
        val ry0 = ((jy.toInt() - ALCANCE_DO_MAPA) / r).coerceAtLeast(0)
        val ry1 = ((jy.toInt() + ALCANCE_DO_MAPA) / r).coerceAtMost(linhas - 1)
        val rx0 = ((jx.toInt() - ALCANCE_DO_MAPA) / r).coerceAtLeast(0)
        val rx1 = ((jx.toInt() + ALCANCE_DO_MAPA) / r).coerceAtMost(p.colunas - 1)
        var vista = false // alguma região cheia aparece na janela?
        // o relevo é uma máscara branca: cada região o pinta da sua cor (a cheia clara, a limpa apagada), a parede fica o fundo
        for (ry in ry0..ry1) for (rx in rx0..rx1) {
            val cheia = p.cheia(ry * p.colunas + rx)
            retDoMapa.set(rx * r * PX_DO_RELEVO, ry * r * PX_DO_RELEVO, minOf((rx + 1) * r, mapa.largura) * PX_DO_RELEVO, minOf((ry + 1) * r, mapa.altura) * PX_DO_RELEVO)
            retDoIcone.set(rx * r.toFloat(), ry * r.toFloat(), minOf((rx + 1) * r, mapa.largura).toFloat(), minOf((ry + 1) * r, mapa.altura).toFloat())
            chao.colorFilter = if (cheia) filtroDaCheia else filtroDaLimpa
            c.drawBitmap(relevo!!, retDoMapa, retDoIcone, chao)
            if (cheia && !vista) vista = abs(sx((rx + 0.5) * r, (ry + 0.5) * r) - cx) <= lado / 2 + r / 2 * esc && abs(sy((rx + 0.5) * r, (ry + 0.5) * r) - cy) <= lado / 2 + r / 2 * esc
        }
        c.restore()
        c.save()
        c.clipPath(caminho)
        val folga = lado / 2 - 7 * dp
        if (!vista) { // nenhuma cheia na janela: a ponta na borda diz para que lado a mais perto fica
            var ox = 0f
            var oy = 0f
            var perto = Float.MAX_VALUE
            for (g in p.cargas.indices) if (p.cheia(g)) {
                val x = sx((g % p.colunas + 0.5) * r, (g / p.colunas + 0.5) * r) - cx
                val y = sy((g % p.colunas + 0.5) * r, (g / p.colunas + 0.5) * r) - cy
                if (hypot(x, y) < perto) { perto = hypot(x, y); ox = x; oy = y }
            }
            if (perto < Float.MAX_VALUE) {
                val k = folga / maxOf(abs(ox), abs(oy))
                val ux = ox / perto
                val uy = oy / perto
                val bx = cx + ox * k
                val by = cy + oy * k
                caminho.rewind()
                caminho.moveTo(bx + ux * 5 * dp, by + uy * 5 * dp)
                caminho.lineTo(bx - ux * 3 * dp - uy * 4.5f * dp, by - uy * 3 * dp + ux * 4.5f * dp)
                caminho.lineTo(bx - ux * 3 * dp + uy * 4.5f * dp, by - uy * 3 * dp - ux * 4.5f * dp)
                caminho.close()
                contornar(c, CoresDoHud.ALERTA, dp)
            }
        }
        tinta.style = Paint.Style.FILL // os bichos por baixo dos alvos e da seta: o que importa é o rumo
        for (miolo in 0..1) { // os contornos de todos antes dos miolos: os pontos que se tocam viram uma mancha só (um bando), não uma pilha de moedas
            tinta.color = if (miolo == 0) CoresDoHud.HUD else CoresDoHud.ALERTA
            for (b in p.bichos) if (!b.oculto && b.fase != Fase.MORRENDO && hypot(b.x - jx, b.y - jy) <= RAIO_DOS_PONTOS) c.drawCircle(sx(b.x, b.y), sy(b.x, b.y), (3.5f - miolo) * dp, tinta)
        }
        marcaX = Float.POSITIVE_INFINITY
        destino?.takeIf { it.altar }?.let { marca(c, sx(it.x, it.y), sy(it.x, it.y), cx, cy, folga, true, dp) }
        if (destino?.altar != true) proximo?.let { marca(c, sx(it.x, it.y), sy(it.x, it.y), cx, cy, folga, false, dp) } // com o altar de destino, só ele é alvo cheio
        caminho.rewind()
        for (k in 0..2) {
            val u = (-PI / 2 + PONTAS_DO_JOGADOR[k]).toFloat()
            val raio = (if (k == 0) 8 else 5) * dp
            if (k == 0) caminho.moveTo(cx + cos(u) * raio, cy + sin(u) * raio) else caminho.lineTo(cx + cos(u) * raio, cy + sin(u) * raio)
        }
        caminho.close()
        contornar(c, CoresDoHud.TEXTO, dp)
        c.restore()
        destino?.let { d ->
            val base = m.b - 5 * dp
            val m0 = hypot(d.x - jx, d.y - jy).toInt()
            val metros = textoDoDestino.obter(m0.toLong()) { "$m0 m" }
            val e = m.e + 6 * dp
            val r = (if (d.altar) 6 else 5) * dp
            val x = e + 2 * r + 6 * dp
            val alfa = if (d.altar) 0f else (tempoDoRumo / FADE_DO_NOME).toFloat().coerceIn(0f, 1f) // o nome do lugar novo ocupa o lugar da distância e some, e então a distância volta
            t500.textSize = 16 * dp
            t400.textSize = 14 * dp
            if (alfa == 0f) {
                losango(c, e + r, base - 5 * dp, r, d.altar, CoresDoHud.TEXTO, dp)
                escrever(c, metros, x, base, 16f, t500, CoresDoHud.TEXTO, dp = dp)
            } else escrever(c, textoDoRumo.obter(d.nome.hashCode().toLong()) { TextUtils.ellipsize(d.nome, t400, m.d - 6 * dp - e, TextUtils.TruncateAt.END).toString() }, e, base, 14f, t400, CoresDoHud.com(CoresDoHud.APAGADO, alfa), dp = dp) // o nome ocupa o lugar do glifo e da distância
            if (d.altar && x + t500.measureText(metros) + 4 * dp + t400.measureText(d.nome) <= m.d - 6 * dp) escrever(c, d.nome, m.d - 6 * dp, base, 14f, t400, CoresDoHud.APAGADO, Paint.Align.RIGHT, dp = dp)
        }
    }

    /** Preenche o [caminho] em [cor] com o contorno escuro de 2 passes (a seta do jogador, a ponta da região): lê em qualquer fundo. */
    private fun contornar(c: Canvas, cor: Int, dp: Float) {
        tinta.style = Paint.Style.FILL_AND_STROKE
        tinta.strokeJoin = Paint.Join.ROUND
        for (passe in 0..1) {
            tinta.color = if (passe == 0) CoresDoHud.HUD else cor
            tinta.strokeWidth = (if (passe == 0) 4 else 1) * dp
            c.drawPath(caminho, tinta)
        }
        tinta.strokeJoin = Paint.Join.MITER
    }

    /** Onde a última marca ficou: a seguinte se afasta dela [SEPARACAO_DAS_MARCAS] dp se está mais perto (o lugar no mesmo rumo do altar não vira um símbolo só). */
    private var marcaX = 0f
    private var marcaY = 0f

    /** O losango do altar (vazado, 6 dp de meia diagonal) ou do lugar (cheio, 5 dp) em ([x], [y]): a [PISO_DA_MARCA] dp do centro no mínimo, no mesmo rumo, para não se embolar com a ponta da seta; se a janela não o alcança, fica preso à borda (a [folga] do centro) e esmaecido. */
    private fun marca(c: Canvas, x: Float, y: Float, cx: Float, cy: Float, folga: Float, altar: Boolean, dp: Float) {
        var dx = x - cx
        var dy = y - cy
        var d = hypot(dx, dy)
        if (d == 0f) { dy = -1f; d = 1f }
        val k = if (d < PISO_DA_MARCA * dp) PISO_DA_MARCA * dp / d else 1f
        var px = cx + dx * k
        var py = cy + dy * k
        val junto = hypot(px - marcaX, py - marcaY)
        if (junto < SEPARACAO_DAS_MARCAS * dp) { // para fora do outro, ou no rumo do centro se caíram no mesmo ponto
            val a = SEPARACAO_DAS_MARCAS * dp - junto
            px += (if (junto > 1f) (px - marcaX) / junto else dx / d) * a
            py += (if (junto > 1f) (py - marcaY) / junto else dy / d) * a
        }
        val longe = maxOf(abs(px - cx), abs(py - cy))
        val preso = longe > folga
        val ajuste = if (preso) folga / longe else 1f // preso à borda pelo raio, como a ponta da região: o rumo não vira o do canto
        marcaX = cx + (px - cx) * ajuste
        marcaY = cy + (py - cy) * ajuste
        losango(c, marcaX, marcaY, (if (altar) 6 else 5) * dp, altar, CoresDoHud.com(CoresDoHud.TEXTO, if (preso) 0.7f else 1f), dp)
    }

    /** Losango cheio (o lugar) ou vazado (o altar), de meia diagonal [r] e da [cor], com o contorno escuro de 4 dp (o traço do vazado é o de 2 dp da dificuldade). */
    private fun losango(c: Canvas, x: Float, y: Float, r: Float, vazado: Boolean, cor: Int, dp: Float) {
        caminho.rewind()
        caminho.moveTo(x, y - r); caminho.lineTo(x + r, y); caminho.lineTo(x, y + r); caminho.lineTo(x - r, y); caminho.close()
        tinta.style = Paint.Style.STROKE
        tinta.strokeWidth = 4 * dp
        tinta.color = CoresDoHud.HUD
        c.drawPath(caminho, tinta)
        tinta.style = if (vazado) Paint.Style.STROKE else Paint.Style.FILL
        tinta.strokeWidth = 2 * dp
        tinta.color = cor
        c.drawPath(caminho, tinta)
    }

    /** O ângulo do destino em relação ao rumo do jogador, de -pi a pi (positivo = à direita). */
    private fun erroAte(p: Partida, x: Double, y: Double) =
        (atan2(y - p.jogador.y, x - p.jogador.x) - p.jogador.angulo + PI).mod(2 * PI) - PI

    /** Fora do campo de visão, só uma ponta de seta grande na borda aponta de que lado fica o destino: sem círculo, para não parecer botão. */
    private fun setaNaBorda(c: Canvas, l: Layout, p: Partida, x: Double, y: Double) {
        val erro = erroAte(p, x, y)
        if (abs(erro) < CAMPO) return
        val dp = l.dp
        val s = if (erro > 0) 1 else -1
        val cx = if (s > 0) l.w - l.seguraD - 20 * dp else l.seguraE + 20 * dp
        val cy = l.h * 0.46f // entre o Fire de cima e o direcional, longe do ícone da arma
        tinta.style = Paint.Style.STROKE
        tinta.strokeCap = Paint.Cap.ROUND
        tinta.strokeJoin = Paint.Join.ROUND
        caminho.rewind()
        caminho.moveTo(cx - s * 6 * dp, cy - 17 * dp); caminho.lineTo(cx + s * 6 * dp, cy); caminho.lineTo(cx - s * 6 * dp, cy + 17 * dp)
        for (passe in 0..1) {
            tinta.strokeWidth = (if (passe == 0) 8f else 4.5f) * dp
            tinta.color = if (passe == 0) PRETO else CoresDoHud.TEXTO
            c.drawPath(caminho, tinta)
        }
        tinta.strokeCap = Paint.Cap.BUTT
        tinta.strokeJoin = Paint.Join.MITER
    }

    /**
     * Ao abrir a partida, o nome do [mapa] é o título: uma pastilha game-hud no eixo da mira, [TEMPO_DO_NOME] s cheia e depois em fade.
     * O nome do lugar ("Now entering", em duas linhas) vem na mesma pastilha quando ele acaba, de uma vez, e some em fade até completar [TEMPO_DO_NOME] s.
     */
    private fun nomeDoLugar(c: Canvas, l: Layout, mapa: String) {
        val dp = l.dp
        val noMapa = tempoDoMapa > 0
        val tempo = if (noMapa) tempoDoMapa else tempoDoNome
        if (tempo <= 0) return
        val alfa = (tempo / FADE_DO_NOME).toFloat().coerceIn(0f, 1f)
        val titulo = if (noMapa) mapa else nomeDoLugar
        val y = l.faixa.b + 44 * dp
        val cabe = l.larguraDoNome - 32 * dp // o texto, sem o preenchimento de 16 dp de cada lado
        t500.textSize = 28 * dp
        val tamanho = if (t500.measureText(titulo) <= cabe) 28f else 22f // o nome comprido desce um degrau e, se ainda não cabe, ganha reticências
        t500.textSize = tamanho * dp
        val texto = if (t500.measureText(titulo) <= cabe) titulo else textoDoNome.obter(titulo.hashCode() * 31L + cabe.toInt()) { TextUtils.ellipsize(titulo, t500, cabe, TextUtils.TruncateAt.END).toString() }
        val meia = t500.measureText(texto) / 2 + 16 * dp
        tinta.style = Paint.Style.FILL
        tinta.color = CoresDoHud.com(FUNDO_DA_PASTILHA, alfa * (FUNDO_DA_PASTILHA ushr 24) / 255f)
        retf.set(l.w / 2 - meia, y - (if (noMapa) 28 else 40) * dp, l.w / 2 + meia, y + 20 * dp)
        c.drawRoundRect(retf, 12 * dp, 12 * dp, tinta)
        if (!noMapa) escrever(c, "Now entering", l.w / 2, y - 20 * dp, 14f, t500, CoresDoHud.com(CoresDoHud.APAGADO, alfa), Paint.Align.CENTER, dp = dp)
        escrever(c, texto, l.w / 2, y + (if (noMapa) 6 else 10) * dp, tamanho, t500, CoresDoHud.com(CoresDoHud.TEXTO, alfa), Paint.Align.CENTER, dp = dp)
    }

    // ---- os controles

    /** A dica do arrastar que vira, até o primeiro toque. A tela a desenha antes da arma na mão, para a arma ficar por cima e a primeira imagem do jogo sair limpa. */
    fun dicaDeVirar(c: Canvas, l: Layout, t: Toque) {
        if (!t.dicaDeVirar) return
        val dp = l.dp
        val v = l.virar
        circulo(c, dp, v.x, v.y, v.r, false, FUNDO_DO_BOTAO, DICA)
        seta(c, v.x - 7 * dp, v.y, dp, -1f, 0f, DICA)
        seta(c, v.x + 7 * dp, v.y, dp, 1f, 0f, DICA)
        rotulo(c, l, "Turn", v.x, v.y + v.r)
    }

    private fun controles(c: Canvas, l: Layout, p: Partida, e: Estado, t: Toque) {
        val dp = l.dp
        val ativo = t.andarAtivo
        val dir = l.direcional
        // O direcional nasce onde o dedo toca: parado, só resta uma dica apagada, até o primeiro toque. O de virar é a mesma dica, na metade da direita.
        if (ativo || t.dicaDeAndar) {
            val cx = if (ativo) t.centroX else dir.x
            val cy = if (ativo) t.centroY else dir.y
            val alfa = if (ativo) 1f else DICA
            circulo(c, dp, cx, cy, dir.r, ativo, FUNDO_DO_DIRECIONAL, alfa)
            val px = cx + (if (ativo) t.andarX else 0.0).toFloat() * dir.r
            val py = cy - (if (ativo) t.andarY else 0.0).toFloat() * dir.r
            circulo(c, dp, px, py, 28 * dp, ativo, FUNDO_DO_BOTAO, alfa)
            seta(c, px, py - 6 * dp, dp, 0f, -1f, alfa)
            seta(c, px, py + 6 * dp, dp, 0f, 1f, alfa)
            if (!ativo) rotulo(c, l, "Walk", cx, cy + dir.r)
        }
        botaoDeTiro(c, l, l.tiroD, t)
        botaoDeTiro(c, l, l.tiroE, t)
        caixaDaArma(c, l, l.icone, p.jogador.arma, p)
        if (e.podeDirigir && !t.fileiraAberta) {
            val d = l.dirigir
            circulo(c, dp, d.x, d.y, d.r, false, FUNDO_DO_BOTAO)
            volante(c, d.x, d.y, dp)
            rotulo(c, l, if (e.emVeiculo) "Exit" else "Drive", d.x, d.y + d.r)
        }
    }

    private fun botaoDeTiro(c: Canvas, l: Layout, b: Circulo, t: Toque) {
        circulo(c, l.dp, b.x, b.y, b.r, t.atirando, FUNDO_DO_BOTAO)
        alvoDoTiro(c, b.x, b.y, l.dp)
        rotulo(c, l, "Fire", b.x, b.y + b.r)
    }

    /** Um círculo translúcido game-hud de borda 2 dp: game-outline, e game-text enquanto [aceso] (um dedo nele). */
    private fun circulo(c: Canvas, dp: Float, x: Float, y: Float, raio: Float, aceso: Boolean, fundo: Int, alfa: Float = 1f) {
        tinta.style = Paint.Style.FILL
        tinta.color = CoresDoHud.com(fundo, alfa * (fundo ushr 24) / 255f)
        c.drawCircle(x, y, raio, tinta)
        tinta.style = Paint.Style.STROKE
        tinta.strokeWidth = 2 * dp
        tinta.color = CoresDoHud.com(if (aceso) CoresDoHud.TEXTO else CoresDoHud.CONTORNO, alfa)
        c.drawCircle(x, y, raio - dp, tinta)
    }

    /** Uma ponta de seta (>) de 5 dp apontando para ([dx], [dy]), centrada em ([x], [y]). */
    private fun seta(c: Canvas, x: Float, y: Float, dp: Float, dx: Float, dy: Float, alfa: Float = 1f) {
        tinta.style = Paint.Style.STROKE
        tinta.strokeWidth = 2.2f * dp
        tinta.strokeCap = Paint.Cap.ROUND
        tinta.strokeJoin = Paint.Join.ROUND
        tinta.color = CoresDoHud.com(CoresDoHud.TEXTO, alfa)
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
        for (k in 0..3) c.drawLine(x + DX[k] * 12 * dp, y + DY[k] * 12 * dp, x + DX[k] * 17 * dp, y + DY[k] * 17 * dp, tinta)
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
        for (g in RAIOS_DO_VOLANTE) c.drawLine(x + cos(g).toFloat() * 3 * dp, y + sin(g).toFloat() * 3 * dp, x + cos(g).toFloat() * 13 * dp, y + sin(g).toFloat() * 13 * dp, tinta)
        tinta.style = Paint.Style.FILL
        c.drawCircle(x, y, 3 * dp, tinta)
        tinta.strokeCap = Paint.Cap.BUTT
    }

    /** O nome do controle, 8 dp abaixo da borda de [baixo]. */
    private fun rotulo(c: Canvas, l: Layout, nome: String, x: Float, baixo: Float) =
        escrever(c, nome, x, baixo + 19 * l.dp, 14f, t500, CoresDoHud.TEXTO, Paint.Align.CENTER, sombra = true, dp = l.dp)

    // ---- a arma na mão

    private fun fileira(c: Canvas, l: Layout, p: Partida, outras: List<Arma>) {
        for (i in 0 until minOf(outras.size, l.fileira.size)) caixaDaArma(c, l, l.fileira[i], outras[i], p)
    }

    /** A caixa de uma arma: o desenho dela, o nome e, embaixo, a munição ("∞" quando não gasta). Contorno game-outline em todas. */
    private fun caixaDaArma(c: Canvas, l: Layout, r: Ret, a: Arma, p: Partida) {
        val dp = l.dp
        retf.set(r.e, r.t, r.d, r.b)
        tinta.style = Paint.Style.FILL
        tinta.color = CoresDoHud.com(CoresDoHud.HUD, 0.85f)
        c.drawRoundRect(retf, 12 * dp, 12 * dp, tinta)
        tinta.style = Paint.Style.STROKE
        tinta.strokeWidth = 2 * dp
        tinta.color = CoresDoHud.CONTORNO
        retf.inset(dp, dp)
        c.drawRoundRect(retf, 12 * dp, 12 * dp, tinta)
        icones.getOrPut(a.id) { recortar(a.sprite) }?.let { b ->
            val area = 28 * dp
            val escala = minOf(area / b.width, area / b.height)
            val w = b.width * escala
            val h = b.height * escala
            retDoIcone.set(r.cx - w / 2, r.t + 5 * dp + (area - h) / 2, r.cx + w / 2, r.t + 5 * dp + (area + h) / 2)
            c.drawBitmap(b, null, retDoIcone, suave)
        }
        t500.textSize = 11 * dp
        escrever(c, a.nome, r.cx, r.t + 46 * dp, 11f, t500, CoresDoHud.APAGADO, Paint.Align.CENTER, dp = dp)
        escrever(c, if (a.municao < 0) "∞" else numero(p.jogador.municao[a.id] ?: 0), r.cx, r.b - 6 * dp, 14f, t500, CoresDoHud.TEXTO, Paint.Align.CENTER, dp = dp)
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

    /** O título e as duas cartas do altar: o nome em cima, o que muda no meio e, embaixo, o preço (se custa algo). */
    private fun altar(c: Canvas, l: Layout, escolha: List<Melhoria>, arma: String) {
        val dp = l.dp
        escrever(c, "Choose one", l.w / 2, l.faixa.b + 30 * dp, 22f, t500, CoresDoHud.TEXTO, Paint.Align.CENTER, sombra = true, dp = dp)
        val prontas = cartasDoAltar(l, escolha, arma)
        for (i in 0 until minOf(prontas.size, l.cartas.size)) {
            val r = l.cartas[i]
            val k = prontas[i]
            retf.set(r.e, r.t, r.d, r.b)
            tinta.style = Paint.Style.FILL
            tinta.color = CoresDoHud.HUD
            c.drawRoundRect(retf, 12 * dp, 12 * dp, tinta)
            tinta.style = Paint.Style.STROKE
            tinta.strokeWidth = 2 * dp
            tinta.color = CoresDoHud.CONTORNO
            retf.inset(dp, dp)
            c.drawRoundRect(retf, 12 * dp, 12 * dp, tinta)
            // A mesma grade nas duas cartas: tudo alinhado ao topo (12 dp) e à esquerda (24 dp); o preço no pé, sob uma linha (cabe nos 112 dp que sobram com o pé de 128 dp do app)
            val x = r.e + 24 * dp
            val rodape = k.preco?.let { it.height + 12 * dp } ?: 0f
            var y = r.t + 12 * dp
            for (b in listOf(k.titulo, k.contexto, k.detalhe)) { c.save(); c.translate(x, y); b.draw(c); c.restore(); y += b.height + 2 * dp }
            if (k.preco != null) {
                tinta.strokeWidth = dp
                tinta.color = CoresDoHud.TRILHO
                val linha = r.b - rodape
                c.drawLine(r.e + 24 * dp, linha, r.d - 24 * dp, linha, tinta)
                c.save(); c.translate(x, linha + 6 * dp); k.preco.draw(c); c.restore()
            }
        }
    }

    /** As cartas medidas, refeitas só quando a escolha (ou a tela) muda: medir texto a cada quadro seria o maior custo do HUD. */
    private fun cartasDoAltar(l: Layout, escolha: List<Melhoria>, arma: String): List<CartaPronta> {
        if (escolha !== cartasDe || l !== layoutDasCartas) {
            cartasDe = escolha
            layoutDasCartas = l
            val dp = l.dp
            val largura = (l.cartas[0].larg - 48 * dp).toInt()
            cartasProntas = escolha.map { m ->
                CartaPronta(
                    bloco(m.nome.substringBefore(": "), t500, 20f * dp, CoresDoHud.TEXTO, largura),
                    bloco(if (m in MELHORIAS_GERAIS) "All weapons" else arma, t400, 14f * dp, CoresDoHud.APAGADO, largura),
                    bloco(m.nome.substringAfter(": ", "").replaceFirstChar { it.uppercase() }, t400, 16f * dp, CoresDoHud.APAGADO, largura),
                    m.custo?.let { bloco("Trade-off: $it", t400, 14f * dp, CoresDoHud.APAGADO, largura) },
                )
            }
        }
        return cartasProntas
    }

    /** Um bloco de texto com o próprio Paint (cópia de [base]): o StaticLayout o usa de novo a cada desenho. */
    private fun bloco(s: String, base: TextPaint, tamanho: Float, cor: Int, largura: Int): StaticLayout {
        val t = TextPaint(base).apply {
            textSize = tamanho
            color = cor
            textAlign = Paint.Align.LEFT
            clearShadowLayer()
        }
        return StaticLayout.Builder.obtain(s, 0, s.length, t, largura).setAlignment(Alignment.ALIGN_CENTER).build()
    }

    private fun voltando(c: Canvas, l: Layout, e: Estado) {
        val dp = l.dp
        val meio = l.faixa.b + (l.h - l.faixa.b) * 0.2f // no terço de cima: embaixo fica a arma na mão
        escrever(c, "You died", l.w / 2, meio, 44f, t500, CoresDoHud.TEXTO, Paint.Align.CENTER, sombra = true, dp = dp)
        escrever(c, textoDoRetorno.obter(ceil(e.voltandoEm).toLong()) { "Back in ${ceil(e.voltandoEm).toInt()} s" }, l.w / 2, meio + 40 * dp, 26f, t400, CoresDoHud.TEXTO, Paint.Align.CENTER, sombra = true, dp = dp)
    }

    private fun numero(n: Int) = if (n in numeros.indices) numeros[n] else n.toString()

    /** Um texto de [tamanho] dp; [sombra]: um contorno preto por baixo (o da mira), para ler por cima de qualquer chão do jogo. */
    private fun escrever(c: Canvas, s: String, x: Float, y: Float, tamanho: Float, t: TextPaint, cor: Int, alinhar: Paint.Align = Paint.Align.LEFT, sombra: Boolean = false, dp: Float) {
        t.textSize = tamanho * dp
        t.textAlign = alinhar
        if (sombra) {
            t.style = Paint.Style.FILL_AND_STROKE
            t.strokeWidth = 3 * dp
            t.strokeJoin = Paint.Join.ROUND
            t.color = PRETO
            c.drawText(s, x, y, t)
            t.style = Paint.Style.FILL
        }
        t.color = cor
        c.drawText(s, x, y, t)
    }

    private companion object {
        const val PRETO = 0xFF000000.toInt()
        const val VEU_DO_ALTAR = 0xB317110F.toInt() // game-hud a 70%
        val SINAIS = intArrayOf(-1, 1)
        val DX = intArrayOf(1, -1, 0, 0)
        val DY = intArrayOf(0, 0, 1, -1)
        val RAIOS_DO_VOLANTE = doubleArrayOf(PI, 0.0, PI / 2)
        /** O minimapa: as células de lado da janela, o raio (em células) dos bichos que viram ponto, o chão do relevo e as pontas da seta do jogador (a de frente, as de trás). */
        const val JANELA_DO_MAPA = 36
        const val RAIO_DOS_PONTOS = 14.0
        /** Quantas células o relevo vai além do jogador: a meia diagonal da janela, para o mapa girado não mostrar canto vazio. */
        const val ALCANCE_DO_MAPA = 26
        /** Os pixels do relevo por célula (o mapa cresce 2,3x na tela: com 3, a borda da parede fica firme) e a distância mínima (dp) entre o altar e o lugar no mapa. */
        const val PX_DO_RELEVO = 3
        const val SEPARACAO_DAS_MARCAS = 14
        /** A menor distância (dp) do losango ao centro do mapa: a ponta da seta do jogador chega a 8. */
        const val PISO_DA_MARCA = 18
        val PONTAS_DO_JOGADOR = doubleArrayOf(0.0, 2.5, -2.5)
        const val TEMPO_DO_NOME = 2.0
        const val FADE_DO_NOME = 1.5
        /** Meio campo de visão do render (atan 0,75): fora dele o destino ganha a seta na borda. */
        const val CAMPO = 0.64
        const val FUNDO_DA_PASTILHA = 0xD917110F.toInt() // game-hud a 85%
        /** A opacidade da dica do direcional e do virar, antes do primeiro toque. */
        const val DICA = 0.4f
        const val FUNDO_DO_DIRECIONAL = 0x8C17110F.toInt() // game-hud a 55%
        const val FUNDO_DO_BOTAO = 0xCC17110F.toInt() // game-hud a 80%, sobre o direcional
    }
}
