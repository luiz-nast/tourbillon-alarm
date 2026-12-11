package com.implacavel.alarme

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.content.edit
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Agenda e cancela disparos no AlarmManager do Android, que roda fora do app: um disparo acontece
 * mesmo com o app fechado, caído ou travado. São dois tipos de broadcast pro [AlarmeReceiver]:
 * - DISPARAR: a próxima ocorrência de cada alarme (e o botão de teste), um por id;
 * - RETOMAR: a rede de segurança do alarme em andamento ([Ajustes.emAndamento]). Enquanto ele
 *   toca, o [AlarmeService] empurra a retomada pra frente a cada poucos segundos; se o app
 *   morrer, ela dispara e o alarme volta sozinho. Só é cancelada quando a missão é cumprida.
 */
object Agendador {
    const val ACAO_DISPARAR = "com.implacavel.alarme.DISPARAR"
    const val ACAO_RETOMAR = "com.implacavel.alarme.RETOMAR"
    const val EXTRA_ID = "id"
    const val EXTRA_ATIVIDADE = "atividade"
    const val EXTRA_DIRETO = "direto"

    /** Enquanto o alarme toca, a retomada fica sempre este tanto à frente: se o app morrer, ele volta em até 10 s. */
    const val RETOMADA_MS = 10_000L

    /**
     * Segunda retomada, mais adiante: se o app travar (em vez de cair), a primeira chega com ele
     * travado e se perde quando o Android o encerra; esta chega com o app já reiniciado.
     */
    private const val RESERVA_MS = 90_000L

    /**
     * Até quanto tempo depois da hora um despertador perdido (o celular estava desligado) ainda toca quando o celular
     * volta. 12 h: o relógio toca sem parar até a batida da missão do Turbilhão voltar, e com o celular desligado na hora
     * do despertador nenhuma batida nova chegaria; tocar o perdido é o que a traz de volta (Veyron/docs/RELOGIO_IMPLACAVEL.md,
     * D4). Passado isso, acordar já não serve pra nada.
     */
    const val JANELA_PERDIDO_MS = 12 * 60 * 60_000L

    /** O despertador perdido toca daqui a este tempo: o suficiente pro boot assentar, e ainda pelo mesmo caminho do alarme normal. */
    private const val PERDIDO_TOCA_EM_MS = 2_000L

    /** Agenda a próxima ocorrência (ou a cancela, se o alarme estiver desligado). Retorna quando vai tocar. */
    fun agendar(ctx: Context, alarme: Alarme): ZonedDateTime? {
        if (!alarme.ativo) {
            cancelar(ctx, alarme.id)
            return null
        }
        val quando = alarme.proximoDisparo(ZonedDateTime.now())
        val millis = quando.toInstant().toEpochMilli()
        // A hora guardada vai antes de armar: se o processo cair no meio, sobra uma hora futura, nunca uma velha que tocaria em dobro
        if (!alarme.deTeste) guardarArmado(ctx, alarme.id, millis)
        agendarEm(ctx, millis, disparo(ctx, alarme.id))
        if (!alarme.deTeste) AvisoAoChiron.despertador(ctx, alarme.id, millis, alarme.nome)
        return quando
    }

    /**
     * Passou da hora em que o despertador foi armado ([armadoPara], epoch em ms; 0 = não há) por no máximo [JANELA_PERDIDO_MS]?
     * Pelo AlarmManager ele já teria tocado, então só sobra por ele ter sumido (o celular desligado, ou o "Forçar parada").
     */
    fun perdido(armadoPara: Long, agora: Long): Boolean =
        armadoPara > 0 && armadoPara <= agora && agora - armadoPara <= JANELA_PERDIDO_MS

    /** Botão de teste: toca o alarme de teste ([Alarme.teste]) daqui a [segundos], com a corrente do dono ou só a [atividade] (o botão de um toque). */
    fun agendarTeste(ctx: Context, segundos: Int, atividade: Atividade? = null, direto: Boolean = false) {
        agendarEm(ctx, System.currentTimeMillis() + segundos * 1_000L, disparo(ctx, Alarme.ID_TESTE, atividade, direto))
    }

    /** O teste dos Ajustes: com "Ring first" ligado, toca em 10 s; desligado, a atividade abre logo, [direto] (o Android não agenda um alarme a menos de uns 5 s: na prática, uns 5 s). */
    fun agendarTesteDoDono(ctx: Context, atividade: Atividade? = null) {
        val (segundos, direto) = planoDoTeste(Ajustes.tocarAntes.value)
        agendarTeste(ctx, segundos, atividade, direto)
    }

    /** Os segundos até o teste e se ele abre direto: a chave ligada ([tocarAntes]) é o teste de sempre (10 s, toca), desligada é o mais cedo que o Android deixa (pede 1 s, vem em uns 5 s) e direto. */
    fun planoDoTeste(tocarAntes: Boolean): Pair<Int, Boolean> = if (tocarAntes) 10 to false else 1 to true

    fun cancelar(ctx: Context, id: Int) {
        alarmManager(ctx).cancel(disparo(ctx, id))
        guardarArmado(ctx, id, null)
        AvisoAoChiron.despertador(ctx, id, 0, "")
    }

    /** Arma (ou empurra pra frente) a retomada do alarme em andamento, daqui a [ms]. O Android arredonda pra no mínimo uns 5 s. */
    fun agendarRetomada(ctx: Context, ms: Long = RETOMADA_MS) {
        val agora = System.currentTimeMillis()
        agendarEm(ctx, agora + ms, retomada(ctx, reserva = false))
        agendarEm(ctx, agora + ms + RESERVA_MS, retomada(ctx, reserva = true))
    }

    /** Missão cumprida: não há mais o que retomar. */
    fun cancelarRetomada(ctx: Context) {
        alarmManager(ctx).cancel(retomada(ctx, reserva = false))
        alarmManager(ctx).cancel(retomada(ctx, reserva = true))
        AvisoAoChiron.missaoAcabou(ctx)
    }

    /**
     * Refaz os disparos a partir do que está salvo. Chamado pelo [BootReceiver] (reiniciar o celular
     * apaga tudo) e ao abrir o app (o "Forçar parada" também apaga). A retomada é refeita pelo [App].
     *
     * O despertador ativo que devia ter tocado há até [JANELA_PERDIDO_MS] ([perdido]) toca agora: rearma o mesmo DISPARAR
     * daqui a 2 s, sem passar pelo [agendar]. Quando ele chegar, o [AlarmeReceiver] arma a próxima ocorrência (ou desliga o
     * alarme de uma vez só), e é aí que a hora guardada muda: até lá ela continua velha, então um segundo reagendamento
     * nesses 2 s só empurra o mesmo DISPARAR (mesmo PendingIntent), sem tocar em dobro.
     */
    fun reagendarTodos(ctx: Context) {
        val agora = System.currentTimeMillis()
        Alarmes.lista.value.forEach {
            val armado = armados(ctx).getLong(it.id.toString(), 0)
            if (it.ativo && !it.deTeste && perdido(armado, agora)) {
                val hora = Instant.ofEpochMilli(armado).atZone(ZoneId.systemDefault()).toLocalTime()
                Log.i(TAG, "Despertador ${it.id} perdido (o celular estava desligado às ${hhmm(hora)}): tocando agora")
                agendarEm(ctx, agora + PERDIDO_TOCA_EM_MS, disparo(ctx, it.id))
            } else {
                agendar(ctx, it)
            }
        }
    }

    /** A hora (epoch em ms) em que cada despertador foi armado, por id; sem ela [reagendarTodos] não sabe que um se perdeu. Teste não entra. */
    private fun armados(ctx: Context) = ctx.prefsProtegidas("armados")

    /** Guarda a hora armada de [id], ou a apaga com null. commit e não apply: o receiver pode ser encerrado logo em seguida. */
    private fun guardarArmado(ctx: Context, id: Int, millis: Long?) = armados(ctx).edit(commit = true) {
        if (millis == null) remove(id.toString()) else putLong(id.toString(), millis)
    }

    private fun agendarEm(ctx: Context, quando: Long, pi: PendingIntent) {
        val am = alarmManager(ctx)
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
            // setAlarmClock: o agendamento mais forte do Android. Ignora a economia de bateria (Doze),
            // libera o início do serviço em segundo plano e mostra o ícone de despertador na barra.
            val abrirApp = PendingIntent.getActivity(
                ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
            )
            am.setAlarmClock(AlarmManager.AlarmClockInfo(quando, abrirApp), pi)
        } else {
            // Sem permissão de alarme exato (só acontece no Android 12): melhor atrasar do que não tocar
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quando, pi)
        }
    }

    /**
     * Código id * 2, o mesmo das versões anteriores: atualizar o app substitui os agendamentos antigos em vez de duplicar.
     */
    private fun disparo(ctx: Context, id: Int, atividade: Atividade? = null, direto: Boolean = false): PendingIntent {
        val intent = Intent(ctx, AlarmeReceiver::class.java).setAction(ACAO_DISPARAR).putExtra(EXTRA_ID, id).putExtra(EXTRA_ATIVIDADE, atividade?.name).putExtra(EXTRA_DIRETO, direto)
        return PendingIntent.getBroadcast(ctx, id * 2, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun retomada(ctx: Context, reserva: Boolean): PendingIntent {
        val intent = Intent(ctx, AlarmeReceiver::class.java).setAction(ACAO_RETOMAR)
        return PendingIntent.getBroadcast(ctx, if (reserva) 1 else 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun alarmManager(ctx: Context) = ctx.getSystemService(AlarmManager::class.java)
}
