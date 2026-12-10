package com.implacavel.alarme.jogo

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** O mapa Geleira (128 x 128, sete lugares com três entradas), a regra do gelo e da nevasca, e as peles dos bichos do tema. */
class GeleiraTest {
    private val dt = 1.0 / 30
    private val mapa = Mapa.carregar("geleira")

    /** Uma faixa de 40 x 3 células: a linha de cima é gelo (`~`), a do meio é neve (`.`), embaixo parede; o jogador nasce em x = 3 e olha para leste. */
    private fun pista(meio: String = ".".repeat(38)): Partida {
        val m = Mapa.ler(
            "id: pista\nnome: Pista\ntema: geleira\nnascer: 3 1\nmarco: 3 1\ncircuito: 3,1 30,1\nlegenda:\n.: piso=neve\n~: piso=gelo escorrega\nm: piso=neve-funda esconde\n#: parede=gelo-glacial\ngrade:\n" +
                "#".repeat(40) + "\n#" + meio + "#\n" + "#".repeat(40),
        )
        return Partida(m, 1000, Dificuldade.NORMAL, 1).also {
            it.jogador.vidaMax = 1_000_000
            it.jogador.vida = 1e6
            it.bichosDoTema = listOf(inerte) // os encontros do tema só poriam bichos inofensivos no caminho
        }
    }

    private val inerte = TipoDeBicho("rastejo", vida = 2, velocidade = 0.0, alcance = 0.0, aviso = 9.0, recuo = 9.0, dano = 0)

    private fun Partida.rodar(segundos: Double, entrada: Entrada = Entrada()) = repeat((segundos / dt).toInt()) { passo(dt, entrada) }

    // ---- o mapa

    @Test fun mapaTem128PorLadoESeteLugaresComNome() {
        assertEquals(128, mapa.largura)
        assertEquals(128, mapa.altura)
        assertEquals("geleira", mapa.tema)
        val nomes = mapa.lugares.map { it.nome }
        assertEquals(listOf("Aurora Peak", "North Beacon", "Polar Station", "Hearth Village", "Crystal Hollow", "Icebound Ship", "Mirror Lake").sorted(), nomes.sorted())
    }

    /** Os raios para fora de cada lugar de ar livre que não batem em parede entre 6 e 17 células: cada abertura contínua é uma entrada. */
    private fun vaos(l: Lugar): Int {
        val livre = (0 until 180).map { k ->
            val a = k * PI / 90
            (6..17).none { r -> mapa.celula((l.x + r * cos(a)).toInt(), (l.y + r * sin(a)).toInt()).let { c -> c.parede != null && !c.porta && !c.passa } }
        }
        return livre.indices.count { livre[it] && !livre[(it + 179) % 180] }
    }

    @Test fun osLugaresAbertosTemTresEntradasOuMais() {
        for (nome in listOf("Aurora Peak", "North Beacon", "Hearth Village")) {
            val n = vaos(mapa.lugares.first { it.nome == nome })
            assertTrue("$nome só tem $n entradas", n >= 3)
        }
    }

    /** As portas e brechas dos lugares fechados: cada uma passável e alcançável do ponto de nascer. */
    @Test fun osLugaresFechadosTemTresEntradasAlcancaveis() {
        val entradas = mapOf(
            "Polar Station" to listOf(90 to 26, 115 to 26, 102 to 37, 103 to 37),
            "Icebound Ship" to listOf(39 to 100, 26 to 93, 28 to 107, 11 to 100),
            "Crystal Hollow" to listOf(66 to 98, 46 to 112, 86 to 112),
        )
        val campo = mapa.distancias(mapa.nascer.x.toInt(), mapa.nascer.y.toInt())
        for ((nome, celulas) in entradas) {
            assertTrue("$nome precisa de 3 entradas", celulas.size >= 3)
            celulas.forEach { (x, y) -> assertTrue("$nome: ($x, $y) fechada ou inalcançável", mapa.celula(x, y).passavel && campo[y * mapa.largura + x] >= 0) }
        }
    }

    @Test fun oCircuitoPassaPorTodosOsLugares() {
        for (l in mapa.lugares) assertTrue("${l.nome} fora do circuito", mapa.trilha.any { l.contem(it.x, it.y) })
    }

    @Test fun oLagoEscorregaEOSegredoEstaNaCaverna() {
        val gelo = (0 until mapa.largura * mapa.altura).count { mapa.celula(it % mapa.largura, it / mapa.largura).escorrega }
        assertTrue("pouco gelo: $gelo", gelo > 1500)
        val neveFunda = (0 until mapa.largura * mapa.altura).count { mapa.celula(it % mapa.largura, it / mapa.largura).esconde }
        assertTrue("pouca neve funda: $neveFunda", neveFunda > 100)
        assertTrue(mapa.celula(75, 101).objeto == "altar-extra" && mapa.celula(74, 101).quebravel)
    }

    /** O piloto joga a meta de 70 nas três dificuldades (o `SimulacaoTest` já joga as de 10 e confere os bichos presos). */
    @Test fun oPilotoChegaAos70NasTresDificuldades() {
        for (d in Dificuldade.entries) {
            val m = Simulacao.rodar(mapa, 70, d, limite = 900.0)
            println("geleira $d 70: $m")
            assertTrue("geleira $d não chegou a 70: $m", m.ate != null)
            assertEquals("geleira $d: bicho preso: $m", 0, m.presos)
        }
    }

    // ---- a regra

    @Test fun oGeloGuardaOEmbaloEANevePara() {
        val neve = pista()
        neve.rodar(1.0, Entrada(andarY = 1.0))
        val x = neve.jogador.x
        neve.rodar(0.5)
        assertTrue("na neve para na hora", neve.jogador.x - x < 0.05)

        val gelo = pista("~".repeat(38))
        gelo.rodar(1.0, Entrada(andarY = 1.0))
        val xg = gelo.jogador.x
        gelo.rodar(0.5)
        assertTrue("no gelo ainda desliza ${gelo.jogador.x - xg}", gelo.jogador.x - xg > 0.7)
        val parou = gelo.jogador.x
        gelo.rodar(3.0)
        assertTrue("e acaba parando", gelo.jogador.x - parou < 2.0)
    }

    @Test fun oGeloArrancaDevagarEChegaNaVelocidadeDeCaminhar() {
        val neve = pista()
        val gelo = pista("~".repeat(38))
        neve.rodar(0.3, Entrada(andarY = 1.0))
        gelo.rodar(0.3, Entrada(andarY = 1.0))
        val andouNeve = neve.jogador.x - 3.5
        val andouGelo = gelo.jogador.x - 3.5
        assertTrue("gelo arranca devagar: $andouGelo contra $andouNeve", andouGelo < andouNeve * 0.6)
        neve.rodar(2.0, Entrada(andarY = 1.0))
        gelo.rodar(2.0, Entrada(andarY = 1.0))
        val a = gelo.jogador.x
        val b = neve.jogador.x
        gelo.rodar(0.5, Entrada(andarY = 1.0))
        neve.rodar(0.5, Entrada(andarY = 1.0))
        assertEquals("a velocidade de cruzeiro é a mesma", (neve.jogador.x - b), (gelo.jogador.x - a), 0.1)
    }

    @Test fun oEmbaloNaoAtravessaParede() {
        val gelo = pista("~".repeat(38))
        gelo.rodar(8.0, Entrada(andarY = 1.0))
        gelo.rodar(3.0)
        assertTrue("parou antes da parede: ${gelo.jogador.x}", gelo.jogador.x < 38.0)
    }

    @Test fun entrarNoGeloCorrendoLevaOEmbalo() {
        val p = pista(".".repeat(10) + "~".repeat(28))
        p.rodar(3.0, Entrada(andarY = 1.0))
        assertTrue("entrou no gelo", p.jogador.x > 11.0)
        val x = p.jogador.x
        p.rodar(0.4)
        assertTrue("deslizou ${p.jogador.x - x}", p.jogador.x - x > 0.5)
    }

    @Test fun nevascaFechaANeveEmCiclosDeQuinzeSegundos() {
        val v = RegraDaGeleira.Companion
        assertEquals(1.0, v.visibilidadeEm(0.0), 0.0)
        assertEquals(1.0, v.visibilidadeEm(RegraDaGeleira.PRIMEIRA - 0.1), 0.0)
        assertEquals(RegraDaGeleira.MINIMA, v.visibilidadeEm(RegraDaGeleira.PRIMEIRA + RegraDaGeleira.DURACAO / 2), 1e-9)
        assertEquals(1.0, v.visibilidadeEm(RegraDaGeleira.PRIMEIRA + RegraDaGeleira.DURACAO + 0.1), 0.0)
        assertEquals(v.visibilidadeEm(RegraDaGeleira.PRIMEIRA + 7.0), v.visibilidadeEm(RegraDaGeleira.PRIMEIRA + RegraDaGeleira.CICLO + 7.0), 1e-9)
        assertEquals(15.0, RegraDaGeleira.DURACAO, 0.0)
        // sobe e desce sem salto: a névoa não estala
        var antes = 1.0
        var t = 0.0
        while (t < 200) { val a = v.visibilidadeEm(t); assertTrue("salto em $t", Math.abs(a - antes) < 0.03); antes = a; t += 0.05 }
    }

    @Test fun aPartidaLevaANevascaAoRender() {
        val p = pista()
        p.rodar(RegraDaGeleira.PRIMEIRA - 1.0)
        assertEquals(1.0, p.visibilidade, 0.0)
        p.rodar(1.0 + RegraDaGeleira.DURACAO / 2)
        assertEquals(RegraDaGeleira.MINIMA, p.visibilidade, 0.02)
        p.rodar(RegraDaGeleira.DURACAO)
        assertEquals(1.0, p.visibilidade, 0.0)
    }

    @Test fun oEspreitaSomeNaNeveFunda() {
        val tipo = GELEIRA.bichos.first { it.id == "espreita-gelo" }
        val p = pista("m".repeat(38))
        val b = Bicho(tipo, 12.5, 1.5).also { p.bichos += it }
        p.rodar(0.2)
        assertTrue("some na neve funda", b.oculto)
        assertEquals(SpritesDeBichos.VAZIO, tipo.sprite(b))
        val limpa = pista()
        val c = Bicho(tipo, 12.5, 1.5).also { limpa.bichos += it }
        limpa.rodar(0.2)
        assertFalse("na neve rasa aparece", c.oculto)
    }

    // ---- os bichos

    @Test fun oTemaTemQuatroBichosDeGeloEOChefeComPeleProria() {
        assertEquals(setOf("rastejo-gelo", "casco-gelo", "espreita-gelo", "cuspidor-gelo"), GELEIRA.bichos.map { it.id }.toSet())
        assertEquals("chefe-gelo", GELEIRA.chefe.id)
        for (t in GELEIRA.bichos + GELEIRA.chefe) {
            val base = SpritesDeBichos.todas.getValue(t.id.substringBefore('-')).andar[0].normal.pixels
            assertNotEquals("${t.id} com a pele do base", base.toList(), t.quadros.andar[0].normal.pixels.toList())
        }
        // o tipo é o mesmo do base: só a pele muda
        assertEquals(CASCO.vida, GELEIRA.bichos.first { it.id == "casco-gelo" }.vida)
        assertEquals(CUSPIDOR.alcance, GELEIRA.bichos.first { it.id == "cuspidor-gelo" }.alcance, 0.0)
    }

    @Test fun oCuspidorDeGeloCospeAzul() {
        val p = pista()
        val c = Bicho(GELEIRA.bichos.first { it.id == "cuspidor-gelo" }, 14.5, 1.5).also { p.bichos += it }
        p.jogador.x = 8.5
        p.jogador.y = 1.5
        repeat(90) { p.passo(dt, Entrada()) }
        assertTrue("cuspiu", p.projeteis.any { it.sprite == "cuspe-gelo" } || c.fase != Fase.ANDAR)
    }

    @Test fun oChefeChamaRastejosDeGelo() {
        val p = pista()
        val chefe = Bicho(GELEIRA.chefe, 20.5, 1.5).also { p.bichos += it }
        p.jogador.x = 12.5
        p.jogador.y = 1.5
        repeat(30 * 30) { p.passo(dt, Entrada()) }
        assertTrue("o chefe chamou rastejos de gelo", p.bichos.any { it !== chefe && it.tipo.id == "rastejo-gelo" })
    }

    @Test fun oCeuTemAuroraEOPicoNoNoroeste() {
        val ceu = GELEIRA.ceu
        // acima do pico há verde de aurora; no horizonte, o pico é claro, não o céu
        val verde = (0 until Tema.CEU_L).count { x -> (0 until 70).any { y -> ceu[y * Tema.CEU_L + x].let { c -> ((c shr 8) and 255) > ((c shr 16) and 255) + 60 && ((c shr 8) and 255) > 120 } } }
        assertTrue("aurora em $verde colunas", verde > Tema.CEU_L / 2)
        val coluna = TexturasDeGeleira.PICO
        val topo = (0 until Tema.CEU_A).first { ceu[it * Tema.CEU_L + coluna] != ceu[0 * Tema.CEU_L + coluna] && it > 40 }
        assertTrue("o pico sobe até ${Tema.CEU_A - topo} pixels do horizonte", Tema.CEU_A - topo > 60)
        // e fica entre a posição do marco e o centro do mapa, no noroeste
        val angulo = atan2(mapa.marco.y - mapa.altura / 2.0, mapa.marco.x - mapa.largura / 2.0).let { if (it < 0) it + 2 * PI else it }
        assertEquals(angulo / (2 * PI) * Tema.CEU_L, coluna.toDouble(), 12.0)
        assertTrue(hypot(mapa.marco.x - 64, mapa.marco.y - 64) > 40)
    }
}
