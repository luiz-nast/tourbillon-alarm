package com.implacavel.alarme.jogo

import kotlin.math.hypot

/** Um lugar com nome do mapa (uma praça, um mercado): o nome aparece ao entrar. Linha `lugar: x y raio Nome` no cabeçalho do mapa. */
data class Lugar(val nome: String, val x: Double, val y: Double, val raio: Double) {
    fun contem(px: Double, py: Double) = hypot(px - x, py - y) < raio
}

/** Para onde a bússola aponta: o altar a vista ou o próximo lugar do circuito. */
data class Destino(val nome: String, val x: Double, val y: Double, val altar: Boolean)

class Bussola(private val p: Partida) {
    // Um Destino por alvo, criado uma vez: a tela lê a bússola a cada quadro e não pode alocar
    private var altarVisto: Altar? = null
    private var doAltar: Destino? = null
    private val dosLugares = arrayOfNulls<Destino>(p.mapa.lugares.size)

    /** O altar, se há um; senão o [lugar]. Sem nenhum dos dois, `null`. */
    fun destino(): Destino? {
        p.altar?.let {
            if (it !== altarVisto) { altarVisto = it; doAltar = Destino("Altar", it.x, it.y, true) }
            return doAltar
        }
        return lugar()
    }

    /** O primeiro lugar à frente no circuito, sem contar aquele em que o jogador está; `null` sem nenhum. */
    fun lugar(): Destino? {
        val n = p.mapa.trilha.size
        var i = -1
        var menor = Int.MAX_VALUE
        for (k in p.mapa.lugares.indices) {
            if (p.mapa.lugares[k].contem(p.jogador.x, p.jogador.y)) continue
            val d = (p.mapa.posicaoDosLugares[k] - p.progresso).mod(n)
            if (d < menor) { i = k; menor = d }
        }
        if (i < 0) return null
        return dosLugares[i] ?: p.mapa.lugares[i].let { Destino(it.nome, it.x, it.y, false) }.also { dosLugares[i] = it }
    }
}

/** Mortes em sequência rápida: cada morte dentro de [JANELA] s da anterior sobe a sequência; passada a janela, zera. */
class Combo {
    var sequencia = 0
        private set
    /** Segundos que faltam para a sequência zerar. */
    var resta = 0.0
        private set

    /** 1 (sem combo), 2 a partir da 2ª morte da sequência, 3 a partir da 4ª. */
    val multiplicador get() = if (sequencia >= 4) 3 else if (sequencia >= 2) 2 else 1

    fun matou() {
        sequencia++
        resta = JANELA
    }

    fun passo(dt: Double) {
        if (resta <= 0) return
        resta -= dt
        if (resta <= 0) zerar()
    }

    fun zerar() {
        sequencia = 0
        resta = 0.0
    }

    companion object {
        const val JANELA = 2.5
    }
}
