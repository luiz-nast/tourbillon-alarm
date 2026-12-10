package com.implacavel.alarme.jogo

/**
 * A moita esconde: cada célula `esconde` da Floresta. Quem entra anda mais devagar ([MULT_NA_MOITA]) e vê menos
 * ([VISIBILIDADE_NA_MOITA]); depois de [SEGUNDOS_PARA_SUMIR] lá dentro, os bichos perdem o jogador (a [Partida] os deixa parados:
 * não perseguem nem avisam) até ele sair. Sair zera a conta.
 */
class RegraDaMoita : RegraDoTema {
    private var dentro = 0.0

    override fun passo(p: Partida, dt: Double) {
        if (!p.mapa.celula(p.jogador.x.toInt(), p.jogador.y.toInt()).esconde) { dentro = 0.0; return }
        dentro += dt
        p.multChao = MULT_NA_MOITA
        p.visibilidade = VISIBILIDADE_NA_MOITA
        if (dentro >= SEGUNDOS_PARA_SUMIR) p.escondido = true
    }

    companion object {
        const val SEGUNDOS_PARA_SUMIR = 2.0
        const val MULT_NA_MOITA = 0.6
        const val VISIBILIDADE_NA_MOITA = 0.8
    }
}
