// A tela principal: o cabeçalho, a lista do dia (lembretes do Chiron de hoje e os alarmes), o aviso do remédio e o botão de criar.
package com.implacavel.alarme

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime

/** A tela principal. [onEditar] recebe o alarme a editar, ou um novo (id de [Alarmes.novoId], ainda fora da lista); [onAjustes] abre os ajustes. */
@Composable
fun TelaPrincipal(onEditar: (Alarme) -> Unit, onAjustes: () -> Unit) {
    val ctx = LocalContext.current
    val alarmes by Alarmes.lista.collectAsStateWithLifecycle()
    val tocando by AlarmeService.tocando.collectAsStateWithLifecycle()
    val avisosDeRemedio by Ajustes.avisosDeRemedio.collectAsStateWithLifecycle()
    val agora = agoraACada(15_000) // pros textos "rings in 9 h 12 min"
    val doChironHoje = lembretesDoChiron().filter { it.dia == agora.toLocalDate() }
    val lista = rememberLazyListState()

    Scaffold(
        topBar = {
            BarraDoApp("Tourbillon Alarm", rolavel = lista) {
                IconButton(onClick = onAjustes) { Icon(painterResource(R.drawable.ic_ajustes), contentDescription = "Settings") }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onEditar(Alarme(id = Alarmes.novoId(), hora = 7, minuto = 0)) },
                icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                text = { Text("New alarm") },
            )
        },
    ) { margens ->
        Column(Modifier.fillMaxSize().padding(top = margens.calculateTopPadding())) {
            // Atalho de volta pra tela do alarme, caso a notificação tenha sumido
            tocando?.let { alarme ->
                Button(
                    onClick = { ctx.startActivity(Intent(ctx, AlarmeActivity::class.java)) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Espaco.margem, vertical = 8.dp).height(56.dp),
                ) { Text("⏰ ${alarme.nome} ringing · open") }
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                state = lista,
                contentPadding = PaddingValues(start = Espaco.margem, end = Espaco.margem, top = 8.dp, bottom = margens.calculateBottomPadding() + 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { Cabecalho(alarmes, agora) }
                items(doChironHoje, key = { "chiron-${it.id}-${it.dia}" }) { LinhaDoChiron(it) }
                items(alarmes, key = { it.id }) { alarme ->
                    CartaoAlarme(
                        alarme = alarme,
                        agora = agora,
                        onLigar = { ligado -> salvarEAgendar(ctx, alarme.copy(ativo = ligado)) },
                        onClick = { onEditar(alarme) },
                    )
                }
                if (alarmes.isEmpty()) {
                    item {
                        Text(
                            "No alarms yet. Tap \"New alarm\" to create the first one.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp),
                        )
                    }
                }
            }
        }
    }

    // Os lembretes de remédio que saíram da lista na migração: uma vez só, até o OK
    if (avisosDeRemedio.isNotEmpty()) {
        Dialogo(
            titulo = "Medicine reminders removed",
            onFechar = {},
            confirmar = { BotaoDeTexto("OK", Ajustes::descartarAvisosDeRemedio) },
        ) {
            Column {
                Text("This app no longer has medicine reminders. These alarms were removed:")
                avisosDeRemedio.forEach {
                    Text("${hhmm(it.hora, it.minuto)} · ${resumoDias(it.dias)}${if (it.rotulo.isBlank()) "" else " · ${it.rotulo}"}", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                }
                Text("Recreate them in Chiron.", modifier = Modifier.padding(top = 12.dp))
            }
        }
    }
}

@Composable
private fun Cabecalho(alarmes: List<Alarme>, agora: ZonedDateTime) {
    val proximo = alarmes.filter { it.ativo }.map { it.proximoDisparo(agora) }.minByOrNull { it.toEpochSecond() }
    Column(Modifier.padding(top = 4.dp, bottom = 4.dp)) {
        Text(
            if (proximo == null) {
                "No alarm on"
            } else {
                "Next: ${NOME_CURTO_DIA.getValue(proximo.dayOfWeek.value)}, " +
                    "${hhmm(proximo.toLocalTime())} · ${tempoAte(agora, proximo)}"
            },
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CartaoAlarme(alarme: Alarme, agora: ZonedDateTime, onLigar: (Boolean) -> Unit, onClick: () -> Unit) {
    val corHorario = if (alarme.ativo) Color.Unspecified else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(alarme.horario, fontSize = 44.sp, fontWeight = FontWeight.Bold, color = corHorario)
                Text(
                    listOfNotNull(alarme.rotulo.ifBlank { null }, resumoDias(alarme.dias), alarme.som?.let { "♪ $it" }).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    alarme.corrente.joinToString(" › ") { "${it.atividade.rotulo} ${it.valor} ${it.atividade.unidade}" }.ifEmpty { "no activities: STOP only" },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (alarme.ativo) {
                    Text(
                        "Rings ${tempoAte(agora, alarme.proximoDisparo(agora))}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Switch(checked = alarme.ativo, onCheckedChange = onLigar)
        }
    }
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
        colors = CardDefaults.cardColors(containerColor = Cores.chiron, contentColor = Color.White),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(l.hora, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(88.dp))
            Column {
                Text(l.titulo, style = MaterialTheme.typography.titleMedium)
                Text(if (l.feito) "Chiron · done" else "Chiron", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
