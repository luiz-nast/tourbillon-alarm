// O editor da corrente de atividades, o mesmo no editor de alarme e nos testes dos ajustes: a lista de etapas (cada uma com o
// valor num campo de 1 a 9999 e a unidade, e os botões de subir, descer e tirar) e os botões pra adicionar uma ([Atividade]
// do editor, na ordem que o dono quiser e repetindo). O Game ainda não entra: o jogo é de outra fatia.
package com.implacavel.alarme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/** As atividades que o editor oferece. */
private val ATIVIDADES_DO_EDITOR = listOf(Atividade.CAMERA, Atividade.REPEAT, Atividade.TALK, Atividade.WALK)

/** A [corrente] com os controles pra mexer nela; [onMudar] recebe a nova. Vazia, só o aviso e os botões de adicionar. */
@Composable
fun EditorDaCorrente(corrente: List<Etapa>, onMudar: (List<Etapa>) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        if (corrente.isEmpty()) {
            Text(
                "No activities: after STOP and the good morning, the alarm is done.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }
        corrente.forEachIndexed { i, etapa ->
            LinhaDaEtapa(
                etapa,
                onValor = { onMudar(corrente.toMutableList().also { l -> l[i] = etapa.copy(valor = it) }) },
                onSubir = if (i > 0) ({ onMudar(corrente.toMutableList().also { l -> l.add(i - 1, l.removeAt(i)) }) }) else null,
                onDescer = if (i < corrente.lastIndex) ({ onMudar(corrente.toMutableList().also { l -> l.add(i + 1, l.removeAt(i)) }) }) else null,
                onTirar = { onMudar(corrente.toMutableList().also { l -> l.removeAt(i) }) },
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ATIVIDADES_DO_EDITOR.forEach { a ->
                OutlinedButton(
                    onClick = { onMudar(corrente + Etapa(a, a.padrao)) },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp),
                ) { Text("+ ${a.rotulo}", maxLines = 1) }
            }
        }
    }
}

@Composable
private fun LinhaDaEtapa(etapa: Etapa, onValor: (Int) -> Unit, onSubir: (() -> Unit)?, onDescer: (() -> Unit)?, onTirar: () -> Unit) {
    // O que está digitado: vazio ou em construção até virar um número da faixa; a corrente só recebe números válidos
    var texto by remember(etapa.valor) { mutableStateOf(etapa.valor.toString()) }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(etapa.atividade.rotulo, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.width(64.dp))
        OutlinedTextField(
            value = texto,
            onValueChange = { novo ->
                texto = novo.filter(Char::isDigit).take(4)
                texto.toIntOrNull()?.let { onValor(it.coerceIn(FAIXA_DA_ETAPA)) }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            suffix = { Text(etapa.atividade.unidade) },
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { onSubir?.invoke() }, enabled = onSubir != null, contentPadding = PaddingValues(0.dp), modifier = Modifier.width(36.dp)) { Text("▲") }
        TextButton(onClick = { onDescer?.invoke() }, enabled = onDescer != null, contentPadding = PaddingValues(0.dp), modifier = Modifier.width(36.dp)) { Text("▼") }
        TextButton(onClick = onTirar, contentPadding = PaddingValues(0.dp), modifier = Modifier.width(36.dp)) { Text("✕") }
    }
}
