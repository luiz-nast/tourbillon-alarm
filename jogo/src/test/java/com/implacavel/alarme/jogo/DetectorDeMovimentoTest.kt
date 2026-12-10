package com.implacavel.alarme.jogo

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/** O detector com trajetos sintéticos (20 quadros por segundo). */
class DetectorDeMovimentoTest {
    private val dt = 0.05

    /** Roda [segundos] com a posição dada por [pos](t) e diz se alguma vez, depois dos 12 s, deu "fazendo". */
    private fun fez(segundos: Double, pos: (Double) -> Pair<Double, Double>): Boolean {
        val d = DetectorDeMovimento()
        var t = 0.0
        var fez = false
        while (t < segundos) {
            t += dt
            val (x, y) = pos(t)
            if (d.passo(dt, x, y) && t > 12) fez = true
        }
        return fez
    }

    @Test fun paradoNaoConta() = assertFalse(fez(30.0) { 5.0 to 5.0 })

    /** Virar só muda o ângulo, que o detector nem recebe: a posição fica onde está. */
    @Test fun girandoNoLugarNaoConta() = assertFalse(fez(30.0) { 5.0 to 5.0 })

    @Test fun tremendoNoLugarNaoConta() = assertFalse(fez(30.0) { t -> 5.0 + 0.2 * sin(t * 40) to 5.0 + 0.2 * cos(t * 37) })

    @Test fun vaivemDeUmPassinhoNaoConta() = assertFalse(fez(30.0) { t -> 5.0 + (if ((t * 2).toInt() % 2 == 0) 0.0 else 0.8) to 5.0 })

    @Test fun andandoRetoConta() = assertTrue(fez(30.0) { t -> 2.0 + 3.0 * t to 5.0 })

    @Test fun andandoEmCirculoConta() {
        val d = DetectorDeMovimento()
        var t = 0.0
        var fazendo = false
        while (t < 30) {
            t += dt
            fazendo = d.passo(dt, 5 + 2.5 * cos(t * 1.2), 5 + 2.5 * sin(t * 1.2))
        }
        assertTrue(fazendo)
    }

    @Test fun paraDeContarDepoisDaJanela() {
        val d = DetectorDeMovimento()
        var t = 0.0
        while (t < 3) { t += dt; d.passo(dt, 2.0 + 3.0 * t, 5.0) }
        assertTrue(d.fazendo)
        repeat((JANELA_S / dt).toInt() + 5) { d.passo(dt, 11.0, 5.0) }
        assertFalse(d.fazendo)
    }

    @Test fun reiniciarLimpaOSaltoDoRenascimento() {
        val d = DetectorDeMovimento()
        d.passo(dt, 1.0, 1.0)
        d.passo(dt, 20.0, 20.0)
        assertTrue(d.fazendo)
        d.reiniciar()
        assertFalse(d.passo(dt, 1.0, 1.0))
    }

    /** O mesmo trajeto lento (0,6 célula/s) conta a pé e não conta de veículo, onde a distância vale 1/3. */
    @Test fun veiculoContaUmTerco() {
        val aPe = DetectorDeMovimento()
        val deVeiculo = DetectorDeMovimento()
        var t = 0.0
        while (t < 30) { t += dt; aPe.passo(dt, 2.0 + 0.6 * t, 5.0); deVeiculo.passo(dt, 2.0 + 0.6 * t, 5.0, 1.0 / 3) }
        assertTrue(aPe.fazendo)
        assertFalse(deVeiculo.fazendo)
    }
}
