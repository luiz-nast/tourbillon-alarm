package com.implacavel.alarme.jogo

import kotlin.math.floor

/** Um ponto do mapa em células (o centro de uma célula é x.5). */
data class Ponto(val x: Double, val y: Double)

/**
 * Grade do jogo escrita como texto: `#` e `=` são paredes (duas texturas), `.` é chão, `J` é onde o jogador nasce e volta,
 * `E` é ponto de nascimento de inimigo. Fora da grade conta como parede, então nenhum raio escapa.
 */
class Mapa(linhas: List<String>) {
    val altura = linhas.size
    val largura = linhas.maxOf { it.length }
    private val tipos = Array(altura) { y -> IntArray(largura) { x -> tipoDe(linhas[y].getOrElse(x) { '#' }) } }
    val nascimentos: List<Ponto> = achar(linhas, 'E')
    val inicio: Ponto = achar(linhas, 'J').firstOrNull() ?: Ponto(1.5, 1.5)

    /** 0 = livre; 1 ou 2 = tipo de parede. */
    fun parede(cx: Int, cy: Int): Int = if (cx in 0 until largura && cy in 0 until altura) tipos[cy][cx] else 1

    fun livre(x: Double, y: Double) = parede(floor(x).toInt(), floor(y).toInt()) == 0

    /** Cabe um disco de [raio] centrado em (x, y)? Testa os quatro cantos. */
    fun cabe(x: Double, y: Double, raio: Double) =
        livre(x - raio, y - raio) && livre(x + raio, y - raio) && livre(x - raio, y + raio) && livre(x + raio, y + raio)

    /** BFS a partir da célula (cx, cy): passos até cada célula livre (4 vizinhos), -1 onde não chega. Índice = y * largura + x. */
    fun distancias(cx: Int, cy: Int): IntArray {
        val campo = IntArray(largura * altura) { -1 }
        if (parede(cx, cy) != 0) return campo
        val fila = ArrayDeque<Int>()
        campo[cy * largura + cx] = 0
        fila.add(cy * largura + cx)
        while (fila.isNotEmpty()) {
            val i = fila.removeFirst()
            val x = i % largura
            val y = i / largura
            for ((dx, dy) in VIZINHOS) {
                val nx = x + dx
                val ny = y + dy
                if (parede(nx, ny) == 0 && campo[ny * largura + nx] < 0) {
                    campo[ny * largura + nx] = campo[i] + 1
                    fila.add(ny * largura + nx)
                }
            }
        }
        return campo
    }

    private fun tipoDe(c: Char) = when (c) { '#' -> 1; '=' -> 2; else -> 0 }

    private fun achar(linhas: List<String>, c: Char) =
        linhas.flatMapIndexed { y, l -> l.indices.filter { l[it] == c }.map { Ponto(it + 0.5, y + 0.5) } }

    companion object {
        private val VIZINHOS = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)

        /**
         * Seis salas em duas fileiras, ligadas por um corredor largo. As salas de cima se abrem uma para a outra (portas na
         * parede entre elas), então dá para dar a volta: sala, corredor, sala vizinha, e de volta pela porta lateral.
         */
        val PADRAO = Mapa(
            listOf(
                "########################",
                "#......#.......#.......#",
                "#.E...........E#...E...#",
                "#......#...............#",
                "#......#.......#.......#",
                "===.=======.=======.====",
                "#......................#",
                "#..........J...........#",
                "===.=======.=======.====",
                "#......#.......#.......#",
                "#......#...E...#..E....#",
                "#..E...........#.......#",
                "#......#.......#...E...#",
                "########################",
            ),
        )
    }
}
