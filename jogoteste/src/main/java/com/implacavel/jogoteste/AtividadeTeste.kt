package com.implacavel.jogoteste

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.WindowManager
import com.implacavel.alarme.jogo.Bicho
import com.implacavel.alarme.jogo.Dificuldade
import com.implacavel.alarme.jogo.Entrada
import com.implacavel.alarme.jogo.Partida
import com.implacavel.alarme.jogo.RASTEJO
import com.implacavel.alarme.jogo.tela.TelaDoJogoNova
import kotlin.math.cos
import kotlin.math.sin

/**
 * Abre direto um mapa do `:jogo` em tela cheia e em paisagem. Extras do `am start`: `--es mapa <id>` (padrão `exemplo`),
 * `--ei meta N` (padrão 70), `--es dificuldade EASY|NORMAL|HARD`, `--ez piloto true` (o bot joga), `--es em x,y,angulo`
 * (onde o jogador nasce, ângulo em radianos), `--ei segundos N` (fecha sozinho) e `--es cena vidro|flash|impacto|dano|gosma`: uma cena
 * parada no quadro certo, para o print (espera 0,8 s, atira ou leva dano e congela: `vidro` atira numa janela com um bicho 5 células atrás, e para com os cacos no ar;
 * `flash` atira num bicho 3 células à frente, no quadro do tiro; `impacto` atira na parede à frente; `dano` leva 20 de dano e para com o vermelho nas bordas;
 * `gosma` atira num bicho 3 células à frente até ele morrer e para com a gosma no ar). O mapa `bairro` (de `jogoteste/.../resources/mapas`)
 * é uma vitrine do motor: casas com teto, telhado e janelas, rua com faixa e zebra. Loga em `JogoTeste` os quadros por segundo a cada 5 s e, ao fechar, as métricas da partida.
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
            intent.getStringExtra("cena")?.let { roteiro = roteiroDa(it) }
            intent.getStringExtra("em")?.split(",")?.map { it.toDouble() }?.let { (x, y, angulo) -> posicionar(x, y, angulo) }
        }
        setContentView(tela)
        intent.getIntExtra("segundos", 0).takeIf { it > 0 }?.let { tela.postDelayed({ finish() }, it * 1000L) }
    }

    /** O gancho da cena [cena] (ver acima): devolve a entrada de cada quadro e, quando a cena está no ponto do print, nulo (congela). */
    private fun roteiroDa(cena: String): (Partida) -> Entrada? {
        var inicio = 0L
        var agiu = false
        var morte = 0L
        return { p ->
            if (inicio == 0L) inicio = System.nanoTime()
            when {
                System.nanoTime() - inicio < 800_000_000L -> Entrada()
                !agiu -> {
                    agiu = true
                    val j = p.jogador
                    val distancia = if (cena == "vidro") 5.0 else 3.0
                    when (cena) {
                        "dano" -> p.ferir(20.0)
                        "vidro", "flash", "gosma" -> p.bichos += Bicho(RASTEJO, j.x + cos(j.angulo) * distancia, j.y + sin(j.angulo) * distancia)
                    }
                    Entrada(atirar = cena != "dano")
                }
                cena == "gosma" -> {
                    if (p.bichos.isNotEmpty()) Entrada(atirar = true)
                    else if (morte == 0L) { morte = System.nanoTime(); Entrada() }
                    else if (System.nanoTime() - morte > 120_000_000L) null else Entrada()
                }
                noPonto(cena, p) -> null
                else -> Entrada()
            }
        }
    }

    private fun noPonto(cena: String, p: Partida) = when (cena) {
        "vidro" -> p.vidroQuebrado.any { it } && p.desdeOTiro > 0.07 // os cacos no ar
        "impacto" -> p.desdeOTiro > 0.06 // as lascas no ar
        "flash" -> p.desdeOTiro < 0.02 // o quadro do tiro
        else -> true
    }

    override fun onDestroy() {
        Log.i(TAG, "Métricas: ${tela.encerrar()}")
        super.onDestroy()
    }

    private companion object {
        const val TAG = "JogoTeste"
    }
}
