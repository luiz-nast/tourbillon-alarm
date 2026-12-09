// O editor de alarme (hora, dias, som e a corrente de atividades) e o teste da corrente, que usa o mesmo editor da corrente.
package com.implacavel.alarme

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.Typography
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * A tela pra criar ou editar um alarme. Não grava nada: devolve o alarme pronto em [onSalvar]. [onSons] abre a escolha do
 * som, com o [atual] marcado, e chama [aoEscolher] com o escolhido.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaDoEditor(
    inicial: Alarme,
    novo: Boolean,
    onSalvar: (Alarme) -> Unit,
    onExcluir: () -> Unit,
    onCancelar: () -> Unit,
    onSons: (atual: String?, aoEscolher: (String?) -> Unit) -> Unit,
) {
    val relogio = rememberTimePickerState(initialHour = inicial.hora, initialMinute = inicial.minuto, is24Hour = true)
    var rotulo by remember { mutableStateOf(inicial.rotulo) }
    var dias by remember { mutableStateOf(inicial.dias) }
    // A corrente de atividades: nasce vazia; o dono monta, em qualquer ordem e repetindo
    var corrente by remember { mutableStateOf(inicial.corrente) }
    // O som deste alarme, da biblioteca (null = o padrão)
    var som by remember { mutableStateOf(inicial.som) }
    val sons by Sons.lista.collectAsStateWithLifecycle()
    val padrao by Sons.padrao.collectAsStateWithLifecycle()
    val rolagem = rememberScrollState()

    Column(Modifier.fillMaxSize().imePadding()) {
        BarraDoApp(if (novo) "New alarm" else "Edit alarm", rolavel = rolagem, onVoltar = onCancelar)
        Column(Modifier.verticalScroll(rolagem).navigationBarsPadding().padding(bottom = Espaco.bloco)) {
            Column(Modifier.padding(horizontal = Espaco.margem), horizontalAlignment = Alignment.CenterHorizontally) {
                // O relógio do Material 3 pede o tipo dele (o display de 96 sp não cabe); a tela nova troca ele pelo campo da hora
                MaterialTheme(colorScheme = MaterialTheme.colorScheme, typography = Typography(), shapes = MaterialTheme.shapes) { TimePicker(state = relogio) }
                OutlinedTextField(
                    value = rotulo,
                    onValueChange = { rotulo = it.take(40) },
                    label = { Text("Name (e.g. Wake up)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
                Text("REPEAT", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                SeletorDias(dias) { dias = it }
                Text(
                    resumoDias(dias),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
            Linha(onClick = { onSons(som) { som = it } }, fim = { Icon(painterResource(R.drawable.ic_seta), contentDescription = null) }) {
                Text("Sound", style = MaterialTheme.typography.bodyLarge)
                Text(som ?: "Default: ${rotuloDoPadrao(padrao, sons)}", style = MaterialTheme.typography.bodyMedium, color = Cores.tinta2, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(Modifier.padding(horizontal = Espaco.margem)) {
                Text("ACTIVITIES (after STOP, in order)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline, modifier = Modifier.fillMaxWidth())
                EditorDaCorrente(corrente) { corrente = it }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (!novo) BotaoDeTexto("Delete", onExcluir, cor = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = {
                            onSalvar(
                                inicial.copy(
                                    hora = relogio.hour,
                                    minuto = relogio.minute,
                                    rotulo = rotulo.trim(),
                                    dias = dias,
                                    som = som,
                                    corrente = corrente,
                                    ativo = true,
                                ),
                            )
                        },
                    ) { Text("Save") }
                }
            }
        }
    }
}

/** Sete bolinhas (D S T Q Q S S) que ligam e desligam cada dia da semana. */
@Composable
private fun SeletorDias(dias: Set<Int>, onMudar: (Set<Int>) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        ORDEM_DIAS.forEach { dia ->
            val marcado = dia in dias
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (marcado) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { onMudar(if (marcado) dias - dia else dias + dia) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    LETRA_DIA.getValue(dia),
                    fontWeight = FontWeight.Bold,
                    color = if (marcado) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** O teste da corrente: monta uma corrente qualquer (o mesmo editor dos alarmes, gravada em [Ajustes]) e toca em 10 s, com cada etapa bem mais curta. Nada é salvo num alarme. */
@Composable
fun TelaDoTeste(onVoltar: () -> Unit) {
    val ctx = LocalContext.current
    val corrente by Ajustes.correnteDoTeste.collectAsStateWithLifecycle()
    // A IA do celular está pronta: o modelo copiado pro celular e memória livre
    val iaPronta = lidoAoVoltar { ModeloLocal.disponivel(ctx) }
    val pedirLocalizacao = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
    val rolagem = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        BarraDoApp("Test a chain", rolavel = rolagem, onVoltar = onVoltar)
        Column(Modifier.verticalScroll(rolagem).navigationBarsPadding().padding(start = Espaco.margem, end = Espaco.margem, bottom = Espaco.bloco)) {
            EditorDaCorrente(corrente, Ajustes::escolherCorrenteDoTeste)
            Button(
                onClick = {
                    // Sem a localização, a caminhada não conta: pede no diálogo agora (sem abrir as Configurações;
                    // a tela da caminhada também tem o botão de liberar)
                    val andando = corrente.any { it.atividade == Atividade.WALK || it.atividade == Atividade.TALK }
                    val semLocalizacao = andando && Poder.LOCALIZACAO.permissaoFaltando(ctx) != null
                    if (semLocalizacao) pedirLocalizacao.launch(Poder.LOCALIZACAO.pedido)
                    Agendador.agendarTeste(ctx, 10)
                    val aviso = if (semLocalizacao) "Allow location in the prompt: without it, the walk does not count." else "Lock the screen to see the full effect."
                    Toast.makeText(ctx, "Rings in 10 seconds. $aviso", Toast.LENGTH_LONG).show()
                },
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            ) { Text("Run the test") }
            Text(
                "Test times are short: camera 30 s, repeat 2 phrases, talk 3 min, walk 30 s to go out and 3 min of walking. Test beeps are quiet, at the default volume. " +
                    "On the test screen, Back, Cancel test and Next move between the activities.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                if (iaPronta) "Phone AI ready (Gemma 4 E2B, no internet)" else "Phone AI without the model: a talk turns into a walk",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}
