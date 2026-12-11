package com.implacavel.alarme.jogo.tela

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

/**
 * A saída de áudio: um AudioTrack em fluxo que uma thread alimenta com o que a [Misturador] mistura (estéreo, blocos de ~23 ms).
 * Usa USAGE_GAME, no volume de mídia do aparelho (o bipe do alarme é do serviço e não passa por aqui). Se o áudio falhar, o jogo
 * fica mudo, não cai.
 */
class Saida(private val mesa: Misturador) {
    private val faixa: AudioTrack? = runCatching {
        AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(TAXA).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
            .setBufferSizeInBytes(maxOf(AudioTrack.getMinBufferSize(TAXA, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT), BLOCO * 4 * 3))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }.getOrNull()

    @Volatile var mudo = false
    @Volatile private var viva = true
    private val thread = Thread(::laco, "som").apply { isDaemon = true }

    init {
        if (faixa != null) thread.start()
    }

    private fun laco() {
        val bloco = ShortArray(BLOCO * 2)
        runCatching { // o audioserver pode cair: sem som, e não sem processo
            faixa!!.play()
            while (viva) {
                mesa.misturar(bloco, BLOCO)
                if (mudo) bloco.fill(0)
                if (faixa.write(bloco, 0, bloco.size) < 0) break
            }
        }
    }

    /** A tela saiu da frente: para de tocar (a thread espera no buffer cheio). */
    fun pausar() { runCatching { faixa?.pause() } }

    fun retomar() { runCatching { faixa?.play() } }

    fun soltar() {
        viva = false
        runCatching { faixa?.stop() }
        runCatching { thread.join(300) }
        runCatching { faixa?.release() }
    }

    private companion object {
        const val BLOCO = 512
    }
}
