package com.implacavel.alarme.jogo

import kotlin.math.ceil
import kotlin.math.hypot

/**
 * A regra da Cidade: os prédios têm vida por dentro. Três coisas, todas lidas do que o mapa já diz:
 * - **luz de casa:** sob teto as luzes estão acesas ([claridade] 1); na rua, à noite, a vista encurta ([RUA]) e só volta ao normal
 *   debaixo de um poste ou de um semáforo, a menos de [ALCANCE_DA_LUZ] células;
 * - **janela com atirador:** de [INTERVALO] em [INTERVALO] segundos uma vidraça de um prédio com o cômodo de dentro a 5 a 8 células do jogador, com o
 *   jogador à vista de dentro e nunca atrás dele (a menos de 14 células), se quebra (o estalo avisa) e um Cuspidor atira por ela;
 * - **farol da torre:** o marco pisca ([PISCA] s), trocando a torre acesa pela apagada.
 * O estado todo vive na instância (uma por partida).
 */
class RegraDaCidade : RegraDoTema {
    private class Janela(val x: Int, val y: Int, val dentroX: Int, val dentroY: Int) {
        /** O jogador está do lado de fora, o cômodo de dentro (onde o Cuspidor nasce) está a [PERTO]..[LONGE] dele ([jx], [jy]) e, quebrada, o tiro de dentro chega nele sem esbarrar em outra parede (nem na janela vizinha). */
        fun temTiroEm(p: Partida, jx: Double, jy: Double): Boolean {
            val w = p.mapa.largura
            if (p.mapa.celula(jx.toInt(), jy.toInt()).teto != null) return false // o jogador está dentro de um prédio: a vidraça não fica entre ele e o Cuspidor
            if (p.vidroQuebrado[y * w + x] || hypot(dentroX + 0.5 - jx, dentroY + 0.5 - jy) !in PERTO..LONGE) return false
            val x0 = dentroX + 0.5
            val y0 = dentroY + 0.5
            val passos = ceil(hypot(jx - x0, jy - y0) / 0.25).toInt()
            return (1..passos).none {
                val cx = (x0 + (jx - x0) * it / passos).toInt()
                val cy = (y0 + (jy - y0) * it / passos).toInt()
                p.bloqueia(cx, cy) && !(cx == x && cy == y) && !(p.mapa.celula(cx, cy).janela && p.vidroQuebrado[cy * w + cx]) // só a vidraça escolhida (a quebrar) e as já quebradas abrem o caminho
            }
        }
    }

    /** Quanto da vista normal vale agora (1 = normal): sobe e desce suave, para a mudança não saltar na tela. */
    var claridade = 1.0
        private set
    private var relogio = 0.0
    private var proximaEmboscada = PRIMEIRA_EMBOSCADA
    private var janelas: List<Janela>? = null
    private var luzes: DoubleArray? = null

    override fun passo(p: Partida, dt: Double) {
        iluminar(p, dt)
        piscar(p, dt)
        emboscar(p, dt)
    }

    private fun iluminar(p: Partida, dt: Double) {
        val j = p.jogador
        val alvo = when {
            p.mapa.celula(j.x.toInt(), j.y.toInt()).teto != null -> 1.0
            sobLuz(p, j.x, j.y) -> 1.0
            else -> RUA
        }
        claridade += (alvo - claridade) * minOf(1.0, dt * SUAVIZAR)
        p.visibilidade = claridade
    }

    private fun sobLuz(p: Partida, x: Double, y: Double): Boolean {
        val l = luzes ?: p.objetos.filter { it.tipo.id == "poste" || it.tipo.id == "semaforo" }
            .flatMap { listOf(it.x, it.y) }.toDoubleArray().also { luzes = it } // postes e semáforos não se mexem: achados uma vez
        for (i in l.indices step 2) if (hypot(l[i] - x, l[i + 1] - y) < ALCANCE_DA_LUZ) return true
        return false
    }

    private fun piscar(p: Partida, dt: Double) {
        val antes = (relogio / PISCA).toLong()
        relogio += dt
        if ((relogio / PISCA).toLong() == antes) return
        val i = p.objetos.indexOfFirst { it.tipo.id.startsWith("torre") }
        if (i < 0) return
        val t = p.objetos[i]
        p.objetos[i] = ObjetoVivo(objetoDe(if (t.tipo.id == "torre-acesa") "torre-apagada" else "torre-acesa")!!, t.x, t.y)
    }

    private fun emboscar(p: Partida, dt: Double) {
        proximaEmboscada -= dt
        if (proximaEmboscada > 0) return
        if (p.bichos.size >= Partida.MAX_VIVOS) return // o teto de bichos vale: tenta de novo no quadro seguinte
        proximaEmboscada = INTERVALO
        val j = p.jogador
        val w = p.mapa.largura
        val escolhida = janelasDoMapa(p).filter { it.temTiroEm(p, j.x, j.y) && !p.atrasEPerto(it.dentroX + 0.5, it.dentroY + 0.5) }.randomOrNull(p.acaso) ?: return
        p.vidroQuebrado[escolhida.y * w + escolhida.x] = true
        p.evento(TipoDeEvento.VIDRO, "", escolhida.x + 0.5, escolhida.y + 0.5)
        p.bichos += Bicho(CUSPIDOR, escolhida.dentroX + 0.5, escolhida.dentroY + 0.5, quadros = p.tema.quadrosDe(CUSPIDOR))
    }

    /** As janelas com um cômodo atrás (célula de dentro com teto e livre, ao alcance de quem nasce no mapa), achadas uma vez. */
    private fun janelasDoMapa(p: Partida): List<Janela> = janelas ?: run {
        val m = p.mapa
        val campo = m.distancias(m.nascer.x.toInt(), m.nascer.y.toInt())
        buildList {
            for (cy in 0 until m.altura) for (cx in 0 until m.largura) {
                if (!m.celula(cx, cy).janela) continue
                val dentro = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1).map { (dx, dy) -> cx + dx to cy + dy }
                    .firstOrNull { (x, y) -> m.celula(x, y).let { it.teto != null && it.passavel } && campo.getOrElse(y * m.largura + x) { -1 } >= 0 }
                if (dentro != null) add(Janela(cx, cy, dentro.first, dentro.second))
            }
        }
    }.also { janelas = it }

    companion object {
        /** A vista na rua à noite, fora da luz. */
        const val RUA = 0.8
        const val ALCANCE_DA_LUZ = 5.0
        private const val SUAVIZAR = 3.0
        /** Meio período do farol da torre. */
        const val PISCA = 0.6
        private const val INTERVALO = 22.0
        private const val PRIMEIRA_EMBOSCADA = 25.0
        /** Faixa de distância das janelas que atiram: o Cuspidor nasce na célula de dentro e alcança 8,5, então o jogador fica dentro do tiro. */
        private const val PERTO = 5.0
        private const val LONGE = 8.0
    }
}

/** O tema da Cidade: noite de poente, concreto e janelas âmbar. Moram aqui o Rastejo, o Ligeiro, o Cuspidor e o Casco, com a pele da cidade, e o chefe em brasa. */
val CIDADE = Tema(
    "cidade", ceuTopo = 0x10143A, ceuHorizonte = 0xC9683E, nevoa = 0xFF4A3558.toInt(), luz = 0.0055, som = "cidade",
    bichos = listOf(RASTEJO, LIGEIRO, CUSPIDOR, CASCO),
    chefe = Chefe("chefe-cidade"), regras = listOf(::RegraDaCidade), ceuProprio = TexturasDeCidade::ceu,
    peles = mapOf("rastejo" to "rastejo-cidade", "ligeiro" to "ligeiro-cidade", "cuspidor" to "cuspidor-cidade", "casco" to "casco-cidade"),
)
