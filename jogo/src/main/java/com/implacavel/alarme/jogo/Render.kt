package com.implacavel.alarme.jogo

import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * O raycaster crescido, em software: céu em panorama, chão texturizado (floor casting), paredes de alturas diferentes
 * (cada raio guarda todas as paredes baixas até uma alta, e desenha de trás para a frente), porta que levanta, sprites com
 * profundidade, luz e névoa do tema e a arma na mão. Escreve ARGB direto num IntArray; as faixas de linhas e de colunas
 * rodam em paralelo no [executor] que a tela entrega, em [faixas] partes (no teste, uma thread e uma faixa). Um quadro por
 * vez: guarda o estado do quadro em campos.
 */
class Render(private val executor: ExecutorService, private val faixas: Int = 1) {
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
    private var nevoaCor = 0
    private var ceu = IntArray(0)

    // O que o mapa diz de cada célula, resolvido uma vez por mapa
    private var mapaDoCache: Mapa? = null
    private var pisoDe = emptyArray<IntArray>()
    private var paredeDe = emptyArray<IntArray?>()
    private var alturaDe = FloatArray(0)

    // Por coluna: distância da primeira e da última parede do raio, e o topo da primeira (o sprite que está atrás de uma parede baixa aparece acima dela)
    private var zPerto = DoubleArray(0)
    private var zLonge = DoubleArray(0)
    private var topoPerto = IntArray(0)
    private var ceuU = IntArray(0)

    // Sprites visíveis do quadro, já projetados, do mais longe para o mais perto
    private val sProf = DoubleArray(MAX_SPRITES)
    private val sCentro = IntArray(MAX_SPRITES)
    private val sLarg = IntArray(MAX_SPRITES)
    private val sAlt = IntArray(MAX_SPRITES)
    private val sTopo = IntArray(MAX_SPRITES)
    private val sTex = arrayOfNulls<IntArray>(MAX_SPRITES)
    private val sOrdem = IntArray(MAX_SPRITES)
    private var nSprites = 0

    fun renderizar(saida: IntArray, w: Int, h: Int, p: Partida) {
        buf = saida; partida = p; mapa = p.mapa; largura = w; altura = h; meio = h / 2
        ceu = p.tema.ceu
        nevoaCor = p.tema.nevoa
        visibilidade = p.visibilidade.coerceIn(0.1, 1.0)
        kLuz = p.tema.luz * p.dificuldade.escuridao / (visibilidade * visibilidade)
        if (mapaDoCache !== mapa) resolverMapa()
        val v = p.dirigindo // dentro do veículo: câmera mais alta e campo de visão que abre com a velocidade
        olho = v?.tipo?.olho ?: OLHO
        plano = PLANO + if (v != null) FOV_DO_VEICULO * (v.velocidade / v.tipo.velocidade).coerceIn(0.0, 1.0) else 0.0
        foco = w / (2 * plano)
        px = p.jogador.x; py = p.jogador.y
        dirX = cos(p.jogador.angulo); dirY = sin(p.jogador.angulo)
        planoX = -dirY * plano; planoY = dirX * plano
        if (zPerto.size != w) { zPerto = DoubleArray(w); zLonge = DoubleArray(w); topoPerto = IntArray(w); ceuU = IntArray(w) }
        for (x in 0 until w) {
            val a = p.jogador.angulo + atan((2.0 * (x + 0.5) / w - 1) * plano)
            ceuU[x] = ((a / (2 * PI) * Tema.CEU_L).toInt()).mod(Tema.CEU_L)
        }
        paralelo(h, ::chao)
        paralelo(w, ::paredes)
        projetarSprites()
        paralelo(w, ::desenharSprites)
        if (partida.dirigindo != null) Capo.desenhar(buf, largura, altura, partida) else armaNaMao()
    }

    private fun resolverMapa() {
        mapaDoCache = mapa
        val celulas = (0 until mapa.largura * mapa.altura).map { mapa.celula(it % mapa.largura, it / mapa.largura) }
        pisoDe = Array(celulas.size) { Pisos.todas.getValue(celulas[it].piso) }
        paredeDe = Array(celulas.size) { celulas[it].parede?.let(Paredes.todas::getValue) }
        alturaDe = FloatArray(celulas.size) { celulas[it].altura }
    }

    private fun paralelo(total: Int, trabalho: (Int, Int) -> Unit) {
        val fatia = (total + faixas - 1) / faixas
        executor.invokeAll((0 until faixas).map { i -> Callable { trabalho(i * fatia, minOf(total, (i + 1) * fatia)) } }).forEach { it.get() }
    }

    private fun chao(y0: Int, y1: Int) {
        for (y in y0 until y1) {
            val linha = y * largura
            if (y < meio) {
                val v = minOf(Tema.CEU_A - 1, y * Tema.CEU_A / meio) * Tema.CEU_L
                for (x in 0 until largura) buf[linha + x] = ceu[v + ceuU[x]]
                continue
            }
            val d = olho * foco / (y + 0.5 - meio)
            if (d >= ALCANCE) { buf.fill(nevoaCor, linha, linha + largura); continue }
            val luz = luz(d)
            val nev = nevoa(d)
            var fx = px + d * (dirX - planoX)
            var fy = py + d * (dirY - planoY)
            val sx = 2 * d * planoX / largura
            val sy = 2 * d * planoY / largura
            for (x in 0 until largura) {
                val cx = floor(fx).toInt()
                val cy = floor(fy).toInt()
                if (cx in 0 until mapa.largura && cy in 0 until mapa.altura) {
                    val tx = ((fx - cx) * Pintura.L).toInt()
                    val ty = ((fy - cy) * Pintura.L).toInt()
                    buf[linha + x] = sombra(pisoDe[cy * mapa.largura + cx][ty * Pintura.L + tx], luz, nev)
                } else buf[linha + x] = nevoaCor
                fx += sx
                fy += sy
            }
        }
    }

    private fun paredes(x0: Int, x1: Int) {
        val dist = DoubleArray(MAX_BATIDAS)
        val celula = IntArray(MAX_BATIDAS)
        val lado = IntArray(MAX_BATIDAS)
        val u = IntArray(MAX_BATIDAS)
        for (x in x0 until x1) {
            val camera = 2.0 * (x + 0.5) / largura - 1
            val rdx = dirX + planoX * camera
            val rdy = dirY + planoY * camera
            var mx = floor(px).toInt()
            var my = floor(py).toInt()
            val dx = if (rdx == 0.0) 1e30 else abs(1 / rdx)
            val dy = if (rdy == 0.0) 1e30 else abs(1 / rdy)
            val passoX = if (rdx < 0) -1 else 1
            val passoY = if (rdy < 0) -1 else 1
            var latX = if (rdx < 0) (px - mx) * dx else (mx + 1 - px) * dx
            var latY = if (rdy < 0) (py - my) * dy else (my + 1 - py) * dy
            var achadas = 0
            var fechou = false
            while (achadas < MAX_BATIDAS) {
                val l: Int
                val d: Double
                if (latX < latY) { d = latX; latX += dx; mx += passoX; l = 0 } else { d = latY; latY += dy; my += passoY; l = 1 }
                if (d > ALCANCE || mx !in 0 until mapa.largura || my !in 0 until mapa.altura) break
                val i = my * mapa.largura + mx
                if (paredeDe[i] == null) continue
                val acerto = (if (l == 0) py + d * rdy else px + d * rdx).let { it - floor(it) }
                val coluna = (acerto * Pintura.L).toInt()
                dist[achadas] = d.coerceAtLeast(0.05); celula[achadas] = i; lado[achadas] = l
                u[achadas] = if ((l == 0 && rdx > 0) || (l == 1 && rdy < 0)) Pintura.L - 1 - coluna else coluna
                achadas++
                if (alturaDe[i] >= ALTA && partida.abertura[i] == 0f) { fechou = true; break }
            }
            zPerto[x] = if (achadas > 0) dist[0] else ALCANCE + 1
            zLonge[x] = if (fechou) dist[achadas - 1] else ALCANCE + 1
            topoPerto[x] = altura
            for (k in achadas - 1 downTo 0) {
                val i = celula[k]
                val linhaAlta = foco / dist[k]
                val h = alturaDe[i] * linhaAlta
                val topo = meio + olho * linhaAlta - h
                val aberta = partida.abertura[i] // só as portas saem do zero
                val ini = maxOf(0, floor(topo).toInt())
                val fim = minOf(altura, (topo + h * (1 - aberta)).toInt())
                if (k == 0) topoPerto[x] = ini
                val luz = luz(dist[k]) * (if (lado[k] == 1) 190 else 256) shr 8
                val nev = nevoa(dist[k])
                val tex = paredeDe[i]!!
                val passo = Pintura.L / linhaAlta
                var v = (ini - topo) * passo
                for (y in ini until fim) {
                    buf[y * largura + x] = sombra(tex[(v.toInt() and 63) * Pintura.L + u[k]], luz, nev)
                    v += passo
                }
            }
        }
    }

    private fun projetarSprites() {
        nSprites = 0
        val inversa = 1.0 / (planoX * dirY - dirX * planoY)
        fun projetar(x: Double, y: Double, s: Sprite) {
            if (nSprites == MAX_SPRITES) return
            val sx = x - px
            val sy = y - py
            val prof = inversa * (-planoY * sx + planoX * sy)
            if (prof < 0.2 || prof > ALCANCE) return
            val lateral = inversa * (dirY * sx - dirX * sy)
            val linhaAlta = foco / prof
            val larg = (linhaAlta * s.larg).toInt()
            val centro = (largura / 2.0 * (1 + lateral / prof)).toInt()
            if (centro + larg / 2 < 0 || centro - larg / 2 >= largura) return
            val i = nSprites++
            sProf[i] = prof; sCentro[i] = centro; sLarg[i] = larg; sAlt[i] = (linhaAlta * s.alt).toInt()
            sTopo[i] = (meio + olho * linhaAlta - linhaAlta * s.alt).toInt(); sTex[i] = s.pixels
        }
        val p = partida
        for (o in p.objetos) projetar(o.x, o.y, o.tipo.sprite)
        for (v in p.veiculos) projetar(v.x, v.y, v.sprite(px, py))
        for (i in p.itens) projetar(i.x, i.y, SpritesDeObjetos.todas.getValue(i.tipo.sprite))
        for (t in p.projeteis) projetar(t.x, t.y, SpritesDeObjetos.todas.getValue(t.sprite))
        p.altar?.let { projetar(it.x, it.y, SpritesDeObjetos.todas.getValue("altar")) }
        for (b in p.bichos) projetar(b.x, b.y, b.tipo.sprite(b))
        // Inserção do mais longe para o mais perto (poucas dezenas visíveis)
        for (i in 0 until nSprites) {
            var j = i
            while (j > 0 && sProf[sOrdem[j - 1]] < sProf[i]) { sOrdem[j] = sOrdem[j - 1]; j-- }
            sOrdem[j] = i
        }
    }

    private fun desenharSprites(x0: Int, x1: Int) {
        for (k in 0 until nSprites) {
            val s = sOrdem[k]
            val prof = sProf[s]
            val xs = sCentro[s] - sLarg[s] / 2
            val luz = maxOf(luz(prof), 110)
            val nev = nevoa(prof)
            val tex = sTex[s]!!
            val ys = sTopo[s]
            val h = sAlt[s].coerceAtLeast(1)
            val w = sLarg[s].coerceAtLeast(1)
            for (x in maxOf(x0, xs) until minOf(x1, xs + w)) {
                val ate = if (prof < zPerto[x]) altura else if (prof < zLonge[x]) topoPerto[x] else continue
                val u = (x - xs) * Pintura.L / w
                for (y in maxOf(0, ys) until minOf(ate, ys + h)) {
                    val c = tex[((y - ys) * Pintura.L / h) * Pintura.L + u]
                    if (c ushr 24 != 0) buf[y * largura + x] = sombra(c, luz, nev)
                }
            }
        }
    }

    /** A arma na mão, embaixo no meio, que recua quando atira. */
    private fun armaNaMao() {
        val tex = partida.jogador.arma.sprite
        val tamanho = altura * 3 / 5
        val x0 = largura / 2 - tamanho / 2
        val recuo = ((1 - partida.desdeOTiro / 0.12).coerceIn(0.0, 1.0) * tamanho / 8).toInt()
        val y0 = altura - tamanho + recuo + tamanho / 10
        for (y in maxOf(0, y0) until minOf(altura, y0 + tamanho)) for (x in maxOf(0, x0) until minOf(largura, x0 + tamanho)) {
            val c = tex[((y - y0) * Pintura.L / tamanho) * Pintura.L + (x - x0) * Pintura.L / tamanho]
            if (c ushr 24 != 0) buf[y * largura + x] = c
        }
    }

    /** Brilho 0..256 pela distância. */
    private fun luz(d: Double) = (256 / (1 + d * d * kLuz)).toInt()

    /** Quanto da névoa 0..256 cobre o que está a [d] células. */
    private fun nevoa(d: Double) = ((d / visibilidade - 4) / (ALCANCE - 4)).coerceIn(0.0, 1.0).let { (it * it * 256).toInt() }

    private fun sombra(c: Int, luz: Int, nev: Int): Int {
        val r = ((c shr 16) and 255) * luz shr 8
        val g = ((c shr 8) and 255) * luz shr 8
        val b = (c and 255) * luz shr 8
        val n = nevoaCor
        return (255 shl 24) or ((r + ((((n shr 16) and 255) - r) * nev shr 8)) shl 16) or
            ((g + ((((n shr 8) and 255) - g) * nev shr 8)) shl 8) or (b + (((n and 255) - b) * nev shr 8))
    }

    private companion object {
        /** Meia largura do plano da câmera: campo de visão horizontal de uns 74 graus. */
        const val PLANO = 0.75
        const val ALCANCE = 26.0
        const val OLHO = 0.5
        /** Quanto o plano da câmera abre na velocidade máxima do veículo. */
        const val FOV_DO_VEICULO = 0.3
        const val ALTA = 1.5f
        const val MAX_BATIDAS = 8
        const val MAX_SPRITES = 512
    }
}
