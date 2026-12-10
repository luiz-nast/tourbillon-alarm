package com.implacavel.alarme

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.util.Log

/**
 * Recebe os disparos do [Agendador]:
 * - DISPARAR: atualiza o alarme salvo, grava a foto do alarme em andamento, arma a retomada e põe
 *   o [AlarmeService] pra tocar;
 * - RETOMAR: se há alarme em andamento (o app morreu no meio dele), põe ele pra tocar de novo.
 */
class AlarmeReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            // Sem id, nenhum alarme
            Agendador.ACAO_DISPARAR -> disparar(ctx, intent.getIntExtra(Agendador.EXTRA_ID, Int.MIN_VALUE), intent.getStringExtra(Agendador.EXTRA_ATIVIDADE), intent.getBooleanExtra(Agendador.EXTRA_DIRETO, false))
            Agendador.ACAO_RETOMAR -> {
                val em = Ajustes.emAndamento ?: return // missão já cumprida: retomada velha
                Log.i(TAG, "Retomada: alarme ${em.alarme.id} estava em andamento")
                // Rearma antes de tocar: se o Android recusar o serviço em primeiro plano (a trava de tipo de FGS logo
                // depois do boot), o [AlarmeService.renovar] não chega a rodar e nada mais empurraria a retomada; assim
                // ela volta a cada ~10 s até o serviço firmar ou a missão acabar. emAndamento nulo já corta acima.
                Agendador.agendarRetomada(ctx)
                AlarmeService.tocar(ctx)
            }
        }
    }

    private fun disparar(ctx: Context, id: Int, atividade: String?, direto: Boolean) {
        Log.i(TAG, "Disparo recebido: alarme $id")
        val alarme = when (id) {
            Alarme.ID_TESTE -> Alarme.teste(
                atividade?.let { a -> listOf(Atividade.valueOf(a).let { Etapa(it, it.padrao) }) } ?: Ajustes.correnteDoTeste.value,
                direto,
            )
            else -> atualizarSalvo(ctx, id) ?: return
        }
        // Foto e rede de segurança antes do serviço: se o app cair daqui pra frente, o alarme volta.
        // Se outro alarme já está em andamento, os dois viram um (EmAndamento.juntar).
        // No meio da comemoração de outro alarme o volume está nos 40% dela: o de antes é o guardado
        val volume = Ajustes.volumeParaDevolver ?: ctx.getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_ALARM)
        val agora = System.currentTimeMillis()
        val musica = Sons.uriDoAlarme(alarme)
        val antes = Ajustes.emAndamento
        Ajustes.emAndamento = antes?.juntar(alarme, agora, musica, Ajustes.progresso) ?: EmAndamento(alarme, agora, musica, volume, Ajustes.tempos.value)
        // A corrente de outro alarme começa do começo: o progresso gravado era da outra ([juntar] mantém o desde dele)
        if (antes != null && Ajustes.emAndamento?.alarme?.id != antes.alarme.id) Ajustes.progresso = null
        Agendador.agendarRetomada(ctx)
        AlarmeService.tocar(ctx)
    }

    /** Alarme de uma vez só se desliga; repetido já agenda a próxima vez. Null se ele não deve tocar. */
    private fun atualizarSalvo(ctx: Context, id: Int): Alarme? {
        val alarme = Alarmes.buscar(id) ?: return null // excluído depois de agendado
        when {
            !alarme.ativo -> {
                Log.i(TAG, "Disparo ignorado: alarme $id foi desligado depois de agendado")
                return null
            }
            alarme.dias.isEmpty() -> Alarmes.salvar(alarme.copy(ativo = false))
            else -> Agendador.agendar(ctx, alarme)
        }
        return alarme
    }
}
