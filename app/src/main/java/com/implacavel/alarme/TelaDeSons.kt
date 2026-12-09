// A tela de sons: a biblioteca ([Sons]) com o escolhido marcado, e "Add sound", que copia um arquivo do celular pra dentro do app.
// Serve às duas portas: o som de um alarme (vem do editor) e o som padrão (vem dos ajustes).
package com.implacavel.alarme

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** O som padrão pra mostrar: o nome, o toque do celular (sem padrão) ou o aviso de que o arquivo sumiu (o alarme toca o toque do celular). */
fun rotuloDoPadrao(padrao: String?, sons: List<Sons.Som>): String = when {
    padrao == null -> "phone alarm ringtone"
    sons.none { it.nome == padrao } -> "phone alarm ringtone ($padrao is missing)"
    else -> padrao
}

/**
 * Os sons, com [escolhido] marcado (null = o padrão); [onEscolher] recebe a escolha. [paraUmAlarme]: o som de um alarme, onde a
 * primeira opção é "o padrão" e não dá pra remover som; senão é o padrão do app, onde a primeira é o toque do celular e cada
 * som tem "Remove".
 */
@Composable
fun TelaDeSons(escolhido: String?, onEscolher: (String?) -> Unit, paraUmAlarme: Boolean, onVoltar: () -> Unit) {
    val ctx = LocalContext.current
    val escopo = rememberCoroutineScope()
    val sons by Sons.lista.collectAsStateWithLifecycle()
    val padrao by Sons.padrao.collectAsStateWithLifecycle()
    val adicionarSom = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) escopo.launch {
            val novo = withContext(Dispatchers.IO) { Sons.adicionar(ctx, uri) }
            if (novo == null) Toast.makeText(ctx, "Could not read that file.", Toast.LENGTH_LONG).show()
            else if (paraUmAlarme) onEscolher(novo.nome) // como no editor de antes: o som que ele acabou de pôr já fica marcado
        }
    }
    val rolagem = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        BarraDoApp("Sounds", rolavel = rolagem, onVoltar = onVoltar)
        Column(Modifier.verticalScroll(rolagem).navigationBarsPadding().padding(horizontal = Espaco.margem)) {
            Text(
                "Each alarm picks its sound in the editor; the marked one plays when an alarm has none. Sounds are copied into the app: they keep playing even if the original file is gone.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
            )
            LinhaDoSom(if (paraUmAlarme) "Default: ${rotuloDoPadrao(padrao, sons)}" else "Phone alarm ringtone", escolhido == null, { onEscolher(null) }, onRemover = null)
            sons.forEach { som ->
                LinhaDoSom(som.nome, escolhido == som.nome, { onEscolher(som.nome) }, onRemover = if (paraUmAlarme) null else ({ Sons.remover(som.nome) }))
            }
            OutlinedButton(onClick = { adicionarSom.launch(arrayOf("audio/*")) }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) { Text("Add sound") }
        }
    }
}

@Composable
private fun LinhaDoSom(nome: String, escolhido: Boolean, onEscolher: () -> Unit, onRemover: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onEscolher), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = escolhido, onClick = onEscolher)
        Text(nome, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (onRemover != null) TextButton(onClick = onRemover) { Text("Remove") }
    }
}
