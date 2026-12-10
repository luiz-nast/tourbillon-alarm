package com.implacavel.alarme.jogo

import kotlin.math.ceil
import kotlin.math.hypot

/** Um ponto do mapa em células (o centro de uma célula é x.5). */
data class Ponto(val x: Double, val y: Double)

/**
 * O que um caractere da legenda diz sobre a célula. Parede = [parede] não nula; ela barra, a menos que [passa] ou [porta]
 * (a porta abre quando alguém chega perto). [esconde], [danoPorSegundo], [escorrega] e [prende] são lidos pelas [RegraDoTema];
 * [quebravel] pela fatia dos objetos; [objeto] nasce no centro da célula (ver [OBJETOS] e [VEICULOS]).
 */
data class Celula(
    val piso: String = "terra",
    val parede: String? = null,
    val altura: Float = 1.5f,
    val passa: Boolean = false,
    val esconde: Boolean = false,
    val danoPorSegundo: Double = 0.0,
    val escorrega: Boolean = false,
    val prende: Boolean = false,
    val porta: Boolean = false,
    val quebravel: Boolean = false,
    val objeto: String? = null,
) {
    /** Dá para andar por aqui (a porta conta: ela abre). */
    val passavel get() = parede == null || passa || porta
}

/**
 * Um mapa lido de texto (formato em ARQUITETURA.md): um cabeçalho, a legenda e a grade. [circuito] é o caminho que os
 * encontros seguem; [trilha] é o mesmo caminho em passos de uma célula. Fora da grade conta como parede.
 */
class Mapa private constructor(
    val id: String,
    val nome: String,
    val tema: String,
    val nascer: Ponto,
    val marco: Ponto,
    val circuito: List<Ponto>,
    val lugares: List<Lugar>,
    val largura: Int,
    val altura: Int,
    private val grade: Array<Celula>,
) {
    val trilha: List<Ponto> = circuito.indices.flatMap { i ->
        val a = circuito[i]
        val b = circuito[(i + 1) % circuito.size]
        val n = ceil(hypot(b.x - a.x, b.y - a.y)).toInt().coerceAtLeast(1)
        (0 until n).map { Ponto(a.x + (b.x - a.x) * it / n, a.y + (b.y - a.y) * it / n) }
    }

    /** O índice da [trilha] mais perto de cada lugar de [lugares]: a bússola ordena os lugares pelo circuito. */
    val posicaoDosLugares: List<Int> = lugares.map { l -> trilha.indices.minBy { hypot(trilha[it].x - l.x, trilha[it].y - l.y) } }

    /** Índices (y * largura + x) das células de porta. */
    val portas: List<Int> = grade.indices.filter { grade[it].porta }

    fun celula(cx: Int, cy: Int): Celula = if (cx in 0 until largura && cy in 0 until altura) grade[cy * largura + cx] else FORA

    /** BFS a partir da célula (cx, cy): passos até cada célula passável (4 vizinhos), -1 onde não chega. Índice = y * largura + x. */
    fun distancias(cx: Int, cy: Int): IntArray {
        val campo = IntArray(largura * altura) { -1 }
        if (!celula(cx, cy).passavel) return campo
        val fila = ArrayDeque<Int>()
        campo[cy * largura + cx] = 0
        fila.add(cy * largura + cx)
        while (fila.isNotEmpty()) {
            val i = fila.removeFirst()
            for ((dx, dy) in VIZINHOS) {
                val nx = i % largura + dx
                val ny = i / largura + dy
                if (celula(nx, ny).passavel && campo[ny * largura + nx] < 0) {
                    campo[ny * largura + nx] = campo[i] + 1
                    fila.add(ny * largura + nx)
                }
            }
        }
        return campo
    }

    companion object {
        private val VIZINHOS = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
        private val FORA = Celula(parede = "pedra")

        /** Os ids de `mapas/indice.txt`, um por linha. */
        val ids: List<String> get() = recurso("indice").lines().filter { it.isNotBlank() }

        fun carregar(id: String): Mapa = ler(recurso(id))

        private fun recurso(nome: String) =
            requireNotNull(Mapa::class.java.getResourceAsStream("/mapas/$nome.txt")) { "mapa '$nome' não existe" }.bufferedReader().use { it.readText() }

        private fun ponto(texto: String) = texto.trim().split(Regex("[ ,]+")).let { Ponto(it[0].toInt() + 0.5, it[1].toInt() + 0.5) }

        private fun celula(texto: String): Celula {
            val kv = texto.split(' ').filter { it.isNotEmpty() }.associate { it.substringBefore('=') to it.substringAfter('=', "") }
            val c = Celula(
                piso = kv["piso"] ?: "terra",
                parede = kv["parede"],
                altura = kv["altura"]?.toFloat() ?: 1.5f,
                passa = "passa" in kv,
                esconde = "esconde" in kv,
                danoPorSegundo = kv["dano"]?.toDouble() ?: 0.0,
                escorrega = "escorrega" in kv,
                prende = "prende" in kv,
                porta = "porta" in kv,
                quebravel = "quebravel" in kv,
                objeto = kv["objeto"],
            )
            require(c.piso in Pisos.todas) { "piso '${c.piso}' não existe" }
            require(c.parede == null || c.parede in Paredes.todas) { "parede '${c.parede}' não existe" }
            require(c.altura in listOf(0.5f, 1f, 1.5f)) { "altura ${c.altura}: só 0.5, 1 ou 1.5" }
            require(!c.porta || c.parede != null) { "porta precisa de parede=" }
            require(c.objeto == null || OBJETOS.any { it.id == c.objeto } || VEICULOS.any { it.id == c.objeto }) { "objeto '${c.objeto}' não existe" }
            return c
        }

        fun ler(texto: String): Mapa {
            val linhas = texto.lines().map { it.trimEnd('\r') }
            val iLegenda = linhas.indexOf("legenda:")
            val iGrade = linhas.indexOf("grade:")
            require(iLegenda in 0 until iGrade) { "faltam 'legenda:' e 'grade:' nessa ordem" }
            val lugares = linhas.take(iLegenda).filter { it.startsWith("lugar:") }.map {
                val (x, y, raio, nome) = it.substringAfter(':').trim().split(' ', limit = 4)
                Lugar(nome, x.toInt() + 0.5, y.toInt() + 0.5, raio.toDouble())
            }
            val cabecalho = linhas.take(iLegenda).filter { it.isNotBlank() && !it.startsWith("lugar:") }.associate { it.substringBefore(':').trim() to it.substringAfter(':').trim() }
            val legenda = linhas.subList(iLegenda + 1, iGrade).filter { it.isNotBlank() }.associate { it[0] to celula(it.substringAfter(':')) }
            val linhasDaGrade = linhas.drop(iGrade + 1).filter { it.isNotEmpty() }
            val largura = linhasDaGrade.first().length
            require(linhasDaGrade.all { it.length == largura }) { "a grade precisa ter linhas do mesmo tamanho" }
            val grade = Array(linhasDaGrade.size * largura) { i ->
                val c = linhasDaGrade[i / largura][i % largura]
                requireNotNull(legenda[c]) { "'$c' não está na legenda" }
            }
            fun campo(k: String) = requireNotNull(cabecalho[k]) { "falta '$k:' no cabeçalho" }
            val mapa = Mapa(
                campo("id"), campo("nome"), campo("tema"), ponto(campo("nascer")), ponto(campo("marco")),
                campo("circuito").split(' ').filter { it.isNotEmpty() }.map(::ponto), lugares, largura, linhasDaGrade.size, grade,
            )
            require(mapa.tema in TEMAS.map { it.id }) { "tema '${mapa.tema}' não existe" }
            return mapa
        }
    }
}
