// O editor de alarme (hora, dias, som, rótulo e a corrente de atividades) e o teste da corrente, que usa o mesmo editor da corrente.
package com.implacavel.alarme

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.Typography
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * A tela pra criar ou editar um alarme. Não grava nada: devolve o alarme pronto em [onSalvar]. [onSons] abre a escolha do
 * som, com o [atual] marcado, e chama [aoEscolher] com o escolhido. Um alarme [novo] abre como [inicial] vem (a tela principal manda 04:00, todos os dias).
 */
@Composable
fun TelaDoEditor(
    inicial: Alarme,
    novo: Boolean,
    onSalvar: (Alarme) -> Unit,
    onExcluir: () -> Unit,
    onCancelar: () -> Unit,
    onSons: (atual: String?, aoEscolher: (String?) -> Unit) -> Unit,
) = ComLinhaInteira { CorpoDoEditor(inicial, novo, onSalvar, onExcluir, onCancelar, onSons) }

@Composable
private fun CorpoDoEditor(
    inicial: Alarme,
    novo: Boolean,
    onSalvar: (Alarme) -> Unit,
    onExcluir: () -> Unit,
    onCancelar: () -> Unit,
    onSons: (atual: String?, aoEscolher: (String?) -> Unit) -> Unit,
) {
    val base = remember { inicial }
    var hora by remember { mutableIntStateOf(base.hora) }
    var minuto by remember { mutableIntStateOf(base.minuto) }
    var rotulo by remember { mutableStateOf(base.rotulo) }
    var dias by remember { mutableStateOf(base.dias) }
    // A corrente de atividades: o dono monta, em qualquer ordem e repetindo
    var corrente by remember { mutableStateOf(base.corrente) }
    // O som deste alarme, da biblioteca (null = o padrão)
    var som by remember { mutableStateOf(base.som) }
    var mudandoHora by remember { mutableStateOf(false) }
    var excluindo by remember { mutableStateOf(false) }
    var descartando by remember { mutableStateOf(false) }
    val biblioteca by Sons.lista.collectAsStateWithLifecycle()
    val rolagem = rememberScrollState()
    val foco = remember { FocusRequester() }
    val tirarFoco = LocalFocusManager.current
    val mudou = hora != base.hora || minuto != base.minuto || rotulo != base.rotulo || dias != base.dias || som != base.som || corrente != base.corrente
    val sair = { if (mudou) descartando = true else onCancelar() }
    BackHandler(mudou) { sair() }

    Column(Modifier.fillMaxSize().imePadding()) {
        BarraDoApp(if (novo) "New alarm" else "Edit alarm", rolavel = rolagem, onVoltar = sair)
        Column(Modifier.weight(1f).verticalScroll(rolagem).padding(bottom = Espaco.bloco)) {
            CampoDaHora(hhmm(hora, minuto), Modifier.padding(start = Espaco.margem, top = Espaco.conteudo, end = Espaco.margem)) { mudandoHora = true }
            SeletorDias(dias, Modifier.padding(top = Espaco.bloco)) { dias = it }
            Spacer(Modifier.height(FOLGA_DOS_DIAS))
            Linha(onClick = { tirarFoco.clearFocus(); onSons(som) { som = it } }, fim = { Icon(painterResource(R.drawable.ic_seta), contentDescription = null, tint = Cores.tinta3) }) {
                Text("Sound", style = tipo(MaterialTheme.typography.bodySmall), color = Cores.tinta2)
                Text(som?.let { nomeDoSom(it, biblioteca.map(Sons.Som::nome)) } ?: "Default", style = tipo(MaterialTheme.typography.bodyLarge))
            }
            Linha(onClick = { foco.requestFocus() }, divisor = false) {
                Text("Label", style = tipo(MaterialTheme.typography.bodySmall), color = Cores.tinta2)
                BasicTextField(
                    value = rotulo,
                    onValueChange = { rotulo = it.take(40) },
                    modifier = Modifier.fillMaxWidth().focusRequester(foco),
                    textStyle = tipo(MaterialTheme.typography.bodyLarge).copy(color = Cores.tinta),
                    cursorBrush = SolidColor(Cores.tinta),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { tirarFoco.clearFocus() }),
                    decorationBox = { campo ->
                        if (rotulo.isEmpty()) Text("No label", style = tipo(MaterialTheme.typography.bodyLarge), color = Cores.tinta3)
                        campo()
                    },
                )
            }
            EditorDaCorrente(corrente, { corrente = it }, antes = FOLGA_DO_CABECALHO)
            if (!novo) {
                // como o .tbtn da maquete: sem recuo, a lixeira 3 dp à esquerda (ajuste óptico) e 8 dp até o texto
                TextButton(
                    { excluindo = true },
                    Modifier.padding(start = Espaco.margem, top = Espaco.conteudo).offset(x = -FOLGA_DA_LIXEIRA).height(48.dp),
                    contentPadding = PaddingValues(0.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = Cores.tinta2),
                ) {
                    Icon(painterResource(R.drawable.ic_lixeira), contentDescription = null, Modifier.size(24.dp))
                    Spacer(Modifier.width(Espaco.pequeno))
                    Text("Delete alarm")
                }
            }
        }
        RodapeFixo("Save") {
            onSalvar(base.copy(hora = hora, minuto = minuto, rotulo = rotulo.trim(), dias = dias, som = som, corrente = corrente, ativo = true))
        }
    }

    if (mudandoHora) {
        EscolhaDaHora(hora, minuto, onFechar = { mudandoHora = false }) { h, m ->
            hora = h
            minuto = m
            mudandoHora = false
        }
    }
    if (excluindo) {
        Dialogo(
            "Delete this alarm?",
            onFechar = { excluindo = false },
            topo = 202.dp,
            confirmar = { BotaoDeTexto("Delete", onExcluir, cor = Cores.destaque) },
            cancelar = { BotaoDeTexto("Cancel", { excluindo = false }) },
        ) { Text("${base.nome} at ${base.horario} will be removed.") }
    }
    if (descartando) {
        Dialogo(
            "Discard changes?",
            onFechar = { descartando = false },
            confirmar = { BotaoDeTexto("Discard", onCancelar, cor = Cores.destaque) },
            cancelar = { BotaoDeTexto("Cancel", { descartando = false }) },
        ) { Text("Your changes will be lost.") }
    }
}

/** Os dias na ordem da semana do Tourbillon, da segunda ao domingo (DayOfWeek.value). */
private val ORDEM_SEMANA = (1..7).toList()

// Compensam o padding vertical de 8 dp da Linha, que a maquete não tem; não são tokens do ui.md.
private val FOLGA_DOS_DIAS = 3.dp // entre os dias e a linha Sound
private val FOLGA_DO_CABECALHO = 23.dp // acima do "Chain"
private val FOLGA_DA_LIXEIRA = 3.dp // a lixeira de "Delete alarm" sai da margem, pra o desenho dela alinhar com ela

/** O campo da hora: 96 dp, contorno e a hora em 48; o toque abre a [EscolhaDaHora]. */
@Composable
private fun CampoDaHora(hora: String, modifier: Modifier, onClick: () -> Unit) {
    val forma = MaterialTheme.shapes.small
    Column(
        modifier.fillMaxWidth().height(96.dp).clip(forma).background(Cores.superficie).border(1.dp, Cores.contorno, forma)
            .clickable(onClickLabel = "Change the time", onClick = onClick).padding(top = Espaco.pequeno),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(hora, style = tipo(MaterialTheme.typography.displayMedium))
        Text("Tap to change", style = tipo(MaterialTheme.typography.bodySmall), color = Cores.tinta2, modifier = Modifier.padding(top = Espaco.minimo))
    }
}

/** A hora digitada em 24 h, num diálogo; [onEscolher] recebe hora e minuto. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EscolhaDaHora(hora: Int, minuto: Int, onFechar: () -> Unit, onEscolher: (Int, Int) -> Unit) {
    val relogio = rememberTimePickerState(initialHour = hora, initialMinute = minuto, is24Hour = true)
    Dialogo(
        "Time",
        onFechar = onFechar,
        confirmar = { BotaoDeTexto("OK", { onEscolher(relogio.hour, relogio.minute) }) },
        cancelar = { BotaoDeTexto("Cancel", onFechar) },
    ) {
        // Os campos do Material 3 pedem o tipo dele (o display de 96 sp deste app não cabe)
        MaterialTheme(colorScheme = MaterialTheme.colorScheme, typography = Typography(), shapes = MaterialTheme.shapes) { TimeInput(state = relogio, colors = TimePickerDefaults.colors(timeSelectorUnselectedContainerColor = Cores.fundo)) }
    }
}

/** Sete círculos de 40 dp (MON a SUN) em colunas iguais a 26 da borda (44 dp a 360 dp), como a régua da principal, que ligam e desligam cada dia: ligado leva borda de 2 dp, o visto e a sigla em Bold. */
@Composable
private fun SeletorDias(dias: Set<Int>, modifier: Modifier, onMudar: (Set<Int>) -> Unit) {
    Row(modifier.padding(horizontal = 26.dp)) {
        ORDEM_SEMANA.forEach { dia ->
            val marcado = dia in dias
            Column(
                Modifier.weight(1f).toggleable(marcado, role = Role.Checkbox) { onMudar(if (marcado) dias - dia else dias + dia) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (marcado) Cores.superficie else Cores.fundo)
                        .border(if (marcado) 2.dp else 1.dp, if (marcado) Cores.tinta else Cores.contorno, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (marcado) Icon(painterResource(R.drawable.ic_visto), contentDescription = null, tint = Cores.tinta, modifier = Modifier.size(20.dp))
                }
                Text(
                    NOME_CURTO_DIA.getValue(dia).uppercase(),
                    style = tipo(MaterialTheme.typography.labelSmall),
                    fontWeight = if (marcado) FontWeight.Bold else FontWeight.Normal,
                    color = if (marcado) Cores.tinta else Cores.tinta3,
                    modifier = Modifier.padding(top = Espaco.minimo),
                )
            }
        }
    }
}

/** O rodapé fixo: divisor de 1 dp e o único botão cheio da tela. */
@Composable
private fun RodapeFixo(texto: String, onClick: () -> Unit) {
    Column(Modifier.navigationBarsPadding()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Cores.linha))
        BotaoCheio(texto, onClick, Modifier.padding(horizontal = Espaco.margem, vertical = Espaco.conteudo))
    }
}

/** O teste da corrente: monta uma corrente qualquer (o mesmo editor dos alarmes, gravada em [Ajustes]) e toca em 10 s (ou abre na hora, sem o "Ring first" dos Ajustes), com cada etapa bem mais curta. Nada é salvo num alarme. */
@Composable
fun TelaDoTeste(onVoltar: () -> Unit) = ComLinhaInteira { CorpoDoTeste(onVoltar) }

@Composable
private fun CorpoDoTeste(onVoltar: () -> Unit) {
    val ctx = LocalContext.current
    val corrente by Ajustes.correnteDoTeste.collectAsStateWithLifecycle()
    // A IA do celular está pronta: o modelo copiado pro celular e memória livre
    val iaPronta = lidoAoVoltar { ModeloLocal.disponivel(ctx) }
    var testeAoVoltar by rememberSaveable { mutableStateOf(false) }
    val pedirLocalizacao = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (testeAoVoltar) Agendador.agendarTesteDoDono(ctx)
        testeAoVoltar = false
    }
    val rolagem = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        BarraDoApp("Test a chain", rolavel = rolagem, onVoltar = onVoltar)
        Column(Modifier.weight(1f).verticalScroll(rolagem).padding(bottom = Espaco.bloco)) {
            Text(
                "Nothing is saved.",
                style = tipo(MaterialTheme.typography.bodyLarge),
                color = Cores.tinta2,
                modifier = Modifier.padding(start = Espaco.margem, top = Espaco.conteudo, end = Espaco.margem),
            )
            EditorDaCorrente(corrente, Ajustes::escolherCorrenteDoTeste, antes = Espaco.conteudo, teste = true)
            if (!iaPronta) {
                Text(
                    "Without the phone AI, Talk becomes Walk.",
                    style = tipo(MaterialTheme.typography.bodySmall),
                    color = Cores.tinta3,
                    modifier = Modifier.padding(start = Espaco.margem, top = Espaco.bloco, end = Espaco.margem),
                )
            }
        }
        RodapeFixo("Run test") {
            // Sem a localização, a caminhada não conta: pede no diálogo agora (sem abrir as Configurações;
            // a tela da caminhada também tem o botão de liberar)
            val andando = corrente.any { it.atividade == Atividade.WALK || it.atividade == Atividade.TALK }
            val semLocalizacao = andando && Poder.LOCALIZACAO.permissaoFaltando(ctx) != null
            val toca = Ajustes.tocarAntes.value
            // Sem o "Ring first" o teste abre em uns 5 s e taparia o pedido: só é agendado quando o pedido volta
            testeAoVoltar = semLocalizacao && !toca
            if (semLocalizacao) pedirLocalizacao.launch(Poder.LOCALIZACAO.pedido)
            if (!testeAoVoltar) Agendador.agendarTesteDoDono(ctx)
            Toast.makeText(ctx, avisoDoTeste(toca, semLocalizacao), Toast.LENGTH_LONG).show()
        }
    }
}
