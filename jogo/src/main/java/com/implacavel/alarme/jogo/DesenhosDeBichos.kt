package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.SpritesDeBichos.mistura
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * O desenho de cada bicho, de frente, em 64 x 64: cada função recebe a [Paleta] e devolve o pincel de uma [Pose]. A silhueta
 * é o que se lê meio dormindo: Rastejo largo com garras, Ligeiro magro de crista, Cuspidor de pança e boca-canhão, Casco de
 * cúpula, Bolha redonda, Espreita de folhas, Chefe de chifres. Luz de cima à esquerda, contorno escuro.
 */
object DesenhosDeBichos {
    private fun e(cx: Double, cy: Double, rx: Double, ry: Double, giro: Double = 0.0) = Forma.elipse(cx, cy, rx, ry, giro)
    private fun d(cx: Double, cy: Double, r: Double) = Forma.disco(cx, cy, r)
    private fun cap(ax: Double, ay: Double, bx: Double, by: Double, r1: Double, r2: Double = r1) = Forma.capsula(ax, ay, bx, by, r1, r2)
    private fun pol(vararg v: Double) = Forma.poligono(*v)
    private fun lerp(a: Double, b: Double, t: Double) = a + (b - a) * t
    private fun escuro(c: Int, t: Double) = mistura(c, 0x100810, t)
    private fun claro(c: Int, t: Double) = mistura(c, 0xFFFFFF, t)

    /** Garras em leque na ponta (x, y) de um braço que vem de (ax, ay). */
    private fun garras(p: Pincel, ax: Double, ay: Double, x: Double, y: Double, comp: Double, cor: Int, n: Int = 3) {
        val rumo = atan2(y - ay, x - ax)
        for (k in 0 until n) {
            val t = rumo + (k - (n - 1) / 2.0) * 0.5
            p.pintar(pol(x + cos(t + 1.57) * 2.4, y + sin(t + 1.57) * 2.4, x + cos(t - 1.57) * 2.4, y + sin(t - 1.57) * 2.4, x + cos(t) * comp, y + sin(t) * comp), cor)
        }
    }

    /** Uma fileira de dentes brancos na boca de (x0, y) a (x1, y), virados para [sentido] (1 = para baixo, -1 = para cima). */
    private fun dentes(p: Pincel, x0: Double, x1: Double, y: Double, alt: Double, n: Int, sentido: Double = 1.0, cor: Int = 0xFFF8E8) {
        val passo = (x1 - x0) / n
        for (i in 0 until n) p.pintar(pol(x0 + i * passo, y, x0 + (i + 1) * passo, y, x0 + (i + 0.5) * passo, y + alt * sentido), cor, borda = false)
    }

    // ---- Rastejo: laranja, largo, garras para os lados; no aviso levanta as duas

    fun rastejo(c: Paleta): (Pincel, Pose) -> Unit = { p, pose ->
        val fase = pose.passo * 2 * PI
        val a = pose.aviso
        val g = pose.golpe
        val sub = -abs(sin(fase)) * 1.6
        val pe = max(0.0, sin(fase)) * 5
        val pd = max(0.0, -sin(fase)) * 5
        val escura = escuro(c.pele, 0.35)
        p.sombra(32.0, 60.0, 19.0, 4.0)
        for (lado in listOf(-1.0, 1.0)) {
            val lev = if (lado < 0) pe else pd
            p.pintar(cap(32 + lado * 7, 50.0, 32 + lado * 9, 59.0 - lev, 4.6, 3.6), escura)
            p.pintar(e(32 + lado * 10, 59.5 - lev, 5.0, 2.4), c.detalhe)
        }
        for (lado in listOf(-1.0, 1.0)) {
            val ox = 32 + lado * 5.0
            p.pintar(pol(ox - 3, 33 + sub, ox + lado * 1.0, 22 + sub, ox + 3, 33 + sub), c.detalhe)
        }
        // braços: de lado, erguidos no aviso, cruzados para a frente no golpe
        for (lado in listOf(-1.0, 1.0)) {
            val sx = 32 + lado * 14
            val sy = 38 + sub
            val hx = 32 + lado * (21 - 3 * a - 7 * g + 0.0)
            val hy = lerp(lerp(47 + sin(fase + (if (lado < 0) 0.0 else PI)) * 2, 22.0, a), 52.0, g)
            p.pintar(cap(sx, sy, hx, hy, 4.8, 3.8), c.pele)
            garras(p, sx, sy, hx, hy, 8.5, c.detalhe)
            p.pintar(d(hx, hy, 4.2), mistura(c.pele, 0, 0.12))
        }
        p.pintar(e(32.0, 41 + sub, 16.0, 13.5), c.pele)
        p.pintar(e(32.0, 45 + sub, 9.5, 8.0), c.ventre, borda = false)
        for (i in 0..1) p.risco(26.0 + i * 0.0, 42.0 + sub + i * 4, 38.0, 42.0 + sub + i * 4, 1.1, escuro(c.ventre, 0.3))
        for (lado in listOf(-1.0, 1.0)) p.pintar(pol(32 + lado * 10, 21 + sub, 32 + lado * 12.0, 8.0 + sub, 32 + lado * 4, 18 + sub), c.detalhe)
        val cab = 26 + sub * 0.8 + g * 3
        p.pintar(e(32.0, cab, 11.5, 9.8), c.pele)
        p.pintar(e(32.0, cab + 4.0, 7.5, 4.5), mistura(c.pele, c.ventre, 0.5), borda = false)
        for (lado in listOf(-1.0, 1.0)) {
            p.olho(32 + lado * 4.6, cab - 0.5, 3.1, mistura(c.olho, 0xFF2010, a * 0.8))
            p.risco(32 + lado * 8.5, cab - 5.5, 32 + lado * 2.0, cab - 2.5 + a, 2.4, escuro(c.pele, 0.55))
        }
        val boca = 1.4 + 4.5 * max(a, g)
        p.pintar(e(32.0, cab + 6.0, 6.0, boca), 0x2A0C14)
        dentes(p, 27.0, 37.0, cab + 6.0 - boca * 0.8, 2.6 + 2 * a, 4)
    }

    // ---- Ligeiro: magro, crista, pernas abertas; no aviso, boca escancarada e guincho

    fun ligeiro(c: Paleta): (Pincel, Pose) -> Unit = { p, pose ->
        val fase = pose.passo * 2 * PI
        val a = pose.aviso
        val g = pose.golpe
        val sub = -abs(sin(fase)) * 1.5
        val pe = max(0.0, sin(fase)) * 6
        val pd = max(0.0, -sin(fase)) * 6
        val escura = escuro(c.pele, 0.4)
        p.sombra(32.0, 60.0, 17.0, 3.5)
        p.pintar(cap(40.0, 50.0, 56.0, 34.0 + sin(fase) * 4, 4.0, 1.0), escura) // a cauda chicoteia
        for (lado in listOf(-1.0, 1.0)) {
            val lev = if (lado < 0) pe else pd
            val jx = 32 + lado * 11
            p.pintar(cap(32 + lado * 5, 46.0 + sub, jx, 51.0, 3.6, 2.6), escura)
            p.pintar(cap(jx, 51.0, 32 + lado * (16 + g * 2), 59.0 - lev, 2.6, 1.6), escura)
            garras(p, jx, 51.0, 32 + lado * (17 + g * 2), 59.5 - lev, 4.5, c.detalhe, 2)
        }
        for (lado in listOf(-1.0, 1.0)) {
            val bx = 32 + lado * lerp(10.0, 15.0, g)
            p.pintar(cap(32 + lado * 7, 36 + sub, bx, lerp(47.0, 38.0, g + a), 2.8, 2.0), escura) // braços finos
            garras(p, 32 + lado * 7, 36 + sub, bx, lerp(47.0, 38.0, g + a), 5.0, c.detalhe, 2)
        }
        p.pintar(e(32.0, 40.0 + sub, 9.5, 14.0), c.pele)
        p.pintar(e(32.0, 44.0 + sub, 5.5, 9.0), c.ventre, borda = false)
        for (i in -1..1) p.pintar(pol(32 + i * 6.0 - 2.5, 24.0, 32 + i * 7.0, 5.0 - (if (i == 0) 4.0 else 0.0) - a * 1.5, 32 + i * 6.0 + 2.5, 24.0), c.detalhe)
        val cab = 24.0 + sub + a * 2 + g * 3
        p.pintar(e(32.0, cab, 12.0, 8.5), c.pele)
        val abre = 1.0 + 7.0 * max(a, g)
        p.pintar(e(32.0, cab + 3.0 + abre * 0.35, 7.0, abre), 0x2A0C14)
        dentes(p, 24.5, 39.5, cab + 3.0 + abre * 0.35 - abre * 0.9, 3.5, 5)
        dentes(p, 26.0, 38.0, cab + 3.0 + abre * 0.35 + abre * 0.9, 3.0, 4, -1.0)
        for (lado in listOf(-1.0, 1.0)) {
            p.pintar(e(32 + lado * 6.5, cab - 3.0, 4.6, 3.6, lado * 0.35), c.olho)
            p.pintar(d(32 + lado * 6.5, cab - 3.0, 1.2), 0x201010, liso = true)
            p.risco(32 + lado * 11.0, cab - 7.5, 32 + lado * 3.0, cab - 4.0, 1.8, escuro(c.pele, 0.6))
        }
        if (a > 0) for (lado in listOf(-1.0, 1.0)) for (k in 0..1) { // o guincho: arcos de som dos dois lados da cabeça
            p.risco(32 + lado * (17.0 + k * 4), cab - 6.0 - k, 32 + lado * (21.0 + k * 4), cab - 1.0 + k * 2, 1.5, 0xFFF6B0)
            p.risco(32 + lado * (21.0 + k * 4), cab - 1.0 + k * 2, 32 + lado * (17.0 + k * 4), cab + 5.0 + k * 3, 1.5, 0xFFF6B0)
        }
    }

    // ---- Cuspidor: pança com bolsa venenosa, boca-canhão que acende

    fun cuspidor(c: Paleta): (Pincel, Pose) -> Unit = { p, pose ->
        val fase = pose.passo * 2 * PI
        val a = pose.aviso
        val g = pose.golpe
        val sub = sin(fase) * 1.2
        val inchaco = a * 5.0 - g * 4
        p.sombra(32.0, 60.0, 19.0, 4.0)
        for (lado in listOf(-1.0, 1.0)) {
            val lev = max(0.0, sin(fase) * lado) * 3
            p.pintar(cap(32 + lado * 10, 52.0, 32 + lado * 12, 59.0 - lev, 5.0, 4.0), escuro(c.pele, 0.35))
            p.pintar(e(32 + lado * 12.5, 59.5 - lev, 5.5, 2.4), escuro(c.pele, 0.55))
        }
        for (lado in listOf(-1.0, 1.0)) { // a gola de espinhos atrás da cabeça
            for (k in 0..2) p.pintar(pol(32 + lado * 8, 24.0 + k * 3, 32 + lado * (22.0 + k * 2), 8.0 + k * 7 - a * 2, 32 + lado * 11, 31.0 + k * 3), c.detalhe)
        }
        p.pintar(e(32.0, 42.0 + sub, 17.0 + inchaco * 0.5, 15.5 + inchaco * 0.3), c.pele)
        val brilho = mistura(c.ventre, 0xFFFFFF, a * 0.6)
        p.pintar(e(32.0, 46.0 + sub, 11.0 + inchaco, 10.0 + inchaco * 0.7), mistura(brilho, c.pele, g * 0.5), borda = false)
        for (k in -1..1) p.risco(32 + k * 5.0, 38.0 + sub, 32 + k * 7.0, 54.0 + sub, 1.0, escuro(c.ventre, 0.35))
        p.pintar(e(32.0, 25.0 + sub, 12.0, 10.0), c.pele)
        for (lado in listOf(-1.0, 1.0)) {
            p.pintar(d(32 + lado * 10.5, 21.0 + sub, 3.2), c.olho)
            p.pintar(d(32 + lado * 10.5, 21.0 + sub, 1.2), 0x141018, liso = true)
        }
        // a boca-canhão: um anel de lábios, a garganta escura e, no aviso, a bola crescendo
        p.pintar(e(32.0, 26.0 + sub, 7.5 + a, 6.5 + a * 0.7), c.detalhe)
        p.pintar(e(32.0, 26.5 + sub, 5.0 + a, 4.2 + a * 0.6), 0x1A0820)
        if (a > 0) p.pintar(d(32.0, 26.5 + sub, 1.5 + 3.2 * a), claro(0x9CE82C, a * 0.4), borda = false)
    }

    // ---- Casco: cúpula de aço de placas; abre ao atacar, mostrando o miolo

    fun casco(c: Paleta): (Pincel, Pose) -> Unit = { p, pose ->
        val fase = pose.passo * 2 * PI
        val abre = max(pose.aviso, pose.golpe)
        val sub = -abs(sin(fase)) * 1.0
        val aco = c.pele
        p.sombra(32.0, 60.0, 29.0, 4.5)
        for (i in 0..3) {
            val lev = max(0.0, sin(fase + i * PI)) * 3
            p.pintar(cap(12.0 + i * 13.3, 52.0, 12.0 + i * 13.3, 59.0 - lev, 5.0, 4.2), c.detalhe)
        }
        if (abre > 0) {
            p.pintar(e(32.0, 44.0, 20.0, 14.0), c.ventre)
            p.pintar(e(32.0, 45.0, 14.0, 9.0), mistura(c.ventre, 0xFFE070, 0.5), borda = false)
            p.pintar(e(32.0, 46.0, 9.0, 5.0 + 3 * abre), 0x2A0A10)
            dentes(p, 25.0, 39.0, 46.0 - (3.5 + 3 * abre) * 0.8, 3.5, 5)
            for (lado in listOf(-1.0, 1.0)) p.pintar(d(32 + lado * 12, 40.0, 2.4), c.olho)
        }
        val domo = e(32.0, 42.0 + sub, 28.0, 21.0)
        val folga = abre * 9
        for (lado in listOf(true, false)) {
            val s = if (lado) -1.0 else 1.0
            val metade = domo.metade(32.0, lado).deslocada(s * folga * 0.8, -folga * 0.9)
            p.pintar(metade, aco)
        }
        val topo = 42.0 + sub
        if (abre == 0.0) { // fechado: só a cabeça espia sob a borda da cúpula
            p.pintar(e(32.0, 56.0, 8.5, 5.0), mistura(aco, 0, 0.5))
            for (lado in listOf(-1.0, 1.0)) p.pintar(e(32 + lado * 4.0, 55.5, 2.2, 1.3), c.olho, liso = true)
        }
        for (lado in listOf(-1.0, 1.0)) {
            val dx = lado * folga * 0.8
            val dy = -folga * 0.9
            p.pintar(pol(32 + lado * 12 + dx, topo - 17 + dy, 32 + lado * 17 + dx, topo - 30 + dy, 32 + lado * 5 + dx, topo - 20 + dy), c.detalhe)
            p.pintar(pol(32 + lado * 19 + dx, topo - 8 + dy, 32 + lado * 29 + dx, topo - 16 + dy, 32 + lado * 24 + dx, topo - 3 + dy), c.detalhe)
            for ((px, py) in listOf(lado * 9 to -6, lado * 19 to 2, lado * 12 to 11)) {
                val cx = 32.0 + px + dx
                val cy = topo + py + dy
                p.pintar(pol(cx - 4.5, cy, cx - 2.2, cy - 4.0, cx + 2.2, cy - 4.0, cx + 4.5, cy, cx + 2.2, cy + 4.0, cx - 2.2, cy + 4.0), claro(aco, 0.12))
            }
        }
    }

    // ---- Bolha: balão vermelho com cara, pavio e rachaduras acesas; no aviso pisca e incha

    fun bolha(c: Paleta): (Pincel, Pose) -> Unit = { p, pose ->
        val fase = pose.passo * 2 * PI
        val a = pose.aviso
        val respira = sin(fase) * 1.2
        val r = 19.0 + a * 4 + respira * 0.4
        val quente = a >= 1.0
        val pele = if (quente) mistura(c.pele, 0xFFF0C0, 0.7) else mistura(c.pele, 0xFF2010, a * 0.5)
        p.sombra(32.0, 60.0, 15.0 + a * 3, 3.5)
        for (lado in listOf(-1.0, 1.0)) {
            val lev = max(0.0, sin(fase) * lado) * 3
            p.pintar(cap(32 + lado * 9, 54.0, 32 + lado * 10, 59.0 - lev, 3.4, 3.0), c.detalhe)
        }
        val cy = 37.0 - respira * 0.5 - a * 1.5
        p.pintar(e(32.0, cy, r + respira * 0.6, r - respira * 0.6), pele)
        p.pintar(e(34.0, cy + 3.0, r * 0.6, r * 0.6), mistura(pele, c.ventre, 0.35), borda = false)
        p.pintar(e(24.0, cy - 8.0, 5.2, 3.0, -0.7), 0xFFFFFF, liso = true)
        p.pintar(d(19.5, cy - 2.0, 1.4), 0xFFFFFF, liso = true)
        for (lado in listOf(-1.0, 1.0)) {
            p.pintar(d(32 + lado * 6.5, cy + 1.0, 2.8), c.olho, liso = true)
            p.pintar(d(32 + lado * 6.5 - 0.8, cy + 0.2, 0.9), 0xFFFFFF, liso = true)
            p.risco(32 + lado * 10.0, cy - 3.5, 32 + lado * 3.5, cy - 1.0 + a, 2.0, c.detalhe)
        }
        p.pintar(e(32.0, cy + 8.0, 4.5, 1.8 + 2.0 * a), c.detalhe)
        p.risco(32.0, cy - r + 1, 36.0, cy - r - 6.0, 1.8, 0x6A4A30) // o pavio
        p.pintar(d(36.5, cy - r - 7.5, 2.0 + a * 2.5), if (a > 0) 0xFFE24A else 0xB0A090, liso = true)
        if (a > 0) for ((x0, y0, x1, y1) in listOf(listOf(28.0, 28.0, 36.0, 40.0), listOf(38.0, 32.0, 31.0, 46.0), listOf(24.0, 40.0, 32.0, 50.0))) {
            p.risco(x0, y0 + (cy - 37), x1, y1 + (cy - 37), 1.4, if (quente) 0xFF6020 else 0xFFE060)
        }
    }

    /** O estouro da Bolha, em 3 quadros: a bola de fogo, o anel de faíscas com fumaça e os respingos no chão. */
    fun estouroDaBolha(): (Int) -> Pincel = { etapa ->
        val p = Pincel()
        when (etapa) {
            0 -> {
                p.pintar(pol(*DoubleArray(32) { k -> val i = k / 2; val t = i / 16.0 * 2 * PI; val r = if (i % 2 == 0) 28.0 else 17.0; if (k % 2 == 0) 32 + cos(t) * r else 36 + sin(t) * r }), 0xFF7A1E)
                p.pintar(d(32.0, 36.0, 15.0), 0xFFD24A)
                p.pintar(d(32.0, 36.0, 8.0), 0xFFF8E0, liso = true)
            }
            1 -> {
                p.pintar(e(32.0, 40.0, 17.0, 12.0), 0x6A5A5A, borda = false)
                for (i in 0 until 9) {
                    val t = i / 9.0 * 2 * PI
                    p.pintar(d(32 + cos(t) * 22, 38 + sin(t) * 17, 3.4 - (i % 3) * 0.6), if (i % 2 == 0) 0xFFB030 else 0xE8405A)
                }
            }
            else -> {
                p.pintar(e(32.0, 56.0, 20.0, 4.5), 0xB02E48, borda = false)
                for (i in 0 until 6) {
                    val t = i / 6.0 * 2 * PI + 0.4
                    p.pintar(d(32 + cos(t) * 24, 52 + sin(t) * 6, 2.2), 0xE8405A, liso = true)
                }
                p.pintar(d(30.0, 50.0, 2.0), 0xFFB030, liso = true)
            }
        }
        p
    }

    // ---- Espreita: tronco musgoso de folhas, braços longos, olhos que acendem; no bote, estica

    fun espreita(c: Paleta): (Pincel, Pose) -> Unit = { p, pose ->
        val fase = pose.passo * 2 * PI
        val a = pose.aviso
        val g = pose.golpe
        val agacha = a * 5
        val sub = sin(fase) * 1.0
        val escura = escuro(c.pele, 0.35)
        val folha = mistura(c.pele, c.ventre, 0.75)
        p.sombra(32.0, 60.0, 15.0, 3.5)
        for (lado in listOf(-1.0, 1.0)) {
            val lev = max(0.0, sin(fase) * lado) * 3
            p.pintar(cap(32 + lado * 6, 50.0 + agacha, 32 + lado * (9 + a * 4), 59.0 - lev, 4.6, 3.2), escura)
        }
        for (lado in listOf(-1.0, 1.0)) { // braços longos: caídos, para trás no aviso, esticados no bote
            val sx = 32 + lado * 10
            val sy = 32 + agacha + sub
            val hx = 32 + lado * lerp(lerp(19.0, 24.0, a), 12.0, g)
            val hy = lerp(lerp(55.0 + sin(fase + (if (lado < 0) 0.0 else PI)) * 2, 40.0, a), 22.0, g)
            p.pintar(cap(sx, sy, hx, hy, 3.8, 2.6), c.pele)
            garras(p, sx, sy, hx, hy, 8.0, c.detalhe, 3)
        }
        p.pintar(e(32.0, 40.0 + agacha + sub, 12.5 + a * 2, 16.0 - agacha * 0.6 + g * 3), c.pele)
        for (lado in listOf(-1.0, 1.0)) for (i in 0..4) { // a capa de folhas rasgadas pelos flancos
            val bx = 32 + lado * (9.0 + i % 2 * 2.5)
            val by = 29.0 + i * 5 + agacha + sub
            p.pintar(pol(bx, by - 2.6, bx, by + 2.6, bx + lado * (9.0 - i % 2 * 2), by + 7.0), if (i % 2 == 0) folha else escura)
        }
        val cab = 20.0 + agacha * 1.6 + sub - g * 2
        for (lado in listOf(-1.0, 1.0)) { // orelhas-folha
            p.pintar(pol(32 + lado * 6, cab - 2, 32 + lado * 17, cab - 12 + a * 3, 32 + lado * 9, cab + 4), folha)
        }
        p.pintar(e(32.0, cab, 9.5, 8.5), c.pele)
        for (lado in listOf(-1.0, 1.0)) {
            val raio = 3.0 + a * 1.8
            p.pintar(e(32 + lado * 4.6, cab - 0.5, raio, 2.0 + a * 1.4, lado * 0.45), c.olho, liso = true)
            if (a > 0) p.pintar(d(32 + lado * 4.6, cab - 0.5, 1.0), 0xFFFFE0, liso = true)
        }
        if (a > 0 || g > 0) {
            p.pintar(e(32.0, cab + 5.0, 5.0, 2.0 + 2.5 * max(a, g)), 0x1A0C10)
            dentes(p, 28.0, 36.0, cab + 5.0 - 1.8 - 2 * max(a, g), 2.8, 4, 1.0, c.detalhe)
        }
    }

    // ---- Chefe: brutamontes de chifres, ombreiras de espinho e o núcleo no peito que acende antes da rajada

    fun chefe(c: Paleta): (Pincel, Pose) -> Unit = { p, pose ->
        val fase = pose.passo * 2 * PI
        val a = pose.aviso
        val g = pose.golpe
        val sub = -abs(sin(fase)) * 1.2
        val escura = escuro(c.pele, 0.4)
        val osso = c.detalhe
        p.sombra(32.0, 60.5, 25.0, 4.0)
        for (lado in listOf(-1.0, 1.0)) {
            val lev = max(0.0, sin(fase) * lado) * 3
            p.pintar(cap(32 + lado * 10, 48.0, 32 + lado * 11, 59.0 - lev, 7.0, 6.0), escura)
            p.pintar(e(32 + lado * 11.5, 59.5 - lev, 7.0, 2.8), osso)
        }
        for (lado in listOf(-1.0, 1.0)) { // braços: caídos, abertos para cima no aviso, fechados para a frente no golpe
            val sx = 32 + lado * 19
            val sy = 31 + sub
            val hx = 32 + lado * lerp(lerp(25.0, 29.0, a), 14.0, g)
            val hy = lerp(lerp(51.0, 17.0, a), 47.0, g)
            p.pintar(cap(sx, sy, hx, hy, 7.5, 6.0), c.pele)
            for (k in -1..1) p.pintar(pol(hx + k * 4.0 - 2, hy - 3, hx + k * 4.0, hy - 9, hx + k * 4.0 + 2, hy - 3), osso)
            p.pintar(d(hx, hy, 6.4), mistura(c.pele, 0, 0.1))
        }
        p.pintar(e(32.0, 35.0 + sub, 19.0, 17.0), c.pele)
        for (k in 0..2) p.risco(20.0 + k * 0.0, 29.0 + k * 5 + sub, 28.0, 31.0 + k * 5 + sub, 1.8, escura) // costelas
        for (k in 0..2) p.risco(44.0, 29.0 + k * 5 + sub, 36.0, 31.0 + k * 5 + sub, 1.8, escura)
        val nucleo = mistura(0xFF8A20, 0xFFF8C0, a)
        p.pintar(d(32.0, 36.0 + sub, 7.5 + a * 2), mistura(escura, nucleo, 0.55), borda = true)
        p.pintar(d(32.0, 36.0 + sub, 4.5 + a * 2.5), nucleo, liso = true)
        if (a > 0) for (k in 0 until 8) {
            val t = k * PI / 4
            p.risco(32 + cos(t) * 10, 36.0 + sub + sin(t) * 10, 32 + cos(t) * (13 + 4 * a), 36.0 + sub + sin(t) * (13 + 4 * a), 1.6, 0xFFE070)
        }
        for (lado in listOf(-1.0, 1.0)) { // ombreiras com espinhos
            p.pintar(e(32 + lado * 19.0, 24.0 + sub, 9.5, 7.5), mistura(c.pele, osso, 0.15))
            for (k in 0..2) p.pintar(pol(32 + lado * (14.0 + k * 5), 20.0 + sub, 32 + lado * (16.0 + k * 5), 8.0 + sub + k * 2, 32 + lado * (18.0 + k * 5), 21.0 + sub), osso)
        }
        val cab = 15.0 + sub + g * 2
        for (lado in listOf(-1.0, 1.0)) { // chifres curvos
            p.pintar(cap(32 + lado * 7.0, cab - 2, 32 + lado * 14.0, cab - 6, 3.8, 3.0), osso)
            p.pintar(cap(32 + lado * 14.0, cab - 6, 32 + lado * 13.0, cab - 15, 3.0, 0.8), osso)
        }
        p.pintar(e(32.0, cab, 10.5, 9.0), c.pele)
        for (lado in listOf(-1.0, 1.0)) {
            p.pintar(e(32 + lado * 5.0, cab - 1.5, 3.4 + a, 1.9 + a * 0.8, lado * 0.4), mistura(c.olho, 0xFFFFFF, a * 0.5), liso = true)
            p.risco(32 + lado * 10.0, cab - 6.0, 32 + lado * 2.5, cab - 3.0, 2.2, escura)
        }
        val boca = 2.0 + 3.0 * max(a, g)
        p.pintar(e(32.0, cab + 5.0, 6.5, boca), 0x2A0610)
        dentes(p, 26.0, 38.0, cab + 5.0 - boca * 0.8, 2.6, 5)
        for (lado in listOf(-1.0, 1.0)) p.pintar(pol(32 + lado * 6.0, cab + 5.0 + boca * 0.5, 32 + lado * 8.0, cab + 5.0 + boca * 0.5, 32 + lado * 7.0, cab - 3.0 + boca), osso)
    }

    /** A bola de luz de um projétil: borda escura, miolo da [cor], núcleo claro e faíscas pontilhadas. Altura de peito, num sprite alto. */
    fun bolaDeLuz(cor: Int, nucleo: Int): Sprite {
        val p = Pincel()
        p.pintar(e(32.0, 34.0, 29.0, 17.0), cor, liso = true)
        for (i in p.pixels.indices) if ((i % 64 + i / 64) and 1 == 1) p.pixels[i] = 0 // as faíscas: só metade dos pixels da borda
        p.pintar(e(32.0, 34.0, 24.0, 14.0), escuro(cor, 0.55), liso = true)
        p.pintar(e(32.0, 34.0, 20.0, 11.5), cor, liso = true)
        p.pintar(e(32.0, 34.0, 12.0, 7.0), nucleo, liso = true)
        p.pintar(e(28.0, 31.0, 4.5, 2.5), 0xFFFFFF, liso = true)
        return p.sprite(0.5, 0.9)
    }
}
