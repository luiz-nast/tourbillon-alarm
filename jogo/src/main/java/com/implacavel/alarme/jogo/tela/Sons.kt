package com.implacavel.alarme.jogo.tela

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.implacavel.alarme.jogo.Evento
import com.implacavel.alarme.jogo.TipoDeEvento
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Os sons do jogo, sintetizados na hora (nenhum arquivo): cada um vira um AudioTrack estático de poucos milissegundos.
 * Só os quatro da base; a fatia dos sons dá um timbre por arma e por bicho.
 */
class Sons {
    private val tiro = faixa(0.14) { t, i -> (sin(2 * PI * (900 * t - 3000 * t * t)) * 0.6 + ruido(i) * 0.4) * exp(-t * 28) }
    private val acerto = faixa(0.07) { t, _ -> sin(2 * PI * 1500 * t) * exp(-t * 45) }
    private val morte = faixa(0.4) { t, i -> (sin(2 * PI * (420 * t - 700 * t * t)) * 0.7 + ruido(i) * 0.3) * exp(-t * 7) }
    private val dano = faixa(0.22) { t, i -> (sin(2 * PI * 110 * t) * 0.7 + ruido(i) * 0.3) * exp(-t * 11) }

    fun tocar(e: Evento) = tocar(
        when (e.tipo) {
            TipoDeEvento.TIRO -> tiro
            TipoDeEvento.ACERTO -> acerto
            TipoDeEvento.BICHO_MORREU, TipoDeEvento.EXPLOSAO -> morte
            TipoDeEvento.DANO, TipoDeEvento.MORREU -> dano
            else -> null
        },
    )

    fun soltar() = listOf(tiro, acerto, morte, dano).forEach { it?.release() }

    private fun ruido(i: Int) = Random(i).nextDouble(-1.0, 1.0)

    /** Uma faixa estática de [segundos], com [onda] (tempo em s, índice da amostra) valendo -1..1; null se o áudio falhar (o jogo fica mudo, não cai). */
    private fun faixa(segundos: Double, onda: (Double, Int) -> Double): AudioTrack? = runCatching {
        val amostras = ShortArray((TAXA * segundos).toInt()) { (onda(it.toDouble() / TAXA, it).coerceIn(-1.0, 1.0) * 0.8 * Short.MAX_VALUE).toInt().toShort() }
        AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(TAXA).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(amostras.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
            .also { it.write(amostras, 0, amostras.size) }
    }.getOrNull()

    /** Toca [faixa] do começo, cortando a anterior. */
    private fun tocar(faixa: AudioTrack?) {
        if (faixa == null) return
        runCatching { // o audioserver pode cair: sem som, e não sem processo
            faixa.stop()
            faixa.reloadStaticData()
            faixa.play()
        }
    }

    private companion object {
        const val TAXA = 22_050
    }
}
