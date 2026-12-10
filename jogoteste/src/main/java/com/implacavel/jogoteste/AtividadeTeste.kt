package com.implacavel.jogoteste

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.WindowManager
import com.implacavel.alarme.jogo.Dificuldade
import com.implacavel.alarme.jogo.tela.TelaDoJogoNova

/**
 * Abre direto um mapa do `:jogo` em tela cheia e em paisagem. Extras do `am start`: `--es mapa <id>` (padrão `exemplo`),
 * `--ei meta N` (padrão 70), `--es dificuldade EASY|NORMAL|HARD`, `--ez piloto true` (o bot joga), `--ez dirigir true` (e o bot dirige), `--ef x`/`--ef y`/`--ef graus` (onde o jogador nasce e para onde olha), `--ef vida F` (os veículos nascem com a fração F da vida) e `--ei segundos N` (fecha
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
        val antes = System.nanoTime()
        tela = TelaDoJogoNova(this, 0, intent.getIntExtra("meta", 70), intent.getStringExtra("mapa") ?: "exemplo") { _, _ -> }.apply {
            tag = TAG
            piloto = intent.getBooleanExtra("piloto", false)
            pilotoDirige = intent.getBooleanExtra("dirigir", false)
            dificuldade = Dificuldade.valueOf(intent.getStringExtra("dificuldade") ?: "NORMAL")
            if (intent.hasExtra("x")) posicionar(intent.getFloatExtra("x", 0f).toDouble(), intent.getFloatExtra("y", 0f).toDouble(), intent.getFloatExtra("graus", 0f).toDouble())
            if (intent.hasExtra("vida")) avariarVeiculos(intent.getFloatExtra("vida", 1f).toDouble())
        }
        Log.i(TAG, "Partida montada em ${(System.nanoTime() - antes) / 1_000_000} ms")
        setContentView(tela)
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
