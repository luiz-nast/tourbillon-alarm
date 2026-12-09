// O editor da corrente de atividades, o mesmo no editor de alarme e no teste dos ajustes: o cabeçalho "Chain", as etapas (linha
// fechada com a alça de arrastar; aberta, com o campo do valor e Move up / Move down / Remove) e a grade "Add a step".
package com.implacavel.alarme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

// Estes números compensam o padding vertical de 8 dp da Linha (a maquete não tem) e o de 6 dp dos botões de texto; não são tokens do ui.md.
private val FOLGA_DA_LINHA = 12.dp // cabeçalho "Chain" cede isto à 1ª linha; o campo da linha aberta sobe isto, colado ao cabeçalho
private val FOLGA_DO_BOTAO = 6.dp // padding horizontal dos botões da linha aberta: o texto do 1º alinha na margem se o botão recuar isto
private val FOLGA_DO_REMOVE = 11.dp // vão antes do Remove: 12 não cabe nos 312 dp e quebraria o botão
private val FOLGA_DO_ADD = 3.dp // "Add a step" desce isto abaixo da última linha

/**
 * A [corrente] com tudo pra mexer nela; [onMudar] recebe a nova. [antes] é o vão acima do cabeçalho. No [teste] a etapa mostra o
 * que o teste toca de verdade (tempos curtos fixos, [meta]), então o valor não se edita: só Move up, Move down e Remove.
 */
@Composable
fun EditorDaCorrente(corrente: List<Etapa>, onMudar: (List<Etapa>) -> Unit, antes: Dp, teste: Boolean = false) {
    var aberta by remember { mutableStateOf<Int?>(null) }
    var arrastando by remember { mutableStateOf<Int?>(null) }
    var deslocamento by remember { mutableFloatStateOf(0f) }
    val alturas = remember { mutableMapOf<Int, Int>() }
    fun mover(de: Int, para: Int) = onMudar(corrente.toMutableList().also { it.add(para, it.removeAt(de)) })

    // A 1ª linha tem folga própria: o cabeçalho cede parte do espaço dele pra ela, como na maquete
    Text(
        "Chain",
        style = tipo(MaterialTheme.typography.titleMedium),
        modifier = Modifier.padding(start = Espaco.margem, top = antes).layout { medida, restricoes ->
            val texto = medida.measure(restricoes)
            layout(texto.width, texto.height - FOLGA_DA_LINHA.roundToPx()) { texto.place(0, 0) }
        },
    )
    if (corrente.isEmpty()) {
        Text(
            "No activities. Add one below.",
            style = tipo(MaterialTheme.typography.bodyLarge),
            color = Cores.tinta2,
            modifier = Modifier.padding(start = Espaco.margem, top = Espaco.bloco, end = Espaco.margem, bottom = Espaco.medio - FOLGA_DO_ADD),
        )
    }
    corrente.forEachIndexed { i, etapa ->
        val ultima = i == corrente.lastIndex
        val noArraste = arrastando == i
        Column(
            Modifier
                .onSizeChanged { alturas[i] = it.height }
                .zIndex(if (noArraste) 1f else 0f)
                .graphicsLayer { translationY = if (noArraste) deslocamento else 0f }
                .then(if (noArraste) Modifier.background(Cores.fundo) else Modifier),
        ) {
            Linha(
                onClick = { aberta = if (aberta == i) null else i },
                divisor = aberta != i && !ultima,
                fim = {
                    // 48 dp de alvo com o desenho de 24 em x=336
                    Box(
                        Modifier.size(48.dp).offset(x = Espaco.conteudo).pointerInput(i, corrente) {
                            detectDragGestures(
                                onDragStart = { arrastando = i; deslocamento = 0f },
                                onDrag = { mudanca, arraste -> mudanca.consume(); deslocamento += arraste.y },
                                onDragEnd = {
                                    val destino = destinoDoArraste(List(corrente.size) { alturas[it] ?: 0 }, i, deslocamento)
                                    arrastando = null
                                    deslocamento = 0f
                                    if (destino != i) {
                                        mover(i, destino)
                                        aberta = null
                                    }
                                },
                                onDragCancel = { arrastando = null; deslocamento = 0f },
                            )
                        },
                        contentAlignment = Alignment.Center,
                    ) { Icon(painterResource(R.drawable.ic_alca), contentDescription = "Drag to reorder", tint = Cores.tinta3) }
                },
            ) {
                Text(etapa.atividade.rotulo, style = tipo(MaterialTheme.typography.bodyLarge))
                // aberta, o número está no campo: a linha fica só com a unidade, como na maquete
                Text(descricao(etapa, teste).let { if (aberta == i && !teste) it.substringAfter(' ') else it }, style = tipo(MaterialTheme.typography.bodySmall), color = Cores.tinta2)
            }
            if (aberta == i) {
                Linha(divisor = !ultima) {
                    // Campo colado ao cabeçalho (0 acima, 24 abaixo); se não couber na largura (fonte grande), os botões descem pra linha de baixo
                    FlowRow(Modifier.offset(x = if (teste) -FOLGA_DO_BOTAO else 0.dp, y = -FOLGA_DA_LINHA), verticalArrangement = Arrangement.Center, itemVerticalAlignment = Alignment.CenterVertically) {
                        if (!teste) {
                            CampoDoValor(etapa.valor) { onMudar(corrente.toMutableList().also { l -> l[i] = etapa.copy(valor = it) }) }
                            Spacer(Modifier.size(FOLGA_DO_BOTAO))
                        }
                        BotaoDaLinha("Move up", Cores.tinta2, habilitado = i > 0) { mover(i, i - 1); aberta = i - 1 }
                        BotaoDaLinha("Move down", Cores.tinta2, habilitado = !ultima) { mover(i, i + 1); aberta = i + 1 }
                        Spacer(Modifier.size(FOLGA_DO_REMOVE))
                        BotaoDaLinha("Remove", Cores.destaque) {
                            onMudar(corrente.toMutableList().also { l -> l.removeAt(i) })
                            aberta = null
                        }
                    }
                }
            }
        }
    }
    Column(Modifier.padding(start = Espaco.margem, top = FOLGA_DO_ADD, end = Espaco.margem)) {
        Text("Add a step", style = tipo(MaterialTheme.typography.bodySmall), color = Cores.tinta2)
        Spacer(Modifier.height(Espaco.conteudo))
        // Três colunas iguais, como na maquete
        Atividade.entries.chunked(3).forEachIndexed { r, grupo ->
            if (r > 0) Spacer(Modifier.height(Espaco.conteudo))
            // Medium (labelLarge), como o Save: o Chip da fundação herda o corpo Regular
            ProvideTextStyle(MaterialTheme.typography.labelLarge) {
                Row(horizontalArrangement = Arrangement.spacedBy(Espaco.conteudo)) {
                    grupo.forEach { a -> Chip(a.rotulo, onClick = { onMudar(corrente + Etapa(a, a.padrao)) }, modifier = Modifier.weight(1f)) }
                    repeat(3 - grupo.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** O campo do valor da linha aberta: 56 x 48, cabe 1000; a corrente só recebe números da [FAIXA_DA_ETAPA]. */
@Composable
private fun CampoDoValor(valor: Int, onValor: (Int) -> Unit) {
    // O que está digitado: vazio ou em construção até virar um número da faixa
    var texto by remember(valor) { mutableStateOf(valor.toString()) }
    val forma = MaterialTheme.shapes.small
    BasicTextField(
        value = texto,
        onValueChange = { novo ->
            texto = novo.filter(Char::isDigit).take(4)
            texto.toIntOrNull()?.let { onValor(it.coerceIn(FAIXA_DA_ETAPA)) }
        },
        modifier = Modifier.size(56.dp, 48.dp).clip(forma).background(Cores.superficie).border(1.dp, Cores.contorno, forma),
        textStyle = tipo(MaterialTheme.typography.bodyLarge).copy(color = Cores.tinta, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
        cursorBrush = SolidColor(Cores.tinta),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        decorationBox = { campo -> Box(Modifier.size(56.dp, 48.dp), contentAlignment = Alignment.Center) { campo() } },
    )
}

/** Botão de texto de 48 dp da linha aberta, justo ao texto: três cabem ao lado do campo. */
@Composable
private fun BotaoDaLinha(texto: String, cor: Color, habilitado: Boolean = true, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        enabled = habilitado,
        modifier = Modifier.height(48.dp),
        contentPadding = PaddingValues(horizontal = FOLGA_DO_BOTAO),
        colors = ButtonDefaults.textButtonColors(contentColor = cor, disabledContentColor = cor.copy(alpha = 0.38f)),
    ) { Text(texto, maxLines = 1) }
}

/** "20 minutes", "1 phrase": o valor da [etapa] e a unidade; no [teste], o que o teste toca ([meta]). */
internal fun descricao(etapa: Etapa, teste: Boolean): String {
    val a = etapa.atividade
    val (quantos, unidade) = when {
        !teste -> etapa.valor.toLong() to a.unidade
        a == Atividade.REPEAT || a == Atividade.GAME -> meta(etapa, true) to a.unidade
        meta(etapa, true) % 60_000 == 0L -> meta(etapa, true) / 60_000 to "min"
        else -> meta(etapa, true) / 1000 to "sec"
    }
    val nome = when (unidade) {
        "min" -> "minute"
        "sec" -> "second"
        else -> unidade.removeSuffix("s")
    }
    return "$quantos $nome${if (quantos == 1L) "" else "s"}"
}

/** Pra onde vai a etapa [de] arrastada [deslocamento] px, com a altura [alturas] de cada linha: passa de uma vizinha quando cruza a metade dela. */
internal fun destinoDoArraste(alturas: List<Int>, de: Int, deslocamento: Float): Int {
    var destino = de
    var resto = deslocamento
    while (resto > 0 && destino < alturas.lastIndex && resto > alturas[destino + 1] / 2f) resto -= alturas[++destino]
    while (resto < 0 && destino > 0 && -resto > alturas[destino - 1] / 2f) resto += alturas[--destino]
    return destino
}
