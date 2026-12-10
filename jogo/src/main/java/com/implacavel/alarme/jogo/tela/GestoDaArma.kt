package com.implacavel.alarme.jogo.tela

/**
 * O toque no ícone da arma: um toque curto alterna as duas últimas; segurar por [SEGURAR_MS] abre a fileira com todas, que fica
 * aberta até escolher uma, tocar fora ou passar [ABERTA_MS]. O tempo vem de fora (ms), para testar sem relógio.
 */
class GestoDaArma {
    @get:Synchronized var aberta = false
        private set
    private var apertouEm = -1L
    private var abriuEm = 0L

    @Synchronized fun apertou(agora: Long) {
        apertouEm = agora
    }

    /** Chamado a cada quadro: abre a fileira quando o dedo já segura o bastante, e a fecha quando ela passa do tempo. */
    @Synchronized fun passo(agora: Long) {
        if (apertouEm >= 0 && !aberta && agora - apertouEm >= SEGURAR_MS) { aberta = true; abriuEm = agora }
        if (aberta && apertouEm < 0 && agora - abriuEm >= ABERTA_MS) aberta = false
    }

    /** O dedo saiu do ícone: `true` se foi um toque curto, que alterna a arma. */
    @Synchronized fun soltou(agora: Long): Boolean {
        passo(agora)
        val toque = apertouEm >= 0 && !aberta
        apertouEm = -1
        if (aberta) abriuEm = agora
        return toque
    }

    @Synchronized fun cancelar() {
        apertouEm = -1
    }

    @Synchronized fun fechar() {
        aberta = false
        apertouEm = -1
    }

    companion object {
        const val SEGURAR_MS = 400L
        const val ABERTA_MS = 4000L
    }
}
