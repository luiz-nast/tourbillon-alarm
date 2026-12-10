package com.implacavel.alarme.jogo

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** As regras do núcleo e os mapas de `mapas/`. */
class NucleoTest {
    private val dt = 1.0 / 30

    @Test fun nucleoNaoImportaAndroid() {
        val fontes = File("src/main/java/com/implacavel/alarme/jogo").listFiles { f -> f.extension == "kt" }!!
        assertTrue(fontes.size > 10)
        fontes.forEach { assertFalse("${it.name} usa android.", it.readText().contains("android.")) }
    }

    @Test fun todoMapaCarregaECabe() {
        Mapa.ids.forEach { id ->
            val m = Mapa.carregar(id)
            assertEquals(id, m.id)
            val campo = m.distancias(m.nascer.x.toInt(), m.nascer.y.toInt())
            val alcanca = { p: Ponto -> campo[p.y.toInt() * m.largura + p.x.toInt()] >= 0 }
            assertTrue("$id: o ponto de nascer está preso", m.celula(m.nascer.x.toInt(), m.nascer.y.toInt()).passavel)
            assertTrue("$id: marco inalcançável", alcanca(m.marco))
            m.trilha.forEach { assertTrue("$id: a trilha passa por parede em $it", m.celula(it.x.toInt(), it.y.toInt()).passavel && alcanca(it)) }
            for (cy in 0 until m.altura) for (cx in 0 until m.largura) {
                if (m.celula(cx, cy).objeto != null) assertTrue("$id: objeto em ($cx, $cy) inalcançável", campo[cy * m.largura + cx] >= 0)
            }
        }
    }

    @Test fun mapaMalFeitoDizOQueFalta() {
        val erro = runCatching { Mapa.ler("id: x\nlegenda:\n.: piso=areia\ngrade:\n.") }.exceptionOrNull()
        assertTrue(erro is IllegalArgumentException && "areia" in erro.message!!)
    }

    @Test fun mortesSoSobemEMorrerVoltaNoAltarEmQuatroSegundos() {
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
        p.bichos += Bicho(RASTEJO, p.jogador.x + 3, p.jogador.y)
        p.jogador.vida = 0.0
        val morreu = p.passo(dt, Entrada())
        assertTrue(morreu.morto && p.mortesDoJogador == 1)
        repeat((3.9 / dt).toInt()) { assertTrue(p.passo(dt, Entrada()).morto) }
        repeat(10) { p.passo(dt, Entrada()) }
        assertFalse(p.passo(dt, Entrada()).morto)
        assertEquals(p.jogador.vidaMax.toDouble(), p.jogador.vida, 1e-9)
        assertTrue(p.bichos.isEmpty())
    }

    @Test fun tiroMataOBichoNaMiraEContaUma() {
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
        p.jogador.angulo = 0.0
        val alvo = Bicho(RASTEJO, p.jogador.x + 4, p.jogador.y).also { p.bichos += it }
        val eventos = (1..30).flatMap { p.passo(dt, Entrada(atirar = true)).eventos }
        assertEquals(1, p.mortes)
        assertFalse(alvo in p.bichos)
        assertTrue(eventos.any { it.tipo == TipoDeEvento.ACERTO } && eventos.any { it == Evento(TipoDeEvento.BICHO_MORREU, "rastejo") })
        assertEquals(1, p.abatidos["pistola"])
    }

    @Test fun bichoAvisaAntesDoGolpe() {
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
        p.bichos += Bicho(RASTEJO, p.jogador.x + 0.8, p.jogador.y)
        val primeiro = p.passo(dt, Entrada())
        assertTrue(primeiro.eventos.contains(Evento(TipoDeEvento.AVISO_DE_BICHO, "rastejo")))
        assertEquals(100, primeiro.vida)
        repeat(((RASTEJO.aviso + 0.2) / dt).toInt()) { p.passo(dt, Entrada()) }
        assertTrue(p.jogador.vida < 100)
    }

    @Test fun barrilExplodeEmCadeiaEMataOBichoPerto() {
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
        val barril = p.objetos.first()
        p.jogador.x = barril.x - 6
        p.jogador.y = barril.y
        p.jogador.angulo = 0.0
        p.bichos += Bicho(RASTEJO, barril.x + 1, barril.y)
        val eventos = (1..30).flatMap { p.passo(dt, Entrada(atirar = true)).eventos }
        assertTrue(eventos.any { it.tipo == TipoDeEvento.EXPLOSAO })
        assertEquals(1, p.mortes)
        assertEquals(1, p.abatidos["pistola"])
    }

    @Test fun projetilLentoComAreaExplodeNoImpacto() {
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
        val morteiro = Arma("pistola", "Teste", dano = 5, intervalo = 1.0, velocidadeProjetil = 8.0, area = 2.0)
        p.jogador.arma = morteiro
        p.jogador.angulo = 0.0
        repeat(3) { p.bichos += Bicho(RASTEJO, p.jogador.x + 6, p.jogador.y + it * 0.5 - 0.5) }
        p.passo(dt, Entrada(atirar = true))
        assertEquals(1, p.projeteis.size)
        repeat(60) { p.passo(dt, Entrada()) }
        assertEquals(3, p.mortes)
        assertTrue(p.projeteis.isEmpty())
    }

    @Test fun portaAbreQuandoAlguemChegaPerto() {
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
        val porta = p.mapa.portas.single()
        assertTrue(p.bloqueia(porta % p.mapa.largura, porta / p.mapa.largura))
        p.jogador.x = porta % p.mapa.largura + 0.5
        p.jogador.y = porta / p.mapa.largura + 2.0
        val eventos = (1..30).flatMap { p.passo(dt, Entrada()).eventos }
        assertTrue(eventos.any { it.tipo == TipoDeEvento.PORTA })
        assertFalse(p.bloqueia(porta % p.mapa.largura, porta / p.mapa.largura))
    }

    @Test fun buggyAndaSozinhoEAcabaEmQuarentaSegundos() {
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
        val buggy = p.veiculos.single()
        p.jogador.x = buggy.x
        p.jogador.y = buggy.y
        assertTrue(p.passo(dt, Entrada()).podeDirigir)
        assertTrue(p.passo(dt, Entrada(dirigir = true)).emVeiculo)
        val x = p.jogador.x
        p.passo(dt, Entrada())
        assertTrue(p.jogador.x > x)
        repeat((BUGGY.duracao / dt).toInt() + 5) { p.passo(dt, Entrada()) }
        assertFalse(p.passo(dt, Entrada()).emVeiculo)
    }

    @Test fun lavaQueimaPorSegundo() {
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
        p.jogador.x = 9.5
        p.jogador.y = 8.5
        repeat(30) { p.passo(dt, Entrada()) }
        assertEquals(88.0, p.jogador.vida, 0.5)
    }

    @Test fun dificuldadeTrocaSemMexerNaMeta() {
        val p = Partida(Mapa.carregar("exemplo"), 70, Dificuldade.NORMAL, 1)
        p.dificuldade = Dificuldade.HARD
        p.passo(dt, Entrada())
        assertEquals(70, p.meta)
    }

    @Test fun altarEscolhaEMelhoriaFuncionamJuntos() {
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
        val piloto = Piloto()
        var escolheu = false
        repeat(30 * 120) {
            val e = p.passo(dt, piloto.entrada(p))
            if (e.escolha != null) escolheu = true
        }
        assertTrue("o piloto devia ter pegado um altar e escolhido", escolheu && p.jogador.melhorias.isNotEmpty())
        assertNotNull(p.jogador.melhorias.first())
    }
}
