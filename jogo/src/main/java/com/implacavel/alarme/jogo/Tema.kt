package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.Pintura.cor
import com.implacavel.alarme.jogo.Pintura.gerar
import com.implacavel.alarme.jogo.Pintura.ruido
import kotlin.math.PI
import kotlin.math.sin

/** A regra visível de um tema (moita, lava, gelo, areia). A [Partida] cria uma por partida (o estado mora na instância) e chama [passo] uma vez por passo, antes de andar. */
interface RegraDoTema {
    fun passo(p: Partida, dt: Double)
}

/** A lava queima: a cada segundo em cima de uma célula com `dano=`, o jogador perde essa vida. */
class RegraDaLava : RegraDoTema {
    override fun passo(p: Partida, dt: Double) {
        val dano = p.mapa.celula(p.jogador.x.toInt(), p.jogador.y.toInt()).danoPorSegundo
        if (dano > 0) p.ferir(dano * dt)
    }
}

/**
 * Tudo que muda de um mapa para outro além da grade: o céu (do [ceuTopo] ao [ceuHorizonte]), a [nevoa] (cor do fundo), a [luz]
 * (quanto escurece com a distância), o [som] de ambiente, os [bichos] que moram, o [chefe] e as [regras]. O [ceuProprio] troca o
 * degradê com nuvens por um céu do tema (aurora, vulcão, deserto): recebe (x, y) do panorama de [CEU_L] x [CEU_A] (y = 0 é o
 * zênite, o fim é o horizonte; x dá a volta) e devolve o ARGB. A [silhuetaDoMarco] (mesmo formato; 0 = transparente, centrada na coluna
 * [COLUNA_DO_MARCO]) é o marco do mapa visto de longe: o [Render] a põe no céu no rumo real do marco, quando ele está além do alcance da névoa.
 */
class Tema(
    val id: String,
    val ceuTopo: Int,
    val ceuHorizonte: Int,
    val nevoa: Int,
    val luz: Double,
    val som: String,
    val bichos: List<TipoDeBicho>,
    val chefe: TipoDeBicho,
    val regras: List<() -> RegraDoTema>,
    val ceuProprio: ((Int, Int) -> Int)? = null,
    val silhuetaDoMarco: ((Int, Int) -> Int)? = null,
) {
    /** Panorama [CEU_L] x [CEU_A] em volta da câmera: o [ceuProprio] ou o degradê com nuvens. */
    val ceu: IntArray by lazy {
        gerar(CEU_L, CEU_A, ceuProprio ?: { x, y ->
            val t = y / (CEU_A - 1.0)
            val k = 2 * PI * x / CEU_L
            val nuvem = sin(k * 3 + y * 0.09) + sin(k * 7 - y * 0.05 + 1) * 0.7 + ruido(x / 4, y / 3, 30, 11) / 60.0
            val branco = ((nuvem - 0.55) * 1.6).coerceIn(0.0, 0.8) * (1 - t * t)
            fun canal(s: Int) = (((ceuTopo shr s) and 255) * (1 - t * t) + ((ceuHorizonte shr s) and 255) * t * t).let { it + (250 - it) * branco }.toInt()
            cor(canal(16), canal(8), canal(0))
        })
    }

    /** A silhueta do marco em panorama, ou nula. */
    val silhueta: IntArray? by lazy { silhuetaDoMarco?.let { gerar(CEU_L, CEU_A, it) } }

    companion object {
        const val CEU_L = 512
        const val COLUNA_DO_MARCO = CEU_L / 2
        const val CEU_A = 128
    }
}

/** Os temas. O tema de um mapa vem da linha `tema:` do arquivo dele. Uma fatia nova acrescenta uma linha. */
val TEMAS = listOf(
    Tema("exemplo", ceuTopo = 0x4682CD, ceuHorizonte = 0xB9CFC2, nevoa = 0xFFB9CFC2.toInt(), luz = 0.0035, som = "vento", bichos = listOf(RASTEJO, LIGEIRO, CUSPIDOR, CASCO, BOLHA, ESPREITA), chefe = CHEFE_DO_EXEMPLO, regras = listOf(::RegraDaLava)),
    Tema("deserto", ceuTopo = 0x1284A4, ceuHorizonte = 0xF6E2B0, nevoa = 0xFFF0D6A4.toInt(), luz = 0.0007, som = "areia", bichos = listOf(RASTEJO_DO_DESERTO, LIGEIRO_DO_DESERTO, CUSPIDOR_DO_DESERTO, BOLHA_DO_DESERTO), chefe = CHEFE_DO_DESERTO, regras = listOf(::RegraDoDeserto), ceuProprio = TexturasDeDeserto::ceu, silhuetaDoMarco = TexturasDeDeserto::marco),
)
