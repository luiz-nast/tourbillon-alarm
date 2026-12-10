package com.implacavel.alarme.jogo

import java.lang.management.ManagementFactory
import java.util.concurrent.AbstractExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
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
        "id: bairro\nnome: Bairro\ntema: exemplo\nnascer: 2 2\nmarco: 2 2\ncircuito: 2,2 2,30 30,30 30,2\nlegenda:\n" +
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
        if (bichos < 40) { p.bichos += Bicho(RASTEJO, x, y); bichos++ } else { p.objetos += ObjetoVivo(BARRIL, x, y); objetos++ }
    }
    return p to listOf(cx to cy, 8.0 + 8 to 8.0 + 6) // rua e dentro da casa do canto
}

/** Uma sala de teste: linhas da grade e a legenda (o resto do cabeçalho é fixo). */
internal fun sala(legenda: String, vararg linhas: String) =
    Mapa.ler("id: t\nnome: T\ntema: exemplo\nnascer: 1 1\nmarco: 1 1\ncircuito: 1,1 1,2 2,2 2,1\nlegenda:\n$legenda\ngrade:\n${linhas.joinToString("\n")}")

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

    @Test fun janelaDeixaVerOBichoAtrasETingeODeAzul() {
        val legenda = ".: piso=grama\nW: piso=grama parede=tijolo janela"
        val grade = arrayOf(".......", ".......", "...W...", ".......", ".......")
        val com = Partida(sala(legenda, *grade), 10, Dificuldade.NORMAL, 1)
        val aberta = Partida(sala(".: piso=grama\nW: piso=grama", *grade), 10, Dificuldade.NORMAL, 1)
        val vazio = quadro(com, 3.5, 4.2, -PI / 2)
        com.bichos += Bicho(RASTEJO, 3.5, 0.7)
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
            p.bichos += Bicho(RASTEJO, 6.5, 1.5)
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
}
