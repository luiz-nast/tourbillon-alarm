// A tela da IA: o que o dono conta de si, as palavras dele que o reconhecedor erra e o que a IA anotou da última conversa, três campos. Sem
// botão de salvar: grava um instante depois da última letra e ao voltar. Os dois primeiros vão na instrução da IA de manhã (as notas,
// só enquanto valem: [memoriaVale]), o que faz a conversa continuar de onde parou, em vez de recomeçar do zero, sem virar uma pilha de dias.
package com.implacavel.alarme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay

/** A tela da IA. */
@Composable
fun TelaDaIa(onVoltar: () -> Unit) {
    val sobreMim by Ajustes.sobreMim.collectAsStateWithLifecycle()
    val palavras by Ajustes.palavras.collectAsStateWithLifecycle()
    val memoria by Ajustes.memoriaDaIa.collectAsStateWithLifecycle()
    val memoriaEm by Ajustes.memoriaEm.collectAsStateWithLifecycle()
    var texto by remember(sobreMim) { mutableStateOf(sobreMim) }
    var suas by remember(palavras) { mutableStateOf(palavras) }
    // Chave memoriaEm: as notas novas da IA (conversa que terminou com a tela aberta) entram no campo e não são regravadas por cima
    var lembrado by remember(memoriaEm) { mutableStateOf(memoria) }
    Grava(texto, sobreMim, Ajustes::escreverSobreMim)
    Grava(suas, palavras, Ajustes::escreverPalavras)
    // Editar não renova a validade: as notas velhas seguem velhas (o 0 fica para o texto vazio)
    Grava(limparAnotacoes(lembrado), memoria) {
        Ajustes.guardarMemoriaDaIa(it, memoriaEm.takeIf { it > 0 } ?: System.currentTimeMillis())
        lembrado = it // o campo mostra o que ficou salvo (cortado no limite de linhas, sem marcas de lista)
    }
    TipoSemCorte {
        Column(Modifier.fillMaxSize().imePadding()) {
            val rolagem = rememberScrollState()
            BarraDoApp("What the AI knows", rolavel = rolagem, onVoltar = onVoltar)
            Column(
                Modifier.verticalScroll(rolagem).navigationBarsPadding().padding(start = Espaco.margem, end = Espaco.margem, top = Espaco.conteudo, bottom = Espaco.bloco),
                verticalArrangement = Arrangement.spacedBy(Espaco.bloco),
            ) {
                CampoDaIa("About you", texto, { texto = it.take(SOBRE_MIM_MAX_LETRAS) }, altura = 98.dp, dica = "I'm …, I work with… I want to learn electronics…")
                CampoDaIa("Your words", suas, { suas = it.take(PALAVRAS_MAX_LETRAS) }, altura = 74.dp, dica = "Arduino, breadboard, Opala, Nubank…")
                CampoDaIa("What the AI remembers", lembrado, { lembrado = it.take(MEMORIA_MAX_LETRAS) }, altura = 98.dp, dica = "Nothing yet.")
                if (memoria.isNotEmpty() && !memoriaVale(memoriaEm, System.currentTimeMillis())) {
                    Text("These notes are too old: the AI does not use them anymore.", style = MaterialTheme.typography.bodyMedium, color = Cores.tinta2)
                }
                Text("Saved when you go back.", style = MaterialTheme.typography.bodyMedium, color = Cores.tinta3)
            }
        }
    }
}

/** Um dos três campos da tela: o [rotulo] 12 dp acima do campo de várias linhas, de [altura] mínima. */
@Composable
private fun CampoDaIa(rotulo: String, valor: String, onMudar: (String) -> Unit, altura: Dp, dica: String) {
    Column(verticalArrangement = Arrangement.spacedBy(Espaco.conteudo)) {
        Text(rotulo, style = MaterialTheme.typography.bodyLarge, color = Cores.tinta2)
        Campo(valor, onMudar, Modifier.fillMaxWidth().heightIn(min = altura), umaLinha = false, dica = dica)
    }
}

/**
 * Grava o [atual] com [gravar] um instante depois da última letra (não a cada tecla), se mudou em relação ao [gravado]; e ao sair
 * da tela, pra não perder as últimas letras dos 800 ms.
 */
@Composable
private fun Grava(atual: String, gravado: String, gravar: (String) -> Unit) {
    LaunchedEffect(atual) {
        if (atual != gravado) {
            delay(800)
            gravar(atual)
        }
    }
    val agora by rememberUpdatedState(atual to gravado)
    val gravarAgora by rememberUpdatedState(gravar)
    DisposableEffect(Unit) {
        onDispose { if (agora.first != agora.second) gravarAgora(agora.first) }
    }
}
