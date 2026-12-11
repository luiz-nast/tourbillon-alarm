package com.implacavel.alarme

import android.os.Build
import android.os.Bundle
import android.os.UserManager
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val TRANSPARENTE = android.graphics.Color.TRANSPARENT

/**
 * Tela do alarme tocando. Aberta pela notificação em tela cheia do [AlarmeService]; aparece por
 * cima da tela de bloqueio, acende a tela e fecha sozinha quando o alarme para.
 * Mostra as etapas de Missao.kt (e a da caminhada, de Caminhada.kt); liberado por defeito ([AlarmeService.liberado]), só o botão DESLIGAR.
 */
class AlarmeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        acordarTela()
        // Ícones escuros nas barras, pro fundo claro; a TelaAlarme troca pra claros no Game, que é escuro
        enableEdgeToEdge(SystemBarStyle.light(TRANSPARENTE, TRANSPARENTE), SystemBarStyle.light(TRANSPARENTE, TRANSPARENTE))
        setContent {
            TemaImplacavel {
                val alarme by AlarmeService.tocando.collectAsStateWithLifecycle()
                BackHandler { /* o botão voltar não desliga o alarme */ }
                LaunchedEffect(alarme) { if (alarme == null) finish() }
                alarme?.let { TelaAlarme(it) }
            }
        }
    }

    // Abaixar ou silenciar pelos botões laterais não cala a música. Depois do STOP (câmera, YouTube) os
    // botões voltam a valer: o volume do vídeo é da pessoa, e as falas e bipes do alarme sobem o próprio volume
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean =
        !AlarmeService.silenciado.value && (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_MUTE) ||
            super.onKeyDown(keyCode, event)

    // Fechar esta tela no meio (Home, arrastar o app, apagar a tela) faz o serviço reabri-la em segundos
    override fun onStart() {
        super.onStart()
        AlarmeService.tela(this, aberta = true)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) AlarmeService.tela(this, aberta = false)
    }

    private fun acordarTela() {
        // Aparecer por cima da tela de bloqueio e acender a tela: do Android 8.1 em diante isso vem do
        // manifesto (showWhenLocked e turnScreenOn); no 8.0, destas flags de janela
        if (Build.VERSION.SDK_INT < 27) {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}

@Composable
private fun TelaAlarme(alarme: Alarme) {
    val ctx = LocalContext.current
    // A etapa vem do serviço (música calada = já disse STOP, falta a câmera). Assim ela sobrevive à
    // tela ser fechada ou recriada, e o serviço, ao religar a música, volta pra etapa de falar.
    val silenciado by AlarmeService.silenciado.collectAsStateWithLifecycle()
    val saudando by AlarmeService.saudando.collectAsStateWithLifecycle()
    val verificacao by AlarmeService.verificacao.collectAsStateWithLifecycle()
    val conversa by AlarmeService.conversa.collectAsStateWithLifecycle()
    val caminhada by AlarmeService.caminhada.collectAsStateWithLifecycle()
    val partida by AlarmeService.partida.collectAsStateWithLifecycle()
    val ondasMudas by AlarmeService.ondasMudas.collectAsStateWithLifecycle()
    val chuvaForte by AlarmeService.chuvaForte.collectAsStateWithLifecycle()
    // A etapa da corrente que roda; a meta da câmera vem dela (a foto do alarme: mexer nos ajustes não encurta nada)
    val etapa by AlarmeService.etapa.collectAsStateWithLifecycle()
    val liberado by AlarmeService.liberado.collectAsStateWithLifecycle()
    val naCamera = etapa?.etapa?.atividade == Atividade.CAMERA
    val metaCamera = etapa?.takeIf { naCamera }?.let { meta(it.etapa, alarme.deTeste) } ?: 0L
    val olhado by AlarmeService.olhado.collectAsStateWithLifecycle()
    val comemorando by AlarmeService.comemorando.collectAsStateWithLifecycle()
    val duracao by AlarmeService.duracaoMs.collectAsStateWithLifecycle()
    val aviso by AlarmeService.avisoDaEscada.collectAsStateWithLifecycle()
    val desbloqueado = celularDesbloqueado()
    val agora = agoraACada(1_000)
    val relogio = relogioACada(1_000)
    // O GPS e o acelerômetro da caminhada são do serviço (ligados no STOP: durante a conversa o GPS já acerta a mira)
    val sentidos by AlarmeService.sentidos.collectAsStateWithLifecycle()
    // A câmera da missão também é do serviço: a tela só liga o visor nela e pinta o que ela viu
    val camera by AlarmeService.camera.collectAsStateWithLifecycle()
    val leituraDaCamera by AlarmeService.leituraDaCamera.collectAsStateWithLifecycle()

    // A tela do alarme fica no brilho máximo do começo ao fim; o Game é a única casca escura, com os ícones das barras claros
    BrilhoMaximo()
    BarrasDoSistema(iconesEscuros = partida == null)
    // Uma rolagem só pras páginas do alarme: a câmera, por cima da página, também rola ela
    val rolagem = rememberScrollState()

    // O YouTube da etapa da câmera vive enquanto esta tela estiver aberta; fora da etapa, pausado
    val youtube = rememberYoutubeDaMissao()
    val etapaOlhar = !liberado && desbloqueado && silenciado && !saudando && !comemorando && naCamera
    LaunchedEffect(etapaOlhar) { if (etapaOlhar) youtube.retomar() else youtube.pausar() }

    // Num alarme de teste, os botões de etapa ("Back", "Cancel test", "Next") no pé das telas depois do bom dia
    val noTeste = if (alarme.deTeste && !liberado && silenciado && !saudando && !comemorando) etapa else null
    val topo = etapa?.let { "Step ${it.indice + 1} of ${alarme.corrente.size}" to it.etapa.atividade.rotulo }
    // O rodapé da casca: o que falta (ou quantas frases) e a barra; a Walk só depois do prazo pra sair, e a conversa de saída (sem meta), nunca
    val rodape = when {
        verificacao != null -> verificacao?.let { Rodape("${it.numero} of ${it.total} phrases", null, it.numero.toFloat() / it.total.coerceAtLeast(1)) }
        conversa != null -> conversa?.takeIf { it.metaMs > 0 }?.let { rodapeDoTempo(it.conversadoMs, it.metaMs) }
        caminhada != null -> caminhada?.takeIf { relogio >= it.prazoAte }?.let { rodapeDoTempo(it.andadoMs, it.metaMs) }
        naCamera -> rodapeDoTempo(olhado, metaCamera)
        else -> null
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(if (partida != null) CoresDoGame.hud else Cores.fundo)) {
        val testes: (@Composable () -> Unit)? = noTeste?.let { e ->
            { BotoesDoTeste(e.indice, Cores.tinta, onIr = { AlarmeService.irPraEtapa(ctx, it) }, onCancelar = { AlarmeService.cancelarTeste(ctx) }) }
        }
        val pagina: Pagina = { heroi -> Casca(maxHeight, rolagem, topo, rodape, aviso, testes, PosicaoDoHeroi.Centro, heroi) }
        // O herói colado ao topo (a Walk depois do prazo: o status fica logo abaixo do nome, a sobra vai pro vão de baixo)
        val paginaNoTopo: Pagina = { heroi -> Casca(maxHeight, rolagem, topo, rodape, aviso, testes, PosicaoDoHeroi.Topo, heroi) }
        // O herói reparte a sobra com os próprios pesos, antes do pop-up e do rodapé (a Camera: o visor toma a sobra)
        val paginaCheia: Pagina = { heroi -> Casca(maxHeight, rolagem, topo, rodape, aviso, testes, PosicaoDoHeroi.Cheio, heroi) }
        // O mesmo, até o pé, sem pop-up nem rodapé (a Walk no prazo: as ondas ficam presas ao pé)
        val paginaAtePe: Pagina = { heroi -> Casca(maxHeight, rolagem, topo, rodape, aviso, testes, PosicaoDoHeroi.AtePe, heroi) }
        when {
            comemorando -> EtapaFim(alarme, duracao, onFeito = { AlarmeService.desligar(ctx) })
            liberado -> TelaDoAlarmeTocando(alarme, agora) { BotaoCheio("Turn off", { AlarmeService.desligar(ctx) }, Modifier.width(160.dp)) }
            // Logo depois de o celular reiniciar, a voz do Google só roda depois do primeiro desbloqueio
            !desbloqueado -> EtapaDesbloquear(alarme, agora)
            !silenciado -> EtapaFalar(alarme, agora, metaCamera, onStop = { AlarmeService.silenciar(ctx) })
            saudando -> pagina { EtapaSaudacao(agora.hour, etapa?.etapa?.atividade) }
            verificacao != null -> verificacao?.let { passo -> pagina { EtapaVerificacao(passo) } }
            conversa != null -> conversa?.let { c -> pagina { EtapaConversa(c) } }
            caminhada != null -> caminhada?.let { c ->
                (if (relogio < c.prazoAte) paginaAtePe else paginaNoTopo) {
                    // Tudo vem do serviço, que soma e bipa com a tela fechada também
                    val s = sentidos
                    if (s == null) {
                        Text("Starting the GPS…", style = MaterialTheme.typography.bodyLarge, color = Cores.tinta2)
                    } else {
                        EtapaCaminhada(
                            sentidos = s,
                            andadoMs = c.andadoMs,
                            conferindoMs = c.conferindoMs,
                            metaMs = c.metaMs,
                            prazoAte = c.prazoAte,
                            ondasMudas = ondasMudas,
                            onOndas = { AlarmeService.ondas(ctx, ligadas = it) },
                            chuvaForte = chuvaForte,
                            onTrocarCamera = { AlarmeService.trocarParaCamera(ctx) },
                        )
                    }
                }
            }
            partida != null -> partida?.let { key(etapa?.indice, it.mapa) { EtapaJogo(it, alarme, noTeste != null) } } // uma view por etapa: duas Game seguidas não dividem as mortes
            naCamera -> EtapaOlhar(
                metaMs = metaCamera,
                onDefeito = { AlarmeService.encerrarSemMissao(ctx) },
                youtube = youtube,
                pagina = pagina,
                paginaCheia = paginaCheia,
                rolagem = rolagem,
                camera = camera,
                leituraDaCamera = leituraDaCamera,
            )
            // Entre uma etapa e outra (um instante): a saudação, sem texto de começo
            else -> pagina { EtapaSaudacao(agora.hour, null) }
        }
        // O jogo não tem casca: o pop-up do degrau (escuro) e, num teste, os botões de etapa ficam no pé dele, entre o direcional e o tiro
        if (partida != null) {
            // As barras estão escondidas: só o recorte da câmera recua o pé (o eixo da coluna é o da tela, o mesmo da mira)
            Column(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Bottom)).widthIn(max = 312.dp).padding(bottom = PE_DO_JOGO), verticalArrangement = Arrangement.spacedBy(Espaco.pequeno)) {
                aviso?.let { PopupDoDegrau(it, escuro = true) }
                noTeste?.let { e ->
                    // a pílula escura do HUD: o texto claro some na areia do Desert
                    Box(Modifier.background(CoresDoGame.hud.copy(alpha = 0.85f), MaterialTheme.shapes.small).padding(horizontal = Espaco.conteudo)) {
                        BotoesDoTeste(e.indice, CoresDoGame.texto, onIr = { AlarmeService.irPraEtapa(ctx, it) }, onCancelar = { AlarmeService.cancelarTeste(ctx) })
                    }
                }
            }
        }
    }
}

/** O que o rodapé da casca mostra: o [principal] ("12:40", "4 of 10 phrases"; o número e a barra são o mesmo dado: a frase de agora sobre o total), a [unidade] ao lado dele ("left of 20 min"; sem ela, o principal vai em title) e a barra em [progresso] (0 a 1); o trecho em [conferindo] (fração da barra, em contorno depois do já feito: o TesteDoGps) fica sem preencher. */
internal class Rodape(val principal: String, val unidade: String?, val progresso: Float, val conferindo: Float = 0f)

/** O rodapé de uma atividade de tempo: o que falta dos [metaMs] depois de [feitoMs] e a barra do que já foi. */
internal fun rodapeDoTempo(feitoMs: Long, metaMs: Long, conferindoMs: Long = 0) =
    metaMs.coerceAtLeast(1).let { Rodape(tempoAndado(metaMs - feitoMs + 999), "left of ${rotuloDaMeta(metaMs)}", feitoMs.toFloat() / it, conferindoMs.toFloat() / it) }

private val DATA_DO_ALARME = DateTimeFormatter.ofPattern("EEEE, d MMM", Locale.US)

/**
 * O alarme tocando: data, hora e rótulo no eixo central, três anéis 48 dp abaixo e, dentro do interno, o [centro]. O [abaixo] vai
 * sob os anéis. Nenhuma saída por toque: o único jeito de calar é o STOP dito (ou o botão, só quando o celular não ouve).
 */
@Composable
fun TelaDoAlarmeTocando(
    alarme: Alarme,
    agora: ZonedDateTime,
    abaixo: (@Composable ColumnScope.() -> Unit)? = null,
    centro: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).safeDrawingPadding().padding(start = Espaco.margem, top = 96.dp, end = Espaco.margem, bottom = Espaco.bloco),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(agora.format(DATA_DO_ALARME), style = MaterialTheme.typography.bodyMedium, color = Cores.tinta3)
        Text(hhmm(agora.toLocalTime()), style = MaterialTheme.typography.displayLarge.copy(letterSpacing = (-2).sp), color = Cores.tinta)
        Text(alarme.nome, style = MaterialTheme.typography.bodyLarge, color = Cores.tinta2)
        Spacer(Modifier.height(Espaco.grupo))
        Box(Modifier.size(312.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                listOf(156, 128, 100).forEach { drawCircle(Cores.anel, it.dp.toPx(), style = Stroke(1.dp.toPx())) }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, content = centro)
        }
        if (abaixo != null) {
            Spacer(Modifier.height(Espaco.bloco))
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Espaco.pequeno), content = abaixo)
        }
    }
}

/** O que a [Casca] recebe do herói: ele emite direto na coluna da casca, então os pesos dele repartem a sobra e, faltando lugar, a coluna rola. */
internal typealias Pagina = @Composable (heroi: @Composable ColumnScope.() -> Unit) -> Unit

/**
 * Onde a [Casca] põe o herói: [Centro] (altura natural, no meio do que sobra), [Topo] (natural, colado ao topo), [Cheio] (os pesos do
 * próprio herói tomam a sobra, antes do pop-up e do rodapé) e [AtePe] (o mesmo, até o pé: sem pop-up nem rodapé).
 */
private enum class PosicaoDoHeroi { Centro, Topo, Cheio, AtePe }

/** A altura abaixo da qual o herói de pesos ([Cheio], [AtePe]) não encolhe mais: o celular deitado ou pequeno rola a coluna em vez de espremer o herói. */
private val PISO_DO_HEROI_CHEIO = 640.dp

/**
 * A casca igual em todas as atividades: o topo ("Step 2 of 3" e o nome), o herói (na [posicao]), a faixa reservada de 56 dp do
 * pop-up do degrau (vazia até o degrau 1), o [rodape] (os dois, só fora do [PosicaoDoHeroi.AtePe]) e, nos testes, os botões de
 * etapa ([testes]). Numa coluna rolável com a altura da tela ([alturaMinima]): se o conteúdo não couber (celular deitado ou pequeno), a coluna cresce e rola.
 */
@Composable
private fun Casca(
    alturaMinima: Dp,
    rolagem: ScrollState,
    topo: Pair<String, String>?,
    rodape: Rodape?,
    aviso: AvisoDaEscada?,
    testes: (@Composable () -> Unit)?,
    posicao: PosicaoDoHeroi,
    heroi: @Composable ColumnScope.() -> Unit,
) {
    val cheio = posicao == PosicaoDoHeroi.Cheio || posicao == PosicaoDoHeroi.AtePe
    val minima = if (cheio) maxOf(alturaMinima, PISO_DO_HEROI_CHEIO) else alturaMinima
    Column(Modifier.fillMaxWidth().verticalScroll(rolagem).heightIn(min = minima).safeDrawingPadding().padding(horizontal = Espaco.margem)) {
        Column(Modifier.padding(vertical = Espaco.pequeno)) {
            topo?.let { (passo, nome) ->
                Text(passo, style = MaterialTheme.typography.bodyMedium.entrelinhaCentrada(), color = Cores.tinta3)
                Text(nome, style = MaterialTheme.typography.titleLarge.entrelinhaCentrada(), color = Cores.tinta)
            }
        }
        if (posicao == PosicaoDoHeroi.Centro) Spacer(Modifier.weight(1f))
        heroi()
        if (posicao == PosicaoDoHeroi.Centro || posicao == PosicaoDoHeroi.Topo) Spacer(Modifier.weight(1f))
        if (posicao == PosicaoDoHeroi.Cheio) Spacer(Modifier.height(Espaco.pequeno)) // a maquete: o visor a ~25 dp do pop-up, e a faixa dele já dá 16
        if (posicao != PosicaoDoHeroi.AtePe) {
            // O pop-up encosta na base da faixa; o ar de cima da linha do rodapé (o número 48/56 tem mais que o title-l) fecha os ~23 dp de tinta até ele
            Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.BottomCenter) { aviso?.let { PopupDoDegrau(it) } }
            Spacer(Modifier.height(if (rodape?.unidade == null) Espaco.medio else Espaco.conteudo))
            rodape?.let { RodapeDaAtividade(it) }
            Spacer(Modifier.height(Espaco.conteudo))
        }
        testes?.invoke()
    }
}

/** A entrelinha inteira, repartida meio por cima, meio por baixo como no CSS das maquetes (a padrão do Compose junta as linhas). */
fun TextStyle.entrelinhaCentrada() = copy(lineHeightStyle = LinhaInteira)

/** O rodapé: o número com a unidade na mesma linha de base, 12 dp e a barra de 4 dp em destaque sobre o trilho. */
@Composable
internal fun RodapeDaAtividade(rodape: Rodape) {
    Column(Modifier.fillMaxWidth()) {
        if (rodape.unidade == null) {
            Text(rodape.principal, style = MaterialTheme.typography.titleLarge, color = Cores.tinta)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(Espaco.pequeno)) {
                Text(rodape.principal, Modifier.alignByBaseline(), style = MaterialTheme.typography.displayMedium, color = Cores.tinta)
                Text(rodape.unidade, Modifier.alignByBaseline(), style = MaterialTheme.typography.bodyLarge, color = Cores.tinta2)
            }
        }
        Spacer(Modifier.height(Espaco.conteudo))
        val forma = RoundedCornerShape(2.dp)
        Box(Modifier.fillMaxWidth().height(4.dp).clip(forma).background(Cores.linha)) {
            if (rodape.conferindo > 0f) Box(Modifier.fillMaxWidth((rodape.progresso + rodape.conferindo).coerceIn(0f, 1f)).fillMaxHeight().background(Cores.contorno))
            Box(Modifier.fillMaxWidth(rodape.progresso.coerceIn(0f, 1f)).fillMaxHeight().background(Cores.destaque))
        }
    }
}

/** As alturas dos 7 segmentos do pop-up: 4 dp de largura, vão de 4, crescentes, alinhados pela base. */
private val SEGMENTOS = listOf(8, 11, 14, 17, 20, 22, 24)

/**
 * O pop-up do degrau da escada de bipes ([AlarmeService.avisoDaEscada]): o mesmo em todas as atividades. O texto à esquerda e, à
 * direita, os 7 segmentos: cheios até o degrau; depois de uma descida do sacudir, o degrau de onde ela veio em contorno de 1,5 dp.
 * [escuro]: a variante sobre o Game (game-hud a 85 %).
 */
@Composable
fun PopupDoDegrau(aviso: AvisoDaEscada, modifier: Modifier = Modifier, escuro: Boolean = false) {
    val texto = if (escuro) CoresDoGame.texto else Cores.tinta
    val apagado = if (escuro) CoresDoGame.contorno else Cores.contorno
    Row(
        modifier
            .fillMaxWidth()
            .height(40.dp)
            .background(if (escuro) CoresDoGame.hud.copy(alpha = 0.85f) else Cores.superficie, MaterialTheme.shapes.small)
            .padding(start = if (escuro) Espaco.conteudo else Espaco.medio, end = Espaco.conteudo), // o escuro alinha com o texto dos botões da pílula
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(aviso.texto, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = texto)
        Row(Modifier.height(24.dp), horizontalArrangement = Arrangement.spacedBy(Espaco.minimo), verticalAlignment = Alignment.Bottom) {
            SEGMENTOS.forEachIndexed { i, altura ->
                val forma = RoundedCornerShape(1.dp)
                val cor = Modifier.width(4.dp).height(altura.dp)
                when {
                    i + 1 == aviso.deOnde -> Box(cor.border(1.5.dp, texto, forma))
                    i < aviso.degrau -> Box(cor.background(texto, forma))
                    else -> Box(cor.background(apagado, forma))
                }
            }
        }
    }
}

/**
 * Os botões de um alarme de teste, no pé da tela: "Back" e "Next" andam pelas etapas da corrente (o "Next" da última acaba o
 * teste, com a comemoração), e "Cancel test" acaba o teste, com uma confirmação (o segundo toque em 4 s). A etapa de [indice]
 * é a do topo da casca; a [cor] é a do texto (clara sobre o Game).
 */
@Composable
private fun BotoesDoTeste(indice: Int, cor: Color, onIr: (Int) -> Unit, onCancelar: () -> Unit) {
    var confirmando by remember { mutableStateOf(false) }
    LaunchedEffect(confirmando) {
        if (confirmando) {
            delay(4_000)
            confirmando = false
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        // O TextButton tem 12 dp de folga lateral: as pontas recuam pra o texto cair na margem de 24
        BotaoDeTexto("Back", { if (indice > 0) onIr(indice - 1) }, Modifier.offset(x = -Espaco.conteudo).semantics { if (indice == 0) disabled() }, cor = if (indice > 0) cor else cor.copy(alpha = 0.4f))
        BotaoDeTexto(if (confirmando) "Tap again to end" else "Cancel test", { if (confirmando) onCancelar() else confirmando = true }, cor = cor)
        BotaoDeTexto("Next", { onIr(indice + 1) }, Modifier.offset(x = Espaco.conteudo), cor = cor)
    }
}

/** Se o celular já foi desbloqueado desde que ligou. Enquanto não foi, confere de novo a cada segundo. */
@Composable
private fun celularDesbloqueado(): Boolean {
    val usuario = LocalContext.current.getSystemService(UserManager::class.java)
    var desbloqueado by remember { mutableStateOf(usuario.isUserUnlocked) }
    LaunchedEffect(desbloqueado) {
        while (!desbloqueado) {
            delay(1_000)
            desbloqueado = usuario.isUserUnlocked
        }
    }
    return desbloqueado
}

/** Ícones das barras do sistema (hora, bateria, navegação) escuros no fundo claro, claros no Game. */
@Composable
private fun BarrasDoSistema(iconesEscuros: Boolean) {
    val janela = LocalActivity.current?.window ?: return
    val vista = LocalView.current
    SideEffect {
        WindowCompat.getInsetsController(janela, vista).run {
            isAppearanceLightStatusBars = iconesEscuros
            isAppearanceLightNavigationBars = iconesEscuros
        }
    }
}

/** Força o brilho máximo da tela; ao sair, devolve o brilho do sistema. */
@Composable
private fun BrilhoMaximo() {
    val janela = LocalActivity.current?.window ?: return
    DisposableEffect(janela) {
        val original = janela.attributes.screenBrightness
        janela.attributes = janela.attributes.apply { screenBrightness = 1f }
        onDispose { janela.attributes = janela.attributes.apply { screenBrightness = original } }
    }
}
