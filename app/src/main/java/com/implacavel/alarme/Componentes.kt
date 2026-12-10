// Os componentes do design (docs/design.md) que mais de uma tela usa: linha, botões, chip, campo, diálogo, barra do app e faixa de aviso.
// Tudo em tokens de Tema.kt; a régua da semana e o pop-up do degrau são de uma tela só e ficam com ela.
package com.implacavel.alarme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A linha de 72 dp (cresce com o conteúdo): o [conteudo] à esquerda e o [fim] (interruptor, seta, alça) em x=336. O divisor
 * vai de 24 a 336; a última linha da lista passa `divisor = false`. Só reage a toque se tiver [onClick].
 */
@Composable
fun Linha(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    divisor: Boolean = true,
    fim: (@Composable () -> Unit)? = null,
    conteudo: @Composable ColumnScope.() -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 72.dp)
            .drawBehind {
                if (divisor) drawLine(Cores.linha, Offset(Espaco.margem.toPx(), size.height), Offset(size.width - Espaco.margem.toPx(), size.height), 1.dp.toPx())
            }
            .padding(horizontal = Espaco.margem, vertical = Espaco.pequeno),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center, content = conteudo)
        fim?.invoke()
    }
}

/** O botão cheio (Save, Run test, Done): 48 dp de altura (56 no Done), a largura do que o contém; o único cheio da tela. */
@Composable
fun BotaoCheio(texto: String, onClick: () -> Unit, modifier: Modifier = Modifier, altura: Dp = 48.dp, habilitado: Boolean = true) {
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(altura),
        enabled = habilitado,
        shape = MaterialTheme.shapes.small,
        colors = ButtonDefaults.buttonColors(containerColor = Cores.destaque, contentColor = Cores.sobreDestaque),
    ) { Text(texto) }
}

/** O botão de texto de 48 dp (Cancel, Got it, Discard, "Delete alarm" com a lixeira): [cor] da palavra e do [icone] vetorial, se tiver. */
@Composable
fun BotaoDeTexto(texto: String, onClick: () -> Unit, modifier: Modifier = Modifier, cor: Color = Cores.tinta, icone: Int? = null) {
    TextButton(onClick = onClick, modifier = modifier.height(48.dp), colors = ButtonDefaults.textButtonColors(contentColor = cor)) {
        if (icone != null) {
            Icon(painterResource(icone), contentDescription = null, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(Espaco.pequeno))
        }
        Text(texto)
    }
}

/** O chip de 96 x 48 (Add a step: Camera, Repeat…). [ligado]: borda de 2 dp e o visto (estado também por forma, não só por cor). */
@Composable
fun Chip(texto: String, onClick: () -> Unit, modifier: Modifier = Modifier, ligado: Boolean = false) {
    val forma = MaterialTheme.shapes.extraLarge
    Row(
        modifier
            .defaultMinSize(minWidth = 96.dp)
            .height(48.dp)
            .clip(forma)
            .background(Cores.superficie)
            .border(if (ligado) 2.dp else 1.dp, if (ligado) Cores.tinta else Cores.contorno, forma)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Espaco.medio),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (ligado) {
            Icon(painterResource(R.drawable.ic_visto), contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(Espaco.pequeno))
        }
        Text(texto, color = Cores.tinta)
    }
}

/**
 * O campo: contorno de 1 dp, raio 12, fundo surface. A altura vem de quem usa (a hora, 96; o número, 48); o [sufixo]
 * (a unidade) fica no fim e a [dica] aparece enquanto o campo está vazio.
 */
@Composable
fun Campo(
    valor: String,
    onMudar: (String) -> Unit,
    modifier: Modifier = Modifier,
    estilo: TextStyle = MaterialTheme.typography.bodyLarge,
    teclado: KeyboardOptions = KeyboardOptions.Default,
    umaLinha: Boolean = true,
    sufixo: String? = null,
    dica: String? = null,
) {
    val forma = MaterialTheme.shapes.small
    BasicTextField(
        value = valor,
        onValueChange = onMudar,
        modifier = modifier.heightIn(min = 48.dp),
        textStyle = estilo.copy(color = Cores.tinta),
        cursorBrush = SolidColor(Cores.tinta),
        keyboardOptions = teclado,
        singleLine = umaLinha,
        decorationBox = { campo ->
            Row(
                Modifier.fillMaxSize().background(Cores.superficie, forma).border(1.dp, Cores.contorno, forma).padding(horizontal = Espaco.medio, vertical = if (umaLinha) Espaco.pequeno else Espaco.conteudo),
                verticalAlignment = if (umaLinha) Alignment.CenterVertically else Alignment.Top, // o texto de várias linhas começa no topo, com o recuo do campo
            ) {
                Box(Modifier.weight(1f)) {
                    if (valor.isEmpty() && dica != null) Text(dica, style = estilo, color = Cores.tinta3)
                    campo()
                }
                if (sufixo != null) Text(sufixo, style = estilo, color = Cores.tinta2)
            }
        },
    )
}

/** O diálogo: surface, raio 12, padding 24; o título, o [conteudo] e os botões de texto ([cancelar] e [confirmar], à direita). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Dialogo(titulo: String, onFechar: () -> Unit, confirmar: @Composable () -> Unit, cancelar: (@Composable () -> Unit)? = null, conteudo: @Composable () -> Unit) {
    BasicAlertDialog(onDismissRequest = onFechar) {
        Surface(shape = MaterialTheme.shapes.small, color = Cores.superficie, contentColor = Cores.tinta) {
            Column(Modifier.padding(Espaco.bloco)) {
                Text(titulo, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(Espaco.conteudo))
                ProvideTextStyle(MaterialTheme.typography.bodyLarge.copy(color = Cores.tinta2), conteudo)
                Spacer(Modifier.height(Espaco.bloco))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    cancelar?.invoke()
                    confirmar()
                }
            }
        }
    }
}

/**
 * A barra do app (56 dp): o [titulo] em 22 Medium, a seta de voltar se houver [onVoltar] e as [acoes] à direita. Ganha o divisor de
 * 1 dp quando o [rolavel] (a lista ou a rolagem da tela) já passou por baixo dela. Cuida da barra de status.
 */
@Composable
fun BarraDoApp(
    titulo: String,
    modifier: Modifier = Modifier,
    rolavel: ScrollableState? = null,
    onVoltar: (() -> Unit)? = null,
    acoes: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier
            .fillMaxWidth()
            .background(Cores.fundo)
            .statusBarsPadding()
            .height(56.dp)
            .drawBehind {
                if (rolavel?.canScrollBackward == true) drawLine(Cores.linha, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
            }
            .padding(horizontal = Espaco.conteudo),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onVoltar != null) {
            IconButton(onClick = onVoltar) { Icon(painterResource(R.drawable.ic_voltar), contentDescription = "Back") }
        } else {
            Spacer(Modifier.width(Espaco.conteudo)) // sem a seta, o título começa na margem de 24
        }
        Text(titulo, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        acoes()
    }
}

/** A faixa de aviso (snackbar): tinta escura, raio 12, a ação ("Undo") em sobreTintaDestaque. Mostre com [estado]. */
@Composable
fun FaixaDeAviso(estado: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(estado, modifier.padding(horizontal = Espaco.margem)) { dados ->
        Snackbar(dados, shape = MaterialTheme.shapes.small, containerColor = Cores.tinta, contentColor = Cores.fundo, actionColor = Cores.sobreTintaDestaque)
    }
}
