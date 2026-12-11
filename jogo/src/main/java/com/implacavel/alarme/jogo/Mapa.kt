package com.implacavel.alarme.jogo

import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.random.Random

/** Um ponto do mapa em células (o centro de uma célula é x.5). */
data class Ponto(val x: Double, val y: Double)

/**
 * O que um caractere da legenda diz sobre a célula. Parede = [parede] não nula; ela barra, a menos que [passa] ou [porta]
 * (a porta abre quando alguém chega perto). [esconde], [danoPorSegundo], [escorrega] e [prende] são lidos pelas [RegraDoTema];
 * [quebravel] pela fatia dos objetos; [objeto] nasce no centro da célula (ver [OBJETOS] e [VEICULOS]). [teto] é a textura do teto
 * sobre a célula (um nome de [Pisos]; sem ele, céu). [telhado] pinta o topo da parede, visto de fora (um nome de [Paredes]).
 * [janela] é uma parede com uma faixa de vidro no meio: dá para ver e atirar através, e o tiro quebra o vidro (`vidroQuebrado`) e o corpo segue barrado.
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
    val teto: String? = null,
    val telhado: String? = null,
    val janela: Boolean = false,
) {
    /** Um móvel que barra o corpo mora aqui (ver [Objeto.barra]). */
    val obstaculo = objetoDe(objeto)?.barra == true

    /** O terreno deixa andar (a porta conta: ela abre), com ou sem móvel. */
    val andavel get() = parede == null || passa || porta

    /** Dá para andar por aqui: terreno [andavel] e sem móvel que barra. */
    val passavel get() = andavel && !obstaculo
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
    /** Para onde o jogador olha ao nascer, em radianos (0 = leste); no arquivo, `olhar: <graus>` (opcional). */
    val olhar: Double,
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

    /** A fila da busca, reaproveitada (a busca só roda na thread do jogo). */
    private val fila = IntArray(largura * altura)

    /**
     * BFS a partir da célula (cx, cy): passos até cada célula passável (4 vizinhos), -1 onde não chega. Índice = y * largura + x. Refaz o [campo] dado, se vier.
     * [ocupada] (y * largura + x) diz onde um móvel fecha a célula; sem ela vale o da legenda, a [Partida] passa o estado vivo (móvel quebrado abre).
     */
    fun distancias(cx: Int, cy: Int, campo: IntArray = IntArray(largura * altura), ocupada: BooleanArray? = null): IntArray {
        campo.fill(-1)
        fun livre(x: Int, y: Int) = celula(x, y).let { it.andavel && !(ocupada?.get(y * largura + x) ?: it.obstaculo) }
        if (!livre(cx, cy)) return campo
        var inicio = 0
        var fim = 0
        campo[cy * largura + cx] = 0
        fila[fim++] = cy * largura + cx
        while (inicio < fim) {
            val i = fila[inicio++]
            for ((dx, dy) in VIZINHOS) {
                val nx = i % largura + dx
                val ny = i / largura + dy
                if (livre(nx, ny) && campo[ny * largura + nx] < 0) {
                    campo[ny * largura + nx] = campo[i] + 1
                    fila[fim++] = ny * largura + nx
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

        /** O `nome:` do cabeçalho de [id] (em inglês), sem ler o mapa inteiro: é o que a interface mostra. */
        fun nomeDe(id: String): String = recurso(id).lineSequence().first { it.startsWith("nome:") }.substringAfter(':').trim()

        /** Os mapas de teste, que o sorteio não toca (a vitrine nem está no índice). */
        private val FORA_DO_SORTEIO = setOf("exemplo", "vitrine")

        /** Os mapas que o sorteio escolhe: o índice sem os de teste (sem outro, o próprio índice, para o jogo nunca ficar sem mapa). */
        val sorteaveis: List<String> get() = (ids - FORA_DO_SORTEIO).ifEmpty { ids }

        /**
         * O mapa de uma partida nova: um dos [entre], sorteado com [azar], nunca o [ultimo] (o da partida anterior, `null` na primeira);
         * quem guarda o último é a tela.
         */
        fun sortear(ultimo: String?, azar: Random = Random.Default, entre: List<String> = sorteaveis): String {
            require(entre.isNotEmpty()) { "não há mapa para sortear" }
            return entre.filter { it != ultimo }.ifEmpty { entre }.random(azar)
        }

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
                teto = kv["teto"],
                telhado = kv["telhado"],
                janela = "janela" in kv,
            )
            require(c.piso in Pisos.todas) { "piso '${c.piso}' não existe" }
            require(c.parede == null || c.parede in Paredes.todas) { "parede '${c.parede}' não existe" }
            require(c.altura in listOf(0.5f, 1f, 1.5f, 2f, 3f, 4f)) { "altura ${c.altura}: só 0.5, 1, 1.5, 2, 3 ou 4" }
            require(!c.porta || c.parede != null) { "porta precisa de parede=" }
            require(!c.janela || c.parede != null) { "janela precisa de parede=" }
            require(c.teto == null || c.teto in Pisos.todas) { "teto '${c.teto}' não existe (é um nome de piso)" }
            require(c.telhado == null || c.telhado in Paredes.todas) { "telhado '${c.telhado}' não existe (é um nome de parede)" }
            require(c.objeto == null || objetoDe(c.objeto) != null || VEICULOS.any { it.id == c.objeto }) { "objeto '${c.objeto}' não existe" }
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
                campo("id"), campo("nome"), campo("tema"), ponto(campo("nascer")), Math.toRadians(cabecalho["olhar"]?.toDouble() ?: 0.0), ponto(campo("marco")),
                campo("circuito").split(' ').filter { it.isNotEmpty() }.map(::ponto), lugares, largura, linhasDaGrade.size, grade,
            )
            require(mapa.tema in TEMAS.map { it.id }) { "tema '${mapa.tema}' não existe" }
            return mapa
        }
    }
}
