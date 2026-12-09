// O design do Tourbillon (docs/design.md): cores, tipo, espaço e o tema; o resto do arquivo são os relógios relogioACada e agoraACada e lidoAoVoltar.
package com.implacavel.alarme

import android.os.SystemClock
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay
import java.time.ZonedDateTime

/** As cores do tema claro. Estado nunca só por cor: sempre também forma ou palavra. */
object Cores {
    val fundo = Color(0xFFFFF8F7)
    val superficie = Color(0xFFFCEAE7) // campo da hora, chip, pop-up do degrau, diálogo
    val tinta = Color(0xFF231918) // herói e texto
    val tinta2 = Color(0xFF5B4A47) // apoio
    val tinta3 = Color(0xFF6F5F5C) // estado e meta
    val destaque = Color(0xFF8F2E1D) // o único por tela; também as ações destrutivas
    val sobreDestaque = Color.White
    val certo = Color(0xFF1B6B3A) // só a palavra certa do Repeat
    val contorno = Color(0xFF857371)
    val linha = Color(0xFFE8D9D6) // divisor e trilho da barra de progresso
    val anel = Color(0xFFE4D3D0) // anéis do alarme tocando e faixa de ondas do Walk
    val sobreTintaDestaque = Color(0xFFFFDAD3) // "Undo" no snackbar escuro
    val chiron = Color(0xFF245A87) // o outro app, dentro do Tourbillon
}

/** A única casca escura: o Game. Sem destaque. */
object CoresDoGame {
    val hud = Color(0xFF17110F)
    val texto = Color(0xFFFFF8F7)
    val apagado = Color(0xFFCDBDB9)
    val trilho = Color(0xFF514B49)
    val contorno = Color(0xFF8C7B77)
}

/** O espaço: 12, 24 e 48 entre blocos; 4, 8 e 16 dentro de um componente; margem de 24 (a coluna vai de x 24 a 336). */
object Espaco {
    val margem = 24.dp
    val conteudo = 12.dp // título para conteúdo
    val bloco = 24.dp // entre blocos e até o rodapé
    val grupo = 48.dp // antes de um grupo novo
    val minimo = 4.dp
    val pequeno = 8.dp
    val medio = 16.dp
}

// Daqui até o fim das cores: o que as telas do alarme e das atividades ainda usam, até o grupo delas trocar pelos tokens acima.
val VermelhoAlarme = Color(0xFF8F2E1D)
val VinhoAlarme = Color(0xFF2A0D08)
val AzulCaminhada = Color(0xFF0D47A1)
val FundoCaminhada = listOf(Color(0xFFF3F9FF), Color(0xFFBBDEFB))
val VerdeCerto = Color(0xFF2E7D32)
val VermelhoAviso = Color(0xFFC62828)

/** A Roboto embutida (variável): um arquivo, os quatro pesos do tipo. */
private val Roboto = FontFamily(
    listOf(300, 400, 500, 700).map { Font(R.font.roboto, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it))) },
)

/** Algarismos tabulares em todo o tipo (só mudam os dígitos: hora e contagem não pulam). */
private fun estilo(tamanho: Int, linha: Int, peso: Int, espaco: Float = 0f) = TextStyle(
    fontFamily = Roboto, fontSize = tamanho.sp, lineHeight = linha.sp, fontWeight = FontWeight(peso), letterSpacing = espaco.sp, fontFeatureSettings = "tnum",
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None), // a linha do ui.md inteira, sem aparar a primeira e a última
)

/**
 * Os nove tamanhos (sp / linha, peso), nos encaixes do Material 3: display 96 (hora do alarme tocando), num 48 (hora no
 * campo, passos), title-l 32, time-row 28 (hora da linha), title 22 (barra do app, diálogo), group 20 (cabeçalho de grupo),
 * body 16 (Medium em botão e chip), body-s 14, day 12 (siglas dos dias, a única caixa-alta).
 */
val Tipo = Typography(
    displayLarge = estilo(96, 104, 300),
    displayMedium = estilo(48, 56, 400),
    displaySmall = estilo(48, 56, 400),
    headlineLarge = estilo(32, 40, 500),
    headlineMedium = estilo(28, 32, 500),
    headlineSmall = estilo(22, 28, 500),
    titleLarge = estilo(22, 28, 500),
    titleMedium = estilo(20, 28, 500),
    titleSmall = estilo(14, 20, 500),
    bodyLarge = estilo(16, 24, 400),
    bodyMedium = estilo(14, 20, 400),
    bodySmall = estilo(14, 20, 400),
    labelLarge = estilo(16, 24, 500),
    labelMedium = estilo(14, 20, 500),
    labelSmall = estilo(12, 16, 500, 0.5f),
)

/** Três raios: 12 (campo, botão cheio, diálogo, pop-up), 28 (chip, pílula) e o círculo (CircleShape). */
val Formas = Shapes(
    extraSmall = RoundedCornerShape(12.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(12.dp), extraLarge = RoundedCornerShape(28.dp),
)

private val Claro = lightColorScheme(
    primary = Cores.destaque,
    onPrimary = Cores.sobreDestaque,
    primaryContainer = Cores.sobreTintaDestaque,
    onPrimaryContainer = Cores.destaque,
    secondary = Cores.tinta2,
    onSecondary = Cores.sobreDestaque,
    secondaryContainer = Cores.superficie,
    onSecondaryContainer = Cores.tinta,
    tertiary = Cores.tinta2,
    onTertiary = Cores.sobreDestaque,
    error = Cores.destaque, // um vermelho só em toda a interface
    onError = Cores.sobreDestaque,
    errorContainer = Cores.superficie,
    onErrorContainer = Cores.destaque,
    background = Cores.fundo,
    onBackground = Cores.tinta,
    surface = Cores.fundo,
    onSurface = Cores.tinta,
    surfaceVariant = Cores.superficie,
    onSurfaceVariant = Cores.tinta2,
    outline = Cores.contorno,
    outlineVariant = Cores.linha,
    surfaceContainerLowest = Cores.fundo,
    surfaceContainerLow = Cores.fundo,
    surfaceContainer = Cores.superficie,
    surfaceContainerHigh = Cores.superficie,
    surfaceContainerHighest = Cores.superficie,
)

/** O tema do app, que nunca segue o modo claro/escuro do sistema (o dono pediu). */
@Composable
fun TemaImplacavel(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Claro, typography = Tipo, shapes = Formas, content = content)
}

/** O relógio do aparelho (SystemClock.elapsedRealtime), que se atualiza sozinho a cada [intervaloMs]. */
@Composable
fun relogioACada(intervaloMs: Long): Long = produceState(SystemClock.elapsedRealtime(), intervaloMs) {
    while (true) {
        delay(intervaloMs)
        value = SystemClock.elapsedRealtime()
    }
}.value

/** Hora atual, que se atualiza sozinha a cada [intervaloMs] (relógio da tela do alarme, textos "toca em 9 h"). */
@Composable
fun agoraACada(intervaloMs: Long): ZonedDateTime = produceState(ZonedDateTime.now(), intervaloMs) {
    while (true) {
        delay(intervaloMs)
        value = ZonedDateTime.now()
    }
}.value

/**
 * O que [ler] devolve, lido de novo toda vez que a tela volta pro primeiro plano (depois do diálogo de
 * permissão do sistema ou de voltar das Configurações) e quando [chave] muda: permissões da tela
 * principal, câmera do alarme.
 */
@Composable
fun <T> lidoAoVoltar(chave: Any? = Unit, ler: () -> T): T {
    val lerAgora by rememberUpdatedState(ler)
    var valor by remember { mutableStateOf(ler()) }
    LifecycleResumeEffect(chave) {
        valor = lerAgora()
        onPauseOrDispose { }
    }
    return valor
}
