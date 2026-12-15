package com.implacavel.alarme.jogo

import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * O que se mede de uma partida. [ate] é o tempo (s) em que as mortes chegaram à [meta] (null se não chegaram) e [tempo] o que durou a simulação (as contagens por minuto saem dele); [andando] vai de
 * 0 a 1, pelo detector; [presos] conta os bichos que em 60 s não chegaram a 3 células do jogador e nunca se afastaram 3 células de onde estavam
 * (o maior afastamento, não o caminho: quem treme numa porta soma caminho e continua preso, e quem persegue um jogador que corre em círculo se afasta).
 * [bandos] conta os encontros (o aquecimento do começo é o primeiro; o chefe não) e [maiorVaoSemBando] é o maior tempo entre dois deles, ou entre o último e o fim.
 * [vazio] (0 a 1) é a parte do tempo, depois do primeiro bando, fora do altar e da calma de [Partida.CALMA_AO_VOLTAR] s depois de morrer, sem nenhum bicho a menos de [Partida.PERTO_DO_BANDO] células e [maiorVazio] o maior trecho seguido assim: o ritmo tem de vir da luta, não de esperar.
 * [distanciasDeNascer] são os custos de caminho (ponderados pela `Rota`: lava, areia, moita e vizinha de perigo pesam mais que uma célula; além de [Partida.LIMITE_DO_CAMINHO] vale o limite) do jogador ao ponto onde cada bicho nasceu (o chefe não conta), [nascidosAtrasEPerto] os que nasceram no semicírculo de trás a menos de [Partida.LONGE_DE_TRAS] células e [nascidosNaTela] os de bando que nasceram na tela, com linha livre, a menos de [LONGE_DA_TELA] células (o D1 proíbe nascer à vista a 8 a 10; o anel de nascer, 14 a 16, fica na tela, e o Render faz o recém-nascido surgir do fundo em [Render.SURGIR] s).
 * [comAltar] (0 a 1) é a parte do tempo, depois do primeiro bando, com um altar no mapa (o vazio não a conta); [altares] são os pegos; [fora] (0 a 1) é a parte do tempo a mais de [LONGE_DA_TRILHA] células da trilha (o andarilho tem de sair dela);
 * [sobrepostos] são os bandos que nasceram com 5 bichos ou mais do bando anterior ainda vivos (o modo fácil não pode ter mais bicho de uma vez que o bando dele).
 * [contatos] são os bichos que chegaram a menos de [CONTATO] células do jogador, [contatosSemVer] os que nunca estiveram na tela antes (o dono não os viu chegar; a Espreita escondida na moita não conta como vista) e [contatosPorTras] os que chegaram a mais de 90 graus do olhar e [surpresasPorTras] os dois ao mesmo tempo: a queixa do dono, o bicho que ele nunca viu e que chega atrás dos ombros.
 * [vazioNaTela] (0 a 1) é a parte do tempo, depois do primeiro bando (com altar no mapa ou não), sem bicho na tela nem a menos de [PERTO] células, e [maiorVazioNaTela] o maior trecho seguido assim: o que o dono vê, não o raio de 12.
 * [empilhados] são os bichos de bando que nasceram a menos de [EMPILHADO] célula de outro que já estava lá (um sprite só na tela), e [mortesEmSerie] as mortes a menos de [EM_SERIE] s depois de a calma de voltar acabar (volta, o bando chega, morre).
 * [regioesLimpas] são as regiões cujo bando o jogador derrubou (a que volta a encher, por a etapa ter de fechar, conta de novo) e [esperaMedia] a duração média dos trechos de [Partida.RESPIRO] s ou mais sem bicho na tela nem a 3 células (os menores são o bicho que sai e volta no meio da luta; o tempo que o jogador anda até achar monstro).
 * Só o piloto [Piloto.humano] (que vê a tela e vira ao apanhar) dá valor a [contatosSemVer], [contatosPorTras] e [vazioNaTela]: o piloto que vê em volta esconde o bicho que o dono não vê.
 */
data class Metricas(
    val meta: Int,
    val ate: Double?,
    val tempo: Double,
    val mortesDoJogador: Int,
    val andando: Double,
    val maiorParado: Double,
    val abatidosPorArma: Map<String, Int>,
    val presos: Int,
    val vazio: Double,
    val maiorVazio: Double,
    val bandos: Int,
    val maiorVaoSemBando: Double,
    val distanciasDeNascer: List<Double>,
    val nascidosAtrasEPerto: Int,
    val nascidosNaTela: Int,
    val comAltar: Double,
    val altares: Int,
    val fora: Double,
    val contatos: Int,
    val contatosSemVer: Int,
    val contatosPorTras: Int,
    val surpresasPorTras: Int,
    val vazioNaTela: Double,
    val maiorVazioNaTela: Double,
    val sobrepostos: Int,
    val empilhados: Int,
    val mortesEmSerie: Int,
    val regioesLimpas: Int,
    val esperaMedia: Double,
) {
    override fun toString() = "tempo até $meta: ${ate?.let { "%.1f s".format(it) } ?: "não chegou"}, mortes do jogador $mortesDoJogador, " +
        "andando ${"%.0f".format(andando * 100)}%, maior parado ${"%.1f".format(maiorParado)} s, abates por arma $abatidosPorArma, bichos presos $presos, " +
        "vazio ${"%.0f".format(vazio * 100)}%, maior vazio ${"%.1f".format(maiorVazio)} s, $bandos bandos, maior vão sem bando ${"%.0f".format(maiorVaoSemBando)} s, " +
        "nascem a ${"%.0f".format(distanciasDeNascer.minOrNull() ?: 0.0)} células no mínimo, $nascidosAtrasEPerto atrás e perto, $nascidosNaTela na tela, " +
        "altar no mapa ${"%.0f".format(comAltar * 100)}% ($altares pegos), fora da trilha ${"%.0f".format(fora * 100)}%, $contatosSemVer de $contatos contatos sem ver o bicho na tela ($contatosPorTras por trás, $surpresasPorTras sem ver e por trás), sem nada na tela ${"%.0f".format(vazioNaTela * 100)}% (maior ${"%.1f".format(maiorVazioNaTela)} s), $sobrepostos bandos nasceram com 5 ou mais do anterior vivos, $empilhados nasceram empilhados, $mortesEmSerie mortes em série, $regioesLimpas regiões limpas, espera média ${"%.1f".format(esperaMedia)} s"
}

/** Acumula as [Metricas] de [p], passo a passo (a simulação e a tela usam o mesmo). */
class Medidor(private val p: Partida) {
    private class Vigia(val desde: Double, val x: Double, val y: Double, var maisPerto: Double = Double.MAX_VALUE, var afastou: Double = 0.0)

    private val vigias = HashMap<Bicho, Vigia>()
    private val presos = HashSet<Bicho>()
    private var tempo = 0.0
    private var ate: Double? = null
    private var andando = 0.0
    private var parado = 0.0
    private var maiorParado = 0.0
    private var medido = 0.0
    private var vazio = 0.0
    private var seguido = 0.0
    private var maiorVazio = 0.0
    private var medidoTotal = 0.0
    private val distancias = mutableListOf<Double>()
    private var atrasEPerto = 0
    private var naTela = 0
    private var bandos = 0
    private var ultimoBando = 0.0
    private var maiorVao = 0.0
    private var depoisDoBando = 0.0
    private var comAltar = 0.0
    private var altares = 0
    private var fora = 0.0
    private var contatos = 0
    private var contatosSemVer = 0
    private var calma = 0.0
    private var contatosPorTras = 0
    private var surpresasPorTras = 0
    private var semNada = 0.0
    private var seguidoSemNada = 0.0
    private var maiorSemNada = 0.0
    private var sobrepostos = 0
    private var empilhados = 0
    private var mortesEmSerie = 0
    private var esperas = 0
    private var somaDasEsperas = 0.0
    private var desdeAVolta = Double.MAX_VALUE
    private val vistos = HashSet<Bicho>()
    private val tocaram = HashSet<Bicho>()

    fun passo(dt: Double, e: Estado) {
        tempo += dt
        if (ate == null && p.mortes >= p.meta) ate = tempo
        if (e.eventos.any { it.tipo == TipoDeEvento.NASCEU_ENCONTRO && it.quem.isEmpty() }) { bandos++; if (bandos > 1 && p.bichos.count { it in vigias } >= SOBRA) sobrepostos++; maiorVao = maxOf(maiorVao, tempo - ultimoBando); ultimoBando = tempo }
        if (bandos > 0) {
            depoisDoBando += dt
            if (p.altar != null) comAltar += dt
            p.mapa.trilha[p.progresso].let { if (hypot(it.x - p.jogador.x, it.y - p.jogador.y) > LONGE_DA_TRILHA) fora += dt }
        }
        calma = if (e.eventos.any { it.tipo == TipoDeEvento.VOLTOU }) Partida.CALMA_AO_VOLTAR else maxOf(0.0, calma - dt)
        desdeAVolta = if (e.eventos.any { it.tipo == TipoDeEvento.VOLTOU }) 0.0 else desdeAVolta + dt
        if (e.eventos.any { it.tipo == TipoDeEvento.MORREU } && desdeAVolta - Partida.CALMA_AO_VOLTAR < EM_SERIE) mortesEmSerie++
        altares += e.eventos.count { it.tipo == TipoDeEvento.ALTAR_PEGO }
        if (e.andando) { andando += dt; parado = 0.0 } else { parado += dt; maiorParado = maxOf(maiorParado, parado) }
        if (bandos > 0 && p.escolha == null && !e.morto && calma == 0.0) {
            medidoTotal += dt
            val sozinho = p.bichos.none { hypot(it.x - p.jogador.x, it.y - p.jogador.y) < Partida.PERTO_DO_BANDO }
            val nada = p.bichos.none { hypot(it.x - p.jogador.x, it.y - p.jogador.y) < PERTO || !it.oculto && hypot(it.x - p.jogador.x, it.y - p.jogador.y) < Render.ALCANCE * p.visibilidade && p.visivel(it.x, it.y, CAMPO_DA_TELA) }
            if (nada) { semNada += dt; seguidoSemNada += dt; maiorSemNada = maxOf(maiorSemNada, seguidoSemNada) } else { if (seguidoSemNada >= Partida.RESPIRO) { esperas++; somaDasEsperas += seguidoSemNada }; seguidoSemNada = 0.0 }
            if (p.altar == null) {
                medido += dt
                if (sozinho) { vazio += dt; seguido += dt; maiorVazio = maxOf(maiorVazio, seguido) } else seguido = 0.0
            }
        }
        vigias.keys.retainAll(p.bichos.toSet())
        vistos.retainAll(vigias.keys); tocaram.retainAll(vigias.keys)
        val doBando = e.eventos.any { it.tipo == TipoDeEvento.NASCEU_ENCONTRO && it.quem.isEmpty() }
        for (b in p.bichos) {
            if (b.tipo !== p.tema.chefe && vigias.containsKey(b)) contato(b)
            val v = vigias.getOrPut(b) { nasceu(b, doBando); Vigia(tempo, b.x, b.y) }
            v.maisPerto = minOf(v.maisPerto, hypot(b.x - p.jogador.x, b.y - p.jogador.y))
            v.afastou = maxOf(v.afastou, hypot(b.x - v.x, b.y - v.y))
            if (tempo - v.desde >= JANELA_PRESO) {
                if (v.maisPerto > PERTO && v.afastou < PERTO) presos += b
                vigias[b] = Vigia(tempo, b.x, b.y)
            }
        }
    }

    private fun contato(b: Bicho) {
        if (!b.oculto && hypot(b.x - p.jogador.x, b.y - p.jogador.y) <= minOf(VISTO_ATE, Render.ALCANCE * p.visibilidade) && p.visivel(b.x, b.y, CAMPO_DA_TELA)) vistos += b
        if (b !in tocaram && hypot(b.x - p.jogador.x, b.y - p.jogador.y) < CONTATO) { tocaram += b; contatos++; val porTras = (b.x - p.jogador.x) * cos(p.jogador.angulo) + (b.y - p.jogador.y) * sin(p.jogador.angulo) < 0; if (b !in vistos) contatosSemVer++; if (porTras) contatosPorTras++; if (porTras && b !in vistos) surpresasPorTras++ }
    }

    private fun nasceu(b: Bicho, doBando: Boolean) {
        if (b.tipo === p.tema.chefe || !doBando) return // o reforço do chefe nasce colado nele, de propósito
        if (p.bichos.any { it !== b && it in vigias && hypot(it.x - b.x, it.y - b.y) < EMPILHADO }) empilhados++
        // shortcut: depois de MAX_DISTANCIAS a lista para de crescer (o Medidor roda no jogo de verdade); uma partida de 250 usa de 256 a 521, a mediana e o mínimo do teste vêm daí
        if (distancias.size < MAX_DISTANCIAS) distancias += p.caminhoAte(b.x, b.y).let { if (it < 0) Partida.LIMITE_DO_CAMINHO / 10.0 else it }
        if (p.atrasEPerto(b.x, b.y)) atrasEPerto++
        if (hypot(b.x - p.jogador.x, b.y - p.jogador.y) < LONGE_DA_TELA && p.visivel(b.x, b.y, CAMPO_DA_TELA)) naTela++
    }

    fun resultado() = Metricas(p.meta, ate, tempo, p.mortesDoJogador, if (tempo > 0) andando / tempo else 0.0, maiorParado, p.abatidos.toMap(), presos.size, if (medido > 0) vazio / medido else 0.0, maiorVazio, bandos, maxOf(maiorVao, (ate ?: tempo) - ultimoBando), distancias, atrasEPerto, naTela, if (depoisDoBando > 0) comAltar / depoisDoBando else 0.0, altares, if (depoisDoBando > 0) fora / depoisDoBando else 0.0, contatos, contatosSemVer, contatosPorTras, surpresasPorTras, if (medidoTotal > 0) semNada / medidoTotal else 0.0, maiorSemNada, sobrepostos, empilhados, mortesEmSerie, p.regioesLimpas, if (esperas > 0) somaDasEsperas / esperas else 0.0)

    companion object {
        private const val JANELA_PRESO = 60.0
        private const val PERTO = 3.0
        private const val LONGE_DA_TRILHA = 4.0
        private const val CONTATO = 2.0
        private const val SOBRA = 5
        private const val MAX_DISTANCIAS = 2000
        private const val EMPILHADO = 0.1
        private const val EM_SERIE = 15.0
        /** Bicho de bando que nasce na tela a menos disto (células) do jogador aparece do nada, sem névoa que o cubra. */
        private const val LONGE_DA_TELA = 12.0
        /** O "sem ver" só dá por visto o bicho que esteve na tela a esta distância ou menos: mais longe, ou além do que a tempestade deixa ver (`Render.ALCANCE` x `visibilidade`), o Render não o desenha e ele ainda não foi visto de verdade. */
        private const val VISTO_ATE = 12.0
        /** O que a tela mostra de verdade (meio campo horizontal): o `Partida.visivel` usa mais, para esconder o bando com folga. */
        val CAMPO_DA_TELA = atan(Render.PLANO)
    }
}

/** Joga uma [Partida] inteira com o [Piloto] (ou o [andarilho], o [humano], a [bussola] ou o [lento], ou nenhum, se [parado]), a 30 passos por segundo e sem desenhar, até a meta ou o [limite] em segundos ([pararNaMeta] falso segue até o limite, para ver bichos presos). A [semente] sorteia a partida e o piloto. */
object Simulacao {
    const val PASSO = 1.0 / 30

    fun rodar(mapa: Mapa, meta: Int, dificuldade: Dificuldade, semente: Long = 1, limite: Double = 900.0, pararNaMeta: Boolean = true, andarilho: Boolean = false, humano: Boolean = false, bussola: Boolean = false, lento: Boolean = false, parado: Boolean = false): Metricas {
        val partida = Partida(mapa, meta, dificuldade, semente)
        val piloto = Piloto(semente = semente, andarilho = andarilho, humano = humano, bussola = bussola, lento = lento)
        val medidor = Medidor(partida)
        var tempo = 0.0
        while (tempo < limite && (!pararNaMeta || partida.mortes < meta)) {
            medidor.passo(PASSO, partida.passo(PASSO, if (parado) Entrada() else piloto.entrada(partida)))
            tempo += PASSO
        }
        return medidor.resultado()
    }
}
