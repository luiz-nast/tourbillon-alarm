// A ligação do app com o jogo ([TelaDoJogoNova], do módulo :jogo): paisagem, barras do sistema escondidas e o que o serviço recebe
// (as mortes de tudo e se o jogador anda, [AlarmeService.jogou]). O desenho, os controles e o HUD são do :jogo.
package com.implacavel.alarme

import android.content.pm.ActivityInfo
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.implacavel.alarme.jogo.Mapa
import com.implacavel.alarme.jogo.tela.TelaDoJogoNova

/** Só pelo cabo ([BalancoPeloCabo]): o jogo joga sozinho (mira no inimigo mais perto e atira), pra testar sem mãos. */
@Volatile var pilotoDeTeste = false

/** Só pelo cabo ([BalancoPeloCabo]): o id do mapa do teste, no lugar do ajuste "Game map". Some em 10 min ou no fim do alarme. */
@Volatile var mapaPeloCabo: String? = null

/**
 * O mapa de uma etapa Game: o [salvo] (a partida que já estava, na retomada ou na volta da música) ou, num alarme de teste, o que o
 * [escolhaDeTeste] (cabo ou ajuste) pede; senão o [sortear]. Id que não existe é ignorado. Um alarme de verdade nunca chama [escolhaDeTeste].
 */
fun mapaDaEtapa(salvo: String?, deTeste: Boolean, escolhaDeTeste: () -> String?, sortear: () -> String): String =
    listOfNotNull(salvo, if (deTeste) escolhaDeTeste() else null).firstOrNull { it in Mapa.sorteaveis } ?: sortear()

/** A etapa Game: o jogo em tela cheia e em paisagem, com as barras do sistema escondidas; o que era antes volta ao sair. */
@Composable
fun EtapaJogo(partida: Partida) {
    val atividade = LocalActivity.current
    DisposableEffect(atividade) {
        atividade?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val barras = atividade?.let { WindowCompat.getInsetsController(it.window, it.window.decorView) }
        barras?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        barras?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            barras?.show(WindowInsetsCompat.Type.systemBars())
            atividade?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    val total = AlarmeService.tocando.value?.corrente?.size ?: (partida.etapa + 1)
    AndroidView(
        factory = { ctx ->
            TelaDoJogoNova(ctx, partida.mortes, partida.meta, partida.mapa, etapa = if (total > 1) "Step ${partida.etapa + 1} of $total" else null) { mortes, andando ->
                AlarmeService.jogou(ctx, partida.etapa, mortes, andando)
            }.apply { piloto = pilotoDeTeste }
        },
        modifier = Modifier.fillMaxSize(),
    )
}
