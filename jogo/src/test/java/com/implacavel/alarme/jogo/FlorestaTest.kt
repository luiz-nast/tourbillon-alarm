package com.implacavel.alarme.jogo

import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** O mapa Floresta (os lugares, o marco, as rotas), a regra da moita, a pele dos bichos e a simulação de 70 mortes. */
class FlorestaTest {
    private val dt = 1.0 / 30
    private val mapa = Mapa.carregar("floresta")

    // ---- o mapa

    @Test fun omapaTem128PorLadoESeteLugaresComNomeMaisOMarco() {
        assertEquals(128, mapa.largura)
        assertEquals(128, mapa.altura)
        val nomes = mapa.lugares.map { it.nome }
        assertTrue("faltam lugares: $nomes", nomes.containsAll(listOf("Mirror Lake", "Willow Hamlet", "Pinewood Sawmill", "Lost Camp", "Mossy Bridge", "Lantern Glade", "Hawk Watch")))
        assertTrue(mapa.lugares.size >= 7)
        assertEquals("floresta", mapa.tema)
    }

    /** Há um raio em que três trilhas (o circuito que entra, o que sai e uma que vem do marco) cruzam a borda do lugar. */
    @Test fun cadaLugarTemTresEntradas() {
        for (lugar in mapa.lugares.filter { it.nome != "Old Crimson" }) {
            val melhor = (10..26).maxOf { k ->
                val r = lugar.raio * k / 20
                val ok = BooleanArray(360) { i ->
                    val c = mapa.celula((lugar.x + r * cos(2 * PI * i / 360)).toInt(), (lugar.y + r * sin(2 * PI * i / 360)).toInt())
                    c.piso in listOf("trilha", "deck", "laje-da-ponte") && c.passavel
                }
                ok.indices.count { ok[it] && !ok[(it + 359) % 360] }
            }
            assertTrue("${lugar.nome} tem só $melhor entradas", melhor >= 3)
        }
    }

    @Test fun oCircuitoPassaPertoDeCadaLugar() {
        for (lugar in mapa.lugares.filter { it.nome != "Old Crimson" }) {
            val perto = mapa.trilha.minOf { hypot(it.x - lugar.x, it.y - lugar.y) }
            assertTrue("${lugar.nome}: o circuito passa a $perto células", perto <= lugar.raio)
        }
    }

    /** A busca em largura a partir do `nascer` chega a cada lugar com nome, a cada ponto do circuito e ao marco. */
    @Test fun todoPontoImportanteEAlcancavelAPartirDoNascer() {
        val d = Partida(mapa, 70, Dificuldade.NORMAL, 1).distancias(mapa.nascer.x.toInt(), mapa.nascer.y.toInt())
        fun alcanca(x: Double, y: Double) = d[y.toInt() * mapa.largura + x.toInt()] >= 0
        for (l in mapa.lugares) assertTrue("${l.nome} não se alcança", alcanca(l.x, l.y))
        assertTrue("o marco não se alcança", alcanca(mapa.marco.x, mapa.marco.y))
        val fora = mapa.trilha.filter { !alcanca(it.x, it.y) }
        assertTrue("o circuito tem ${fora.size} pontos que não se alcançam: ${fora.take(3)}", fora.isEmpty())
    }

    /** Os encontros nascem a até 1,5 célula do circuito: com moita a até 4 células o Espreita nasce escondido na maior parte das voltas. */
    @Test fun aMaiorParteDoCircuitoTemMoitaPerto() {
        val moitas = (0 until mapa.altura).flatMap { y -> (0 until mapa.largura).map { x -> x to y } }.filter { (x, y) -> mapa.celula(x, y).esconde }
        val perto = mapa.trilha.count { t -> moitas.any { (x, y) -> hypot(x + 0.5 - t.x, y + 0.5 - t.y) <= RegraDaMoita.ALCANCE_DA_EMBOSCADA } }
        assertTrue("só $perto de ${mapa.trilha.size} pontos do circuito têm moita a 4 células", perto >= mapa.trilha.size * 0.6)
    }

    @Test fun oMarcoEUmaArvoreGiganteNoMeioELivreParaOChefe() {
        val arvores = (0 until mapa.altura).flatMap { y -> (0 until mapa.largura).map { x -> x to y } }.filter { (x, y) -> mapa.celula(x, y).objeto == "arvore-gigante" }
        assertEquals(1, arvores.size)
        val (ax, ay) = arvores.single()
        assertTrue("a árvore deve ficar perto do meio do mapa", hypot(ax - 64.0, ay - 64.0) < 20)
        assertTrue(mapa.celula(mapa.marco.x.toInt(), mapa.marco.y.toInt()).passavel)
        assertTrue(OBJETOS.first { it.id == "arvore-gigante" }.marco)
    }

    @Test fun oSegredoTemAParedeRachadaEOAltarExtra() {
        val celulas = (0 until mapa.altura).flatMap { y -> (0 until mapa.largura).map { x -> mapa.celula(x, y) } }
        assertEquals(1, celulas.count { it.objeto == "altar-extra" })
        assertTrue(celulas.any { it.parede == "rachada-pedra" && it.quebravel })
    }

    @Test fun asCabanasTemInteiroTetoEMoveis() {
        val celulas = (0 until mapa.altura).flatMap { y -> (0 until mapa.largura).map { x -> mapa.celula(x, y) } }
        assertTrue("faltam cabanas de tora", celulas.count { it.parede == "cabana" } > 60)
        assertTrue("falta o forro de madeira dentro das cabanas", celulas.count { it.teto == "forro-madeira" } > 150)
        for (m in listOf("cama", "mesa", "lareira", "estante", "fogao")) assertTrue("falta $m", celulas.any { it.objeto == m })
        assertTrue(celulas.count { it.janela } >= 12)
        assertTrue(celulas.count { it.porta } >= 5)
    }

    @Test fun aFlorestaTemTresTiposDeArvoreEMoitas() {
        val ids = (0 until mapa.altura).flatMap { y -> (0 until mapa.largura).map { x -> mapa.celula(x, y).objeto } }.filterNotNull().toSet()
        for (t in listOf("pinheiro", "carvalho", "betula")) assertTrue(t, t in ids)
        assertTrue("moita" in ids)
        assertTrue((0 until mapa.altura).sumOf { y -> (0 until mapa.largura).count { x -> mapa.celula(x, y).esconde } } > 80)
    }

    // ---- a regra da moita

    /** Uma sala de 30 x 5: moita de x = 8 a 14, onde o jogador entra; o resto é relva. */
    private fun partidaDaMoita(): Partida {
        val topo = "#".repeat(30)
        val linha = "#" + ".".repeat(7) + "m".repeat(7) + ".".repeat(14) + "#"
        val m = Mapa.ler(
            "id: t\nnome: T\ntema: floresta\nnascer: 2 2\nmarco: 2 2\ncircuito: 2,2 25,2\nlegenda:\n.: piso=relva\n#: parede=pedra\nm: piso=relva esconde objeto=moita\ngrade:\n" +
                listOf(topo, linha, linha, linha, topo).joinToString("\n"),
        )
        return Partida(m, 70, Dificuldade.NORMAL, 1).also { it.jogador.angulo = 0.0; it.jogador.x = 10.5; it.jogador.y = 2.5 }
    }

    /** Nada nasce atrás e perto: a Espreita não salta para a moita colada nas costas do jogador (a 2 células, atrás); com a moita à frente, salta. */
    @Test fun aEspreitaNaoSaltaParaAMoitaNasCostasDoJogador() {
        for ((angulo, salta) in listOf(0.0 to false, PI to true)) {
            val p = partidaDaMoita().also { it.jogador.x = 16.5; it.jogador.angulo = angulo }
            val e = Bicho(ESPREITA, 18.5, 2.5, quadros = p.tema.quadrosDe(ESPREITA)).also { p.bichos += it }
            p.passo(dt, Entrada())
            assertEquals("olhando a ${angulo / PI} PI, a Espreita em ${e.x}", salta, e.x < 15.0)
        }
    }

    @Test fun aMoitaEscondeDepoisDeDoisSegundosESairDevolveAVista() {
        val p = partidaDaMoita()
        val rastejo = Bicho(RASTEJO, 24.5, 2.5).also { p.bichos += it }
        var escondeuEm = -1.0
        var t = 0.0
        while (t < 1.9) { p.passo(dt, Entrada()); t += dt; assertFalse("escondeu cedo, aos $t s", p.escondido) }
        assertTrue("antes de sumir ele vem", rastejo.x < 24.5)
        while (t < 2.2) { p.passo(dt, Entrada()); t += dt; if (p.escondido && escondeuEm < 0) escondeuEm = t }
        assertTrue("escondeu aos $escondeuEm s", escondeuEm in 1.9..2.2)
        val x = rastejo.x
        val tipos = p.bichos.filter { it.fase == Fase.ANDAR }.associateWith { it.x to it.y }
        repeat(60) { p.passo(dt, Entrada()) }
        assertEquals("o bicho perdeu o jogador e ficou parado", x, rastejo.x, 1e-9)
        assertTrue(tipos.all { (b, pos) -> b.fase != Fase.ANDAR || (b.x to b.y) == pos || !p.escondido })
        p.jogador.x = 3.5
        p.passo(dt, Entrada())
        assertFalse("saiu da moita, a vista volta", p.escondido)
        p.jogador.x = 10.5
        repeat(30) { p.passo(dt, Entrada()) }
        assertFalse("entrar de novo recomeça a conta de 2 s", p.escondido)
    }

    @Test fun aMoitaAndaDevagarEEscurece() {
        val aberto = partidaDaMoita().also { it.jogador.x = 2.5; it.jogador.y = 2.5 }
        val moita = partidaDaMoita().also { it.jogador.x = 8.2; it.jogador.y = 2.5 }
        val x0a = aberto.jogador.x
        val x0m = moita.jogador.x
        repeat(30) { aberto.passo(dt, Entrada(andarY = 1.0)); moita.passo(dt, Entrada(andarY = 1.0)) }
        val a = aberto.jogador.x - x0a
        val m = moita.jogador.x - x0m
        assertTrue("aberto andou $a", a > 2.5)
        assertEquals("na moita a velocidade cai a ${RegraDaMoita.MULT_NA_MOITA}", RegraDaMoita.MULT_NA_MOITA, m / a, 0.06)
        assertEquals(RegraDaMoita.VISIBILIDADE_NA_MOITA, moita.visibilidade, 1e-9)
        assertEquals(1.0, aberto.visibilidade, 1e-9)
    }

    @Test fun atirarDeDentroDaMoitaRevelaPorUmSegundoEMeio() {
        val p = partidaDaMoita()
        var t = 0.0
        while (t < 2.2) { p.passo(dt, Entrada()); t += dt }
        assertTrue("escondido antes de atirar", p.escondido)
        p.passo(dt, Entrada(atirar = true))
        p.passo(dt, Entrada())
        assertTrue("atirou", p.desdeOTiro < 0.2)
        assertFalse("o tiro revela no passo seguinte", p.escondido)
        t = 0.0
        while (t < RegraDaMoita.SEGUNDOS_REVELADO - 0.1) { p.passo(dt, Entrada()); t += dt; assertFalse("revelado aos $t s do tiro", p.escondido) }
        p.bichos.clear() // os encontros nascem a partir de 3 s: sem eles por perto, só o tempo conta
        assertTrue("a cobertura cai com o tiro", p.cobertura < 1.0)
        while (t < RegraDaMoita.SEGUNDOS_REVELADO + RegraDaMoita.SEGUNDOS_PARA_SUMIR + 0.6) { p.passo(dt, Entrada()); p.bichos.clear(); t += dt }
        assertTrue("sem atirar, some de novo", p.escondido)
        assertEquals(1.0, p.cobertura, 1e-9)
    }

    @Test fun bichoColadoAchaOJogadorNaMoita() {
        val p = partidaDaMoita().also { it.jogador.vida = 1e9 }
        val perto = Bicho(RASTEJO, 12.0, 2.5).also { p.bichos += it }
        var avisou = false
        repeat(30 * 4) { p.passo(dt, Entrada()); avisou = avisou || perto.fase == Fase.AVISO; assertFalse("o bicho a ${hypot(perto.x - p.jogador.x, perto.y - p.jogador.y)} células o acha", p.escondido) }
        assertTrue("no meio do caminho ele já avisou ou golpeou", avisou || p.jogador.vida < 1e9)
    }

    @Test fun aCoberturaDeFolhasSoExisteNaMoita() {
        val p = partidaDaMoita()
        p.passo(dt, Entrada())
        assertEquals("na moita, a moldura fraca", RegraDaMoita.COBERTURA_NA_MOITA, p.cobertura, 0.1)
        p.jogador.x = 3.5
        p.passo(dt, Entrada())
        assertEquals(0.0, p.cobertura, 1e-9)
    }

    /** Quatro Espreitas que nascem juntos, a ±1,5 célula do mesmo centro, não caem todos na mesma moita. */
    @Test fun osEspreitasDeUmEncontroNaoViramUmBichoSo() {
        val moitas = (0 until mapa.altura).flatMap { y -> (0 until mapa.largura).map { x -> x to y } }.filter { (x, y) -> mapa.celula(x, y).esconde }
        val ponto = mapa.trilha.first { t -> moitas.count { (x, y) -> hypot(x + 0.5 - t.x, y + 0.5 - t.y) < 3.0 } >= 5 && !mapa.celula(t.x.toInt(), t.y.toInt()).esconde }
        val p = Partida(mapa, 70, Dificuldade.NORMAL, 1)
        val es = List(4) { Bicho(ESPREITA, ponto.x + (it - 1.5) * 0.4, ponto.y, quadros = p.tema.quadrosDe(ESPREITA)).also { b -> p.bichos += b } }
        p.passo(dt, Entrada())
        assertEquals("cada Espreita na sua moita", 4, es.map { it.x.toInt() to it.y.toInt() }.toSet().size)
    }

    /** O Espreita que nasce no circuito espera na moita e só aparece quando o piloto, andando pelo circuito do mapa real, chega perto (6 células). */
    @Test fun oEspreitaEsperaNaMoitaEsoApareceComOJogadorPerto() {
        val emboscadas = ArrayList<Pair<Double, Double>>() // quanto ficou oculto (s) e a que distância do jogador apareceu
        for (semente in 1L..4L) { // o sorteio dos bandos decide se o piloto passa perto de uma moita: várias sementes
            val p = Partida(mapa, 70, Dificuldade.NORMAL, semente)
            val piloto = Piloto()
            val ocultoHa = HashMap<Bicho, Double>()
            var passos = 0
            while (p.mortes < 70 && p.mortesDoJogador < 70 && passos++ < 30 * 60 * 15) {
                p.passo(dt, piloto.entrada(p).also { p.jogador.vida = p.jogador.vidaMax.toDouble() })
                for (b in p.bichos.filter { it.tipo === ESPREITA }) {
                    if (b.oculto) ocultoHa[b] = (ocultoHa[b] ?: 0.0) + dt
                    else ocultoHa.remove(b)?.let { emboscadas += it to hypot(b.x - p.jogador.x, b.y - p.jogador.y) }
                }
            }
        }
        assertTrue("algum Espreita esperou 2 s ou mais escondido e saiu a 6,5 células ou menos: $emboscadas", emboscadas.any { (t, d) -> t >= 2.0 && d <= 6.5 })
    }

    /** Perto do jogador o Espreita emboscado é solto e avisa. */
    @Test fun oEspreitaNasceNaMoitaDoMapaESaiAvisando() {
        val moitas = (0 until mapa.altura).flatMap { y -> (0 until mapa.largura).map { x -> x to y } }.filter { (x, y) -> mapa.celula(x, y).esconde }
        val ponto = mapa.trilha.first { t -> moitas.any { (x, y) -> hypot(x + 0.5 - t.x, y + 0.5 - t.y) in 2.0..3.5 } && !mapa.celula(t.x.toInt(), t.y.toInt()).esconde }
        val p = Partida(mapa, 70, Dificuldade.NORMAL, 1).also { it.jogador.vida = 1e9 }
        val e = Bicho(ESPREITA, ponto.x, ponto.y, quadros = p.tema.quadrosDe(ESPREITA)).also { p.bichos += it }
        p.passo(dt, Entrada())
        assertTrue("nasceu na moita (${e.x}, ${e.y})", mapa.celula(e.x.toInt(), e.y.toInt()).esconde)
        assertTrue("o Espreita na moita não se desenha", e.oculto)
        // o jogador chega a 2 a 3 células, numa célula livre e à vista
        val (jx, jy) = (-3..3).flatMap { dy -> (-3..3).map { dx -> e.x + dx to e.y + dy } }
            .first { (x, y) -> hypot(x - e.x, y - e.y) in 2.0..3.0 && !mapa.celula(x.toInt(), y.toInt()).esconde && !p.bloqueia(x.toInt(), y.toInt()) && p.linhaLivre(x, y, e.x, e.y) }
        p.jogador.x = jx; p.jogador.y = jy
        p.jogador.angulo = atan2(e.y - jy, e.x - jx)
        repeat(3) { p.passo(dt, Entrada()) }
        assertEquals("ao ver o jogador ele avisa", Fase.AVISO, e.fase)
        assertFalse("e aparece", e.oculto)
    }

    /** Longe, ou perto mas de costas para a moita, a emboscada espera sem teto de tempo: solta onde o dono não vê, o Espreita chegava por trás. */
    @Test fun oEspreitaSoSaiDaMoitaComAMoitaNaTela() {
        val moitas = (0 until mapa.altura).flatMap { y -> (0 until mapa.largura).map { x -> x to y } }.filter { (x, y) -> mapa.celula(x, y).esconde }
        val ponto = mapa.trilha.first { t -> moitas.any { (x, y) -> hypot(x + 0.5 - t.x, y + 0.5 - t.y) in 2.0..3.5 } && !mapa.celula(t.x.toInt(), t.y.toInt()).esconde }
        val p = Partida(mapa, 70, Dificuldade.NORMAL, 1).also { it.jogador.vida = 1e9 }
        val e = Bicho(ESPREITA, ponto.x, ponto.y, quadros = p.tema.quadrosDe(ESPREITA)).also { p.bichos += it }
        p.jogador.x = (ponto.x + 12).coerceAtMost(mapa.largura - 2.0); p.jogador.y = ponto.y // longe; fora da moita; de frente para ela
        p.jogador.angulo = PI
        p.passo(dt, Entrada())
        val (x, y) = e.x to e.y
        repeat(30 * 30) { p.passo(dt, Entrada()); p.jogador.x = (ponto.x + 12).coerceAtMost(mapa.largura - 2.0); p.jogador.y = ponto.y }
        assertEquals("a 30 s, longe, ele ainda espera na moita", 0.0, hypot(e.x - x, e.y - y), 0.1)
        p.jogador.x = x + 4.0; p.jogador.y = y; p.jogador.angulo = 0.0 // perto, de costas para a moita
        repeat(30 * 3) { p.passo(dt, Entrada()); p.jogador.x = x + 4.0; p.jogador.y = y }
        assertEquals("de costas ele espera", 0.0, hypot(e.x - x, e.y - y), 0.1)
        p.jogador.angulo = PI // vira para a moita
        repeat(30 * 3) { p.passo(dt, Entrada()); p.jogador.x = x + 4.0; p.jogador.y = y }
        assertTrue("com a moita na tela ele é solto e anda", e.fase != Fase.ANDAR || hypot(e.x - x, e.y - y) > 0.5)
        val preso = Bicho(ESPREITA, ponto.x, ponto.y, quadros = p.tema.quadrosDe(ESPREITA)).also { p.bichos += it }
        p.jogador.x = ponto.x + 30; p.jogador.angulo = PI // longe e de frente para a moita: fora da vaga de trás, o único que o tira é a espera máxima
        fun esperar(s: Int) = repeat(30 * s) { p.bichos.retainAll { it === preso }; p.passo(dt, Entrada()); p.jogador.x = ponto.x + 30 }
        esperar(RegraDaMoita.ESPERA_MAXIMA.toInt() - 1)
        assertTrue("antes da espera máxima ele segue na moita", preso in p.bichos)
        esperar(2)
        assertFalse("passada a espera máxima, quem nunca foi visto some em vez de ficar preso", preso in p.bichos)
    }

    /** Solto uma vez (o jogador chegou a 6 células), o Espreita não volta à moita quando o jogador se afasta de novo. */
    @Test fun oEspreitaSoltoNaoVoltaParaAMoita() {
        val moitas = (0 until mapa.altura).flatMap { y -> (0 until mapa.largura).map { x -> x to y } }.filter { (x, y) -> mapa.celula(x, y).esconde }
        val ponto = mapa.trilha.first { t -> moitas.any { (x, y) -> hypot(x + 0.5 - t.x, y + 0.5 - t.y) in 2.0..3.5 } && !mapa.celula(t.x.toInt(), t.y.toInt()).esconde }
        val p = Partida(mapa, 70, Dificuldade.NORMAL, 1).also { it.jogador.vida = 1e9 }
        val e = Bicho(ESPREITA, ponto.x, ponto.y, quadros = p.tema.quadrosDe(ESPREITA)).also { p.bichos += it }
        p.jogador.x = ponto.x + 12; p.jogador.y = ponto.y
        p.passo(dt, Entrada())
        val (cx, cy) = e.x to e.y // o centro da moita
        p.jogador.x = cx + 5.0; p.jogador.y = cy; p.jogador.angulo = PI // perto e de frente: solta
        p.passo(dt, Entrada())
        e.x = cx + 2.0 // já fora da moita
        p.jogador.x = cx + 10.0
        repeat(3) { p.passo(dt, Entrada()) }
        assertTrue("o Espreita solto voltou ao centro da moita", hypot(e.x - cx, e.y - cy) > 1.0)
        assertFalse("o Espreita solto ficou oculto", e.oculto)
    }

    @Test fun aMoldurasDeFolhasEscurecemAsBordasEDeixamOCentroLivre() {
        val p = partidaDaMoita()
        p.jogador.x = 3.5
        p.passo(dt, Entrada())
        val sem = quadro(p)
        p.cobertura = 1.0
        val com = quadro(p)
        val centro = 360 / 2 * 640 + 640 / 2
        assertEquals("o centro fica livre", sem[centro], com[centro])
        val canto = 5 * 640 + 5
        assertTrue("o canto vira folha", com[canto] != sem[canto] && (com[canto] shr 8 and 255) > (com[canto] shr 16 and 255))
    }

    @Test fun aMoitaDoCorpoNaoViraParedaoDePixels() {
        val p = partidaDaMoita()
        p.passo(dt, Entrada())
        val com = quadro(p)
        p.objetos.removeAll { hypot(it.x - p.jogador.x, it.y - p.jogador.y) < Render.PERTO_DEMAIS }
        assertTrue("a moita da própria célula existia", p.mapa.celula(p.jogador.x.toInt(), p.jogador.y.toInt()).objeto == "moita")
        assertTrue("sem a moita de perto o quadro é o mesmo", com.contentEquals(quadro(p)))
    }

    @Test fun aMoitaPertoComOJogadorForaDaMoitaSeDesenha() {
        val p = partidaDaMoita()
        p.jogador.x = 6.5
        p.passo(dt, Entrada())
        val com = quadro(p)
        p.objetos.removeAll { it.x < 9.0 } // a moita a 2 células, na frente do jogador (fora da moita)
        assertFalse("a moita a 2 células aparece no quadro", com.contentEquals(quadro(p)))
    }

    /** A copa de uma árvore nunca passa da borda do sprite: a primeira e a última linha e coluna são transparentes (senão sai cortada reta). */
    @Test fun nenhumaArvoreSaiCortadaNaBordaDoSprite() {
        for (id in listOf("pinheiro", "pinheiro-alto", "carvalho", "carvalho-velho", "betula", "betula-nova", "arvore-gigante")) {
            val px = SpritesDeObjetos.todas.getValue(id).pixels
            val lado = Math.round(Math.sqrt(px.size.toDouble())).toInt()
            val borda = (0 until lado).flatMap { listOf(it, (lado - 1) * lado + it, it * lado, it * lado + lado - 1) }
            assertTrue("$id tem pixel na borda em ${borda.filter { px[it] ushr 24 != 0 }.map { it % lado to it / lado }}", borda.all { px[it] ushr 24 == 0 })
        }
    }

    // ---- as peles do tema

    @Test fun aFlorestaTemQuatroTiposEUmChefeDePeleProprio() {
        val t = TEMAS.first { it.id == "floresta" }
        assertTrue(t.bichos.map { it.id }.toSet().containsAll(listOf("rastejo", "ligeiro", "espreita", "bolha")))
        for (b in t.bichos) assertNotSame("${b.id} sem pele do tema", b.quadros, t.quadrosDe(b))
        assertEquals("chefe-floresta", t.chefe.id)
        assertTrue(t.regras.single()() is RegraDaMoita)
    }

    @Test fun osBichosNascemComAPeleDoTema() {
        for (id in Mapa.ids) {
            val p = Partida(Mapa.carregar(id), 70, Dificuldade.NORMAL, 1)
            val vistos = HashSet<Bicho>()
            val piloto = Piloto()
            repeat(30 * 120) {
                p.passo(dt, piloto.entrada(p))
                for (b in p.bichos) if (vistos.add(b)) assertSame("$id: ${b.tipo.id} com a pele base", p.tema.quadrosDe(b.tipo), b.quadros)
            }
            assertTrue("$id: poucos bichos vistos (${vistos.size})", vistos.size > 10)
        }
    }

    @Test fun oChefeDaFlorestaNasceNoMarcoComAPelePropria() {
        val p = Partida(mapa, 10, Dificuldade.NORMAL, 1)
        while (p.mortes < 9 && p.mortesDoJogador < 50) p.passo(dt, Piloto().entrada(p).also { p.jogador.vida = p.jogador.vidaMax.toDouble() })
        repeat(30) { p.passo(dt, Piloto().entrada(p)) }
        val chefe = (p.bichos + p.mortos).firstOrNull { it.tipo === p.tema.chefe }
        assertTrue("o chefe nasce com 90% da meta", chefe != null)
        assertSame(SpritesDeBichos.todas.getValue("chefe-floresta"), chefe!!.quadros)
    }

    // ---- o marco

    private fun quadro(p: Partida): IntArray {
        val ex = Executors.newSingleThreadExecutor()
        val pixels = IntArray(640 * 360)
        Render(ex).renderizar(pixels, 640, 360, p)
        ex.shutdownNow()
        return pixels
    }

    /** A árvore na frente do marco, na mesma coluna, não vira um buraco pálido na copa: leva a mesma névoa limitada dele (mais escura que a pálida da névoa comum). */
    @Test fun aArvoreNaFrenteDoMarcoNaoFicaPalida() {
        val p = Partida(mapa, 70, Dificuldade.NORMAL, 1)
        val marco = p.objetos.single { it.tipo.id == "arvore-gigante" }
        p.objetos.retainAll { it === marco }
        p.jogador.x = 114.5; p.jogador.y = 62.5
        val angulo = Math.atan2(marco.y - p.jogador.y, marco.x - p.jogador.x)
        p.jogador.angulo = angulo
        p.passo(dt, Entrada())
        val semArvore = quadro(p)
        val arvore = ObjetoVivo(OBJETOS.first { it.id == "carvalho" }, p.jogador.x + 20 * Math.cos(angulo), p.jogador.y + 20 * Math.sin(angulo))
        p.objetos += arvore
        val com = quadro(p)
        p.objetos.remove(marco)
        val semMarco = quadro(p)
        p.objetos.remove(arvore)
        val soFundo = quadro(p)
        val daArvore = com.indices.filter { semMarco[it] != soFundo[it] } // os pixels do carvalho, onde estiverem
        fun brilho(q: IntArray) = daArvore.sumOf { (q[it] shr 16 and 255) + (q[it] shr 8 and 255) + (q[it] and 255) }
        assertTrue("o carvalho aparece: ${daArvore.size}", daArvore.size > 500)
        assertTrue("na frente do marco o carvalho é mais vivo (mais escuro) que na névoa comum: ${brilho(com)} contra ${brilho(semMarco)}", brilho(com) < brilho(semMarco))
    }

    @Test fun oMarcoSeVeDeLongeAlemDoAlcanceDaNevoa() {
        val p = Partida(mapa, 70, Dificuldade.NORMAL, 1)
        val arvore = p.objetos.single { it.tipo.id == "arvore-gigante" }
        // Da ponta leste da trilha do acampamento, a quase 40 células da árvore (o alcance da névoa é 26), olhando para ela
        p.jogador.x = 114.5; p.jogador.y = 62.5
        p.jogador.angulo = Math.atan2(arvore.y - p.jogador.y, arvore.x - p.jogador.x)
        assertTrue(hypot(arvore.x - p.jogador.x, arvore.y - p.jogador.y) > 35)
        p.passo(dt, Entrada())
        val com = quadro(p)
        p.objetos.remove(arvore)
        val sem = quadro(p)
        val diferentes = com.indices.count { com[it] != sem[it] }
        assertTrue("a árvore muda só $diferentes pixels do quadro", diferentes > 2000)
    }

    /** A copa carmim e laranja tem de se ver de longe: pixels de vermelho vivo (r alto, g e b baixos), que o verde da mata não tem. */
    @Test fun aCopaDoMarcoApareceVermelhaDeLongeEAcimaDasParedes() {
        for ((x, y) in listOf(114.5 to 62.5, 62.5 to 100.5, 98.5 to 90.5)) {
            val p = Partida(mapa, 70, Dificuldade.NORMAL, 1)
            val arvore = p.objetos.single { it.tipo.id == "arvore-gigante" }
            p.jogador.x = x; p.jogador.y = y
            p.jogador.angulo = Math.atan2(arvore.y - y, arvore.x - x)
            p.passo(dt, Entrada())
            val vermelhos = quadro(p).count { (it shr 16 and 255) > 150 && (it shr 8 and 255) < 130 && (it and 255) < 100 }
            assertTrue("de ($x, $y) só $vermelhos pixels de copa", vermelhos > 400)
        }
    }

    // ---- a simulação

    @Test fun setentaMortesNasTresDificuldadesDentroDoTempo() {
        for (d in Dificuldade.entries) {
            val m = Simulacao.rodar(mapa, 70, d, limite = 900.0)
            println("floresta $d 70: $m")
            assertTrue("floresta $d não chegou a 70: $m", m.ate != null)
            assertEquals("floresta $d: bicho preso: $m", 0, m.presos)
        }
    }
}
