package com.implacavel.alarme.jogo

import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * As partículas de impacto, de morte e de explosão: cubinhos que voam, caem e quicam no chão. Um bando fixo de [MAX] em
 * vetores (nada é alocado por quadro): quando enche, a mais velha cede lugar. A [Partida] emite e anda com elas; o [Render] desenha.
 * Posições em células, z para cima (0 = chão), cor ARGB, [tam] em células.
 */
class Particulas {
    var vivas = 0
        private set
    val x = DoubleArray(MAX)
    val y = DoubleArray(MAX)
    val z = DoubleArray(MAX)
    val tam = DoubleArray(MAX)
    val cor = IntArray(MAX)
    private val vx = DoubleArray(MAX)
    private val vy = DoubleArray(MAX)
    private val vz = DoubleArray(MAX)
    private val queda = DoubleArray(MAX)
    private val vida = DoubleArray(MAX)
    private val vidaTotal = DoubleArray(MAX)
    private val sorteio = Random(7)
    private var proxima = 0

    /** A fração de vida que resta da partícula [i], de 1 a 0: o desenho a encolhe com ela. */
    fun restante(i: Int) = (vida[i] / vidaTotal[i]).coerceIn(0.0, 1.0)

    private fun emitir(px: Double, py: Double, pz: Double, dx: Double, dy: Double, dz: Double, duracao: Double, c: Int, t: Double, g: Double = GRAVIDADE) {
        val i = if (vivas < MAX) vivas++ else proxima++ % MAX
        x[i] = px; y[i] = py; z[i] = pz; vx[i] = dx; vy[i] = dy; vz[i] = dz
        vida[i] = duracao; vidaTotal[i] = duracao; cor[i] = c; tam[i] = t; queda[i] = g
    }

    private fun leque(px: Double, py: Double, pz: Double, n: Int, forca: Double, subida: Double, duracao: Double, tamanho: Double, cores: (Int) -> Int) {
        repeat(n) {
            val a = sorteio.nextDouble(0.0, 6.2832)
            val v = forca * sorteio.nextDouble(0.35, 1.0)
            emitir(px, py, pz, cos(a) * v, sin(a) * v, subida * sorteio.nextDouble(0.3, 1.0), duracao * sorteio.nextDouble(0.6, 1.0), cores(it), tamanho * sorteio.nextDouble(0.6, 1.2))
        }
    }

    /** A gosma de um bicho que morreu: [n] gotas da [cor] dele, num leque curto e baixo; uma a cada quatro é um pingo escuro. */
    fun gosma(px: Double, py: Double, pz: Double, c: Int, n: Int) = leque(px, py, pz, n, 2.4, 2.8, 0.9, 0.05) { Pintura.tom(c, if (it % 4 == 0) -70 else sorteio.nextInt(-28, 18)) }

    /** O impacto de um tiro: [n] lascas da cor [c] e, a cada três, uma lasca bem clara que brilha; rápidas e curtas. */
    fun faisca(px: Double, py: Double, pz: Double, c: Int, n: Int) =
        leque(px, py, pz, n, 2.4, 2.2, 0.45, 0.08) { Pintura.tom(c, if (it % 3 == 0) 100 else sorteio.nextInt(-20, 40)) }

    /** Um floco de neve levado pelo vento: pontinho branco que nasce no ar, deriva com ([vx], [vy]) e desce devagar (gravidade leve); sem lambda nem sorteio, nada alocado. */
    fun floco(px: Double, py: Double, pz: Double, vx: Double, vy: Double) = emitir(px, py, pz, vx, vy, 0.0, 1.2, FLOCO, 0.035, 1.5)

    /** A bola de fogo de uma explosão de [raio] células: brasas amarelas, laranjas e fumaça. */
    fun fogo(px: Double, py: Double, raio: Double) =
        leque(px, py, 0.35, (raio * 10).toInt().coerceIn(8, 40), raio * 2.6, 3.0, 0.8, 0.12) { FOGO[it % FOGO.size] }

    fun passo(dt: Double) {
        var i = 0
        while (i < vivas) {
            vida[i] -= dt
            if (vida[i] <= 0) {
                val u = --vivas
                if (i != u) {
                    x[i] = x[u]; y[i] = y[u]; z[i] = z[u]; vx[i] = vx[u]; vy[i] = vy[u]; vz[i] = vz[u]
                    vida[i] = vida[u]; vidaTotal[i] = vidaTotal[u]; cor[i] = cor[u]; tam[i] = tam[u]; queda[i] = queda[u]
                }
                continue
            }
            vz[i] -= queda[i] * dt
            x[i] += vx[i] * dt; y[i] += vy[i] * dt; z[i] += vz[i] * dt
            if (z[i] < 0) { z[i] = 0.0; vz[i] = -vz[i] * 0.3; vx[i] *= 0.6; vy[i] *= 0.6 }
            i++
        }
    }

    companion object {
        const val MAX = 700
        private const val GRAVIDADE = 9.0
        private val coresDeBicho = HashMap<Quadros, Int>()
        private val coresDeParede = HashMap<String, Int>()
        private const val FLOCO = 0xFFF4FAFF.toInt()
        private val FOGO = intArrayOf(0xFFFFE070.toInt(), 0xFFFF8A2A.toInt(), 0xFFE0481C.toInt(), 0xFF5A524E.toInt())

        /** A cor das lascas de uma parede: a média da textura dela. */
        fun corDaParede(nome: String) = coresDeParede.getOrPut(nome) { Pintura.media(Paredes.todas.getValue(nome)) }

        /** A cor das faíscas de um tiro que acertou [a]: a gosma do bicho, ou brasa num objeto. */
        fun corDoAlvo(a: Alvo) = if (a is Bicho) corDoBicho(a.quadros) else 0xFFFFB347.toInt()

        /** A cor da gosma de um bicho: o corpo dele com o matiz girado um terço da roda (laranja vira verde-limão, verde vira roxo) e a saturação no máximo, para ler como gosma e não como lasca de pelo. Na Fornalha o matiz fica (verde-limão destoa do preto e laranja) e o corpo cinza solta brasa. */
        fun corDoBicho(q: Quadros) = coresDeBicho.getOrPut(q) {
            val daFornalha = PelesDeFornalha.todas.containsValue(q)
            val c = Pintura.media(q.andar[0].normal.pixels)
            val r = (c shr 16) and 255
            val g = (c shr 8) and 255
            val b = c and 255
            val menor = minOf(r, g, b)
            val maior = maxOf(r, g, b)
            if (maior - menor < 20) return@getOrPut if (daFornalha) Pintura.cor(255, 138, 32) else Pintura.cor(150, 255, 60) // corpo cinza: sem matiz para girar
            fun viva(v: Int) = 24 + (v - menor) * 231 / (maior - menor)
            if (daFornalha) Pintura.cor(viva(r), viva(g), viva(b)) else Pintura.cor(viva(b), viva(r), viva(g)) // (r, g, b) vira (b, r, g)
        }
    }
}
