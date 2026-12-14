package com.implacavel.alarme.jogo

import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** O mapa Cidade (o bairro de 192 x 192), a regra do tema (luz de casa, janela com atirador, farol da torre) e a pele dos bichos. */
class CidadeTest {
    private val dt = 1.0 / 30
    private val mapa = Mapa.carregar("cidade")

    /** A partida na Cidade no NORMAL, semente 1. */
    private fun partida() = Partida(mapa, 70, Dificuldade.NORMAL, 1)

    private fun Partida.em(x: Double, y: Double) { jogador.x = x; jogador.y = y }

    private fun Partida.rodar(segundos: Double) = repeat((segundos / dt).toInt()) { passo(dt, Entrada()) }

    // ---- o mapa

    @Test fun oBairroTem192PorLadoEOitoLugaresComNome() {
        assertEquals(192, mapa.largura)
        assertEquals(192, mapa.altura)
        assertEquals("cidade", mapa.tema)
        val nomes = mapa.lugares.map { it.nome }
        listOf("Old School", "Bandstand Square", "Corner Market", "Fuel Stop", "Glass Tower", "Car Park", "Back Alley", "Main Avenue").forEach { assertTrue("falta o lugar $it: $nomes", it in nomes) }
        val campo = mapa.distancias(mapa.nascer.x.toInt(), mapa.nascer.y.toInt())
        mapa.lugares.forEach { assertTrue("${it.nome} fora do alcance", campo[it.y.toInt() * mapa.largura + it.x.toInt()] >= 0) }
    }

    @Test fun oCircuitoPassaPorTodosOsLugaresELongoDeVerdade() {
        mapa.lugares.forEach { l -> assertTrue("o circuito não chega a ${l.nome}", mapa.trilha.any { l.contem(it.x, it.y) }) }
        assertTrue("o circuito tem só ${mapa.trilha.size} células", mapa.trilha.size > 900)
    }

    /** Quantas entradas (grupos de células de porta ou vão) tem o contorno do retângulo. */
    private fun entradas(x0: Int, y0: Int, x1: Int, y1: Int): Int {
        val anel = buildList {
            for (x in x0..x1) add(x to y0)
            for (y in y0 + 1..y1) add(x1 to y)
            for (x in x1 - 1 downTo x0) add(x to y1)
            for (y in y1 - 1 downTo y0 + 1) add(x0 to y)
        }
        val aberta = anel.map { (x, y) -> mapa.celula(x, y).let { it.parede == null || it.porta } }
        return aberta.indices.count { aberta[it] && !aberta[(it + aberta.size - 1) % aberta.size] }
    }

    @Test fun cadaLugarTemTresEntradasOuMais() {
        mapOf("escola" to listOf(3, 48, 36, 62), "mercado" to listOf(102, 48, 133, 66), "loja do posto" to listOf(174, 50, 189, 61), "escritórios" to listOf(102, 100, 133, 124),
            "estacionamento" to listOf(51, 100, 86, 130), "coreto" to listOf(65, 59, 71, 65)).forEach { (nome, r) ->
            assertTrue("$nome tem ${entradas(r[0], r[1], r[2], r[3])} entradas", entradas(r[0], r[1], r[2], r[3]) >= 3)
        }
        // o beco: as duas bocas e a passagem pela loja da esquina, que liga a viela à rua
        assertTrue(mapa.celula(19, 98).passavel && mapa.celula(20, 131).passavel)
        assertTrue(mapa.celula(22, 115).porta && mapa.celula(37, 115).porta)
        // a praça é aberta nos quatro lados: caminhos que entram pelo meio de cada borda
        listOf(68 to 46, 68 to 79, 50 to 62, 87 to 62).forEach { (x, y) -> assertTrue("praça fechada em ($x, $y)", mapa.celula(x, y).passavel) }
    }

    @Test fun oBairroTemInteriorDeVerdade() {
        val celulas = (0 until mapa.altura).flatMap { y -> (0 until mapa.largura).map { x -> mapa.celula(x, y) } }
        assertTrue("poucas células sob teto", celulas.count { it.teto != null } > 3000)
        assertTrue("poucas portas", celulas.count { it.porta } > 100)
        assertTrue("poucas janelas", celulas.count { it.janela } > 300)
        assertTrue("pouca mobília", celulas.count { objetoDe(it.objeto) != null } > 1000)
        val partida = partida()
        assertTrue("faltam carros para dirigir: ${partida.veiculos.size}", partida.veiculos.count { it.tipo === CARRO } >= 8)
        assertTrue("faltam carros de cenário que explodem", celulas.count { it.objeto?.startsWith("carro-parado") == true } >= 30)
        listOf("poste", "semaforo", "hidrante", "banco", "lixeira", "placa", "bomba", "prateleira", "carteira", "cacamba", "totem-posto").forEach { id -> assertTrue("falta $id", celulas.any { it.objeto == id }) }
    }

    @Test fun aPichacaoDoBecoNuncaFicaNaParedeDeUmComodo() {
        for (y in 0 until mapa.altura) for (x in 0 until mapa.largura) {
            if (mapa.celula(x, y).parede != "beco-grafite") continue
            listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1).forEach { (dx, dy) -> assertEquals("grafite com teto ao lado em ($x, $y)", null, mapa.celula(x + dx, y + dy).teto) }
        }
    }

    @Test fun aTorreMoraNoMarcoDoMapa() {
        val p = partida()
        val torre = p.objetos.single { it.tipo.id.startsWith("torre") }
        assertTrue(hypot(torre.x - mapa.marco.x, torre.y - mapa.marco.y) < 4)
        assertTrue(mapa.celula(mapa.marco.x.toInt(), mapa.marco.y.toInt()).passavel)
        assertTrue("a torre tem de ser alta: marco do render", objetoDe("torre-acesa")!!.marco)
    }

    @Test fun oMarcoApareceDeLongeEmCimaDosPredios() {
        val executor = Executors.newSingleThreadExecutor()
        fun quadro(p: Partida) = IntArray(320 * 180).also { Render(executor).renderizar(it, 320, 180, p) }
        val p = partida()
        // no canto sudoeste (muito além dos 26 de alcance), olhando para o marco por cima das casas
        p.em(45.5, 140.5)
        p.jogador.angulo = Math.atan2(mapa.marco.y - 140.5, mapa.marco.x - 45.5)
        val com = quadro(p)
        p.objetos.removeAll { it.tipo.id.startsWith("torre") }
        val sem = quadro(p)
        executor.shutdownNow()
        assertTrue("a torre some quando longe: ${com.indices.count { com[it] != sem[it] }} pixels de diferença", com.indices.count { com[it] != sem[it] } > 30)
    }

    @Test fun deForaOMarcoNaoCaiSobreAParedeMaisAltaEmPe() {
        val executor = Executors.newSingleThreadExecutor()
        val p = partida()
        fun campo(nome: String) = Render::class.java.getDeclaredField(nome).apply { isAccessible = true }
        listOf(74.5 to 62.5, 128.5 to 86.5).forEach { (x, y) ->
            p.em(x, y)
            p.jogador.angulo = Math.atan2(mapa.marco.y - y, mapa.marco.x - x)
            p.objetos.removeAll { it.tipo.id.startsWith("torre") }
            val sem = IntArray(320 * 180).also { Render(executor).renderizar(it, 320, 180, p) }
            p.objetos += ObjetoVivo(objetoDe("torre-acesa")!!, mapa.marco.x, mapa.marco.y)
            val r = Render(executor)
            val com = IntArray(320 * 180).also { r.renderizar(it, 320, 180, p) }
            val batidas = campo("nBatidas").get(r) as IntArray
            val topos = campo("bTopo").get(r) as IntArray
            val topo = { x: Int -> if (batidas[x] == 0) 180 else topos[x * Render.MAX_BATIDAS + batidas[x] - 1] } // o topo mais alto entre as paredes em pé da coluna
            assertTrue("em ($x, $y) a torre não aparece acima de nenhum prédio", (0 until 320).any { c -> topo(c) < 180 && (0 until 180).any { l -> com[l * 320 + c] != sem[l * 320 + c] } })
            val dentro = com.indices.count { com[it] != sem[it] && it / 320 >= topo(it % 320) }
            assertEquals("em ($x, $y) a torre cai sobre a parede mais alta", 0, dentro)
        }
        executor.shutdownNow()
    }

    /** Os pixels que a torre muda no quadro de ([x], [y]) olhando para o marco, as linhas onde o forro começa e acaba em cada coluna e quantas colunas têm forro. */
    private fun torreVista(x: Double, y: Double): Triple<List<Int>, List<IntRange>, Int> {
        val executor = Executors.newSingleThreadExecutor()
        val p = partida()
        p.em(x, y)
        p.jogador.angulo = Math.atan2(mapa.marco.y - y, mapa.marco.x - x)
        p.objetos.removeAll { it.tipo.id.startsWith("torre") }
        val sem = IntArray(320 * 180).also { Render(executor).renderizar(it, 320, 180, p) }
        p.objetos += ObjetoVivo(objetoDe("torre-acesa")!!, mapa.marco.x, mapa.marco.y)
        val r = Render(executor)
        val com = IntArray(320 * 180).also { r.renderizar(it, 320, 180, p) }
        executor.shutdownNow()
        fun campo(nome: String) = Render::class.java.getDeclaredField(nome).apply { isAccessible = true }.get(r)
        val desde = campo("tetoDesde") as DoubleArray
        val ate = campo("tetoAte") as DoubleArray
        fun linha(d: Double) = (90 - (Render.ALTURA_DO_TETO - Render.OLHO) * 320 / (2 * Render.PLANO) / maxOf(d, 0.01) + 0.5).toInt() // meio = h / 2, sem tremor; o centro do pixel, como o Render
        val faixas = List(320) { if (ate[it] > 0) linha(desde[it]) until linha(ate[it]) else IntRange.EMPTY }
        return Triple(com.indices.filter { com[it] != sem[it] }, faixas, ate.count { it > 0 })
    }

    @Test fun daRuaOMarcoNaoCaiSobreOForroDeUmaCoberturaAberta() {
        // ao lado do coreto e na rua junto ao estacionamento coberto: teto sem parede
        listOf(66.5 to 58.5, 46.5 to 105.5).forEach { (x, y) ->
            val (mudou, forro, colunasComForro) = torreVista(x, y)
            assertTrue("em ($x, $y) o quadro não tem forro à vista", colunasComForro > 20)
            assertTrue("em ($x, $y) nenhuma coluna da torre cruza o forro", mudou.any { !forro[it % 320].isEmpty() })
            assertEquals("em ($x, $y) a torre cai sobre o forro", 0, mudou.count { it / 320 in forro[it % 320] })
        }
    }

    @Test fun debaixoDeUmaCoberturaAbertaAindaSeVeATorreNoCeu() {
        val (mudou, _, colunasComForro) = torreVista(155.5, 64.5) // sob a cobertura do posto, com o céu onde a torre mora
        assertTrue("sob a cobertura não há forro", colunasComForro > 20)
        assertTrue("a torre sumiu sob a cobertura: ${mudou.size} pixels", mudou.size > 20)
    }

    @Test fun deDentroDoPredioOMarcoNaoApareceNoForro() {
        val executor = Executors.newSingleThreadExecutor()
        fun quadro(p: Partida) = IntArray(320 * 180).also { Render(executor).renderizar(it, 320, 180, p) }
        val p = partida()
        listOf(109.5 to 101.5, 105.5 to 55.5, 10.5 to 55.5).forEach { (x, y) ->
            p.em(x, y)
            p.jogador.angulo = Math.atan2(mapa.marco.y - y, mapa.marco.x - x)
            p.objetos.removeAll { it.tipo.id.startsWith("torre") }
            val sem = quadro(p)
            p.objetos += ObjetoVivo(objetoDe("torre-acesa")!!, mapa.marco.x, mapa.marco.y)
            val com = quadro(p)
            assertTrue("dentro do prédio em ($x, $y) a torre mexeu no quadro", com.contentEquals(sem))
        }
        executor.shutdownNow()
    }

    // ---- a regra do tema

    @Test fun naRuaDeNoiteAVistaEncurtaESobOsPostesETetoVoltaAoNormal() {
        val p = partida()
        p.bichosDoTema = listOf(RASTEJO)
        val rua = (3..40).map { it + 0.5 }.map { x -> x to 91.5 }.first { (x, y) -> p.objetos.none { (it.tipo.id == "poste" || it.tipo.id == "semaforo") && hypot(it.x - x, it.y - y) < 6 } }
        p.em(rua.first, rua.second); p.jogador.vida = 1e9
        p.rodar(2.0)
        assertEquals("na rua escura", RegraDaCidade.RUA, p.visibilidade, 0.02)
        val poste = p.objetos.first { it.tipo.id == "poste" }
        p.em(poste.x + 1.5, poste.y); p.rodar(2.0)
        assertEquals("sob o poste", 1.0, p.visibilidade, 0.02)
        p.em(105.5, 55.5) // dentro do mercado, sob teto
        p.rodar(2.0)
        assertEquals("dentro de casa", 1.0, p.visibilidade, 0.02)
        assertTrue(p.visibilidade >= 0.1)
    }

    @Test fun aLuzMudaSuaveNaoDeSalto() {
        val p = partida()
        p.bichosDoTema = listOf(RASTEJO)
        val rua = (3..40).map { it + 0.5 }.first { x -> p.objetos.none { (it.tipo.id == "poste" || it.tipo.id == "semaforo") && hypot(it.x - x, it.y - 91.5) < 6 } }
        p.em(rua, 91.5); p.jogador.vida = 1e9
        p.rodar(2.0)
        p.em(105.5, 55.5) // dentro do mercado, sob teto
        p.passo(dt, Entrada())
        assertTrue("saltou de ${RegraDaCidade.RUA} para ${p.visibilidade} num passo", p.visibilidade in RegraDaCidade.RUA..0.9)
    }

    @Test fun oFarolDaTorrePiscaAcendeEApaga() {
        val p = partida()
        p.bichosDoTema = listOf(RASTEJO)
        p.em(3.5, 91.5); p.jogador.vida = 1e9
        val vistos = mutableSetOf<String>()
        repeat((4.0 / dt).toInt()) { p.passo(dt, Entrada()); vistos += p.objetos.single { it.tipo.id.startsWith("torre") }.tipo.id }
        assertEquals(setOf("torre-acesa", "torre-apagada"), vistos)
        assertNotEquals(SpritesDeCidade.todas.getValue("torre-acesa").pixels.toList(), SpritesDeCidade.todas.getValue("torre-apagada").pixels.toList())
    }

    /** Um ponto na rua a 6 células de uma janela de prédio com cômodo livre atrás, e o ângulo (rad) de lá para a janela. */
    private fun seisCelulasDeUmaJanela(): Triple<Double, Double, Double> {
        return (0 until mapa.altura).flatMap { y -> (0 until mapa.largura).map { it to y } }.filter { (jx, jy) -> mapa.celula(jx, jy).janela }.firstNotNullOf { (jx, jy) ->
            listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1).firstNotNullOfOrNull { (dx, dy) ->
                val dentro = mapa.celula(jx - dx, jy - dy)
                val fora = mapa.celula(jx + 6 * dx, jy + 6 * dy)
                if (dentro.teto != null && dentro.passavel && dentro.objeto == null && fora.teto == null && (1..6).all { mapa.celula(jx + it * dx, jy + it * dy).let { c -> c.passavel && c.objeto == null } }) Triple(jx + 6 * dx + 0.5, jy + 6 * dy + 0.5, atan2(-dy.toDouble(), -dx.toDouble())) else null
            }
        }
    }

    @Test fun umaJanelaSeQuebraEUmCuspidorAtiraPorElaDeDentroDoPredio() {
        val p = partida()
        p.bichosDoTema = listOf(RASTEJO)
        val (x, y) = seisCelulasDeUmaJanela()
        p.em(x, y); p.jogador.vida = 1e9
        val eventos = mutableListOf<TipoDeEvento>()
        var quadros = 0
        while (TipoDeEvento.VIDRO !in eventos && quadros++ < (40.0 / dt).toInt()) {
            p.bichos.clear() // os encontros do tema enchem o teto de bichos, e então não há emboscada
            eventos += p.passo(dt, Entrada()).eventos.map { it.tipo }
        }
        assertTrue("sem o estalo de vidro em 40 s", TipoDeEvento.VIDRO in eventos)
        val atirador = p.bichos.first { it.tipo.id == "cuspidor" && it.quadros !== it.tipo.quadros }
        assertTrue("o Cuspidor nasce dentro do prédio", mapa.celula(atirador.x.toInt(), atirador.y.toInt()).teto != null)
        val quebradas = p.vidroQuebrado.withIndex().filter { it.value }.map { it.index }
        assertEquals("uma janela quebrou", 1, quebradas.size)
        assertTrue("o Cuspidor não está ao lado da janela quebrada", hypot(quebradas[0] % mapa.largura + 0.5 - atirador.x, quebradas[0] / mapa.largura + 0.5 - atirador.y) < 1.5)
        assertTrue("pela janela quebrada dá para ver o jogador", p.linhaLivre(atirador.x, atirador.y, p.jogador.x, p.jogador.y))
        val vida = p.jogador.vida
        p.bichos.removeAll { it !== atirador }
        p.rodar(6.0)
        assertTrue("o Cuspidor não atirou pela janela: ${p.bichos.map { "${it.tipo.id} ${it.x} ${it.y} ${it.fase} vida ${it.vida}" }} atirador ${atirador.x},${atirador.y} jog ${p.jogador.x},${p.jogador.y} janela $quebradas ${p.projeteis.size}", p.jogador.vida < vida)
    }

    /** Nada nasce atrás e perto: de costas para a janela a 6 células nenhuma vidraça quebra e nenhum Cuspidor atira de lá; de frente para ela, a emboscada vem. */
    @Test fun deCostasParaAJanelaNaoHaEmboscada() {
        val (x, y, aJanela) = seisCelulasDeUmaJanela()
        for ((angulo, quebra) in listOf(aJanela to true, aJanela + PI to false)) {
            val p = partida()
            p.bichosDoTema = listOf(RASTEJO)
            p.em(x, y); p.jogador.vida = 1e9; p.jogador.angulo = angulo
            repeat((60.0 / dt).toInt()) { p.bichos.clear(); p.passo(dt, Entrada()) }
            assertEquals("olhando a ${angulo / PI} PI", quebra, p.vidroQuebrado.any { it })
        }
    }

    @Test fun comOTetoDeBichosCheioNaoHaEmboscada() {
        val p = partida()
        val (x, y) = seisCelulasDeUmaJanela()
        p.em(x, y); p.jogador.vida = 1e9
        repeat((60.0 / dt).toInt()) {
            while (p.bichos.size < 16) p.bichos += Bicho(RASTEJO, x + 1, y) // perto: o bicho longe e fora da vista some
            p.passo(dt, Entrada())
        }
        assertTrue(p.bichos.none { it.tipo.id == "cuspidor" })
    }

    @Test fun comOJogadorDentroDoPredioNaoHaEmboscadaPelaVidracaDeLa() {
        val p = partida()
        p.bichosDoTema = listOf(RASTEJO)
        p.em(13.5, 10.5); p.jogador.vida = 1e9 // dentro da casa de 5-16 x 3-12, a 8 células da janela (5, 10): o cômodo livre entre os dois
        repeat((70.0 / dt).toInt()) { p.passo(dt, Entrada()); p.bichos.removeAll { it.tipo.id == "rastejo" } } // sem o teto de bichos cheio
        assertTrue("uma vidraça quebrou com o jogador dentro", p.vidroQuebrado.none { it })
        assertTrue(p.bichos.none { it.tipo.id == "cuspidor" })
    }

    @Test fun semJanelaPertoNaoHaEmboscada() {
        val p = partida()
        p.bichosDoTema = listOf(RASTEJO)
        val janelas = (0 until mapa.altura).flatMap { y -> (0 until mapa.largura).map { it to y } }.filter { (x, y) -> mapa.celula(x, y).janela }
        val x = (3..188).map { it + 0.5 }.first { x -> janelas.none { (jx, jy) -> hypot(jx + 0.5 - x, jy + 0.5 - 88.5) <= 8.5 } } // um trecho da avenida longe de toda vidraça
        p.em(x, 88.5); p.jogador.vida = 1e9
        p.rodar(60.0)
        assertTrue(p.bichos.none { it.tipo.id == "cuspidor" })
    }

    // ---- a pele dos bichos

    @Test fun osBichosDaCidadeTemPeleDaCidadeEFalamComAVozDeSempre() {
        val ids = CIDADE.bichos.map { it.id }
        assertTrue(ids.toSet().size >= 4 && listOf("rastejo", "ligeiro", "cuspidor", "casco").all { it in ids })
        CIDADE.bichos.forEach { tipo ->
            assertTrue("${tipo.id} sem pele", CIDADE.peles.getValue(tipo.id) in SpritesDeBichos.todas)
            assertEquals("a pele é a da cidade", tipo.id + "-cidade", CIDADE.peles.getValue(tipo.id))
        }
        assertTrue(CIDADE.chefe.id in SpritesDeBichos.todas)
        listOf(RASTEJO, LIGEIRO, CUSPIDOR, CASCO).zip(CIDADE.bichos).forEach { (base, pele) ->
            assertNotEquals("${base.id}: a pele da cidade é a de sempre", base.quadros.andar[0].normal.pixels.toList(), CIDADE.quadrosDe(pele).andar[0].normal.pixels.toList())
            assertEquals(base.vida, pele.vida); assertEquals(base.velocidade, pele.velocidade, 0.0)
        }
        assertEquals("chefe-cidade", CIDADE.chefe.id)
    }

    @Test fun oChefeDaCidadeChamaRastejosComPeleDaCidade() {
        val p = partida()
        p.em(10.5, 91.5); p.jogador.vida = 1e9
        val chefe = Bicho(CIDADE.chefe, 20.5, 91.5, quadros = CIDADE.quadrosDe(CIDADE.chefe))
        p.bichos += chefe
        repeat((40.0 / dt).toInt()) { p.passo(dt, Entrada()) }
        val reforcos = p.bichos.filter { it.tipo.id == "rastejo" }
        assertTrue(reforcos.isNotEmpty() && reforcos.all { it.quadros === CIDADE.quadrosDe(RASTEJO) })
    }

    @Test fun aSimulacaoDe70MortesTerminaEmCadaDificuldadeSemBichoPreso() {
        for (d in Dificuldade.entries) {
            val m = Simulacao.rodar(mapa, 70, d, limite = 1800.0)
            println("cidade 70 $d: $m")
            assertTrue("cidade $d não chegou a 70 em 1800 s: $m", m.ate != null)
            assertEquals("cidade $d: bicho preso: $m", 0, m.presos)
        }
    }

    @Test fun nenhumPontoDoCircuitoEstaPresoNemFicaSemCaminho() {
        val campo = mapa.distancias(mapa.nascer.x.toInt(), mapa.nascer.y.toInt())
        assertFalse(mapa.trilha.any { campo[it.y.toInt() * mapa.largura + it.x.toInt()] < 0 })
    }
}
