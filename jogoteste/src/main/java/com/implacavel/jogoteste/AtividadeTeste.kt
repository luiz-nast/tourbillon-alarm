package com.implacavel.jogoteste

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.WindowManager
import com.implacavel.alarme.jogo.ARMAS
import com.implacavel.alarme.jogo.Bicho
import com.implacavel.alarme.jogo.Dificuldade
import com.implacavel.alarme.jogo.Partida
import com.implacavel.alarme.jogo.RASTEJO
import com.implacavel.alarme.jogo.tela.TelaDoJogoNova

/**
 * Abre direto um mapa do `:jogo` em tela cheia e em paisagem. Extras do `am start`: `--es mapa <id>` (padrão `exemplo`),
 * `--ei meta N` (padrão 70), `--es dificuldade EASY|NORMAL|HARD`, `--ez piloto true` (o bot joga), `--es arma <id>` (começa com ela na mão), `--ez atirar true` (segura o tiro), `--ei congelar MS` (congela o jogo MS depois do 1º tiro, para o print), `--ez alvos true` (4 bichos parados à frente) e `--ei segundos N` (fecha
 * sozinho). Loga em `JogoTeste` os quadros por segundo a cada 5 s e, ao fechar, as métricas da partida.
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
            intent.getStringExtra("arma")?.let { id -> pedir { it.receber(ARMAS.first { a -> a.id == id }) } }
            if (intent.getBooleanExtra("alvos", false)) pedir { cercar(it) }
            val atirar = intent.getBooleanExtra("atirar", false)
            val congelarMs = intent.getIntExtra("congelar", -1)
            if (atirar || congelarMs >= 0) entradaDeTeste = { p, e ->
                if (congelarMs >= 0 && p.desdeOTiro < 1.0 && p.desdeOTiro * 1000 >= congelarMs) congelado = true
                e.copy(atirar = e.atirar || atirar)
            }
        }
        setContentView(tela)
        intent.getIntExtra("segundos", 0).takeIf { it > 0 }?.let { tela.postDelayed({ finish() }, it * 1000L) }
    }

    /** Quatro bichos parados à frente e vida sem fim, para ver o leque, a fila furada e o salto do raio. */
    private fun cercar(p: Partida) {
        p.jogador.vida = 1e9
        listOf(3.0 to 0.0, 4.5 to 0.9, 5.5 to -0.8, 7.0 to 0.3).forEach { (dx, dy) ->
            Bicho(RASTEJO, p.jogador.x + dx, p.jogador.y + dy).also { it.vida = 99; p.bichos += it; p.estados.atordoar(it, 999.0) }
        }
    }

    override fun onDestroy() {
        Log.i(TAG, "Métricas: ${tela.encerrar()}")
        super.onDestroy()
    }

    private companion object {
        const val TAG = "JogoTeste"
    }
}
