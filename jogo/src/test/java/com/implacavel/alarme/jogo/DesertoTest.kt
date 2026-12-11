package com.implacavel.alarme.jogo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** O mapa Deserto: a regra do tema (tempestade e areia movediça), o desenho do mapa, as peles dos bichos e a simulação com o piloto. */
class DesertoTest {
    private val dt = 1.0 / 30
    private val mapa = Mapa.carregar("deserto")

    private fun partida(meta: Int = 70) = Partida(mapa, meta, Dificuldade.NORMAL, 1).also { it.jogador.vida = 1e9 }

    /** Uma célula de areia movediça com mais quatro iguais à frente (a leste), para andar nela por 1,5 s. */
    private fun naAreia(): Pair<Int, Int> {
        for (y in 0 until mapa.altura) for (x in 0 until mapa.largura - 5) if ((0..5).all { mapa.celula(x + it, y).prende }) return x to y
        error("o Deserto não tem areia movediça com 6 células seguidas")
    }

    @Test fun aTempestadeFechaAVistaEVolta() {
        val r = RegraDoDeserto
        assertEquals(1.0, r.visibilidade(0.0), 1e-9)
        assertEquals(1.0, r.visibilidade(34.9), 1e-9)
        assertEquals(RegraDoDeserto.MINIMA, r.visibilidade(48.0), 1e-9)
        val subindo = r.visibilidade(39.0)
        assertTrue("sobe aos poucos: $subindo", subindo < 1.0 && subindo > RegraDoDeserto.MINIMA)
        assertEquals(1.0, r.visibilidade(61.5), 1e-9)
        assertEquals("o ciclo repete", r.visibilidade(48.0), r.visibilidade(48.0 + RegraDoDeserto.CICLO), 1e-9)
    }

    @Test fun aRegraLigaAVisibilidadeDaPartida() {
        val p = partida()
        val regra = RegraDoDeserto()
        repeat((20 / dt).toInt()) { regra.passo(p, dt) }
        assertEquals("céu limpo aos 20 s", 1.0, p.visibilidade, 1e-9)
        repeat((28 / dt).toInt()) { regra.passo(p, dt) }
        assertEquals("auge da tempestade aos 48 s", RegraDoDeserto.MINIMA, p.visibilidade, 0.01)
        repeat((20 / dt).toInt()) { regra.passo(p, dt) }
        assertEquals("a tempestade passou aos 68 s", 1.0, p.visibilidade, 1e-9)
    }

    @Test fun aAreiaMovedicaPrendePorUmSegundoEDepoisSoltaDevagar() {
        val (x, y) = naAreia()
        val p = partida()
        p.jogador.x = x + 0.5; p.jogador.y = y + 0.5; p.jogador.angulo = 0.0
        repeat((0.9 / dt).toInt()) { p.passo(dt, Entrada(andarY = 1.0)) }
        assertEquals("preso: parado no lugar", x + 0.5, p.jogador.x, 1e-9)
        repeat((0.5 / dt).toInt()) { p.passo(dt, Entrada(andarY = 1.0)) } // passado 1 s, sai devagar
        val andou = p.jogador.x - (x + 0.5)
        assertTrue("saiu do lugar: $andou", andou > 0.2)
        assertTrue("mas devagar (45% da velocidade): $andou", andou < Partida.VELOCIDADE * 0.5 * RegraDoDeserto.FUNDO + 0.05)
    }

    @Test fun aAreiaMovedicaNaoEntraEmCasa() {
        val dentro = (0 until mapa.altura).flatMap { y -> (0 until mapa.largura).map { x -> x to y } }.filter { (x, y) -> mapa.celula(x, y).let { it.prende && it.teto != null } }
        assertTrue("areia movediça debaixo de teto: ${dentro.take(5)}", dentro.isEmpty())
    }

    @Test fun sairEPisarDeNovoPrendeDeNovo() {
        val (x, y) = naAreia()
        val p = partida()
        p.jogador.angulo = 0.0
        p.jogador.x = x + 0.5; p.jogador.y = y + 0.5
        repeat((1.3 / dt).toInt()) { p.passo(dt, Entrada()) }
        assertEquals("passado o segundo, só afunda", RegraDoDeserto.FUNDO, p.multChao, 1e-9)
        p.jogador.x = x - 3.0 // chão firme
        p.passo(dt, Entrada())
        assertEquals("fora da areia a velocidade volta", 1.0, p.multChao, 1e-9)
        p.jogador.x = x + 0.5
        p.passo(dt, Entrada(andarY = 1.0))
        assertEquals("pisou de novo: preso", 0.0, p.multChao, 1e-9)
    }

    @Test fun oMapaTemOTamanhoOsLugaresEOsBuggies() {
        assertEquals(160, mapa.largura)
        assertEquals(160, mapa.altura)
        assertTrue("lugares com nome: ${mapa.lugares.map { it.nome }}", mapa.lugares.size >= 7)
        val p = partida()
        assertTrue("buggies: ${p.veiculos.size}", p.veiculos.size >= 4 && p.veiculos.all { it.tipo === BUGGY })
        assertTrue("o marco é livre e fica na pirâmide", mapa.celula(mapa.marco.x.toInt(), mapa.marco.y.toInt()).passavel)
    }

    private val campo = mapa.distancias(mapa.nascer.x.toInt(), mapa.nascer.y.toInt())
    private fun livre(x: Int, y: Int) = mapa.celula(x, y).let { it.parede == null || it.porta } && campo[y * mapa.largura + x] >= 0

    /** Os lugares com muro, com o retângulo do muro (x0, y0, x1, y1). */
    private val recintos = mapOf("Broken Pyramid" to listOf(72, 22, 88, 38), "Temple Ruins" to listOf(118, 49, 146, 75), "Adobe Village" to listOf(104, 124, 140, 155), "Lost Station" to listOf(70, 128, 98, 153))

    @Test fun cadaLugarComMuroTemTresAberturasNoMuroAlcancaveisDeFora() {
        for ((nome, r) in recintos) {
            val (x0, y0, x1, y1) = r
            val contorno = (x0..x1).map { it to y0 } + (y0 + 1..y1).map { x1 to it } + (x1 - 1 downTo x0).map { it to y1 } + (y1 - 1 downTo y0 + 1).map { x0 to it }
            val abertas = contorno.map { (x, y) -> livre(x, y) }
            val aberturas = abertas.indices.count { abertas[it] && !abertas[(it + abertas.size - 1) % abertas.size] } // trechos seguidos de células livres no muro
            assertTrue("$nome: só $aberturas abertura(s) no muro", aberturas >= 3)
        }
    }

    @Test fun osLugaresSemMuroSaoAlcancaveisDeTresLadosDoCirculo() {
        for (l in mapa.lugares.filter { it.nome !in recintos }) {
            val lados = (0 until 8).count { k ->
                val a = k * PI / 4
                val cx = (l.x + cos(a) * l.raio).toInt()
                val cy = (l.y + sin(a) * l.raio).toInt()
                (-2..2).any { dx -> (-2..2).any { dy -> livre(cx + dx, cy + dy) } }
            }
            assertTrue("${l.nome}: só $lados de 8 lados com acesso", lados >= 3)
        }
    }

    @Test fun todaCelulaPassavelEOMarcoSaoAlcancaveisDoNascer() {
        val p = partida()
        val campo = p.distancias(mapa.nascer.x.toInt(), mapa.nascer.y.toInt())
        val presas = (0 until mapa.altura).flatMap { y -> (0 until mapa.largura).map { x -> x to y } }.filter { (x, y) -> !p.bloqueia(x, y) && campo[y * mapa.largura + x] < 0 && mapa.celula(x, y).objeto != "altar-extra" } // o altar escondido só abre a tiro
        assertTrue("células passáveis sem caminho do nascer: ${presas.take(8)}", presas.isEmpty())
        assertTrue("o marco", campo[mapa.marco.y.toInt() * mapa.largura + mapa.marco.x.toInt()] >= 0)
    }

    @Test fun oBuggyTambemFicaPresoNaAreiaMovedica() {
        val (x, y) = naAreia()
        val p = partida()
        p.veiculos.first().let { it.x = x + 0.5; it.y = y + 0.5 }
        p.jogador.x = x + 0.5; p.jogador.y = y + 0.5; p.jogador.angulo = 0.0
        p.dirigir()
        assertTrue("dentro do buggy", p.dirigindo != null)
        repeat((0.8 / dt).toInt()) { p.passo(dt, Entrada(andarY = 1.0)) }
        assertEquals("preso: o buggy não saiu do lugar", x + 0.5, p.dirigindo!!.x, 0.05)
    }

    @Test fun aCameraAfundaETremeNaAreiaEVoltaAoSair() {
        val (x, y) = naAreia()
        val p = partida()
        p.jogador.x = x + 0.5; p.jogador.y = y + 0.5; p.jogador.angulo = 0.0
        repeat((0.6 / dt).toInt()) { p.passo(dt, Entrada()) }
        assertTrue("o olho desce: ${p.afundo}", p.afundo > RegraDoDeserto.AFUNDO * 0.8)
        assertTrue("treme: ${p.tremor}", p.tremor > 0.1)
        p.jogador.x = x - 3.0
        repeat((1.0 / dt).toInt()) { p.passo(dt, Entrada()) }
        assertEquals("fora da areia o olho volta", 0.0, p.afundo, 0.01)
    }

    @Test fun osBichosDoTemaTemPeleDoTemaEOMesmoJeito() {
        val tema = TEMAS.first { it.id == "deserto" }
        assertEquals(listOf("rastejo", "ligeiro", "cuspidor", "bolha"), tema.bichos.map { it.id })
        for (t in tema.bichos) assertNotSame("${t.id}: a cor é outra", t.quadros, tema.quadrosDe(t))
        assertEquals("chefe-deserto", tema.chefe.id)
        assertTrue(tema.chefe.quadros.andar.isNotEmpty())
    }

    @Test fun oChefeChamaRastejosComAPeleDoDeserto() {
        val p = partida()
        p.bichosDoTema = listOf(p.tema.chefe) // nenhum outro nasce: o que aparecer de Rastejo é reforço do chefe
        p.bichos.clear()
        val chefe = Bicho(p.tema.chefe, p.jogador.x + 4, p.jogador.y)
        p.bichos += chefe
        repeat((40 / dt).toInt()) { p.passo(dt, Entrada()) }
        assertTrue("o chefe atacou ${chefe.golpes} vezes", chefe.golpes >= 3)
        assertTrue("reforço com a pele do Deserto", p.bichos.any { it.tipo === RASTEJO && it.quadros === p.tema.quadrosDe(RASTEJO) })
    }

    /** Quantos pixels o farol do marco muda no quadro de quem está a [d] células dele (na primeira célula livre ao sul, olhando para o marco) e a que distância ficou. */
    private fun pixelsDoFarol(d: Double): Pair<Int, Double> {
        val m = mapa.marco
        val y = (m.y.toInt() + d.toInt() downTo 0).first { mapa.celula(m.x.toInt(), it).passavel }
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        val p = partida()
        p.jogador.x = m.x; p.jogador.y = y + 0.5; p.jogador.angulo = -PI / 2
        val com = IntArray(960 * 540).also { Render(executor).renderizar(it, 960, 540, p) } // a tela de verdade é maior que a dos outros testes: de longe o farol é pequeno
        p.objetos.removeAll { it.tipo.id == "farol" }
        val sem = IntArray(960 * 540).also { Render(executor).renderizar(it, 960, 540, p) }
        executor.shutdownNow()
        return com.indices.count { com[it] != sem[it] } to y + 0.5 - m.y
    }

    @Test fun oFarolDoMarcoSeVeDeLongeECresceAoChegarPerto() {
        assertTrue("o farol é o marco do render", objetoDe("farol")!!.marco)
        val (longe, dLonge) = pixelsDoFarol(90.0)
        val (perto, dPerto) = pixelsDoFarol(36.0)
        assertTrue("o farol aparece a $dLonge células: $longe pixels", longe > 20 && dLonge > 60)
        assertTrue("e cresce ao chegar perto: $longe a $dLonge, $perto a $dPerto", perto > longe * 2 && dPerto < dLonge / 2)
    }

    @Test fun aTempestadeCobreOCeuComACorDaAreia() {
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        fun ceuNoTopo(visibilidade: Double): Int {
            val p = partida()
            p.visibilidade = visibilidade
            p.tempestade = (1 - visibilidade) / (1 - RegraDoDeserto.MINIMA)
            val pixels = IntArray(320 * 180)
            Render(executor).renderizar(pixels, 320, 180, p)
            return pixels[40 * 320 + 160]
        }
        val limpo = ceuNoTopo(1.0)
        val auge = ceuNoTopo(RegraDoDeserto.MINIMA)
        executor.shutdownNow()
        val nevoa = TEMAS.first { it.id == "deserto" }.nevoa
        fun distancia(a: Int, b: Int) = (0..2).sumOf { kotlin.math.abs(((a shr (8 * it)) and 255) - ((b shr (8 * it)) and 255)) }
        assertTrue("céu limpo é turquesa, longe da areia: ${distancia(limpo, nevoa)}", distancia(limpo, nevoa) > 150)
        assertTrue("no auge o céu é quase a cor da areia: ${distancia(auge, nevoa)}", distancia(auge, nevoa) < 60)
    }

    @Test fun oMarcoEUmaPiramideAltaComOFarolEOCemiterioTemCostelasGigantes() {
        val altas = (22..38).sumOf { y -> (72..88).count { x -> mapa.celula(x, y).let { it.parede != null && it.altura >= 3f } } }
        assertTrue("a pirâmide tem paredes de altura 3 ou 4: $altas", altas >= 20)
        assertEquals("o farol está no marco", "farol", mapa.celula(80, 30).objeto)
        val costelas = (74..112).sumOf { y -> (8..46).count { x -> mapa.celula(x, y).objeto == "costela" } }
        assertTrue("o cemitério tem costelas gigantes: $costelas", costelas >= 12)
    }

    private fun quadro(m: Mapa, x: Double, y: Double, angulo: Double): IntArray {
        val p = Partida(m, 70, Dificuldade.NORMAL, 1)
        p.jogador.x = x; p.jogador.y = y; p.jogador.angulo = angulo
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        return IntArray(320 * 180).also { Render(executor).renderizar(it, 320, 180, p); executor.shutdownNow() }
    }

    /** O que a pirâmide (72..88 x 22..38) põe acima do horizonte: os pixels do quadro que mudam se ela some do mapa (o anel de altura 2 sozinho não chega lá em cima). */
    @Test fun aPiramideSobeAcimaDoAnelEOFarolApareceDosDoisLadosDosVinteESeisMetros() {
        val texto = javaClass.getResource("/mapas/deserto.txt")!!.readText()
        val iGrade = texto.lines().indexOf("grade:")
        val semPiramide = texto.lines().mapIndexed { i, l -> if (i - iGrade - 1 in 22..38) l.replaceRange(72, 89, ".".repeat(17)) else l }.joinToString("\n")
        val vazio = Mapa.ler(semPiramide)
        val m = mapa.marco
        for ((x, y, angulo) in listOf(Triple(64.5, 52.5, kotlin.math.atan2(m.y - 52.5, m.x - 64.5)), Triple(63.5, 52.5, kotlin.math.atan2(m.y - 52.5, m.x - 63.5)), Triple(98.5, 32.5, PI))) {
            val com = quadro(mapa, x, y, angulo)
            val sem = quadro(vazio, x, y, angulo)
            val acima = (36 * 320 until 90 * 320).count { com[it] != sem[it] } // só abaixo da faixa do HUD (20% de cima): o anel de altura 2 não chega lá
            assertTrue("de ($x, $y) a pirâmide alta e o farol aparecem: $acima pixels", acima > 150)
        }
    }

    @Test fun quemAfundaNaAreiaVeAAreiaSubirPelaBaseDaTela() {
        fun baseDoQuadro(afundo: Double, angulo: Double): List<Int> {
            val p = partida()
            p.jogador.x = 40.5; p.jogador.y = 56.5; p.jogador.angulo = angulo; p.afundo = afundo
            val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
            val pixels = IntArray(320 * 180)
            Render(executor).renderizar(pixels, 320, 180, p)
            executor.shutdownNow()
            return (0 until 320).map { pixels[179 * 320 + it] }
        }
        // a faixa é da tela e não do mundo: a última linha sai igual de qualquer lado, e sem a faixa o chão muda com o ângulo
        assertTrue("solto: o chão muda com o ângulo", baseDoQuadro(0.0, 0.0).zip(baseDoQuadro(0.0, 2.0)).count { (a, b) -> a != b } > 100)
        assertEquals("afundado: a faixa de areia cobre a última linha", baseDoQuadro(RegraDoDeserto.AFUNDO, 0.0), baseDoQuadro(RegraDoDeserto.AFUNDO, 2.0))
    }

    @Test fun naTempestadeOsRiscosDeAreiaCruzamATela() {
        fun mudou(visibilidade: Double): Int {
            val p = partida()
            p.visibilidade = visibilidade
            p.tempestade = (1 - visibilidade) / (1 - RegraDoDeserto.MINIMA)
            val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
            val render = Render(executor)
            val antes = IntArray(320 * 180).also { render.renderizar(it, 320, 180, p) }
            val depois = IntArray(320 * 180).also { render.renderizar(it, 320, 180, p) }
            executor.shutdownNow()
            return antes.indices.count { antes[it] != depois[it] }
        }
        assertEquals("céu limpo: o quadro parado não muda", 0, mudou(1.0))
        assertTrue("no auge, os riscos andam entre um quadro e outro: ${mudou(RegraDoDeserto.MINIMA)}", mudou(RegraDoDeserto.MINIMA) > 300)
    }

    @Test fun osObjetosDoDesertoTemSpriteECabemNoMapa() {
        OBJETOS_DO_DESERTO.forEach { assertNotNull(it.id, it.sprite) }
        val usados = (0 until mapa.altura).flatMap { y -> (0 until mapa.largura).mapNotNull { x -> mapa.celula(x, y).objeto } }.toSet()
        listOf("cacto", "palmeira", "coluna-quebrada", "tenda-vermelha", "cranio", "farol", "arbusto", "costela", "buggy", "altar-extra", "bomba").forEach { assertTrue("$it no mapa", it in usados) }
    }

    @Test fun simulaDezEEtentaMortesNasTresDificuldades() {
        for (d in Dificuldade.entries) {
            val dez = Simulacao.rodar(mapa, 10, d, limite = 300.0)
            assertTrue("10 mortes $d: $dez", dez.ate != null && dez.presos == 0)
            val setenta = Simulacao.rodar(mapa, 70, d, limite = 1200.0)
            println("deserto 70 $d: $setenta")
            assertTrue("70 mortes $d: $setenta", setenta.ate != null && setenta.presos == 0)
        }
    }
}
