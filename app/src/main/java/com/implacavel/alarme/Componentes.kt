// Os componentes do design (docs/design.md) que mais de uma tela usa: linha, botões, chip, campo, diálogo, barra do app, faixa de aviso e interruptor.
// Tudo em tokens de Tema.kt; a régua da semana e o pop-up do degrau são de uma tela só e ficam com ela.
package com.implacavel.alarme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider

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

/** O botão de texto de 48 dp (Cancel, Got it, Discard): [cor] da palavra. O "Delete alarm" é do editor. */
@Composable
fun BotaoDeTexto(texto: String, onClick: () -> Unit, modifier: Modifier = Modifier, cor: Color = Cores.tinta) {
    TextButton(onClick = onClick, modifier = modifier.height(48.dp), colors = ButtonDefaults.textButtonColors(contentColor = cor)) {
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
            .semantics { if (ligado) selected = true } // o leitor de tela diz qual está escolhido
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
    altura: Dp = 48.dp,
) {
    val forma = MaterialTheme.shapes.small
    BasicTextField(
        value = valor,
        onValueChange = onMudar,
        modifier = modifier,
        textStyle = estilo.copy(color = Cores.tinta),
        cursorBrush = SolidColor(Cores.tinta),
        keyboardOptions = teclado,
        singleLine = umaLinha,
        decorationBox = { campo ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = altura).background(Cores.superficie, forma).border(1.dp, Cores.contorno, forma).padding(horizontal = Espaco.medio, vertical = if (umaLinha) Espaco.pequeno else Espaco.conteudo),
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

/** Abaixo disso (celular deitado) o [topo] do diálogo comeria o espaço dos botões: centra. */
private val ALTURA_PARA_FIXAR_NO_ALTO = 560.dp

/**
 * O diálogo como a maquete o desenha: de 24 a W-24 (sem a largura padrão da plataforma), o scrim de tinta
 * a 32% (o escurecimento da janela é preto) e o texto do botão da direita alinhado à coluna de 24. O [conteudo] rola se não couber,
 * com os botões sempre à vista. [topo] (além da barra do sistema de 24 e da margem de 24: y da maquete menos 48) fixa o diálogo no alto, como na maquete; sem ele, ou em tela baixa, fica centrado.
 */
@Composable
fun Dialogo(titulo: String, onFechar: () -> Unit, confirmar: @Composable () -> Unit, cancelar: (@Composable () -> Unit)? = null, topo: Dp? = null, conteudo: @Composable ColumnScope.() -> Unit) {
    // Dialog, não BasicAlertDialog: este limita o conteúdo a 560 dp e o scrim não cobriria a tela deitada
    Dialog(onFechar, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        (LocalView.current.parent as? DialogWindowProvider)?.window?.setDimAmount(0f)
        BoxWithConstraints(Modifier.fillMaxSize().background(Cores.tinta.copy(alpha = 0.32f)).pointerInput(Unit) { detectTapGestures { onFechar() } }, Alignment.Center) {
            val noAlto = topo != null && maxHeight >= ALTURA_PARA_FIXAR_NO_ALTO
            Surface(
                Modifier.align(if (noAlto) Alignment.TopCenter else Alignment.Center).safeDrawingPadding().padding(top = if (noAlto) topo!! else 0.dp).padding(Espaco.margem).fillMaxWidth().pointerInput(Unit) { detectTapGestures { } }, // o toque dentro não fecha
                shape = MaterialTheme.shapes.small, color = Cores.superficie, contentColor = Cores.tinta,
            ) {
                Column(Modifier.padding(Espaco.bloco)) {
                    Text(titulo, style = tipo(MaterialTheme.typography.titleLarge))
                    Spacer(Modifier.height(Espaco.conteudo))
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                        ProvideTextStyle(MaterialTheme.typography.bodyLarge.copy(color = Cores.tinta2)) { conteudo() }
                    }
                    // o botão de texto tem 12 dp de respiro de cada lado: o offset leva o texto do último à coluna de 24 e a 36 do fundo
                    Row(Modifier.fillMaxWidth().offset(Espaco.conteudo, Espaco.conteudo), horizontalArrangement = Arrangement.End) {
                        cancelar?.invoke()
                        confirmar()
                    }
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

/** A faixa de aviso (snackbar): tinta escura chapada, raio 12, a ação ("Undo") em sobreTintaDestaque a 16 da borda. Mostre com [estado]. */
@Composable
fun FaixaDeAviso(estado: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(estado, modifier.padding(start = Espaco.margem)) { dados ->
        Surface(shape = MaterialTheme.shapes.small, color = Cores.tinta, contentColor = Cores.fundo) {
            Row(Modifier.height(48.dp).padding(start = Espaco.medio, end = Espaco.minimo), verticalAlignment = Alignment.CenterVertically) {
                Text(dados.visuals.message, Modifier.weight(1f), style = tipo(MaterialTheme.typography.bodyMedium))
                dados.visuals.actionLabel?.let {
                    TextButton(dados::performAction, contentPadding = PaddingValues(horizontal = Espaco.conteudo), colors = ButtonDefaults.textButtonColors(contentColor = Cores.sobreTintaDestaque)) {
                        Text(it, style = tipo(MaterialTheme.typography.bodyMedium).copy(fontWeight = FontWeight.Medium))
                    }
                }
            }
        }
    }
}

/** O interruptor do design (com [onMudou] nulo, quem o contém é que reage ao toque, como a linha do "Ring first"): ligado, trilho em tinta e a bolinha branca com o visto; desligado, trilho no fundo com contorno de 2 dp. */
@Composable
fun Interruptor(ligado: Boolean, onMudou: ((Boolean) -> Unit)?, modifier: Modifier = Modifier) = Switch(
    ligado, onMudou, modifier,
    thumbContent = if (ligado) ({ Icon(painterResource(R.drawable.ic_visto), contentDescription = null, Modifier.size(16.dp)) }) else null,
    colors = SwitchDefaults.colors(
        checkedThumbColor = Color.White, checkedTrackColor = Cores.tinta, checkedBorderColor = Cores.tinta, checkedIconColor = Cores.tinta,
        uncheckedThumbColor = Cores.contorno, uncheckedTrackColor = Cores.fundo, uncheckedBorderColor = Cores.contorno,
    ),
)
