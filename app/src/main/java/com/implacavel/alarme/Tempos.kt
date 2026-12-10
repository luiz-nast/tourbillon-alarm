// O volume da música dos despertadores, escolhido pelo dono na tela principal ("More" › Settings) e guardado em
// [Ajustes.tempos]. Quando um alarme toca, a foto dele ([EmAndamento.tempos]) leva uma cópia: mexer nos ajustes com o
// alarme tocando não muda a subida em andamento. Quanto cada etapa pede está na corrente do alarme (Corrente.kt); os
// botões de teste têm tempos curtos fixos (veja [meta]) e a subida de volume de sempre. Sem o Android (fora o JSON),
// testado em TemposTest.
package com.implacavel.alarme

import org.json.JSONObject

/** O que o dono ajusta, com os valores de começo: a música sobe de [volumeInicio] a [volumeFim] do volume de alarme do celular ([Subida], em 30 s). */
data class Tempos(
    val volumeInicio: Float = SUBIDA_ALARME.inicio,
    val volumeFim: Float = SUBIDA_ALARME.fim,
) {
    /** A subida da música do alarme com este volume. */
    val subida: Subida get() = Subida(volumeInicio, volumeFim, SUBIDA_ALARME.ms)

    fun paraJson(): JSONObject = JSONObject()
        .put("volumeInicio", volumeInicio.toDouble())
        .put("volumeFim", volumeFim.toDouble())

    companion object {
        /** De um JSON gravado (ou das prefs, que guardam mais chaves); o que faltar vem do padrão, e tudo entra nas faixas ([ajustado]). */
        fun deJson(o: JSONObject): Tempos {
            val p = TEMPOS_PADRAO
            return Tempos(
                volumeInicio = o.optDouble("volumeInicio", p.volumeInicio.toDouble()).toFloat(),
                volumeFim = o.optDouble("volumeFim", p.volumeFim.toDouble()).toFloat(),
            ).ajustado()
        }
    }

    /** Tudo dentro da faixa (uma gravação velha ou torta não quebra nada); o fim do volume nunca abaixo do início. */
    fun ajustado(): Tempos {
        val inicio = volumeInicio.coerceIn(VOLUME_DA_MUSICA.start, VOLUME_DA_MUSICA.endInclusive)
        return Tempos(volumeInicio = inicio, volumeFim = volumeFim.coerceIn(inicio, VOLUME_DA_MUSICA.endInclusive))
    }
}

/** Os tempos de quem nunca mexeu nos ajustes. */
val TEMPOS_PADRAO = Tempos()

/** A faixa do volume da música (as pontas do controle da tela). */
val VOLUME_DA_MUSICA = 0.05f..1f

/** O controle de volume anda de 5 em 5%. */
const val PASSO_DO_VOLUME = 0.05f

fun minutos(min: Int): Long = min * 60_000L
