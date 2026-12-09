// A tela da IA: o que o dono conta de si, as palavras dele que o reconhecedor erra e o que a IA anotou da última conversa. Sem botão de salvar:
// grava um instante depois da última letra. Os dois primeiros vão na instrução da IA de manhã (as notas, só enquanto valem: [memoriaVale]),
// o que faz a conversa continuar de onde parou, em vez de recomeçar do zero, sem virar uma pilha de dias.
package com.implacavel.alarme

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay

/** A linha que a tela de ajustes mostra da IA: o que ela sabe do dono e se tem notas da última conversa. */
fun resumoDaIa(sobreMim: String, memoria: String, memoriaEm: Long): String {
    val linhas = memoria.lines().count { it.isNotBlank() }
    return when {
        sobreMim.isBlank() && linhas == 0 -> "Tell it about you · no notes from a last talk"
        linhas == 0 -> "Knows what you wrote · no notes from a last talk"
        memoriaVale(memoriaEm, System.currentTimeMillis()) -> "Remembers $linhas ${if (linhas == 1) "thing" else "things"} from your last talk"
        else -> "Notes from the last talk expired"
    }
}

/** A tela da IA. */
@Composable
fun TelaDaIa(onVoltar: () -> Unit) {
    val sobreMim by Ajustes.sobreMim.collectAsStateWithLifecycle()
    val palavras by Ajustes.palavras.collectAsStateWithLifecycle()
    val memoria by Ajustes.memoriaDaIa.collectAsStateWithLifecycle()
    val memoriaEm by Ajustes.memoriaEm.collectAsStateWithLifecycle()
    var texto by remember(sobreMim) { mutableStateOf(sobreMim) }
    var suas by remember(palavras) { mutableStateOf(palavras) }
    // Grava um instante depois da última letra, não a cada tecla
    LaunchedEffect(texto) {
        if (texto != sobreMim) {
            delay(800)
            Ajustes.escreverSobreMim(texto)
        }
    }
    LaunchedEffect(suas) {
        if (suas != palavras) {
            delay(800)
            Ajustes.escreverPalavras(suas)
        }
    }
    // Sair antes dos 800 ms não perde as últimas letras
    val sobreMimAtual by rememberUpdatedState(texto)
    val palavrasAtuais by rememberUpdatedState(suas)
    val gravado by rememberUpdatedState(sobreMim to palavras)
    DisposableEffect(Unit) {
        onDispose {
            if (sobreMimAtual != gravado.first) Ajustes.escreverSobreMim(sobreMimAtual)
            if (palavrasAtuais != gravado.second) Ajustes.escreverPalavras(palavrasAtuais)
        }
    }
    val valem = memoriaVale(memoriaEm, System.currentTimeMillis())
    val rolagem = rememberScrollState()
    Column(Modifier.fillMaxSize().imePadding()) {
        BarraDoApp("AI companion", rolavel = rolagem, onVoltar = onVoltar)
        Column(Modifier.verticalScroll(rolagem).navigationBarsPadding().padding(start = Espaco.margem, end = Espaco.margem, bottom = 24.dp)) {
            TituloDoAjuste("About you")
            Text(
                "Who you are, what you want to learn, what you like talking about. The AI reads this every morning.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            OutlinedTextField(
                value = texto,
                onValueChange = { texto = it.take(SOBRE_MIM_MAX_LETRAS) },
                placeholder = { Text("I'm …, I work with… I want to learn electronics…") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
            Text("${texto.length}/$SOBRE_MIM_MAX_LETRAS", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))

            TituloDoAjuste("Your words")
            Text(
                "Names and words you say that the voice recognition gets wrong, separated by commas. It listens for them, and the AI knows they may come out garbled.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            OutlinedTextField(
                value = suas,
                onValueChange = { suas = it.take(PALAVRAS_MAX_LETRAS) },
                placeholder = { Text("Arduino, breadboard, Opala, Nubank…") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            TituloDoAjuste("What the AI remembers from the last talk")
            Text(
                "Only the last talk counts: at the end of each conversation the AI writes these lines again from scratch, and they expire after a day and a half. Nothing piles up.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            if (memoria.isBlank()) {
                Text("Nothing yet.", style = MaterialTheme.typography.bodyMedium)
            } else {
                val quando = java.time.Instant.ofEpochMilli(memoriaEm).atZone(java.time.ZoneId.systemDefault())
                    .format(java.time.format.DateTimeFormatter.ofPattern("MMM d, HH:mm", java.util.Locale.US))
                Text(
                    if (valem) "Written $quando · used in the next morning talk" else "Written $quando · too old, not used anymore",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (valem) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(memoria, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
                TextButton(onClick = { Ajustes.guardarMemoriaDaIa("") }, modifier = Modifier.padding(top = 4.dp)) { Text("Forget it") }
            }
            Text(
                "Looking things up: when you ask about a fact, the AI may search Wikipedia and the news for a few seconds. The model itself stays on the phone.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}
