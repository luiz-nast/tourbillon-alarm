package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.Pintura.T
import com.implacavel.alarme.jogo.Tema.Companion.CEU_A
import com.implacavel.alarme.jogo.Tema.Companion.CEU_L
import java.util.IdentityHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Semaphore
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * O raycaster crescido, em software: céu em panorama, chão e teto texturizados (floor casting), paredes de alturas diferentes
 * (cada raio guarda todas as paredes baixas até uma alta, e desenha de trás para a frente; janela com vidro azulado; telhado no
 * topo da fachada), porta que levanta, sprites com sombra no chão e profundidade, partículas, luz e névoa do tema, a arma na mão
 * e os efeitos de tela (tremor, flash do cano, vermelho do dano). Escreve ARGB direto num IntArray; as faixas rodam em paralelo
 * no [executor] que a tela entrega, em [faixas] partes: o chamador roda a primeira e espera as outras (no teste, uma só).
 * O alcance de desenho é a névoa: onde ela cobre tudo, nada mais se calcula. Depois de aquecido o render não aloca nada por quadro
 * (o executor da tela, ao receber as faixas, aloca um nó de fila por faixa e por fase: poucas centenas de bytes).
 * A arma na mão não é daqui: a tela a desenha em resolução cheia (`ArmaNaTela`), e os efeitos das armas (chama, raio, brasa) entram como sprites. Um quadro por vez: guarda o estado do quadro em campos.
 */
class Render(private val executor: ExecutorService, private val faixas: Int = 1) {
    private class Faixa {
        val dist = DoubleArray(MAX_BATIDAS)
        val celula = IntArray(MAX_BATIDAS)
        val lado = IntArray(MAX_BATIDAS)
        val u = IntArray(MAX_BATIDAS)
        /** O raio chegou nesta batida vindo de uma célula sem teto (de fora): só então o telhado aparece. */
        val fora = BooleanArray(MAX_BATIDAS)
        val topo = DoubleArray(MAX_BATIDAS)
    }

    private lateinit var buf: IntArray
    private lateinit var partida: Partida
    private lateinit var mapa: Mapa
    private var largura = 0
    private var altura = 0
    private var meio = 0
    private var foco = 0.0
    private var olho = OLHO
    private var plano = PLANO
    private var px = 0.0
    private var py = 0.0
    private var dirX = 0.0
    private var dirY = 0.0
    private var planoX = 0.0
    private var planoY = 0.0
    private var kLuz = 0.0
    private var visibilidade = 1.0
    private var alcance = ALCANCE
    private var nevoaCor = 0
    private var ceu = IntArray(0)
    /** A silhueta do marco no céu (nula quando o marco está dentro do alcance), a coluna do panorama onde ela se desloca e quanto da névoa cobre o céu. */
    private var silhueta: IntArray? = null
    private var marcoU = 0
    /** Quanto a silhueta encolhe com a distância, em 1/256: a de [ALCANCE] é o tamanho cheio. */
    private var marcoEscala = 256
    private var ceuNevoa = 0
    private var ceuSoma = 0
    private var quadro = 0

    // O que o mapa diz de cada célula, resolvido uma vez por mapa. Paredes e telhados ficam de lado (coluna por coluna) para a leitura vertical ser contínua.
    private var mapaDoCache: Mapa? = null
    private var mw = 0
    private var mh = 0
    private var pisoDe = emptyArray<IntArray>()
    private var tetoDe = emptyArray<IntArray?>()
    private var paredeDe = emptyArray<IntArray?>()
    private var telhadoDe = emptyArray<IntArray?>()
    private var alturaDe = FloatArray(0)
    /** A parede mais alta do mapa (no mínimo [ALTA]): só uma dessas fecha o raio, para as mais baixas não esconderem o que sobe atrás delas. */
    private var alturaMax = ALTA
    private var janelaDe = BooleanArray(0)
    private var temTeto = false

    // Tabelas por largura e altura do quadro
    private var camera = DoubleArray(0)
    private var ceuDaColuna = DoubleArray(0)
    private var ex = IntArray(0)
    private var ey = IntArray(0)

    // Por coluna: o céu; a distância da primeira parede de pé e da última do raio; o topo da primeira (o sprite atrás de uma parede baixa aparece acima dela);
    // e a primeira janela do raio, mesmo atrás de uma mureta: a distância, o topo, a faixa do vidro (o sprite atrás dela só aparece no vidro) e se o vidro já quebrou
    private var ceuU = IntArray(0)
    private var zPerto = DoubleArray(0)
    private var topoPerto = IntArray(0)
    /** Por coluna e batida: a distância da parede e o menor topo (linha da tela) entre ela e as mais perto que escondem sprite; [nBatidas] diz quantas valem na coluna. */
    private var nBatidas = IntArray(0)
    private var bDist = DoubleArray(0)
    private var bTopo = IntArray(0)
    private var zJanela = DoubleArray(0)
    private var topoJanela = IntArray(0)
    private var vidroDe = IntArray(0)
    private var vidroAte = IntArray(0)
    private var vidroLimpo = BooleanArray(0)

    // Sprites visíveis do quadro, já projetados, do mais longe para o mais perto
    private val sProf = DoubleArray(MAX_SPRITES)
    private val sCentro = IntArray(MAX_SPRITES)
    private val sLarg = IntArray(MAX_SPRITES)
    private val sAlt = IntArray(MAX_SPRITES)
    private val sTopo = IntArray(MAX_SPRITES)
    private val sLado = IntArray(MAX_SPRITES)
    private val sTex = arrayOfNulls<IntArray>(MAX_SPRITES)
    private val sSombra = BooleanArray(MAX_SPRITES)
    /** A profundidade (os bits do double, que ordenam como número) com o índice do sprite nos 10 bits de baixo: um sort de longs ordena sem alocar. */
    private val chaves = LongArray(MAX_SPRITES)
    private var nSprites = 0

    // Partículas do quadro: o quadrado na tela, a profundidade e a cor
    private val pX = IntArray(Particulas.MAX)
    private val pY = IntArray(Particulas.MAX)
    private val pTam = IntArray(Particulas.MAX)
    private val pProf = DoubleArray(Particulas.MAX)
    private val pCor = IntArray(Particulas.MAX)
    private var nParticulas = 0

    /** A linha da boca da arma na tela, onde o flash do cano centra. */
    private val bocaY get() = altura * 17 / 32
    private var flash = 0
    private var dor = 0

    // O trabalho em faixas: o chamador roda a faixa 0 e espera as outras no semáforo
    private val cenas = Array(faixas) { Faixa() }
    private val pronto = Semaphore(0)
    @Volatile private var falha: Throwable? = null
    private var fase = 0
    private var total = 0
    private val tarefas = Array(faixas) { i -> Runnable { try { trabalhar(i) } catch (e: Throwable) { falha = e } finally { pronto.release() } } }

    private val nsDaFase = LongArray(FASES)
    private var quadrosMedidos = 0

    /** O tempo médio de cada fase desde a última chamada (e zera): para o log de desempenho. */
    fun resumoDasFases(): String {
        val n = quadrosMedidos.coerceAtLeast(1)
        val r = "chão ${"%.1f".format(nsDaFase[CHAO] / 1e6 / n)}, paredes ${"%.1f".format(nsDaFase[PAREDES] / 1e6 / n)}, sprites ${"%.1f".format(nsDaFase[SPRITES] / 1e6 / n)}, efeitos ${"%.1f".format(nsDaFase[EFEITOS] / 1e6 / n)} ms"
        nsDaFase.fill(0)
        quadrosMedidos = 0
        return r
    }

    fun renderizar(saida: IntArray, w: Int, h: Int, p: Partida) {
        buf = saida; partida = p; mapa = p.mapa; largura = w; altura = h
        quadro++
        // O tremor pedido pela partida: um balanço lateral (o giro da câmera) e um vertical (o horizonte)
        val tremor = p.tremor
        meio = h / 2 + if (tremor > 0) (sin(quadro * 3.9 + 1) * tremor * h * 0.03).toInt() else 0
        val angulo = p.jogador.angulo + if (tremor > 0) sin(quadro * 2.7) * tremor * 0.03 else 0.0
        ceu = p.tema.ceu
        nevoaCor = p.tema.nevoa
        visibilidade = p.visibilidade.coerceIn(0.1, 1.0)
        alcance = ALCANCE * visibilidade
        ceuNevoa = (p.tempestade * 240).toInt() // a tempestade cobre o céu também
        ceuSoma = somaDaNevoa(ceuNevoa)
        val paraOMarcoX = p.mapa.marco.x - p.jogador.x
        val paraOMarcoY = p.mapa.marco.y - p.jogador.y
        val aoMarco = hypot(paraOMarcoX, paraOMarcoY)
        silhueta = p.tema.silhueta?.takeIf { aoMarco > ALCANCE }
        marcoEscala = (256 * ALCANCE / aoMarco).toInt().coerceIn(MARCO_MIN, 256)
        marcoU = (atan2(paraOMarcoY, paraOMarcoX) / (2 * PI) * CEU_L).toInt() - Tema.COLUNA_DO_MARCO
        kLuz = p.tema.luz * p.dificuldade.escuridao / (visibilidade * visibilidade)
        if (mapaDoCache !== mapa) resolverMapa()
        if (camera.size != w || ey.size != h) tabelas(w, h)
        val v = p.dirigindo // dentro do veículo: câmera mais alta e campo de visão que abre com a velocidade
        olho = (v?.tipo?.olho ?: OLHO) - p.afundo
        plano = PLANO + if (v != null) FOV_DO_VEICULO * (v.velocidade / v.tipo.velocidade).coerceIn(0.0, 1.0) else 0.0
        foco = w / (2 * plano)
        px = p.jogador.x; py = p.jogador.y
        dirX = cos(angulo); dirY = sin(angulo)
        planoX = -dirY * plano; planoY = dirX * plano
        val volta = angulo / (2 * PI) * CEU_L
        for (x in 0 until w) ceuU[x] = floor(volta + if (plano == PLANO) ceuDaColuna[x] else atan(camera[x] * plano) / (2 * PI) * CEU_L).toInt() and (CEU_L - 1)
        flash = if (p.desdeOTiro < FLASH_S) ((1 - p.desdeOTiro / FLASH_S) * FLASH_FORCA).toInt() else 0
        dor = (p.dor * 256).toInt()
        paralelo(CHAO, h)
        paralelo(PAREDES, w)
        val t0 = System.nanoTime()
        projetarSprites()
        projetarParticulas()
        nsDaFase[SPRITES] += System.nanoTime() - t0
        paralelo(SPRITES, w)
        val t1 = System.nanoTime()
        if (v != null) Capo.desenhar(buf, largura, altura, p)
        nsDaFase[EFEITOS] += System.nanoTime() - t1
        if (flash > 0 || dor > 0) paralelo(EFEITOS, h)
        if (p.tempestade > 0.1) riscosDeAreia(p.tempestade)
        if (p.afundo > 0.02) bordaDeAreia(p.afundo)
        quadrosMedidos++
    }

    /** A tempestade leva areia: riscos claros cruzando a tela, mais deles quanto mais forte a tempestade (as posições vêm do índice e do quadro, sem sorteio nem alocação). */
    private fun riscosDeAreia(forca: Double) {
        val n = (forca * 60).toInt()
        for (k in 0 until n) {
            val y = (k * 7919 + 13) % altura
            val comprimento = 12 + k % 36
            val x0 = (largura + 60) - ((k * 104729 + quadro * (14 + k % 9) * 3) % (largura + 60)) - 30 // da direita para a esquerda, cada risco na sua velocidade
            for (x in maxOf(0, x0) until minOf(largura, x0 + comprimento)) buf[y * largura + x] = mistura(buf[y * largura + x], 0xFFFFF6DC.toInt(), 170)
        }
    }

    /** Quem afunda na areia vê a borda dela subir pela base da tela, rasgada e mexendo: a regra fica legível até num quadro parado. */
    private fun bordaDeAreia(afundo: Double) {
        val faixa = (afundo * altura * 0.55).toInt()
        val clara = sombra(nevoaCor, 190, 0)
        val escura = sombra(nevoaCor, 120, 0)
        for (x in 0 until largura) {
            val topo = altura - faixa + (sin(x * 0.21 + quadro * 0.15) * faixa * 0.18 + sin(x * 0.07) * faixa * 0.12).toInt()
            for (y in maxOf(0, topo) until altura) buf[y * largura + x] = if (y < topo + 3) clara else escura
        }
    }

    private fun tabelas(w: Int, h: Int) {
        camera = DoubleArray(w) { 2.0 * (it + 0.5) / w - 1 }
        ceuDaColuna = DoubleArray(w) { atan(camera[it] * PLANO) / (2 * PI) * CEU_L }
        ex = IntArray(w) { (it - w / 2).let { d -> d * d * 256 / ((w / 2) * (w / 2)) } }
        ey = IntArray(h) { (it - h / 2).let { d -> d * d * 256 / ((h / 2) * (h / 2)) } }
        ceuU = IntArray(w); zPerto = DoubleArray(w); topoPerto = IntArray(w)
        nBatidas = IntArray(w); bDist = DoubleArray(w * MAX_BATIDAS); bTopo = IntArray(w * MAX_BATIDAS)
        zJanela = DoubleArray(w); topoJanela = IntArray(w); vidroDe = IntArray(w); vidroAte = IntArray(w); vidroLimpo = BooleanArray(w)
    }

    /** O que o mapa diz de cada célula, já em texturas de [T] x [T]; as de parede e telhado giradas, para ler a coluna em sequência. */
    private fun resolverMapa() {
        mapaDoCache = mapa
        mw = mapa.largura; mh = mapa.altura
        val n = mw * mh
        val deLado = IdentityHashMap<IntArray, IntArray>()
        fun lado(t: IntArray) = deLado.getOrPut(t) { IntArray(T * T) { t[(it and (T - 1)) * T + (it shr TB)] } }
        val celulas = Array(n) { mapa.celula(it % mw, it / mw) }
        pisoDe = Array(n) { Pisos.todas.getValue(celulas[it].piso) }
        tetoDe = Array(n) { celulas[it].teto?.let { t -> Pisos.todas.getValue(t) } }
        paredeDe = Array(n) { celulas[it].parede?.let { t -> lado(Paredes.todas.getValue(t)) } }
        telhadoDe = Array(n) { celulas[it].telhado?.let { t -> lado(Paredes.todas.getValue(t)) } }
        alturaDe = FloatArray(n) { celulas[it].altura }
        alturaMax = maxOf(ALTA, alturaDe.max())
        janelaDe = BooleanArray(n) { celulas[it].janela }
        temTeto = tetoDe.any { it != null }
    }

    private fun paralelo(f: Int, quantos: Int) {
        val t0 = System.nanoTime()
        fase = f; total = quantos
        pronto.drainPermits()
        for (i in 1 until faixas) executor.execute(tarefas[i])
        tarefas[0].run()
        pronto.acquire(faixas)
        nsDaFase[f] += System.nanoTime() - t0
        falha?.let { falha = null; throw it }
    }

    private fun trabalhar(i: Int) {
        val fatia = (total + faixas - 1) / faixas
        val a = i * fatia
        val b = minOf(total, a + fatia)
        when (fase) {
            CHAO -> { var y = i; while (y < total) { chaoLinha(y); y += faixas } } // linhas alternadas: as de perto custam mais
            PAREDES -> paredes(cenas[i], a, b)
            SPRITES -> desenharSprites(a, b)
            else -> efeitos(a, b)
        }
    }

    // ---- chão, teto e céu

    private fun chaoLinha(y: Int) {
        val linha = y * largura
        if (y < meio) {
            val dc = if (temTeto) (ALTURA_DO_TETO - olho) * foco / (meio - y - 0.5) else alcance
            if (dc < alcance) tetoLinha(y, dc, linha) else ceuLinha(y, linha)
            return
        }
        val d = olho * foco / (y + 0.5 - meio)
        if (d >= alcance) { buf.fill(nevoaCor, linha, linha + largura); return }
        val nv = nevoa(d)
        val m = luz(d) * (256 - nv) shr 8
        val soma = somaDaNevoa(nv)
        var fx = ((px + d * (dirX - planoX)) * 65536).toInt()
        var fy = ((py + d * (dirY - planoY)) * 65536).toInt()
        val sx = (2 * d * planoX / largura * 65536).toInt()
        val sy = (2 * d * planoY / largura * 65536).toInt()
        for (x in 0 until largura) {
            val cx = fx shr 16
            val cy = fy shr 16
            buf[linha + x] = if (cx in 0 until mw && cy in 0 until mh) {
                sombra(pisoDe[cy * mw + cx][((fy shr 9) and (T - 1) shl TB) or ((fx shr 9) and (T - 1))], m, soma)
            } else nevoaCor
            fx += sx
            fy += sy
        }
    }

    private fun ceuLinha(y: Int, linha: Int) {
        val v = minOf(CEU_A - 1, y * CEU_A / meio) * CEU_L
        for (x in 0 until largura) buf[linha + x] = pixelDoCeu(v, x)
    }

    /** O céu na coluna [x] da linha [v] do panorama: o fundo, a silhueta do marco por cima (no rumo dele) e a névoa da tempestade. */
    private fun pixelDoCeu(v: Int, x: Int): Int {
        val u = ceuU[x]
        var c = ceu[v + u]
        val s = silhueta
        if (s != null) {
            val k = marcoEscala
            val rel = (((u - marcoU) and (CEU_L - 1)) - Tema.COLUNA_DO_MARCO + CEU_L / 2 and (CEU_L - 1)) - CEU_L / 2 // a coluna em relação ao marco, de -256 a 255
            val dx = (rel shl 8) / k + Tema.COLUNA_DO_MARCO // encolhe em volta da coluna do marco e do horizonte
            val dy = CEU_A - 1 - ((CEU_A - 1 - v / CEU_L) shl 8) / k
            if (dy >= 0) s[dy * CEU_L + (dx and (CEU_L - 1))].let {
                val a = it ushr 24
                if (a == 255) c = it else if (a != 0) c = mistura(c, it, a) // o halo da lanterna: translúcido sobre o céu
            }
        }
        return if (ceuNevoa > 0) sombra(c, 256 - ceuNevoa, ceuSoma) else c
    }

    /** Uma linha acima do horizonte quando o mapa tem teto: a textura onde a célula tem teto, o céu onde não tem. */
    private fun tetoLinha(y: Int, d: Double, linha: Int) {
        val nv = nevoa(d)
        val m = luz(d) * (256 - nv) shr 8
        val soma = somaDaNevoa(nv)
        val v = minOf(CEU_A - 1, y * CEU_A / meio) * CEU_L
        var fx = ((px + d * (dirX - planoX)) * 65536).toInt()
        var fy = ((py + d * (dirY - planoY)) * 65536).toInt()
        val sx = (2 * d * planoX / largura * 65536).toInt()
        val sy = (2 * d * planoY / largura * 65536).toInt()
        for (x in 0 until largura) {
            val cx = fx shr 16
            val cy = fy shr 16
            val t = if (cx in 0 until mw && cy in 0 until mh) tetoDe[cy * mw + cx] else null
            buf[linha + x] = if (t != null) sombra(t[((fy shr 9) and (T - 1) shl TB) or ((fx shr 9) and (T - 1))], m, soma) else pixelDoCeu(v, x)
            fx += sx
            fy += sy
        }
    }

    // ---- paredes

    private fun paredes(f: Faixa, x0: Int, x1: Int) {
        val abertura = partida.abertura
        val dist = f.dist
        val celula = f.celula
        val lado = f.lado
        val u = f.u
        for (x in x0 until x1) {
            val rdx = dirX + planoX * camera[x]
            val rdy = dirY + planoY * camera[x]
            var mx = floor(px).toInt()
            var my = floor(py).toInt()
            val dx = if (rdx == 0.0) 1e30 else abs(1 / rdx)
            val dy = if (rdy == 0.0) 1e30 else abs(1 / rdy)
            val passoX = if (rdx < 0) -1 else 1
            val passoY = if (rdy < 0) -1 else 1
            var latX = if (rdx < 0) (px - mx) * dx else (mx + 1 - px) * dx
            var latY = if (rdy < 0) (py - my) * dy else (my + 1 - py) * dy
            var achadas = 0
            var topoMin = altura // o menor topo das paredes inteiras já achadas: o que cai abaixo dele está coberto
            var topoSprite = altura
            val b0 = x * MAX_BATIDAS
            var primeira = -1
            while (achadas < MAX_BATIDAS) {
                val l: Int
                val d: Double
                val anterior = my * mw + mx
                if (latX < latY) { d = latX; latX += dx; mx += passoX; l = 0 } else { d = latY; latY += dy; my += passoY; l = 1 }
                if (d > alcance || mx < 0 || mx >= mw || my < 0 || my >= mh) break
                val i = my * mw + mx
                if (paredeDe[i] == null) continue
                val dd = d.coerceAtLeast(0.05)
                val linhaAlta = foco / dd
                val topo = meio + (olho - alturaDe[i]) * linhaAlta
                val ini = maxOf(0, (topo + 0.5).toInt()) // a linha entra se o centro dela (y + 0,5) cai dentro da parede: sem sobra de piso no pé
                if (ini >= topoMin) continue // inteira atrás de uma mais perto: não gasta batida
                val acerto = (if (l == 0) py + d * rdy else px + d * rdx).let { it - floor(it) }
                val coluna = (acerto * T).toInt()
                dist[achadas] = dd; celula[achadas] = i; lado[achadas] = l; f.topo[achadas] = topo
                f.fora[achadas] = anterior !in 0 until mw * mh || tetoDe[anterior] == null
                u[achadas] = if ((l == 0 && rdx > 0) || (l == 1 && rdy < 0)) T - 1 - coluna else coluna
                // O que esconde sprite é a parede que ainda está de pé: porta aberta e parede quebrada (abertura > 0,6) não contam
                if (abertura[i] <= ABERTA) { topoSprite = minOf(topoSprite, ini); if (primeira < 0) primeira = achadas }
                bDist[b0 + achadas] = dd; bTopo[b0 + achadas] = topoSprite
                achadas++
                if (abertura[i] == 0f && !janelaDe[i]) {
                    topoMin = minOf(topoMin, ini)
                    // para quando nem a parede mais alta do mapa, daqui para trás, apareceria acima da mais alta já achada
                    if (maxOf(0, (meio + (olho - alturaMax) * foco / dd + 0.5).toInt()) >= topoMin) break
                }
            }
            nBatidas[x] = achadas
            zPerto[x] = if (primeira >= 0) dist[primeira] else alcance + 1
            topoPerto[x] = altura
            zJanela[x] = alcance + 1; vidroDe[x] = 0; vidroAte[x] = 0
            for (k in achadas - 1 downTo 0) {
                val i = celula[k]
                val linhaAlta = foco / dist[k]
                val h = alturaDe[i] * linhaAlta
                val topo = f.topo[k]
                val ini = maxOf(0, (topo + 0.5).toInt())
                val fim = minOf(altura, (topo + h * (1 - abertura[i]) + 0.5).toInt())
                val nv = nevoa(dist[k])
                val m = (luz(dist[k]) * (if (lado[k] == 1) 190 else 256) shr 8) * (256 - nv) shr 8
                val soma = somaDaNevoa(nv)
                val tex = paredeDe[i]!!
                val base = u[k] shl TB
                val passo = T / linhaAlta
                val telhado = if (f.fora[k]) telhadoDe[i] else null
                val moldura = janelaDe[i] && (u[k] < 6 || u[k] > T - 7 || abs(u[k] - T / 2) < 3) // as bordas e o montante do meio da janela
                var y = ini
                if (telhado != null) {
                    val fimDoTelhado = minOf(fim, floor(topo + h * TELHADO).toInt())
                    faixaDeParede(x, telhado, base, y, fimDoTelhado, topo, T / (h * TELHADO), m, soma)
                    y = maxOf(y, fimDoTelhado)
                    val fimDoBeiral = minOf(fim, floor(topo + h * (TELHADO + BEIRAL)).toInt())
                    faixaDeParede(x, tex, base, y, fimDoBeiral, topo, passo, m * SOMBRA_DO_BEIRAL shr 8, soma) // a sombra do beiral
                    y = maxOf(y, fimDoBeiral)
                }
                if (janelaDe[i] && !moldura) {
                    val g0 = (topo + h * JANELA_DE).toInt().coerceIn(y, maxOf(y, fim))
                    val g1 = (topo + h * JANELA_ATE).toInt().coerceIn(g0, maxOf(g0, fim))
                    val a = minOf(g0 + 2, g1)
                    val b = maxOf(g1 - 2, a)
                    faixaDeParede(x, tex, base, y, g0, topo, passo, m, soma)
                    faixaDeParede(x, tex, base, g0, a, topo, passo, m * 150 shr 8, soma) // o caixilho
                    if (!partida.vidroQuebrado[i]) vidro(x, a, b, nv)
                    faixaDeParede(x, tex, base, b, g1, topo, passo, m * 150 shr 8, soma)
                    faixaDeParede(x, tex, base, g1, fim, topo, passo, m, soma)
                    zJanela[x] = dist[k]; topoJanela[x] = ini; vidroDe[x] = a; vidroAte[x] = b; vidroLimpo[x] = partida.vidroQuebrado[i] // a mais perto fica, que é a última do laço
                } else {
                    faixaDeParede(x, tex, base, y, fim, topo, passo, m, soma)
                    if (janelaDe[i]) { zJanela[x] = dist[k]; topoJanela[x] = ini; vidroDe[x] = 0; vidroAte[x] = 0 } // a moldura: nada se vê por ela
                }
                if (k == primeira) topoPerto[x] = ini
            }
            if (zJanela[x] > zPerto[x]) vidroAte[x] = minOf(vidroAte[x], topoPerto[x]) // uma mureta na frente tapa o pé do vidro
        }
    }

    /** Pinta a coluna [x], das linhas [y0] a [y1], com a textura de lado [tex] (a coluna começa em [base]); [topo] é onde a textura começa na tela e [passo] os texels por linha. */
    private fun faixaDeParede(x: Int, tex: IntArray, base: Int, y0: Int, y1: Int, topo: Double, passo: Double, m: Int, soma: Int) {
        if (y0 >= y1) return
        var v = ((y0 + 0.5 - topo) * passo * 65536).toInt()
        val inc = (passo * 65536).toInt()
        var o = y0 * largura + x
        for (y in y0 until y1) {
            buf[o] = sombra(tex[base + ((v shr 16) and (T - 1))], m, soma)
            v += inc
            o += largura
        }
    }

    /** O vidro da janela: o que já está pintado (o fundo) escurece um pouco e leva um azul fraco, com um reflexo em diagonal. */
    private fun vidro(x: Int, y0: Int, y1: Int, nv: Int) {
        val fraco = 256 - nv
        val azul = ((VIDRO_R * fraco shr 8) shl 16) or ((VIDRO_G * fraco shr 8) shl 8) or (VIDRO_B * fraco shr 8)
        for (y in y0 until y1) {
            val c = buf[y * largura + x]
            val reflexo = if (((x * 2 + y) and 31) < 4) 0x101010 else 0
            buf[y * largura + x] = (((c and 0xFF00FF) * VIDRO_M ushr 8 and 0xFF00FF) or ((c and 0xFF00) * VIDRO_M ushr 8 and 0xFF00)) + azul + reflexo or OPACO
        }
    }

    // ---- sprites e partículas

    private fun projetar(x: Double, y: Double, s: Sprite, sombra: Boolean, inversa: Double, elev: Double = 0.0) {
        if (nSprites == MAX_SPRITES) return
        val sx = x - px
        val sy = y - py
        val prof = inversa * (-planoY * sx + planoX * sy)
        if (prof < 0.2 || prof > alcance) return
        val lateral = inversa * (dirY * sx - dirX * sy)
        val linhaAlta = foco / prof
        val larg = (linhaAlta * s.larg).toInt()
        val centro = (largura / 2.0 * (1 + lateral / prof)).toInt()
        if (centro + larg / 2 < 0 || centro - larg / 2 >= largura) return
        val i = nSprites++
        sProf[i] = prof; sCentro[i] = centro; sLarg[i] = larg; sAlt[i] = (linhaAlta * s.alt).toInt(); sLado[i] = s.lado; sSombra[i] = sombra
        sTopo[i] = (meio + olho * linhaAlta - linhaAlta * (s.alt + elev)).toInt(); sTex[i] = s.pixels
        chaves[i] = (java.lang.Double.doubleToRawLongBits(prof) and INDICE.inv()) or i.toLong()
    }

    private fun projetarSprites() {
        nSprites = 0
        val p = partida
        val inversa = 1.0 / (planoX * dirY - dirX * planoY)
        for (i in 0 until p.objetos.size) p.objetos[i].let { projetar(it.x, it.y, it.tipo.sprite, true, inversa) }
        for (i in 0 until p.veiculos.size) p.veiculos[i].let { projetar(it.x, it.y, it.sprite(px, py), true, inversa) }
        for (i in 0 until p.itens.size) p.itens[i].let { projetar(it.x, it.y, SpritesDeObjetos.todas.getValue(it.tipo.sprite), true, inversa) }
        for (i in 0 until p.projeteis.size) p.projeteis[i].let { projetar(it.x, it.y, it.figura ?: SpritesDeObjetos.todas.getValue(it.sprite), false, inversa, it.elevacao) }
        p.altar?.let { projetar(it.x, it.y, SpritesDeObjetos.todas.getValue("altar"), true, inversa) }
        for (i in 0 until p.mortos.size) p.mortos[i].let { projetar(it.x, it.y, it.tipo.sprite(it), true, inversa) }
        for (i in 0 until p.bichos.size) p.bichos[i].let { projetar(it.x, it.y, it.tipo.sprite(it), true, inversa) }
        for (i in 0 until p.efeitos.vivos) p.efeitos[i].let { projetar(it.x, it.y, it.figura, false, inversa, it.elev) }
        java.util.Arrays.sort(chaves, 0, nSprites) // do mais perto ao mais longe; o desenho vai do fim para o começo
    }

    private fun projetarParticulas() {
        nParticulas = 0
        val q = partida.particulas
        val inversa = 1.0 / (planoX * dirY - dirX * planoY)
        for (i in 0 until q.vivas) {
            val sx = q.x[i] - px
            val sy = q.y[i] - py
            val prof = inversa * (-planoY * sx + planoX * sy)
            if (prof < 0.2 || prof > alcance) continue
            val linhaAlta = foco / prof
            val tam = (q.tam[i] * (0.4 + 0.6 * q.restante(i)) * linhaAlta).toInt().coerceIn(1, 12)
            val centro = (largura / 2.0 * (1 + inversa * (dirY * sx - dirX * sy) / prof)).toInt()
            val n = nParticulas++
            pX[n] = centro - tam / 2; pY[n] = (meio + (olho - q.z[i]) * linhaAlta).toInt() - tam / 2; pTam[n] = tam; pProf[n] = prof; pCor[n] = q.cor[i]
        }
    }

    /** Até que linha (exclusiva) algo à profundidade [prof] aparece na coluna [x]: abaixo do topo mais alto de todas as paredes que estão na frente dele. */
    private fun limite(x: Int, prof: Double): Int {
        val b0 = x * MAX_BATIDAS
        var topo = altura
        for (k in 0 until nBatidas[x]) { if (bDist[b0 + k] >= prof) break; topo = bTopo[b0 + k] }
        return topo
    }

    private fun desenharSprites(x0: Int, x1: Int) {
        for (k in 0 until nSprites) {
            val s = (chaves[nSprites - 1 - k] and INDICE).toInt()
            val prof = sProf[s]
            val xs = sCentro[s] - sLarg[s] / 2
            val nv = nevoa(prof)
            val m = maxOf(luz(prof), 110) * (256 - nv) shr 8
            val soma = somaDaNevoa(nv)
            val tex = sTex[s]!!
            val lado = sLado[s]
            val ys = sTopo[s]
            val h = sAlt[s].coerceAtLeast(1)
            val w = sLarg[s].coerceAtLeast(1)
            if (sSombra[s]) sombraNoChao(x0, x1, sCentro[s], ys + sAlt[s], sLarg[s] * 9 / 20, prof)
            val inc = lado * 65536 / h
            for (x in maxOf(x0, xs) until minOf(x1, xs + w)) {
                val atrasDaJanela = prof >= zJanela[x]
                val ate = limite(x, prof).let { if (atrasDaJanela) minOf(it, topoJanela[x]) else it }
                val u = (x - xs) * lado / w
                val y0 = maxOf(0, ys)
                colunaDeSprite(x, y0, minOf(ate, ys + h), tex, lado, u, (y0 - ys) * inc, inc, m, soma, false)
                if (atrasDaJanela && vidroAte[x] > vidroDe[x]) { // atrás de uma janela: só pelo vidro, tingido se ele está inteiro
                    val g0 = maxOf(y0, vidroDe[x])
                    colunaDeSprite(x, g0, minOf(ys + h, vidroAte[x]), tex, lado, u, (g0 - ys) * inc, inc, m, soma, !vidroLimpo[x])
                }
            }
        }
        for (n in 0 until nParticulas) {
            val prof = pProf[n]
            val nv = nevoa(prof)
            val m = maxOf(luz(prof), 190) * (256 - nv) shr 8
            val soma = somaDaNevoa(nv)
            val c = sombra(pCor[n], m, soma)
            val brilho = if (pTam[n] >= 3) ((c and 0xFEFEFE) ushr 1) + 0x7F7F7F or OPACO else c // um pixel de brilho no canto de cada gota
            for (x in maxOf(x0, pX[n]) until minOf(x1, pX[n] + pTam[n])) {
                for (y in maxOf(0, pY[n]) until minOf(limite(x, prof), pY[n] + pTam[n])) buf[y * largura + x] = if (x == pX[n] + 1 && y == pY[n] + 1) brilho else c
            }
        }
    }

    /** Uma coluna de sprite, das linhas [y0] a [y1], com [v] (16 bits de fração) na linha [y0]; [vidro] tinge o que se vê através da janela. */
    private fun colunaDeSprite(x: Int, y0: Int, y1: Int, tex: IntArray, lado: Int, u: Int, v0: Int, inc: Int, m: Int, soma: Int, vidro: Boolean) {
        var v = v0
        for (y in y0 until y1) {
            val c = tex[(v shr 16) * lado + u]
            if (c ushr 24 != 0) {
                val pintado = sombra(c, m, soma)
                buf[y * largura + x] = if (vidro) ((pintado and 0xFF00FF) * VIDRO_M ushr 8 and 0xFF00FF or ((pintado and 0xFF00) * VIDRO_M ushr 8 and 0xFF00)) + VIDRO_SOMA or OPACO else pintado
            }
            v += inc
        }
    }

    /** A sombra elíptica no chão, sob o pé do sprite (em [pe], a linha do chão): escurece o que já está pintado, mais no centro. */
    private fun sombraNoChao(x0: Int, x1: Int, centro: Int, pe: Int, rx: Int, prof: Double) {
        if (rx < 2) return
        val ry = (rx * olho / prof).coerceIn(1.0, rx * 0.5).toInt()
        val rx2 = rx.toLong() * rx // em Long: rx * ry passa de 46341 num sprite grande perto
        val ry2 = ry.toLong() * ry
        val denominador = rx2 * ry2
        for (y in maxOf(0, pe - ry) until minOf(altura, pe + ry + 1)) {
            for (x in maxOf(x0, centro - rx) until minOf(x1, centro + rx + 1)) {
                if (y >= limite(x, prof)) continue
                val q = (((x - centro).toLong() * (x - centro)) * ry2 + ((y - pe).toLong() * (y - pe)) * rx2) * 256 / denominador
                if (q >= 256) continue
                val m = 256 - ((256 - q) * (256 - q) * FORCA_DA_SOMBRA shr 16).toInt()
                val c = buf[y * largura + x]
                buf[y * largura + x] = (((c and 0xFF00FF) * m ushr 8) and 0xFF00FF) or (((c and 0xFF00) * m ushr 8) and 0xFF00) or OPACO
            }
        }
    }

    // ---- arma e efeitos de tela

    /** O flash do cano (clareia e esquenta em volta da boca da arma) e o vermelho do dano (escurece as bordas), nas linhas [y0] a [y1]. */
    private fun efeitos(y0: Int, y1: Int) {
        val raio2 = (largura * 6 / 10).let { it * it }
        val nucleo2 = (largura / 12).let { it * it } // o núcleo do clarão, na boca
        for (y in y0 until y1) {
            val dy = y - bocaY
            for (x in 0 until largura) {
                var c = buf[y * largura + x]
                if (dor > 0) {
                    val a = minOf(235, dor * ((ex[x] + ey[y] shr 1) + 48) shr 8)
                    c = (((c and 0xFF00FF) * (256 - a) ushr 8 and 0xFF00FF) or ((c and 0xFF00) * (256 - a) ushr 8 and 0xFF00)) + ((a * 170 shr 8) shl 16) or OPACO
                }
                if (flash > 0) {
                    val dx = x - largura / 2
                    val d2 = dx * dx + dy * dy
                    val peso = 256 - d2 * 256 / raio2
                    if (peso > 0) {
                        val a = minOf(256, ((peso * peso shr 8) + maxOf(0, 256 - d2 * 256 / nucleo2)) * flash shr 8)
                        val r = (c shr 16) and 255
                        val g = (c shr 8) and 255
                        val b = c and 255
                        c = ((r + ((255 - r) * a shr 8)) shl 16) or ((g + ((255 - g) * (a * 210 shr 8) shr 8)) shl 8) or (b + ((255 - b) * (a * 120 shr 8) shr 8)) or OPACO
                    }
                }
                buf[y * largura + x] = c
            }
        }
    }

    // ---- luz e névoa

    /** Brilho 0..256 pela distância. */
    private fun luz(d: Double) = (256 / (1 + d * d * kLuz)).toInt()

    /** Quanto da névoa 0..256 cobre o que está a [d] células: nenhum até 4, tudo no alcance (que encolhe com a visibilidade). */
    private fun nevoa(d: Double) = ((d - 4 * visibilidade) / (alcance - 4 * visibilidade)).coerceIn(0.0, 1.0).let { (it * it * 256).toInt() }

    /** A parte da cor da névoa que se soma à cor já multiplicada por `luz * (256 - nevoa)`, os três canais juntos. */
    private fun somaDaNevoa(nv: Int) = ((((nevoaCor shr 16) and 255) * nv shr 8) shl 16) or ((((nevoaCor shr 8) and 255) * nv shr 8) shl 8) or ((nevoaCor and 255) * nv shr 8)

    /** A cor [c] vezes [m]/256 mais [soma], dois canais por multiplicação (sem passar de 255 em canal nenhum). */
    private fun mistura(base: Int, por: Int, a: Int) = (((base and 0xFF00FF) * (256 - a) + (por and 0xFF00FF) * a ushr 8) and 0xFF00FF) or (((base and 0xFF00) * (256 - a) + (por and 0xFF00) * a ushr 8) and 0xFF00) or OPACO

    private fun sombra(c: Int, m: Int, soma: Int) = (((c and 0xFF00FF) * m ushr 8 and 0xFF00FF) or ((c and 0xFF00) * m ushr 8 and 0xFF00)) + soma or OPACO

    companion object {
        /** Meia largura do plano da câmera: campo de visão horizontal de uns 74 graus. */
        const val PLANO = 0.75

        /** Onde o ponto ([x], [y]) do mundo, à altura [z], cai numa tela de [w] x [h] (a mesma conta do quadro); escreve em [saida] e devolve false se está atrás de quem olha. */
        fun paraTela(j: Jogador, x: Double, y: Double, z: Double, w: Float, h: Float, saida: FloatArray): Boolean {
            val sx = x - j.x
            val sy = y - j.y
            val prof = cos(j.angulo) * sx + sin(j.angulo) * sy
            if (prof < 0.2) return false
            val lateral = (cos(j.angulo) * sy - sin(j.angulo) * sx) / PLANO
            saida[0] = (w / 2 * (1 + lateral / prof)).toFloat()
            saida[1] = (h / 2 + (OLHO - z) * w / (2 * PLANO) / prof).toFloat()
            return true
        }
        const val ALCANCE = 26.0
        const val OLHO = 0.5
        /** Quanto o plano da câmera abre na velocidade máxima do veículo. */
        const val FOV_DO_VEICULO = 0.3
        const val ALTA = 1.5f
        const val MARCO_MIN = 96
        const val ALTURA_DO_TETO = 1.5
        /** Abertura (porta, parede quebrada) a partir da qual dá para ver e passar: a parede deixa de esconder o que está atrás. */
        const val ABERTA = 0.6f
        const val MAX_BATIDAS = 8
        const val MAX_SPRITES = 512
        const val TB = 7
        const val INDICE = 1023L
        const val OPACO = 0xFF shl 24
        /** O telhado e o beiral, em fração da altura da parede; o vidro, de onde a onde ela vai (do topo para baixo). */
        const val TELHADO = 0.25
        const val BEIRAL = 0.04
        const val SOMBRA_DO_BEIRAL = 80
        const val JANELA_DE = 0.3
        const val JANELA_ATE = 0.72
        const val VIDRO_M = 180
        const val VIDRO_R = 24
        const val VIDRO_G = 40
        const val VIDRO_B = 60
        const val VIDRO_SOMA = (VIDRO_R shl 16) or (VIDRO_G shl 8) or VIDRO_B
        const val FORCA_DA_SOMBRA = 150
        /** O flash do cano dura 50 ms; a força (0..256) é a de um clareado e aquecido bem visível. */
        const val FLASH_S = 0.05
        const val FLASH_FORCA = 190
        const val CHAO = 0
        const val PAREDES = 1
        const val SPRITES = 2
        const val EFEITOS = 3
        const val FASES = 4
    }
}
