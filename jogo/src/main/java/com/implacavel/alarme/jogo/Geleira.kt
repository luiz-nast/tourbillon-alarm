package com.implacavel.alarme.jogo

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * A regra da Geleira. O gelo escorrega (`Celula.escorrega`): em cima dele o jogador guarda a velocidade do passo anterior e a
 * perde devagar ([INERCIA]), então arranca, vira e para com atraso; entrar no gelo correndo leva o embalo junto. E a cada
 * [CICLO] s vem uma nevasca de [DURACAO] s que fecha a névoa ([Partida.visibilidade]): sobe e desce em [RAMPA] s, para não estalar.
 */
class RegraDaGeleira : RegraDoTema {
    private var tempo = 0.0
    private var ultimoX = Double.NaN
    private var ultimoY = Double.NaN
    private var passoAnterior = 0.0
    private var mortes = 0
    private val flocos = Random(5)
    private var emitir = 0.0

    /** A nevasca está soprando agora? */
    val nevasca get() = visibilidadeEm(tempo) < 1.0

    override fun passo(p: Partida, dt: Double) {
        tempo += dt
        p.visibilidade = visibilidadeEm(tempo)
        p.tempestade = (1 - p.visibilidade) / (1 - MINIMA) // o céu se cobre de névoa e riscos cruzam a tela, como no Deserto
        if (nevasca) soprar(p, dt)
        val j = p.jogador
        // O embalo é o quanto o jogador andou no passo anterior, com a ajuda do gelo e do que o jogador mandou; no veículo ou após um salto (voltar ao altar) não há.
        val dx = j.x - ultimoX
        val dy = j.y - ultimoY
        // Renascer no altar também é um salto: o passo seguinte à morte não tem embalo.
        val renasceu = p.mortesDoJogador != mortes
        mortes = p.mortesDoJogador
        val embalo = if (passoAnterior > 0 && !renasceu && hypot(dx, dy) < SALTO) 1.0 / passoAnterior else 0.0
        ultimoX = j.x
        ultimoY = j.y
        passoAnterior = if (p.dirigindo == null) dt else 0.0
        if (p.dirigindo != null || !p.mapa.celula(j.x.toInt(), j.y.toInt()).escorrega) return
        val k = exp(-dt / INERCIA)
        p.multChao = 1 - k // o que o jogador manda vale só a fração que o gelo deixa; o resto é o embalo
        if (embalo == 0.0) return // no primeiro passo dx é NaN: NaN * 0 também é NaN
        val ex = dx * embalo * k * dt
        val ey = dy * embalo * k * dt
        if (p.cabe(j.x + ex, j.y)) j.x += ex
        if (p.cabe(j.x, j.y + ey)) j.y += ey
    }

    /** A neve que cai em volta do jogador: flocos pequenos que nascem no ar e o vento leva de lado, sorteados em volta de onde ele estará e um pouco contra o vento, para que ele não os leve até a câmera (colados nela virariam blocos); só ao ar livre (sem flocos dentro de sala, navio ou caverna). */
    private fun soprar(p: Partida, dt: Double) {
        val j = p.jogador
        if (p.mapa.celula(j.x.toInt(), j.y.toInt()).teto != null) return
        // para onde o jogador anda: o sorteio vai à frente dele, e o floco não chega colado na câmera
        val vx = if (ultimoX.isNaN() || dt <= 0) 0.0 else ((j.x - ultimoX) / dt).coerceIn(-VELOCIDADE_MAX, VELOCIDADE_MAX)
        val vy = if (ultimoY.isNaN() || dt <= 0) 0.0 else ((j.y - ultimoY) / dt).coerceIn(-VELOCIDADE_MAX, VELOCIDADE_MAX)
        // Por taxa, não por passo: a densidade é a mesma a 10, 30 ou 120 quadros por segundo.
        emitir += dt * FLOCOS_POR_SEGUNDO
        while (emitir >= 1) {
            emitir--
            val a = flocos.nextDouble(0.0, 6.2832)
            val r = flocos.nextDouble(3.0, 8.0)
            val x = j.x + (vx - VENTO_X * 0.75) * 0.8 + r * cos(a)
            val y = j.y + (vy - VENTO_Y * 0.75) * 0.8 + r * sin(a)
            val c = p.mapa.celula(x.toInt(), y.toInt())
            if (c.teto == null && c.parede == null) p.particulas.floco(x, y, flocos.nextDouble(0.3, 1.8), VENTO_X, VENTO_Y)
        }
    }

    companion object {
        /** Segundos para o gelo tirar 63% do embalo: parado, o jogador ainda desliza uns 1,5 célula. */
        const val INERCIA = 0.55
        const val PRIMEIRA = 45.0
        const val CICLO = 75.0
        const val DURACAO = 15.0
        const val RAMPA = 2.5
        const val MINIMA = 0.3
        private const val SALTO = 0.6
        private const val FLOCOS_POR_SEGUNDO = 400
        private const val VELOCIDADE_MAX = 6.0
        private const val VENTO_X = 2.6
        private const val VENTO_Y = 0.8

        /** 1 = céu limpo; na nevasca desce até [MINIMA], suave nas pontas. */
        fun visibilidadeEm(t: Double): Double {
            if (t < PRIMEIRA) return 1.0
            val fase = (t - PRIMEIRA) % CICLO
            if (fase >= DURACAO) return 1.0
            val k = (min(fase, DURACAO - fase) / RAMPA).coerceIn(0.0, 1.0)
            return 1 - (1 - MINIMA) * k * k * (3 - 2 * k)
        }
    }
}

/** Os objetos da Geleira: o que dá cobertura (pinheiro, cristal, bloco, a despensa de gelo) e o que quebra e solta item (o bloco de gelo). */
val OBJETOS_DE_GELEIRA = listOf(
    Objeto("pinheiro-neve", barra = true), Objeto("pinheiro-jovem", barra = true), Caixote("bloco-de-gelo", vida = 3, barra = true),
    Objeto("cristal-ciano", barra = true), Objeto("cristal-violeta", barra = true), Objeto("estalagmite", barra = true),
    Objeto("fogueira-gelo", barra = true), Objeto("treno", barra = true), Objeto("iglu-pequeno", barra = true), Objeto("iglu-cupula", barra = true), Objeto("mastro", barra = true), Objeto("antena", barra = true),
    Objeto("maquina-lab", barra = true), Objeto("pico-de-gelo", barra = true, marco = true), Objeto("farol-gelo", barra = true),
)

/** O tema: crepúsculo polar com aurora, névoa azul pálida e uivo de vento; Rastejo, Casco, Espreita e Cuspidor de gelo, e o chefe da geleira. */
val GELEIRA = Tema(
    "geleira", ceuTopo = 0x0E1A44, ceuHorizonte = 0xC8DCEC, nevoa = 0xFFC8DCEC.toInt(), luz = 0.0012, som = "uivo",
    bichos = listOf(RASTEJO, CASCO, ESPREITA, CUSPIDOR),
    chefe = Chefe("chefe-gelo"), regras = listOf(::RegraDaGeleira), ceuProprio = TexturasDeGeleira::ceu,
    peles = mapOf("rastejo" to "rastejo-gelo", "casco" to "casco-gelo", "espreita" to "espreita-gelo", "cuspidor" to "cuspidor-gelo", "cuspe" to "cuspe-gelo", "rajada" to "cuspe-gelo"),
)
