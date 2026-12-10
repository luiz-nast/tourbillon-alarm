package com.implacavel.alarme.jogo.tela

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutTest {
    private val dp = 2.8125f // o S24: 2340 x 1080 px
    private val telas = listOf(
        Layout(2340f, 1080f, dp), // sem recorte
        Layout(2340f, 1080f, dp, seguraE = 110f), // a câmera na esquerda (paisagem)
        Layout(2340f, 1080f, dp, seguraD = 110f), // a câmera na direita
        Layout(1920f, 864f, 2.25f, seguraE = 90f),
        Layout(2340f, 1080f, dp, seguraE = 150f, seguraD = 150f), // um recorte grande dos dois lados: nada pode ir para baixo dele
    )

    @Test fun todoAlvoTemPeloMenos48dp() {
        for (l in telas) for ((i, r) in l.alvos().withIndex()) {
            assertTrue("alvo $i: ${r.larg / l.dp} x ${r.alt / l.dp} dp", r.larg >= 48 * l.dp - 0.01f && r.alt >= 48 * l.dp - 0.01f)
        }
    }

    @Test fun nadaEntraNaAreaSeguraDoRecorte() {
        for (l in telas) {
            for ((i, r) in l.alvos().withIndex()) {
                assertTrue("alvo $i à esquerda do recorte", r.e >= l.seguraE)
                assertTrue("alvo $i à direita do recorte", r.d <= l.w - l.seguraD)
                assertTrue("alvo $i fora da tela", r.t >= 0 && r.b <= l.h)
            }
            assertTrue(l.margemE >= l.seguraE + 24 * l.dp - 0.01f && l.margemD >= l.seguraD + 24 * l.dp - 0.01f)
            assertTrue("a bússola cabe entre as mortes e a vida", l.bussola.e >= l.margemE + 150 * l.dp && l.bussola.d <= l.vida.e)
        }
    }

    @Test fun osControlesDoPolegarNaoSeSobrepoem() {
        for (l in telas) {
            val tiro = Circulo(l.tiroD.x, l.tiroD.y, l.alcanceDoTiro).ret
            val tiroE = Circulo(l.tiroE.x, l.tiroE.y, l.alcanceDoTiro).ret
            val peças = mapOf("tiroD" to tiro, "tiroE" to tiroE, "icone" to l.icone, "dirigir" to l.dirigir.ret, "dificuldade" to l.dificuldade, "virar" to l.virar.ret)
            for ((a, ra) in peças) for ((b, rb) in peças) if (a < b) assertFalse("$a cruza $b", ra.cruza(rb))
            for ((i, f) in l.fileira(8).withIndex()) for ((nome, r) in peças) if (nome != "dirigir") assertFalse("fileira $i cruza $nome", f.cruza(r))
        }
    }

    @Test fun fileiraTemUmaCaixaPorArmaDaMaisAntigaParaAMaisPerto() {
        val l = telas[0]
        val f = l.fileira(3)
        assertEquals(3, f.size)
        assertTrue(f[0].d < f[1].e && f[1].d < f[2].e && f[2].d < l.icone.e)
    }

    @Test fun faixaNaoCobreOTiroDeCima() {
        for (l in telas) assertTrue(l.tiroE.y - l.alcanceDoTiro >= l.faixa.b - 0.01f)
    }
}
