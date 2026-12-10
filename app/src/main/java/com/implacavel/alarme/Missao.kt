// Telas do alarme, mostradas pela AlarmeActivity: FALAR: dizer "stop" (a música para); depois dela, a SAUDAÇÃO falada
// (Saudacao.kt) e as etapas da corrente: OLHAR (a câmera de olhos abertos até fechar o anel, com o YouTube ao lado,
// PaginaYoutube.kt, e a câmera numa bolinha por cima dele), a VERIFICAÇÃO das frases, a CONVERSA com a IA e a caminhada
// (em Caminhada.kt), e a COMEMORAÇÃO no fim. Logo depois de o celular reiniciar, antes do primeiro desbloqueio, vem antes a
// etapa DESBLOQUEAR. Cada uma desenha só o herói: a casca (topo, rodapé, pop-up do degrau) é da AlarmeActivity. As
// regras ficam em RegrasMissao.kt e RegrasConversa.kt; a escada de bipes e a música de volta, no AlarmeService.
package com.implacavel.alarme

import android.app.Activity
import android.app.KeyguardManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZonedDateTime
import kotlin.math.abs

/** Na etapa de falar a música alterna: alta pra acordar, baixa pra voz se destacar no microfone. */
private const val MUSICA_ALTA_MS = 5_000L
private const val MUSICA_BAIXA_MS = 4_000L
private const val VOLUME_ESCUTA = 0.25f

const val PASSO_DA_CAMERA_MS = 100L

/** De quanto em quanto tempo, olhando, o relógio da câmera do serviço (AlarmeService.tiqueDaCamera) confere os avisos de 10 min (olhou). */
const val AVISO_OLHANDO_MS = 1_000L

/** Sem quadro novo da câmera por esse tempo (câmera travada), a última leitura deixa de valer. Bem mais que o intervalo da análise (CameraOlhos). */
const val QUADRO_VELHO_MS = 1_500L

/** Páginas da etapa da câmera: o YouTube à esquerda (o dedo desliza pra direita) e a câmera, onde começa. */
private const val PAGINA_YOUTUBE = 0
private const val PAGINA_CAMERA = 1

/** As bolhas do Camera: a do YouTube no canto da câmera e a da câmera sobre o YouTube, as duas numa caixa de 112 dp com o anel de 4 dp do progresso na borda (a imagem da do YouTube tem 96, [IMAGEM_DA_BOLHA]). */
private val BOLHA = 112.dp
private val IMAGEM_DA_BOLHA = 96.dp
private val MARGEM_BOLHA = 16.dp

/** Distância da bolinha até o pé da tela: acima da barra de baixo do YouTube. */
private val BOLHA_ACIMA_DO_FUNDO = 72.dp
private val LEGENDA = 160.dp
private val LEGENDA_ACIMA = 34.dp

/** As barras de "Listening": 5 no alarme tocando, 7 nas atividades (altura em dp, largura 3, vão 3). */
private val BARRAS_DO_STOP = listOf(8, 14, 20, 12, 18)
private val BARRAS_DA_ESCUTA = listOf(6, 12, 16, 9, 14, 6, 12)

/**
 * O sinal de que o celular está ouvindo: as [barras] na [cor] e o [texto], na vez da pessoa. A cor segue uma regra: accent só no
 * alarme tocando, a tela sem barra de progresso; nas atividades, que têm a barra do rodapé em accent, ink-3.
 */
@Composable
private fun Escutando(texto: String, cor: Color, barras: List<Int> = BARRAS_DA_ESCUTA, vao: Dp = Espaco.pequeno) {
    Row(horizontalArrangement = Arrangement.spacedBy(vao), verticalAlignment = Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
            barras.forEach { Box(Modifier.width(3.dp).height(it.dp).background(cor, RoundedCornerShape(2.dp))) }
        }
        Text(texto, style = MaterialTheme.typography.labelMedium, color = Cores.tinta3)
    }
}

/**
 * Etapa 0, só logo depois de o celular reiniciar: antes do primeiro desbloqueio o reconhecimento de
 * voz do Google não roda (o serviço dele cai), então a missão espera o desbloqueio. O botão abre o
 * teclado do PIN por cima do alarme, com um tempo sem a tela do alarme voltar; a música continua.
 */
@Composable
fun EtapaDesbloquear(alarme: Alarme, agora: ZonedDateTime) {
    val ctx = LocalContext.current
    val activity = LocalActivity.current
    TelaDoAlarmeTocando(alarme, agora) {
        Text("Unlock the phone\nto do the mission", style = MaterialTheme.typography.bodyLarge, color = Cores.tinta2, textAlign = TextAlign.Center)
        Spacer(Modifier.height(Espaco.conteudo))
        BotaoCheio("Unlock", { AlarmeService.darTempo(ctx); desbloquear(activity) {} }, Modifier.width(160.dp))
    }
}

/**
 * Etapa 1: ouvir "stop" ([TelaDoAlarmeTocando]). Sem reconhecimento de voz disponível, aparece um botão no lugar; ele só
 * cala a música e passa pra etapa da câmera, que continua obrigatória. Se a pessoa já tinha olhado
 * um tanto (e saiu da tela), mostra quanto falta dos [metaMs]: o anel continua de onde parou.
 */
@Composable
fun EtapaFalar(alarme: Alarme, agora: ZonedDateTime, metaMs: Long, onStop: () -> Unit) {
    val ctx = LocalContext.current
    val aoDizerStop by rememberUpdatedState(onStop)
    val olhado by AlarmeService.olhado.collectAsStateWithLifecycle()
    var ouvido by remember { mutableStateOf("") }
    var semVoz by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        try {
            while (true) {
                AlarmeService.volume(ctx, 1f)
                delay(MUSICA_ALTA_MS)
                AlarmeService.volume(ctx, VOLUME_ESCUTA)
                delay(MUSICA_BAIXA_MS)
            }
        } finally {
            // Saiu da etapa ou fechou a tela: a música não pode ficar presa no volume baixo
            AlarmeService.volume(ctx, 1f)
        }
    }
    DisposableEffect(Unit) {
        val ouvinte = Ouvinte(ctx, "STOP", ::disseStop, onOuviu = { ouvido = it }, onAceito = { aoDizerStop() }, onIndisponivel = { semVoz = true })
        ouvinte.comecar()
        onDispose { ouvinte.parar() }
    }

    TelaDoAlarmeTocando(
        alarme, agora,
        abaixo = {
            if (ouvido.isNotBlank()) Text("Heard: \"$ouvido\"", style = MaterialTheme.typography.bodyMedium, color = Cores.tinta3, textAlign = TextAlign.Center, maxLines = 2)
            if (olhado > 0 && metaMs > 0) Text("Ring saved: ${tempoRestante(metaMs - olhado)} left", style = MaterialTheme.typography.bodyMedium, color = Cores.tinta2)
            if (semVoz) {
                Text("Speech recognition unavailable", style = MaterialTheme.typography.bodyLarge, color = Cores.tinta2)
                // Só pra aparelho sem reconhecedor: em contorno, pra não ser o segundo uso do accent
                OutlinedButton(onStop, Modifier.height(48.dp), shape = MaterialTheme.shapes.small, border = BorderStroke(1.dp, Cores.tinta), colors = ButtonDefaults.outlinedButtonColors(contentColor = Cores.tinta)) { Text("Stop the music") }
            }
        },
    ) {
        Text("Say STOP", style = MaterialTheme.typography.headlineLarge, color = Cores.tinta)
        // Sem reconhecedor o aviso e o botão de baixo dizem a verdade: não promete escuta
        if (!semVoz) {
            Spacer(Modifier.height(Espaco.bloco))
            Escutando("Listening", Cores.destaque, BARRAS_DO_STOP)
        }
    }
}

/**
 * A etapa Repeat ([AlarmeService.verificacao]), só o herói: a frase em title-l à esquerda (28 se passar de 3 linhas), com as
 * palavras já ditas ([palavrasDitas]) em `certo` Medium (o resto em Regular) e o cursor de 2 x 36 dp de onde continuar, e, na vez da pessoa, "Listening". Quem
 * escuta, cobra com a escada de bipes e pula a verificação sem reconhecimento de voz é o serviço: a verificação segue com a tela fechada.
 */
@Composable
fun EtapaVerificacao(passo: Verificacao) {
    val agora = relogioACada(250)
    var pequena by remember(passo.frase) { mutableStateOf(false) }
    // 48 dp a mais em cima descem o bloco 24 dp no meio do herói: o centro óptico, não a faixa morta embaixo
    Column(Modifier.padding(top = Espaco.bloco * 2)) {
        if (passo.frase.isEmpty()) {
            Text("Let's verify that you are awake", style = MaterialTheme.typography.headlineLarge, color = Cores.tinta)
        } else {
            val ditas = palavrasDitas(passo.frase, passo.ouvido)
            // Na vez da pessoa, um cursor piscando depois da última palavra certa (antes da primeira, se nenhuma): de onde
            // continuar. Apagado, fica transparente, pra frase não pular
            val depoisDe = if (passo.suaVez && !ditas.all { it.second }) ditas.indexOfLast { it.second } else null
            val piscando = agora / 500 % 2 == 0L
            val frase = buildAnnotatedString {
                if (depoisDe == -1) { appendInlineContent("cursor"); append(" ") }
                ditas.forEachIndexed { i, (palavra, dita) ->
                    if (i > 0) append(" ")
                    if (dita) withStyle(SpanStyle(color = Cores.certo, fontWeight = FontWeight.Medium)) { append(palavra) } else append(palavra)
                    if (i == depoisDe) { append(" "); appendInlineContent("cursor") }
                }
            }
            val cursor = with(LocalDensity.current) {
                Placeholder(2.dp.toSp(), 36.dp.toSp(), PlaceholderVerticalAlign.TextCenter)
            }
            Text(
                frase,
                inlineContent = mapOf("cursor" to InlineTextContent(cursor) { Box(Modifier.fillMaxSize().background(if (piscando) Cores.tinta else Color.Transparent)) }),
                style = (if (pequena) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineLarge).copy(fontWeight = FontWeight.Normal),
                color = Cores.tinta2,
                onTextLayout = { if (it.lineCount > 3) pequena = true },
            )
            Spacer(Modifier.height(Espaco.bloco))
            Box(Modifier.height(24.dp)) { if (passo.suaVez) Escutando("Listening", Cores.tinta3) }
        }
    }
}

/**
 * Entre o STOP e a primeira etapa, enquanto a voz do celular dá bom dia ([AlarmeService.saudando]): a etapa começa uns
 * segundos depois que ela termina. [hora] escolhe entre bom dia, boa tarde e boa noite; [proxima] é a atividade que vem
 * (null = entre duas etapas).
 */
@Composable
fun EtapaSaudacao(hora: Int, proxima: Atividade?) {
    Column {
        Text("${saudacao(hora)}!", style = MaterialTheme.typography.headlineLarge, color = Cores.tinta)
        Text("It's time for the activity check", style = MaterialTheme.typography.bodyLarge, color = Cores.tinta2)
        val aviso = when (proxima) {
            Atividade.CAMERA -> "The camera starts soon"
            Atividade.REPEAT -> "The phrases start soon"
            Atividade.TALK, Atividade.WALK -> "Preparing the morning…"
            else -> ""
        }
        Spacer(Modifier.height(Espaco.conteudo))
        Text(aviso, style = MaterialTheme.typography.bodyMedium, color = Cores.tinta3)
    }
}

/**
 * Conversa da manhã com a IA ([AlarmeService.conversa]), só o herói: "You" com o que a pessoa disse nesta vez, a fala da IA
 * (title-l, 28 se passar de 4 linhas) e embaixo o que o celular espera ("Listening", "Thinking…"). Quem ouve é o serviço
 * ([Escuta]): a vez de cada um, o relógio da conversa e a escada de bipes são de lá. Na pergunta "quer continuar?", a
 * contagem pro silêncio valer como não (a partir de [AlarmeService.ultimaFala]) aparece como "Waiting for your answer" (sem os segundos, como na maquete).
 */
@Composable
fun EtapaConversa(conversa: Conversa) {
    val ultimaFala by AlarmeService.ultimaFala.collectAsStateWithLifecycle()
    val agora = relogioACada(250)
    val calado = agora - ultimaFala
    var pequena by remember(conversa.falaDaIa) { mutableStateOf(false) }
    // "You" e até duas linhas do que foi dito
    val ouvido = conversa.ouvido.split(" ").takeLast(12).joinToString(" ")
    Column {
        Text(if (ouvido.isBlank()) "" else "You", style = MaterialTheme.typography.bodyLarge, color = Cores.tinta2)
        Spacer(Modifier.height(Espaco.minimo))
        Text(ouvido, style = MaterialTheme.typography.bodyLarge, color = Cores.tinta2, maxLines = 2)
        Spacer(Modifier.height(Espaco.bloco))
        Text(
            conversa.falaDaIa.ifEmpty { "…" },
            style = if (pequena) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineLarge,
            color = Cores.tinta,
            onTextLayout = { if (it.lineCount > 4) pequena = true },
        )
        Spacer(Modifier.height(Espaco.bloco))
        Box(Modifier.height(24.dp)) {
            when {
                conversa.suaVez && conversa.perguntandoSeContinua && calado >= REACAO_CONVERSA_MS -> Escutando("Waiting for your answer", Cores.tinta3, vao = Espaco.conteudo)
                conversa.suaVez -> Escutando("Listening", Cores.tinta3, vao = Espaco.conteudo)
                conversa.pensando -> Text(
                    if (conversa.procurando.isNotEmpty()) "Looking up: ${conversa.procurando}" else "Thinking…",
                    style = MaterialTheme.typography.labelMedium, color = Cores.tinta3,
                )
            }
        }
    }
}

/** Os 14 retângulos do confete (x em dp de uma tela de 360, y em dp do alto, giro em graus, cor): todos acima do check, nenhum círculo. */
private val CONFETE = listOf(
    Triple(30f to 56f, 20f, 0), Triple(84f to 92f, -30f, 1), Triple(128f to 44f, 40f, 2), Triple(176f to 100f, -15f, 0),
    Triple(222f to 52f, 35f, 1), Triple(268f to 90f, -40f, 2), Triple(318f to 48f, 25f, 0), Triple(14f to 112f, -20f, 1),
    Triple(332f to 110f, 60f, 2), Triple(52f to 132f, -50f, 0), Triple(150f to 66f, 10f, 1), Triple(246f to 126f, 45f, 2),
    Triple(300f to 70f, -25f, 1), Triple(104f to 126f, -10f, 2),
)
private val CORES_DO_CONFETE = listOf(Cores.certo, Cores.tinta, Cores.tinta3)

/**
 * A comemoração, enquanto o app festeja (bipe leve, a fala de parabéns e o estouro) antes de fechar: o check e "All done" no
 * terço de cima, a corrente com um visto em cada linha e o "Total time" no meio do que sobra, e "Done" no pé ([onFeito] fecha
 * já). Tudo no eixo central; o confete, só de retângulos, fica acima do check.
 */
@Composable
fun EtapaFim(alarme: Alarme, duracaoMs: Long, onFeito: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            CONFETE.forEach { (lugar, giro, cor) ->
                val canto = Offset(lugar.first / 360f * size.width, lugar.second.dp.toPx())
                rotate(giro, canto + Offset(6.dp.toPx(), 3.dp.toPx())) { drawRect(CORES_DO_CONFETE[cor], canto, Size(12.dp.toPx(), 6.dp.toPx())) }
            }
        }
        // Deitado (o Game força a paisagem) o conteúdo não cabe: a coluna cresce e rola, com o "Done" no fim dela
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).safeDrawingPadding().padding(horizontal = Espaco.margem),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(120.dp))
            Box(Modifier.size(56.dp).border(2.dp, Cores.tinta, CircleShape), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_visto), contentDescription = null, modifier = Modifier.size(32.dp), tint = Cores.tinta)
            }
            Spacer(Modifier.height(Espaco.conteudo))
            Text("All done", style = MaterialTheme.typography.headlineLarge.entrelinhaCentrada(), color = Cores.tinta)
            Text(alarme.nome, style = MaterialTheme.typography.bodyLarge.entrelinhaCentrada(), color = Cores.tinta2)
            // A sobra se divide 1:2: a lista fica perto do título que ela resume, e o "Done" no pé
            Spacer(Modifier.weight(1f))
            // A lista centrada, com a largura da linha mais longa: os vistos e os textos ficam na mesma coluna, sem espaço sobrando à direita
            Column(Modifier.width(IntrinsicSize.Max)) {
                alarme.corrente.forEach {
                    Row(Modifier.height(48.dp), horizontalArrangement = Arrangement.spacedBy(Espaco.conteudo), verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_visto), contentDescription = null, modifier = Modifier.size(24.dp), tint = Cores.tinta)
                        Text("${it.atividade.rotulo} ${it.valor} ${it.atividade.unidade}", style = MaterialTheme.typography.bodyLarge, color = Cores.tinta)
                    }
                }
            }
            Spacer(Modifier.height(Espaco.bloco))
            Text("Total time ${duracaoPorExtenso(duracaoMs)}", style = MaterialTheme.typography.bodyMedium, color = Cores.tinta2)
            // Os 16 dp compensam a tinta: o texto da 1ª linha tem 16 dp de linha acima dele, e o "Done" começa na borda do botão
            Spacer(Modifier.height(Espaco.medio))
            Spacer(Modifier.weight(2f))
            BotaoCheio("Done", onFeito, altura = 56.dp)
            Spacer(Modifier.height(Espaco.conteudo))
        }
    }
}

/**
 * Etapa 2, só a tela: a [camera] do serviço, cheia, com o progresso de olhos abertos ([AlarmeService.olhado], somado lá a
 * cada [PASSO_DA_CAMERA_MS] com a [leituraDaCamera]) até somar [metaMs] na barra do rodapé da casca e no anel da bolha do
 * YouTube. Sem olhar, o anel só para: os bipes são da escada de lá, e o anel nunca desce. Tudo segue com a tela fechada;
 * com ela aberta, a imagem aparece.
 *
 * Tocando na bolha do YouTube ou deslizando pra direita, a página do [youtube]: a câmera vira uma bolinha no canto
 * (CameraMovel) e continua valendo. Lá o deslize de lado fica desligado (o dedo é dos vídeos: um Short puxado pra cima
 * um pouco torto passava de página); volta-se tocando na bolinha ou no voltar. [pagina] é a casca das telas do alarme ([paginaNoTopo]: com o herói colado ao topo, pra Camera)
 * (topo e rodapé), que rola com [rolagem].
 */
@Composable
fun EtapaOlhar(
    metaMs: Long,
    onDefeito: () -> Unit,
    youtube: YoutubeDaMissao,
    pagina: @Composable (conteudo: @Composable () -> Unit) -> Unit,
    paginaNoTopo: @Composable (conteudo: @Composable () -> Unit) -> Unit,
    rolagem: ScrollState,
    camera: CameraDaMissao?,
    leituraDaCamera: LeituraDaCamera,
) {
    val ctx = LocalContext.current
    // Tirar a permissão da câmera não é saída: sem ela, o único caminho é liberar de novo
    var respostas by remember { mutableIntStateOf(0) }
    if (!lidoAoVoltar(respostas) { Poder.CAMERA.liberado(ctx) }) {
        pagina {
            AvisoComBotao("The camera has no permission.\nAllow it to turn off the alarm.", "Allow camera", onClick = pedirPoder(Poder.CAMERA) { respostas++ })
        }
        return
    }
    if (leituraDaCamera.leitura == Leitura.SEM_CAMERA) {
        // A câmera deu defeito (a permissão existe): sem como conferir os olhos, desliga no botão
        pagina { AvisoComBotao("The camera is not working.", "Turn off", onClick = onDefeito) }
        return
    }
    // A câmera, o anel e a escada de bipes são do serviço (seguem com a tela fechada): aqui só se desenha
    val agora = relogioACada(PASSO_DA_CAMERA_MS)
    val olhadoMs by AlarmeService.olhado.collectAsStateWithLifecycle()
    val aviso by AlarmeService.avisoDaEscada.collectAsStateWithLifecycle()
    // Câmera travada vale como sem rosto: imagem velha não enche o anel (o serviço faz a mesma conta)
    val velha = agora - leituraDaCamera.quando > QUADRO_VELHO_MS
    val mensagem = mensagemDaLeitura(if (velha) Leitura.SEM_ROSTO else leituraDaCamera.leitura)

    val paginas = rememberPagerState(initialPage = PAGINA_CAMERA) { 2 }
    val escopo = rememberCoroutineScope()
    var lugarDaCamera by remember { mutableStateOf<Rect?>(null) }
    // O YouTube só carrega quando a pessoa começa a ir pra página dele (e de novo, se a página dele caiu)
    LaunchedEffect(Unit) {
        snapshotFlow { paginas.currentPage + paginas.currentPageOffsetFraction < PAGINA_CAMERA - 0.05f }
            .collect { if (it) youtube.abrir() }
    }
    // No YouTube, voltar volta a página dele; sem mais pra onde, volta pra câmera
    BackHandler(enabled = paginas.currentPage == PAGINA_YOUTUBE) {
        if (!youtube.voltar()) escopo.launch { paginas.animateScrollToPage(PAGINA_CAMERA) }
    }
    Box(Modifier.fillMaxSize()) {
        // Desliga só quando a página do YouTube firma: o deslize que leva até ela continua inteiro
        HorizontalPager(paginas, Modifier.fillMaxSize(), beyondViewportPageCount = 1, userScrollEnabled = paginas.settledPage != PAGINA_YOUTUBE) { p ->
            if (p == PAGINA_YOUTUBE) {
                Box(Modifier.fillMaxSize()) {
                    PaginaYoutube(youtube)
                    aviso?.let { PopupDoDegrau(it, Modifier.safeDrawingPadding().padding(start = Espaco.margem, top = Espaco.pequeno, end = Espaco.margem)) }
                }
            } else {
                paginaNoTopo {
                    Column {
                        Row(horizontalArrangement = Arrangement.spacedBy(Espaco.pequeno), verticalAlignment = Alignment.CenterVertically) {
                            Icon(painterResource(R.drawable.ic_olho), contentDescription = null, modifier = Modifier.size(20.dp), tint = Cores.tinta2)
                            Text(mensagem, style = MaterialTheme.typography.bodyLarge, color = Cores.tinta2)
                        }
                        Spacer(Modifier.height(Espaco.medio))
                        // O lugar da câmera: ela é desenhada por cima (CameraMovel), pra poder virar a bolinha
                        Spacer(Modifier.fillMaxWidth().height(VISOR).onGloballyPositioned { lugarDaCamera = Rect(it.positionInRoot(), it.size.toSize()) })
                    }
                }
            }
        }
        CameraMovel(
            paginas,
            rolagem,
            lugarDaCamera = { lugarDaCamera },
            progresso = olhadoMs.toFloat() / metaMs,
            legenda = "${tempoRestante(metaMs - olhadoMs)} left",
            camera = camera,
            onYoutube = { escopo.launch { paginas.animateScrollToPage(PAGINA_YOUTUBE) } },
        )
    }
}

/**
 * A câmera, desenhada por cima das páginas. Na página da câmera enche o [lugarDaCamera] (raio 12), com a bolha do YouTube
 * no canto dela ([onYoutube] abre a página); indo pro YouTube, segue o dedo e encolhe até a bolinha com o anel do
 * [progresso] no canto de baixo à direita, como a da chamada de vídeo do WhatsApp. É sempre a mesma câmera: trocar de página
 * não para a detecção. Na bolinha, dá pra arrastá-la, e um toque volta pra câmera. A câmera grande cobre o meio da tela,
 * onde o dedo costuma deslizar: arrastar nela pro lado troca de página, e pra cima ou pra baixo rola.
 */
@Composable
private fun CameraMovel(
    paginas: PagerState,
    rolagem: ScrollState,
    lugarDaCamera: () -> Rect?,
    progresso: Float,
    legenda: String,
    camera: CameraDaMissao?,
    onYoutube: () -> Unit,
) {
    val escopo = rememberCoroutineScope()
    val densidade = LocalDensity.current
    val direcao = LocalLayoutDirection.current
    val barras = WindowInsets.safeDrawing
    var tela by remember { mutableStateOf(IntSize.Zero) }
    var origem by remember { mutableStateOf(Offset.Zero) }
    var arrasto by remember { mutableStateOf(Offset.Zero) } // quanto a pessoa moveu a bolinha do canto

    // Tudo aqui é lido só na hora de posicionar e desenhar: deslizar não recompõe a tela a cada quadro
    // 0 = página da câmera, 1 = página do YouTube
    fun naBolha() = (PAGINA_CAMERA - paginas.currentPage - paginas.currentPageOffsetFraction).coerceIn(0f, 1f)
    fun lado() = with(densidade) { BOLHA.toPx() }
    // Dentro da tela, fora das barras do sistema, com lugar pra legenda em cima. Antes de a tela ser
    // medida (tamanho zero), fica no canto de cima
    fun limitar(canto: Offset) = with(densidade) {
        val margem = MARGEM_BOLHA.toPx()
        val minimo = Offset(barras.getLeft(this, direcao) + margem, barras.getTop(this) + margem + LEGENDA_ACIMA.toPx())
        val maximo = Offset(
            tela.width - barras.getRight(this, direcao) - lado() - margem,
            tela.height - barras.getBottom(this) - lado() - margem,
        )
        Offset(canto.x.coerceIn(minimo.x, maxOf(minimo.x, maximo.x)), canto.y.coerceIn(minimo.y, maxOf(minimo.y, maximo.y)))
    }
    fun cantoPadrao() = with(densidade) {
        Offset(
            tela.width - barras.getRight(this, direcao) - MARGEM_BOLHA.toPx() - lado(),
            tela.height - barras.getBottom(this) - BOLHA_ACIMA_DO_FUNDO.toPx() - lado(),
        )
    }
    fun cantoDaBolha() = limitar(cantoPadrao() + arrasto)
    fun assentar() = escopo.launch { paginas.animateScrollToPage(if (naBolha() > 0.25f) PAGINA_YOUTUBE else PAGINA_CAMERA) }

    Box(
        Modifier.fillMaxSize().onGloballyPositioned {
            tela = it.size
            origem = it.positionInRoot()
        },
    ) {
        Box(
            Modifier
                .offset { lerp((lugarDaCamera()?.topLeft ?: origem) - origem, cantoDaBolha(), naBolha()).round() }
                .layout { medido, _ ->
                    // O tamanho vai do retângulo da página à bolinha, sem recompor
                    val lugar = lugarDaCamera()
                    val lado = lado()
                    val largura = lerp(lugar?.width ?: lado, lado, naBolha()).toInt()
                    val altura = lerp(lugar?.height ?: lado, lado, naBolha()).toInt()
                    val peca = medido.measure(Constraints.fixed(largura, altura))
                    layout(largura, altura) { peca.place(0, 0) }
                }
                .graphicsLayer {
                    // Até a página da câmera dizer onde é o lugar dela, a câmera não aparece
                    alpha = if (lugarDaCamera() == null) 0f else 1f
                    // Só a câmera pega o toque: os cantos arredondados são do YouTube
                    shape = RoundedCornerShape(lerp(12.dp.toPx(), lado() / 2, naBolha()))
                    clip = true
                }
                .pointerInput(Unit) {
                    detectTapGestures { if (naBolha() > 0.99f) escopo.launch { paginas.animateScrollToPage(PAGINA_CAMERA) } }
                }
                .pointerInput(Unit) {
                    var moverBolha = false
                    var deLado: Boolean? = null // na câmera grande: o primeiro movimento decide se troca de página ou rola
                    var percorrido = 0f
                    fun soltar() {
                        when {
                            !moverBolha -> assentar()
                            // Na bolinha o movimento conta em dobro: um toque tremido vira arrasto
                            percorrido < viewConfiguration.touchSlop -> escopo.launch { paginas.animateScrollToPage(PAGINA_CAMERA) }
                        }
                    }
                    detectDragGestures(
                        onDragStart = {
                            moverBolha = naBolha() > 0.99f
                            deLado = null
                            percorrido = 0f
                        },
                        onDragEnd = ::soltar,
                        onDragCancel = ::soltar,
                    ) { mudanca, delta ->
                        mudanca.consume()
                        percorrido += delta.getDistance()
                        if (moverBolha) {
                            arrasto = limitar(cantoPadrao() + arrasto + delta) - cantoPadrao()
                        } else {
                            val lado = deLado ?: (abs(delta.x) >= abs(delta.y)).also { deLado = it }
                            if (lado) paginas.dispatchRawDelta(-delta.x) else rolagem.dispatchRawDelta(-delta.y)
                        }
                    }
                },
        ) {
            camera?.let { CameraOlhos(Modifier.fillMaxSize(), it) }
            // O anel só aparece quando a câmera já é bolinha
            AnelProgresso(progresso, Modifier.fillMaxSize().graphicsLayer { alpha = naBolha() * naBolha() * naBolha() })
        }
        // A bolha do YouTube, no canto da câmera: some enquanto a câmera vira a bolinha
        // Diverge da maquete (miniatura, véu de 40 % e pausa): o vídeo só existe depois de a WebView carregar, na outra página, então aqui fica o disco liso com o play
        Box(
            Modifier
                .offset {
                    val lugar = lugarDaCamera() ?: return@offset IntOffset.Zero
                    (lugar.bottomRight - origem - Offset(lado() + 12.dp.toPx(), lado() + 12.dp.toPx())).round()
                }
                .size(BOLHA)
                .graphicsLayer { alpha = (1f - naBolha()) * (if (lugarDaCamera() == null) 0f else 1f) }
                .clip(CircleShape)
                .clickable(onClick = onYoutube),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(IMAGEM_DA_BOLHA).background(Cores.tinta2, CircleShape), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_play), contentDescription = "Open YouTube", modifier = Modifier.size(28.dp), tint = CoresDoGame.texto)
            }
            AnelProgresso(progresso, Modifier.fillMaxSize())
        }
        // Em cima da bolinha, o tempo que falta (só na página do YouTube)
        Box(
            Modifier
                .offset {
                    val canto = cantoDaBolha()
                    IntOffset((canto.x + lado() / 2).toInt() - LEGENDA.roundToPx() / 2, (canto.y - LEGENDA_ACIMA.toPx()).toInt())
                }
                .width(LEGENDA)
                .graphicsLayer { alpha = naBolha() },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                legenda,
                Modifier.background(Cores.tinta, RoundedCornerShape(50)).padding(horizontal = Espaco.conteudo, vertical = Espaco.minimo),
                style = MaterialTheme.typography.labelMedium,
                color = Cores.fundo,
                maxLines = 1,
            )
        }
    }
}

/**
 * O clique que libera [poder] (câmera, localização): desbloqueia o celular, se preciso, e pede no diálogo do sistema.
 * Se o Android não mostrar mais o diálogo (negado de vez), abre as Configurações, com um tempo sem a tela do alarme
 * voltar por cima (a música continua). Quem chama relê a permissão (a câmera também em [onLiberada]): com ela já dada
 * (ex.: nas Configurações em tela dividida), não há diálogo nem volta.
 */
@Composable
fun pedirPoder(poder: Poder, onLiberada: () -> Unit = {}): () -> Unit {
    val ctx = LocalContext.current
    val activity = LocalActivity.current
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (poder.liberado(ctx)) {
            onLiberada()
        } else {
            AlarmeService.darTempo(ctx)
            poder.abrirConfiguracao(ctx)
        }
    }
    return { desbloquear(activity) { pedir.launch(poder.pedido) } }
}

/** Aviso curto com um botão embaixo: os pedidos e as saídas da etapa da câmera. */
@Composable
private fun AvisoComBotao(aviso: String, botao: String, onClick: () -> Unit) {
    // Onde ficaria a câmera: logo abaixo do topo, 48 dp depois do nome
    Column(Modifier.fillMaxSize().padding(top = Espaco.grupo)) {
        Text(aviso, style = MaterialTheme.typography.titleLarge, color = Cores.tinta)
        Spacer(Modifier.height(Espaco.bloco))
        BotaoCheio(botao, onClick)
    }
}

/** Com o celular bloqueado, pede o desbloqueio (PIN, digital) antes de [depois]; a tela do alarme continua por cima. */
fun desbloquear(activity: Activity?, depois: () -> Unit) {
    val bloqueio = activity?.getSystemService(KeyguardManager::class.java)
    if (activity == null || bloqueio?.isKeyguardLocked != true) return depois()
    bloqueio.requestDismissKeyguard(
        activity,
        object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() = depois()
        },
    )
}

/** Trilha do anel inteiro (4 dp) + arco em destaque com o progresso, começando no topo: o mesmo valor da barra do rodapé. */
@Composable
private fun AnelProgresso(progresso: Float, modifier: Modifier) {
    Canvas(modifier) {
        val espessura = 4.dp.toPx()
        val canto = Offset(espessura / 2, espessura / 2)
        val area = Size(size.width - espessura, size.height - espessura)
        drawArc(Cores.linha, 0f, 360f, useCenter = false, topLeft = canto, size = area, style = Stroke(espessura))
        drawArc(
            Cores.destaque, -90f, 360f * progresso.coerceIn(0f, 1f), useCenter = false, topLeft = canto, size = area,
            style = Stroke(espessura, cap = StrokeCap.Round),
        )
    }
}

/** O que a leitura da câmera diz, em uma frase: o estado é a palavra, nunca só cor. */
private fun mensagemDaLeitura(leitura: Leitura): String = when (leitura) {
    Leitura.OLHANDO -> "Eyes open. Keep looking at the camera."
    Leitura.OLHOS_FECHADOS -> "Open those eyes!"
    Leitura.SEM_ROSTO, Leitura.SEM_CAMERA -> "Where are you? Bring your face closer"
}
