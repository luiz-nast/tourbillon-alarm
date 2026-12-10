package com.implacavel.alarme.jogo.tela

/**
 * As cores do HUD, copiadas da paleta game do alarme (`CoresDoGame` em `Tema.kt` do app; ui.md §2.2 do time C da rodada 5):
 * a única casca escura, sem destaque. O módulo não depende do app, então os valores moram aqui.
 */
internal object CoresDoHud {
    const val HUD = 0xFF17110F.toInt() // game-hud: faixa do HUD e fundo dos controles
    const val TEXTO = 0xFFFFF8F7.toInt() // game-text
    const val APAGADO = 0xFFCDBDB9.toInt() // game-muted
    const val TRILHO = 0xFF514B49.toInt() // game-track
    const val CONTORNO = 0xFF8C7B77.toInt() // game-outline
    /** O `Alerta` do Chiron (#E0B04A): a mira muda para ele quando há bicho na linha do tiro. */
    const val ALERTA = 0xFFE0B04A.toInt()

    /** [cor] com a opacidade [fracao] (0 a 1). */
    fun com(cor: Int, fracao: Float) = (cor and 0xFFFFFF) or ((255 * fracao).toInt().coerceIn(0, 255) shl 24)
}
