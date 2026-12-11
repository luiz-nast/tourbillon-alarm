package com.implacavel.alarme.jogo

/**
 * A regra do tema Fornalha: a lava queima (o `dano=` da célula, por segundo) e a crosta racha. Pisar numa célula de `piso=crosta`
 * dispara o relógio dela: com [AVISO] s ela esquenta (as juntas brilham mais) e com [RACHA] s vira lava e queima com o `dano=` da própria célula;
 * [REFAZ] s depois a crosta se refaz. O barril de magma explode por ser um [Explosivo], não por esta regra.
 */
class RegraDaFornalha : RegraDoTema {
    private var larg = 0
    /** O passo (índice y * largura + x) de cada crosta, o tempo desde a pisada (-1: intacta) e o ponto de cada célula na lista. */
    private var celulas = IntArray(0)
    private var desde = DoubleArray(0)
    private var posicao = IntArray(0)

    private fun preparar(p: Partida) {
        larg = p.mapa.largura
        celulas = (0 until larg * p.mapa.altura).filter { p.mapa.celula(it % larg, it / larg).piso == CROSTA }.toIntArray()
        desde = DoubleArray(celulas.size) { INTACTA }
        posicao = IntArray(larg * p.mapa.altura) { -1 }.also { m -> celulas.forEachIndexed { k, i -> m[i] = k } }
    }

    override fun passo(p: Partida, dt: Double) {
        if (posicao.isEmpty()) preparar(p)
        val i = p.jogador.y.toInt() * larg + p.jogador.x.toInt()
        val sob = posicao.getOrElse(i) { -1 }
        if (sob >= 0 && desde[sob] == INTACTA) desde[sob] = 0.0
        for (k in celulas.indices) if (desde[k] != INTACTA) envelhecer(p, k, dt)
        val dano = p.mapa.celula(i % larg, i / larg).danoPorSegundo
        if (dano > 0 && (sob < 0 || desde[sob] >= RACHA)) p.ferir(dano * dt)
    }

    private fun envelhecer(p: Partida, k: Int, dt: Double) {
        val antes = desde[k]
        desde[k] += dt
        val i = celulas[k]
        when {
            antes < AVISO && desde[k] >= AVISO -> p.pisos[i] = Pisos.todas.getValue("crosta-quente")
            antes < RACHA && desde[k] >= RACHA -> {
                p.pisos[i] = Pisos.todas.getValue("magma")
                p.evento(TipoDeEvento.QUEBROU, "", i % larg + 0.5, i / larg + 0.5)
                p.particulas.faisca(i % larg + 0.5, i / larg + 0.5, 0.1, 0xFFFF8A2A.toInt(), 10)
            }
            desde[k] >= RACHA + REFAZ -> {
                p.pisos[i] = Pisos.todas.getValue(CROSTA)
                desde[k] = INTACTA
            }
        }
    }

    companion object {
        const val CROSTA = "crosta"
        /** Segundos desde a pisada até esquentar, até rachar e (depois de rachar) até se refazer. */
        const val AVISO = 1.5
        const val RACHA = 3.0
        const val REFAZ = 20.0
        private const val INTACTA = -1.0
    }
}
