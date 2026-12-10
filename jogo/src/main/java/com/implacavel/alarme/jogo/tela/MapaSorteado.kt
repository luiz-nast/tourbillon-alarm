package com.implacavel.alarme.jogo.tela

import android.content.Context
import com.implacavel.alarme.jogo.Mapa

/** O sorteio do mapa de cada partida: guarda o último nas preferências (do jogo, não do alarme) e o núcleo ([Mapa.sortear]) nunca o repete. */
object MapaSorteado {
    private const val PREFERENCIAS = "jogo"
    private const val ULTIMO = "ultimo_mapa"

    fun sortear(ctx: Context): String {
        val preferencias = ctx.applicationContext.getSharedPreferences(PREFERENCIAS, Context.MODE_PRIVATE)
        return Mapa.sortear(preferencias.getString(ULTIMO, null)).also { preferencias.edit().putString(ULTIMO, it).apply() }
    }
}
