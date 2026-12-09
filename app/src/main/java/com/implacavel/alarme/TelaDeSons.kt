// A tela de sons: a biblioteca ([Sons]) com o escolhido marcado, o play de cada um e "Add a sound from the phone", que copia um
// arquivo do celular pra dentro do app. Serve às duas portas: o som de um alarme (vem do editor) e o som padrão (vem dos ajustes).
package com.implacavel.alarme

import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** O nome do som sem a extensão; com ela só se outro som da biblioteca ficaria igual (Rain.mp3 e Rain.wav). */
internal fun nomeDoSom(nome: String, todos: List<String>): String =
    nome.substringBeforeLast('.').takeIf { sem -> todos.count { it.substringBeforeLast('.') == sem } == 1 } ?: nome

/**
 * Os sons, com [escolhido] marcado (null = o padrão); [onEscolher] recebe a escolha. [paraUmAlarme]: o som de um alarme, onde a
 * primeira opção é "o padrão" e não dá pra remover som; senão é o padrão do app, onde a primeira é o toque do celular e cada
 * som tem "Remove".
 */
@Composable
fun TelaDeSons(escolhido: String?, onEscolher: (String?) -> Unit, paraUmAlarme: Boolean, onVoltar: () -> Unit) = ComLinhaInteira { CorpoDosSons(escolhido, onEscolher, paraUmAlarme, onVoltar) }

@Composable
private fun CorpoDosSons(escolhido: String?, onEscolher: (String?) -> Unit, paraUmAlarme: Boolean, onVoltar: () -> Unit) {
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
    // O play: um som por vez; [tocando] é a chave da linha ("" é a primeira) e o toque nela de novo para
    val player = remember { MediaPlayer() }
    var tocando by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) { onDispose { player.release() } }
    fun tocar(chave: String, uri: Uri) {
        player.reset()
        if (tocando == chave) {
            tocando = null
            return
        }
        runCatching {
            player.setDataSource(ctx, uri)
            player.setOnCompletionListener { tocando = null }
            player.setOnPreparedListener { it.start() }
            player.prepareAsync()
        }.onSuccess { tocando = chave }.onFailure {
            tocando = null
            Toast.makeText(ctx, "Could not play that sound.", Toast.LENGTH_LONG).show()
        }
    }
    // O editor, que fica por baixo desta tela, também escuta o voltar do sistema (pra perguntar do "Discard changes?"): aqui o voltar é só este
    BackHandler(onBack = onVoltar)
    val rolagem = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        BarraDoApp(if (paraUmAlarme) "Sound" else "Sound library", rolavel = rolagem, onVoltar = onVoltar)
        Column(Modifier.verticalScroll(rolagem).navigationBarsPadding()) {
            // A 1ª linha toca o que vale sem escolha: o padrão do app (num alarme) ou o toque do celular
            val daPrimeira = (if (paraUmAlarme) Sons.achar(padrao.orEmpty()) else null)?.let { Uri.fromFile(it.arquivo) } ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            LinhaDoSom(
                if (paraUmAlarme) "Default" else "Phone alarm ringtone", escolhido == null, tocando == "", { onEscolher(null) }, onRemover = null,
                onTocar = { tocar("", daPrimeira) },
            )
            sons.forEach { som ->
                LinhaDoSom(
                    nomeDoSom(som.nome, sons.map(Sons.Som::nome)), escolhido == som.nome, tocando == som.nome, { onEscolher(som.nome) },
                    onRemover = if (paraUmAlarme) null else ({ Sons.remover(som.nome) }),
                    onTocar = { tocar(som.nome, Uri.fromFile(som.arquivo)) },
                )
            }
            Linha(onClick = { adicionarSom.launch(arrayOf("audio/*")) }, divisor = false, fim = { Icon(painterResource(R.drawable.ic_add), contentDescription = null, tint = Cores.tinta) }) {
                Text("Add a sound from the phone", style = tipo(MaterialTheme.typography.bodyLarge))
            }
        }
    }
}

@Composable
private fun LinhaDoSom(nome: String, escolhido: Boolean, tocando: Boolean, onEscolher: () -> Unit, onRemover: (() -> Unit)?, onTocar: () -> Unit) {
    Linha(
        onClick = onEscolher,
        fim = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onRemover != null) BotaoDeTexto("Remove", onRemover, cor = Cores.destaque)
                // 48 dp de alvo com o desenho de 24 em x=336
                IconButton(onClick = onTocar, modifier = Modifier.offset(x = Espaco.conteudo)) {
                    Icon(painterResource(if (tocando) R.drawable.ic_pausa else R.drawable.ic_play), contentDescription = if (tocando) "Stop $nome" else "Play $nome")
                }
            }
        },
    ) {
        Text(nome, style = tipo(MaterialTheme.typography.bodyLarge), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (escolhido) Text("Selected", style = tipo(MaterialTheme.typography.labelMedium))
    }
}
