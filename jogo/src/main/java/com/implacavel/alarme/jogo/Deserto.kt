package com.implacavel.alarme.jogo

import kotlin.math.PI
import kotlin.math.cos

val RASTEJO_DO_DESERTO = Rastejo("rastejo-deserto")
val LIGEIRO_DO_DESERTO = Ligeiro("ligeiro-deserto")
val CUSPIDOR_DO_DESERTO = Cuspidor("cuspidor-deserto")
val BOLHA_DO_DESERTO = Bolha("bolha-deserto")
val CHEFE_DO_DESERTO = Chefe("chefe-deserto")

/**
 * A regra do Deserto, em duas partes. A tempestade de areia vai e volta num ciclo de [CICLO] s e fecha a vista ([Partida.visibilidade]).
 * A areia movediça (`prende` na legenda) segura o jogador (ou o buggy) parado por [PRISAO] s ao entrar; depois ele sai devagar
 * ([FUNDO] da velocidade) até pisar fora. A câmera afunda ([AFUNDO]) e treme enquanto está preso. Sair e voltar a pisar prende de novo.
 */
class RegraDoDeserto : RegraDoTema {
    private var tempo = 0.0
    private var preso = 0.0
    private var naAreia = false
    private var fundo = 0.0

    override fun passo(p: Partida, dt: Double) {
        tempo += dt
        p.visibilidade = visibilidade(tempo)
        p.tempestade = (1 - p.visibilidade) / (1 - MINIMA)
        val aqui = p.mapa.celula(p.jogador.x.toInt(), p.jogador.y.toInt()).prende
        if (aqui && !naAreia) preso = PRISAO
        naAreia = aqui
        fundo += ((if (aqui) 1.0 else 0.0) - fundo) * minOf(1.0, dt * 6) // o olho afunda na areia e volta quando sai
        p.afundo = fundo * AFUNDO
        if (!aqui) return
        preso -= dt
        if (preso > 0) p.tremer(TREMOR)
        p.multChao = if (preso > 0) 0.0 else FUNDO
    }

    companion object {
        const val CICLO = 80.0
        const val PRISAO = 1.0
        const val FUNDO = 0.45
        /** Quanto o olho desce na areia (de 0,5 de altura), e a força do tremor de quem se debate preso. */
        const val AFUNDO = 0.3
        private const val TREMOR = 0.3
        /** A menor visibilidade, no auge da tempestade. */
        const val MINIMA = 0.35
        private const val SOBE = 35.0
        private const val AUGE = 43.0
        private const val DESCE = 53.0
        private const val FIM = 61.0

        /** A visibilidade [t] segundos depois do começo: 1 (céu limpo) até [SOBE] s do ciclo, desce a [MINIMA] em 8 s, fica no auge por 10 s e volta em 8 s. */
        fun visibilidade(t: Double): Double {
            val f = t % CICLO
            val forca = when {
                f < SOBE || f >= FIM -> 0.0
                f < AUGE -> (f - SOBE) / (AUGE - SOBE)
                f < DESCE -> 1.0
                else -> (FIM - f) / (FIM - DESCE)
            }
            return 1 - (1 - MINIMA) * (1 - cos(PI * forca)) / 2
        }
    }
}

/** Os objetos só do Deserto (o sprite de cada um está em [SpritesDeDeserto.objetos]). Os que barram são cobertura: a vista e o tiro instantâneo passam. */
val OBJETOS_DO_DESERTO = listOf(
    Objeto("cacto", barra = true), Objeto("arbusto", barra = true), Objeto("palmeira", barra = true), Objeto("coluna-quebrada", barra = true), Objeto("estatua", barra = true),
    Objeto("tenda-vermelha", barra = true), Objeto("tenda-azul", barra = true), Objeto("tenda-ocre", barra = true), Objeto("banca", barra = true),
    Caixote("jarro", vida = 1), Objeto("pedra", barra = true), Objeto("costela", barra = true), Objeto("cranio", barra = true), Objeto("vertebra", barra = true), Objeto("ossada"),
    Objeto("poco", barra = true), Objeto("letreiro"), Objeto("farol", barra = true),
)
