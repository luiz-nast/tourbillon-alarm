package com.implacavel.alarme.jogo

import java.lang.management.ManagementFactory
import java.util.concurrent.AbstractExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Um executor que roda no próprio chamador: a thread é uma só, então os bytes alocados dela são todos do render. */
private class NoChamador : AbstractExecutorService() {
    override fun execute(r: Runnable) = r.run()
    override fun shutdown() = Unit
    override fun shutdownNow() = emptyList<Runnable>()
    override fun isShutdown() = false
    override fun isTerminated() = false
    override fun awaitTermination(t: Long, u: TimeUnit) = true
}

/** Um bairro de 192 x 192: ruas, quarteirões de casas de tijolo com porta (e, com [interior], janela, teto e telhado). */
internal fun bairroDeTeste(interior: Boolean): Mapa {
    val n = 192
    val g = Array(n) { CharArray(n) { '.' } }
    for (i in 0 until n) for (j in 0 until n) if (i % 32 in 0..3 || j % 32 in 0..3) g[i][j] = '='
    for (i in 0 until n) { g[i][0] = '#'; g[i][n - 1] = '#'; g[0][i] = '#'; g[n - 1][i] = '#' }
    for (by in 0 until 6) for (bx in 0 until 6) {
        val x0 = bx * 32 + 8
        val y0 = by * 32 + 8
        for (y in y0 until y0 + 12) for (x in x0 until x0 + 16) {
            val borda = x == x0 || x == x0 + 15 || y == y0 || y == y0 + 11
            g[y][x] = when {
                !borda -> if (interior) 'c' else '.'
                y == y0 + 11 && x == x0 + 8 -> 'D'
                interior && (x - x0) % 4 == 2 && y != y0 + 11 -> 'W'
                else -> 'b'
            }
        }
        for (k in 0 until 5) g[y0 + 14 + k % 2][x0 + 2 + k * 3] = 'm'
    }
    val legenda = buildString {
        appendLine(".: piso=grama\n=: piso=caminho\n#: parede=pedra\nb: parede=tijolo")
        appendLine("D: piso=caminho parede=porta porta\nm: piso=grama parede=madeira altura=0.5")
        append(if (interior) "c: piso=assoalho teto=forro\nW: piso=grama parede=tijolo janela telhado=telha\n" else "c: piso=terra\nW: piso=grama parede=tijolo\n")
    }
    return Mapa.ler(
        "id: bairro\nnome: Bairro\ntema: floresta\nnascer: 2 2\nmarco: 2 2\ncircuito: 2,2 2,30 30,30 30,2\nlegenda:\n" +
            legenda + "grade:\n" + g.joinToString("\n") { String(it) },
    )
}

/** A cena pesada: 40 bichos, 300 sprites, a câmera girando na rua e dentro de uma casa. */
internal fun cenaPesada(interior: Boolean): Pair<Partida, List<Pair<Double, Double>>> {
    val p = Partida(bairroDeTeste(interior), 70, Dificuldade.NORMAL, 3)
    val m = p.mapa
    var s = 12345L
    fun sorteio(): Double { s = s * 6364136223846793005L + 1442695040888963407L; return ((s ushr 33) % 10000) / 10000.0 }
    val (cx, cy) = 40.5 to 36.5 // na rua, junto de duas casas
    var bichos = 0
    var objetos = 0
    while (bichos < 40 || objetos < 260) {
        val x = cx + (sorteio() - 0.5) * 36
        val y = cy + (sorteio() - 0.5) * 36
        if (m.celula(x.toInt(), y.toInt()).parede != null) continue
        if (bichos < 40) { p.bichos += Bicho(RASTEJO, x, y).apply { idade = 1.5 }; bichos++ } else { p.objetos += ObjetoVivo(BARRIL, x, y); objetos++ }
    }
    return p to listOf(cx to cy, 8.0 + 8 to 8.0 + 6) // rua e dentro da casa do canto
}

/** Uma sala de teste: linhas da grade e a legenda (o resto do cabeçalho é fixo). */
internal fun sala(legenda: String, vararg linhas: String) =
    Mapa.ler("id: t\nnome: T\ntema: floresta\nnascer: 1 1\nmarco: 1 1\ncircuito: 1,1 1,2 2,2 2,1\nlegenda:\n$legenda\ngrade:\n${linhas.joinToString("\n")}")

private const val W = 390
private const val H = 180

private fun quadro(p: Partida, x: Double, y: Double, angulo: Double, faixas: Int = 1): IntArray {
    p.jogador.x = x; p.jogador.y = y; p.jogador.angulo = angulo
    val pixels = IntArray(W * H)
    Render(NoChamador(), faixas).renderizar(pixels, W, H, p)
    return pixels
}

private fun r(c: Int) = (c shr 16) and 255
private fun g(c: Int) = (c shr 8) and 255
private fun b(c: Int) = c and 255
private fun brilho(c: Int) = r(c) + g(c) + b(c)
private fun diferentes(a: IntArray, c: IntArray) = a.indices.count { a[it] != c[it] }

class RenderTest {
    private fun medir(ponto: Int): Double {
        val (p, poses) = cenaPesada(interior = true)
        val (x, y) = poses[ponto]
        p.jogador.x = x; p.jogador.y = y
        val render = Render(NoChamador())
        val pixels = IntArray(W * H)
        val tempos = DoubleArray(400)
        for (q in 0 until 150 + tempos.size) {
            p.jogador.angulo = q * 0.09 % (2 * PI)
            val t0 = System.nanoTime()
            render.renderizar(pixels, W, H, p)
            if (q >= 150) tempos[q - 150] = (System.nanoTime() - t0) / 1e6
        }
        tempos.sort()
        return tempos[tempos.size / 2]
    }

    @Test fun motorGastaAteSeisMsPorQuadroNumaThread() {
        val rua = medir(0)
        val casa = medir(1)
        println("RENDER ${W}x$H, 40 bichos e 300 sprites, mediana: rua %.2f ms, dentro de casa %.2f ms".format(rua, casa))
        assertTrue("rua $rua ms", rua <= 6.0)
        assertTrue("casa $casa ms", casa <= 6.0)
    }

    @Test fun naoAlocaNadaPorQuadroDepoisDeAquecido() {
        val (p, poses) = cenaPesada(interior = true)
        p.particulas.gosma(40.0, 36.0, 0.5, 0xFF33CC66.toInt(), 300)
        p.tremer(1.0)
        p.ferir(5.0)
        p.jogador.vida = 100.0
        p.passo(1.0 / 30, Entrada(atirar = true)) // o flash do cano fica ligado: o render não anda o tempo
        val render = Render(NoChamador())
        val pixels = IntArray(W * H)
        val bean = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
        fun alocado() = bean.getThreadAllocatedBytes(Thread.currentThread().id)
        fun quadros(n: Int) = repeat(n) { q ->
            val (x, y) = poses[q % 2]
            p.jogador.x = x; p.jogador.y = y; p.jogador.angulo = q * 0.1
            render.renderizar(pixels, W, H, p)
        }
        quadros(300)
        val antes = alocado()
        quadros(200)
        val bytes = alocado() - antes
        println("RENDER alocou $bytes bytes em 200 quadros")
        assertTrue("alocou $bytes bytes em 200 quadros", bytes <= 2048)
    }

    @Test fun comPoolDeVerdadeAFilaDoExecutorEAUnicaAlocacaoPorQuadro() {
        // O NoChamador não vê o que o executor da tela aloca ao receber as faixas (um nó de fila por faixa e por fase): aqui, com 4 faixas, a thread que chama paga
        val pool = Executors.newFixedThreadPool(4)
        try {
            val (p, poses) = cenaPesada(interior = true)
            val render = Render(pool, 4)
            val pixels = IntArray(W * H)
            val bean = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
            fun quadros(n: Int) = repeat(n) { q -> p.jogador.x = poses[q % 2].first; p.jogador.y = poses[q % 2].second; p.jogador.angulo = q * 0.1; render.renderizar(pixels, W, H, p) }
            quadros(300)
            val antes = bean.getThreadAllocatedBytes(Thread.currentThread().id)
            quadros(200)
            val porQuadro = (bean.getThreadAllocatedBytes(Thread.currentThread().id) - antes) / 200
            println("RENDER com pool de 4: $porQuadro bytes por quadro na thread que chama")
            assertTrue("$porQuadro bytes por quadro", porQuadro <= 1024)
        } finally { pool.shutdownNow() }
    }

    @Test fun faixasEmParaleloDaoOMesmoQuadroQueUmaSo() {
        val pool = Executors.newFixedThreadPool(4)
        try {
            val (p, poses) = cenaPesada(interior = true)
            val (x, y) = poses[0]
            val umaSo = quadro(p, x, y, 0.7)
            val pixels = IntArray(W * H)
            Render(pool, 4).renderizar(pixels, W, H, p)
            assertArrayEquals(umaSo, pixels)
        } finally { pool.shutdownNow() }
    }

    @Test fun tetoPintaDentroDeCasaESemTetoOCeuAparece() {
        val com = Partida(sala(".: piso=assoalho teto=forro\n#: parede=tijolo", "#########", "#.......#", "#########"), 10, Dificuldade.NORMAL, 1)
        val sem = Partida(sala(".: piso=assoalho\n#: parede=tijolo", "#########", "#.......#", "#########"), 10, Dificuldade.NORMAL, 1)
        val topoCom = quadro(com, 3.5, 1.5, 0.0)[3 * W + W / 2]
        val topoSem = quadro(sem, 3.5, 1.5, 0.0)[3 * W + W / 2]
        assertTrue("teto bege: r > b", r(topoCom) > b(topoCom))
        assertTrue("sem teto, céu azul: b > r", b(topoSem) > r(topoSem))
    }

    @Test fun bichoFicaForaDoCorteDeSpritesMesmoComMuitosObjetos() {
        val legenda = ".: piso=grama\nB: piso=grama objeto=barril"
        val grade = Array(40) { y -> if (y == 0) ".".repeat(60) else "B".repeat(60) }
        val p = Partida(sala(legenda, *grade), 10, Dificuldade.NORMAL, 1)
        assertTrue("a cena tem de passar do corte", p.objetos.size > Render.MAX_SPRITES)
        val vazio = quadro(p, 30.0, 0.5, PI / 2)
        p.bichos += Bicho(RASTEJO, 30.0, 4.0).apply { idade = 1.5 }
        assertTrue("o bicho tem de aparecer", diferentes(vazio, quadro(p, 30.0, 0.5, PI / 2)) > 30)
    }

    /** O bando nasce na tela, longe: o recém-nascido é transparente na idade 0 (o quadro é o do campo vazio), se firma em 1,5 s e dali em diante o bicho é o mesmo. */
    @Test fun oBichoRecemNascidoSurgeDoFundo() {
        val p = Partida(sala(".: piso=grama", "..........", "..........", ".........."), 10, Dificuldade.NORMAL, 1)
        val vazio = quadro(p, 1.5, 1.5, 0.0)
        val b = Bicho(RASTEJO, 7.5, 1.5).also { p.bichos += it }
        val quadros = listOf(0.0, 0.75, 1.5, 3.0).map { idade -> b.idade = idade; quadro(p, 1.5, 1.5, 0.0) }
        assertEquals("na idade 0 o bicho some no fundo, sem silhueta nem sombra", 0, diferentes(vazio, quadros[0]))
        assertTrue("o recém-nascido tem de diferir do crescido", diferentes(quadros[0], quadros[2]) > 30)
        assertTrue("no meio do caminho ainda é outro quadro", diferentes(quadros[1], quadros[2]) > 30 && diferentes(quadros[1], quadros[0]) > 30)
        assertEquals("passado o tempo de surgir o bicho não muda mais", 0, diferentes(quadros[2], quadros[3]))
    }

    @Test fun janelaDeixaVerOBichoAtrasETingeODeAzul() {
        val legenda = ".: piso=grama\nW: piso=grama parede=tijolo janela"
        val grade = arrayOf(".......", ".......", "...W...", ".......", ".......")
        val com = Partida(sala(legenda, *grade), 10, Dificuldade.NORMAL, 1)
        val aberta = Partida(sala(".: piso=grama\nW: piso=grama", *grade), 10, Dificuldade.NORMAL, 1)
        val vazio = quadro(com, 3.5, 4.2, -PI / 2)
        com.bichos += Bicho(RASTEJO, 3.5, 0.7).apply { idade = 1.5 }
        val comBicho = quadro(com, 3.5, 4.2, -PI / 2)
        assertTrue("o bicho atrás do vidro tem de aparecer", diferentes(vazio, comBicho) > 30)
        // O vidro sobre a grama (logo abaixo do horizonte) é mais azul que a grama a céu aberto
        val x = W / 2 - 40
        val y = H / 2 + 5
        val vidro = vazio[y * W + x]
        val livre = quadro(aberta, 3.5, 4.2, -PI / 2)[y * W + x]
        assertTrue("vidro ${vidro.toString(16)} livre ${livre.toString(16)}", b(vidro) - r(vidro) > b(livre) - r(livre) + 20)
    }

    @Test fun telhadoSoApareceDeForaEPorDentroNaoMuda() {
        val grade = arrayOf("#########", "#.......#", "#########")
        val com = Partida(sala(".: piso=assoalho teto=forro\n#: parede=tijolo telhado=telha", *grade), 10, Dificuldade.NORMAL, 1)
        val sem = Partida(sala(".: piso=assoalho teto=forro\n#: parede=tijolo", *grade), 10, Dificuldade.NORMAL, 1)
        assertArrayEquals("por dentro", quadro(sem, 3.5, 1.5, 0.0), quadro(com, 3.5, 1.5, 0.0))
        val fora = ".: piso=grama\n#: parede=tijolo telhado=telha"
        val foraSem = ".: piso=grama\n#: parede=tijolo"
        val aberto = arrayOf("...", ".#.", "...", "...", "...", "...")
        assertTrue("por fora", diferentes(quadro(Partida(sala(fora, *aberto), 10, Dificuldade.NORMAL, 1), 1.5, 5.0, -PI / 2), quadro(Partida(sala(foraSem, *aberto), 10, Dificuldade.NORMAL, 1), 1.5, 5.0, -PI / 2)) > 200)
    }

    @Test fun bichoAtrasDePortaAbertaOuParedeQuebradaAparece() {
        for (obstaculo in listOf("D: piso=terra parede=porta porta", "D: piso=terra parede=tijolo quebravel")) {
            val p = Partida(sala(".: piso=terra\n#: parede=pedra\n$obstaculo", "###########", "#..D......#", "###########"), 10, Dificuldade.NORMAL, 1)
            val vazio = quadro(p, 1.5, 1.5, 0.0)
            p.bichos += Bicho(RASTEJO, 6.5, 1.5).apply { idade = 1.5 }
            assertEquals("fechada esconde: $obstaculo", 0, diferentes(vazio, quadro(p, 1.5, 1.5, 0.0)))
            p.abertura[1 * 11 + 3] = 1f
            val aberta = quadro(p, 1.5, 1.5, 0.0)
            p.bichos.clear()
            assertTrue("aberta mostra: $obstaculo", diferentes(quadro(p, 1.5, 1.5, 0.0), aberta) > 100)
        }
    }

    @Test fun sombraEscureceOChaoSobOPe() {
        val p = Partida(sala(".: piso=grama", ".........", ".........", "........."), 10, Dificuldade.NORMAL, 1)
        val sem = quadro(p, 1.5, 1.5, 0.0)
        p.objetos += ObjetoVivo(BARRIL, 5.5, 2.5) // a 4 células, 1 para a direita: a coluna 260, fora da arma na mão
        val com = quadro(p, 1.5, 1.5, 0.0)
        val pe = (H / 2 + (0.5 * (W / 1.5) / 4).toInt() + 1) * W + 260 // a linha logo abaixo do pé
        assertTrue("sombra: ${brilho(com[pe])} contra ${brilho(sem[pe])}", brilho(com[pe]) < brilho(sem[pe]) - 20)
    }

    @Test fun flashDoCanoClareiaPorCinquentaMilissegundos() {
        val p = Partida(sala(".: piso=terra", ".........", ".........", "........."), 10, Dificuldade.NORMAL, 1)
        p.passo(1.0 / 30, Entrada(atirar = true))
        val aceso = quadro(p, 1.5, 1.5, 0.0)
        repeat(4) { p.passo(1.0 / 30, Entrada()) }
        val apagado = quadro(p, 1.5, 1.5, 0.0)
        assertTrue("${aceso.sumOf { brilho(it) }} contra ${apagado.sumOf { brilho(it) }}", aceso.sumOf { brilho(it).toLong() } > apagado.sumOf { brilho(it).toLong() } * 105 / 100)
    }

    @Test fun danoEscureceAsBordasDeVermelho() {
        val p = Partida(sala(".: piso=terra", ".........", ".........", "........."), 10, Dificuldade.NORMAL, 1)
        val normal = quadro(p, 1.5, 1.5, 0.0)
        p.ferir(30.0)
        val ferido = quadro(p, 1.5, 1.5, 0.0)
        val canto = 5 * W + 5
        assertTrue("o canto escurece", brilho(ferido[canto]) < brilho(normal[canto]))
        assertTrue("e fica vermelho", r(ferido[canto]) - g(ferido[canto]) > r(normal[canto]) - g(normal[canto]))
        assertTrue("o centro quase não muda", brilho(ferido[(H / 2) * W + W / 2]) > brilho(normal[(H / 2) * W + W / 2]) * 7 / 10)
    }

    @Test fun tremorMexeNoQuadroEPassa() {
        val p = Partida(sala(".: piso=terra\n#: parede=pedra", "...#.....", "...#.....", "...#....."), 10, Dificuldade.NORMAL, 1)
        val parado = quadro(p, 1.5, 1.5, 0.0)
        p.tremer(1.0)
        assertTrue("treme", diferentes(parado, quadro(p, 1.5, 1.5, 0.0)) > 500)
        repeat(30) { p.passo(1.0 / 30, Entrada()) }
        assertEquals(0.0, p.tremor, 1e-9)
    }

    @Test fun oAlcanceSegueANevoa() {
        val p = Partida(sala(".: piso=terra\n#: parede=pedra", "...........#", "...........#", "...........#"), 10, Dificuldade.NORMAL, 1)
        val limpo = quadro(p, 0.5, 1.5, 0.0)[(H / 2) * W + W / 2]
        assertNotEquals("com visibilidade total a parede aparece", p.tema.nevoa, limpo)
        p.visibilidade = 0.3 // o alcance cai a 7,8 células: a parede a 11 já é névoa pura
        val denso = quadro(p, 0.5, 1.5, 0.0)[(H / 2) * W + W / 2]
        assertEquals(p.tema.nevoa, denso)
        assertFalse(denso == limpo)
    }

    @Test fun sombraDeSpriteGrandePertoNuncaClareiaOChao() {
        // O chefe (1,8 de largura) a 0,64 de profundidade e 50 graus: rx * ry passa de 46341 e a conta da elipse estourava Int.
        // O quadro é alto (600) para o pé do chefe ficar na tela: embaixo dele só há sombra.
        val p = Partida(sala(".: piso=terra", "...........", "...........", "..........."), 10, Dificuldade.NORMAL, 1)
        fun alto(): IntArray {
            p.jogador.x = 1.5; p.jogador.y = 1.5; p.jogador.angulo = 0.0
            return IntArray(W * 600).also { Render(NoChamador()).renderizar(it, W, 600, p) }
        }
        val sem = alto()
        p.bichos += Bicho(p.tema.chefe, 1.5 + 0.64, 1.5 + 0.77).apply { idade = 1.5 }
        val com = alto()
        val pe = 300 + (0.5 * (W / 1.5) / 0.64).toInt()
        var escurecidos = 0
        for (y in pe + 2 until 600) for (x in 0 until W) {
            assertTrue("pixel ($x, $y) clareou", brilho(com[y * W + x]) <= brilho(sem[y * W + x]))
            if (brilho(com[y * W + x]) < brilho(sem[y * W + x])) escurecidos++
        }
        assertTrue("a sombra aparece embaixo do pé: $escurecidos", escurecidos > 500)
    }

    /** Todos os pixels das colunas [x0, x1) e linhas [y0, y1) são iguais nos dois quadros? */
    private fun iguaisNaBanda(a: IntArray, c: IntArray, x0: Int, x1: Int, y0: Int, y1: Int) =
        (y0 until y1).all { y -> (x0 until x1).all { x -> a[y * W + x] == c[y * W + x] } }

    @Test fun janelaQuebradaMantemAVergaOPeitorilEPintaSemVidro() {
        val legenda = ".: piso=grama\nW: piso=grama parede=tijolo janela"
        val grade = arrayOf(".......", ".......", "...W...", ".......", ".......", ".......", ".......")
        val p = Partida(sala(legenda, *grade), 10, Dificuldade.NORMAL, 1)
        // A 3,2 células a parede de 1,5 tem 121 linhas, do 9 ao 130, e o vidro vai do 47 ao 94; a janela cai nas colunas 203 a 284 (o montante em 243), à direita da arma na mão (até 249 de 82 para baixo)
        val inteira = quadro(p, 2.9, 6.2, -PI / 2)
        p.vidroQuebrado[2 * 7 + 3] = true
        val quebrada = quadro(p, 2.9, 6.2, -PI / 2)
        assertTrue("a verga continua igual", iguaisNaBanda(inteira, quebrada, 255, 270, 12, 40))
        assertTrue("o peitoril continua igual", iguaisNaBanda(inteira, quebrada, 255, 270, 108, 126))
        assertFalse("o vidro some", iguaisNaBanda(inteira, quebrada, 255, 270, 60, 80))
    }

    @Test fun telhadoSomePorFaceEntaoSoAparecePorForaDaCasaVizinha() {
        // A parede de baixo da casa, vista de dentro (célula com teto) não leva telha; a mesma parede vista de fora leva
        val legenda = ".: piso=grama\n#: parede=tijolo telhado=telha\ni: piso=assoalho teto=forro"
        val grade = arrayOf("#####", "#iii#", "#####", ".....", ".....", ".....")
        val p = Partida(sala(legenda, *grade), 10, Dificuldade.NORMAL, 1)
        val semTelhado = Partida(sala(legenda.replace(" telhado=telha", ""), *grade), 10, Dificuldade.NORMAL, 1)
        assertArrayEquals("de dentro não há telha", quadro(semTelhado, 2.5, 1.5, PI / 2), quadro(p, 2.5, 1.5, PI / 2))
        assertTrue("de fora há telha", diferentes(quadro(p, 2.5, 5.5, -PI / 2), quadro(semTelhado, 2.5, 5.5, -PI / 2)) > 200)
    }

    @Test fun bichoAtrasDeJanelaAtrasDeMuretaSoAparecePeloVidro() {
        val legenda = ".: piso=grama\nW: piso=grama parede=tijolo janela\nm: piso=grama parede=madeira altura=1"
        val grade = arrayOf(".......", ".......", "...W...", "...m...", ".......", ".......", ".......")
        val p = Partida(sala(legenda, *grade), 10, Dificuldade.NORMAL, 1)
        val vazio = quadro(p, 2.9, 6.2, -PI / 2)
        p.bichos += Bicho(p.tema.chefe, 3.5, 0.7).apply { idade = 1.5 } // alto (2,0): sairia por cima da mureta, sobre o tijolo acima do vidro
        val com = quadro(p, 2.9, 6.2, -PI / 2)
        assertTrue("a verga não leva sprite", iguaisNaBanda(vazio, com, 205, 265, 12, 44))
    }

    private val PINHEIRO_ALTO = OBJETOS_DA_FLORESTA.first { it.id == "pinheiro-alto" }

    /** Uma árvore alta atrás de uma parede, vista de dentro de uma sala com teto ou pela janela de uma cabana, não aparece. */
    @Test fun arvoreAltaAtrasDeParedeNaoApareceDeDentroNemPelaJanela() {
        fun iguais(legenda: String, grade: Array<String>, x: Double, y: Double, angulo: Double, arvore: Pair<Double, Double>) {
            val p = Partida(sala(legenda, *grade), 10, Dificuldade.NORMAL, 1)
            val sem = quadro(p, x, y, angulo)
            p.objetos += ObjetoVivo(PINHEIRO_ALTO, arvore.first, arvore.second)
            assertArrayEquals(sem, quadro(p, x, y, angulo))
        }
        iguais(".: piso=assoalho teto=forro\n#: parede=tijolo altura=1.5", arrayOf("###########", "#.........#", "###########", "...........", "..........."), 3.5, 1.5, PI / 2, 3.5 to 3.8)
        // pela janela de uma cabana, vista de fora: a árvore atrás da parede do fundo fica tapada por ela
        iguais(".: piso=grama\nc: piso=assoalho teto=forro\nW: piso=grama parede=tijolo janela altura=1.5\n#: parede=tijolo altura=1.5", arrayOf(".......", "#######", "#ccccc#", "###W###", ".......", ".......", "......."), 3.5, 5.5, -PI / 2, 3.5 to 0.5)
    }

    @Test fun arvoreAltaAtrasDeParedeVistaDeForaAindaApareceAcimaDela() {
        val p = Partida(sala(".: piso=grama\n#: parede=tijolo altura=1.5", "...", ".#.", "...", "...", "...", "..."), 10, Dificuldade.NORMAL, 1)
        val sem = quadro(p, 1.5, 5.0, -PI / 2)
        p.objetos += ObjetoVivo(PINHEIRO_ALTO, 1.5, 0.5)
        assertTrue(diferentes(sem, quadro(p, 1.5, 5.0, -PI / 2)) > 30)
    }

    @Test fun arvoreAltaAtrasDeParedeAlemDaCopaNaoApareceAcimaDela() {
        val linhas = arrayOf("...", "###") + Array(17) { "..." }
        val p = Partida(sala(".: piso=grama\n#: parede=tijolo altura=1.5", *linhas), 10, Dificuldade.NORMAL, 1)
        val sem = quadro(p, 1.5, 17.5, -PI / 2)
        p.objetos += ObjetoVivo(PINHEIRO_ALTO, 1.5, 0.5)
        assertArrayEquals(sem, quadro(p, 1.5, 17.5, -PI / 2))
    }

    @Test fun aCopaAtrasDeParedeSomeAosPoucosNasUltimasCelulas() {
        val linhas = arrayOf("...", "###") + Array(17) { "..." }
        val p = Partida(sala(".: piso=grama\n#: parede=tijolo altura=1.5", *linhas), 10, Dificuldade.NORMAL, 1)
        fun copa(d: Double): Int {
            val sem = quadro(p, 1.5, 0.5 + d, -PI / 2)
            p.objetos += ObjetoVivo(PINHEIRO_ALTO, 1.5, 0.5)
            return diferentes(sem, quadro(p, 1.5, 0.5 + d, -PI / 2)).also { p.objetos.clear() }
        }
        val perto = copa(10.5)
        val meio = copa(13.0)
        assertTrue("some aos poucos: $perto, $meio", meio in 1 until perto)
        assertEquals("depois do alcance, nada", 0, copa(14.5))
    }

    /** Corredor de leste a oeste: um muro de [alturaDoMuro] na frente (a 1,5 célula), a parede de 1,5 e o bicho atrás dela; o quadro não pode mudar com ele. */
    private fun vazamento(topo: String, alturaDoMuro: String, bicho: (Partida) -> Bicho): Int {
        val legenda = ".: piso=terra\n#: parede=pedra\nm: piso=terra parede=madeira altura=$alturaDoMuro\nT: parede=pedra altura=2"
        val p = Partida(sala(legenda, topo, "#..m..#...#", "###########"), 10, Dificuldade.NORMAL, 1)
        val vazio = quadro(p, 1.5, 1.5, 0.0)
        p.bichos += bicho(p)
        return diferentes(vazio, quadro(p, 1.5, 1.5, 0.0))
    }

    @Test fun bichoAtrasDeMuretaEParedeBaixaNaoVazaPelaFaceDaParedeComTorreNoMapa() {
        // a torre de 2 no canto: nenhuma parede de 1,5 fecha o raio, e a mureta de 0,5 é mais baixa que a parede atrás dela
        assertEquals(0, vazamento("T##########", "0.5") { Bicho(RASTEJO, 8.5, 1.5).apply { idade = 1.5 } })
    }

    @Test fun chefeAtrasDaParedeQueFechaComMuroBaixoNaFrenteNaoVazaPelaFaceDoMuro() {
        assertEquals(0, vazamento("###########", "1") { Bicho(it.tema.chefe, 8.5, 1.5).apply { idade = 1.5 } })
    }

    /** De dentro de uma sala com teto, o que é alto atrás da parede (palmeira, poste, farol, o chefe) não pinta o forro acima do topo dela. */
    @Test fun spriteAltoAtrasDaParedeDaSalaNaoApareceNoForro() {
        val legenda = ".: piso=assoalho teto=forro\n#: parede=tijolo altura=1.5\no: piso=grama"
        val grade = arrayOf("###########", "#.........#", "###########") + Array(8) { "ooooooooooo" }
        val p = Partida(sala(legenda, *grade), 10, Dificuldade.NORMAL, 1)
        val sem = quadro(p, 3.5, 1.5, PI / 2)
        val antes = p.objetos.size
        listOf("palmeira" to 4.5, "farol" to 5.5, "poste" to 6.5).forEach { (id, y) ->
            p.objetos += ObjetoVivo(objetoDe(id)!!, 3.5, y)
            assertArrayEquals("$id mexeu no quadro", sem, quadro(p, 3.5, 1.5, PI / 2))
            p.objetos.removeAt(antes)
        }
        p.bichos += Bicho(p.tema.chefe, 3.5, 5.5).apply { idade = 1.5 }
        assertArrayEquals("o chefe mexeu no quadro", sem, quadro(p, 3.5, 1.5, PI / 2))
    }

    /** Pela janela de dentro de uma cabana a árvore alta lá fora só se vê pelo vidro: acima do topo da parede é forro. */
    @Test fun arvoreAltaLaForaNaoApareceNoForroPelaJanelaDeDentro() {
        val legenda = ".: piso=assoalho teto=forro\nW: piso=grama parede=tijolo janela altura=1.5\n#: parede=tijolo altura=1.5\no: piso=grama"
        val grade = Array(4) { "ooooooooooo" } + "#####W#####" + Array(6) { "#.........#" } + "###########"
        val p = Partida(sala(legenda, *grade), 10, Dificuldade.NORMAL, 1)
        val sem = quadro(p, 5.5, 10.5, -PI / 2)
        p.objetos += ObjetoVivo(PINHEIRO_ALTO, 5.5, 1.5)
        assertTrue("acima do topo da parede só há forro", iguaisNaBanda(sem, quadro(p, 5.5, 10.5, -PI / 2), 0, W, 0, 41))
    }

    /** Pela porta aberta de dentro da sala o pinheiro lá fora só se vê pelo vão: acima do topo da porta é forro. */
    @Test fun arvoreAltaLaForaNaoApareceNoForroPelaPortaAbertaDeDentro() {
        val legenda = ".: piso=assoalho teto=forro\nP: piso=assoalho parede=tijolo altura=1.5 porta teto=forro\n#: parede=tijolo altura=1.5\no: piso=grama"
        val grade = Array(4) { "ooooooooooo" } + "#####P#####" + Array(6) { "#.........#" } + "###########"
        val p = Partida(sala(legenda, *grade), 10, Dificuldade.NORMAL, 1)
        p.abertura[4 * 11 + 5] = 1f
        val sem = quadro(p, 5.5, 10.5, -PI / 2)
        p.objetos += ObjetoVivo(PINHEIRO_ALTO, 5.5, 1.5)
        val com = quadro(p, 5.5, 10.5, -PI / 2)
        assertTrue("acima do vão da porta (a face de lá, linha 50) só há forro", iguaisNaBanda(sem, com, 0, W, 0, 50))
        assertTrue("pelo vão a árvore se vê", diferentes(sem, com) > 0)
    }

    /** Uma cobertura (teto sem parede): o que é alto além da borda dela não aparece sobre o forro. */
    @Test fun spriteAltoAlemDaBordaDaCoberturaNaoApareceNoForro() {
        val legenda = ".: piso=grama\nc: piso=assoalho teto=forro"
        val grade = arrayOf("...", "...") + Array(7) { "ccc" }
        val p = Partida(sala(legenda, *grade), 10, Dificuldade.NORMAL, 1)
        val sem = quadro(p, 1.5, 8.5, -PI / 2)
        listOf("poste", "palmeira").forEach { id ->
            p.objetos += ObjetoVivo(objetoDe(id)!!, 1.5, 1.5)
            val com = quadro(p, 1.5, 8.5, -PI / 2)
            p.objetos.removeAt(p.objetos.size - 1)
            assertTrue("$id pinta o forro", iguaisNaBanda(sem, com, 0, W, 0, 40)) // a borda de lá do forro cai na linha 45
            assertTrue("$id some de vez", diferentes(sem, com) > 0)
        }
    }

    /** Dois forros na mesma linha, com o ar livre no meio: o vão da cobertura de perto não se junta ao do forro de longe, e o poste no ar livre não pinta a cobertura. */
    @Test fun spriteNoArLivreEntreDoisForrosNaoApareceNaCobertura() {
        val legenda = ".: piso=grama\nc: piso=assoalho teto=forro"
        val grade = arrayOf("ccc", "ccc") + Array(8) { "..." } + Array(7) { "ccc" }
        val p = Partida(sala(legenda, *grade), 10, Dificuldade.NORMAL, 1)
        val sem = quadro(p, 1.5, 16.5, -PI / 2)
        p.objetos += ObjetoVivo(objetoDe("poste")!!, 1.5, 9.5)
        assertTrue("o poste pinta o forro", iguaisNaBanda(sem, quadro(p, 1.5, 16.5, -PI / 2), 0, W, 0, 50))
    }

    /** O marco visto de dentro de um prédio da Cidade: nenhum pixel que não é céu muda acima do horizonte (o forro, o topo da parede). É céu o pixel que acompanha a cor do céu (também através do vidro): o quadro sem a torre sai duas vezes, com duas cores de céu. */
    @Test fun deDentroDosPrediosSemJanelaOMarcoSoPintaOCeuAteUmPixelDeArredondamento() {
        val mapa = Mapa.ler(javaClass.getResource("/mapas/cidade.txt")!!.readText().replace(" janela", "")) // sem janelas: pelo vidro o marco se vê de verdade
        val p = Partida(mapa, 70, Dificuldade.NORMAL, 1)
        val ceu = p.tema.ceu
        val guardado = ceu.copyOf()
        val torre = ObjetoVivo(objetoDe("torre-acesa")!!, mapa.marco.x, mapa.marco.y)
        try {
            p.objetos.clear() // sem os outros sprites: a névoa limitada de quem está na frente do marco é de propósito
            var vistas = 0
            for (cy in 0 until mapa.altura step 3) for (cx in 0 until mapa.largura step 3) {
                if (!mapa.celula(cx, cy).let { it.teto != null && it.parede == null }) continue
                val x = cx + 0.5
                val y = cy + 0.5
                for (d in listOf(-0.4, 0.0, 0.4)) {
                    val a = Math.atan2(mapa.marco.y - y, mapa.marco.x - x) + d
                    ceu.fill(0xFFFF00FF.toInt())
                    val sem = quadro(p, x, y, a)
                    p.objetos += torre
                    val com = quadro(p, x, y, a)
                    p.objetos.removeAt(p.objetos.size - 1)
                    ceu.fill(0xFF00FFFF.toInt())
                    val outro = quadro(p, x, y, a)
                    val fora = (0 until W * H / 2).count { sem[it] != com[it] && sem[it] == outro[it] } // acima do horizonte: o pé da torre pousa na linha dele
                    assertTrue("a torre pinta $fora pixels fora do céu em ($x, $y), olhando $d do marco", fora <= 2) // a borda do forro ainda arredonda uma linha em umas poucas vistas
                    vistas++
                }
            }
            assertTrue("poucas vistas: $vistas", vistas > 1000)
        } finally {
            guardado.copyInto(ceu)
        }
    }
}
