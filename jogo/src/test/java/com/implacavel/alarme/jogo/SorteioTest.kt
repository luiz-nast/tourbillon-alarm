package com.implacavel.alarme.jogo

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** O sorteio do mapa de cada partida. */
class SorteioTest {
    private val cinco = listOf("floresta", "fornalha", "cidade", "geleira", "deserto")

    @Test fun nuncaRepeteOMapaDaPartidaAnterior() {
        val azar = Random(7)
        var ultimo: String? = null
        repeat(2000) {
            val vez = Mapa.sortear(ultimo, azar, cinco)
            assertTrue("repetiu $vez", vez != ultimo)
            ultimo = vez
        }
    }

    @Test fun osCincoMapasSaemEComPesoParecido() {
        val azar = Random(11)
        var ultimo: String? = null
        val vezes = cinco.associateWith { 0 }.toMutableMap()
        repeat(5000) { Mapa.sortear(ultimo, azar, cinco).also { ultimo = it; vezes.merge(it, 1, Int::plus) } }
        vezes.forEach { (id, n) -> assertTrue("$id saiu $n vezes de 5000", n in 800..1200) }
    }

    @Test fun naPrimeiraPartidaQualquerUmSai() {
        val saiu = (1..200).map { Mapa.sortear(null, Random(it), cinco) }.toSet()
        assertEquals(cinco.toSet(), saiu)
    }

    @Test fun comUmMapaSoRepeteEmVezDeFalhar() {
        assertEquals("um", Mapa.sortear("um", Random(1), listOf("um")))
    }

    @Test fun oSorteioPadraoNaoDaOsMapasDeTeste() {
        val reais = Mapa.ids.filter { it != "exemplo" && it != "vitrine" }
        // enquanto o índice só tem o mapa de teste, o sorteio cai nele para o jogo nunca ficar sem mapa
        assertEquals(reais.ifEmpty { Mapa.ids }, Mapa.sorteaveis)
        repeat(100) { assertTrue(Mapa.sortear(null, Random(it)) in Mapa.sorteaveis) }
    }
}
