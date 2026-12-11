package com.implacavel.alarme

import android.database.Cursor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** A ponte com o Chiron (README, "Chiron bridge"), com dados de mentira: as linhas do `/alarmes` e a leitura do `/semana`. Os providers em si só no celular. */
class PonteTest {
    private val fuso = ZoneId.of("America/Sao_Paulo")
    private val agora = ZonedDateTime.of(2026, 11, 11, 19, 40, 0, 0, fuso) // quarta
    private fun ms(h: Int, m: Int, dias: Long = 0) = agora.plusDays(dias).withHour(h).withMinute(m).withSecond(0).toInstant().toEpochMilli()

    private fun linha(a: Alarme) = linhaDoAlarme(a, agora).toList()

    @Test fun asColunasSaoAsDoContrato() = assertEquals(listOf("id", "hora", "dias", "rotulo", "ativo", "corrente", "proximo"), COLUNAS_ALARMES.toList())

    @Test fun todoDiaComCorrente() {
        val a = Alarme(1, 4, 0, "Wake", (1..7).toSet(), corrente = listOf(Etapa(Atividade.TALK, 8), Etapa(Atividade.WALK, 8)))
        assertEquals(listOf(1, "04:00", "1,2,3,4,5,6,7", "Wake", 1, "Talk 8 min, Walk 8 min", ms(4, 0, 1)), linha(a))
    }

    @Test fun deUmaVezTemDiasVazio() {
        val l = linha(Alarme(2, 21, 0, dias = emptySet(), corrente = listOf(Etapa(Atividade.REPEAT, 10))))
        assertEquals("", l[2])
        assertEquals("Repeat 10 phrases", l[5])
        assertEquals(ms(21, 0), l[6]) // hoje, 21:00
    }

    @Test fun desligadoTemProximoNulo() {
        val l = linha(Alarme(3, 6, 30, "Off", setOf(1, 3), ativo = false))
        assertEquals(0, l[4])
        assertNull(l[6])
    }

    @Test fun correnteVaziaDizNoActivities() = assertEquals("No activities", linha(Alarme(4, 7, 0))[5])

    @Test fun diasSaemEmOrdem() = assertEquals("1,3,7", linha(Alarme(5, 7, 0, dias = setOf(7, 1, 3)))[2])

    @Test fun oAzulDoChironPassaAAComBrancoPorCimaEComOFundoPorBaixo() {
        fun contraste(a: Color, b: Color) = (maxOf(a.luminance(), b.luminance()) + 0.05f) / (minOf(a.luminance(), b.luminance()) + 0.05f)
        assertTrue(contraste(Color.White, Cores.chiron) >= 4.5f)
        assertTrue(contraste(Cores.fundo, Cores.chiron) >= 4.5f)
    }

    // o leitor do /semana
    private val colunas = listOf("id", "dia", "hora", "titulo", "feito")

    private fun cursorDe(linhas: List<List<Any>>): Cursor {
        var i = -1
        return Proxy.newProxyInstance(javaClass.classLoader, arrayOf(Cursor::class.java)) { _, m, args ->
            when (m.name) {
                "moveToNext" -> ++i < linhas.size
                "getColumnIndexOrThrow" -> colunas.indexOf(args[0])
                "getString" -> linhas[i][args[0] as Int].toString()
                "getInt" -> linhas[i][args[0] as Int] as Int
                else -> null
            }
        } as Cursor
    }

    @Test fun leLinhasDoSemanaERaiaLinhaRuimSemPerderOResto() {
        val c = cursorDe(listOf(
            listOf("a", "2026-11-11", "08:00", "Tomar água", 0),
            listOf("b", "ontem", "08:00", "Dia ruim", 0),
            listOf("c", "2026-11-11", "25h", "Hora ruim", 0),
            listOf("d", "2026-11-11", "10:30", "Dentista", 1),
        ))
        val erros = mutableListOf<Throwable>()
        val lidos = LembretesDoChiron.lerDe({ c }) { erros += it }
        assertEquals(listOf(LembreteDoChiron("a", LocalDate.of(2026, 11, 11), "08:00", "Tomar água", false), LembreteDoChiron("d", LocalDate.of(2026, 11, 11), "10:30", "Dentista", true)), lidos)
        assertEquals(2, erros.size)
    }

    @Test fun idRepetidoNoMesmoDiaFicaUmSo() {
        val c = cursorDe(listOf(
            listOf("a", "2026-11-11", "08:00", "Tomar água", 0),
            listOf("a", "2026-11-11", "09:00", "Outro app, mesmo id", 0),
            listOf("a", "2026-11-12", "08:00", "Tomar água", 0),
        ))
        assertEquals(listOf("2026-11-11", "2026-11-12"), LembretesDoChiron.lerDe({ c }).map { it.dia.toString() })
    }

    @Test fun semOChironNadaApareceENadaQuebra() {
        assertEquals(emptyList<LembreteDoChiron>(), LembretesDoChiron.lerDe({ null })) // provider ausente: query devolve null
        assertEquals(emptyList<LembreteDoChiron>(), LembretesDoChiron.lerDe({ throw SecurityException("sem a permissão") }))
        assertEquals(emptyList<LembreteDoChiron>(), LembretesDoChiron.lerDe({ throw IllegalArgumentException("Unknown URI") }))
    }
}
