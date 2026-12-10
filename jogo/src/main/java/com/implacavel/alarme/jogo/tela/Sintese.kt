package com.implacavel.alarme.jogo.tela

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlin.random.Random

/** Taxa de amostragem de todos os sons, em Hz. */
const val TAXA = 22_050

/**
 * Um som pronto: [amostras] mono em -1..1, a [prioridade] na mistura (a maior vence quando faltam vozes), o [ganho] relativo
 * e, se [laco], toca em círculo até ser trocado. Nenhum arquivo: tudo sai de [Banco] por código, sempre igual.
 */
class Som(val amostras: FloatArray, val prioridade: Int, val ganho: Double = 1.0, val laco: Boolean = false)

/** Ruído branco com semente: o mesmo som sai igual a cada geração. */
internal class Ruido(semente: Int) {
    private val r = Random(semente)
    fun proximo() = r.nextDouble(-1.0, 1.0)
}

/** Passa-baixa de um polo; [passo] aceita a frequência de corte a cada amostra. */
internal class Baixa {
    private var y = 0.0
    fun passo(x: Double, fc: Double): Double {
        y += (1 - exp(-2 * PI * fc / TAXA)) * (x - y)
        return y
    }
}

/** Passa-banda (biquad, ganho de pico 1) com [q] e centro [fc] livre a cada amostra: vento, uivo, chiado. */
internal class Banda(private val q: Double = 1.0) {
    private var x1 = 0.0
    private var x2 = 0.0
    private var y1 = 0.0
    private var y2 = 0.0
    fun passo(x: Double, fc: Double): Double {
        val w = 2 * PI * fc.coerceIn(20.0, TAXA * 0.45) / TAXA
        val alfa = sin(w) / (2 * q)
        val y = (alfa * (x - x2) + 2 * cos(w) * y1 - (1 - alfa) * y2) / (1 + alfa)
        x2 = x1; x1 = x; y2 = y1; y1 = y
        return y
    }
}

/** Oscilador de fase contínua, para o tom poder deslizar sem estalo. */
internal class Osc {
    private var fase = 0.0
    private fun avancar(f: Double) { fase += f / TAXA; fase -= floor(fase) }
    fun seno(f: Double, mod: Double = 0.0): Double { avancar(f); return sin(2 * PI * fase + mod) }
    fun serra(f: Double): Double { avancar(f); return 2 * fase - 1 }
    fun quadrada(f: Double): Double { avancar(f); return if (fase < 0.5) 1.0 else -1.0 }
}

private fun sobe(t: Double, tempo: Double) = (t / tempo).coerceAtMost(1.0)
private fun cai(t: Double, k: Double) = exp(-t * k)
private fun lerp(a: Double, b: Double, u: Double) = a + (b - a) * u

/** 1 até [desde], depois desce a 0 em [dur] s. */
private fun some(t: Double, desde: Double, dur: Double) = 1 - ((t - desde) / dur).coerceIn(0.0, 1.0)

/** [segundos] de som: [f] recebe o tempo e o ruído, e o resultado sai com pico 0,92 e bordas suaves (sem estalo no começo nem no fim). */
internal fun gerar(segundos: Double, semente: Int, f: (t: Double, r: Ruido) -> Double): FloatArray {
    val s = gerarSemBorda(segundos, semente, f)
    val borda = (TAXA * 0.012).toInt()
    return FloatArray(s.size) { i -> s[i] * minOf(1.0, (s.size - 1 - i).toDouble() / borda, (i + 1.0) / 12).toFloat() }
}

/**
 * Um som de [segundos] que fecha em círculo: o fim emenda no começo ([emenda] s de cruzamento). Ambiente é textura, não pico:
 * o volume vem do RMS (0,2), e o `tanh` segura as raras cristas abaixo de 1.
 */
internal fun gerarLaco(segundos: Double, semente: Int, emenda: Double = 0.5, f: (t: Double, r: Ruido) -> Double): FloatArray {
    val n = (TAXA * segundos).toInt()
    val e = (TAXA * emenda).toInt()
    val r = Ruido(semente)
    val bruto = DoubleArray(n + e) { f(it.toDouble() / TAXA, r) }
    val escala = 0.2 / sqrt(bruto.sumOf { it * it } / bruto.size).coerceAtLeast(1e-9)
    val longo = FloatArray(bruto.size) { tanh(bruto[it] * escala).toFloat() }
    return FloatArray(n) { i -> if (i < e) (longo[n + i] * (1 - i.toFloat() / e) + longo[i] * (i.toFloat() / e)) else longo[i] }
}

private fun gerarSemBorda(segundos: Double, semente: Int, f: (Double, Ruido) -> Double): FloatArray {
    val r = Ruido(semente)
    val bruto = DoubleArray((TAXA * segundos).toInt()) { f(it.toDouble() / TAXA, r) }
    val pico = bruto.maxOf { abs(it) }.coerceAtLeast(1e-9)
    return FloatArray(bruto.size) { (bruto[it] / pico * 0.92).toFloat() }
}

/** Um ciclo do motor repetido: [ciclos] ciclos inteiros de [f0] Hz, então a emenda é exata. [aspereza] põe os harmônicos altos e o tranco de dois tempos. */
private fun motor(f0: Double, ciclos: Int, harmonicos: Int, aspereza: Double): FloatArray {
    val n = (ciclos * TAXA / f0).toInt()
    val f = ciclos.toDouble() * TAXA / n
    val bruto = DoubleArray(n) { i ->
        val t = i.toDouble() / TAXA
        val tranco = 1 + 0.35 * aspereza * sin(2 * PI * f * t / 2) // um cilindro mais forte que o outro
        (1..harmonicos).sumOf { h -> sin(2 * PI * f * h * t + h * 0.7) / h.toDouble().pow(1.0 - 0.5 * aspereza) } * tranco
    }
    val pico = bruto.maxOf { abs(it) }
    return FloatArray(n) { (bruto[it] / pico * 0.92).toFloat() }
}

/**
 * O timbre de uma voz de bicho: o aviso, a dor e a morte saem do mesmo molde, para o ouvido saber quem é. [f0] e [f1] são o
 * tom grave e o agudo; [vib] o tremor (Hz); [fm] a modulação do tom (quanto mais, mais molhado); [ruido] a parte de sopro e
 * [fc] a cor dele; [drive] a aspereza; [pulso] o apito intermitente; [metal] o clangor; [sub] o grave que treme o chão.
 */
private class Voz(
    val f0: Double, val f1: Double, val dur: Double, val vib: Double, val fm: Double, val ruido: Double, val fc: Double, val drive: Double,
    val pulso: Double = 0.0, val metal: Double = 0.0, val sub: Double = 0.0,
)

private enum class Modo { AVISO, DOR, MORTE }

private val VOZES = mapOf(
    "rastejo" to Voz(95.0, 135.0, 0.5, 14.0, 2.0, 0.5, 900.0, 3.0),
    "ligeiro" to Voz(1800.0, 3400.0, 0.3, 38.0, 0.6, 0.1, 6000.0, 1.2),
    "cuspidor" to Voz(180.0, 650.0, 0.75, 9.0, 5.0, 0.25, 1500.0, 1.5),
    "casco" to Voz(48.0, 62.0, 0.7, 3.0, 1.0, 0.6, 400.0, 3.5, metal = 1.0, sub = 0.5),
    "bolha" to Voz(900.0, 2400.0, 0.7, 0.0, 0.0, 0.05, 3000.0, 1.0, pulso = 14.0),
    "espreita" to Voz(1500.0, 2300.0, 0.5, 6.0, 0.0, 0.9, 4500.0, 1.0),
    "chefe" to Voz(45.0, 75.0, 1.0, 5.0, 3.0, 0.5, 700.0, 5.0, metal = 0.3, sub = 1.0),
)

private fun voz(id: String, modo: Modo): FloatArray {
    val v = VOZES.getValue(id)
    val dur = when (modo) { Modo.AVISO -> v.dur; Modo.DOR -> 0.22; Modo.MORTE -> v.dur * 1.5 }
    val osc = Osc()
    val aspero = Osc()
    val sopro = Baixa()
    return gerar(dur, id.hashCode() + modo.ordinal) { t, r ->
        val u = t / dur
        val tom = when (modo) {
            Modo.AVISO -> lerp(v.f0, v.f1, u.pow(1.5))
            Modo.DOR -> lerp(v.f1 * 1.1, v.f0, u)
            Modo.MORTE -> lerp(v.f1 * 0.8, v.f0 * 0.35, u.pow(0.7))
        } * (1 + 0.03 * sin(2 * PI * v.vib * t))
        val envelope = when (modo) {
            Modo.AVISO -> u.pow(0.6) * (1 - ((u - 0.9) / 0.1).coerceAtLeast(0.0))
            Modo.DOR -> sobe(t, 0.005) * cai(t, 14.0)
            Modo.MORTE -> sobe(t, 0.005) * cai(t, 4 / dur)
        }
        val voz = tanh(v.drive * osc.seno(tom, v.fm * sin(2 * PI * v.vib * 1.7 * t))) * 0.7 + tanh(v.drive * 0.5 * aspero.serra(tom * 0.5)) * 0.3
        val vento = sopro.passo(r.proximo(), v.fc)
        val gate = if (v.pulso > 0) 0.5 + 0.5 * sin(2 * PI * v.pulso * t).coerceAtLeast(-0.3) else 1.0
        val clangor = if (modo == Modo.AVISO) v.metal * (sin(2 * PI * v.f1 * 2.76 * t) + sin(2 * PI * v.f1 * 5.4 * t) * 0.5) * cai(t, 18.0) else 0.0
        val chao = if (modo == Modo.MORTE) v.sub * sin(2 * PI * 40 * t) * cai(t, 3.0) * 1.2 else 0.0
        ((voz * (1 - v.ruido * 0.5) + vento * v.ruido * 2.5) * gate * envelope + clangor * 0.6 + chao)
    }
}

/**
 * Todos os sons do jogo, gerados uma vez no começo (buffers prontos; tocar não sintetiza nem aloca). Cada mapa guarda um som por
 * id de arma, de bicho, de tema ou de veículo; os avulsos são campos. [todos] lista tudo com nome (testes e .wav).
 */
class Banco {
    val tiro = ARMAS.associateWith { Som(tiro(it), if (it == "metralha") 2 else 3, GANHO_TIRO.getValue(it)) }
    val aviso = VOZES.mapValues { (id, _) -> Som(voz(id, Modo.AVISO), if (id == "chefe") 9 else 5, 0.8) }
    val dor = VOZES.mapValues { Som(voz(it.key, Modo.DOR), 2, 0.6) }
    val morte = VOZES.mapValues { (id, _) -> Som(voz(id, Modo.MORTE), if (id == "chefe") 8 else 4, if (id == "chefe") 1.0 else 0.8) }
    val motor = mapOf(
        "carro" to Som(motor(52.0, 12, 14, 0.3), 0, 0.5, laco = true),
        "buggy" to Som(motor(70.0, 16, 22, 1.0), 0, 0.5, laco = true),
    )
    val ambiente = AMBIENTES.associateWith { Som(ambiente(it), 0, 0.3, laco = true) }
    val nascer = Som(nascer(chefe = false), 6, 0.7)
    val nascerChefe = Som(nascer(chefe = true), 9, 0.9)
    val altarVista = Som(altarVista(), 7, 0.5)
    val altarPego = Som(altarPego(), 8, 0.6)
    val explosao = Som(explosao(), 7, 1.0)
    val porta = Som(porta(), 3, 0.5)
    val vidro = Som(vidro(), 4, 0.7)
    val pedra = Som(pedra(), 4, 0.8)
    val atropelo = Som(atropelo(), 5, 0.9)
    val acerto = Som(acerto(), 2, 0.5)
    val combo = Som(combo(), 4, 0.5)
    val dano = Som(dano(), 8, 0.9)
    val morreu = Som(morreu(), 9, 1.0)
    val voltou = Som(voltou(), 8, 0.6)

    val todos: Map<String, Som> = buildMap {
        for ((grupo, mapa) in listOf("tiro" to tiro, "aviso" to aviso, "dor" to dor, "morte" to morte, "motor" to motor, "ambiente" to ambiente)) for ((id, s) in mapa) put("$grupo:$id", s)
        putAll(
            mapOf(
                "nascer" to nascer, "nascer:chefe" to nascerChefe, "altar-vista" to altarVista, "altar-pego" to altarPego, "explosao" to explosao, "porta" to porta,
                "vidro" to vidro, "pedra" to pedra, "atropelo" to atropelo, "acerto" to acerto, "combo" to combo, "dano" to dano, "morreu" to morreu, "voltou" to voltou,
            ),
        )
    }

    companion object {
        /** As 8 armas do GDD (os ids de [com.implacavel.alarme.jogo.Arma]); um id fora daqui toca o timbre da pistola. */
        val ARMAS = listOf("pistola", "escopeta", "metralha", "arpao", "morteiro", "raio", "lanca-chamas", "rifle")
        /** Os sons de [com.implacavel.alarme.jogo.Tema.som]. */
        val AMBIENTES = listOf("vento", "borbulhar", "cidade", "uivo", "areia")
        private val GANHO_TIRO = mapOf("pistola" to 0.7, "escopeta" to 1.0, "metralha" to 0.55, "arpao" to 0.8, "morteiro" to 1.0, "raio" to 0.8, "lanca-chamas" to 0.55, "rifle" to 0.95)

        @Volatile private var pronto = false
        private val unico = lazy { Banco().also { pronto = true } }

        /** Gera o banco numa thread de fundo, para a primeira partida não engasgar. Se falhar, o jogo fica mudo e o alarme segue. */
        fun aquecer() { if (!pronto) Thread({ runCatching { unico.value } }, "sons-banco").start() }

        /** O banco compartilhado, ou null enquanto ainda gera (o jogo fica mudo esses instantes, não trava). */
        fun padrao(): Banco? = if (pronto) unico.value else null
    }
}

// ---- armas

private fun tiro(id: String): FloatArray {
    val osc = Osc()
    val b = Banda(1.2)
    val c = Baixa()
    val cauda = Baixa()
    val agudo = Osc()
    return when (id) {
        // a segura: estalo médio e um tum curto
        "pistola" -> gerar(0.16, 1) { t, r -> b.passo(r.proximo(), 2200.0) * 2.5 * cai(t, 30.0) + osc.seno(lerp(190.0, 80.0, (t * 12).coerceAtMost(1.0))) * cai(t, 38.0) * 0.8 }
        // grossa: pancada grave, nuvem de ruído, cauda longa e o ferrolho a bombear
        "escopeta" -> gerar(0.75, 2) { t, r ->
            val x = r.proximo()
            val estouro = c.passo(x, 2400.0 - 1800 * (t * 6).coerceAtMost(1.0)) * 1.4 * cai(t, 13.0)
            val corpo = osc.seno(lerp(120.0, 45.0, (t * 9).coerceAtMost(1.0))) * cai(t, 15.0) * 1.1
            val eco = cauda.passo(x, 500.0) * 0.55 * cai(t, 5.5) * sobe(t, 0.02)
            val bomba = if (t in 0.36..0.42) b.passo(x, 3200.0) * 0.8 * cai(t - 0.36, 90.0) else 0.0
            estouro + corpo + eco + bomba
        }
        // seca: estalo agudíssimo, quase sem corpo, e um eco de longe
        "rifle" -> gerar(0.55, 3) { t, r ->
            val x = r.proximo()
            (x - c.passo(x, 3500.0)) * 2.2 * cai(t, 70.0) + osc.seno(lerp(2000.0, 260.0, (t * 25).coerceAtMost(1.0))) * cai(t, 40.0) +
                cauda.passo(x, 1300.0) * 0.4 * cai(t, 9.0) * sobe(t, 0.05)
        }
        // surda e rápida: um "pof" grave que não cansa em rajada
        "metralha" -> gerar(0.1, 4) { t, r -> b.passo(r.proximo(), 1400.0) * 2.0 * cai(t, 45.0) + osc.seno(lerp(150.0, 70.0, (t * 20).coerceAtMost(1.0))) * cai(t, 45.0) }
        // corda soltando: chiado descendo, e a corda vibrando com parciais quase iguais
        "arpao" -> gerar(0.55, 5) { t, r ->
            val chio = b.passo(r.proximo(), lerp(3500.0, 700.0, (t * 4).coerceAtMost(1.0))) * 2.0 * cai(t, 7.0) * sobe(t, 0.006)
            val corda = (sin(2 * PI * 230 * t) + sin(2 * PI * 346 * t) * 0.5 + sin(2 * PI * 461 * t) * 0.3) * cai(t, 9.0) * (1 + 0.5 * sin(2 * PI * 24 * t))
            chio + corda * 0.7
        }
        // o "tump" do tubo e, atrás dele, o apito da granada subindo
        "morteiro" -> gerar(0.7, 6) { t, r ->
            val x = r.proximo()
            c.passo(x, 700.0) * 1.8 * cai(t, 10.0) + osc.seno(lerp(95.0, 38.0, (t * 8).coerceAtMost(1.0))) * 1.4 * cai(t, 7.0) +
                agudo.seno(lerp(500.0, 1400.0, t / 0.7)) * 0.18 * sobe(t, 0.1) * (1 - t / 0.7)
        }
        // elétrico: zumbido de 100 Hz picotado, com raios agudos que descem e estalos
        "raio" -> gerar(0.45, 7) { t, r ->
            val zumbido = osc.quadrada(100.0) * (0.6 + 0.4 * sin(2 * PI * 31 * t)) * 0.5
            val raios = agudo.seno(lerp(4200.0, 320.0, (t * 22) % 1.0)) * 0.6
            val estalo = if (abs(r.proximo()) > 0.93) r.proximo() * 2 else 0.0
            (zumbido + raios + estalo + b.passo(r.proximo(), 3000.0) * 1.2) * cai(t, 5.5) * sobe(t, 0.004)
        }
        // chiado de fogo: ruído largo que treme, com o ronco do gás por baixo
        "lanca-chamas" -> gerar(0.24, 8) { t, r ->
            val x = r.proximo()
            val fogo = (b.passo(x, 3200.0) * 2.4 + (x - c.passo(x, 900.0)) * 0.5) * (0.75 + 0.25 * sin(2 * PI * 37 * t))
            (fogo + cauda.passo(x, 160.0) * 1.2) * sobe(t, 0.015) * some(t, 0.17, 0.07)
        }
        else -> tiro("pistola")
    }
}

// ---- eventos

/** O encontro nascendo: um pulso grave que cresce (o do chefe é um metal grosso, quinta sobre quinta, com pancada no fim). */
private fun nascer(chefe: Boolean): FloatArray {
    val a = Osc(); val b = Osc(); val c = Baixa()
    val dur = if (chefe) 1.5 else 0.8
    return gerar(dur, if (chefe) 20 else 21) { t, r ->
        val u = t / dur
        if (chefe) {
            val metal = tanh(2.5 * (a.serra(55.0) + b.serra(82.5 * (1 + 0.004 * sin(9 * t))) * 0.7)) * u.pow(1.6) * (1 - ((u - 0.85) / 0.15).coerceAtLeast(0.0))
            val pancada = if (t > 1.1) sin(2 * PI * 48 * t) * cai(t - 1.1, 7.0) * 1.5 + c.passo(r.proximo(), 500.0) * cai(t - 1.1, 12.0) else 0.0
            metal * 0.8 + pancada
        } else {
            (a.seno(70.0) * (0.55 + 0.45 * sin(2 * PI * 6 * t)) + c.passo(r.proximo(), 350.0) * u * 0.8) * u.pow(0.8) * (1 - u.pow(6))
        }
    }
}

/** O altar à vista: um brilho de vidro, três parciais com tremor lento e uma cauda longa. */
private fun altarVista() = gerar(1.4, 30) { t, _ ->
    val brilho = listOf(880.0, 1320.0, 1763.0, 2640.0).foldIndexed(0.0) { i, s, f -> s + sin(2 * PI * f * t + i) * (0.5 + 0.5 * sin(2 * PI * (3 + i) * t)) / (i + 1) }
    brilho * sobe(t, 0.02) * cai(t, 2.6)
}

/** O altar pego: arpejo subindo (dó, mi, sol, dó), cada nota com seu brilho. */
private fun altarPego() = gerar(1.0, 31) { t, _ ->
    listOf(523.25, 659.25, 783.99, 1046.5).foldIndexed(0.0) { i, s, f ->
        val d = t - i * 0.12
        s + if (d < 0) 0.0 else (sin(2 * PI * f * d) + 0.35 * sin(2 * PI * f * 2 * d)) * sobe(d, 0.004) * cai(d, 5.0)
    }
}

/** A explosão: estouro de ruído que escurece, pancada de 70 Hz que cai e fagulhas estalando na cauda. */
private fun explosao(): FloatArray {
    val c = Baixa(); val s = Baixa(); val osc = Osc()
    return gerar(1.4, 40) { t, r ->
        val x = r.proximo()
        val estouro = c.passo(x, lerp(4000.0, 180.0, (t * 3).coerceAtMost(1.0))) * 2.5 * cai(t, 4.5)
        val peso = osc.seno(lerp(75.0, 28.0, (t * 3).coerceAtMost(1.0))) * 1.6 * cai(t, 3.5)
        val fagulha = if (t > 0.25 && abs(x) > 0.985) (x - s.passo(x, 2500.0)) * 3 * cai(t, 2.0) else 0.0
        estouro + peso + fagulha
    }
}

/** A porta: a madeira rangendo (serra com tremor crescente, filtrada) e o baque do fim. */
private fun porta(): FloatArray {
    val osc = Osc(); val b = Banda(3.0); val c = Baixa()
    return gerar(0.6, 41) { t, r ->
        val ranger = tanh(2 * osc.serra(lerp(150.0, 230.0, t / 0.6) * (1 + 0.08 * sin(2 * PI * 17 * t)))) * 0.5 * sobe(t, 0.05) * some(t, 0.35, 0.1)
        val madeira = b.passo(r.proximo(), 700.0 + 300 * sin(2 * PI * 9 * t)) * 1.5 * (0.4 + 0.6 * sin(2 * PI * 11 * t).coerceAtLeast(0.0)) * some(t, 0.4, 0.1)
        val baque = if (t > 0.42) sin(2 * PI * 85 * t) * cai(t - 0.42, 28.0) * 1.1 + c.passo(r.proximo(), 400.0) * cai(t - 0.42, 40.0) else 0.0
        ranger + madeira + baque
    }
}

/** O vidro quebrando: um estalo seco e uma chuva de cacos tilintando, cada um num tom e num instante sorteados. */
private fun vidro(): FloatArray {
    val sorteio = Random(50)
    val cacos = List(26) { Triple(sorteio.nextDouble(0.0, 0.45), sorteio.nextDouble(3500.0, 9000.0), sorteio.nextDouble(0.4, 1.0)) }
    val alta = Baixa()
    return gerar(0.7, 51) { t, r ->
        val x = r.proximo()
        val estalo = (x - alta.passo(x, 4000.0)) * 2.5 * cai(t, 60.0)
        val tilintar = cacos.sumOf { (inicio, f, a) -> (t - inicio).let { d -> if (d < 0) 0.0 else sin(2 * PI * f * d) * a * cai(d, 38.0) } }
        estalo + tilintar * 0.35
    }
}

/** A parede de pedra cedendo: um estouro grave surdo e pedras caindo, de pancada em pancada. */
private fun pedra(): FloatArray {
    val c = Baixa(); val osc = Osc()
    val sorteio = Random(52)
    val quedas = List(9) { sorteio.nextDouble(0.1, 0.7) to sorteio.nextDouble(120.0, 400.0) }
    return gerar(0.9, 53) { t, r ->
        val estouro = c.passo(r.proximo(), 900.0) * 1.8 * cai(t, 7.0) + osc.seno(lerp(110.0, 45.0, (t * 6).coerceAtMost(1.0))) * cai(t, 9.0)
        estouro + quedas.sumOf { (inicio, f) -> (t - inicio).let { d -> if (d < 0) 0.0 else sin(2 * PI * f * d) * cai(d, 45.0) * 0.5 } }
    }
}

/** O atropelo: baque surdo, ossos e o ar saindo. */
private fun atropelo(): FloatArray {
    val c = Baixa(); val osc = Osc()
    return gerar(0.35, 60) { t, r -> osc.seno(lerp(130.0, 48.0, (t * 12).coerceAtMost(1.0))) * 1.5 * cai(t, 16.0) + c.passo(r.proximo(), 900.0) * 1.6 * cai(t, 22.0) + (if (t in 0.03..0.06) r.proximo() * 0.8 else 0.0) }
}

/** A marca de acerto: um tique de duas notas bem curto. */
private fun acerto() = gerar(0.07, 61) { t, _ -> (sin(2 * PI * 2200 * t) + 0.6 * sin(2 * PI * 3300 * t)) * cai(t, 70.0) }

/** O combo: um "ping" cristalino; a tela toca mais rápido a cada ×. */
private fun combo() = gerar(0.3, 62) { t, _ -> (sin(2 * PI * 1180 * t) + 0.5 * sin(2 * PI * 1770 * t) + 0.25 * sin(2 * PI * 2360 * t)) * sobe(t, 0.003) * cai(t, 14.0) }

/** A dor do jogador: pancada grave e um sopro de ar saindo do peito. */
private fun dano(): FloatArray {
    val c = Baixa(); val osc = Osc()
    return gerar(0.3, 63) { t, r -> osc.seno(lerp(140.0, 70.0, (t * 8).coerceAtMost(1.0))) * 1.3 * cai(t, 12.0) + c.passo(r.proximo(), 500.0) * 1.4 * cai(t, 10.0) }
}

/** A morte do jogador: o tom despenca e o mundo abafa (passa-baixa fechando). */
private fun morreu(): FloatArray {
    val c = Baixa(); val osc = Osc(); val oscB = Osc()
    return gerar(1.1, 64) { t, r ->
        val tom = lerp(330.0, 38.0, (t / 1.1).pow(0.5))
        (tanh(2 * osc.serra(tom)) * 0.6 + oscB.seno(tom * 0.5) * 0.8 + c.passo(r.proximo(), lerp(2500.0, 120.0, (t / 1.1).coerceAtMost(1.0))) * 0.9) * cai(t, 2.4) * sobe(t, 0.01)
    }
}

/** O jogador voltando: um acorde suave que sobe (quinta aberta), para dizer "de novo". */
private fun voltou(): FloatArray {
    val base = Osc(); val quinta = Osc()
    return gerar(0.7, 65) { t, _ ->
        val k = (t / 0.5).coerceAtMost(1.0)
        (base.seno(lerp(330.0, 495.0, k)) + 0.7 * quinta.seno(lerp(495.0, 740.0, k))) * sobe(t, 0.05) * cai(t, 4.0)
    }
}

// ---- ambiente: laços de 6 s (as ondas lentas têm períodos que dividem 6, então a parte regular fecha sozinha)

private fun ambiente(id: String): FloatArray {
    val a = Banda(1.5); val lenta = Baixa(); val alta = Baixa()
    val sorteio = Random(70)
    val bolhas = List(40) { Triple(sorteio.nextDouble(0.0, 6.5), sorteio.nextDouble(110.0, 330.0), sorteio.nextDouble(0.04, 0.11)) }
    return when (id) {
        // folhas e vento em rajadas: a faixa do vento passeia entre 250 e 750 Hz, e as folhas chiam por cima
        "vento" -> gerarLaco(6.0, 71) { t, r ->
            val x = r.proximo()
            val rajada = 0.55 + 0.45 * sin(2 * PI * t / 6 + 1)
            a.passo(x, 500 + 250 * sin(2 * PI * t / 3)) * 2.2 * rajada + lenta.passo(x, 140.0) * 1.2 +
                (x - alta.passo(x, 2800.0)) * 0.22 * (0.5 + 0.5 * sin(2 * PI * t / 2 + 2)).pow(2)
        }
        // fornalha: ronco grave, bolhas estourando com tom subindo e estalos de brasa
        "borbulhar" -> gerarLaco(6.0, 72) { t, r ->
            val x = r.proximo()
            val estouros = bolhas.sumOf { (inicio, f, d) -> (t - inicio).let { u -> if (u < 0 || u > d * 2.2) 0.0 else sin(2 * PI * lerp(f, f * 3.2, u / d) * u) * cai(u, 38.0) } }
            lenta.passo(x, 90.0) * 3.0 * (0.7 + 0.3 * sin(2 * PI * t / 3)) + estouros * 0.9 + (if (abs(x) > 0.9985) (x - alta.passo(x, 2000.0)) * 4 else 0.0)
        }
        // cidade ao longe: trânsito que vai e vem, zumbido de rede elétrica e uma sirene bem distante
        "cidade" -> gerarLaco(6.0, 73) { t, r ->
            val x = r.proximo()
            val carros = lenta.passo(x, 220.0) * 3.0 * (0.55 + 0.25 * sin(2 * PI * t / 6 + 0.5) + 0.2 * sin(2 * PI * t / 2))
            val sirene = if (t in 3.0..5.2) sin(2 * PI * 800 * t - 120 * cos(2 * PI * t)) * 0.06 * sin(PI * (t - 3.0) / 2.2) else 0.0
            carros + a.passo(x, 1100.0) * 0.45 + sin(2 * PI * 100 * t) * 0.05 + sirene
        }
        // geleira: o uivo, uma faixa estreitíssima de ruído que sobe e desce, mais uma segunda voz uma quinta acima
        "uivo" -> {
            val voz1 = Banda(18.0); val voz2 = Banda(14.0)
            gerarLaco(6.0, 74) { t, r ->
                val x = r.proximo()
                val fc = 620 + 260 * sin(2 * PI * t / 6) + 110 * sin(2 * PI * t / 3 + 1)
                (voz1.passo(x, fc) * 5.0 + voz2.passo(x, fc * 1.5) * 2.5) * (0.5 + 0.5 * sin(2 * PI * t / 6 + 2)) + (x - alta.passo(x, 3000.0)) * 0.05
            }
        }
        // deserto: areia chiando em lufadas, grão fino por cima e um sopro grave
        "areia" -> gerarLaco(6.0, 75) { t, r ->
            val x = r.proximo()
            val lufada = (0.5 + 0.5 * sin(2 * PI * t / 6)).pow(1.5) * 0.8 + 0.2
            a.passo(x, 2600.0) * 2.4 * lufada + lenta.passo(x, 200.0) * 0.9 * lufada + (if (abs(x) > 0.992) (x - alta.passo(x, 5000.0)) * 2 else 0.0)
        }
        else -> error("ambiente sem som: $id")
    }
}
