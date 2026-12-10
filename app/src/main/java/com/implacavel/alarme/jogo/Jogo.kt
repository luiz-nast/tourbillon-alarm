package com.implacavel.alarme.jogo

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/** O que muda com a dificuldade: só os inimigos. O número de mortes pedido nunca muda. */
enum class Dificuldade(val velocidade: Double, val dano: Double, val intervaloNascer: Double, val maxVivos: Int) {
    EASY(0.7, 0.6, 3.0, 4),
    NORMAL(1.0, 1.0, 2.0, 5),
    HARD(1.35, 1.7, 1.2, 7),
}

/** Entrada de um passo: andar x (-1 esquerda, 1 direita) e y (-1 trás, 1 frente), virar (-1 esquerda, 1 direita) e atirar. */
data class Entrada(val andarX: Double = 0.0, val andarY: Double = 0.0, val virar: Double = 0.0, val atirar: Boolean = false)

/** Coisas que a tela transforma em som ou tremida. */
enum class Evento { TIRO, ACERTO, INIMIGO_MORREU, DANO, MORREU, VOLTOU }

/** O que a tela precisa depois de cada passo. [voltandoEm] é o tempo que falta, em segundos, quando [morto]. */
data class Estado(
    val vida: Int,
    val mortes: Int,
    val morto: Boolean,
    val voltandoEm: Double,
    val acertou: Boolean,
    val eventos: List<Evento>,
)

class Inimigo(var x: Double, var y: Double, var vida: Int = Jogo.VIDA_INIMIGO) {
    internal var ataqueEm = 0.5
}

/**
 * O jogo inteiro, sem Android: jogador, inimigos, tiro e contagem. A tela chama [passo] a cada quadro e [renderizar] para
 * ter os pixels. [mortes] só sobe: morrer não tira nada. Posições em células; ângulo em radianos (0 = leste, y cresce para baixo).
 */
class Jogo(
    val mapa: Mapa = Mapa.PADRAO,
    var dificuldade: Dificuldade = Dificuldade.NORMAL,
    semente: Long = System.nanoTime(),
) {
    var x = mapa.inicio.x
    var y = mapa.inicio.y
    var angulo = 0.0
    var vida = VIDA_MAX
    var mortes = 0
        private set
    val inimigos = mutableListOf<Inimigo>()

    private val sorteio = Random(semente)
    private val raycaster = Raycaster(mapa)
    private var voltandoEm = 0.0
    private var recarga = 0.0
    private var proximoNascimento = 0.0
    private var campo = IntArray(0)
    private var campoCelula = -1

    fun renderizar(buffer: IntArray, largura: Int, altura: Int) =
        raycaster.renderizar(buffer, largura, altura, x, y, angulo, inimigos)

    fun passo(dt: Double, entrada: Entrada): Estado {
        val eventos = mutableListOf<Evento>()
        var acertou = false
        if (voltandoEm > 0) {
            voltandoEm -= dt
            if (voltandoEm <= 0) { voltandoEm = 0.0; renascer(); eventos += Evento.VOLTOU }
        } else {
            andar(dt, entrada)
            recarga -= dt
            if (entrada.atirar && recarga <= 0) {
                recarga = INTERVALO_TIRO
                eventos += Evento.TIRO
                acertou = atirar(eventos)
            }
            nascer(dt)
            moverInimigos(dt, eventos)
            if (vida <= 0) { vida = 0; voltandoEm = TEMPO_VOLTA; eventos += Evento.MORREU }
        }
        return Estado(vida, mortes, voltandoEm > 0, voltandoEm, acertou, eventos)
    }

    private fun andar(dt: Double, e: Entrada) {
        angulo += e.virar.coerceIn(-1.0, 1.0) * GIRO * dt
        val tamanho = hypot(e.andarX, e.andarY).coerceAtLeast(1.0)
        val frente = e.andarY / tamanho * VELOCIDADE * dt
        val lado = e.andarX / tamanho * VELOCIDADE * dt
        val dx = cos(angulo) * frente - sin(angulo) * lado
        val dy = sin(angulo) * frente + cos(angulo) * lado
        // Um eixo de cada vez: bater de lado numa parede desliza em vez de parar.
        if (mapa.cabe(x + dx, y, RAIO_JOGADOR)) x += dx
        if (mapa.cabe(x, y + dy, RAIO_JOGADOR)) y += dy
    }

    /** Raio do centro da mira: o primeiro inimigo, mais perto que a parede, leva o tiro. */
    private fun atirar(eventos: MutableList<Evento>): Boolean {
        val dx = cos(angulo)
        val dy = sin(angulo)
        val parede = raycaster.distanciaParede(x, y, angulo)
        val alvo = inimigos
            .filter { (it.x - x) * dx + (it.y - y) * dy in 0.0..parede && abs((it.x - x) * dy - (it.y - y) * dx) < RAIO_INIMIGO }
            .minByOrNull { (it.x - x) * dx + (it.y - y) * dy } ?: return false
        eventos += Evento.ACERTO
        if (--alvo.vida <= 0) {
            inimigos -= alvo
            mortes++
            eventos += Evento.INIMIGO_MORREU
        }
        return true
    }

    private fun nascer(dt: Double) {
        proximoNascimento -= dt
        if (proximoNascimento > 0 || inimigos.size >= dificuldade.maxVivos) return
        // Longe do jogador, para virem de várias direções e não do nada na cara dele.
        val ponto = mapa.nascimentos.filter { hypot(it.x - x, it.y - y) >= DISTANCIA_NASCER }.randomOrNull(sorteio) ?: return
        inimigos += Inimigo(ponto.x, ponto.y)
        proximoNascimento = dificuldade.intervaloNascer
    }

    private fun moverInimigos(dt: Double, eventos: MutableList<Evento>) {
        val celula = x.toInt() + y.toInt() * mapa.largura
        if (celula != campoCelula) { campo = mapa.distancias(x.toInt(), y.toInt()); campoCelula = celula }
        for (e in inimigos) {
            val distancia = hypot(x - e.x, y - e.y)
            e.ataqueEm -= dt
            if (distancia < ALCANCE_ATAQUE) {
                if (e.ataqueEm <= 0) {
                    e.ataqueEm = INTERVALO_ATAQUE
                    vida -= Math.round(DANO_BASE * dificuldade.dano).toInt()
                    eventos += Evento.DANO
                }
                continue
            }
            val alvo = alvoDe(e) ?: continue
            val d = hypot(alvo.x - e.x, alvo.y - e.y)
            val passo = minOf(d, VELOCIDADE_INIMIGO * dificuldade.velocidade * dt)
            if (d > 0) { e.x += (alvo.x - e.x) / d * passo; e.y += (alvo.y - e.y) / d * passo }
        }
    }

    /** Na célula do jogador, vai nele; senão, ao centro da vizinha mais perto dele pelo BFS. */
    private fun alvoDe(e: Inimigo): Ponto? {
        val cx = e.x.toInt()
        val cy = e.y.toInt()
        if (cx == x.toInt() && cy == y.toInt()) return Ponto(x, y)
        val aqui = campo.getOrElse(cy * mapa.largura + cx) { -1 }
        if (aqui < 0) return null
        return listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
            .map { (dx, dy) -> Triple(cx + dx, cy + dy, campo.getOrElse((cy + dy) * mapa.largura + cx + dx) { -1 }) }
            .filter { it.third in 0 until aqui }
            .minByOrNull { it.third }
            ?.let { Ponto(it.first + 0.5, it.second + 0.5) }
    }

    /** Volta no ponto de partida, de vida cheia, e os inimigos somem: ponto seguro de verdade. */
    private fun renascer() {
        x = mapa.inicio.x
        y = mapa.inicio.y
        vida = VIDA_MAX
        inimigos.clear()
        proximoNascimento = dificuldade.intervaloNascer
        campoCelula = -1
    }

    companion object {
        const val VIDA_MAX = 100
        const val VIDA_INIMIGO = 2
        /** Segundos de "morto" até voltar. */
        const val TEMPO_VOLTA = 4.0
        const val VELOCIDADE = 3.0
        const val GIRO = 6.0
        const val RAIO_JOGADOR = 0.25
        const val RAIO_INIMIGO = 0.45
        const val INTERVALO_TIRO = 0.25
        const val VELOCIDADE_INIMIGO = 1.8
        const val ALCANCE_ATAQUE = 1.0
        const val INTERVALO_ATAQUE = 0.9
        const val DANO_BASE = 10.0
        const val DISTANCIA_NASCER = 6.0
    }
}
