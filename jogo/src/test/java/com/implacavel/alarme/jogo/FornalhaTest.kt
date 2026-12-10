package com.implacavel.alarme.jogo

import java.util.concurrent.Executors
import java.util.function.LongSupplier
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** O mapa Fornalha: a regra da lava e da crosta, o barril de magma, os bichos de pele nova, o céu, o brilho no escuro e a partida inteira. */
class FornalhaTest {
    private val dt = 1.0 / 30

    /** Uma arena pequena do tema Fornalha: `L` lava, `C` crosta, `B` barril de magma, `#` parede; o jogador nasce em (1, 1) e a vida não acaba. */
    private fun arena(vararg linhas: String): Partida {
        val mapa = Mapa.ler(
            "id: t\nnome: T\ntema: fornalha\nnascer: 1 1\nmarco: 1 1\ncircuito: 1,1 2,1\nlegenda:\n" +
                ".: piso=basalto-chao\n#: parede=basalto altura=1.5\nL: piso=magma dano=16\nC: piso=crosta dano=16\nB: piso=basalto-chao objeto=barril-magma\ngrade:\n" + linhas.joinToString("\n"),
        )
        return Partida(mapa, 1000, Dificuldade.NORMAL, 1).also {
            it.bichosDoTema = listOf(TipoDeBicho("rastejo", vida = 2, velocidade = 0.0, alcance = 0.0, aviso = 9.0, recuo = 9.0, dano = 0)) // ninguém se mexe
            it.jogador.vidaMax = 1000
            it.jogador.vida = 1000.0
            it.jogador.angulo = 0.0
        }
    }

    private fun Partida.rodar(segundos: Double) = repeat((segundos / dt).toInt()) { passo(dt, Entrada()) }

    private fun Partida.em(x: Double, y: Double = 1.5) { jogador.x = x; jogador.y = y }

    private fun Partida.piso(x: Int, y: Int = 1) = pisos[y * mapa.largura + x]

    @Test fun lavaQueimaPorSegundoEBrilhaNoEscuro() {
        val p = arena("#####", "#.L.#", "#####")
        p.em(2.5)
        p.rodar(1.0)
        assertEquals(1000.0 - 16, p.jogador.vida, 0.6)
        p.em(1.5)
        val antes = p.jogador.vida
        p.rodar(1.0)
        assertEquals(antes, p.jogador.vida, 0.0)
        assertTrue("a lava tem pixels de brasa", Pisos.todas.getValue("magma").any { it ushr 24 == Render.BRASA })
    }

    @Test fun crostaRachaTresSegundosDepoisDePisadaEVoltaEmVinteQueima() {
        val p = arena("######", "#.C..#", "######")
        val crosta = p.piso(2)
        p.em(2.5)
        p.rodar(1.0)
        assertSame("intacta no primeiro segundo", crosta, p.piso(2))
        p.rodar(0.8)
        assertSame("esquenta antes de rachar", Pisos.todas.getValue("crosta-quente"), p.piso(2))
        assertEquals("ainda não queima", 1000.0, p.jogador.vida, 0.0)
        p.rodar(1.4)
        assertSame("racha aos 3 s", Pisos.todas.getValue("magma"), p.piso(2))
        assertTrue("agora queima", p.jogador.vida < 1000.0)
        p.em(4.5)
        val vida = p.jogador.vida
        p.rodar(19.0)
        assertSame("ainda é lava aos 22 s", Pisos.todas.getValue("magma"), p.piso(2))
        p.rodar(2.0)
        assertSame("se refaz depois de 20 s de lava", crosta, p.piso(2))
        assertEquals(vida, p.jogador.vida, 0.0)
        p.em(2.5)
        p.rodar(1.0)
        assertEquals("a crosta nova aguenta de novo", vida, p.jogador.vida, 0.0)
    }

    @Test fun crostaQueNinguemPisouFicaIntacta() {
        val p = arena("######", "#.C..#", "######")
        p.rodar(10.0)
        assertSame(Pisos.todas.getValue("crosta"), p.piso(2))
    }

    @Test fun cadaCrostaRachaPeloSeuProprioRelogio() {
        val p = arena("#######", "#.CCC.#", "#######")
        p.em(2.5)
        p.rodar(1.7)
        p.em(3.5)
        p.rodar(1.4) // 3,1 s na primeira e 1,4 s na segunda
        assertSame(Pisos.todas.getValue("magma"), p.piso(2))
        assertNotSame(Pisos.todas.getValue("magma"), p.piso(3))
        assertSame(Pisos.todas.getValue("crosta"), p.piso(4))
    }

    @Test fun barrilDeMagmaExplodeEFereQuemEstaPerto() {
        val p = arena("#########", "#..B....#", "#########")
        p.em(4.5)
        val barril = p.objetos.single()
        barril.levar(1, p)
        val eventos = (1..30).flatMap { p.passo(dt, Entrada()).eventos }
        assertTrue(eventos.any { it.tipo == TipoDeEvento.EXPLOSAO })
        assertTrue("o barril é de magma", p.objetos.isEmpty())
        assertTrue("fere a 1,5 célula", p.jogador.vida < 1000.0)
    }

    @Test fun temaTemQuatroBichosComPeleEAMesmaRegra() {
        val tema = TEMAS.first { it.id == "fornalha" }
        assertTrue(tema.bichos.size >= 4)
        assertEquals(listOf("rastejo", "bolha", "cuspidor", "casco"), tema.bichos.map { it.id })
        tema.bichos.forEach { assertNotSame("${it.id} sem pele", SpritesDeBichos.todas.getValue(it.id), it.quadros); assertTrue(it.pele.endsWith("-fornalha")) }
        assertSame(CHEFE_DE_FORNALHA, tema.chefe)
        assertEquals(CHEFE_DO_EXEMPLO.vida, tema.chefe.vida)
        assertEquals(RASTEJO.vida, RASTEJO_DE_FORNALHA.vida)
        assertEquals(CASCO.vida, CASCO_DE_FORNALHA.vida)
        listOf("cuspe-fornalha", "rajada-fornalha").forEach { assertNotNull(it, SpritesDeObjetos.todas[it]) }
        assertEquals("borbulhar", tema.som)
    }

    @Test fun cuspidorCospeABolaDeMagmaEOChefeAsRajadasDele() {
        val p = arena("###############", "#.............#", "###############")
        p.em(1.5)
        val cuspidor = Bicho(CUSPIDOR_DE_FORNALHA, 9.5, 1.5).also { p.bichos += it }
        val chefe = Bicho(CHEFE_DE_FORNALHA, 12.5, 1.5).also { p.bichos += it }
        val figuras = HashSet<String>()
        repeat(30 * 12) { p.passo(dt, Entrada()); p.projeteis.forEach { figuras += it.sprite } }
        assertTrue("projéteis: $figuras", "cuspe-fornalha" in figuras)
        assertTrue("projéteis: $figuras", "rajada-fornalha" in figuras)
        assertTrue(figuras.none { it == "cuspe" || it == "rajada" })
        assertTrue(cuspidor in p.bichos && chefe in p.bichos)
    }

    @Test fun oChefeChamaRastejosDaPeleDoTema() {
        val p = arena("###############", "#.............#", "###############")
        val chefe = Bicho(CHEFE_DE_FORNALHA, 12.5, 1.5).also { p.bichos += it }
        repeat(30 * 12) { p.passo(dt, Entrada()) }
        assertTrue(chefe in p.bichos)
        assertTrue("reforço de Rastejo de fornalha", p.bichos.any { it.tipo === RASTEJO_DE_FORNALHA })
    }

    @Test fun mapaTemCentoEVinteEOitoESeteLugaresComNome() {
        val m = Mapa.carregar("fornalha")
        assertTrue("fornalha" in Mapa.ids)
        assertEquals(128, m.largura)
        assertEquals(128, m.altura)
        assertEquals("fornalha", m.tema)
        assertEquals(
            setOf("The Foundry", "Chain Bridge", "Magma Lake", "Ember Heart", "Obsidian Temple", "Geyser Field", "The Mines"),
            m.lugares.map { it.nome }.toSet(),
        )
        m.lugares.forEach { l -> assertTrue("o circuito passa por ${l.nome}", m.trilha.any { l.contem(it.x, it.y) }) }
        assertTrue("o circuito é a rota entre os lugares: de 300 a 500 células", m.trilha.size in 300..500)
    }

    @Test fun cadaLugarTemOsSeusMoveis() {
        val m = Mapa.carregar("fornalha")
        fun em(lugar: String, objeto: String) = (0 until m.altura).sumOf { y -> (0 until m.largura).count { x -> m.celula(x, y).objeto == objeto && m.lugares.first { it.nome == lugar }.contem(x + 0.5, y + 0.5) } }
        listOf("The Foundry" to "caldeirao", "The Foundry" to "forno", "The Foundry" to "bigorna", "The Foundry" to "lingotes", "The Mines" to "vagonete",
            "Geyser Field" to "geiser", "Obsidian Temple" to "pilar-obsidiana", "Obsidian Temple" to "estatua-obsidiana")
            .forEach { (lugar, objeto) -> assertTrue("$lugar sem $objeto", em(lugar, objeto) > 0) }
        val todos = (0 until m.altura).flatMap { y -> (0 until m.largura).map { x -> m.celula(x, y).objeto } }.toSet()
        assertTrue("falta rocha no mapa", "rocha" in todos)
    }

    @Test fun circuitoNuncaPisaEmLavaNemCrosta() {
        val m = Mapa.carregar("fornalha")
        m.trilha.forEach {
            val c = m.celula(it.x.toInt(), it.y.toInt())
            assertTrue("a trilha em $it queima", c.danoPorSegundo == 0.0 && c.piso != "crosta")
        }
    }

    @Test fun lavaSoEmRiosELagosNuncaEmBlocosSoltos() {
        val m = Mapa.carregar("fornalha")
        val quente = { x: Int, y: Int -> m.celula(x, y).danoPorSegundo > 0 }
        val visto = HashSet<Int>()
        for (y in 0 until m.altura) for (x in 0 until m.largura) {
            if (!quente(x, y) || y * m.largura + x in visto) continue
            val fila = ArrayDeque(listOf(x to y))
            visto += y * m.largura + x
            var n = 0
            while (fila.isNotEmpty()) {
                val (cx, cy) = fila.removeFirst()
                n++
                for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                    val k = (cy + dy) * m.largura + cx + dx
                    if (quente(cx + dx, cy + dy) && visto.add(k)) fila += (cx + dx) to (cy + dy)
                }
            }
            assertTrue("um bloco solto de lava em ($x, $y): $n células", n >= 12)
        }
    }

    @Test fun lavaTemMargemEPontesDePasso() {
        val m = Mapa.carregar("fornalha")
        val pisos = (0 until m.altura).flatMap { y -> (0 until m.largura).map { x -> m.celula(x, y).piso } }.toSet()
        listOf("magma", "margem", "crosta", "passarela").forEach { assertTrue(it, it in pisos) }
        // toda célula de lava que dá para um chão comum tem uma margem de permeio (a lava não encosta no basalto)
        for (y in 1 until m.altura - 1) for (x in 1 until m.largura - 1) if (m.celula(x, y).piso == "basalto-chao" && m.celula(x, y).parede == null)
            assertFalse("basalto encostado na lava em ($x, $y)", listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1).any { (dx, dy) -> m.celula(x + dx, y + dy).piso == "magma" })
    }

    @Test fun oCeuPulsaEAFornalhaTemPaletaPropria() {
        val tema = TEMAS.first { it.id == "fornalha" }
        val aceso = tema.ceuBrilho
        assertNotNull(aceso)
        assertEquals(tema.ceu.size, aceso!!.size)
        assertTrue("o céu aceso difere do apagado", tema.ceu.indices.count { tema.ceu[it] != aceso[it] } > 500)
        assertNotEquals(TEMAS.first().ceu[0], tema.ceu[0])
    }

    @Test fun lavaIgnoraANevoaENoEscuroOChaoComumNao() {
        val corredor = { piso: String ->
            val faixa = ".".repeat(14) + "L".repeat(25) + "#"
            val m = Mapa.ler(
                "id: t\nnome: T\ntema: fornalha\nnascer: 1 2\nmarco: 1 2\ncircuito: 1,2 2,2\nlegenda:\n.: piso=basalto-chao\n#: parede=basalto altura=1.5\nL: piso=$piso\ngrade:\n" +
                    listOf("#".repeat(40), faixa, faixa, faixa, "#".repeat(40)).joinToString("\n"),
            )
            Partida(m, 10, Dificuldade.NORMAL, 1).also { it.jogador.angulo = 0.0; it.jogador.vidaMax = 100000; it.jogador.vida = 1e5 }
        }
        fun quentes(p: Partida): Int {
            val executor = Executors.newSingleThreadExecutor()
            val pixels = IntArray(480 * 270)
            Render(executor).renderizar(pixels, 480, 270, p)
            executor.shutdownNow()
            return pixels.count { ((it shr 16) and 255) > 200 && ((it shr 8) and 255) in 60..230 && (it and 255) < 120 }
        }
        val lava = quentes(corredor("magma"))
        val comum = quentes(corredor("basalto-chao"))
        assertTrue("lava $lava pixels de fogo contra $comum no chão comum", lava > comum * 2 + 100)
    }

    @Test fun aCraterDoVulcaoPulsaNaTelaMesmoComTetoNoMapa() {
        val p = Partida(Mapa.carregar("fornalha"), 10, Dificuldade.NORMAL, 1)
        p.jogador.x = 82.5; p.jogador.y = 100.5; p.jogador.angulo = -Math.PI / 2 // campo aberto, de frente para o vulcão
        val executor = Executors.newSingleThreadExecutor()
        var agora = 525_000_000L // um quarto do período (2,1 s): o auge do brilho
        val render = Render(executor, relogio = LongSupplier { agora })
        val w = 390
        val h = 180
        fun cratera(): IntArray {
            val px = IntArray(w * h)
            render.renderizar(px, w, h, p)
            return IntArray(w / 2) { i -> px[(h / 2 * 35 / 100 + i % 14) * w + w / 4 + i] } // linhas de 35% a 50% do céu, no meio da tela
        }
        val a = cratera()
        agora = 1_575_000_000L // meio período depois ele está apagado, não importa quantos quadros passaram
        val b = cratera()
        executor.shutdownNow()
        assertTrue("a cratera não mudou entre os quadros", a.indices.count { a[it] != b[it] } > a.size / 4)
    }

    @Test fun cadaMapaDaFornalhaTermina() {
        for (d in Dificuldade.entries) {
            val m = Simulacao.rodar(Mapa.carregar("fornalha"), 70, d, limite = 1500.0)
            println("fornalha 70 $d: $m")
            assertTrue("fornalha $d não chegou a 70: $m", m.ate != null)
            assertEquals("bicho preso em $d: $m", 0, m.presos)
        }
    }
}
