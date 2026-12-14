package com.implacavel.alarme.jogo

import kotlin.math.atan
import kotlin.math.hypot

/**
 * A moita esconde: cada célula `esconde` da Floresta. Quem entra anda mais devagar ([MULT_NA_MOITA]) e vê menos
 * ([VISIBILIDADE_NA_MOITA]); depois de [SEGUNDOS_PARA_SUMIR] lá dentro, os bichos perdem o jogador (a [Partida] os deixa parados:
 * não perseguem nem avisam) até ele sair. Sair zera a conta. Não é um esconderijo seguro: atirar revela por [SEGUNDOS_REVELADO], e
 * um bicho a menos de [ALCANCE_DO_OLFATO] células acha o jogador. O Espreita recém-nascido vai para a moita mais perto (a até
 * [ALCANCE_DA_EMBOSCADA] células): a emboscada nasce escondida e espera lá até o jogador chegar a [ALCANCE_DO_BOTE_DA_MOITA] células. A [Partida.cobertura] pede a moldura de folhas nas bordas da tela.
 */
class RegraDaMoita : RegraDoTema {
    private var dentro = 0.0
    /** Por Espreita emboscado: x e y do centro da moita e quanto já esperou (s; [SOLTO] já foi solto). */
    private val emboscados = HashMap<Bicho, DoubleArray>()

    override fun passo(p: Partida, dt: Double) {
        emboscar(p, dt)
        if (!p.mapa.celula(p.jogador.x.toInt(), p.jogador.y.toInt()).esconde) { dentro = 0.0; return }
        dentro += dt
        p.multChao = MULT_NA_MOITA
        p.visibilidade = VISIBILIDADE_NA_MOITA
        if (p.desdeOTiro < SEGUNDOS_REVELADO) dentro = 0.0
        p.escondido = dentro >= SEGUNDOS_PARA_SUMIR && p.bichos.none { it.fase != Fase.MORRENDO && hypot(it.x - p.jogador.x, it.y - p.jogador.y) < ALCANCE_DO_OLFATO }
        p.cobertura = if (p.escondido) 1.0 else COBERTURA_NA_MOITA + (1 - COBERTURA_NA_MOITA) * 0.7 * minOf(1.0, dentro / SEGUNDOS_PARA_SUMIR)
    }

    /**
     * Leva o Espreita que acabou de nascer para o centro da moita mais perto dele que outro Espreita ainda não ocupa (sem moita livre,
     * fica onde nasceu) e o devolve ao centro a cada passo enquanto o jogador não está a até [ALCANCE_DO_BOTE_DA_MOITA] células com a moita na tela:
     * a emboscada espera. Solto assim, ele anda; solto longe e fora da tela (o teto de 10 s de antes) ele chegava por trás do dono, sem nunca ter sido visto (8 vezes mais sustos na floresta).
     * Passados [ESPERA_MAXIMA] s sem o jogador chegar, o bicho some (nunca foi visto) em vez de ficar preso.
     */
    private fun emboscar(p: Partida, dt: Double) {
        emboscados.keys.retainAll(p.bichos) // no máximo 16 bichos: a busca na lista não vale um conjunto novo por passo
        val esgotados = ArrayList<Bicho>()
        for (b in p.bichos) {
            if (b.tipo !== ESPREITA) continue
            val espera = emboscados[b]
            if (espera == null) {
                val x0 = b.x.toInt()
                val y0 = b.y.toInt()
                val moita = (-ALCANCE_DA_EMBOSCADA..ALCANCE_DA_EMBOSCADA).flatMap { dy -> (-ALCANCE_DA_EMBOSCADA..ALCANCE_DA_EMBOSCADA).map { dx -> x0 + dx to y0 + dy } }
                    .filter { (x, y) -> p.mapa.celula(x, y).esconde && !p.bloqueia(x, y) && !p.atrasEPerto(x + 0.5, y + 0.5) && p.bichos.none { o -> o !== b && o.tipo === ESPREITA && o.x.toInt() == x && o.y.toInt() == y } }
                    .minByOrNull { (x, y) -> hypot(x + 0.5 - b.x, y + 0.5 - b.y) }
                if (moita != null && hypot(moita.first + 0.5 - b.x, moita.second + 0.5 - b.y) <= ALCANCE_DA_EMBOSCADA) {
                    b.x = moita.first + 0.5; b.y = moita.second + 0.5
                    emboscados[b] = doubleArrayOf(b.x, b.y, 0.0)
                } else emboscados[b] = doubleArrayOf(b.x, b.y, SOLTO)
            } else if (espera[2] < SOLTO) {
                // solto de vez: o jogador chegou perto e vê a moita, ou o bicho já saiu de ANDAR (não volta mais para a moita)
                if (b.fase != Fase.ANDAR || hypot(p.jogador.x - espera[0], p.jogador.y - espera[1]) <= ALCANCE_DO_BOTE_DA_MOITA && p.visivel(espera[0], espera[1], atan(Render.PLANO))) espera[2] = SOLTO
                else { espera[2] += dt; b.x = espera[0]; b.y = espera[1]; if (espera[2] >= ESPERA_MAXIMA) esgotados += b }
            }
        }
        esgotados.forEach { p.bichos -= it; p.estados.esquecer(it) }
    }

    companion object {
        const val SEGUNDOS_PARA_SUMIR = 2.0
        const val SEGUNDOS_REVELADO = 1.5
        const val ALCANCE_DO_OLFATO = 2.0
        const val ALCANCE_DA_EMBOSCADA = 4
        const val ALCANCE_DO_BOTE_DA_MOITA = 6.0
        const val ESPERA_MAXIMA = 40.0
        private const val SOLTO = 1e9
        const val COBERTURA_NA_MOITA = 0.55
        const val MULT_NA_MOITA = 0.6
        const val VISIBILIDADE_NA_MOITA = 0.8
    }
}
