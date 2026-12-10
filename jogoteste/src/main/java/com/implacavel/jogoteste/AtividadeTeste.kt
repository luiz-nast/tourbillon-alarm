package com.implacavel.jogoteste

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.WindowManager
import com.implacavel.alarme.jogo.Bicho
import com.implacavel.alarme.jogo.Dificuldade
import com.implacavel.alarme.jogo.Fase
import com.implacavel.alarme.jogo.TEMAS
import com.implacavel.alarme.jogo.tela.TelaDoJogoNova

/**
 * Abre direto um mapa do `:jogo` em tela cheia e em paisagem. Extras do `am start`: `--es mapa <id>` (padrão `exemplo`),
 * `--ei meta N` (padrão 70), `--es dificuldade EASY|NORMAL|HARD`, `--ez piloto true` (o bot joga), `--ei segundos N` (fecha
 * sozinho) e `--es bicho <id>` (só nasce esse tipo, já com `--ei n N` na frente, padrão 3, o primeiro a `--ei dist N` células, padrão 7, e `--ei lado N` células de lado
 * (fora da mira, para o auto-fire do EASY não os matar);
 * `--ez elite true` faz o último elite, `--ez aviso true` já os põe em aviso e `--ef congelar S` para o jogo quando o primeiro bicho chega a S segundos de idade, para a foto). Loga em `JogoTeste` os quadros por segundo a cada 5 s e, ao fechar, as métricas da partida.
 */
class AtividadeTeste : Activity() {
    private lateinit var tela: TelaDoJogoNova

    override fun onCreate(estado: Bundle?) {
        super.onCreate(estado)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 28) window.attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        tela = TelaDoJogoNova(this, 0, intent.getIntExtra("meta", 70), intent.getStringExtra("mapa") ?: "exemplo") { _, _ -> }.apply {
            tag = TAG
            piloto = intent.getBooleanExtra("piloto", false)
            dificuldade = Dificuldade.valueOf(intent.getStringExtra("dificuldade") ?: "NORMAL")
        }
        intent.getStringExtra("bicho")?.let { id ->
            val tipo = TEMAS.flatMap { it.bichos + it.chefe }.first { it.id == id }
            val n = intent.getIntExtra("n", 3)
            val dist = intent.getIntExtra("dist", 7)
            val lado = intent.getIntExtra("lado", 0)
            with(tela.partida) {
                bichosDoTema = listOf(tipo)
                repeat(n) {
                    val b = Bicho(tipo, jogador.x + dist + it * 2.5, jogador.y + lado + (it - (n - 1) / 2.0) * 1.6, elite = it == n - 1 && intent.getBooleanExtra("elite", false))
                    if (intent.getBooleanExtra("aviso", false)) b.fase = Fase.AVISO
                    bichos += b
                }
            }
        }
        setContentView(tela)
        intent.getFloatExtra("congelar", 0f).takeIf { it > 0 }?.let { segundos ->
            // Para o laço (a última imagem fica na tela) quando o primeiro bicho, vivo ou caindo, chega à idade pedida: a foto sai igual toda vez.
            val vigia = object : Runnable {
                override fun run() {
                    val b = (tela.partida.bichos + tela.partida.mortos).firstOrNull()
                    if (b != null && b.idade + (if (b.fase == Fase.MORRENDO) b.tempo else 0.0) >= segundos) tela.encerrar() else tela.postDelayed(this, 5)
                }
            }
            tela.post(vigia)
        }
        intent.getIntExtra("segundos", 0).takeIf { it > 0 }?.let { tela.postDelayed({ finish() }, it * 1000L) }
    }

    override fun onDestroy() {
        Log.i(TAG, "Métricas: ${tela.encerrar()}")
        super.onDestroy()
    }

    private companion object {
        const val TAG = "JogoTeste"
    }
}
