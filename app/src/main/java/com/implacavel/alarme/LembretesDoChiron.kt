// Os lembretes da semana do Chiron, o outro app do dono, só para ler (README, "Chiron bridge"): a tela principal mostra os de hoje, na
// cor do Chiron e com o nome em texto. Sem o Chiron (ou sem a permissão), a leitura volta vazia e nada aparece nem quebra.
package com.implacavel.alarme

import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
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

/** Os lembretes da semana do Chiron, lidos de novo a cada mudança dele, só enquanto a tela está à vista (o observador sai quando ela sai). */
@Composable
internal fun lembretesDoChiron(): List<LembreteDoChiron> {
    val ctx = LocalContext.current
    val dono = LocalLifecycleOwner.current
    var lembretes by remember { mutableStateOf(emptyList<LembreteDoChiron>()) }
    LaunchedEffect(dono) {
        dono.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val mudou = Channel<Unit>(Channel.CONFLATED).apply { trySend(Unit) }
            val observador = LembretesDoChiron.observar(ctx) { mudou.trySend(Unit) }
            try { for (m in mudou) lembretes = withContext(Dispatchers.IO) { LembretesDoChiron.ler(ctx) } } finally { ctx.contentResolver.unregisterContentObserver(observador) }
        }
    }
    return lembretes
}

/** A linha de um lembrete do Chiron: só leitura, na cor dele, com o nome em texto na segunda linha; tocar abre o Chiron. */
@Composable
internal fun LinhaDoChiron(l: LembreteDoChiron) {
    val ctx = LocalContext.current
    Card(
        onClick = { LembretesDoChiron.abrir(ctx) },
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = ChironAzul, contentColor = Color.White),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(l.hora, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(88.dp))
            Column {
                Text(l.titulo, style = MaterialTheme.typography.titleMedium)
                Text(if (l.feito) "Chiron, done" else "Chiron", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
