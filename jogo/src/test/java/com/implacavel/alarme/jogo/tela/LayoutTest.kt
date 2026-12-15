package com.implacavel.alarme.jogo.tela

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Geometria só de teste: o retângulo do círculo, o cruzamento de dois e todos os alvos de toque do HUD. */
private val Circulo.ret get() = Ret(x - r, y - r, x + r, y + r)
private fun Ret.cruza(o: Ret) = e < o.d && o.e < d && t < o.b && o.t < b
private fun Layout.alvos() = listOf(dificuldade, tiroD.ret, tiroE.ret, dirigir.ret, icone) + cartas + fileira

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
            assertTrue("o minimapa fica dentro da área segura e abaixo da faixa", l.minimapa.e >= l.seguraE && l.minimapa.t >= l.faixa.b)
        }
    }

    @Test fun osControlesDoPolegarNaoSeSobrepoem() {
        for (l in telas) {
            val tiro = Circulo(l.tiroD.x, l.tiroD.y, l.alcanceDoTiro).ret
            val tiroE = Circulo(l.tiroE.x, l.tiroE.y, l.alcanceDoTiro).ret
            val peças = mapOf("tiroD" to tiro, "tiroE" to tiroE, "icone" to l.icone, "dirigir" to l.dirigir.ret, "dificuldade" to l.dificuldade, "virar" to l.virar.ret)
            for ((a, ra) in peças) for ((b, rb) in peças) if (a < b) assertFalse("$a cruza $b", ra.cruza(rb))
            for ((i, f) in l.fileira.withIndex()) for ((nome, r) in peças) if (nome != "dirigir" && nome != "virar") assertFalse("fileira $i cruza $nome", f.cruza(r))
        }
    }

    /** O minimapa é só desenho: não cobre nenhum controle (nem o alcance do toque do tiro), a mira, o direcional em repouso, a dica de virar nem a fileira. */
    @Test fun minimapaNaoCobreControlesNemAMira() {
        for (l in telas) {
            val mira = Ret(l.w / 2 - 32 * l.dp, l.h / 2 - 32 * l.dp, l.w / 2 + 32 * l.dp, l.h / 2 + 32 * l.dp)
            val outros = mapOf("mira" to mira, "tiroD" to Circulo(l.tiroD.x, l.tiroD.y, l.alcanceDoTiro).ret, "tiroE" to Circulo(l.tiroE.x, l.tiroE.y, l.alcanceDoTiro).ret,
                "direcional" to l.direcional.ret, "icone" to l.icone, "dirigir" to l.dirigir.ret, "virar" to l.virar.ret, "dificuldade" to l.dificuldade) + l.fileira.withIndex().associate { "fileira ${it.index}" to it.value }
            for ((nome, r) in outros) assertFalse("o minimapa cruza $nome", l.minimapa.cruza(r))
            assertEquals("o minimapa fica 8 dp abaixo da pastilha das mortes", l.topo + 72 * l.dp, l.minimapa.t, 0.5f)
            assertTrue("o minimapa fica a menos de 8 dp do direcional", l.minimapa.b + 8 * l.dp <= l.direcional.y - l.direcional.r)
            assertTrue("o banner do lugar chega a menos de 16 dp do minimapa", l.w / 2 - l.larguraDoNome / 2 >= l.minimapa.d + 16 * l.dp - 0.01f)
        }
    }

    @Test fun fileiraVaiDoIconeParaAEsquerdaSemBuracos() {
        val l = telas[0]
        assertEquals(Layout.ARMAS_NA_FILEIRA, l.fileira.size)
        assertTrue(l.fileira[0].d < l.icone.e)
        for (k in 1 until l.fileira.size) if (k != Layout.NA_LINHA_DO_ICONE) assertTrue(l.fileira[k].d < l.fileira[k - 1].e)
    }

    @Test fun fileiraCheiaNaoCobreAMiraNemAFaixa() {
        for (l in telas) {
            val mira = Ret(l.w / 2 - 32 * l.dp, l.h / 2 - 32 * l.dp, l.w / 2 + 32 * l.dp, l.h / 2 + 32 * l.dp)
            for ((i, f) in l.fileira.withIndex()) {
                assertFalse("caixa $i cobre a mira", f.cruza(mira))
                assertTrue("caixa $i entra na faixa", f.t >= l.faixa.b)
            }
        }
    }

    @Test fun cartasDoAltarCabemNaTelaEFicamLadoALado() {
        for (l in telas) {
            assertTrue(l.cartas[0].d < l.cartas[1].e)
            assertTrue(l.cartas[0].t >= l.faixa.b)
        }
    }

    /** O design.md: as cartas do altar param acima do pé reservado do app (o popup, a pílula do teste e o 32 dp do pé: 128 dp; 72 dp com a pílula sozinha). */
    @Test fun cartasDoAltarParamAcimaDoPeReservadoDoApp() {
        for (pe in listOf(128f, 72f)) for (l in listOf(Layout(2340f, 1080f, 3f, pe = pe * 3f), Layout(2340f, 1080f, dp, seguraE = 110f, pe = pe * dp))) {
            assertTrue(l.cartas.all { it.b <= l.h - l.pe })
            if (pe == 128f) assertTrue(l.cartas.all { it.alt >= 111.9f * l.dp }) // nome, contexto, detalhe e preço sem se sobrepor
        }
    }

    @Test fun aDicaDeVirarFicaAbaixoDaFaixaEAcimaDoCantoDaArma() {
        for (l in telas) {
            assertTrue(l.virar.ret.t >= l.faixa.b)
            assertTrue(l.virar.y < l.tiroD.y - l.tiroD.r)
        }
    }

    @Test fun faixaNaoCobreOTiroDeCima() {
        for (l in telas) assertTrue(l.tiroE.y - l.alcanceDoTiro >= l.faixa.b - 0.01f)
    }

    @Test fun vidaDoGanchoDeTesteNaoEstouraOTextoDoHud() {
        assertTrue(cabeNoTexto(100) && cabeNoTexto(999) && cabeNoTexto(0))
        assertFalse("um bilhão não cabe: vira ∞", cabeNoTexto(1_000_000_000))
        assertFalse(cabeNoTexto(1000))
    }
}
