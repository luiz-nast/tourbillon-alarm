package com.implacavel.alarme

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** O modelo da corrente de atividades (Corrente.kt). */
class CorrenteTest {

    private fun alarme(missao: Boolean = true, remedio: Boolean = false, caminhada: Boolean = false) = JSONObject()
        .put("hora", 4).put("minuto", 0).put("rotulo", "Cedo").put("dias", JSONArray((1..7).toList()))
        .put("missao", missao).put("remedio", remedio).put("caminhada", caminhada)

    private val gravados = JSONObject().put("cameraFacilMin", 12).put("frases", 3).put("cameraDificilMin", 25)
        .put("conversaMin", 15).put("caminhadaMin", 22)

    @Test
    fun cameraComFrasesVira3Etapas() {
        assertEquals(
            listOf(Etapa(Atividade.CAMERA, 20), Etapa(Atividade.REPEAT, 5), Etapa(Atividade.CAMERA, 20)),
            migrar(alarme(), null).corrente,
        )
        assertEquals(
            listOf(Etapa(Atividade.CAMERA, 12), Etapa(Atividade.REPEAT, 3), Etapa(Atividade.CAMERA, 25)),
            migrar(alarme(), gravados).corrente,
        )
    }

    @Test
    fun semFrasesNaoTemRepeat() {
        val m = migrar(alarme(), JSONObject().put("frases", 0))
        assertEquals(listOf(Etapa(Atividade.CAMERA, 20), Etapa(Atividade.CAMERA, 20)), m.corrente)
    }

    @Test
    fun talkMaisWalkAs4TodoDiaComTemposGravados() {
        val m = migrar(alarme(caminhada = true), gravados)
        assertEquals(listOf(Etapa(Atividade.TALK, 15), Etapa(Atividade.WALK, 22)), m.corrente)
        assertNull(m.aviso)
        assertEquals(listOf(Etapa(Atividade.TALK, 10), Etapa(Atividade.WALK, 10)), migrar(alarme(caminhada = true), null).corrente)
    }

    @Test
    fun remedioViraAviso() {
        val esperado = AvisoDeRemedio(4, 0, (1..7).toSet(), "Cedo")
        for (a in listOf(alarme(missao = false, remedio = true), alarme(missao = false))) {
            val m = migrar(a, gravados)
            assertTrue(m.corrente.isEmpty())
            assertEquals(esperado, m.aviso)
        }
    }

    @Test
    fun jsonDeIdaEVolta() {
        val c = listOf(Etapa(Atividade.CAMERA, 20), Etapa(Atividade.GAME, 1000))
        assertEquals(c, correnteDeJson(JSONArray(c.paraJson().toString())))
        assertEquals("""{"a":"CAMERA","v":20}""", Etapa(Atividade.CAMERA, 20).paraJson().toString())
    }

    @Test
    fun jsonTortoIgnoraOuAjusta() {
        val a = JSONArray("""[{"a":"VOAR","v":3},{"a":"WALK","v":0},{"a":"REPEAT","v":99999},{"a":"TALK"},{"v":4}]""")
        assertEquals(
            listOf(Etapa(Atividade.WALK, 1), Etapa(Atividade.REPEAT, 9999), Etapa(Atividade.TALK, 8)),
            correnteDeJson(a),
        )
        assertTrue(correnteDeJson(null).isEmpty())
    }

    @Test
    fun metasNoTesteSaoCurtasEFixas() {
        val valor = 99
        assertEquals(30_000L, meta(Etapa(Atividade.CAMERA, valor), true))
        assertEquals(2L, meta(Etapa(Atividade.REPEAT, valor), true))
        assertEquals(CONVERSA_TESTE_MS, meta(Etapa(Atividade.TALK, valor), true))
        assertEquals(CAMINHADA_TESTE_MS, meta(Etapa(Atividade.WALK, valor), true))
        assertEquals(valor.toLong(), meta(Etapa(Atividade.GAME, valor), true)) // o Game do teste vale o que o dono pôs
    }

    @Test
    fun metasDeVerdadeSeguemOValor() {
        assertEquals(1_200_000L, meta(Etapa(Atividade.CAMERA, 20), false))
        assertEquals(1000L, meta(Etapa(Atividade.REPEAT, 1000), false))
        assertEquals(480_000L, meta(Etapa(Atividade.TALK, 8), false))
        assertEquals(480_000L, meta(Etapa(Atividade.WALK, 8), false))
        assertEquals(70L, meta(Etapa(Atividade.GAME, 70), false))
    }

    @Test
    fun duracaoEstimada() {
        assertEquals(60_000L + 15_000 * 2 + MS_POR_MORTE * 3, duracaoEstimadaMs(listOf(Etapa(Atividade.CAMERA, 1), Etapa(Atividade.REPEAT, 2), Etapa(Atividade.GAME, 3))))
        assertEquals(2 * 60_000L + PRAZO_SAIR_MS, duracaoEstimadaMs(listOf(Etapa(Atividade.WALK, 2))))
    }

    @Test
    fun doisAlarmesJuntos() {
        val outra = listOf(Etapa(Atividade.CAMERA, 10)) // 10 min
        assertTrue(deveTrocar(minutos(9), outra))
        assertFalse(deveTrocar(minutos(10), outra)) // empate fica a atual
        assertFalse(deveTrocar(minutos(11), outra))
    }

    @Test
    fun repeatsSeguidasPegamFrasesSeguidas() {
        val dia = java.time.LocalDate.of(2026, 10, 11)
        val c = listOf(Etapa(Atividade.REPEAT, 2), Etapa(Atividade.CAMERA, 1), Etapa(Atividade.REPEAT, 3))
        val todas = frasesDoDia(dia, 5)
        assertEquals(todas.take(2), frasesDaEtapa(c, 0, teste = false, dia = dia))
        assertEquals(todas.drop(2), frasesDaEtapa(c, 2, teste = false, dia = dia))
        assertEquals(2, frasesDaEtapa(c, 0, teste = true, dia = dia).size) // no teste, o valor da etapa não conta
    }
}
