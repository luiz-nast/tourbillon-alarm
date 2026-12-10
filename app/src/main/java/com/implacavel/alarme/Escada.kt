// A escada de bipes única das cinco atividades: parado sobe, fazendo zera, sacudindo desce. Funções puras, testadas em EscadaTest.
package com.implacavel.alarme

import kotlin.math.roundToInt

/** Sem fazer a atividade por esse tempo (menos de 60 s), vem o bipe do degrau 1, o mais fraco. */
const val PARADO_PARA_BIPE_MS = 20_000L

/** Do degrau 1 em diante, um bipe a cada tanto, um degrau acima a cada bipe. */
const val ENTRE_BIPES_MS = 3_000L

/** O último degrau é o máximo: parado nele, o bipe continua nele até a pessoa fazer a atividade. */
const val DEGRAUS_DA_ESCADA = 7

/** Sacudindo forte, a escada desce um degrau a cada tanto, até 0, sem bipe. */
const val DESCIDA_SACUDINDO_MS = 3_000L

/**
 * Onde a escada está. [marco] é o instante de onde a próxima espera conta (o último bipe, a última descida ou o começo
 * da contagem); [visto] é o último tique, pra a contagem recomeçar dele quando a pessoa para de sacudir.
 */
data class Escada(val degrau: Int, val marco: Long, val visto: Long, val sacudia: Boolean) {
    companion object {
        /** A escada no degrau 0, com a contagem começando em [agora]. */
        fun desde(agora: Long) = Escada(0, agora, agora, false)
    }
}

/** O novo estado e o degrau (1..[DEGRAUS_DA_ESCADA]) do bipe que toca agora; null se não toca. */
data class Passo(val escada: Escada, val bipe: Int?)

/**
 * Um tique da escada. Fazer a atividade zera tudo (e vale mais que sacudir); sacudir cancela a contagem e desce um
 * degrau a cada [DESCIDA_SACUDINDO_MS]; senão sobe: o 1º bipe depois de [PARADO_PARA_BIPE_MS] no degrau 0, os outros
 * a cada [ENTRE_BIPES_MS]. O resultado só depende do instante, não de quantos tiques vieram antes: se o tique atrasa
 * e vários degraus vencem, o estado pula pra o certo e toca só o bipe do último.
 */
fun Escada.passo(agora: Long, fazendo: Boolean, sacudindo: Boolean): Passo {
    if (fazendo) return Passo(Escada.desde(agora), null)
    var d = degrau
    var m = marco
    if (sacudindo) {
        if (!sacudia) m = agora // começou a sacudir: a contagem de subir morre, a de descer começa
        while (d > 0 && agora - m >= DESCIDA_SACUDINDO_MS) { m += DESCIDA_SACUDINDO_MS; d-- }
        return Passo(Escada(d, m, agora, true), null)
    }
    if (sacudia) m = visto // parou de sacudir: a espera conta do último tique sacudindo
    var bipou = false
    while (true) {
        val espera = if (d == 0) PARADO_PARA_BIPE_MS else ENTRE_BIPES_MS
        if (agora - m < espera) break
        m += espera
        d = minOf(d + 1, DEGRAUS_DA_ESCADA)
        bipou = true
    }
    return Passo(Escada(d, m, agora, false), if (bipou) d else null)
}

/** O volume do bipe do [degrau] no celular: 1..[DEGRAUS_DA_ESCADA] vira 1..[maximo] passos do volume (sempre pelo menos 1). */
fun volumeDoDegrau(degrau: Int, maximo: Int): Int =
    (maximo * degrau.coerceIn(1, DEGRAUS_DA_ESCADA).toFloat() / DEGRAUS_DA_ESCADA).roundToInt().coerceAtLeast(1)

/** Quanto tempo o pop-up mostra a descida do sacudir antes de voltar ao degrau parado. */
const val AVISO_DA_DESCIDA_MS = 2_000L

/**
 * O que o pop-up da tela mostra: o [degrau] da escada (1..[DEGRAUS_DA_ESCADA]) e, nos 2 s depois de uma descida do
 * sacudir, o degrau de onde ela [deOnde] veio.
 */
data class AvisoDaEscada(val degrau: Int, val deOnde: Int? = null) {
    val texto = if (deOnde == null) "Beep level $degrau of $DEGRAUS_DA_ESCADA" else "Shake: level $degrau of $DEGRAUS_DA_ESCADA, down from $deOnde"
}

/** A descida que o pop-up mostra: o degrau de onde veio e até quando. Nova se este tique [depois] desceu sacudindo; senão fica a [descida] de antes. */
fun descidaApos(antes: Escada, depois: Escada, descida: Pair<Int, Long>?, agora: Long): Pair<Int, Long>? =
    if (depois.sacudia && depois.degrau < antes.degrau) antes.degrau to agora + AVISO_DA_DESCIDA_MS else descida

/** O degrau de onde a [descida] veio, se ainda vale em [agora]. */
fun deOndeDaDescida(descida: Pair<Int, Long>?, agora: Long): Int? = descida?.takeIf { agora < it.second }?.first

/** O aviso do [degrau] de agora ([deOnde]: o degrau de que o sacudir acabou de descer, se for o caso); null no degrau 0. */
fun avisoDoDegrau(degrau: Int, deOnde: Int?): AvisoDaEscada? = if (degrau <= 0) null else AvisoDaEscada(degrau.coerceAtMost(DEGRAUS_DA_ESCADA), deOnde)
