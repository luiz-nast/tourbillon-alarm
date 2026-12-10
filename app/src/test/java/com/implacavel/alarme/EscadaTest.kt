package com.implacavel.alarme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A escada de bipes única (Escada.kt). */
class EscadaTest {

    /** Roda tiques nos instantes [ts] com o que a pessoa faz em cada um; devolve o estado final e os bipes (instante, degrau). */
    private fun roda(
        inicio: Escada,
        ts: List<Long>,
        faz: (Long) -> Pair<Boolean, Boolean> = { false to false },
    ): Pair<Escada, List<Pair<Long, Int>>> {
        var e = inicio
        val bipes = mutableListOf<Pair<Long, Int>>()
        for (t in ts) {
            val (fazendo, sacudindo) = faz(t)
            val p = e.passo(t, fazendo, sacudindo)
            p.bipe?.let { bipes += t to it }
            e = p.escada
        }
        return e to bipes
    }

    private fun regular(de: Long, ate: Long, passo: Long = 100) = (de..ate step passo).toList()

    @Test
    fun parado_sobeDoZeroAoSeteComOsTemposCertos() {
        val (e, bipes) = roda(Escada.desde(0), regular(100, 60_000))
        val esperado = (1..7).map { (PARADO_PARA_BIPE_MS + (it - 1) * ENTRE_BIPES_MS) to it } // 20, 23 ... 38 s
        assertEquals(esperado, bipes.take(7))
        assertEquals(7, e.degrau)
    }

    @Test
    fun noMaximoContinuaBipandoNoSete() {
        val (_, bipes) = roda(Escada.desde(0), regular(100, 50_000))
        assertEquals(listOf(38_000L to 7, 41_000L to 7, 44_000L to 7, 47_000L to 7, 50_000L to 7), bipes.drop(6))
    }

    @Test
    fun antesDosVinteSegundosNaoToca() {
        val (e, bipes) = roda(Escada.desde(0), regular(100, 19_900))
        assertEquals(emptyList<Pair<Long, Int>>(), bipes)
        assertEquals(0, e.degrau)
    }

    @Test
    fun fazerZeraADegrauEAContagem() {
        val (alto, _) = roda(Escada.desde(0), regular(100, 30_000)) // degrau 4
        assertEquals(4, alto.degrau)
        val p = alto.passo(30_100, fazendo = true, sacudindo = false)
        assertEquals(Escada.desde(30_100), p.escada)
        assertNull(p.bipe)
        val (_, bipes) = roda(p.escada, regular(30_200, 60_000))
        assertEquals(30_100 + PARADO_PARA_BIPE_MS to 1, bipes.first())
    }

    @Test
    fun fazerVale_maisQueSacudir() {
        val (alto, _) = roda(Escada.desde(0), regular(100, 30_000))
        assertEquals(Escada.desde(30_100), alto.passo(30_100, fazendo = true, sacudindo = true).escada)
    }

    @Test
    fun sacudindoDesceUmDegrauACada3sSemBipe() {
        val (alto, _) = roda(Escada.desde(0), regular(100, 38_000)) // degrau 7
        val degraus = mutableListOf<Int>()
        var e = alto
        for (t in regular(38_100, 62_000)) {
            val p = e.passo(t, fazendo = false, sacudindo = true)
            assertNull(p.bipe)
            e = p.escada
            degraus += e.degrau
        }
        // começou a sacudir em 38,1 s: 7 -> 6 aos 41,1 s ... -> 0 aos 59,1 s; fica em 0
        assertEquals(7, degraus.first())
        assertEquals(6, degraus[regular(38_100, 41_100).size - 1])
        assertEquals(0, e.degrau)
        assertEquals(0, degraus[regular(38_100, 59_100).size - 1])
        assertEquals(1, degraus[regular(38_100, 59_000).size - 1])
    }

    @Test
    fun paraDeSacudirNoDegrauMaiorQueZero_proximoBipeVemEm3s() {
        val (alto, _) = roda(Escada.desde(0), regular(100, 38_000)) // 7
        val (e, _) = roda(alto, regular(38_100, 45_000)) { false to true } // sacode: desce a 5 (41,1 e 44,1)
        assertEquals(5, e.degrau)
        val (_, bipes) = roda(e, regular(45_100, 60_000))
        assertEquals(45_000 + ENTRE_BIPES_MS to 6, bipes.first()) // do último tique sacudindo (45 s)
        assertEquals(48_000 + ENTRE_BIPES_MS to 7, bipes[1])
    }

    @Test
    fun paraDeSacudirNoZero_proximoBipeVemEm20s() {
        val (alto, _) = roda(Escada.desde(0), regular(100, 24_000)) // degrau 2
        val (e, _) = roda(alto, regular(24_100, 40_000)) { false to true }
        assertEquals(0, e.degrau)
        val (_, bipes) = roda(e, regular(40_100, 80_000))
        assertEquals(40_000 + PARADO_PARA_BIPE_MS to 1, bipes.first())
        assertEquals(40_000 + PARADO_PARA_BIPE_MS + ENTRE_BIPES_MS to 2, bipes[1])
    }

    @Test
    fun sacudirNoComecoCancelaAContagem() {
        // 19 s parado, sacode 1 s e para: sem sacudir de novo, 20 s a partir do fim do sacudir
        val (a, _) = roda(Escada.desde(0), regular(100, 19_000))
        val (b, _) = roda(a, regular(19_100, 20_000)) { false to true }
        val (_, bipes) = roda(b, regular(20_100, 45_000))
        assertEquals(20_000 + PARADO_PARA_BIPE_MS to 1, bipes.first())
    }

    @Test
    fun voltarAPararDepoisDeSacudirNaoDesceDeNovo() {
        val (alto, _) = roda(Escada.desde(0), regular(100, 30_000)) // 4
        val (e, _) = roda(alto, regular(30_100, 31_000)) { false to true } // sacudiu 0,9 s: degrau segue 4
        assertEquals(4, e.degrau)
    }

    @Test
    fun tiquesIrregularesDaoOMesmoQueRegulares() {
        // parado 0 a 60 s, sacode de 60 a 70 s (os dois tiques de ponta existem nos dois jeitos), parado até 120 s, faz em 120 s, parado até 150 s
        val faz = { t: Long -> (t == 120_000L) to (t in 60_000L..70_000L) }
        val ref = roda(Escada.desde(0), regular(0, 150_000, 1_000), faz)
        // tiques de 100 ms a 5 s, mas sempre nos instantes-chave (múltiplos de 10 s) onde o estado é comparado
        val irregulares = mutableListOf<Long>()
        var t = 0L
        val passos = listOf(100L, 5_000L, 700L, 2_500L, 1_300L, 4_999L, 250L, 3_000L)
        var i = 0
        while (t < 150_000) {
            val prox = minOf(t + passos[i++ % passos.size], (t / 10_000 + 1) * 10_000)
            irregulares += prox
            t = prox
        }
        val irr = roda(Escada.desde(0), irregulares, faz)
        // a escada a cada 10 s é a mesma
        for (marca in 10_000L..150_000L step 10_000L) {
            val r = roda(Escada.desde(0), regular(0, marca, 1_000), faz).first.degrau
            val x = roda(Escada.desde(0), irregulares.filter { it <= marca }, faz).first.degrau
            assertEquals("degrau em $marca", r, x)
        }
        assertEquals(ref.first.degrau, irr.first.degrau)
        // os bipes do irregular caem no primeiro tique depois do instante certo, e nunca antes
        val certos = ref.second.map { it.first }
        irr.second.forEach { (instante, _) -> assert(certos.any { it <= instante }) }
    }

    @Test
    fun tiqueMuitoAtrasadoPulaOsDegrausEToca1Bipe() {
        val p = Escada.desde(0).passo(31_000, fazendo = false, sacudindo = false) // 20, 23, 26, 29 s vencidos
        assertEquals(4, p.bipe)
        assertEquals(4, p.escada.degrau)
        assertEquals(29_000L, p.escada.marco)
    }

    @Test
    fun volumeDoDegrau_seteDegrausEmNPassos() {
        assertEquals(listOf(2, 4, 6, 9, 11, 13, 15), (1..7).map { volumeDoDegrau(it, 15) })
        assertEquals(listOf(1, 1, 1, 1, 1, 1, 1), (1..7).map { volumeDoDegrau(it, 1) })
        assertEquals(15, volumeDoDegrau(99, 15))
        assertEquals(2, volumeDoDegrau(0, 15)) // degrau 0 vale como 1: nunca mudo
    }

    @Test
    fun avisoDoDegrau_textoEmIngles() {
        assertNull(avisoDoDegrau(0, null))
        assertNull(avisoDoDegrau(0, 1)) // descendo até o degrau 0, o pop-up some
        assertEquals("Beep level 3 of 7", avisoDoDegrau(3, null)?.texto)
        assertEquals("Beep level 7 of 7", avisoDoDegrau(9, null)?.texto)
        assertEquals("Shake: level 2 of 7, down from 3", avisoDoDegrau(2, 3)?.texto)
    }

    @Test
    fun descida_guardaOrigemPor2sEDescidasSeguidasTrocamAOrigem() {
        val no5 = Escada(5, 0, 0, false)
        val no4 = Escada(4, 0, 0, true)
        val no3 = Escada(3, 0, 0, true)
        var d = descidaApos(no5, no4, null, 1_000)
        assertEquals(5 to 1_000L + AVISO_DA_DESCIDA_MS, d)
        assertEquals(5, deOndeDaDescida(d, 2_999))
        assertNull(deOndeDaDescida(d, 3_000))
        d = descidaApos(no4, no3, d, 2_500) // outra descida dentro dos 2 s: a origem é o degrau 4
        assertEquals(4 to 2_500L + AVISO_DA_DESCIDA_MS, d)
        assertEquals(d, descidaApos(no3, no3, d, 3_000)) // parado sacudindo: guarda
        assertEquals(d, descidaApos(no3, Escada(4, 0, 0, false), d, 3_100)) // subiu: não é descida
    }
}
