package com.implacavel.alarme.jogo

import kotlin.math.hypot

/**
 * O mapa de caminhos do [Piloto]: o custo de cada célula até um destino (Dijkstra com 8 vizinhos), onde lava, areia que prende e
 * a margem deles custam caro, então a rota só pisa neles sem saída. Porta conta como chão, e móvel que barra (ou quebrou, pelo estado
 * vivo da [Partida]) como parede. Uma [Rota] por partida: guarda os arrays e só refaz o campo quando o destino ou o mapa mudam.
 */
internal class Rota(private val p: Partida) {
    private val m = p.mapa
    private val n = m.largura * m.altura
    private val chao = IntArray(n) { custoDoChao(it) }
    private val comObjeto = BooleanArray(n) { m.celula(it % m.largura, it / m.largura).objeto != null }
    private val custo = IntArray(n)
    private var fila = LongArray(4096)
    private var tamanho = 0
    private var destino = -1
    private var geracao = -1

    /** Fator de custo da célula (1 = chão comum), 0 = parede de verdade. */
    private fun custoDoChao(i: Int): Int {
        val c = m.celula(i % m.largura, i / m.largura)
        if (!c.andavel) return 0
        return when {
            c.danoPorSegundo > 0 -> CUSTO_DE_PERIGO
            c.prende -> CUSTO_DE_AREIA
            c.esconde -> 2
            else -> 1 + if (perigoVizinho(i)) 4 else 0
        }
    }

    private fun perigoVizinho(i: Int) = VIZINHAS.any { (dx, dy) ->
        m.celula(i % m.largura + dx, i / m.largura + dy).let { it.danoPorSegundo > 0 || it.prende }
    }

    /** Dá para pisar na célula [i] agora: chão e sem móvel vivo que barre. */
    fun passavel(i: Int) = chao[i] > 0 && !(comObjeto[i] && p.bloqueia(i % m.largura, i / m.largura))

    /** A célula é lava ou areia que prende. */
    fun perigosa(cx: Int, cy: Int) = m.celula(cx, cy).let { it.danoPorSegundo > 0 || it.prende }

    /** Refaz o campo para a célula (cx, cy), se ela ou o mapa mudaram desde a última vez, só até o custo [limite] (o mesmo em toda chamada de uma `Rota`: fora dele o custo é -1 ou passa do limite). */
    fun ate(cx: Int, cy: Int, limite: Int = Int.MAX_VALUE) {
        val d = cy * m.largura + cx
        if (d == destino && geracao == p.geracaoDoMapa) return
        destino = d
        geracao = p.geracaoDoMapa
        custo.fill(-1)
        tamanho = 0
        if (d !in 0 until n) return
        custo[d] = 0
        empurrar(0, d)
        while (tamanho > 0) {
            val topo = tirar()
            val i = (topo and 0xFFFFFFFFL).toInt()
            val c = (topo ushr 32).toInt()
            if (c > custo[i]) continue
            if (c > limite) break
            val x = i % m.largura
            val y = i / m.largura
            for (k in VIZINHAS.indices) {
                val nx = x + VIZINHAS[k].first
                val ny = y + VIZINHAS[k].second
                if (nx !in 0 until m.largura || ny !in 0 until m.altura) continue
                val j = ny * m.largura + nx
                if (!passavel(j)) continue
                // diagonal só com os dois lados livres: o corpo não passa na quina
                if (k >= 4 && !(passavel(y * m.largura + nx) && passavel(ny * m.largura + x))) continue
                val novo = c + (if (k < 4) 10 else 14) * chao[j]
                if (custo[j] < 0 || novo < custo[j]) { custo[j] = novo; empurrar(novo, j) }
            }
        }
    }

    /** O custo até o destino da célula (cx, cy), -1 se não chega. */
    fun custoEm(cx: Int, cy: Int) = if (cx in 0 until m.largura && cy in 0 until m.altura) custo[cy * m.largura + cx] else -1

    /**
     * Para onde ir agora, de (x, y): desce o campo até [PASSOS] células e vai ao ponto mais longe que dá para alcançar em linha reta, sem
     * quina nem perigo. Já no destino, ele mesmo; sem caminho, nulo.
     */
    fun rumo(x: Double, y: Double): Ponto? {
        var atual = y.toInt() * m.largura + x.toInt()
        if (custo.getOrElse(atual) { -1 } < 0) return null
        if (custo[atual] == 0) return Ponto(atual % m.largura + 0.5, atual / m.largura + 0.5)
        var melhor: Ponto? = null
        for (passo in 0 until PASSOS) {
            val proxima = descer(atual)
            if (proxima < 0) break
            val ponto = Ponto(proxima % m.largura + 0.5, proxima / m.largura + 0.5)
            if (melhor != null && !direto(x, y, ponto.x, ponto.y)) break
            melhor = ponto
            atual = proxima
        }
        return melhor
    }

    /** A vizinha de menor custo, mais barata que a célula [i]; -1 se não há. */
    private fun descer(i: Int): Int {
        val x = i % m.largura
        val y = i / m.largura
        var melhor = -1
        var valor = custo[i]
        for (k in VIZINHAS.indices) {
            val nx = x + VIZINHAS[k].first
            val ny = y + VIZINHAS[k].second
            if (nx !in 0 until m.largura || ny !in 0 until m.altura) continue
            val j = ny * m.largura + nx
            if (custo[j] < 0 || custo[j] >= valor) continue
            if (k >= 4 && !(passavel(y * m.largura + nx) && passavel(ny * m.largura + x))) continue
            melhor = j
            valor = custo[j]
        }
        return melhor
    }

    /** O corpo vai de (x0, y0) a (x1, y1) em linha reta sem tocar parede, móvel nem perigo. */
    fun direto(x0: Double, y0: Double, x1: Double, y1: Double): Boolean {
        val passos = (hypot(x1 - x0, y1 - y0) / 0.2).toInt() + 1
        return (1..passos).all {
            val x = x0 + (x1 - x0) * it / passos
            val y = y0 + (y1 - y0) * it / passos
            p.cabe(x, y) && !perigosa(x.toInt(), y.toInt())
        }
    }

    // A fila de prioridade: chave = custo (32 bits de cima) e índice da célula (32 de baixo), um heap binário em array.
    private fun empurrar(c: Int, i: Int) {
        if (tamanho == fila.size) fila = fila.copyOf(tamanho * 2)
        var k = tamanho++
        val v = (c.toLong() shl 32) or i.toLong()
        while (k > 0) {
            val pai = (k - 1) / 2
            if (fila[pai] <= v) break
            fila[k] = fila[pai]
            k = pai
        }
        fila[k] = v
    }

    private fun tirar(): Long {
        val topo = fila[0]
        val ultimo = fila[--tamanho]
        var k = 0
        while (true) {
            var filho = 2 * k + 1
            if (filho >= tamanho) break
            if (filho + 1 < tamanho && fila[filho + 1] < fila[filho]) filho++
            if (fila[filho] >= ultimo) break
            fila[k] = fila[filho]
            k = filho
        }
        if (tamanho > 0) fila[k] = ultimo
        return topo
    }

    private companion object {
        /** Vizinhas: as 4 de lado e depois as 4 diagonais. */
        val VIZINHAS = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1, 1 to 1, 1 to -1, -1 to 1, -1 to -1)
        const val CUSTO_DE_PERIGO = 40
        const val CUSTO_DE_AREIA = 15
        const val PASSOS = 8
    }
}
