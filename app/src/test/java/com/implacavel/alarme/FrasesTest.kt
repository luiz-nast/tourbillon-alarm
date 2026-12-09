package com.implacavel.alarme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Base de frases do Repeat e o sorteio do dia (Frases.kt). */
class FrasesTest {
    private val dia = LocalDate.of(2026, 12, 9)

    @Test
    fun baseTem38FrasesDiferentes() {
        assertEquals(38, FRASES_MOTIVACIONAIS.size)
        assertEquals(38, FRASES_MOTIVACIONAIS.toSet().size)
    }

    @Test
    fun menorQueABaseNaoRepete() {
        assertEquals(7, frasesDoDia(dia, 7).toSet().size)
    }

    @Test
    fun igualABaseUsaTodasUmaVez() {
        assertEquals(FRASES_MOTIVACIONAIS.toSet(), frasesDoDia(dia, 38).toSet())
        assertEquals(38, frasesDoDia(dia, 38).size)
    }

    @Test
    fun maiorQueABaseRepeteSemEmendaIgual() {
        val lista = frasesDoDia(dia, 1000)
        assertEquals(1000, lista.size)
        assertEquals(FRASES_MOTIVACIONAIS.toSet(), lista.toSet())
        assertTrue(lista.zipWithNext().none { (a, b) -> a == b })
        assertEquals(lista.take(10), frasesDoDia(dia, 10)) // o mesmo sorteio, só mais frases
    }

    @Test
    fun mesmaListaNoMesmoDiaEOutraNoSeguinte() {
        assertEquals(frasesDoDia(dia, 1000), frasesDoDia(dia, 1000))
        assertNotEquals(frasesDoDia(dia, 1000), frasesDoDia(dia.plusDays(1), 1000))
    }

    @Test
    fun zeroOuNegativoDaListaVazia() {
        assertTrue(frasesDoDia(dia, 0).isEmpty())
        assertTrue(frasesDoDia(dia, -3).isEmpty())
    }
}
