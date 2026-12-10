package com.implacavel.alarme.jogo

import java.util.concurrent.Executors
import kotlin.math.PI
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
        assertTrue("faltam lugares: $nomes", nomes.containsAll(listOf("Mirror Lake", "Willow Hamlet", "Pinewood Sawmill", "Lost Camp", "Mossy Bridge", "Glowcap Glade", "Hawk Watch")))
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

    @Test fun oEspreitaSomeNaMoitaESaiAvisando() {
        val p = partidaDaMoita()
        p.jogador.x = 24.5
        val e = Bicho(ESPREITA, 11.5, 2.5).also { p.bichos += it }
        p.passo(dt, Entrada())
        assertTrue("o Espreita na moita não se desenha", e.oculto)
        e.x = 20.5 // sai da moita
        repeat(2) { p.passo(dt, Entrada()) }
        assertFalse("fora da moita ele aparece", e.oculto)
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
        val p = Partida(mapa, 70, Dificuldade.NORMAL, 1)
        repeat(30 * 12) { p.passo(dt, Piloto().entrada(p)) }
        assertTrue(p.bichos.isNotEmpty())
        for (b in p.bichos) assertSame(p.tema.quadrosDe(b.tipo), b.quadros)
        assertTrue(p.bichos.any { it.quadros !== it.tipo.quadros })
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
