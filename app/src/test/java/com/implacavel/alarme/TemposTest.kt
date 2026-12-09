package com.implacavel.alarme

import org.junit.Assert.assertEquals
import org.junit.Test

/** O volume da música dos despertadores que o dono ajusta (Tempos.kt) e a fala de sair (Saudacao.kt). */
class TemposTest {

    @Test
    fun deComecoSaoOsDeSempre() {
        assertEquals(Subida(0.10f, 0.40f, 30_000), TEMPOS_PADRAO.subida)
        assertEquals(TEMPOS_PADRAO, TEMPOS_PADRAO.ajustado())
    }

    @Test
    fun gravacaoTortaEntraNasFaixas() {
        val certo = Tempos(volumeInicio = 0.9f, volumeFim = 0.3f).ajustado()
        assertEquals(0.9f, certo.volumeInicio)
        assertEquals(0.9f, certo.volumeFim) // o fim nunca abaixo do início
        assertEquals(VOLUME_DA_MUSICA.start, Tempos(volumeInicio = 0f).ajustado().volumeInicio)
    }

    @Test
    fun jsonIdaEVoltaEOQueFaltaVemDoPadrao() {
        val t = Tempos(volumeInicio = 0.15f, volumeFim = 0.65f)
        assertEquals(t, Tempos.deJson(t.paraJson()))
        assertEquals(TEMPOS_PADRAO, Tempos.deJson(org.json.JSONObject("{}")))
        assertEquals(TEMPOS_PADRAO.copy(volumeFim = 0.5f), Tempos.deJson(org.json.JSONObject("""{"volumeFim":0.5}""")))
    }

    @Test
    fun deJsonLeAsPrefsComoElasVem() {
        // SharedPreferences.getAll() devolve Float e Int, e mais as chaves que não são dos Tempos (as antigas também)
        val prefs = mapOf("volumeInicio" to 0.15f, "volumeFim" to 0.65f, "caminhadaMin" to 30, "frases" to 99, "sobreMim" to "oi")
        assertEquals(Tempos(volumeInicio = 0.15f, volumeFim = 0.65f), Tempos.deJson(org.json.JSONObject(prefs)))
    }

    @Test
    fun aFalaDeSairDizOPrazo() {
        assertEquals("Time to move, sir. Get dressed and go outside: you have 4 minutes to start walking.", falaDeSair(minutos(4)))
        assertEquals("Time to move, sir. Get dressed and go outside: you have one minute to start walking.", falaDeSair(minutos(1)))
        assertEquals("Time to move, sir. Get dressed and go outside: you have half a minute to start walking.", falaDeSair(PRAZO_SAIR_TESTE_MS))
        assertEquals("Time to move, sir. Get dressed and go outside.", falaDeSair(0))
    }
}
