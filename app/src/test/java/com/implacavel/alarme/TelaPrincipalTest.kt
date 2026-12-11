package com.implacavel.alarme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** A semana da tela principal e o que toca em cada dia, com dados de mentira. */
class TelaPrincipalTest {
    private val quarta = LocalDate.of(2026, 12, 9)
    private val agora = ZonedDateTime.of(2026, 12, 9, 9, 41, 0, 0, ZoneId.of("America/Sao_Paulo"))

    @Test fun aSemanaVaiDeSegundaADomingo() {
        val semana = semanaDe(quarta)
        assertEquals(LocalDate.of(2026, 12, 7), semana.first())
        assertEquals(LocalDate.of(2026, 12, 13), semana.last())
        assertEquals(DayOfWeek.MONDAY, semana.first().dayOfWeek)
    }

    @Test fun domingoPertenceASemanaQueTerminaNele() = assertEquals(LocalDate.of(2026, 12, 7), semanaDe(LocalDate.of(2026, 12, 13)).first())

    @Test fun alarmeQueRepeteTocaNosDiasDele() {
        val a = Alarme(1, 4, 0, dias = setOf(1, 3))
        assertTrue(a.tocaEm(quarta, agora))
        assertFalse(a.tocaEm(quarta.plusDays(1), agora))
    }

    @Test fun alarmeDeUmaVezTocaSoNoProximoDisparo() {
        val depois = Alarme(2, 21, 0) // hoje às 21:00
        val antes = Alarme(3, 7, 0) // já passou: amanhã
        assertTrue(depois.tocaEm(quarta, agora))
        assertFalse(antes.tocaEm(quarta, agora))
        assertTrue(antes.tocaEm(quarta.plusDays(1), agora))
    }

    @Test fun alarmeDeUmaVezQueCaiNaSemanaSeguinteApareceNoDomingo() {
        val domingo = LocalDate.of(2026, 12, 13)
        val noite = ZonedDateTime.of(2026, 12, 13, 22, 0, 0, 0, ZoneId.of("America/Sao_Paulo"))
        val a = Alarme(4, 4, 0) // amanhã de madrugada: segunda, fora da semana
        assertTrue(a.tocaEm(domingo, noite))
        assertFalse(a.tocaEm(domingo.plusDays(1), noite))
    }

    @Test fun idRepetidoNoMesmoDiaVaiUmSo() {
        val l = { id: String, dia: LocalDate -> LembreteDoChiron(id, dia, "09:00", "Dentist", false) }
        val dia = l("7", quarta).dia
        assertEquals(1, listOf(l("7", quarta), l("7", quarta), l("7", quarta.plusDays(1))).doDia(dia).size)
    }
}
