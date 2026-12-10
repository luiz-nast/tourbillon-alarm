// Os lembretes da semana do Chiron, o outro app do dono, só para ler (README, "Chiron bridge"): a tela principal (TelaPrincipal.kt) mostra os do dia escolhido e marca a semana.
// Sem o Chiron (ou sem a permissão), a leitura volta vazia e nada aparece nem quebra.
package com.implacavel.alarme

import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.time.LocalDate

/** Uma ocorrência de lembrete do Chiron: [hora] "HH:MM", [feito] é o do lembrete (quem repete é sempre falso). */
internal data class LembreteDoChiron(val id: String, val dia: LocalDate, val hora: String, val titulo: String, val feito: Boolean)

object LembretesDoChiron {
    const val PACOTE = "io.github.luiz_nast.chiron.routine"
    private val URI: Uri by lazy { Uri.parse("content://$PACOTE.agenda/semana") } // lazy: o teste JVM não tem Uri

    /** Lê `/semana`. Sem o Chiron, ou sem a permissão: vazio. */
    internal fun ler(ctx: Context): List<LembreteDoChiron> =
        lerDe({ ctx.contentResolver.query(URI, null, null, null, null) }) { Log.w(TAG, "Lembrete do Chiron ilegível: $it") }

    /** O que [ler] faz com o cursor de [consulta] (o teste JVM não tem ContentResolver). Uma linha ruim cai fora, avisando [falhou]; id repetido no mesmo dia também (a chave da lista da tela). */
    internal fun lerDe(consulta: () -> Cursor?, falhou: (Throwable) -> Unit = {}): List<LembreteDoChiron> = runCatching {
        consulta()?.use { c ->
            buildList { while (c.moveToNext()) runCatching { add(c.lembrete()) }.onFailure(falhou) }
        }
    }.getOrNull().orEmpty().distinctBy { it.id to it.dia }

    internal fun abrir(ctx: Context) {
        ctx.packageManager.getLaunchIntentForPackage(PACOTE)?.let { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Observa `/semana` até o observador sair; sem o Chiron o Android lança SecurityException, e aí nada é observado. */
    internal fun observar(ctx: Context, aoMudar: () -> Unit): ContentObserver {
        val observador = object : ContentObserver(Handler(Looper.getMainLooper())) { override fun onChange(selfChange: Boolean) = aoMudar() }
        runCatching { ctx.contentResolver.registerContentObserver(URI, true, observador) }
        return observador
    }

    private fun Cursor.lembrete() = LembreteDoChiron(
        texto("id"), LocalDate.parse(texto("dia")), texto("hora").also { require(Regex("""\d\d:\d\d""").matches(it)) }, texto("titulo"),
        getInt(getColumnIndexOrThrow("feito")) == 1,
    )

    private fun Cursor.texto(coluna: String) = getString(getColumnIndexOrThrow(coluna)) ?: ""
}
