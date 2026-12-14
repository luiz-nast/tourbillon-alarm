package com.implacavel.alarme.jogo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Móveis, cobertura, caixas, barris em cadeia, o segredo e a vitrine. */
class ObjetosTest {
    private val dt = 1.0 / 30

    /** Um mapa pequeno só com as peças da legenda abaixo; o jogador nasce em (1, 1). */
    private fun mapa(vararg linhas: String) = Mapa.ler(
        "id: t\nnome: T\ntema: floresta\nnascer: 1 1\nmarco: 1 1\ncircuito: 1,1 2,1\nlegenda:\n" +
            ".: piso=grama\n#: parede=pedra altura=1.5\nB: piso=grama objeto=barril\nC: piso=grama objeto=caixa\nM: piso=grama objeto=mesa\n" +
            "c: piso=grama objeto=cadeira\nQ: piso=grama parede=rachada-pedra altura=1.5 quebravel\nA: piso=grama objeto=altar-extra\n" +
            "P: piso=grama objeto=bomba\nR: piso=grama objeto=carro-parado\nD: piso=taco parede=porta-interna altura=1.5 porta\ngrade:\n" + linhas.joinToString("\n"),
    )

    private fun partida(vararg linhas: String) = Partida(mapa(*linhas), 10, Dificuldade.NORMAL, 1).also { it.jogador.angulo = 0.0 }

    @Test fun barrisExplodemEmCadeiaUmDeCadaVezEMatamOBichoNaPonta() {
        val p = partida("################", "#..............#", "#.....B.B.B.B..#", "#..............#", "################")
        p.jogador.x = 2.5; p.jogador.y = 2.5
        p.bichos += Bicho(RASTEJO, 13.5, 2.5)
        val primeiro = p.passo(dt, Entrada(atirar = true))
        assertEquals(3, p.objetos.size) // só o primeiro quebrou: a explosão espera um instante
        assertFalse(primeiro.eventos.any { it.tipo == TipoDeEvento.EXPLOSAO })
        var explosoes = 0
        repeat(6) { explosoes += p.passo(dt, Entrada()).eventos.count { it.tipo == TipoDeEvento.EXPLOSAO } }
        assertTrue("a cadeia corre devagar: ${p.objetos.size} barris depois de 0,2 s", p.objetos.size in 1..2)
        repeat(60) { explosoes += p.passo(dt, Entrada()).eventos.count { it.tipo == TipoDeEvento.EXPLOSAO } }
        assertTrue(p.objetos.isEmpty())
        assertEquals(4, explosoes)
        assertEquals(1, p.mortes)
        assertEquals(1, p.abatidos["pistola"]) // a cadeia conta para a arma que a começou
        assertTrue(p.efeitos.vivos == 0)
    }

    @Test fun barrilLongeDeMaisNaoEntraNaCadeia() {
        val p = partida("################", "#..............#", "#.....B....B...#", "#..............#", "################")
        p.jogador.x = 2.5; p.jogador.y = 2.5
        p.passo(dt, Entrada(atirar = true))
        repeat(60) { p.passo(dt, Entrada()) }
        assertEquals(1, p.objetos.size)
    }

    @Test fun caixaQuebraComDoisTirosEPoeiraPassa() {
        val p = partida("###########", "#.....C...#", "#.........#", "###########")
        p.jogador.x = 1.5; p.jogador.y = 1.5
        p.passo(dt, Entrada(atirar = true))
        assertEquals(1, p.objetos.size)
        repeat(15) { p.passo(dt, Entrada(atirar = true)) }
        assertTrue(p.objetos.isEmpty())
        assertTrue(p.efeitos.vivos > 0)
        repeat(30) { p.passo(dt, Entrada()) }
        assertTrue("a poeira passa", p.efeitos.vivos == 0)
    }

    @Test fun vidaDeCaixaSegueADificuldadeESemMunicaoDaPistolaNaoCaiMais() {
        fun soltos(d: Dificuldade) = Partida(mapa("####", "#..#", "####"), 10, d, 1).let { p -> repeat(400) { p.soltar(1.5, 1.5) }; p.itens.toList() }
        val hard = soltos(Dificuldade.HARD)
        val easy = soltos(Dificuldade.EASY)
        assertTrue("só vida (a pistola não gasta munição): ${hard.map { it.tipo }.toSet()}", hard.all { it.tipo == TipoDeItem.VIDA })
        assertTrue("HARD: ${hard.size} de 400", hard.size in 10..55) // 8%
        assertTrue("EASY: ${easy.size} de 400", easy.size in 110..170) // 35%
    }

    /** Uma partida longa não enche o chão: passado o teto, o item mais antigo sai e o novo fica (o `soltar` e o `matar` não têm teto: só o passo). */
    @Test fun osItensNoChaoTemTetoEOMaisAntigoSai() {
        val p = partida("####################", "#..................#", "####################")
        p.jogador.x = 18.5; p.jogador.y = 1.5
        val primeiro = Item(1.5, 1.5, TipoDeItem.VIDA).also { p.itens += it }
        repeat(Partida.MAX_ITENS + 20) { p.itens += Item(2.5, 1.5, TipoDeItem.VIDA) }
        val ultimo = p.itens.last()
        p.passo(dt, Entrada())
        assertEquals(Partida.MAX_ITENS, p.itens.size)
        assertTrue(primeiro !in p.itens && ultimo in p.itens)
    }

    @Test fun mesaBarraOCorpoEOTiroLentoMasNaoAVistaNemOTiroInstantaneo() {
        val p = partida("########", "#..M...#", "########")
        val bicho = Bicho(RASTEJO, 6.5, 1.5).also { p.bichos += it }
        assertTrue(p.bloqueia(3, 1) && !p.barraVista(3, 1) && p.linhaLivre(1.5, 1.5, 6.5, 1.5))
        assertFalse(p.mapa.celula(3, 1).passavel)
        repeat(40) { p.passo(dt, Entrada(andarY = 1.0)) }
        assertTrue("o corpo para na mesa: ${p.jogador.x}", p.jogador.x < 3.0)
        p.projeteis += Projetil(6.5, 1.5, -8.0, 0.0, 30, 0.0, "t", doBicho = true)
        repeat(40) { p.passo(dt, Entrada(atirar = true)) }
        assertEquals(100.0, p.jogador.vida, 1e-9) // a mesa parou o projétil
        assertTrue("o tiro instantâneo passa pela mesa", p.mortes == 1 && bicho !in p.bichos)
    }

    @Test fun moveisPequenosNaoBarram() {
        val p = partida("#####", "#.c.#", "#####")
        assertFalse(p.bloqueia(2, 1))
        assertTrue(p.mapa.celula(2, 1).passavel)
    }

    @Test fun segredoAbreComTiroEOAltarExtraCuraEOfereceMelhorias() {
        val p = partida("#######", "#..QA.#", "#######")
        p.jogador.x = 1.5; p.jogador.y = 1.5
        p.jogador.vida = 10.0
        assertTrue(p.bloqueia(3, 1))
        p.passo(dt, Entrada(atirar = true))
        assertFalse(p.bloqueia(3, 1))
        assertTrue(p.objetos.any { it.tipo.id == "altar-extra" })
        val eventos = (1..45).flatMap { p.passo(dt, Entrada(andarY = 1.0)).eventos }
        assertNotNull("o altar extra abre a escolha", p.escolha)
        assertEquals(2, p.escolha!!.size)
        assertEquals(p.jogador.vidaMax.toDouble(), p.jogador.vida, 1e-9)
        assertTrue(p.objetos.none { it.tipo.id == "altar-extra" } && eventos.any { it.tipo == TipoDeEvento.ALTAR_PEGO })
        assertNull(p.altar) // o altar do circuito é outro
    }

    @Test fun oQueEstaAtrasDaParedeQuebradaAparecePorInteiroNoRender() {
        val p = partida("#######", "#..QA.#", "#######")
        p.jogador.x = 1.5; p.jogador.y = 1.5
        fun ciano(): Int {
            val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
            val pixels = IntArray(160 * 90)
            Render(executor).renderizar(pixels, 160, 90, p)
            executor.shutdownNow()
            return pixels.drop(160 * 50).count { (it shr 16 and 255) + 20 < (it and 255) } // o brilho azul do altar, abaixo do horizonte (acima dele só há céu azul)
        }
        assertEquals(0, ciano())
        p.passo(dt, Entrada(atirar = true)) // o tiro abre a parede rachada
        repeat(30) { p.passo(dt, Entrada()) } // e o flash do cano e as lascas passam
        assertTrue("o altar atrás da parede aberta tem de aparecer: ${ciano()} pixels", ciano() > 40)
    }

    @Test fun altarExtraEsperaAEscolhaAbertaDeOutroAltar() {
        val p = partida("#######", "#..A..#", "#######")
        p.jogador.x = 3.5; p.jogador.y = 1.5
        p.oferecer()
        val cartas = p.escolha
        assertNotNull(cartas)
        repeat(10) { p.passo(dt, Entrada()) }
        assertEquals(cartas, p.escolha) // as cartas do primeiro altar continuam lá
        assertTrue(p.objetos.any { it.tipo.id == "altar-extra" })
        p.passo(dt, Entrada(escolher = 0))
        p.passo(dt, Entrada())
        assertTrue("depois de escolher, o altar-extra vale", p.objetos.none { it.tipo.id == "altar-extra" })
    }

    @Test fun bombaDeGasolinaFazExplodirOCarroAoLado() {
        val p = partida("##############", "#............#", "#.....P.R....#", "#............#", "##############")
        p.jogador.x = 1.5; p.jogador.y = 2.5
        assertTrue(p.bloqueia(8, 2))
        repeat(30) { p.passo(dt, Entrada(atirar = true)) } // 3 tiros quebram a bomba; o carro (10 de vida) leva 60 da explosão
        repeat(40) { p.passo(dt, Entrada()) }
        assertTrue(p.objetos.isEmpty() && !p.bloqueia(8, 2))
    }

    @Test fun autoFireDoFacilNaoAtiraEmCarroNemExplodeCenario() {
        val p = Partida(mapa("##########", "#........#", "#...R....#", "##########"), 10, Dificuldade.EASY, 1).also { it.jogador.angulo = 0.0 }
        p.jogador.x = 1.5; p.jogador.y = 2.5
        repeat(8) { p.andarUmPouco() } // andando: o autoFire do EASY vale
        assertEquals(1, p.objetos.size) // o carro na linha da mira fica de pé
        p.bichos += Bicho(RASTEJO, 2.5, 2.5).apply { idade = Render.SURGIR }
        assertTrue("o bicho na mira ainda dispara o autoFire", p.passo(dt, Entrada()).eventos.any { it.tipo == TipoDeEvento.TIRO })
    }

    @Test fun bichoSegueOJogadorQuandoOCarroQuebradoLiberaACelula() {
        val p = partida("##############", "#............#", "#.....R......#", "#............#", "##############")
        val carro = p.objetos.single()
        p.passo(dt, Entrada())
        assertEquals(-1, p.distancias(6, 2)[2 * p.mapa.largura + 6])
        p.quebrar(carro)
        p.jogador.x = 6.5; p.jogador.y = 2.5 // em cima do carro que já não existe
        val rastejo = Bicho(RASTEJO, 11.5, 1.5).also { p.bichos += it }
        val antes = rastejo.x
        repeat(10) { p.passo(dt, Entrada()) }
        assertTrue("o bicho não anda: $antes -> ${rastejo.x}", rastejo.x < antes - 0.1)
    }

    @Test fun tiroLentoDoJogadorQuebraOCarroNaEntradaDaCelula() {
        val p = partida("##########", "#........#", "#...R....#", "##########")
        p.jogador.x = 1.5; p.jogador.y = 2.5
        p.projeteis += Projetil(3.4, 2.5, 6.0, 0.0, 99, 0.0, "t") // entra na célula do carro a 0,6 do centro
        repeat(10) { p.passo(dt, Entrada()) }
        assertTrue(p.objetos.isEmpty() && p.projeteis.isEmpty())
    }

    @Test fun portaInternaDaCasaAbreQuandoAlguemChega() {
        val p = Partida(Mapa.carregar("vitrine"), 10, Dificuldade.NORMAL, 1)
        val i = 9 * p.mapa.largura + 6
        assertTrue(p.mapa.portas.contains(i) && p.bloqueia(6, 9))
        p.jogador.x = 6.5; p.jogador.y = 11.5
        repeat(30) { p.passo(dt, Entrada()) }
        assertFalse(p.bloqueia(6, 9))
    }

    @Test fun vitrineLigaOsQuatroComodosEAchaTodasAsPecas() {
        val m = Mapa.carregar("vitrine")
        val campo = m.distancias(6, 12) // a sala
        listOf(5 to 6, 14 to 6, 14 to 12).forEach { (x, y) -> assertTrue("cômodo em ($x, $y) sem caminho", campo[y * m.largura + x] >= 0) }
        val alcanca = { x: Int, y: Int -> m.distancias(m.nascer.x.toInt(), m.nascer.y.toInt())[y * m.largura + x] >= 0 }
        assertTrue(alcanca(m.marco.x.toInt(), m.marco.y.toInt()) && m.trilha.all { alcanca(it.x.toInt(), it.y.toInt()) })
        val usados = (0 until m.largura * m.altura).mapNotNull { m.celula(it % m.largura, it / m.largura).objeto }.toSet()
        (MOVEIS.map { it.id } + "barril").forEach { assertTrue("a vitrine não mostra '$it'", it in usados) }
        val paredes = (0 until m.largura * m.altura).mapNotNull { m.celula(it % m.largura, it / m.largura).parede }.toSet()
        listOf("casa-tijolo", "mercado", "escola", "escritorio", "posto", "cabana", "iglu", "templo", "casa-madeira", "rachada-pedra", "rachada-tijolo", "rachada-templo", "rachada-gelo").forEach { assertTrue(it, it in paredes) }
    }

    @Test fun pilotoTerminaAVitrineEmCadaDificuldade() {
        for (d in Dificuldade.entries) {
            val metricas = Simulacao.rodar(Mapa.carregar("vitrine"), 10, d, limite = 300.0)
            assertTrue("vitrine $d: $metricas", metricas.ate != null && metricas.presos == 0)
        }
    }

    @Test fun todaTexturaDePredioTemOTamanhoDaTextura() {
        (Predios.paredes + Predios.pisos).forEach { (nome, pixels) -> assertEquals(nome, Pintura.T * Pintura.T, pixels.size) }
        MOVEIS.forEach { assertEquals(it.id, Pintura.L * Pintura.L, it.sprite.pixels.size) }
    }
}
