package com.implacavel.jogoteste

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.WindowManager
import com.implacavel.alarme.jogo.ARMAS
import com.implacavel.alarme.jogo.Altar
import com.implacavel.alarme.jogo.Bicho
import com.implacavel.alarme.jogo.Progressao
import com.implacavel.alarme.jogo.Dificuldade
import com.implacavel.alarme.jogo.Entrada
import com.implacavel.alarme.jogo.Partida
import com.implacavel.alarme.jogo.RASTEJO
import com.implacavel.alarme.jogo.Fase
import com.implacavel.alarme.jogo.Item
import com.implacavel.alarme.jogo.Jogador
import com.implacavel.alarme.jogo.TipoDeItem
import com.implacavel.alarme.jogo.objetoDe
import com.implacavel.alarme.jogo.TEMAS
import com.implacavel.alarme.jogo.tela.TelaDoJogoNova
import kotlin.math.cos
import kotlin.math.sin

/**
 * Abre direto um mapa do `:jogo` em tela cheia e em paisagem. Extras do `am start`: `--es mapa <id>` (um dos cinco do índice; sem ele, o sorteio da partida, nunca o da vez anterior),
 * `--ei meta N` (padrão 250), `--es dificuldade EASY|NORMAL|HARD`, `--ez piloto true` (o bot joga), `--ez dirigir false` (o bot não entra em veículo), `--ef vida F` (os veículos nascem com a fração F da vida), `--es em x,y,angulo`
 * (onde o jogador nasce, ângulo em radianos), `--ei segundos N` (fecha sozinho) e `--es cena vidro|flash|impacto|dano|gosma|parado|farol|emboscada|explosao|carro`: uma cena
 * parada no quadro certo, para o print (espera 0,8 s, atira ou leva dano e congela: `vidro` atira numa janela com um bicho 5 células atrás, e para com os cacos no ar;
 * `flash` atira num bicho 3 células à frente, no quadro do tiro; `impacto` atira na parede à frente; `dano` leva 20 de dano e para com o vermelho nas bordas;
 * `gosma` atira num bicho 3 células à frente até ele morrer e para com a gosma no ar;
 * `parado` só para depois de 0,8 s, para a foto de um lugar; `farol` para quando a torre da Cidade está acesa; `emboscada` espera a janela da Cidade se quebrar e o Cuspidor aparecer
 * (só ele fica vivo, e o jogador não morre); `explosao` atira até um carro de cenário explodir; `carro` entra no veículo parado ao alcance).
 * `--es bicho <id>` (só nasce esse tipo, já com `--ei n N` na frente, padrão 3, o primeiro a `--ei dist N` células, padrão 7, e `--ei lado N` células de lado
 * (fora da mira, para o auto-fire do EASY não os matar);
 * `--ez elite true` faz o último elite, `--ez aviso true` já os põe em aviso e `--ef congelar S` para o jogo quando o primeiro bicho chega a S segundos de idade, para a foto),
 * `--ef tempo S` (adianta a partida S segundos antes do primeiro quadro, sem bichos e sem dano, e devolve a vida: a tempestade do Deserto, por exemplo, está no auge aos 43 a 53 s),
 * `--ez entrar true` (entra no veículo parado ao alcance, sem congelar), `--ez parado true` (os bichos ficam atordoados e as bolhas deles somem, para a foto), `--ei apos MS` (o `atirar` e o `recuar` só começam MS ms depois do 1º quadro, para os cartões do HUD já terem saído),
 * `--ez altar true` (o pilar do altar 6 células à frente) e `--ez cartas true` (abre as cartas do altar para a arma na mão), `--ei pe DP` (o pé que o app cobre por cima, 128 no teste: as cartas ficam acima),
 * `--es arma <id>` (começa com ela na mão), `--ez atirar true` (segura o tiro), `--ei congelarTiro MS` (congela o jogo MS depois do 1º tiro, para o print pegar o clarão) e `--ez alvos true` (4 bichos parados à frente), `--ei recuar MS` (anda de costas por MS ms, para pisar na crosta que fica à frente), `--ei parar MS` (congela o jogo MS ms depois do 1º quadro), `--ez imortal true` (a vida volta ao máximo a cada quadro, para um print longo), `--ez limpo true` (limpa os bichos a cada quadro, para um cenário vazio) e `--ef paraEm S` (congela o jogo quando o tempo da partida chega a S segundos). Loga em `JogoTeste` os quadros por segundo a cada 5 s e, ao fechar, as métricas da partida.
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
        tela = TelaDoJogoNova(this, 0, intent.getIntExtra("meta", 250), intent.getStringExtra("mapa"), null, intent.getIntExtra("pe", 0)) { _, _ -> }.apply {
            tag = TAG
            piloto = intent.getBooleanExtra("piloto", false)
            pilotoDirige = intent.getBooleanExtra("dirigir", true)
            dificuldade = Dificuldade.valueOf(intent.getStringExtra("dificuldade") ?: "NORMAL")
            intent.getStringExtra("cena")?.let { roteiro = roteiroDa(it) }
            intent.getStringExtra("em")?.split(",")?.map { it.toDouble() }?.let { (x, y, angulo) -> posicionar(x, y, angulo) }
            intent.getStringExtra("arma")?.let { id -> pedir { it.receber(ARMAS.first { a -> a.id == id }) } }
            intent.getFloatExtra("tempo", 0f).takeIf { it > 0 }?.let { s ->
                pedir { p ->
                    val vida = p.jogador.vida
                    p.jogador.vida = 1e9
                    repeat((s * 30).toInt()) { p.bichos.clear(); p.passo(1.0 / 30, Entrada()) }
                    p.bichos.clear()
                    p.jogador.vida = vida
                }
            }
            if (intent.getBooleanExtra("alvos", false)) pedir { cercar(it) }
            if (intent.getBooleanExtra("altar", false)) pedir { p -> aFrente(p.jogador, 6.0, 0.0).let { (x, y) -> p.altar = Altar(x, y, 0) } }
            if (intent.getBooleanExtra("cartas", false)) pedir { it.escolha = Progressao.cartas(it.jogador, kotlin.random.Random(3)) }
            if (intent.getBooleanExtra("entrar", false)) pedir { it.dirigir() }
            val atirar = intent.getBooleanExtra("atirar", false)
            val congelarMs = intent.getIntExtra("congelarTiro", -1)
            val recuarMs = intent.getIntExtra("recuar", 0)
            val paraMs = intent.getIntExtra("parar", -1)
            var inicio = 0L
            val imortal = intent.getBooleanExtra("imortal", false)
            val limpo = intent.getBooleanExtra("limpo", false)
            val parado = intent.getBooleanExtra("parado", false)
            val aposMs = intent.getIntExtra("apos", 0)
            val paraEm = intent.getFloatExtra("paraEm", -1f)
            if (atirar || congelarMs >= 0 || recuarMs > 0 || paraMs >= 0 || imortal || limpo || parado || paraEm >= 0) entradaDeTeste = { p, e ->
                if (imortal) p.jogador.vida = p.jogador.vidaMax.toDouble()
                if (limpo) p.bichos.clear()
                if (parado) { p.bichos.forEach { p.estados.atordoar(it, 999.0) }; p.projeteis.removeAll { it.doBicho } }
                if (paraEm >= 0 && p.tempo >= paraEm) congelado = true
                if (inicio == 0L) inicio = System.nanoTime()
                val ms = (System.nanoTime() - inicio) / 1_000_000
                if (congelarMs >= 0 && p.desdeOTiro < 3.0 && p.desdeOTiro * 1000 >= congelarMs || paraMs in 0..ms) congelado = true
                e.copy(atirar = e.atirar || atirar && ms >= aposMs, andarY = if (ms in aposMs until aposMs + recuarMs) -1.0 else e.andarY)
            }
            intent.getIntExtra("barris", 0).takeIf { it > 0 }?.let { n -> pedir { fileiraDeBarris(it, n) } }
            if (intent.getBooleanExtra("itens", false)) pedir { it.itens += listOf(TipoDeItem.VIDA, TipoDeItem.MUNICAO).mapIndexed { i, t -> aFrente(it.jogador, 3.0, (i - 0.5) * 1.5).let { (x, y) -> Item(x, y, t) } } }
            if (intent.hasExtra("lento")) pedir { it.cameraLenta(60.0, intent.getFloatExtra("lento", 1f).toDouble()) }
            if (intent.hasExtra("vida")) avariarVeiculos(intent.getFloatExtra("vida", 1f).toDouble())
        }
        intent.getStringExtra("bicho")?.let { id ->
            val tipo = (tela.partida.tema.let { it.bichos + it.chefe } + TEMAS.flatMap { it.bichos + it.chefe }).first { it.id == id } // o do mapa primeiro: com a pele dele
            val n = intent.getIntExtra("n", 3)
            val dist = intent.getIntExtra("dist", 7)
            val lado = intent.getIntExtra("lado", 0)
            tela.pedir { with(it) { // depois do `tempo`, que limpa os bichos
                bichosDoTema = listOf(tipo)
                repeat(n) {
                    val b = Bicho(tipo, jogador.x + dist + it * 2.5, jogador.y + lado + (it - (n - 1) / 2.0) * 1.6, elite = it == n - 1 && intent.getBooleanExtra("elite", false), quadros = tema.quadrosDe(tipo))
                    if (intent.getBooleanExtra("aviso", false)) b.fase = Fase.AVISO
                    bichos += b
                }
            } }
        }
        Log.i(TAG, "Partida montada em ${(System.nanoTime() - antes) / 1_000_000} ms")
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

    /** O gancho da cena [cena] (ver acima): devolve a entrada de cada quadro e, quando a cena está no ponto do print, nulo (congela). */
    private fun roteiroDa(cena: String): (Partida) -> Entrada? {
        var inicio = 0L
        var agiu = false
        var morte = 0L
        var carros = 0
        return { p ->
            if (inicio == 0L) inicio = System.nanoTime()
            when {
                cena == "emboscada" -> {
                    p.jogador.vida = p.jogador.vidaMax.toDouble()
                    p.bichos.removeAll { it.tipo.id != "cuspidor" } // só a emboscada da regra aparece no quadro
                    if (p.vidroQuebrado.any { it } && p.bichos.any { it.idade > 0.7 }) null else Entrada()
                }
                System.nanoTime() - inicio < 800_000_000L -> Entrada()
                !agiu -> {
                    agiu = true
                    val j = p.jogador
                    val distancia = if (cena == "vidro") 5.0 else 3.0
                    when (cena) {
                        "dano" -> p.ferir(20.0)
                        "vidro", "flash", "gosma" -> p.bichos += Bicho(RASTEJO, j.x + cos(j.angulo) * distancia, j.y + sin(j.angulo) * distancia, quadros = p.tema.quadrosDe(RASTEJO))
                    }
                    if (cena == "explosao") carros = carrosDeCenario(p)
                    if (cena == "carro") p.dirigir()
                    Entrada(atirar = cena in setOf("vidro", "flash", "gosma", "impacto", "explosao"))
                }
                cena == "explosao" -> when {
                    carrosDeCenario(p) >= carros -> Entrada(atirar = true)
                    morte == 0L -> { morte = System.nanoTime(); Entrada() }
                    System.nanoTime() - morte > 150_000_000L -> null // a bola de fogo já saiu
                    else -> Entrada()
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
        "farol" -> p.objetos.any { it.tipo.id == "torre-acesa" }
        "carro" -> p.dirigindo != null
        else -> true
    }

    /** O ponto a [d] células à frente do jogador, na direção do olhar, e [lado] células para o lado (y da tela para baixo). */
    private fun aFrente(j: Jogador, d: Double, lado: Double) =
        (j.x + cos(j.angulo) * d - sin(j.angulo) * lado) to (j.y + sin(j.angulo) * d + cos(j.angulo) * lado)

    /** Uma fileira de [n] barris de lado a lado, a 5 células à frente do jogador (de 1,2 em 1,2), para ver a explosão em cadeia. */
    private fun fileiraDeBarris(p: Partida, n: Int) {
        val j = p.jogador
        repeat(n) { aFrente(j, 5.0, (it - (n - 1) / 2.0) * 1.2).let { (x, y) -> p.acrescentar(objetoDe("barril")!!, x, y) } }
    }

    private fun carrosDeCenario(p: Partida) = p.objetos.count { it.tipo.id.startsWith("carro-parado") }

    /** Quatro bichos parados à frente e vida sem fim, para ver o leque, a fila furada e o salto do raio. */
    private fun cercar(p: Partida) {
        p.jogador.vida = 1e9
        listOf(3.0 to 0.0, 4.5 to 0.9, 5.5 to -0.8, 7.0 to 0.3).forEach { (dx, dy) ->
            Bicho(RASTEJO, p.jogador.x + dx, p.jogador.y + dy, quadros = p.tema.quadrosDe(RASTEJO)).also { it.vida = 99; p.bichos += it; p.estados.atordoar(it, 999.0) }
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
