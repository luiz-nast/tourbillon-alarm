package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.Pintura.T
import com.implacavel.alarme.jogo.Tema.Companion.CEU_A
import com.implacavel.alarme.jogo.Tema.Companion.CEU_L
import java.util.IdentityHashMap
import java.util.function.LongSupplier
import java.util.concurrent.ExecutorService
import java.util.concurrent.Semaphore
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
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
 * [relogio] dá o tempo em ns (o pulso do céu anda por ele, não por quadro; o teste injeta o seu; LongSupplier para não encaixotar um Long por quadro).
 */
class Render(private val executor: ExecutorService, private val faixas: Int = 1, private val relogio: LongSupplier = LongSupplier(System::nanoTime)) {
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
    private var ceuBrilho: IntArray? = null
    private var pulsoDoCeu = 0
    /** Quanto da névoa da tempestade cobre o céu (0..256) e a cor que ela soma. */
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

    // Por coluna: o céu; a distância da primeira parede de pé e da que fecha a vista; o topo da primeira (o sprite atrás de uma parede baixa aparece acima dela);
    // e a primeira janela do raio, mesmo atrás de uma mureta: a distância, o topo, a faixa do vidro (o sprite atrás dela só aparece no vidro) e se o vidro já quebrou
    private var ceuU = IntArray(0)
    private var zPerto = DoubleArray(0)
    private var zLonge = DoubleArray(0)
    private var topoPerto = IntArray(0)
    /** Por coluna, onde o raio entra no primeiro teto e onde sai do último, antes de qualquer parede alta ([tetoAte] 0 = sem teto): o marco atrás não é pintado sobre a faixa do forro que fica entre as duas. */
    private var tetoDesde = DoubleArray(0)
    private var tetoAte = DoubleArray(0)
    /** Por coluna e batida: a distância da parede e o menor topo (linha da tela) entre ela e as mais perto que escondem sprite; [nBatidas] diz quantas valem na coluna. */
    private var nBatidas = IntArray(0)
    private var bDist = DoubleArray(0)
    private var bTopo = IntArray(0)
    private var zJanela = DoubleArray(0)
    private var topoJanela = IntArray(0)
    /** A parede que fecha o raio foi alcançada de fora (sem teto): só então o que é alto atrás dela aparece acima do topo. */
    private var fechaFora = BooleanArray(0)
    /** Por coluna, a distância e o topo (linha) da primeira parede alta que o raio alcança de dentro de um teto, porta aberta e parede quebrada incluídas: acima dele só há forro, então o sprite atrás (fora o marco) só aparece dessa linha para baixo. */
    private var zForro = DoubleArray(0)
    private var topoForro = IntArray(0)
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
    private val sMarco = BooleanArray(MAX_SPRITES)
    private val sAlto = BooleanArray(MAX_SPRITES)
    /** A transparência do sprite (0 a 256, 256 = sumido): o bicho recém-nascido nasce transparente e se firma em [SURGIR] s, em vez de aparecer inteiro. */
    private val sTransparencia = IntArray(MAX_SPRITES)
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
    private var folhas = 0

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
        ceuBrilho = p.tema.ceuBrilho
        pulsoDoCeu = ((sin(relogio.asLong * 1e-9 * 2 * PI / PERIODO_DO_CEU) + 1) * 128).toInt()
        pisoDe = p.pisos
        nevoaCor = p.tema.nevoa
        visibilidade = p.visibilidade.coerceIn(0.1, 1.0)
        alcance = ALCANCE * visibilidade
        ceuNevoa = (p.tempestade * 240).toInt() // a tempestade cobre o céu também
        ceuSoma = somaDaNevoa(ceuNevoa)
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
        folhas = (p.cobertura * 256).toInt()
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
        if (flash > 0 || dor > 0 || folhas > 0) paralelo(EFEITOS, h)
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
        val piso = pisoDe[py.toInt() * mw + px.toInt()] // a própria poça sobe pela tela, rolando devagar
        for (x in 0 until largura) {
            val r = (x * 0x9E3779B1.toInt()) ushr 28 // 0 a 15, um ruído fixo por coluna: a crista varia de espessura (2 a 4 linhas) e de tom
            val topo = altura - faixa + (sin(x * 0.21 + quadro * 0.15) * faixa * 0.06 + sin(x * 0.07) * faixa * 0.12 + sin(x * 0.53 - quadro * 0.3) * faixa * 0.04).toInt()
            val crosta = sombra(CROSTA_DE_AREIA, 190 + r * 4, 0)
            for (y in maxOf(0, topo) until altura) buf[y * largura + x] = if (y < topo + 2 + r % 3) crosta else sombra(piso[(((y - topo) shr 1) + (quadro shr 2) and (T - 1) shl TB) or ((x shr 1) and (T - 1))], 210, 0)
        }
    }

    private fun tabelas(w: Int, h: Int) {
        camera = DoubleArray(w) { 2.0 * (it + 0.5) / w - 1 }
        ceuDaColuna = DoubleArray(w) { atan(camera[it] * PLANO) / (2 * PI) * CEU_L }
        ex = IntArray(w) { (it - w / 2).let { d -> d * d * 256 / ((w / 2) * (w / 2)) } }
        ey = IntArray(h) { (it - h / 2).let { d -> d * d * 256 / ((h / 2) * (h / 2)) } }
        ceuU = IntArray(w); zPerto = DoubleArray(w); zLonge = DoubleArray(w); topoPerto = IntArray(w); tetoDesde = DoubleArray(w); tetoAte = DoubleArray(w)
        nBatidas = IntArray(w); bDist = DoubleArray(w * MAX_BATIDAS); bTopo = IntArray(w * MAX_BATIDAS)
        zJanela = DoubleArray(w); topoJanela = IntArray(w); fechaFora = BooleanArray(w); zForro = DoubleArray(w); topoForro = IntArray(w); vidroDe = IntArray(w); vidroAte = IntArray(w); vidroLimpo = BooleanArray(w)
    }

    /** O que o mapa diz de cada célula, já em texturas de [T] x [T]; as de parede e telhado giradas, para ler a coluna em sequência. */
    private fun resolverMapa() {
        mapaDoCache = mapa
        mw = mapa.largura; mh = mapa.altura
        val n = mw * mh
        val deLado = IdentityHashMap<IntArray, IntArray>()
        fun lado(t: IntArray) = deLado.getOrPut(t) { IntArray(T * T) { t[(it and (T - 1)) * T + (it shr TB)] } }
        val celulas = Array(n) { mapa.celula(it % mw, it / mw) }
        tetoDe = Array(n) { celulas[it].teto?.let { t -> Pisos.todas.getValue(t) } }
        // A parede maciça da altura do teto encostada num teto leva o dele (o forro vai até o topo dela): sem isso a emenda, vista de dentro, vaza pontos de céu (a porta fica de fora: pelo vão se veria o forro)
        val comTeto = tetoDe.copyOf()
        for (i in 0 until n) if (comTeto[i] == null && celulas[i].let { it.parede != null && it.altura == ALTURA_DO_TETO.toFloat() && !it.porta && !it.quebravel }) {
            val x = i % mw
            tetoDe[i] = (if (x > 0) comTeto[i - 1] else null) ?: (if (x < mw - 1) comTeto[i + 1] else null) ?: comTeto.getOrNull(i - mw) ?: comTeto.getOrNull(i + mw)
        }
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

    /** O céu na coluna [x] da linha [v] do panorama: o fundo (que, se o tema tem céu aceso, mistura o apagado com ele no pulso do quadro) e a névoa da tempestade. */
    private fun pixelDoCeu(v: Int, x: Int): Int {
        val i = v + ceuU[x]
        var c = ceu[i]
        ceuBrilho?.let { c = mistura(c, it[i], pulsoDoCeu) }
        return if (ceuNevoa > 0) sombra(c, 256 - ceuNevoa, ceuSoma) else c
    }

    /** Uma linha acima do horizonte quando o mapa tem teto: a textura onde a célula tem teto, o céu onde não tem. */
    private fun tetoLinha(y: Int, d: Double, linha: Int) {
        val nv = nevoa(d)
        val m = luz(d) * (256 - nv) shr 8
        val soma = somaDaNevoa(nv)
        val v = minOf(CEU_A - 1, y * CEU_A / meio) * CEU_L
        var fx = ((px + d * (dirX + planoX * camera[0])) * 65536).toInt() // do centro do pixel, como o raio
        var fy = ((py + d * (dirY + planoY * camera[0])) * 65536).toInt()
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
            var fechou = false // achou a parede que fecha a vista (1,5 ou mais, inteira, sem janela)
            var deFora = false // uma parede de pé já foi vista de fora: o forro de dentro, se houver, vem depois dela
            var altaVista = false // com uma parede alta na frente, o forro de trás fica atrás do topo dela
            zLonge[x] = alcance + 1; fechaFora[x] = false; zForro[x] = alcance + 1; topoForro[x] = 0
            tetoDesde[x] = 0.0
            tetoAte[x] = if (tetoDe.getOrNull(my * mw + mx) != null) minOf(latX, latY) else 0.0
            while (achadas < MAX_BATIDAS) {
                val l: Int
                val d: Double
                val anterior = my * mw + mx
                if (latX < latY) { d = latX; latX += dx; mx += passoX; l = 0 } else { d = latY; latY += dy; my += passoY; l = 1 }
                if (d > alcance || mx < 0 || mx >= mw || my < 0 || my >= mh) break
                val i = my * mw + mx
                if (paredeDe[i] == null) { if (tetoDe[i] != null && !altaVista && (tetoAte[x] == 0.0 || d <= tetoAte[x] + 1e-9)) { if (tetoAte[x] == 0.0) tetoDesde[x] = d; tetoAte[x] = minOf(latX, latY) }; continue }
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
                if (alturaDe[i] >= ALTA && !f.fora[achadas] && !deFora && zForro[x] > alcance) { zForro[x] = dd; topoForro[x] = if (tetoDe[i] != null && abertura[i] > 0f) maxOf(0, linhaDoForro(minOf(latX, latY))) else ini } // a porta tem teto: o vão só começa na face de lá
                if (abertura[i] <= ABERTA) {
                    topoSprite = minOf(topoSprite, ini); if (primeira < 0) primeira = achadas
                    if (f.fora[achadas]) deFora = true
                }
                bDist[b0 + achadas] = dd; bTopo[b0 + achadas] = topoSprite
                achadas++
                if (alturaDe[i] >= ALTA && abertura[i] <= ABERTA) altaVista = true
                if (!fechou && alturaDe[i] >= ALTA && abertura[i] == 0f && !janelaDe[i]) { fechou = true; zLonge[x] = dd; fechaFora[x] = f.fora[achadas - 1] }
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

    private fun projetar(x: Double, y: Double, s: Sprite, sombra: Boolean, inversa: Double, elev: Double = 0.0, marco: Boolean = false, transparencia: Int = 0) {
        if (nSprites == MAX_SPRITES) return
        val sx = x - px
        val sy = y - py
        if (tetoDe.getOrNull(py.toInt() * mw + px.toInt()) != null && sx * sx + sy * sy < s.larg * s.larg / 4) return // dentro de uma célula com teto, o sprite de fora (a armação da torre) não se pinta por cima do teto
        val prof = inversa * (-planoY * sx + planoX * sy)
        if (prof < SPRITE_PERTO || prof > (if (marco) ALCANCE_DO_MARCO else alcance)) return // colado na câmera vira um borrão de pixels gigantes
        val lateral = inversa * (dirY * sx - dirX * sy)
        val linhaAlta = foco / if (marco && prof > ALCANCE) ALCANCE + (prof - ALCANCE) * ENCOLHE_DO_MARCO else prof // o marco de longe encolhe devagar: quem sai da abertura o acha olhando
        val larg = (linhaAlta * s.larg).toInt()
        val centro = (largura / 2.0 * (1 + lateral / prof)).toInt()
        if (centro + larg / 2 < 0 || centro - larg / 2 >= largura) return
        val i = nSprites++
        sProf[i] = prof; sCentro[i] = centro; sLarg[i] = larg; sAlt[i] = (linhaAlta * s.alt).toInt(); sLado[i] = s.lado; sSombra[i] = sombra; sMarco[i] = marco; sAlto[i] = marco || s.alt >= ALTURA_QUE_SE_VE_ACIMA_DA_PAREDE; sTransparencia[i] = transparencia
        sTopo[i] = (meio + olho * linhaAlta - linhaAlta * (s.alt + elev)).toInt(); sTex[i] = s.pixels
        chaves[i] = (java.lang.Double.doubleToRawLongBits(prof) and INDICE.inv()) or i.toLong()
    }

    private fun projetarSprites() {
        nSprites = 0
        val p = partida
        val inversa = 1.0 / (planoX * dirY - dirX * planoY)
        for (i in 0 until p.bichos.size) p.bichos[i].let { projetar(it.x, it.y, it.tipo.sprite(it), true, inversa, transparencia = ((1 - it.idade / SURGIR).coerceIn(0.0, 1.0) * 256).toInt()) }
        for (i in 0 until p.projeteis.size) p.projeteis[i].let { projetar(it.x, it.y, it.figura ?: SpritesDeObjetos.todas.getValue(it.sprite), false, inversa, it.elevacao) }
        p.altar?.let { projetar(it.x, it.y, SpritesDeObjetos.todas.getValue("altar"), true, inversa) }
        for (i in 0 until p.mortos.size) p.mortos[i].let { projetar(it.x, it.y, it.tipo.sprite(it), true, inversa, transparencia = ((1 - it.idade / SURGIR).coerceIn(0.0, 1.0) * 256).toInt()) }
        for (i in 0 until p.veiculos.size) p.veiculos[i].let { projetar(it.x, it.y, it.sprite(px, py), true, inversa) }
        // Com o jogador dentro da moita, a da própria célula e as vizinhas não se desenham: de perto viram um paredão de pixels (a moldura de folhas as substitui)
        val dentro = p.cobertura > 0
        for (i in 0 until p.objetos.size) p.objetos[i].let {
            if (!dentro || (it.x - px) * (it.x - px) + (it.y - py) * (it.y - py) >= PERTO_DEMAIS * PERTO_DEMAIS || !p.mapa.celula(it.x.toInt(), it.y.toInt()).esconde) projetar(it.x, it.y, it.tipo.sprite, !it.tipo.marco, inversa, marco = it.tipo.marco)
        }
        for (i in 0 until p.itens.size) p.itens[i].let { projetar(it.x, it.y, SpritesDeObjetos.todas.getValue(it.tipo.sprite), true, inversa) }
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

    /** A linha onde o forro, à distância [d], termina na tela. */
    private fun linhaDoForro(d: Double) = (meio - (ALTURA_DO_TETO - olho) * foco / maxOf(d, 0.01) + 0.5).toInt() // o centro do pixel, como as paredes

    private fun desenharSprites(x0: Int, x1: Int) {
        var marcoDe = 0 // as colunas do marco já visto (mais longe, desenhado antes): o sprite na frente dele ganha a mesma névoa limitada,
        var marcoAte = 0 // senão a árvore da frente vira um buraco pálido na copa viva do marco. A decisão é do sprite inteiro, nunca da coluna
        for (k in 0 until nSprites) {
            val s = (chaves[nSprites - 1 - k] and INDICE).toInt()
            val prof = sProf[s]
            val xs = sCentro[s] - sLarg[s] / 2
            if (sMarco[s]) { marcoDe = xs; marcoAte = xs + sLarg[s] }
            val naFrenteDoMarco = sAlto[s] && !sMarco[s] && xs < marcoAte && xs + sLarg[s] > marcoDe
            // O marco além do alcance só encontra as paredes que o raio viu (e só até o topo delas), e a névoa nunca o apaga de todo
            val pz = if (sMarco[s]) minOf(prof, alcance + 0.5) else prof
            val nv = if (sMarco[s] || naFrenteDoMarco) minOf(nevoa(prof), NEVOA_DO_MARCO) else nevoa(prof)
            val alfa = 256 - sTransparencia[s]
            val m = maxOf(luz(prof), if (sMarco[s] || naFrenteDoMarco) LUZ_MINIMA_DO_MARCO else 110) * (256 - nv) shr 8
            val soma = somaDaNevoa(nv)
            val tex = sTex[s]!!
            val lado = sLado[s]
            val ys = sTopo[s]
            val h = sAlt[s].coerceAtLeast(1)
            val w = sLarg[s].coerceAtLeast(1)
            if (sSombra[s] && alfa == 256 && prof < ALCANCE_DA_SOMBRA) sombraNoChao(x0, x1, sCentro[s], ys + sAlt[s], sLarg[s] * 9 / 20, prof)
            val inc = lado * 65536 / h
            val colunasQueSomem = if (sMarco[s]) 0 else ((prof - (ALCANCE_DA_COPA - FAIXA_DA_COPA)) / FAIXA_DA_COPA * 4).toInt().coerceIn(0, 4) // de 0 a 4 colunas em cada 4
            for (x in maxOf(x0, xs) until minOf(x1, xs + w)) {
                val atras = pz >= zLonge[x]
                if (atras && (!sAlto[s] || !fechaFora[x] || (x and 3) < colunasQueSomem)) continue // o que é alto (árvore, torre, marco) atrás da parede, vista de fora, aparece acima do topo dela; o baixo, o de longe e tudo visto de dentro de um teto, some
                val atrasDaJanela = pz >= zJanela[x]
                val ate = limite(x, pz).let { if (atrasDaJanela) minOf(it, topoJanela[x]) else it }
                val u = (x - xs) * lado / w
                val y0 = if (!sMarco[s] && pz >= zForro[x]) maxOf(ys, topoForro[x]) else maxOf(0, ys) // atrás de uma parede alta vista de dentro, acima do topo dela é forro
                val y1 = minOf(ate, ys + h)
                if (tetoAte[x] in 0.01..prof) { // o forro na frente cobre a faixa entre a borda de cá e a de lá dele; acima dela é céu
                    val a = linhaDoForro(tetoDesde[x])
                    val b = linhaDoForro(tetoAte[x])
                    colunaDeSprite(x, y0, minOf(y1, a), tex, lado, u, (y0 - ys) * inc, inc, m, soma, false, alfa)
                    val y2 = maxOf(y0, b)
                    colunaDeSprite(x, y2, y1, tex, lado, u, (y2 - ys) * inc, inc, m, soma, false, alfa)
                } else colunaDeSprite(x, y0, y1, tex, lado, u, (y0 - ys) * inc, inc, m, soma, false, alfa)
                if (atrasDaJanela && !atras && vidroAte[x] > vidroDe[x]) { // atrás de uma janela: só pelo vidro, tingido se ele está inteiro
                    val g0 = maxOf(y0, vidroDe[x])
                    colunaDeSprite(x, g0, minOf(ys + h, vidroAte[x]), tex, lado, u, (g0 - ys) * inc, inc, m, soma, !vidroLimpo[x], alfa)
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
    private fun colunaDeSprite(x: Int, y0: Int, y1: Int, tex: IntArray, lado: Int, u: Int, v0: Int, inc: Int, m: Int, soma: Int, vidro: Boolean, alfa: Int) {
        var v = v0
        for (y in y0 until y1) {
            val c = tex[(v shr 16) * lado + u]
            if (c ushr 24 != 0) {
                val pintado = sombra(c, m, soma).let { if (alfa < 256) mistura(buf[y * largura + x], it, alfa) else it }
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
                if (folhas > 0) {
                    // A moldura de folhas: lóbulos de folha com a ponta para o centro em volta da borda, com contorno escuro e nervura
                    val d = maxOf(ex[x], ey[y]) * folhas shr 8
                    val ao = if (ex[x] >= ey[y]) y else x
                    val onda = abs(ao % FOLHA - FOLHA / 2) // 0 no meio da folha, FOLHA / 2 na junção com a vizinha
                    val limite = 116 + onda * onda / 4
                    if (d >= limite - 6) {
                        val fundo = d - limite
                        val folha = TONS_DA_FOLHA[ao / FOLHA % TONS_DA_FOLHA.size]
                        val verde = if (fundo < 0) 0x0F2A16 else if (onda < 2) 0x3C8A3E else if (fundo > 36) (folha shr 1) and 0x7F7F7F else folha // escurece para a borda da tela: folha em camadas
                        c = verde or OPACO
                    }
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
    private fun sombra(c: Int, m: Int, soma: Int) =
        if (c ushr 24 == BRASA) c or OPACO else (((c and 0xFF00FF) * m ushr 8 and 0xFF00FF) or ((c and 0xFF00) * m ushr 8 and 0xFF00)) + soma or OPACO

    /** A cor [base] misturada com [por], com [a]/256 de [por]. */
    private fun mistura(base: Int, por: Int, a: Int) = (((base and 0xFF00FF) * (256 - a) + (por and 0xFF00FF) * a ushr 8) and 0xFF00FF) or (((base and 0xFF00) * (256 - a) + (por and 0xFF00) * a ushr 8) and 0xFF00) or OPACO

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
        /** A largura, em pixels, de cada folha da moldura de folhas. */
        private const val FOLHA = 40
        private val TONS_DA_FOLHA = intArrayOf(0x1F5A2A, 0x2A6E30, 0x1A4C26)

        /** O sprite com esta altura (em células) ou mais, atrás de uma parede, aparece acima do topo dela (a parede fecha a vista só até 1,5). */
        const val ALTURA_QUE_SE_VE_ACIMA_DA_PAREDE = 3.0

        /** Além disto (em células) a sombra no chão some: é cara (um elipse por sprite) e a névoa já a apaga. */
        const val ALCANCE_DA_SOMBRA = 12.0

        /** Até onde (em células) a copa atrás de uma parede se desenha acima dela: mais longe custa muito overdraw e ninguém repara (o marco não conta). Nas [FAIXA_DA_COPA] células antes ela some aos poucos, em colunas salteadas. */
        const val ALCANCE_DA_COPA = 14.0
        const val FAIXA_DA_COPA = 3.0

        /** Com o jogador dentro de uma moita, a moita a menos disto (em células) dele não se desenha. */
        const val PERTO_DEMAIS = 2.2
        const val SPRITE_PERTO = 0.35 // abaixo disto (em células) o sprite não se desenha

        /** Até onde se projeta o marco de um mapa e quanta névoa (0..256) ainda o deixa ver. */
        const val ALCANCE_DO_MARCO = 260.0
        const val NEVOA_DO_MARCO = 40
        /** Segundos que o bicho recém-nascido leva para surgir do fundo (transparente a opaco): o bando nasce na tela, longe, e não pode brotar inteiro. */
        internal const val SURGIR = 1.5
        /** Além do [ALCANCE] o tamanho do marco na tela segue a distância só por esta fração dela: a 90 células ele tem o tamanho de um a 45. */
        const val ENCOLHE_DO_MARCO = 0.3
        const val LUZ_MINIMA_DO_MARCO = 215
        const val OLHO = 0.5
        /** Quanto o plano da câmera abre na velocidade máxima do veículo. */
        const val FOV_DO_VEICULO = 0.3
        const val ALTA = 1.5f
        const val ALTURA_DO_TETO = 1.5
        /** Abertura (porta, parede quebrada) a partir da qual dá para ver e passar: a parede deixa de esconder o que está atrás. */
        const val ABERTA = 0.6f
        const val MAX_BATIDAS = 16
        const val MAX_SPRITES = 512
        const val TB = 7
        const val INDICE = 1023L
        const val OPACO = 0xFF shl 24

        /** O alfa dos pixels que brilham (lava, veio de obsidiana): ignoram a luz e a névoa. */
        const val BRASA = 0xFE

        /** A volta inteira do céu que pulsa, em segundos. */
        private const val PERIODO_DO_CEU = 2.1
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
        /** A crosta clara da crista da areia que sobe pela tela de quem afunda (a mesma cor da borda da poça). */
        private const val CROSTA_DE_AREIA = 0xFFE8BE6E.toInt()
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
