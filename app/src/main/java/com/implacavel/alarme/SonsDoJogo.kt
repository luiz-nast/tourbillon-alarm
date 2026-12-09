// Os sons do jogo, sintetizados na hora (nenhum arquivo): cada um vira um AudioTrack estático de poucos milissegundos,
// no alto-falante e no volume de alarme, como os outros sons do app.
package com.implacavel.alarme

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

class SonsDoJogo(ctx: Context) {
    private val audio = ctx.getSystemService(AudioManager::class.java)

    private val tiro = faixa(0.14) { t, i -> (sin(2 * PI * (900 * t - 3000 * t * t)) * 0.6 + ruido(i) * 0.4) * exp(-t * 28) }
    private val acerto = faixa(0.07) { t, _ -> sin(2 * PI * 1500 * t) * exp(-t * 45) }
    private val morte = faixa(0.4) { t, i -> (sin(2 * PI * (420 * t - 700 * t * t)) * 0.7 + ruido(i) * 0.3) * exp(-t * 7) }
    private val dano = faixa(0.22) { t, i -> (sin(2 * PI * 110 * t) * 0.7 + ruido(i) * 0.3) * exp(-t * 11) }

    fun tiro() = tocar(tiro)
    fun acerto() = tocar(acerto)
    fun inimigoMorreu() = tocar(morte)
    fun dano() = tocar(dano)

    fun soltar() = listOf(tiro, acerto, morte, dano).forEach(AudioTrack::release)

    private fun ruido(i: Int) = Random(i).nextDouble(-1.0, 1.0)

    /** Uma faixa estática de [segundos], com [onda] (tempo em s, índice da amostra) valendo -1..1. */
    private fun faixa(segundos: Double, onda: (Double, Int) -> Double): AudioTrack {
        val amostras = ShortArray((TAXA * segundos).toInt()) { (onda(it.toDouble() / TAXA, it).coerceIn(-1.0, 1.0) * 0.8 * Short.MAX_VALUE).toInt().toShort() }
        val formato = AudioFormat.Builder().setSampleRate(TAXA).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()
        return AudioTrack.Builder()
            .setAudioAttributes(Sirene.ATRIBUTOS)
            .setAudioFormat(formato)
            .setBufferSizeInBytes(amostras.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
            .apply {
                write(amostras, 0, amostras.size)
                audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }?.let(::setPreferredDevice)
            }
    }

    /**
     * O ganho que deixa o som onde a voz está, em dB como os degraus do volume de alarme (a conta é a da Sirene): a voz toca
     * no degrau dela com o [ganhoEntreDegraus]; o stream de agora (o bipe da escada o sobe) pode estar em outro degrau.
     */
    private fun ganho(): Float {
        val maximo = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        val agora = audio.getStreamVolume(AudioManager.STREAM_ALARM).coerceAtLeast(1)
        val fracao = Ajustes.volumeDaVoz.value
        val voz = ceil(maximo * fracao - 0.001).toInt().coerceIn(1, maximo)
        if (Build.VERSION.SDK_INT >= 28) runCatching {
            val db = { d: Int -> audio.getStreamVolumeDb(AudioManager.STREAM_ALARM, d, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) }
            val dentro = if (voz > 1) ganhoEntreDegraus(maximo * fracao - (voz - 1), db(voz - 1), db(voz)) else 1f
            val ganho = 10.0.pow(((db(voz) - db(agora)) / 20).toDouble()).toFloat() * dentro
            if (ganho.isFinite()) return ganho.coerceAtMost(1f)
        }
        return (maximo * fracao / agora).coerceAtMost(1f)
    }

    /**
     * Toca [faixa] do começo, cortando a anterior. O ganho deixa o som no volume da voz do app ([Ajustes.volumeDaVoz]), nunca
     * acima: o volume de alarme de agora (o da voz, ou o que a pessoa pôs) já é parte dele.
     */
    private fun tocar(faixa: AudioTrack) {
        if (mudoPeloCabo) return
        faixa.setVolume(ganho())
        faixa.stop()
        faixa.reloadStaticData()
        faixa.play()
    }

    private companion object {
        const val TAXA = 22_050
    }
}
