package com.implacavel.alarme

import org.junit.Assert.assertEquals
import org.junit.Test

class EditorDaCorrenteTest {
    @Test
    fun `a descricao da etapa usa a unidade por extenso e o singular`() {
        assertEquals("20 minutes", descricao(Etapa(Atividade.CAMERA, 20), teste = false))
        assertEquals("1 phrase", descricao(Etapa(Atividade.REPEAT, 1), teste = false))
        assertEquals("1000 phrases", descricao(Etapa(Atividade.REPEAT, 1000), teste = false))
        assertEquals("70 kills", descricao(Etapa(Atividade.GAME, 70), teste = false))
    }

    @Test
    fun `no teste a descricao mostra o tempo curto de verdade`() {
        assertEquals("30 seconds", descricao(Etapa(Atividade.CAMERA, 20), teste = true))
        assertEquals("2 phrases", descricao(Etapa(Atividade.REPEAT, 10), teste = true))
    }

    @Test
    fun `arrastar passa de uma vizinha so depois da metade dela`() {
        val alturas = listOf(72, 72, 72)
        assertEquals(0, destinoDoArraste(alturas, 0, 30f))
        assertEquals(1, destinoDoArraste(alturas, 0, 40f))
        assertEquals(2, destinoDoArraste(alturas, 0, 120f))
        assertEquals(2, destinoDoArraste(alturas, 0, 900f))
        assertEquals(0, destinoDoArraste(alturas, 2, -150f))
    }
}
