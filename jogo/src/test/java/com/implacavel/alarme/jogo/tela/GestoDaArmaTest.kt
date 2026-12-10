package com.implacavel.alarme.jogo.tela

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GestoDaArmaTest {
    @Test fun toqueCurtoAlternaENaoAbreAFileira() {
        val g = GestoDaArma()
        g.apertou(0)
        g.passo(GestoDaArma.SEGURAR_MS - 50)
        assertFalse(g.aberta)
        assertTrue(g.soltou(GestoDaArma.SEGURAR_MS - 50))
        assertFalse(g.aberta)
    }

    @Test fun segurarAbreAFileiraESoltarNaoAlterna() {
        val g = GestoDaArma()
        g.apertou(0)
        g.passo(GestoDaArma.SEGURAR_MS)
        assertTrue(g.aberta)
        assertFalse("soltar depois de abrir não troca de arma", g.soltou(GestoDaArma.SEGURAR_MS + 100))
        assertTrue("a fileira fica aberta depois de soltar", g.aberta)
    }

    @Test fun soltarSemPassoDeQuadroTambemContaOTempoSegurado() {
        val g = GestoDaArma()
        g.apertou(0)
        assertFalse(g.soltou(GestoDaArma.SEGURAR_MS + 1)) // o laço não rodou entre o aperto longo e o soltar
        assertTrue(g.aberta)
    }

    @Test fun fechaSozinhaDepoisDoTempoEFechaNaMao() {
        val g = GestoDaArma()
        g.apertou(0)
        g.soltou(GestoDaArma.SEGURAR_MS + 1)
        g.passo(GestoDaArma.SEGURAR_MS + GestoDaArma.ABERTA_MS - 10)
        assertTrue(g.aberta)
        g.passo(GestoDaArma.SEGURAR_MS + GestoDaArma.ABERTA_MS + 10)
        assertFalse(g.aberta)
        g.apertou(10_000); g.soltou(10_500)
        assertTrue(g.aberta)
        g.fechar()
        assertFalse(g.aberta)
    }

    @Test fun cancelarNaoAlternaNemAbre() {
        val g = GestoDaArma()
        g.apertou(0)
        g.cancelar()
        g.passo(5_000)
        assertFalse(g.aberta)
        assertFalse(g.soltou(5_001))
    }
}
