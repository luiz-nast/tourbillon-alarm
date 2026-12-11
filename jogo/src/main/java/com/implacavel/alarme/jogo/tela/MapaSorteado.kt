package com.implacavel.alarme.jogo.tela

import android.content.Context
import com.implacavel.alarme.jogo.Mapa

/**
 * O sorteio do mapa de cada partida: guarda o último nas preferências (do jogo, não do alarme) e o núcleo ([Mapa.sortear]) nunca o repete.
 * As preferências ficam no armazenamento protegido por dispositivo, como as do alarme: com o celular reiniciado e ainda bloqueado
 * o armazenamento comum lança exceção, e o sorteio cai no puro (sem lembrar o último) em vez de derrubar o alarme.
 */
object MapaSorteado {
    private const val PREFERENCIAS = "jogo"
    private const val ULTIMO = "ultimo_mapa"

    private fun preferencias(ctx: Context) = runCatching { ctx.applicationContext.createDeviceProtectedStorageContext().getSharedPreferences(PREFERENCIAS, Context.MODE_PRIVATE) }.getOrNull()

    fun sortear(ctx: Context): String {
        val preferencias = preferencias(ctx)
        return Mapa.sortear(preferencias?.getString(ULTIMO, null)).also { preferencias?.edit()?.putString(ULTIMO, it)?.apply() }
    }

    /** Um mapa escolhido de fora do sorteio (o do teste) também é o último: o alarme de verdade não o repete. */
    fun lembrar(ctx: Context, id: String) { preferencias(ctx)?.edit()?.putString(ULTIMO, id)?.apply() }
}
