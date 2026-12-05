package com.implacavel.alarme

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** O que o guarda do desligar reconhece (RegrasGuarda.kt). */
class GuardaTest {
    @Test
    fun menuDoSistemaPelaClasseOuPeloRotulo() {
        assertTrue(ehMenuDeDesligar("android", "GlobalActionsDialog", emptyList()))
        assertTrue(ehMenuDeDesligar("com.android.systemui", null, listOf("Power off", "Cancelar")))
        assertTrue(ehMenuDeDesligar("android", "Dialog", listOf("Reiniciar")))
    }

    @Test
    fun appComumNuncaEMenu() {
        assertFalse(ehMenuDeDesligar("com.android.settings", "ShutdownActivity", listOf("Desligar")))
        assertFalse(ehMenuDeDesligar(null, "PowerMenu", listOf("Power off")))
        assertFalse(ehMenuDeDesligar("android", "FrameLayout", listOf("Wi-Fi")))
    }

    @Test
    fun bancosDoDivo() {
        assertTrue(ehDeBanco("com.nu.production"))
        assertFalse(ehDeBanco("com.implacavel.alarme"))
        assertFalse(ehDeBanco(null))
    }
}
