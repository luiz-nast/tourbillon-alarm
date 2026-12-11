// A tela principal: a semana (segunda a domingo) com as marcas, a lista do dia escolhido (alarmes e lembretes do Chiron por hora), o "+", o desfazer e o aviso do remédio.
package com.implacavel.alarme

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle as EstiloDeTexto
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Os dias da semana de [hoje], de segunda a domingo. */
internal fun semanaDe(hoje: LocalDate): List<LocalDate> = (0L..6L).map { hoje.with(DayOfWeek.MONDAY).plusDays(it) }

/** Se o alarme toca em [dia]: pelos dias da semana dele; o de uma vez, no dia do próximo disparo, ou no domingo se ele cai na semana seguinte (senão sumiria da tela). */
internal fun Alarme.tocaEm(dia: LocalDate, agora: ZonedDateTime): Boolean =
    if (dias.isEmpty()) minOf(proximoDisparo(agora).toLocalDate(), agora.toLocalDate().with(DayOfWeek.SUNDAY)) == dia else dia.dayOfWeek.value in dias

/** Os lembretes de [dia]; o id repetido no mesmo dia vale um só (a chave da lista não pode repetir). */
internal fun List<LembreteDoChiron>.doDia(dia: LocalDate): List<LembreteDoChiron> = filter { it.dia == dia }.distinctBy { it.id }

/** Uma linha da lista do dia: um alarme ou um lembrete do Chiron, os dois ordenados pela hora. */
private sealed interface ItemDoDia {
    val hora: String
    val chave: String

    class DeAlarme(val alarme: Alarme) : ItemDoDia {
        override val hora get() = alarme.horario
        override val chave get() = "alarme-${alarme.id}"
    }

    class DoChiron(val lembrete: LembreteDoChiron) : ItemDoDia {
        override val hora get() = lembrete.hora
        override val chave get() = "chiron-${lembrete.id}"
    }
}

private val DIA_CURTO = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
private val DIA_LONGO = DateTimeFormatter.ofPattern("EEEE, d MMM", Locale.ENGLISH)

/** A tela principal. [onEditar] recebe o alarme a editar, ou um novo (id de [Alarmes.novoId], ainda fora da lista); [onAjustes] abre os ajustes. */
@Composable
fun TelaPrincipal(onEditar: (Alarme) -> Unit, onAjustes: () -> Unit) = ComLinhaInteira { CorpoDaPrincipal(onEditar, onAjustes) }

/** O tipo do tema com a linha do ui.md inteira (sem aparar a primeira e a última), só nas telas da principal, do editor e dos sons. */
@Composable
internal fun ComLinhaInteira(conteudo: @Composable () -> Unit) =
    ProvideTextStyle(EstiloDeTexto(lineHeightStyle = LinhaInteira), conteudo)

/** [base] por cima do estilo em vigor: um `style =` explícito troca o [LocalTextStyle], e a linha inteira de [ComLinhaInteira] se perderia. */
@Composable
internal fun tipo(base: EstiloDeTexto) = LocalTextStyle.current.merge(base)

@Composable
private fun CorpoDaPrincipal(onEditar: (Alarme) -> Unit, onAjustes: () -> Unit) {
    val ctx = LocalContext.current
    val alarmes by Alarmes.lista.collectAsStateWithLifecycle()
    val tocando by AlarmeService.tocando.collectAsStateWithLifecycle()
    val avisosDeRemedio by Ajustes.avisosDeRemedio.collectAsStateWithLifecycle()
    val agora = agoraACada(60_000) // vira o dia sozinha
    val hoje = agora.toLocalDate()
    val semana = semanaDe(hoje)
    val doChiron = lembretesDoChiron()
    var escolhido by remember { mutableStateOf<LocalDate?>(null) } // nulo = hoje
    val dia = escolhido?.takeIf { it in semana } ?: hoje
    val lista = rememberLazyListState()
    val avisos = remember { SnackbarHostState() }
    val escopo = rememberCoroutineScope()
    var anterior by remember { mutableStateOf(alarmes) }

    // O editor mexe na lista: salvou, a semana vai pro dia em que o alarme toca; excluiu, o aviso devolve o alarme
    LaunchedEffect(alarmes) {
        val antes = anterior
        anterior = alarmes
        alarmes.firstOrNull { novo -> antes.firstOrNull { it.id == novo.id }?.copy(ativo = novo.ativo) != novo }?.let { salvo ->
            // o primeiro dia desta semana, de hoje em diante, em que ele toca; se só tocou antes de hoje, esse dia (senão o alarme novo não apareceria na lista)
            escolhido = (semana.firstOrNull { it >= hoje && salvo.tocaEm(it, agora) } ?: semana.first { salvo.tocaEm(it, agora) }).takeIf { it != hoje }
        }
        val excluido = antes.firstOrNull { velho -> alarmes.none { it.id == velho.id } } ?: return@LaunchedEffect
        // o snackbar de 5 s: sem o limite, ficaria até o dono tocar
        // no escopo da tela, não no efeito: outra mudança na lista nesses 5 s reinicia o efeito e não pode cancelar o desfazer
        escopo.launch {
            avisos.currentSnackbarData?.dismiss() // o 2º aviso não espera a vez do 1º (a espera comeria os 5 s dele)
            val resposta = withTimeoutOrNull(5_000) { avisos.showSnackbar("Deleted.", "Undo", duration = SnackbarDuration.Indefinite) }
            if (resposta == SnackbarResult.ActionPerformed) {
                salvarEAgendar(ctx, excluido)
                anterior = Alarmes.lista.value // devolver não é salvar: a semana fica onde está
            }
        }
    }

    val itens = (alarmes.filter { it.tocaEm(dia, agora) }.map { ItemDoDia.DeAlarme(it) } + doChiron.doDia(dia).map { ItemDoDia.DoChiron(it) }).sortedBy { it.hora }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            BarraDoApp("Tourbillon", rolavel = lista) {
                IconButton(onClick = onAjustes) { Icon(painterResource(R.drawable.ic_ajustes), contentDescription = "Settings") }
            }
            // Atalho de volta pra tela do alarme, caso a notificação tenha sumido
            tocando?.let { alarme ->
                BotaoCheio("${alarme.nome} ringing, open", { ctx.startActivity(Intent(ctx, AlarmeActivity::class.java)) }, Modifier.padding(horizontal = Espaco.margem, vertical = Espaco.pequeno))
            }
            LazyColumn(Modifier.fillMaxSize(), state = lista, contentPadding = PaddingValues(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 96.dp)) {
                item {
                    Regua(
                        semana, hoje, dia,
                        comAlarme = semana.filter { d -> alarmes.any { it.ativo && it.tocaEm(d, agora) } }.toSet(),
                        comChiron = doChiron.map { it.dia }.toSet(),
                    ) { escolhido = it }
                }
                item {
                    Text(
                        if (dia == hoje) "Today, ${dia.format(DIA_CURTO)}" else dia.format(DIA_LONGO),
                        style = tipo(MaterialTheme.typography.titleMedium),
                        modifier = Modifier.padding(start = Espaco.margem, end = Espaco.margem, top = Espaco.bloco, bottom = Espaco.conteudo),
                    )
                }
                itemsIndexed(itens, key = { _, it -> it.chave }) { i, item ->
                    when (item) {
                        is ItemDoDia.DeAlarme -> LinhaDoAlarme(
                            item.alarme, divisor = i < itens.lastIndex,
                            onLigar = { ligado -> salvarEAgendar(ctx, item.alarme.copy(ativo = ligado)) },
                            onClick = { onEditar(item.alarme) },
                        )
                        is ItemDoDia.DoChiron -> LinhaDoChiron(item.lembrete, divisor = i < itens.lastIndex)
                    }
                }
                if (itens.isEmpty()) {
                    item {
                        Column(Modifier.padding(start = Espaco.margem, end = Espaco.margem, top = 36.dp)) {
                            Text("No alarms ${if (dia == hoje) "today" else "on ${dia.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}"}.")
                            Spacer(Modifier.height(Espaco.conteudo)) // 12 entre as linhas: a maquete as cola, fora do ritmo 12/24
                            Text("Tap + to add one.", color = Cores.tinta2)
                        }
                    }
                }
            }
        }
        // ao lado do "+" (56 de largura, a 24 da borda, e 12 de vão), a 12 da barra do sistema
        FaixaDeAviso(avisos, Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(end = 56.dp + Espaco.margem + Espaco.conteudo, bottom = Espaco.conteudo))
        FloatingActionButton(
            onClick = { onEditar(Alarme(id = Alarmes.novoId(), hora = 4, minuto = 0, dias = (1..7).toSet())) },
            modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = Espaco.margem, bottom = Espaco.medio),
            shape = CircleShape,
            containerColor = Cores.tinta,
            contentColor = Color.White,
            elevation = FloatingActionButtonDefaults.elevation(3.dp, 3.dp, 3.dp, 3.dp),
        ) { Icon(painterResource(R.drawable.ic_add), contentDescription = "New alarm") }
    }

    // Os lembretes de remédio que saíram da lista na migração: uma vez só, até o "Got it"
    if (avisosDeRemedio.isNotEmpty()) {
        DialogoDoRemedio(avisosDeRemedio)
    }
}

/** Os lembretes de remédio que saíram da lista na migração: uma vez só, até o "Got it" (sem outra saída: não se fecha tocando fora). */
@Composable
private fun DialogoDoRemedio(avisos: List<AvisoDeRemedio>) {
    Dialogo("Medicine reminders moved", onFechar = {}, topo = 184.dp, confirmar = { BotaoDeTexto("Got it", Ajustes::descartarAvisosDeRemedio) }) {
        Text("Tourbillon no longer sends medicine reminders. Recreate them in Chiron.")
        Spacer(Modifier.height(Espaco.bloco))
        avisos.forEachIndexed { i, aviso ->
            Column(
                Modifier.fillMaxWidth().heightIn(min = 72.dp)
                    .drawBehind { if (i < avisos.lastIndex) drawLine(Cores.linha, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
                    .padding(vertical = Espaco.conteudo),
            ) {
                Row {
                    Text(aviso.rotulo.ifBlank { "Medicine" }, Modifier.weight(1f), color = Cores.tinta)
                    Text(hhmm(aviso.hora, aviso.minuto), color = Cores.tinta)
                }
                // a maquete separa os dias por espaço, sem vírgula
                Text(resumoDias(aviso.dias).replace(",", ""), style = tipo(MaterialTheme.typography.bodyMedium), color = Cores.tinta2)
            }
        }
    }
}

/** A semana: sete colunas de 44 dp com a sigla, a data (hoje: cheio em destaque; escolhido: anel de tinta) e as marcas, que não dependem do dia escolhido. */
@Composable
private fun Regua(semana: List<LocalDate>, hoje: LocalDate, escolhido: LocalDate, comAlarme: Set<LocalDate>, comChiron: Set<LocalDate>, onEscolher: (LocalDate) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 26.dp, end = 26.dp, top = Espaco.pequeno)) {
        semana.forEach { d ->
            val ehHoje = d == hoje
            Column(
                Modifier.weight(1f).selectable(d == escolhido, role = Role.Tab, onClick = { onEscolher(d) }).semantics {
                    contentDescription = d.format(DIA_LONGO) + (if (d in comAlarme) ", alarms" else "") + (if (d in comChiron) ", Chiron reminders" else "")
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(NOME_CURTO_DIA.getValue(d.dayOfWeek.value).uppercase(), style = tipo(MaterialTheme.typography.labelSmall), color = Cores.tinta3)
                Box(
                    Modifier.padding(top = Espaco.minimo).size(36.dp)
                        .drawBehind { if (d == escolhido) drawCircle(Cores.tinta, radius = 21.dp.toPx(), style = Stroke(2.dp.toPx())) }
                        .background(if (ehHoje) Cores.destaque else Color.Transparent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "${d.dayOfMonth}",
                        style = tipo(MaterialTheme.typography.labelMedium),
                        color = if (ehHoje) Cores.sobreDestaque else Cores.tinta,
                        fontWeight = if (ehHoje) FontWeight.Bold else null,
                    )
                }
                // as duas vagas ficam sempre: dia sem uma das marcas não mexe a outra
                Column(Modifier.padding(top = Espaco.pequeno), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Espaco.minimo)) {
                    if (d in comAlarme) Box(Modifier.size(12.dp, 3.dp).background(Cores.tinta2, RoundedCornerShape(2.dp))) else Spacer(Modifier.height(3.dp))
                    if (d in comChiron) Box(Modifier.size(6.dp).background(Cores.chiron, CircleShape)) else Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}

/** A hora e o rótulo na primeira linha, alinhados pela base do texto. */
@Composable
private fun HoraERotulo(hora: String, rotulo: String, corHora: Color, corRotulo: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(Espaco.conteudo)) {
        Text(hora, Modifier.alignByBaseline(), style = tipo(MaterialTheme.typography.headlineMedium), color = corHora)
        Text(rotulo, Modifier.weight(1f, fill = false).alignByBaseline(), style = tipo(MaterialTheme.typography.bodyLarge), color = corRotulo, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A corrente na linha, como na maquete: o Repeat sem a unidade ("Repeat 10"), que a linha de 312 dp não comporta. */
private fun List<Etapa>.resumoDaLinha() =
    joinToString { "${it.atividade.rotulo} ${it.valor}" + if (it.atividade == Atividade.REPEAT) "" else " ${it.atividade.unidade}" }.ifEmpty { "No activities" }

/** A linha de um alarme: hora e rótulo, a corrente em vírgulas e o interruptor; desligado, tudo em tinta3. */
@Composable
private fun LinhaDoAlarme(alarme: Alarme, divisor: Boolean, onLigar: (Boolean) -> Unit, onClick: () -> Unit) {
    val apagado = !alarme.ativo
    Linha(
        onClick = onClick,
        divisor = divisor,
        fim = {
            Switch(
                alarme.ativo, onLigar, Modifier.padding(start = Espaco.conteudo),
                thumbContent = if (alarme.ativo) ({ Icon(painterResource(R.drawable.ic_visto), contentDescription = null, Modifier.size(16.dp)) }) else null,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White, checkedTrackColor = Cores.tinta, checkedBorderColor = Cores.tinta, checkedIconColor = Cores.tinta,
                    uncheckedThumbColor = Cores.contorno, uncheckedTrackColor = Cores.fundo, uncheckedBorderColor = Cores.contorno,
                ),
            )
        },
    ) {
        HoraERotulo(alarme.horario, alarme.rotulo, if (apagado) Cores.tinta3 else Cores.tinta, if (apagado) Cores.tinta3 else Cores.tinta2)
        Text(alarme.corrente.resumoDaLinha(), style = tipo(MaterialTheme.typography.bodyMedium), color = if (apagado) Cores.tinta3 else Cores.tinta2, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

/** A linha de um lembrete do Chiron: a geometria dos alarmes, só leitura, com a palavra "Chiron" na cor dele; tocar abre o Chiron. */
@Composable
private fun LinhaDoChiron(l: LembreteDoChiron, divisor: Boolean) {
    val ctx = LocalContext.current
    Linha(onClick = { LembretesDoChiron.abrir(ctx) }, divisor = divisor) {
        HoraERotulo(l.hora, l.titulo, Cores.tinta, Cores.tinta2)
        Text(if (l.feito) "Chiron, done" else "Chiron", style = tipo(MaterialTheme.typography.labelMedium), color = Cores.chiron)
    }
}
