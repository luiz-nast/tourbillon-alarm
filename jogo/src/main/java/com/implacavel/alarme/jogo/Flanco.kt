package com.implacavel.alarme.jogo

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin

/**
 * A IA de flanco: um encontro cerca o jogador em vez de vir em fila. Cada bicho escolhe um lado de chegada (frente, esquerda,
 * direita, atrás, só no HARD; no NORMAL os lados ficam dentro da tela, em relação para onde o jogador olhava) pelo que está menos usado e mais perto de onde ele já está, e, dentro
 * da [ZONA], dá a volta em arco a partir de [ORBITA] células, pelo caminho da grade, até ficar no ângulo dele; aí fecha em
 * linha. Ninguém trapaceia: o caminho é o da grade (parede barra) e quem ataca de longe só atira com linha de visão.
 */
object Flanco {
    /** Os lados de chegada, em radianos a partir da frente do jogador: frente, esquerda, direita, atrás. */
    val LADOS = doubleArrayOf(0.0, PI / 2, -PI / 2, PI)
    /** No NORMAL os lados são só o bastante para ficar dentro da tela (±0,64 rad): o bando que vem de ±90° chega por fora dela. */
    private val LADOS_NO_NORMAL = doubleArrayOf(0.0, 0.45, -0.45, PI)
    const val DIRETO = 4
    /** O lado de trás (índice em [LADOS]): só o HARD cerca por trás; no EASY e no NORMAL o bando vem da frente e dos lados. */
    private const val ATRAS = 3
    /** Segundos que cada bicho pode gastar contornando antes de desistir e vir em linha. */
    const val FOLEGO = 10.0

    private const val ZONA = 12.0
    private const val BOTE = 3.5
    private const val ORBITA = 4.5
    private const val TOLERANCIA = 0.45
    private const val ARCO = 0.7
    /** Segundos entre dois cálculos do ponto de passagem. */
    const val REAVALIAR = 0.3

    /** A fração dos bichos que flanqueia: no EASY metade vem em linha, no HARD todos contornam. */
    private fun fracao(d: Dificuldade) = when (d) { Dificuldade.EASY -> 0.5; Dificuldade.NORMAL -> 0.8; Dificuldade.HARD -> 1.0 }

    /** Anda [dt] segundos na velocidade do tipo: contorna até o ângulo do lado dele e, no ângulo (ou perto, ou sem fôlego), vai no jogador. */
    fun avancar(b: Bicho, p: Partida, dt: Double) {
        b.reavaliar -= dt
        if (b.reavaliar <= 0) {
            b.reavaliar = REAVALIAR
            b.passagem = contorno(b, p)
        }
        val passo = b.tipo.velocidade * p.dificuldade.velocidade * dt
        val passagem = b.passagem
        if (passagem != null) b.folegoDeFlanco -= dt
        // Com o corpo livre até o ponto, anda reto; sem isso, segue o campo do jogador (um BFS só, em cache) em vez de um por ponto.
        if (passagem != null && p.caminhoLivre(b.x, b.y, passagem.x, passagem.y)) p.mover(b, passagem.x, passagem.y, passo) else p.aproximar(b, passo)
    }

    /** Um número de 0 a 1 que só depende da posição: o sorteio sem estado, para a simulação repetir igual. */
    fun sorte(x: Double, y: Double) = ((x * 7919 + y * 104729).toInt() and 0xFF) / 256.0

    /** O próximo ponto de passagem do arco, ou null para ir direto ao jogador. */
    private fun contorno(b: Bicho, p: Partida): Ponto? {
        val j = p.jogador
        val dist = hypot(b.x - j.x, b.y - j.y)
        if (dist > ZONA || b.folegoDeFlanco <= 0) return null
        if (dist < BOTE) return fechar(b)
        val atual = atan2(b.y - j.y, b.x - j.x)
        if (b.lado < 0) escolher(b, p, atual)
        if (b.lado == DIRETO) return null
        val falta = (b.anguloDeChegada - atual + PI).mod(2 * PI) - PI
        if (abs(falta) < TOLERANCIA) return fechar(b)
        val a = atual + sign(falta) * min(abs(falta), ARCO)
        val raio = maxOf(ORBITA, dist - 1)
        return Ponto(j.x + cos(a) * raio, j.y + sin(a) * raio).takeIf { p.mapa.celula(it.x.toInt(), it.y.toInt()).passavel }
    }

    /** Chegou ao ângulo (ou perto): acabou o contorno, daqui vai em linha. Sem isto, na fronteira da tolerância o bicho vai e volta para sempre. */
    private fun fechar(b: Bicho): Ponto? {
        b.folegoDeFlanco = 0.0
        return null
    }

    /** O lado de menos uso, com preferência pelo mais perto do ângulo atual; só os que têm chão onde parar. */
    private fun escolher(b: Bicho, p: Partida, atual: Double) {
        val j = p.jogador
        if (sorte(b.x, b.y) >= fracao(p.dificuldade)) { b.lado = DIRETO; return }
        val lados = if (p.dificuldade == Dificuldade.NORMAL) LADOS_NO_NORMAL else LADOS
        val pesoDoUso = if (p.dificuldade == Dificuldade.HARD) 5.0 else 4.0
        val melhor = lados.indices.filter { i ->
            val a = j.angulo + lados[i]
            (i != ATRAS || p.dificuldade == Dificuldade.HARD) && p.mapa.celula((j.x + cos(a) * ORBITA).toInt(), (j.y + sin(a) * ORBITA).toInt()).passavel
        }.minByOrNull { i ->
            abs((j.angulo + lados[i] - atual + PI).mod(2 * PI) - PI) * 2 + p.bichos.count { it.lado == i } * pesoDoUso
        }
        if (melhor == null) b.lado = DIRETO else { b.lado = melhor; b.anguloDeChegada = j.angulo + lados[melhor] }
    }

    /** Afasta [passo] do jogador pela célula vizinha mais longe dele; false se está encurralado. */
    fun recuar(b: Bicho, p: Partida, passo: Double): Boolean {
        val campo = p.campoDoJogador()
        val cx = b.x.toInt()
        val cy = b.y.toInt()
        val i = p.vizinha(campo, cx, cy, campo.getOrElse(cy * p.mapa.largura + cx) { -1 }, afastar = true)
        if (i < 0) return false
        p.mover(b, i % p.mapa.largura + 0.5, i / p.mapa.largura + 0.5, passo)
        return true
    }
}
