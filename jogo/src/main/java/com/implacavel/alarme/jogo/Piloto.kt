package com.implacavel.alarme.jogo

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * O bot que joga: segue o circuito (ou vai ao altar), vira para o bicho visível mais perto, atira e escolhe a primeira
 * melhoria. É o mesmo do gancho pelo cabo e das simulações. Um piloto por partida: guarda o campo de distâncias do destino.
 * Com [dirige], também vai ao veículo parado mais perto (até [LONGE_PARA_O_VEICULO] células), entra e dirige atropelando.
 */
class Piloto(var dirige: Boolean = false) {
    private var campo = IntArray(0)
    private var campoCelula = -1
    private var geracao = -1

    fun entrada(p: Partida): Entrada {
        if (p.voltandoEm > 0) return Entrada()
        if (p.escolha != null) return Entrada(escolher = 0)
        val j = p.jogador
        val veiculo = if (dirige && p.dirigindo == null) p.veiculos.filter { hypot(it.x - j.x, it.y - j.y) < LONGE_PARA_O_VEICULO }.minByOrNull { hypot(it.x - j.x, it.y - j.y) } else null
        if (veiculo != null && p.podeDirigir) return Entrada(dirigir = true)
        val destino = veiculo?.let { Ponto(it.x, it.y) } ?: p.altar?.let { Ponto(it.x, it.y) } ?: p.mapa.trilha[(p.progresso + ADIANTE).mod(p.mapa.trilha.size)]
        val rumo = rumoPara(p, destino)
        val bicho = p.bichos.filter { hypot(it.x - j.x, it.y - j.y) < VISTA && p.linhaLivre(j.x, j.y, it.x, it.y) }.minByOrNull { hypot(it.x - j.x, it.y - j.y) }
        val mira = if (bicho != null) atan2(bicho.y - j.y, bicho.x - j.x) else atan2(rumo.y, rumo.x)
        val erro = (mira - j.angulo + PI).mod(2 * PI) - PI
        if (p.dirigindo != null) return Entrada(andarY = if (abs(erro) > 0.7) 0.5 else 1.0, virar = (erro * 3).coerceIn(-1.0, 1.0), atirar = bicho != null && abs(erro) < 0.15)
        return Entrada(
            andarX = -rumo.x * sin(j.angulo) + rumo.y * cos(j.angulo),
            andarY = rumo.x * cos(j.angulo) + rumo.y * sin(j.angulo),
            virar = (erro * 4).coerceIn(-1.0, 1.0),
            atirar = bicho != null && abs(erro) < 0.08,
        )
    }

    /** O sentido (vetor unitário) até [destino]: na célula dele, reto; senão, para o centro da vizinha mais perto dele pelo BFS. */
    private fun rumoPara(p: Partida, destino: Ponto): Ponto {
        val m = p.mapa
        val j = p.jogador
        val celula = destino.x.toInt() + destino.y.toInt() * m.largura
        if (celula != campoCelula || p.geracaoDoMapa != geracao) { campo = p.distancias(destino.x.toInt(), destino.y.toInt()); campoCelula = celula; geracao = p.geracaoDoMapa }
        val cx = j.x.toInt()
        val cy = j.y.toInt()
        val aqui = campo.getOrElse(cy * m.largura + cx) { -1 }
        val proximo = if (aqui <= 0) destino else
            listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1).map { (dx, dy) -> Triple(cx + dx, cy + dy, campo.getOrElse((cy + dy) * m.largura + cx + dx) { -1 }) }
                .filter { it.third in 0 until aqui }.minByOrNull { it.third }?.let { Ponto(it.first + 0.5, it.second + 0.5) } ?: destino
        val d = hypot(proximo.x - j.x, proximo.y - j.y).coerceAtLeast(1e-6)
        return Ponto((proximo.x - j.x) / d, (proximo.y - j.y) / d)
    }

    private companion object {
        /** Pontos da trilha à frente que ele mira, em células. */
        const val ADIANTE = 4
        const val VISTA = 14.0
        const val LONGE_PARA_O_VEICULO = 30.0
    }
}
