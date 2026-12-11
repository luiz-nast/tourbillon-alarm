// Um balanço de mentira, só pelo cabo (permissão DUMP, como o PararPeloCabo): pra ver a escada de bipes descer sem
// sacudir o celular. Soma ao acelerômetro de verdade uma onda de 3 vezes por segundo desta amplitude (m/s²); some
// sozinho depois dos segundos pedidos (no máximo 60). Só vale com uma atividade rodando (o acelerômetro só fica ligado
// nela), e a escada desce um degrau a cada 3 s, sem tocar:
//   adb shell am broadcast -n com.implacavel.alarme/.BalancoPeloCabo --ef amplitude 25 --ei segundos 10
// Com o celular travado, sem os botões de teste à mão, --ez tocar true toca o teste de corrente que o dono montou nos ajustes daqui a 5 s; com
// --ez mudo true, sem som e sem vibrar (o mudo e o piloto somem no fim do alarme ou em 10 min, o que vier antes). --ez stop true
// é o STOP dito, pra quem não pode falar perto do celular. --ez piloto true (ou false) liga o piloto do jogo: ele mira no inimigo
// mais perto e atira sozinho, pra testar a etapa Game sem mãos (os controles de toque saem pelo `adb shell input`). --es mapa <id>
// (floresta, fornalha, cidade, geleira ou deserto) escolhe o mapa dos testes com Game no lugar do ajuste "Game map", sem mexer nele; some
// como o piloto, e um id que não existe é ignorado (com um aviso no log). Piloto, mapa e --ez tocar true podem vir no mesmo broadcast.
package com.implacavel.alarme

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.implacavel.alarme.jogo.Mapa

class BalancoPeloCabo : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.getBooleanExtra("stop", false)) return AlarmeService.silenciar(ctx)
        val tocar = intent.getBooleanExtra("tocar", false)
        if (intent.hasExtra("piloto")) {
            pilotoDeTeste = intent.getBooleanExtra("piloto", false)
            principal.reagendar(fimDoPiloto, MUDO_MAX_MS) // o piloto não pode sobrar até um alarme de verdade
            Log.w(TAG, "Pelo cabo: piloto do jogo ${if (pilotoDeTeste) "ligado" else "desligado"}")
        }
        if (intent.hasExtra("mapa")) {
            val id = intent.getStringExtra("mapa")
            if (id in Mapa.ids) {
                mapaPeloCabo = id
                principal.reagendar(fimDoMapa, MUDO_MAX_MS)
                Log.w(TAG, "Pelo cabo: mapa $id no próximo teste")
            } else {
                Log.w(TAG, "Pelo cabo: o mapa '$id' não existe, ignorado (os de verdade: ${Mapa.ids.joinToString()})")
            }
        }
        if (tocar) {
            mudoPeloCabo = intent.getBooleanExtra("mudo", false)
            principal.reagendar(fimDoMudo, MUDO_MAX_MS)
            return Agendador.agendarTeste(ctx, 5)
        }
        if (intent.hasExtra("piloto") || intent.hasExtra("mapa")) return
        balancoDeTeste = intent.getFloatExtra("amplitude", 0f)
        val segundos = intent.getIntExtra("segundos", 10).coerceIn(1, 60)
        Log.w(TAG, "Pelo cabo: balanço de mentira de $balancoDeTeste m/s² por $segundos s")
        principal.reagendar(fimDoBalanco, segundos * 1000L) // um balanço novo troca o anterior, e o prazo é o dele
    }

    private companion object {
        val principal = Handler(Looper.getMainLooper())
        val fimDoBalanco = Runnable { balancoDeTeste = 0f }
        val fimDoMudo = Runnable { mudoPeloCabo = false }
        val fimDoPiloto = Runnable { pilotoDeTeste = false }
        val fimDoMapa = Runnable { mapaPeloCabo = null }
        const val MUDO_MAX_MS = 10 * 60_000L
    }
}
