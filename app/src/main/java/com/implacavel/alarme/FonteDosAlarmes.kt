// Os alarmes abertos pro Chiron, o outro app do dono, só leitura, com a permissão de assinatura AGENDA (README, "Chiron bridge"):
//   content://com.implacavel.alarme.alarmes/alarmes   uma linha por alarme (COLUNAS_ALARMES; [linhaDoAlarme])
// Escrever não faz nada, e quem toca continua sendo o Tourbillon. O [Alarmes] avisa o `notifyChange` a cada mudança da lista.
package com.implacavel.alarme

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import java.time.ZonedDateTime

internal val COLUNAS_ALARMES = arrayOf("id", "hora", "dias", "rotulo", "ativo", "corrente", "proximo")

val URI_ALARMES: Uri by lazy { Uri.parse("content://com.implacavel.alarme.alarmes/alarmes") } // lazy: o teste JVM não tem Uri

/** A corrente em texto, em inglês, como o Chiron a mostra ("Talk 8 min, Walk 8 min"); vazia vira "No activities". */
internal fun List<Etapa>.resumo(): String =
    joinToString { "${it.atividade.rotulo} ${it.valor} ${it.atividade.unidade}" }.ifEmpty { "No activities" }

/** Uma linha de `/alarmes`, na ordem de [COLUNAS_ALARMES]: `dias` "1,2,3" (vazio = toca uma vez) e `proximo` em epoch ms (nulo se desligado). */
internal fun linhaDoAlarme(a: Alarme, agora: ZonedDateTime): Array<Any?> = arrayOf(
    a.id, a.horario, a.dias.sorted().joinToString(","), a.rotulo, if (a.ativo) 1 else 0, a.corrente.resumo(),
    if (a.ativo) a.proximoDisparo(agora).toInstant().toEpochMilli() else null,
)

class FonteDosAlarmes : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, ordem: String?): Cursor {
        val agora = ZonedDateTime.now()
        return MatrixCursor(COLUNAS_ALARMES).apply { Alarmes.lista.value.forEach { addRow(linhaDoAlarme(it, agora)) } }
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?): Int = 0
}
