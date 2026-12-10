// Tela da etapa Walk da corrente, mostrada pela AlarmeActivity: o prazo pra sair de casa e a caminhada contada pelo
// GPS e pelos passos (passos e metros, o que falta e a barra). Sem plano B: dentro de casa, sem sinal, com a localização desligada ou sem a permissão dela, o tempo
// não anda e os bipes não param. As regras e os tempos ficam em RegrasCaminhada.kt; a escada de bipes de quem fica parado, no AlarmeService.
package com.implacavel.alarme

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** O GPS manda um fixo por segundo, mesmo parado: o mais rápido que o GPS do celular dá. */
private const val INTERVALO_GPS_MS = 1_000L

/** De quanto em quanto tempo o [ContadorDaCaminhada] confere o relógio (e a tela se redesenha): contagens, fixo velho e o sinal de vida. */
private const val CONFERIR_MS = 250L

/** De quanto em quanto tempo, andando, o [ContadorDaCaminhada] dá o sinal de vida (aoViver). */
private const val AVISO_ANDANDO_MS = 1_000L

/** Sem fixo novo por esse tempo (o GPS manda um por segundo), o último deixa de valer: "sem sinal", e parado. */
private const val FIXO_VELHO_MS = 4_000L

/** De quanto em quanto tempo os sentidos releem a permissão da localização (liberada ou tirada no meio). */
private const val RELER_PERMISSAO_MS = 1_000L

/** Quantos pontos da rota a tela guarda (um por segundo: uma hora de caminhada). */
private const val PONTOS_DA_ROTA = 3_600

/** A última avaliação do GPS ([avaliacao]), com a [precisao] do fixo (m) e [quando] chegou (SystemClock.elapsedRealtime). */
data class LeituraGps(val avaliacao: Avaliacao, val precisao: Float?, val quando: Long)

/**
 * O GPS (um fixo por segundo), o acelerômetro e os satélites da caminhada, com o [detector] que lê os três. Ligados
 * pelo serviço desde o STOP de uma manhã com caminhada (AlarmeService.ligarSentidos; no TesteDoGps, pela tela, com
 * [rememberSentidosDaCaminhada]): o GPS acerta a mira durante a conversa e, na hora de sair, já está pronto (a ideia
 * do dono; ligado só na caminhada, o 1º minuto dela era o GPS escorregando e saltando). Vivem no serviço, não na tela
 * (serviço com o tipo "location", ganho no STOP com a tela na frente), pra caminhada seguir com a tela fechada ou no
 * bolso, e passam da conversa pra caminhada sem desligar. Só o relógio da caminhada ([ContadorDaCaminhada], via
 * [aoAvaliar]) soma tempo, passos e metros; antes, o caminho anda (pra saber de onde a pessoa saiu) sem contar. Cada fixo vai pro log ([detalheDoFixo],
 * sem coordenadas): numa caminhada à noite só havia o resumo de 30 s, e não deu pra saber por que os passos
 * sumiram.
 */
class SentidosDaCaminhada {
    val detector = DetectorDeCaminhada()

    /** A última avaliação, pra tela; null antes do primeiro fixo. */
    var leitura by mutableStateOf<LeituraGps?>(null)
        private set

    /** Os passos do acelerômetro (todo pico do detector, andando ou não) e os metros que contaram desde que o [ContadorDaCaminhada] ligou (antes, o caminho anda sem contar); zerados a cada ligada dele ([zerarContagem]). */
    var passos by mutableIntStateOf(0)
        private set
    var distanciaM by mutableDoubleStateOf(0.0)
        private set
    private var pontoAntes: Pair<Double, Double>? = null
    private var conferidoM = 0.0 // os metros do trecho em CONFERINDO: entram quando ele vira ANDANDO (como o tempo), somem se a conferência se perde

    /** Os pontos (leste, norte; m) do caminho desta caminhada, pro desenho da rota na tela; no máximo [PONTOS_DA_ROTA]. */
    val rota = mutableStateListOf<Pair<Double, Double>>()

    /** Uma caminhada nova começa do zero; com [manter] (o alarme já tinha andado, a música voltou) fica a contagem e só o ponto de onde ela seguiria é descartado. */
    internal fun zerarContagem(manter: Boolean) {
        if (!manter) {
            passos = 0
            distanciaM = 0.0
            rota.clear()
        }
        pontoAntes = null
        conferidoM = 0.0
    }

    /** Devolve a contagem que o serviço guardou quando a música desligou os sentidos. */
    internal fun retomar(passos: Int, distanciaM: Double) {
        this.passos = passos
        this.distanciaM = distanciaM
    }

    /** A permissão da localização, relida a cada [RELER_PERMISSAO_MS]. */
    var permitida by mutableStateOf(true)
        internal set

    /** O celular não tem GPS nenhum (defeito: a caminhada não prende ninguém). */
    var semGps by mutableStateOf(false)
        internal set

    /** Posto pelo [ContadorDaCaminhada]: recebe cada avaliação e soma. Null antes dele (o GPS esquentando). */
    internal var aoAvaliar: ((Avaliacao) -> Unit)? = null

    /** O sinal médio dos 4 satélites mais fortes da banda L1 (dB-Hz), pro log; null sem satélite. */
    internal var ceu: Float? = null

    private val resumo = ResumoDoGps()

    internal fun fixo(local: Location) {
        val atual = fixoDe(local)
        val chegou = SystemClock.elapsedRealtime()
        val contando = aoAvaliar != null
        val avaliacao = detector.fixo(atual, chegou, contando)
        resumo.somar(atual, avaliacao, chegou, ceu)
        leitura = LeituraGps(avaliacao, atual.precisaoM, chegou)
        Log.i(TAG, detalheDoFixo(detector.trilho.origem ?: atual, atual, local, chegou, avaliacao))
        if (!contando) return
        avaliacao.ponto?.let { ponto ->
            val antes = pontoAntes
            val trecho = if (antes != null) hypot(ponto.first - antes.first, ponto.second - antes.second) else 0.0
            somarTrecho(avaliacao.movimento, trecho, distanciaM, conferidoM).let { (soma, conferido) -> distanciaM = soma; conferidoM = conferido }
            pontoAntes = ponto
            if (rota.size >= PONTOS_DA_ROTA) rota.removeAt(0)
            rota.add(ponto)
        }
        aoAvaliar?.invoke(avaliacao)
    }

    private var gps: LocationManager? = null
    private var sensores: SensorManager? = null
    private val principal = Handler(Looper.getMainLooper())
    private val ouvinte = object : LocationListener {
        override fun onLocationChanged(local: Location) = fixo(local)

        // Antes do Android 11 estes três não têm corpo pronto: sem eles, o app cai quando a localização liga ou desliga
        override fun onProviderEnabled(provider: String) {}

        override fun onProviderDisabled(provider: String) {}

        @Deprecated("Chamado só antes do Android 10")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }
    private val satelites = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(status: GnssStatus) {
            ceu = sinalDaL1(status)
        }
    }
    private val acelerometro = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) {
            val (x, y, z) = e.values
            // O relógio do sensor é o mesmo dos fixos (elapsedRealtimeNanos)
            val antes = detector.passos.ultimoPasso
            detector.acelerometro(e.timestamp / 1_000_000, sqrt(x * x + y * y + z * z))
            if (aoAvaliar != null && detector.passos.ultimoPasso != antes) passos++
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }

    /** O GPS, os satélites e o acelerômetro estão ligados. */
    private var ligados = false

    /**
     * Liga o GPS (um fixo por segundo), os satélites e o acelerômetro, se a localização está permitida ([permitida],
     * relida aqui). Já ligados, não faz nada. Sem permissão, [permitida] fica false e nada liga; sem GPS no celular,
     * [semGps]. Chamado no serviço (a caminhada segue com a tela fechada) e no TesteDoGps.
     */
    fun ligar(ctx: Context) {
        permitida = Poder.LOCALIZACAO.liberado(ctx)
        if (ligados) return
        if (!permitida) {
            Log.w(TAG, "Caminhada: sem permissão de localização, o tempo não anda")
            return
        }
        val gps = ctx.getSystemService(LocationManager::class.java)
        val sensores = ctx.getSystemService(SensorManager::class.java)
        try {
            ouvirGps(gps, ouvinte, satelites, principal)
            sensores.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sensores.registerListener(acelerometro, it, SensorManager.SENSOR_DELAY_GAME) }
                ?: Log.w(TAG, "Caminhada: o celular não tem acelerômetro")
            this.gps = gps
            this.sensores = sensores
            ligados = true
            Log.i(TAG, "Caminhada: GPS e acelerômetro ligados")
        } catch (e: SecurityException) {
            // Permissão tirada entre a conferência e o pedido: quem chama relê e a tela mostra o botão
            Log.w(TAG, "Caminhada: sem permissão de localização", e)
            permitida = false
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Caminhada: o celular não tem GPS, defeito: o alarme desliga", e)
            semGps = true
        }
    }

    /** Desliga tudo (fim da caminhada, a música voltou, o alarme acabou). */
    fun desligar() {
        if (!ligados) return
        gps?.removeUpdates(ouvinte)
        gps?.unregisterGnssStatusCallback(satelites)
        sensores?.unregisterListener(acelerometro)
        ligados = false
        Log.i(TAG, "Caminhada: GPS e acelerômetro desligados")
    }
}

/**
 * O relógio da caminhada, fora da tela (no serviço, ou no TesteDoGps): a cada [CONFERIR_MS] lê os [sentidos], soma o
 * que cada avaliação manda ([Avaliacao.soma]) a partir de [andadoInicialMs] e avisa: [aoSomar] quando o somado ou o
 * que está conferindo mudam; [aoViver] a cada [AVISO_ANDANDO_MS] com sinal de vida ([Avaliacao.valeProBipe]: passo
 * ou velocidade no GPS, somando ou não) e no instante em que o sinal para (os bipes de parado contam daí);
 * [aoConcluir] uma vez, com [metaMs] somados (a meta pode subir no meio: alarme de verdade no lugar do teste);
 * [aoDefeito] num celular sem GPS nenhum (um defeito não prende ninguém). Era o laço da tela da caminhada: foi pro
 * serviço pra caminhada seguir com a tela fechada, no bolso.
 */
class ContadorDaCaminhada(
    private val ctx: Context,
    private val sentidos: SentidosDaCaminhada,
    andadoInicialMs: Long,
    private val metaMs: () -> Long,
    private val aoSomar: (andadoMs: Long, conferindoMs: Long) -> Unit,
    private val aoViver: (andadoMs: Long) -> Unit,
    private val aoConcluir: () -> Unit,
    private val aoDefeito: () -> Unit,
) {
    var andadoMs = andadoInicialMs
        private set
    var conferindoMs = 0L
        private set
    private val principal = Handler(Looper.getMainLooper())
    private var ultimoAviso = 0L
    private var andavaAntes = false
    private var ligadaAntes = true
    private var acabou = false
    private val tique = object : Runnable {
        override fun run() {
            conferir()
            if (!acabou) principal.postDelayed(this, CONFERIR_MS)
        }
    }

    /** [manter]: o alarme já tinha andado (a música voltou); os sentidos vivos de uma Walk anterior não contam, quem sabe é o serviço. */
    fun ligar(manter: Boolean = andadoMs > 0) {
        Log.i(TAG, "Caminhada: começou, ${andadoMs / 1000} s já andados de ${metaMs() / 1000}")
        sentidos.zerarContagem(manter)
        sentidos.aoAvaliar = { avaliacao ->
            andadoMs += avaliacao.soma
            conferindoMs = avaliacao.conferindo
            aoSomar(andadoMs, conferindoMs)
        }
        principal.post(tique)
    }

    fun desligar() {
        acabou = true
        sentidos.aoAvaliar = null
        principal.removeCallbacks(tique)
    }

    private fun conferir() {
        val agora = SystemClock.elapsedRealtime()
        val ligada = gpsLigado(ctx)
        if (ligada != ligadaAntes) Log.i(TAG, "Caminhada: localização ${if (ligada) "ligada" else "desligada"}")
        ligadaAntes = ligada
        if (sentidos.semGps) {
            acabou = true
            return aoDefeito()
        }
        val leitura = recente(sentidos.leitura, agora)
        val andando = leitura?.avaliacao?.valeProBipe == true
        if (andando != andavaAntes) Log.i(TAG, "Caminhada: ${retorno(leitura).second}, ${andadoMs / 1000} s de ${metaMs() / 1000}")
        // A cada segundo andando, e no instante em que parou: o serviço zera a escada de bipes
        if (andando && agora - ultimoAviso >= AVISO_ANDANDO_MS || andavaAntes && !andando) {
            aoViver(andadoMs)
            ultimoAviso = agora
        }
        andavaAntes = andando
        if (andadoMs >= metaMs()) {
            acabou = true
            Log.i(TAG, "Missão: caminhada completa, alarme desligado")
            aoConcluir()
        }
    }
}

/**
 * Os [SentidosDaCaminhada] de uma tela (o TesteDoGps), ligados enquanto ela vive e a localização está permitida
 * (relida a cada [RELER_PERMISSAO_MS]). No alarme, quem os tem é o serviço.
 */
@Composable
fun rememberSentidosDaCaminhada(): SentidosDaCaminhada {
    val ctx = LocalContext.current
    val sentidos = remember { SentidosDaCaminhada() }
    DisposableEffect(Unit) {
        sentidos.ligar(ctx)
        onDispose { sentidos.desligar() }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(RELER_PERMISSAO_MS)
            sentidos.ligar(ctx) // liberada nas Configurações no meio: liga; já ligados, não faz nada
        }
    }
    return sentidos
}

/**
 * O herói da etapa da caminhada, só a tela (o topo, o pop-up do degrau e o rodapé "6:12 left of 8 min" com a barra são da casca
 * do alarme). Até [prazoAte] (SystemClock.elapsedRealtime) é o prazo pra sair de casa: "Leave in" e o tempo, os sapatos e,
 * de borda a borda no pé, as ondas; andar nele já conta. Depois, o status do GPS logo abaixo do título, e os passos e os
 * quilômetros lado a lado; parado, a escada de bipes (o pop-up dela também é da casca). Os [sentidos] contam, o serviço
 * soma [andadoMs] com o [ContadorDaCaminhada] e decide tudo (somar, bipar, concluir), seguindo com a tela fechada: aqui só se desenha.
 *
 * Funciona sem internet: é o GPS puro, ouvindo os satélites. Sem sinal (dentro de casa), com a localização desligada
 * (botão pra ligar) ou sem a permissão dela (botão pra liberar), não conta: tem que ir pra rua. Com [detalhar] (o
 * TesteDoGps, sem casca), sem prazo nem bipe, e com o próprio rodapé ([andadoMs], [conferindoMs], [metaMs]). No prazo, o botão
 * das ondas ([ondasMudas], [onOndas]): quem não quer ouvir o mar emudece nesta manhã.
 */
@Composable
fun EtapaCaminhada(
    sentidos: SentidosDaCaminhada,
    andadoMs: Long,
    conferindoMs: Long,
    metaMs: Long,
    prazoAte: Long,
    detalhar: Boolean = false,
    ondasMudas: Boolean = false,
    onOndas: ((ligadas: Boolean) -> Unit)? = null,
    chuvaForte: Boolean = false,
    onTrocarCamera: (() -> Unit)? = null,
) {
    val ctx = LocalContext.current
    val activity = LocalActivity.current
    val agora = relogioACada(CONFERIR_MS)
    val ligada = remember(agora) { gpsLigado(ctx) }

    val (vaiBem, status) = when {
        !sentidos.permitida -> false to "Location has no permission"
        !ligada -> false to "Turn on location"
        else -> retorno(recente(sentidos.leitura, agora))
    }
    val naPrazo = !detalhar && agora < prazoAte
    // No prazo a coluna toma a altura que a casca dá (herói de altura cheia), pra um peso empurrar as ondas ao pé
    Column(Modifier.fillMaxWidth().then(if (naPrazo) Modifier.fillMaxHeight() else Modifier)) {
        if (naPrazo) {
            Spacer(Modifier.height(Espaco.grupo * 2)) // a maquete põe o bloco a 176 dp do topo
            Text("Leave in", style = MaterialTheme.typography.bodyLarge, color = Cores.tinta2)
            Text(tempoAndado(prazoAte - agora + 999), style = MaterialTheme.typography.displayLarge, color = Cores.tinta)
            Spacer(Modifier.height(Espaco.conteudo))
            Text("Put on your shoes", style = MaterialTheme.typography.titleLarge, color = Cores.tinta)
            Spacer(Modifier.height(Espaco.conteudo))
            Text(if (ondasMudas) "Sound of waves is muted" else "Sound of waves is playing", style = MaterialTheme.typography.bodyMedium, color = Cores.tinta2)
            // As ondas do mar tocam no prazo: quem não quer, emudece (e fica assim nas próximas manhãs)
            if (onOndas != null) BotaoDeTexto(if (ondasMudas) "Turn waves on" else "Mute waves", { onOndas(ondasMudas) }, Modifier.offset(x = -Espaco.conteudo), Cores.tinta2)
        } else {
            Spacer(Modifier.height(Espaco.minimo)) // o status fica 4 dp mais longe do título, como na maquete
            // Problema: o mesmo texto em Medium e na tinta; o accent fica só na barra do rodapé
            Text(
                status, style = MaterialTheme.typography.bodyLarge.let { if (vaiBem) it else it.copy(fontWeight = FontWeight.Medium) },
                color = if (vaiBem) Cores.tinta2 else Cores.tinta,
            )
            Spacer(Modifier.height(Espaco.medio))
            Rota(sentidos.rota)
            Spacer(Modifier.height(Espaco.medio))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Espaco.bloco)) {
                Medida(String.format(Locale.US, "%,d", sentidos.passos), "steps", Modifier.weight(1f))
                Medida(String.format(Locale.US, "%.1f", sentidos.distanciaM / 1_000), "kilometers", Modifier.weight(1f))
            }
            if (detalhar) {
                Text("GPS test: no beeps", style = MaterialTheme.typography.bodyMedium, color = Cores.tinta3)
                Spacer(Modifier.height(Espaco.bloco))
                Rodape(andadoMs, conferindoMs, metaMs)
            }
        }
        // Chuva forte lá fora: oferece ficar em casa e fazer a tarefa da câmera. Só com a câmera já liberada, pra a troca nunca prender (sem permissão, segue a rua)
        if (chuvaForte && onTrocarCamera != null && Poder.CAMERA.liberado(ctx)) {
            Spacer(Modifier.height(Espaco.bloco))
            Text("Heavy rain outside. Prefer to stay in? Do the camera task instead.", style = MaterialTheme.typography.bodyMedium, color = Cores.tinta2)
            BotaoDeTexto("Switch to camera", onTrocarCamera, Modifier.offset(x = -Espaco.conteudo))
        }
        if (!sentidos.permitida) {
            Spacer(Modifier.height(Espaco.bloco))
            BotaoCheio("Allow location", pedirPoder(Poder.LOCALIZACAO))
        } else if (!ligada) {
            Spacer(Modifier.height(Espaco.bloco))
            BotaoCheio("Turn on location", { desbloquear(activity) { abrirLocalizacao(ctx) } })
        }
        // As ondas têm a altura da maquete, 260 dp; com a casca de herói cheio o peso as prende ao pé (numa casca de altura natural, o peso é 0)
        if (naPrazo) {
            Spacer(Modifier.weight(1f))
            Ondas(Modifier.fillMaxWidth().height(260.dp))
        }
    }
}

/**
 * O cartão do percurso (a maquete: 312 × 248 dp, raio 12, fundo `superficie`): a [rota] desta caminhada, de ponta a ponta,
 * cabendo no cartão com o norte em cima. Traço `tinta` de 4 dp, o ponto de saída em `tinta3` e o de agora branco com borda `tinta`. As ruas em `anel` são só enfeite: o dado é o rastro do GPS.
 */
@Composable
private fun Rota(rota: List<Pair<Double, Double>>) {
    Canvas(Modifier.fillMaxWidth().height(248.dp).clip(RoundedCornerShape(12.dp)).background(Cores.superficie)) {
        // Ruas só de enfeite, como na maquete (o cartão não é um mapa e não leva dado)
        for ((x0, y0, x1, y1) in RUAS) drawLine(Cores.anel, Offset(size.width * x0, size.height * y0), Offset(size.width * x1, size.height * y1), 2.dp.toPx())
        if (rota.isEmpty()) return@Canvas
        val margem = 24.dp.toPx()
        val minX = rota.minOf { it.first }
        val minY = rota.minOf { it.second }
        // Pelo menos 20 m de lado: o tremido do GPS parado não vira uma volta enorme
        val lado = maxOf(rota.maxOf { it.first } - minX, rota.maxOf { it.second } - minY, 20.0)
        val escala = ((minOf(size.width, size.height) - 2 * margem) / lado).toFloat()
        val dx = (size.width - (rota.maxOf { it.first } - minX).toFloat() * escala) / 2
        val dy = (size.height + (rota.maxOf { it.second } - minY).toFloat() * escala) / 2
        fun ponto(p: Pair<Double, Double>) = Offset(dx + (p.first - minX).toFloat() * escala, dy - (p.second - minY).toFloat() * escala)
        val caminho = Path()
        rota.forEachIndexed { i, p -> ponto(p).let { if (i == 0) caminho.moveTo(it.x, it.y) else caminho.lineTo(it.x, it.y) } }
        drawPath(caminho, Cores.tinta, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(Cores.tinta3, 5.dp.toPx(), ponto(rota.first()))
        drawCircle(Color.White, 8.dp.toPx(), ponto(rota.last()))
        drawCircle(Cores.tinta, 8.dp.toPx(), ponto(rota.last()), style = Stroke(3.dp.toPx()))
    }
}

/** As ruas de enfeite do cartão do percurso (x0, y0, x1, y1, em fração do cartão). */
private val RUAS = listOf(listOf(0f, 0.3f, 1f, 0.22f), listOf(0f, 0.72f, 1f, 0.8f), listOf(0.35f, 0f, 0.28f, 1f))

/** Um número grande (num 48) e a unidade embaixo ("1,284" e "steps"). */
@Composable
private fun Medida(numero: String, unidade: String, modifier: Modifier) {
    Column(modifier) {
        Text(numero, style = MaterialTheme.typography.displayMedium, color = Cores.tinta)
        Text(unidade, style = MaterialTheme.typography.bodyLarge, color = Cores.tinta2)
    }
}

/** O rodapé do [detalhar] (o alarme tem o da casca): o que falta, "6:12 left of 8 min", e a barra de 4 dp (o já andado em destaque, o que está conferindo em contorno). */
@Composable
private fun Rodape(andadoMs: Long, conferindoMs: Long, metaMs: Long) {
    val meta = metaMs.coerceAtLeast(1)
    Row(horizontalArrangement = Arrangement.spacedBy(Espaco.pequeno)) {
        Text(tempoAndado(metaMs - andadoMs + 999), Modifier.alignByBaseline(), style = MaterialTheme.typography.displayMedium, color = Cores.tinta)
        Text("left of ${rotuloDaMeta(metaMs)}", Modifier.alignByBaseline(), style = MaterialTheme.typography.bodyLarge, color = Cores.tinta2)
    }
    Spacer(Modifier.height(Espaco.conteudo))
    Canvas(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape)) {
        drawRect(Cores.linha)
        drawRect(Cores.contorno, size = Size(size.width * ((andadoMs + conferindoMs).toFloat() / meta).coerceIn(0f, 1f), size.height))
        drawRect(Cores.destaque, size = Size(size.width * (andadoMs.toFloat() / meta).coerceIn(0f, 1f), size.height))
    }
}

/**
 * A faixa de ondas do prazo: senoides de 2 dp na cor `anel`, 62 dp uma da outra e cada uma deslocada da vizinha, a de baixo
 * a 40 dp do pé da faixa (a faixa da maquete: 260 dp).
 * Vai de borda a borda, sobre a margem de 24 dp da casca.
 */
@Composable
private fun Ondas(modifier: Modifier) {
    Canvas(modifier) {
        val margem = Espaco.margem.toPx()
        for (i in 0 until 4) {
            val centro = size.height - (40 + 62 * (3 - i)).dp.toPx()
            if (centro < 14.dp.toPx()) continue
            val onda = Path()
            var x = -margem
            while (x <= size.width + margem + 6.dp.toPx()) {
                val y = centro + 12.dp.toPx() * sin(2 * PI.toFloat() * x / 180.dp.toPx() + i * 1.1f)
                if (x == -margem) onda.moveTo(x, y) else onda.lineTo(x, y)
                x += 6.dp.toPx()
            }
            drawPath(onda, Cores.anel, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}

/**
 * O GPS do celular está ligado (do Android 9 em diante, segue o botão da localização): sem ele, a
 * caminhada não tem como contar. É o que a etapa da caminhada confere.
 */
fun gpsLigado(ctx: Context): Boolean = ctx.getSystemService(LocationManager::class.java).isProviderEnabled(LocationManager.GPS_PROVIDER)

/** A última leitura, se ainda vale (chegou há até [FIXO_VELHO_MS]); senão null: sem sinal. */
private fun recente(leitura: LeituraGps?, agora: Long): LeituraGps? = leitura?.takeIf { agora - it.quando <= FIXO_VELHO_MS }

/**
 * O retorno de cada leitura do GPS (null = sem sinal): se vai bem (andando ou conferindo) e a mensagem, com o porquê
 * do jeito que a regra viu ([Avaliacao.motivo]), pra pessoa saber o que fazer.
 */
private fun retorno(leitura: LeituraGps?): Pair<Boolean, String> {
    if (leitura == null) return false to "No GPS signal: go outside, away from buildings"
    val avaliacao = leitura.avaliacao
    return when (avaliacao.movimento) {
        Movimento.ANDANDO -> true to when (avaliacao.motivo) {
            "pelos passos" -> "Walking by your steps"
            else -> "Keep walking. GPS is locked."
        }
        Movimento.CONFERINDO -> true to when (avaliacao.motivo) {
            "começando" -> "Starting to walk…"
            "no lugar" -> "Steps, but the GPS does not see you move yet: open sky helps"
            else -> "Walking… checking"
        }
        Movimento.PARADO -> false to when (avaliacao.motivo) {
            "passada longa", "sem passo" -> "Only on foot counts"
            "não saiu do lugar" -> "The GPS does not see you moving: go outside"
            else -> "Stopped: walk!"
        }
        Movimento.RAPIDO_DEMAIS -> false to "Too fast: only on foot counts"
        Movimento.IMPRECISO -> false to "Weak GPS${leitura.precisao?.let { " (±${it.roundToInt()} m)" }.orEmpty()}: go outside, away from buildings"
        Movimento.FALSO -> false to "Fake location does not count"
    }
}

/** O fixo do Android sem o Android, pras regras de RegrasCaminhada.kt. */
private fun fixoDe(local: Location) = Fixo(
    // O relógio do fixo, que não pula; se o celular não disser, a hora em que chegou
    tempoMs = (local.elapsedRealtimeNanos / 1_000_000).takeIf { it > 0 } ?: SystemClock.elapsedRealtime(),
    latitude = local.latitude,
    longitude = local.longitude,
    precisaoM = if (local.hasAccuracy()) local.accuracy else null,
    velocidadeMs = if (local.hasSpeed()) local.speed else null,
    precisaoVelocidade = if (local.hasSpeedAccuracy()) local.speedAccuracyMetersPerSecond else null,
    falso = localizacaoFalsa(local),
    rumo = if (local.hasBearing()) local.bearing else null,
    precisaoRumo = if (local.hasBearingAccuracy()) local.bearingAccuracyDegrees else null,
)

/**
 * O sinal médio (dB-Hz) dos 4 satélites mais fortes usados no fixo, só da banda L1 (o S24 FE ouve também a L5, que
 * mistura a conta); null sem nenhum. Na rua, andando, deu 41 a 46; dentro de casa, parado, 36 a 37: ainda
 * só pro log, pra calibrar um dia um "céu aberto".
 */
fun sinalDaL1(status: GnssStatus): Float? {
    val l1 = (0 until status.satelliteCount).filter {
        status.usedInFix(it) && status.hasCarrierFrequencyHz(it) && status.getCarrierFrequencyHz(it) in 1_559e6f..1_610e6f
    }
    return l1.map(status::getCn0DbHz).sortedDescending().take(4).takeIf { it.isNotEmpty() }?.average()?.toFloat()
}

/**
 * O resumo da caminhada no log a cada 30 s, pra ajustar as regras com o GPS de verdade: quantos fixos, a precisão do
 * meio, a velocidade do GPS e os passos por minuto do meio, o sinal do céu, quanto somou, e o que a regra disse de
 * cada um ([Avaliacao.motivo]). Sem as coordenadas (privacidade): só números.
 */
private class ResumoDoGps {
    private var desde = 0L
    private val precisoes = mutableListOf<Float>()
    private val velocidades = mutableListOf<Float>()
    private val cadencias = mutableListOf<Float>()
    private val ceus = mutableListOf<Float>()
    private var somado = 0L
    private val motivos = mutableMapOf<String, Int>()

    fun somar(fixo: Fixo, avaliacao: Avaliacao, agora: Long, ceu: Float?) {
        if (desde == 0L) desde = agora
        fixo.precisaoM?.let { precisoes += it }
        avaliacao.velocidade?.let { velocidades += it }
        avaliacao.cadencia?.let { cadencias += it }
        ceu?.let { ceus += it }
        somado += avaliacao.soma
        motivos[avaliacao.motivo] = (motivos[avaliacao.motivo] ?: 0) + 1
        if (agora - desde < 30_000) return
        fun meio(lista: List<Float>) = lista.sorted().getOrNull(lista.size / 2)
        Log.i(
            TAG,
            String.format(
                Locale.ROOT, "Caminhada (30 s): %d fixos, precisão ±%s m, GPS %s m/s, %s passos/min, céu %s dB-Hz, somou %d s, conferindo %d s; %s",
                motivos.values.sum(), meio(precisoes)?.roundToInt(), meio(velocidades)?.let { "%.1f".format(Locale.ROOT, it) },
                meio(cadencias)?.roundToInt(), meio(ceus)?.roundToInt(), somado / 1000, avaliacao.conferindo / 1000, motivos,
            ),
        )
        desde = agora
        precisoes.clear()
        velocidades.clear()
        cadencias.clear()
        ceus.clear()
        somado = 0
        motivos.clear()
    }
}

/**
 * Uma linha do log por fixo: onde o [atual] cru está, em metros a leste e ao norte da [origem] do caminho (sem as
 * coordenadas: privacidade), a precisão, a velocidade e o rumo medidos (com as incertezas), o atraso do fixo; e o que
 * a regra disse: o movimento e o porquê, o ponto do caminho, a velocidade do meio, os passos por minuto, a passada, a
 * coerência do rumo, quanto andou na janela (pela posição / pela velocidade, ✓ confirmou), quanto somou, quanto está
 * conferindo e a confiança guardada.
 */
private fun detalheDoFixo(origem: Fixo, atual: Fixo, local: Location, chegou: Long, a: Avaliacao): String {
    val (leste, norte) = emMetros(origem, atual)
    fun num(v: Number?, casas: Int = 1) = v?.let { String.format(Locale.ROOT, "%.${casas}f", it.toDouble()) } ?: "-"
    val rumoIncerteza = if (local.hasBearingAccuracy()) local.bearingAccuracyDegrees else null
    return String.format(
        Locale.ROOT, "GPS %+7.1f L %+7.1f N ±%s v %s±%s r %s±%s atraso %d -> %s %s | caminho %s %s v %s passos %s passada %s coer %s andou %s/%s%s soma %d conf %d confiança %d",
        leste, norte, num(atual.precisaoM), num(atual.velocidadeMs, 2), num(atual.precisaoVelocidade, 2), num(atual.rumo, 0), num(rumoIncerteza, 0),
        chegou - atual.tempoMs, a.movimento, a.motivo, num(a.ponto?.first), num(a.ponto?.second), num(a.velocidade, 2), num(a.cadencia, 0),
        num(a.passada, 2), num(a.coerencia, 2), num(a.deslocamento?.pelaPosicao), num(a.deslocamento?.pelaVelocidade),
        if (a.deslocamento?.confirma == true) " ✓" else "", a.soma / 1000, a.conferindo / 1000, a.confianca / 1000,
    )
}

/** O fixo veio de um app de localização falsa (opção de desenvolvedor). */
@Suppress("DEPRECATION") // isFromMockProvider, o único jeito antes do Android 12
private fun localizacaoFalsa(local: Location): Boolean = if (Build.VERSION.SDK_INT >= 31) local.isMock else local.isFromMockProvider

/**
 * Pede ao GPS um fixo por segundo, mesmo parado (distância mínima 0), e os satélites, entregues no fio principal.
 * Sem a permissão, lança SecurityException; celular sem GPS, IllegalArgumentException.
 */
@SuppressLint("MissingPermission") // quem chama trata a falta da permissão
private fun ouvirGps(gps: LocationManager, ouvinte: LocationListener, satelites: GnssStatus.Callback, principal: Handler) {
    gps.requestLocationUpdates(LocationManager.GPS_PROVIDER, INTERVALO_GPS_MS, 0f, ouvinte, Looper.getMainLooper())
    gps.registerGnssStatusCallback(satelites, principal)
}

/** Abre a localização nas Configurações, numa tarefa separada (como [Poder.abrirConfiguracao]), com um tempo sem a tela do alarme voltar por cima. */
private fun abrirLocalizacao(ctx: Context) {
    AlarmeService.darTempo(ctx)
    runCatching { ctx.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { Log.w(TAG, "Caminhada: não abriu as Configurações da localização", it) }
}
