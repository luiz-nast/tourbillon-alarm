package com.implacavel.alarme.jogo

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Quem leva tiro e explosão: bichos e objetos quebráveis. */
interface Alvo {
    val x: Double
    val y: Double
    val raio: Double
    /** [area]: o dano vem de explosão, que o casco fechado do Casco não amortece. */
    fun levar(dano: Int, p: Partida, area: Boolean = false)
}

/** A fase do bicho: anda até o jogador, avisa (parado), golpeia e recua; MORRENDO é só o corpo caindo, fora da luta. */
enum class Fase { ANDAR, AVISO, RECUO, MORRENDO }

/** Um bicho vivo. O [elite] tem o dobro de vida e aura. Os campos de baixo são o estado que o [TipoDeBicho] e o [Flanco] guardam aqui. */
class Bicho(val tipo: TipoDeBicho, override var x: Double, override var y: Double, val elite: Boolean = false) : Alvo {
    override val raio get() = tipo.raio
    var vida = tipo.vida * (if (elite) 2 else 1)
    var fase = Fase.ANDAR
    /** Tempo na [fase], em segundos (na morte, o tempo desde que caiu). */
    var tempo = 0.0
    /** Tempo andando: o quadro de animação sai daqui. */
    var anim = 0.0
    /** Tempo vivo: a aura do elite pulsa com ele. */
    var idade = 0.0
    /** Segundos desde o último dano: o sprite pisca branco enquanto é pequeno. */
    var dor = 99.0
    /** Onde o jogador estava quando o aviso começou: o bote do Espreita cai aí, e quem andou para o lado desvia. */
    var mira = Ponto(x, y)
    /** Golpes dados (o Chefe chama reforço de três em três). */
    var golpes = 0
    /** Não desenhar: o Espreita na moita. */
    var oculto = false

    // O flanco: o lado de chegada (índice de [Flanco.LADOS], -1 ainda não escolheu, [Flanco.DIRETO] vem em linha), o ângulo dele no
    // mundo, quantos segundos ainda pode contornar, o ponto de passagem atual e quando reavaliá-lo.
    var lado = -1
    var anguloDeChegada = 0.0
    var folegoDeFlanco = Flanco.FOLEGO
    var passagem: Ponto? = null
    /** Começa espalhado pela posição, para um encontro inteiro não refazer o contorno no mesmo quadro. */
    var reavaliar = Flanco.sorte(x, y) * Flanco.REAVALIAR

    override fun levar(dano: Int, p: Partida, area: Boolean) {
        if (vida <= 0) return
        dor = 0.0
        vida -= tipo.danoRecebido(this, dano, area)
        if (vida <= 0) p.matar(this) else p.evento(TipoDeEvento.BICHO_FERIDO, tipo.id, x, y)
    }
}

/**
 * Um tipo de bicho: os números e o comportamento por fase. O padrão contorna o jogador ([Flanco]), avisa quando chega a [alcance]
 * com linha de visão, golpeia ([golpe]) e recua ([recuar]). Um tipo com outro jeito (tiro, salto, explosão) herda e troca [andar],
 * [golpe] ou [danoRecebido]. O [aviso] e a velocidade são multiplicados pela dificuldade. Os quadros vêm de [SpritesDeBichos] pela [pele]
 * (por padrão o [id]); o som e as regras seguem o [id], então um bicho de tema é o mesmo tipo com outra pele.
 */
open class TipoDeBicho(
    val id: String,
    val vida: Int,
    val velocidade: Double,
    val alcance: Double,
    val aviso: Double,
    val recuo: Double,
    val dano: Int,
    val raio: Double = 0.4,
    val pele: String = id,
) {
    val quadros: Quadros by lazy { SpritesDeBichos.todas.getValue(pele) }

    /** O que o render desenha: a morte, o aviso, o golpe ou o andar, com o piscar de dor e a aura do elite. */
    open fun sprite(b: Bicho): Sprite = if (b.oculto && b.fase == Fase.ANDAR) SpritesDeBichos.VAZIO else quadro(b, when (b.fase) {
        Fase.MORRENDO -> quadros.mortos[(b.tempo / TEMPO_POR_QUADRO_DA_MORTE).toInt().coerceAtMost(quadros.mortos.lastIndex)]
        Fase.AVISO -> quadros.aviso[(b.tempo * 9).toInt() % quadros.aviso.size]
        Fase.RECUO -> if (b.tempo < TEMPO_DO_GOLPE) quadros.golpe else quadros.andar[0]
        Fase.ANDAR -> quadros.andar[(b.anim * 7).toInt() % quadros.andar.size]
    })

    protected fun quadro(b: Bicho, q: Quadro) = when {
        b.fase == Fase.MORRENDO -> q.normal
        b.dor < TEMPO_DA_DOR -> q.dor
        b.elite -> q.aura[(b.idade * 4).toInt() and 1]
        else -> q.normal
    }

    /** Quanto de vida o golpe [dano] tira: o Casco fechado muda isto, menos contra [area]. */
    open fun danoRecebido(b: Bicho, dano: Int, area: Boolean) = dano

    /** Roda quando a vida acaba (depois de sair da lista): a Bolha explode. */
    open fun aoMorrer(b: Bicho, p: Partida) = Unit

    open fun passo(b: Bicho, p: Partida, dt: Double) {
        b.tempo += dt
        b.dor += dt
        b.idade += dt
        val distancia = hypot(p.jogador.x - b.x, p.jogador.y - b.y)
        when (b.fase) {
            Fase.ANDAR -> andar(b, p, dt, distancia)
            Fase.AVISO -> if (b.tempo >= aviso * p.dificuldade.aviso) {
                b.fase = Fase.RECUO
                b.tempo = 0.0
                golpe(b, p, distancia)
            }
            Fase.RECUO -> if (b.tempo >= recuo) {
                b.fase = Fase.ANDAR
                b.tempo = 0.0
            } else recuar(b, p, dt)
            Fase.MORRENDO -> Unit
        }
    }

    /** Anda até o jogador pelo caminho de flanco e avisa quando chega perto o bastante para golpear, a menos que a moita o esconda. */
    protected open fun andar(b: Bicho, p: Partida, dt: Double, distancia: Double) {
        if (p.escondido) return
        if (distancia < alcance && p.linhaLivre(b.x, b.y, p.jogador.x, p.jogador.y)) avisar(b, p) else {
            b.anim += dt
            Flanco.avancar(b, p, dt)
        }
    }

    /** Parado, por padrão, enquanto o golpe esfria. */
    protected open fun recuar(b: Bicho, p: Partida, dt: Double) = Unit

    /** O golpe: acerta quem ainda está perto quando o aviso acaba (dá para recuar a tempo). */
    protected open fun golpe(b: Bicho, p: Partida, distancia: Double) {
        if (distancia < alcance * 1.2) p.ferir(dano.toDouble())
    }

    protected fun avisar(b: Bicho, p: Partida) {
        b.fase = Fase.AVISO
        b.tempo = 0.0
        b.oculto = false
        b.mira = Ponto(p.jogador.x, p.jogador.y)
        p.evento(TipoDeEvento.AVISO_DE_BICHO, id, b.x, b.y)
    }

    /**
     * Quem ataca de longe: vem até ter o jogador no [alcance] com linha de tiro (parede de 1,5 cega), avisa aí e, se o jogador chega
     * a menos de [perto], recua sem perder a mira. Sem saída para recuar, atira mesmo assim.
     */
    protected fun andarDeLonge(b: Bicho, p: Partida, dt: Double, distancia: Double, perto: Double) {
        if (p.escondido) return
        val vendo = p.linhaLivre(b.x, b.y, p.jogador.x, p.jogador.y)
        b.anim += dt
        when {
            vendo && distancia in perto..alcance -> avisar(b, p)
            vendo && distancia < perto -> if (!Flanco.recuar(b, p, velocidade * p.dificuldade.velocidade * dt)) avisar(b, p)
            else -> Flanco.avancar(b, p, dt)
        }
    }

    /** Um tiro lento do bicho no jogador, ou em [rumo] se vier (rad), a [vel] células por segundo vezes a dificuldade. */
    protected fun atirar(b: Bicho, p: Partida, sprite: String, vel: Double, rumo: Double = atan2(p.jogador.y - b.y, p.jogador.x - b.x)) {
        val v = vel * p.dificuldade.velocidade
        p.projeteis += Projetil(b.x, b.y, cos(rumo) * v, sin(rumo) * v, dano, 0.0, id, doBicho = true, sprite = sprite)
    }

    companion object {
        const val TEMPO_DA_DOR = 0.1
        const val TEMPO_DO_GOLPE = 0.3
        const val TEMPO_POR_QUADRO_DA_MORTE = 0.16
        /** Quanto o corpo fica no chão depois de cair. */
        const val DURACAO_DA_MORTE = 1.0
    }
}

/** A chance de um bicho nascer elite: 1 em 12, e 1 em 6 no HARD. */
fun chanceDeElite(d: Dificuldade) = if (d == Dificuldade.HARD) 1.0 / 6 else 1.0 / 12

/** O bucha: anda até você, levanta as garras (0,6 s) e arranha. */
fun rastejo(pele: String = "rastejo") = TipoDeBicho("rastejo", vida = 2, velocidade = 1.8, alcance = 1.0, aviso = 0.6, recuo = 0.9, dano = 10, pele = pele)
val RASTEJO = rastejo()

/** O rápido: vem em zigue-zague, avisa com um guincho (0,5 s), morde e recua antes de voltar. */
val LIGEIRO = object : TipoDeBicho("ligeiro", vida = 1, velocidade = 3.2, alcance = 1.1, aviso = 0.5, recuo = 1.1, dano = 7, raio = 0.3) {
    override fun andar(b: Bicho, p: Partida, dt: Double, distancia: Double) {
        super.andar(b, p, dt, distancia)
        if (p.escondido || b.fase != Fase.ANDAR || distancia < alcance * 2) return
        // O zigue-zague: um balanço de lado, perpendicular à direção do jogador, sem entrar em parede.
        val lado = atan2(p.jogador.y - b.y, p.jogador.x - b.x) + Math.PI / 2
        val s = cos(b.anim * ZIGUE) * 0.8 * ZIGUE * dt
        if (!p.bloqueia((b.x + cos(lado) * s).toInt(), b.y.toInt())) b.x += cos(lado) * s
        if (!p.bloqueia(b.x.toInt(), (b.y + sin(lado) * s).toInt())) b.y += sin(lado) * s
    }

    /** Morde e recua: nos primeiros 0,6 s do recuo foge do jogador. */
    override fun recuar(b: Bicho, p: Partida, dt: Double) {
        if (b.tempo < 0.6) Flanco.recuar(b, p, velocidade * p.dificuldade.velocidade * dt)
    }

    private val ZIGUE = 4.5
}

/** O de longe: mantém distância, procura linha de tiro e cospe uma bola lenta e brilhante, que dá para desviar (aviso de 0,8 s). */
fun cuspidor(pele: String = "cuspidor") = object : TipoDeBicho("cuspidor", vida = 3, velocidade = 1.3, alcance = 8.5, aviso = 0.8, recuo = 1.8, dano = 12, pele = pele) {
    override fun andar(b: Bicho, p: Partida, dt: Double, distancia: Double) = andarDeLonge(b, p, dt, distancia, perto = 4.5)

    /** A bola leva a pele do bicho: "cuspe" ou "cuspe-<tema>". */
    override fun golpe(b: Bicho, p: Partida, distancia: Double) = atirar(b, p, "cuspe" + pele.removePrefix("cuspidor"), 4.5)
}
val CUSPIDOR = cuspidor()

/**
 * O tanque: lento, 8 de vida. Fechado (andando), o golpe vale um terço (no mínimo 1; explosão, o dano cheio); só aberto, ao avisar e ao recuar do
 * golpe, leva o dano cheio e mais: quatro vezes, a janela de quem desviou. Com a pistola, 8 tiros fechado e 2 aberto.
 */
fun casco(pele: String = "casco") = object : TipoDeBicho("casco", vida = 8, velocidade = 0.9, alcance = 1.4, aviso = 0.7, recuo = 1.2, dano = 18, raio = 0.55, pele = pele) {
    override fun danoRecebido(b: Bicho, dano: Int, area: Boolean) = if (b.fase != Fase.ANDAR) dano * 4 else if (area) dano else (dano / 3).coerceAtLeast(1)

    /** O casco fica aberto o recuo todo, não só no instante do golpe. */
    override fun sprite(b: Bicho): Sprite = if (b.fase == Fase.RECUO && b.tempo >= TEMPO_DO_GOLPE) quadro(b, quadros.aviso[0]) else super.sprite(b)
}
val CASCO = casco()

/** O que explode: corre, pisca e apita (0,7 s) e estoura em área (raio 2,2), ferindo o jogador e os outros bichos. Morto a tiro, estoura também. */
fun bolha(pele: String = "bolha") = object : TipoDeBicho("bolha", vida = 1, velocidade = 2.5, alcance = 1.9, aviso = 0.7, recuo = 1.0, dano = 22, raio = 0.35, pele = pele) {
    /** Estoura sozinha sem contar como morte do jogador: nem meta, nem loot. */
    override fun golpe(b: Bicho, p: Partida, distancia: Double) {
        b.vida = 0
        p.matar(b, contar = false)
    }

    override fun aoMorrer(b: Bicho, p: Partida) = p.explodir(b.x, b.y, 2.2, dano)
}
val BOLHA = bolha()

/**
 * O que embosca: na moita ou na neve (`Celula.esconde`) some do desenho; com o jogador a 3,4 células e linha de visão, farfalha e
 * acende os olhos (0,7 s) e salta para onde o jogador estava quando o aviso começou: quem andou para o lado desvia.
 */
val ESPREITA = object : TipoDeBicho("espreita", vida = 2, velocidade = 1.7, alcance = 3.4, aviso = 0.7, recuo = 1.3, dano = 16, raio = 0.38) {
    override fun andar(b: Bicho, p: Partida, dt: Double, distancia: Double) {
        super.andar(b, p, dt, distancia)
        b.oculto = b.fase == Fase.ANDAR && p.mapa.celula(b.x.toInt(), b.y.toInt()).esconde
    }

    override fun golpe(b: Bicho, p: Partida, distancia: Double) {
        // Cai a [ALCANCE_DO_BOTE] antes do ponto, do lado de onde veio: em cima do jogador o sprite sumiria (o render corta perto demais).
        val d = hypot(b.mira.x - b.x, b.mira.y - b.y)
        val k = if (d > ALCANCE_DO_BOTE) (d - ALCANCE_DO_BOTE) / d else 0.0
        val x = b.x + (b.mira.x - b.x) * k
        val y = b.y + (b.mira.y - b.y) * k
        if (p.caminhoLivre(b.x, b.y, x, y) && !p.bloqueia(x.toInt(), y.toInt())) { b.x = x; b.y = y }
        if (hypot(p.jogador.x - b.x, p.jogador.y - b.y) < alcance / 3) p.ferir(dano.toDouble())
    }

    private val ALCANCE_DO_BOTE = 0.8
}

/**
 * O chefe: lento, 40 de vida. Mantém distância com linha de tiro, acende o corpo (0,8 s) e solta uma rajada em leque de 7 bolas;
 * a cada três rajadas chama dois [reforco] (Rastejos). A [pele] é o id dos sprites e a rajada leva o mesmo sufixo ("rajada-<tema>"):
 * um chefe por tema é outra pele com a mesma regra.
 */
class Chefe(pele: String, private val reforco: TipoDeBicho = RASTEJO) : TipoDeBicho(pele, vida = 40, velocidade = 1.1, alcance = 10.0, aviso = 0.8, recuo = 1.5, dano = 11, raio = 0.8) {
    override fun andar(b: Bicho, p: Partida, dt: Double, distancia: Double) = andarDeLonge(b, p, dt, distancia, perto = 3.5)

    override fun golpe(b: Bicho, p: Partida, distancia: Double) {
        val rumo = atan2(p.jogador.y - b.y, p.jogador.x - b.x)
        for (k in -3..3) atirar(b, p, "rajada" + id.removePrefix("chefe"), 5.0, rumo + k * LEQUE)
        if (++b.golpes % 3 == 0 && p.bichos.size < MAX_COM_REFORCO) for (lado in listOf(-1, 1)) {
            val x = b.x + lado * 1.4
            if (!p.bloqueia(x.toInt(), b.y.toInt())) p.bichos += Bicho(reforco, x, b.y)
        }
    }

    private companion object {
        const val LEQUE = 0.17
        const val MAX_COM_REFORCO = 22
    }
}

val CHEFE_DO_EXEMPLO = Chefe("chefe")
