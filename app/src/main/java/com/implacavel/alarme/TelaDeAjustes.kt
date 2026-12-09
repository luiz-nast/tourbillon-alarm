// A tela de ajustes: as permissões do alarme, os volumes e as portas pras outras telas (sons, teste da corrente, IA).
package com.implacavel.alarme

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt

/** Os ajustes. [onSons], [onTeste] e [onIa] abrem as telas de sons, do teste da corrente e da IA. */
@Composable
fun TelaDeAjustes(onSons: () -> Unit, onTeste: () -> Unit, onIa: () -> Unit, onVoltar: () -> Unit) {
    val ctx = LocalContext.current
    val sons by Sons.lista.collectAsStateWithLifecycle()
    val somPadrao by Sons.padrao.collectAsStateWithLifecycle()
    val volumeDaVoz by Ajustes.volumeDaVoz.collectAsStateWithLifecycle()
    val tempos by Ajustes.tempos.collectAsStateWithLifecycle()
    val sobreMim by Ajustes.sobreMim.collectAsStateWithLifecycle()
    val memoriaDaIa by Ajustes.memoriaDaIa.collectAsStateWithLifecycle()
    val memoriaEm by Ajustes.memoriaEm.collectAsStateWithLifecycle()

    // Permissões do alarme: relidas toda vez que a tela volta (do diálogo do sistema ou das Configurações)
    val poderes = lidoAoVoltar { Poder.entries.associateWith { it.liberado(ctx) } }
    // Permissões com diálogo do sistema (notificação, microfone, câmera, localização). Se o usuário já
    // negou, o sistema não pergunta de novo; aí, se o pedido veio de um botão "Liberar", abre as Configurações.
    var pedidoDoBotao by remember { mutableStateOf<Poder?>(null) }
    val pedirPermissao = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
        pedidoDoBotao?.let { if (it.permissaoFaltando(ctx) != null) it.abrirConfiguracao(ctx) }
        pedidoDoBotao = null
    }
    val liberar: (Poder) -> Unit = { poder ->
        if (poder.permissaoFaltando(ctx) != null) {
            pedidoDoBotao = poder
            pedirPermissao.launch(poder.pedido)
        } else {
            poder.abrirConfiguracao(ctx)
        }
    }

    val rolagem = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        BarraDoApp("Settings", rolavel = rolagem, onVoltar = onVoltar)
        Column(
            Modifier.verticalScroll(rolagem).navigationBarsPadding().padding(start = Espaco.margem, end = Espaco.margem, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CartaoPoderes(poderes, liberar)
            val quantos = when (sons.size) {
                0 -> "no sounds in the app yet"
                1 -> "1 sound in the app"
                else -> "${sons.size} sounds in the app"
            }
            CartaoQueAbre("Sounds", "Default: ${rotuloDoPadrao(somPadrao, sons)} · $quantos", onSons)
            CartaoQueAbre("Test", "Ring in 10 s with the activities you pick, to check the alarm", onTeste)
            SecaoAjustes(volumeDaVoz, Ajustes::escolherVolumeDaVoz, tempos, Ajustes::escolherTempos)
            CartaoQueAbre("AI companion", resumoDaIa(sobreMim, memoriaDaIa, memoriaEm), onIa)
        }
    }
}

/** Um bloco dos ajustes que abre uma tela: o [titulo] e o [resumo]. */
@Composable
private fun CartaoQueAbre(titulo: String, resumo: String, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(titulo, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(resumo, style = MaterialTheme.typography.bodyMedium)
            }
            Text("›", fontSize = 22.sp)
        }
    }
}

/**
 * Um bloco da tela principal que abre e fecha num toque: fechado, só o [titulo] e o [resumo] (em vermelho com
 * [alerta]); aberto, o [conteudo]. Começa aberto com [alerta], e abre sozinho quando o alerta aparece.
 */
@Composable
private fun SecaoRecolhivel(titulo: String, resumo: String, alerta: Boolean, conteudo: @Composable ColumnScope.() -> Unit) {
    var aberta by rememberSaveable { mutableStateOf(alerta) }
    LaunchedEffect(alerta) { if (alerta) aberta = true }
    val cores = if (alerta) {
        CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        )
    } else {
        CardDefaults.cardColors()
    }
    Card(colors = cores, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable { aberta = !aberta }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(titulo, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(resumo, style = MaterialTheme.typography.bodyMedium)
            }
            Text(if (aberta) "▴" else "▾", fontSize = 22.sp)
        }
        AnimatedVisibility(aberta) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), content = conteudo)
        }
    }
}

/**
 * As permissões do alarme ([poderes]: cada uma e se está liberada), recolhidas: fechado, só "✓ Todas
 * liberadas" ou quantas faltam; aberto, todas, cada uma com ✓ ou com o botão "Liberar". Faltando alguma,
 * aparece aberto e em vermelho.
 */
@Composable
private fun CartaoPoderes(poderes: Map<Poder, Boolean>, onLiberar: (Poder) -> Unit) {
    val faltam = poderes.count { !it.value }
    val resumo = when (faltam) {
        0 -> "✓ All allowed: the alarm rings locked, on silent and on Do Not Disturb"
        1 -> "⚠ 1 missing for a relentless alarm"
        else -> "⚠ $faltam missing for a relentless alarm"
    }
    SecaoRecolhivel("Permissions", resumo, alerta = faltam > 0) {
        poderes.forEach { (poder, liberado) ->
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(poder.titulo, fontWeight = FontWeight.SemiBold)
                    Text(poder.explicacao, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.width(8.dp))
                if (liberado) {
                    Text("✓", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.tertiary)
                } else {
                    Button(onClick = { onLiberar(poder) }) { Text("Allow") }
                }
            }
        }
        if (Build.MANUFACTURER.equals("samsung", ignoreCase = true)) {
            Text(
                "Samsung: in Settings › Battery › Background usage limits, check that the app " +
                    "is not in \"Sleeping apps\" or \"Deep sleeping apps\".",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

/**
 * Os ajustes, recolhidos: o volume da voz do app (o bom dia, as frases e a IA), de 10% a 100% do volume de alarme, de
 * 5 em 5 ([volumeDaVoz]; de começo, [VOLUME_DA_VOZ]; vale da próxima fala em diante, até no alarme tocando); e o volume da
 * música dos despertadores ([Tempos]): o começo e o fim da subida (um controle de duas pontas). Vale do próximo alarme em diante.
 */
@Composable
private fun SecaoAjustes(volumeDaVoz: Float, onVolumeDaVoz: (Float) -> Unit, tempos: Tempos, onTempos: (Tempos) -> Unit) {
    var arrastando by remember(volumeDaVoz) { mutableFloatStateOf(volumeDaVoz) }
    var faixa by remember(tempos.volumeInicio, tempos.volumeFim) { mutableStateOf(tempos.volumeInicio..tempos.volumeFim) }
    val resumo = "Voice ${porcento(volumeDaVoz)}% · music ${porcento(tempos.volumeInicio)}–${porcento(tempos.volumeFim)}%"
    SecaoRecolhivel("Settings", resumo, alerta = false) {
        TituloDoAjuste("Voice volume: ${porcento(arrastando)}%")
        Slider(
            value = arrastando,
            onValueChange = { arrastando = it },
            onValueChangeFinished = { onVolumeDaVoz(arrastando) },
            valueRange = VOLUME_DA_VOZ_MIN..1f,
            steps = ((1f - VOLUME_DA_VOZ_MIN) / PASSO_DO_VOLUME).roundToInt() - 1,
        )
        Text("The good morning, the phrases and the AI. The beeps and the notices do not change.", style = MaterialTheme.typography.bodySmall)

        TituloDoAjuste("Music volume: ${porcento(faixa.start)}% rising to ${porcento(faixa.endInclusive)}%")
        RangeSlider(
            value = faixa,
            onValueChange = { faixa = it },
            onValueChangeFinished = { onTempos(tempos.copy(volumeInicio = passoDoVolume(faixa.start), volumeFim = passoDoVolume(faixa.endInclusive))) },
            valueRange = VOLUME_DA_MUSICA,
            steps = ((VOLUME_DA_MUSICA.endInclusive - VOLUME_DA_MUSICA.start) / PASSO_DO_VOLUME).roundToInt() - 1,
        )
        Text(
            "The alarm music starts at the first value and rises to the second in 30 s (the phone's alarm volume), from the next alarm on. Tests always use the default 10% → 40%.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** O volume no passo de 5% mais perto (o controle anda contínuo). */
private fun passoDoVolume(valor: Float): Float = (valor / PASSO_DO_VOLUME).roundToInt() * PASSO_DO_VOLUME

@Composable
internal fun TituloDoAjuste(texto: String) {
    Text(texto, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
}
