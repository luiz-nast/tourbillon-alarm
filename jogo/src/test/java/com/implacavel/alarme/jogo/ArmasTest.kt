package com.implacavel.alarme.jogo

import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Vai e volta 1,1 célula quatro vezes: o [DetectorDeMovimento] vê o jogador andando (o auto-fire do EASY só vale assim) e ele acaba onde estava. */
internal fun Partida.andarUmPouco() = repeat(4) { jogador.x += 1.1; passo(1.0 / 30, Entrada()); jogador.x -= 1.1; passo(1.0 / 30, Entrada()) }

/** Leva o jogador a um ponto da trilha a mais de [Partida.ANDADA] células de onde está, olhando o rumo dela: o detector o vê andando por 10 s e o bando seguinte pode nascer (parado, ele não nasce). */
internal fun Partida.andarUmTrecho() {
    val t = mapa.trilha
    val i = t.indices.minBy { hypot(t[it].x - jogador.x, t[it].y - jogador.y) }
    val k = (1..t.size).first { hypot(t[(i + it) % t.size].x - jogador.x, t[(i + it) % t.size].y - jogador.y) > Partida.ANDADA + 1 }
    val (a, b) = t[(i + k) % t.size] to t[(i + k + 1) % t.size]
    jogador.x = a.x; jogador.y = a.y; jogador.angulo = atan2(b.y - a.y, b.x - a.x)
}

/** O jeito de atirar de cada arma, a munição, a troca e a ordem dos altares. */
class ArmasTest {
    private val dt = 1.0 / 30

    private fun partida(meta: Int = 1000, d: Dificuldade = Dificuldade.NORMAL) = Partida(Mapa.carregar("exemplo"), meta, d, 1).also {
        it.jogador.vida = 1e9 // morrer limpa os bichos e atrapalha a conta
        it.jogador.angulo = 0.0
    }

    private fun Partida.com(arma: Arma) = apply { receber(arma); passo(1.0, Entrada()) } // 1 s: a troca acaba e a arma está pronta

    private fun Partida.bicho(dx: Double, dy: Double = 0.0, vida: Int = 99) = Bicho(RASTEJO, jogador.x + dx, jogador.y + dy).also { it.vida = vida; bichos += it }

    private fun Partida.atirar() = passo(dt, Entrada(atirar = true))

    // ---- jeito de atirar

    @Test fun escopetaSoltaUmLequeEFereVariosBichosDeUmTiro() {
        val p = partida().com(ESCOPETA)
        val bichos = listOf(-0.7, 0.0, 0.7).map { p.bicho(3.0, it) }
        val longe = p.bicho(14.0)
        p.atirar()
        bichos.forEach { assertTrue("o leque devia pegar o bicho a ${it.y - p.jogador.y}", it.vida < 99) }
        assertEquals("passa do alcance do chumbo", 99, longe.vida)
        assertTrue("sete chumbos de 1", bichos.sumOf { 99 - it.vida } in 3..7)
    }

    @Test fun pistolaFereUmSo() {
        val p = partida().com(PISTOLA)
        val bichos = listOf(-0.7, 0.0, 0.7).map { p.bicho(3.0, it) }
        p.atirar()
        assertEquals(1, bichos.count { it.vida < 99 })
    }

    @Test fun arpaoPerfuraAFilaInteira() {
        val p = partida().com(ARPAO)
        val fila = listOf(3.0, 5.0, 7.0, 9.0).map { p.bicho(it) }
        p.atirar()
        fila.forEach { assertEquals(99 - ARPAO.dano, it.vida) }
        val pistola = partida().com(PISTOLA)
        val outra = listOf(3.0, 5.0).map { pistola.bicho(it) }
        pistola.atirar()
        assertEquals(1, outra.count { it.vida < 99 })
    }

    @Test fun melhoriaDePerfurarFazAPistolaFurarUm() {
        val p = partida().com(PISTOLA)
        melhoria(PISTOLA, "pistola-perfura").aplicar(p.jogador)
        val fila = listOf(3.0, 5.0, 7.0).map { p.bicho(it) }
        p.atirar()
        assertEquals(2, fila.count { it.vida < 99 })
    }

    @Test fun raioPulaEntreAteQuatroBichos() {
        val p = partida().com(RAIO)
        val primeiro = p.bicho(4.0)
        val outros = listOf(1.5 to 4.0, 3.0 to 4.0, 4.5 to 4.0, 6.0 to 4.0).map { (dy, dx) -> p.bicho(dx + 1.0, dy) }
        p.atirar()
        assertEquals(99 - RAIO.dano, primeiro.vida)
        val atingidos = outros.count { it.vida < 99 } + 1
        assertEquals("o raio pula até 4 no total", 4, atingidos)
        val saltos = partida().com(RAIO)
        melhoria(RAIO, "raio-saltos").aplicar(saltos.jogador)
        val todos = listOf(saltos.bicho(4.0)) + (1..7).map { saltos.bicho(5.0, it * 0.9) }
        saltos.atirar()
        assertEquals("com a melhoria, 6", 6, todos.count { it.vida < 99 })
    }

    @Test fun raioAtordoaQuandoTemAMelhoria() {
        val p = partida().com(RAIO)
        melhoria(RAIO, "raio-atordoa").aplicar(p.jogador)
        val b = p.bicho(5.0)
        val x = b.x
        p.atirar()
        repeat(30) { p.passo(dt, Entrada()) } // 1 s de 1,5: o Rastejo não anda
        assertEquals(x, b.x, 1e-9)
        repeat(40) { p.passo(dt, Entrada()) }
        assertTrue("depois de 1,5 s ele volta a andar", b.x < x - 0.3)
    }

    @Test fun lancaChamasQueimaEmConeCurtoEOFogoSegueFerindo() {
        val p = partida().com(LANCA_CHAMAS)
        val alvo = p.bicho(2.5, vida = 20)
        val atras = p.bicho(2.5, 3.0, vida = 20) // fora do cone
        val longe = p.bicho(8.0, vida = 20)
        p.atirar()
        assertEquals(20 - LANCA_CHAMAS.dano, alvo.vida)
        assertEquals(20, atras.vida)
        assertEquals(20, longe.vida)
        assertTrue(p.estados.queimando(alvo))
        val depois = alvo.vida
        repeat(100) { p.passo(dt, Entrada()) } // 3,3 s sem atirar: o fogo (3 s) fere 1 por segundo
        assertEquals("queimou 3 vezes", depois - 3, alvo.vida)
        assertFalse(p.estados.queimando(alvo))
        assertEquals(20, atras.vida)
    }

    @Test fun mortePeloFogoContaParaOLancaChamas() {
        val p = partida().com(LANCA_CHAMAS)
        val b = p.bicho(2.5, vida = 3)
        p.atirar()
        repeat(100) { p.passo(dt, Entrada()) }
        assertFalse(b in p.bichos)
        assertEquals(1, p.abatidos["lanca-chamas"])
        assertNull(p.abatidos["ambiente"])
    }

    @Test fun rifleDaAltoDanoMasQuasiNaoTemMagnetismo() {
        val p = partida().com(RIFLE)
        val certo = p.bicho(20.0, vida = RIFLE.dano)
        p.atirar()
        assertFalse("um tiro de 20 células mata", certo in p.bichos)
        val perto = partida().com(RIFLE)
        val de_lado = perto.bicho(3.0, 0.58)
        perto.atirar()
        assertEquals("o cone do Rifle é estreito: erra", 99, de_lado.vida)
        val pistola = partida().com(PISTOLA)
        val b = pistola.bicho(3.0, 0.58)
        pistola.atirar()
        assertTrue("o da Pistola pega", b.vida < 99)
        assertTrue(RIFLE.dano >= 4 * PISTOLA.dano && RIFLE.magnetismo < PISTOLA.magnetismo)
    }

    @Test fun metralhaAtiraRajadaMaisRapidaQueAPistola() {
        assertTrue(METRALHA.intervalo <= PISTOLA.intervalo / 2)
        val p = partida().com(METRALHA)
        p.bicho(6.0)
        val tiros = (1..30).sumOf { p.atirar().eventos.count { it.tipo == TipoDeEvento.TIRO } }
        assertTrue("uns 10 tiros por segundo", tiros >= 9)
    }

    @Test fun morteiroAtiraEmArcoPorCimaEExplodeNoAlvo() {
        val p = partida().com(MORTEIRO)
        val alvo = p.bicho(5.0, vida = 5)
        val perto = p.bicho(6.5, 0.8, vida = 5) // dentro da explosão
        val longe = p.bicho(11.0, vida = 5)
        p.atirar()
        assertEquals(1, p.projeteis.size)
        repeat(8) { p.passo(dt, Entrada()) }
        val granada = p.projeteis.single()
        assertTrue("sobe no arco: ${granada.elevacao}", granada.elevacao > 0.8)
        assertEquals("voa por cima: ninguém levou ainda", 5, alvo.vida)
        repeat(20) { p.passo(dt, Entrada()) }
        assertTrue(p.projeteis.isEmpty())
        assertFalse(alvo in p.bichos)
        assertFalse(perto in p.bichos)
        assertEquals(5, longe.vida)
        assertEquals(2, p.abatidos["morteiro"])
    }

    @Test fun morteiroSemAlvoCaiNoFimDoAlcance() {
        val p = partida().com(MORTEIRO)
        p.atirar()
        assertEquals(14.0, p.projeteis.single().voo, 1e-9)
    }

    @Test fun morteiroNapalmQueimaQuemAExplosaoPega() {
        val p = partida().com(MORTEIRO)
        melhoria(MORTEIRO, "morteiro-napalm").aplicar(p.jogador)
        val b = p.bicho(5.0, vida = 50)
        p.atirar()
        repeat(60) { p.passo(dt, Entrada()) }
        assertTrue("a explosão (5) e o fogo (1 por segundo) feriram", b.vida < 50 - MORTEIRO.dano)
        assertTrue(p.estados.queimando(b))
    }

    // ---- revisão 2: ricochete, parede fina, fragmentos, granada própria, alcance

    /** Põe o jogador de frente para uma parede de uma célula só (livre de 3 células antes, uma parede, e livre depois) e devolve o x da parede. */
    private fun Partida.diante1Parede(): Int {
        val (px, py) = (0 until mapa.altura).flatMap { y -> (0 until mapa.largura).map { it to y } }
            .first { (x, y) -> (0..2).all { !bloqueia(x + it, y) } && barraVista(x + 3, y) && (4..9).all { !bloqueia(x + it, y) } }
        jogador.x = px + 0.5; jogador.y = py + 0.5
        return px + 3
    }

    @Test fun ricocheteDaMetralhaSegueParaOBichoMaisPertoDoFimDaBala() {
        val p = partida().com(METRALHA)
        melhoria(METRALHA, "metralha-ricochete").aplicar(p.jogador)
        val frente = p.bicho(4.0)
        val lado = p.bicho(4.0, 2.5) // fora da mira, mas a 2,5 do ponto onde a bala acaba
        val longe = p.bicho(4.0, 9.0)
        p.atirar()
        assertEquals(1, 99 - frente.vida)
        assertEquals("a bala ricocheteou no bicho do lado", 1, 99 - lado.vida)
        assertEquals(99, longe.vida)
        val sem = partida().com(METRALHA)
        sem.bicho(4.0)
        val outro = sem.bicho(4.0, 2.5)
        sem.atirar()
        assertEquals("sem a melhoria, só um", 99, outro.vida)
    }

    @Test fun arpaoComAMelhoriaAtravessaParedeFinaESemElaNao() {
        val sem = partida().com(ARPAO)
        val x = sem.diante1Parede()
        val atras = sem.bicho(x + 1.5 - sem.jogador.x)
        sem.atirar()
        assertEquals("a parede barra o arpão", 99, atras.vida)
        val p = partida().com(ARPAO)
        melhoria(ARPAO, "arpao-parede").aplicar(p.jogador)
        p.diante1Parede()
        val depois = p.bicho(x + 1.5 - p.jogador.x)
        p.atirar()
        assertEquals("o arpão passou pela parede fina", 99 - ARPAO.dano, depois.vida)
    }

    @Test fun morteiroComFragmentosSoltaQuatroArcosCurtosDaExplosao() {
        val p = partida().com(MORTEIRO)
        melhoria(MORTEIRO, "morteiro-fragmenta").aplicar(p.jogador)
        p.bicho(6.0, vida = 1)
        p.atirar()
        var estilhacos = 0
        repeat(60) { p.passo(dt, Entrada()); estilhacos = maxOf(estilhacos, p.projeteis.count { it.voo == 2.5 }) }
        assertEquals("a explosão soltou 4 estilhaços", 4, estilhacos)
        assertTrue("os estilhaços acabaram", p.projeteis.isEmpty())
    }

    @Test fun granadaDoJogadorNaoOFereMesmoComBichoColado() {
        val p = partida().com(MORTEIRO)
        p.jogador.vida = 50.0
        p.estados.atordoar(p.bicho(1.0, vida = 99), 99.0) // atordoado: não é ele que fere o jogador
        p.atirar()
        repeat(40) { p.passo(dt, Entrada()) }
        assertEquals("a explosão fere o bicho, não o jogador", 50.0, p.jogador.vida, 1e-9)
        assertTrue(p.bichos.single().vida < 99)
    }

    @Test fun morteiroEORaioAtiramSoAteOSeuAlcance() {
        assertEquals(14.0, MORTEIRO.alcance, 1e-9)
        assertEquals(16.0, RAIO.alcance, 1e-9)
        val p = partida().com(RAIO)
        val longe = p.bicho(30.0)
        p.atirar()
        assertEquals("o raio não pega alvo além do alcance", 99, longe.vida)
    }

    // ---- munição, troca

    @Test fun morteSoltaMunicaoDaArmaNaMaoEOItemVoaAteOJogador() {
        val p = partida().com(ESCOPETA)
        p.jogador.municao["escopeta"] = 5
        p.bicho(1.8, vida = 1)
        p.atirar()
        val item = p.itens.single { it.tipo == TipoDeItem.MUNICAO }
        assertEquals("escopeta", item.arma)
        val x = item.x
        p.passo(dt, Entrada())
        assertTrue("voa até o jogador", item.x < x || item !in p.itens)
        repeat(30) { p.passo(dt, Entrada()) }
        assertTrue(p.itens.none { it.tipo == TipoDeItem.MUNICAO })
        assertEquals(4 + ESCOPETA.municao / 4 + 1, p.jogador.municao["escopeta"])
    }

    @Test fun municaoNaoPassaDoCheio() {
        val p = partida().com(ESCOPETA)
        p.itens += Item(p.jogador.x, p.jogador.y, TipoDeItem.MUNICAO, "escopeta")
        p.passo(dt, Entrada())
        assertEquals(ESCOPETA.municao, p.jogador.municao["escopeta"])
    }

    @Test fun comAPistolaNaMaoAMunicaoVaiParaAArmaMaisVazia() {
        val p = partida().com(ESCOPETA).com(METRALHA)
        p.jogador.municao["escopeta"] = 2
        p.escolherArma("pistola")
        p.bicho(3.0, vida = 1)
        p.passo(dt, Entrada()) // a troca
        repeat(10) { p.atirar() }
        assertEquals("escopeta", p.itens.single { it.tipo == TipoDeItem.MUNICAO }.arma)
    }

    @Test fun acabouAMunicaoVoltaParaAPistola() {
        val p = partida().com(ESCOPETA)
        p.jogador.municao["escopeta"] = 1
        p.atirar()
        assertSame(PISTOLA, p.jogador.arma)
        assertSame(ESCOPETA, p.jogador.anterior)
        assertEquals(0, p.jogador.municao["escopeta"])
        val tiro = p.passo(1.0, Entrada(atirar = true))
        assertTrue(tiro.eventos.any { it == Evento(TipoDeEvento.TIRO, "pistola") })
    }

    @Test fun trocarArmaAlternaAsDuasUltimasEEscolherArmaPegaPeloId() {
        val p = partida().com(ESCOPETA).com(ARPAO)
        assertSame(ARPAO, p.jogador.arma)
        p.trocarArma()
        assertSame(ESCOPETA, p.jogador.arma)
        p.trocarArma()
        assertSame(ARPAO, p.jogador.arma)
        p.escolherArma("pistola")
        assertSame(PISTOLA, p.jogador.arma)
        p.escolherArma("raio") // não tem
        assertSame(PISTOLA, p.jogador.arma)
    }

    @Test fun trocaLevaTrintaCentesimosDeDescerESubirEBloqueiaOTiro() {
        val p = partida().com(PISTOLA)
        p.escolherArma("pistola")
        p.receber(METRALHA)
        val logo = p.atirar()
        assertFalse("na troca não atira", logo.eventos.any { it.tipo == TipoDeEvento.TIRO })
        assertSame("no começo a que sai ainda aparece", PISTOLA, SpritesDeArmas.pose(p).arma)
        repeat(6) { p.passo(dt, Entrada()) }
        assertSame("passada a metade, a nova sobe", METRALHA, SpritesDeArmas.pose(p).arma)
        repeat(10) { p.passo(dt, Entrada()) }
        assertTrue(p.atirar().eventos.any { it.tipo == TipoDeEvento.TIRO })
    }

    @Test fun poseTemRecuoFlashBalancoETroca() {
        val p = partida().com(PISTOLA)
        val parado = SpritesDeArmas.pose(p)
        assertEquals(0.0, parado.flash, 1e-9)
        p.atirar()
        val tiro = SpritesDeArmas.pose(p)
        assertTrue(tiro.flash > 0.5 && tiro.dy > parado.dy + 0.03 && tiro.giro < parado.giro)
        repeat(8) { p.passo(dt, Entrada()) }
        assertEquals(0.0, SpritesDeArmas.pose(p).flash, 1e-9)
        val anda = (1..20).map { p.passo(dt, Entrada(andarY = 1.0)); SpritesDeArmas.pose(p) }
        assertTrue("o balanço mexe a arma ao andar", anda.map { it.dx }.toSet().size > 5 && anda.last().dy > 0.0)
        val troca = partida().com(PISTOLA).apply { receber(ESCOPETA) }
        repeat(4) { troca.passo(dt, Entrada()) }
        assertTrue("a arma desce na troca", SpritesDeArmas.pose(troca).dy > 0.2)
    }

    // ---- altares e melhorias

    @Test fun limiaresDosAltaresParaN10N70EN1000() {
        assertEquals(listOf(2, 3, 4, 6, 8), Progressao.limiares(10))
        assertEquals(listOf(10, 14, 28, 42, 56), Progressao.limiares(70))
        assertEquals(listOf(140, 200, 400, 600, 800), Progressao.limiares(1000))
        assertEquals(listOf(14, 20, 40, 60, 80), Progressao.limiares(100)) // 100 * 0,14 em ponto flutuante dá 14,000000000000002
        assertEquals(listOf(7, 10, 20, 30, 40), Progressao.limiares(50))
    }

    @Test fun osAltaresAparecemNaOrdemEDaoArmaOuEscolha() {
        for (meta in listOf(10, 70, 1000)) {
            val p = Partida(Mapa.carregar("exemplo"), meta, Dificuldade.NORMAL, 7)
            p.jogador.vida = 1e9
            val limiares = Progressao.limiares(meta)
            val vistos = mutableListOf<Int>()
            var armas = 1
            for (n in 1..meta) {
                p.andarUmPouco()
                p.bichos.clear() // os bandos que nascem em volta não derrubam o jogador (uma explosão em cadeia o mataria e pausaria os altares)
                p.matar(Bicho(RASTEJO, 0.0, 0.0))
                p.jogador.vida = 1e9 // depois do abate (a cura por morte o devolveria à vida máxima); morrer (e renascer com a vida normal) pausa os altares
                p.passo(dt, Entrada())
                val a = p.altar ?: continue
                vistos += p.mortes
                assertEquals("N=$meta: o altar ${vistos.size - 1} nasce na morte ${limiares[vistos.size - 1]}", limiares[vistos.size - 1], p.mortes)
                p.jogador.x = a.x
                p.jogador.y = a.y
                val e = p.passo(dt, Entrada())
                if (a.indice % 2 == 0) {
                    assertEquals("N=$meta: o altar ${a.indice} dá arma", ++armas, p.jogador.armas.size)
                    assertNull(e.escolha)
                } else {
                    assertEquals("N=$meta: o altar ${a.indice} dá duas cartas", 2, e.escolha!!.size)
                    assertTrue("uma carta tem custo", e.escolha.any { it.custo != null })
                    p.passo(dt, Entrada(escolher = 1))
                }
            }
            assertEquals("N=$meta: os cinco altares", limiares, vistos)
            assertEquals(4, p.jogador.armas.size)
        }
    }

    @Test fun naPartidaDeSetentaASegundaArmaChegaNaMorteDez() {
        val p = Partida(Mapa.carregar("exemplo"), 70, Dificuldade.NORMAL, 3)
        p.jogador.vida = 1e9
        p.andarUmPouco()
        repeat(9) { p.matar(Bicho(RASTEJO, 0.0, 0.0)) }
        p.passo(dt, Entrada())
        assertNull(p.altar)
        p.matar(Bicho(RASTEJO, 0.0, 0.0))
        p.passo(dt, Entrada())
        val altar = p.altar!!
        p.jogador.x = altar.x
        p.jogador.y = altar.y
        p.passo(dt, Entrada())
        assertEquals(2, p.jogador.armas.size)
        assertTrue("a 2ª arma é do primeiro grupo", p.jogador.arma.tier == 1)
    }

    @Test fun todaCartaDoAltarTemCartaComCustoParaCadaArmaNaMao() {
        for (arma in ARMAS) for (semente in 1..60) {
            val j = Jogador(0.0, 0.0).apply { this.arma = arma }
            val cartas = Progressao.cartas(j, Random(semente))
            assertEquals("${arma.id}: duas cartas", 2, cartas.size)
            assertTrue("${arma.id} semente $semente: nenhuma carta com custo", cartas.any { it.custo != null })
        }
    }

    @Test fun melhoriaMudaOQueDizEAArmaLe() {
        val j = Jogador(0.0, 0.0)
        melhoria(ESCOPETA, "escopeta-largo").aplicar(j)
        assertEquals(3.0, j.extra("escopeta.leque"), 1e-9)
        assertEquals(0.0, j.extra("metralha.leque"), 1e-9)
        melhoria(PISTOLA, "pistola-pesada").aplicar(j)
        assertEquals(PISTOLA.dano + 1, PISTOLA.danoCom(j))
        assertEquals(ESCOPETA.dano, ESCOPETA.danoCom(j))
        assertTrue(PISTOLA.intervaloCom(j) > PISTOLA.intervalo)
        j.somar("pistola.cadencia", -2.0) // o corte: a cadência não deixa o intervalo passar de 2,5x o base
        assertEquals(PISTOLA.intervalo * 2.5, PISTOLA.intervaloCom(j), 1e-9)
    }

    @Test fun melhoriaGeralComCustoFazOQueDiz() {
        val j = Jogador(0.0, 0.0)
        MELHORIAS_GERAIS.first { it.id == "vampiro" }.aplicar(j)
        assertEquals(85, j.vidaMax)
        assertEquals(3.0, j.curaPorMorte, 1e-9)
        MELHORIAS_GERAIS.first { it.id == "canhao" }.aplicar(j)
        assertEquals(1.25, j.multDano, 1e-9)
        assertEquals("+25% sobre 1 dá 5 em 4 tiros, não 8", 5, (1..4).sumOf { j.danoDoTiro(1) })
        assertEquals(0.25, j.extra(VULNERAVEL), 1e-9)
    }

    @Test fun oitoArmasCadaUmaComPapelSpriteEMelhorias() {
        assertEquals(8, ARMAS.size)
        assertEquals(8, ARMAS.map { it.id }.toSet().size)
        ARMAS.forEach {
            assertTrue("${it.id}: papel", it.papel.isNotBlank())
            assertTrue("${it.id}: 3 ou mais melhorias", it.melhorias.size >= 3)
            assertTrue("${it.id}: uma melhoria com custo", it.melhorias.any { m -> m.custo != null })
            assertNotNull(it.arte)
        }
        assertEquals(setOf("pistola", "escopeta", "metralha", "arpao", "morteiro", "raio", "lanca-chamas", "rifle"), ARMAS.map { it.id }.toSet())
    }

    // ---- ponta a ponta

    @Test fun cadaArmaMataComOPilotoDeVerdade() {
        for (arma in ARMAS) {
            val p = Partida(Mapa.carregar("exemplo"), 1000, Dificuldade.NORMAL, 5)
            p.receber(arma)
            val piloto = Piloto()
            repeat(30 * 300) { p.passo(dt, piloto.entrada(p)) } // o bando seguinte nasce 1,5 s depois de o atual cair (8 s com o jogador perto do altar)
            assertTrue("${arma.id}: o piloto devia matar com ela (${p.abatidos})", (p.abatidos[arma.id] ?: 0) >= 3)
        }
    }

    private fun melhoria(arma: Arma, id: String) = arma.melhorias.first { it.id == id }

    // ---- revisão: empurrão, tiro duplo, troca, auto-fire e atordoamento

    @Test fun empurraUmaVezPorBichoEPoraNaParede() {
        val p = partida().com(ESCOPETA)
        melhoria(ESCOPETA, "escopeta-empurra").aplicar(p.jogador)
        val b = p.bicho(2.0, vida = 99)
        p.atirar()
        assertEquals("um empurrão só, mesmo com vários chumbos", 1.2, Math.hypot(b.x - p.jogador.x, b.y - p.jogador.y) - 2.0, 0.15)
        val q = partida().com(ESCOPETA)
        melhoria(ESCOPETA, "escopeta-empurra").aplicar(q.jogador)
        val (px, py) = (0 until q.mapa.altura).flatMap { y -> (0 until q.mapa.largura).map { it to y } }
            .first { (x, y) -> (0..3).all { !q.bloqueia(x + it, y) } && q.bloqueia(x + 4, y) && !q.bloqueia(x + 5, y) }
        q.jogador.x = px + 0.5; q.jogador.y = py + 0.5
        val parede = px + 4
        val colado = q.bicho(parede - 0.1 - q.jogador.x, vida = 99)
        q.atirar()
        assertTrue("não atravessa a parede", colado.x < parede)
    }

    @Test fun tiroDuploDaPistolaNaoPerdeOBichoLongeNemOTraco() {
        val p = partida().com(PISTOLA)
        melhoria(PISTOLA, "pistola-duplo").aplicar(p.jogador)
        val b = p.bicho(18.0, vida = 99)
        p.atirar()
        assertTrue("as duas balas acertam o bicho no centro", b.vida <= 97)
    }

    @Test fun trocarPulaArmaSemMunicao() {
        val p = partida().com(ESCOPETA)
        p.receber(METRALHA)
        p.jogador.municao["escopeta"] = 0
        p.escolherArma("pistola")
        p.trocarArma()
        assertSame("a Escopeta vazia não entra", METRALHA, p.jogador.arma)
    }

    @Test fun escolherArmaVaziaNaoTroca() {
        val p = partida().com(ESCOPETA)
        p.jogador.municao["escopeta"] = 0
        p.escolherArma("pistola")
        p.escolherArma("escopeta")
        assertSame(PISTOLA, p.jogador.arma)
    }

    @Test fun autoFireSoAtiraDentroDoAlcance() {
        val p = partida(d = Dificuldade.EASY).com(LANCA_CHAMAS).apply { andarUmPouco() }
        p.bicho(20.0, vida = 99).idade = Render.SURGIR
        repeat(10) { p.passo(dt, Entrada()) }
        assertEquals("fora do alcance de 4 células, não gasta combustível", LANCA_CHAMAS.municao, p.jogador.municao["lanca-chamas"])
        val perto = partida(d = Dificuldade.EASY).com(LANCA_CHAMAS).apply { andarUmPouco() }
        perto.bicho(3.0, vida = 99).idade = Render.SURGIR
        repeat(3) { perto.passo(dt, Entrada()) }
        assertTrue(perto.jogador.municao.getValue("lanca-chamas") < LANCA_CHAMAS.municao)
        val parado = partida(d = Dificuldade.EASY).com(LANCA_CHAMAS)
        parado.bicho(3.0, vida = 99).idade = Render.SURGIR
        repeat(3) { parado.passo(dt, Entrada()) }
        assertEquals("parado, o auto-fire não atira", LANCA_CHAMAS.municao, parado.jogador.municao["lanca-chamas"])
    }

    @Test fun autoFireNaoMiraOBichoQueAindaSurge() {
        val p = partida(d = Dificuldade.EASY).com(PISTOLA).apply { andarUmPouco() }
        val b = p.bicho(3.0)
        repeat(3) { assertFalse("atirou no bicho recém-nascido", p.passo(dt, Entrada()).eventos.any { it.tipo == TipoDeEvento.TIRO }) }
        b.idade = Render.SURGIR
        assertTrue("o bicho que já surgiu não foi atingido", (0 until 10).any { p.passo(dt, Entrada()).eventos.any { it.tipo == TipoDeEvento.TIRO } })
    }

    @Test fun atordoamentoTemImunidadeDepoisEOChefeNaoPara() {
        val p = partida().com(PISTOLA)
        val b = p.bicho(5.0)
        p.estados.atordoar(b, 0.3)
        assertTrue(p.estados.atordoado(b))
        repeat(12) { p.passo(dt, Entrada()) } // 0,4 s: acordou
        assertFalse(p.estados.atordoado(b))
        p.estados.atordoar(b, 0.3)
        assertFalse("logo depois de acordar, imune", p.estados.atordoado(b))
        repeat(40) { p.passo(dt, Entrada()) }
        p.estados.atordoar(b, 0.3)
        assertTrue("passada a imunidade, para de novo", p.estados.atordoado(b))
        val chefe = Bicho(p.tema.chefe, p.jogador.x + 6, p.jogador.y).also { p.bichos += it }
        p.estados.atordoar(chefe, 2.0)
        assertFalse(p.estados.atordoado(chefe))
    }
}
