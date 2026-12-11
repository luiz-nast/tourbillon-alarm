package com.implacavel.alarme.jogo

import com.implacavel.alarme.jogo.Pintura.T
import com.implacavel.alarme.jogo.Pintura.cor
import com.implacavel.alarme.jogo.Pintura.mancha
import com.implacavel.alarme.jogo.Pintura.ruido
import com.implacavel.alarme.jogo.Pintura.suave
import com.implacavel.alarme.jogo.Pintura.textura
import com.implacavel.alarme.jogo.Pintura.tom
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * As paredes, os pisos e o céu do tema Fornalha: basalto, obsidiana com veios, ferro de forja, madeira de mina, lava e crosta.
 * Paleta de 8 cores: preto de obsidiana, basalto roxo-cinza, cinza de cinza, ferrugem, vermelho de brasa, laranja de magma,
 * amarelo de magma quente e o enxofre. Os pixels que **brilham** (lava, veios, brasas) levam o alfa [Render.BRASA]: o render
 * os pinta sem luz nem névoa, então no escuro só o fogo se vê de longe. Entram em [Paredes] e [Pisos] pelo nome.
 */
object TexturasDeFornalha {
    private fun brasa(r: Int, g: Int, b: Int) = cor(r, g, b, Render.BRASA)

    /** O fogo em [t] (0 = vermelho fundo, 1 = amarelo quente). */
    private fun fogo(t: Double): Int = t.coerceIn(0.0, 1.0).let { brasa((255 - (1 - it) * 70).toInt(), (70 + it * 170).toInt(), (10 + it * it * 90).toInt()) }

    /** Distância às duas sementes mais perto numa grade de [n] x [n] sementes que dá a volta em [T] (ladrilha): [borda] vale 0 em cima da divisa entre duas placas. */
    private class Placas(val borda: Double, val id: Int)

    private fun placas(x: Int, y: Int, n: Int, sal: Int): Placas {
        val c = T / n
        var f1 = Double.MAX_VALUE
        var f2 = Double.MAX_VALUE
        var id = 0
        for (dy in -1..1) for (dx in -1..1) {
            val gx = x / c + dx
            val gy = y / c + dy
            val wx = gx.mod(n)
            val wy = gy.mod(n)
            val d = hypot(x - (gx * c + c / 2.0 + ruido(wx, wy, c * 3 / 10, sal)), y - (gy * c + c / 2.0 + ruido(wx, wy, c * 3 / 10, sal + 1)))
            if (d < f1) { f2 = f1; f1 = d; id = wy * n + wx } else if (d < f2) f2 = d
        }
        return Placas(f2 - f1, id)
    }

    private fun pedra(base: Int, x: Int, y: Int) = tom(base, suave(x, y, 32, 12, 1) + suave(x, y, 8, 7, 2) + ruido(x, y, 6))

    // ---- pisos

    private val BASALTO = cor(58, 44, 52)

    /** Basalto quente: placas rachadas com veios de brasa nas juntas (uma em cada três placas) e seixos. */
    private fun basalto(x: Int, y: Int): Int {
        val seixo = mancha(x, y, 16, 3)
        val placa = placas(x, y, 4, 61)
        val veio = placa.borda < 1.6 && placa.id % 3 == 0
        return when {
            veio -> brasa(150 + suave(x, y, 16, 30, 5) / 2, 50, 16) // brasa funda: vermelho escuro, para a lava seguir sendo a única coisa laranja do chão
            placa.borda < 2.6 -> cor(26, 18, 24)
            seixo > 60 -> pedra(cor(86, 68, 74), x, y).let { tom(it, seixo / 12 - 12) }
            else -> pedra(BASALTO, x, y)
        }
    }

    private fun cinza(x: Int, y: Int): Int {
        val laje = ruido(x / 32, y / 32, 14, 6)
        val junta = x % 32 < 1 || y % 32 < 1
        return if (junta) (if (ruido(x / 32, y / 32, 100, 7) > 0) brasa(130, 44, 14) else cor(52, 36, 40)) else tom(cor(112, 98, 100), laje + suave(x, y, 16, 10, 2) + ruido(x, y, 6) - (if (mancha(x, y, 16, 8) > 150) 18 else 0))
    }

    /** A beira da lava: basalto chamuscado, partido em placas por rachaduras que brilham. */
    private fun margem(x: Int, y: Int): Int {
        val p = placas(x, y, 8, 11)
        return when {
            p.borda < 2.2 -> fogo(0.25 + suave(x, y, 16, 50, 3) / 200.0)
            p.borda < 5 -> tom(cor(86, 36, 28), ruido(x, y, 8))
            else -> pedra(cor(40, 34, 42), x, y).let { tom(it, p.id % 5 * 3 - 6) }
        }
    }

    /** A lava: poças de fogo vivo com placas escuras de crosta boiando (só o fogo brilha). */
    private fun magma(x: Int, y: Int): Int {
        val ondas = suave(x, y, 64, 100, 5) + suave(x, y, 32, 55, 6)
        val p = placas(x, y, 4, 3)
        if (ondas > 25 && p.borda > 3) {
            val quase = p.borda < 7
            return if (quase) tom(cor(120, 44, 22), ruido(x, y, 10)) else tom(cor(50, 22, 22), suave(x, y, 16, 9, 7) + ruido(x, y, 7))
        }
        return fogo(0.45 + suave(x, y, 16, 55, 9) / 130.0 + suave(x, y, 8, 30, 10) / 150.0 + ruido(x, y, 12) / 110.0)
    }

    /** A crosta da ponte: lajes escuras de borda queimada, com fios de brasa nas juntas ([calor] aumenta o brilho até a hora de rachar). */
    private fun crosta(x: Int, y: Int, calor: Double): Int {
        val p = placas(x, y, 4, 21)
        val fio = 1.6 + calor * 5.5
        return when {
            p.borda < fio -> fogo(0.3 + calor * 0.6 + suave(x, y, 16, 40, 2) / 200.0)
            p.borda < fio + 3.5 -> tom(cor(110 + (calor * 80).toInt(), 48, 28), ruido(x, y, 8))
            else -> tom(cor(70 + (calor * 40).toInt(), 56, 58), suave(x, y, 32, 12, 4) + suave(x, y, 8, 8, 5) + ruido(x, y, 7) + p.id % 4 * 4 - 6)
        }
    }

    /** A passarela de grade de ferro sobre a lava: barras escuras e vãos por onde se vê o fogo de baixo. */
    private fun passarela(x: Int, y: Int): Int {
        val bx = x % 16
        val by = y % 16
        val barra = bx < 5 || by < 5
        if (!barra) return fogo(0.35 + suave(x, y, 16, 60, 8) / 160.0 + ruido(x, y, 8) / 100.0)
        val luz = if (bx == 0 || by == 0) 22 else if (bx == 4 || by == 4) -26 else 0
        val rebite = (bx in 1..3 && by in 1..3) && (bx + by) % 2 == 0
        return tom(cor(78, 80, 92), luz + ruido(x, y, 7) + (if (rebite) 22 else 0))
    }

    private fun terraDaMina(x: Int, y: Int): Int {
        val seixo = mancha(x, y, 16, 9)
        val n = suave(x, y, 32, 12, 1) + suave(x, y, 8, 8, 2) + ruido(x, y, 8)
        return if (seixo > 90) cor(98 + seixo / 12 + n / 2, 92 + seixo / 14 + n / 2, 92 + n / 2) else cor(82 + n, 64 + n, 52 + n)
    }

    /** Os trilhos correm no sentido do x: dormentes a cada 32 pontos e dois trilhos de aço. */
    private fun trilhoH(x: Int, y: Int): Int {
        val trilho = y in 36..41 || y in 86..91
        val dormente = x % 32 in 6..21 && y in 26..101
        return when {
            trilho -> tom(cor(150, 150, 160), (if (y == 36 || y == 86) 26 else if (y == 41 || y == 91) -34 else 0) + ruido(x, y, 7))
            dormente -> tom(cor(104, 70, 44), (if (x % 32 == 6) 14 else 0) + (sin(y * 0.4 + x / 32 * 2.0) * 6).toInt() + ruido(x, y, 7))
            else -> terraDaMina(x, y)
        }
    }

    private fun laje(base: Int, x: Int, y: Int, lado: Int): Int {
        val lx = x % lado
        val ly = y % lado
        val peca = ruido(x / lado, y / lado, 10, 5)
        val bisel = if (lx < 2 || ly < 2) 18 else if (lx >= lado - 2 || ly >= lado - 2) -22 else 0
        return tom(base, peca + bisel + suave(x, y, 16, 8, 2) + ruido(x, y, 5))
    }

    /** O chão de ferro da fundição: chapas parafusadas com fuligem e uma fresta de brasa embaixo de algumas. */
    private fun lajeDaForja(x: Int, y: Int): Int {
        val lx = x % 64
        val ly = y % 64
        val rebite = listOf(6, 57).any { cx -> listOf(6, 57).any { cy -> hypot((lx - cx).toDouble(), (ly - cy).toDouble()) < 2.6 } }
        val fresta = ruido(x / 64, y / 64, 100, 31) > 55 && lx in 20..43 && ly in 28..31
        return when {
            fresta -> fogo(0.35 + ruido(x, y, 20) / 100.0)
            rebite -> tom(cor(120, 110, 106), 14 - ((lx % 12) + (ly % 12)) / 3)
            else -> laje(cor(74, 66, 66), x, y, 64).let { tom(it, -max(0, mancha(x, y, 32, 7) / 12)) }
        }
    }

    /** O chão do templo: lajes de obsidiana polida, com um pequeno losango de brasa no centro de cada uma e um brilho em diagonal. */
    private fun lajeDoTemplo(x: Int, y: Int): Int {
        val lx = x % 64 - 32
        val ly = y % 64 - 32
        val losango = abs(lx) + abs(ly) < 4
        val junta = x % 64 < 2 || y % 64 < 2
        return when {
            losango -> fogo(0.4 + sin((x + y) * 0.12) * 0.25)
            junta -> cor(10, 8, 14)
            else -> laje(cor(30, 26, 40), x, y, 64).let { tom(it, if ((x + y) % 96 < 6) 26 else 0) }
        }
    }

    private fun tetoDeRocha(x: Int, y: Int): Int {
        val estalactite = mancha(x, y, 32, 14)
        return tom(cor(52, 44, 46), suave(x, y, 32, 14, 3) + suave(x, y, 8, 8, 4) + ruido(x, y, 6) - estalactite / 10)
    }

    private fun tetoDeFerro(x: Int, y: Int): Int {
        val viga = x % 64 < 8 || y % 64 < 8
        val n = ruido(x, y, 6) + suave(x, y, 16, 8, 2)
        return if (viga) tom(cor(56, 48, 50), n + (if (x % 64 < 2 || y % 64 < 2) 14 else 0)) else tom(cor(34, 28, 30), n - (if (mancha(x, y, 16, 3) > 170) 12 else 0))
    }

    private fun tetoDeObsidiana(x: Int, y: Int): Int {
        val viga = x % 64 < 6 || y % 64 < 6
        val ponto = ruido(x, y, 100, 14) > 250
        return if (ponto) brasa(255, 140, 50) else if (viga) tom(cor(40, 34, 52), ruido(x, y, 6) + (if (x % 64 < 1 || y % 64 < 1) 16 else 0)) else tom(cor(22, 17, 30), suave(x, y, 32, 12, 1) + suave(x, y, 8, 8, 2) + ruido(x, y, 7))
    }

    /** Chão chamuscado com crostas de enxofre amarelo: o campo de gêiseres. */
    private fun enxofre(x: Int, y: Int): Int {
        val m = suave(x, y, 64, 100, 5) + suave(x, y, 16, 50, 6) + suave(x, y, 4, 20, 7)
        return when {
            m > 70 -> tom(cor(226, 204, 70), ruido(x, y, 12) + (m - 70) / 6 - 8)
            m > 40 -> tom(cor(150, 124, 48), ruido(x, y, 10))
            else -> pedra(cor(54, 46, 50), x, y)
        }
    }

    // ---- paredes

    /** Colunas de basalto: prismas verticais de larguras diferentes, claros à esquerda e escuros à direita, com fraturas e uma fresta de brasa de vez em quando. */
    private fun basaltoColunar(x: Int, y: Int): Int {
        val larg = 18
        val k = (x + ruido(y / 32, 0, 4, 2)).mod(T)
        val col = k / larg
        val xd = k % larg
        val fratura = (y + ruido(col, 1, 30, 3) + 40).mod(64) < 2
        val tomDaColuna = ruido(col, 0, 14, 7)
        val luz = if (xd < 3) 18 else if (xd > larg - 4) -24 else 0
        val brasaNaFresta = ruido(col, y / 64, 100, 9) > 88 && xd in larg / 2 - 1..larg / 2 && (y % 64 in 10..50)
        return when {
            brasaNaFresta -> fogo(0.3 + (y % 64) / 120.0)
            xd == 0 || fratura -> cor(24, 20, 28)
            else -> tom(cor(82, 62, 68), tomDaColuna + luz + ruido(x, y, 7) + suave(x, y, 16, 8, 2))
        }
    }

    /** Obsidiana: vidro negro com reflexos em diagonal e veios de lava que brilham. */
    private fun obsidiana(x: Int, y: Int): Int {
        val p = placas(x, y, 2, 15)
        val brilho = if ((x + y * 2) % 128 < 7) 22 else if ((x * 2 - y) % 96 in 0..3) 14 else 0
        return when {
            p.borda < 1.0 && suave(x, y, 16, 50, 4) > 0 -> fogo(0.5 + suave(x, y, 16, 50, 4) / 160.0) // o veio só acende em trechos: a parede toda acesa vira ruído
            p.borda < 2.5 -> tom(cor(90, 30, 24), ruido(x, y, 8))
            else -> tom(cor(26, 21, 36), brilho + p.id % 4 * 3 + suave(x, y, 32, 8, 1) + ruido(x, y, 4))
        }
    }

    /** A parede de obsidiana rachada que esconde o segredo: a mesma parede com uma fenda de cima a baixo e um fio de luz dentro. */
    private fun obsidianaRachada(x: Int, y: Int): Int {
        val fenda = abs(x - (64 + (sin(y * 2 * PI / T) * 18).toInt() + (sin(y * 6 * PI / T) * 4).toInt())).toDouble()
        return when {
            fenda < 1.5 -> brasa(255, 226, 140)
            fenda < 3.5 -> fogo(0.45)
            fenda < 6 -> cor(12, 8, 14)
            else -> obsidiana(x, y)
        }
    }

    /** Chapa ondulada da galpão da forja: ondas verticais de 16 pontos, ferrugem, fuligem no alto e uma fileira de rebites. */
    private fun chapa(x: Int, y: Int): Int {
        val onda = (sin(x * 2 * PI / 16) * 16).toInt()
        val rebite = y % 64 in 5..7 && x % 16 in 6..9
        val ferrugem = max(0, suave(x, y, 16, 50, 3) - 12) + max(0, mancha(x, y, 32, 4) / 8 - 6)
        val fuligem = (64 - y % 64) / 5
        return if (rebite) tom(cor(150, 140, 132), 6 - ruido(x, y, 8) / 2) else cor(104 + onda + ferrugem - fuligem + ruido(x, y, 7), 94 + onda - ferrugem / 2 - fuligem + ruido(x, y, 7), 92 + onda - ferrugem - fuligem + ruido(x, y, 7))
    }

    private fun tijoloDaForja(x: Int, y: Int): Int {
        val fila = y / 16
        val xd = (x + if (fila % 2 == 0) 0 else 16) % 32
        val yd = y % 16
        if (xd < 2 || yd < 2) return cor(32 + ruido(x, y, 4), 28 + ruido(x, y, 4), 30)
        val peca = ruido((x + if (fila % 2 == 0) 0 else 16) / 32, fila, 14, 5)
        val fuligem = suave(x, y, 32, 14, 4) - 4
        return tom(cor(98, 52, 42), peca + fuligem + ruido(x, y, 8) + (if (yd < 4) 12 else if (yd > 12) -14 else 0) - (if (mancha(x, y, 16, 9) > 190) 20 else 0))
    }

    /** Escora de mina: pilares e travessa de madeira escura no meio de rocha. */
    private fun escora(x: Int, y: Int): Int {
        val pilar = x in 10..30 || x in 98..118
        val travessa = y in 18..44
        val veio = (sin(y * 0.18 + (x / 8) * 2.1) * 6).toInt()
        return when {
            pilar && !travessa -> if (x == 10 || x == 30 || x == 98 || x == 118) cor(34, 22, 16) else tom(cor(104, 70, 44), veio + ruido(x, y / 5, 9) - (if (x in 24..30 || x in 112..118) 14 else 0))
            travessa -> if (y == 18 || y == 44) cor(34, 22, 16) else tom(cor(124, 84, 50), veio + ruido(x / 6, y, 9) + (if (y < 24) 10 else 0))
            else -> pedra(cor(58, 52, 54), x, y).let { tom(it, -max(0, mancha(x, y, 16, 3) / 8)) }
        }
    }

    private fun portaoDeFerro(x: Int, y: Int): Int {
        val borda = minOf(x, 127 - x, y, 127 - y)
        val barra = x % 20 in 8..13
        val travessa = y in 30..38 || y in 88..96
        val rebite = x % 20 in 9..12 && (y in 32..36 || y in 90..94)
        val fresta = !barra && !travessa && borda > 5
        return when {
            borda < 6 -> tom(cor(70, 64, 68), if (borda < 2) -20 else 10)
            fresta -> cor(24, 16, 18)
            rebite -> cor(170, 160, 150)
            else -> tom(cor(88, 80, 82), ruido(x, y, 8) + (if (x % 20 < 10) 10 else -10) - suave(x, y, 16, 20, 3).coerceAtLeast(0))
        }
    }

    private fun portaDoTemplo(x: Int, y: Int): Int {
        val borda = minOf(x, 127 - x, y, 127 - y)
        val d = hypot(x - 63.5, y - 58.0)
        val anel = abs(d - 28) < 2 || abs(d - 12) < 1.6
        val raio = abs(x - 64) < 2 && abs(y - 58) in 12..28 || abs(y - 58) < 2 && abs(x - 64) in 12..28
        return when {
            anel || raio -> fogo(0.45 + sin(d * 0.3) * 0.2)
            borda < 7 -> tom(cor(54, 46, 70), if (borda < 2) -24 else 6)
            else -> tom(cor(22, 18, 30), ruido(x, y, 4) + (if ((x + y) % 80 < 5) 14 else 0))
        }
    }

    /** A corrente baixa entre postes (altura 0,5 mostra só o meio de cima da textura): um poste em cada ponta e três elos pendurados. */
    private fun corrente(x: Int, y: Int): Int {
        if (x < 10 || x > 117) return tom(cor(96, 92, 100), (if (x in 2..3 || x in 124..125) 20 else if (x in 7..9 || x in 118..119) -24 else 0) + ruido(x, y, 6))
        val topo = 14 + ((1 - ((x - 64) / 54.0).pow(2)) * 26).toInt() // a curva da corrente
        val elo = abs(y - topo) < 5 && ((x / 5 + (if (y > topo) 1 else 0)) % 2 == 0 || abs(y - topo) < 3)
        return if (elo) tom(cor(150, 146, 156), (if (y < topo) 18 else -22) + ruido(x, y, 6)) else tom(cor(30, 26, 34), ruido(x, y, 4) + (if (y > 56) -10 else 0))
    }

    // ---- o céu

    /**
     * O panorama do céu de [Tema.CEU_L] x [Tema.CEU_A]: névoa de cinza quente subindo do horizonte, uma cordilheira em volta e, ao norte
     * (x = 384), o vulcão que pulsa com a fumaça. O [acesso] (0 a 1) é o brilho da cratera: o [ceuAceso] é o mesmo céu em 1. O panorama
     * é esticado cinco vezes na horizontal pela tela, então os desenhos são estreitos e altos.
     */
    private fun ceu(x: Int, y: Int, acesso: Double): Int {
        val t = y / (Tema.CEU_A - 1.0) // 0 zênite, 1 horizonte
        val k = 2 * PI * x / Tema.CEU_L
        val horizonte = Tema.CEU_A - 1
        // O fundo: roxo-vinho no alto e brasa no horizonte, riscado por faixas de cinza
        val faixas = sin(k * 4 + y * 0.11) + sin(k * 9 - y * 0.07 + 2) * 0.7 + ruido(x / 3, y / 2, 40, 5) / 40.0
        val fumo = ((faixas - 0.2) * 0.8).coerceIn(0.0, 1.0) * (0.35 + t * 0.5)
        var r = 28 + 150 * t.pow(2.6) + 40 * acesso * t.pow(3.0)
        var g = 10 + 52 * t.pow(2.8)
        var b = 22 + 16 * t.pow(2.0) - 10 * t.pow(4.0)
        r = r * (1 - fumo * 0.55) + 30 * fumo; g = g * (1 - fumo * 0.5) + 14 * fumo; b = b * (1 - fumo * 0.4) + 26 * fumo
        // A cordilheira: sempre mais baixa que o vulcão, com a borda iluminada por baixo
        val serra = 11 + 9 * sin(k * 5 + 1) + 6 * sin(k * 11) + 4 * sin(k * 23 + 2) + ruido(x / 2, 0, 3, 8)
        val dx = (x - VULCAO_X + Tema.CEU_L / 2).mod(Tema.CEU_L) - Tema.CEU_L / 2
        val cone = if (abs(dx) < LARGURA_DO_CONE) ALTURA_DO_CONE * (1 - abs(dx) / LARGURA_DO_CONE).pow(1.7) else 0.0
        val fundoDaCratera = if (abs(dx) < 5) 7.0 else 0.0
        val topo = max(serra, cone - fundoDaCratera + ruido(x, 1, 1, 4))
        val altura = horizonte - y
        if (altura < topo) {
            val rasgo = topo - altura // quanto abaixo do contorno da montanha
            val flanco = abs(dx) < LARGURA_DO_CONE * 0.85 && cone > serra
            val meandro = sin(rasgo * 0.07 + dx * 0.5) * 0.8
            val rio = flanco && rasgo > 1.5 && (abs(dx) + meandro + 70) % 7.0 < 2.3 // escorridos de lava que descem da boca, mais vermelhos quanto mais longe dela
            val cratera = abs(dx) < 6 && rasgo < 9 && cone > serra
            return when {
                cratera -> cor(255, (120 + 40 * rasgo / 9 + 90 * acesso).toInt().coerceAtMost(255), (30 + 80 * acesso * acesso).toInt())
                rio -> (altura / ALTURA_DO_CONE).coerceIn(0.0, 1.0).let { q -> cor((205 + 50 * q + 30 * acesso).toInt(), (50 + 130 * q * q + 40 * acesso).toInt(), (16 + 40 * q * q).toInt()) }
                rasgo < 1.6 -> cor((120 + 90 * acesso).toInt(), (44 + 40 * acesso).toInt(), 24) // o contorno aceso
                else -> cor(30 + ruido(x, y, 3) + rasgo.toInt() / 5 + (if (flanco) 8 else 0), 16 + ruido(x, y, 3, 1), 20 + ruido(x, y, 3, 2))
            }
        }
        // A pluma de fumaça do vulcão: sobe da cratera, se alarga e entorta com o vento, acesa por baixo
        val centro = abs(dx - sin(y * 0.09) * (14 - 14 * t) - (1 - t) * 18)
        val largura = 7 + (1 - t) * 22
        if (centro < largura && altura > ALTURA_DO_CONE - 6) {
            val denso = (1 - centro / largura).pow(0.7) * (0.6 + suave(x * 2, y * 2, 16, 40, 7) / 200.0)
            val luzDaBoca = (1 - (altura - ALTURA_DO_CONE) / 60.0).coerceIn(0.0, 1.0) * (0.5 + acesso)
            return cor(((r * (1 - denso) + (40 + 150 * luzDaBoca * denso) * denso)).toInt(), ((g * (1 - denso) + (20 + 70 * luzDaBoca) * denso)).toInt(), ((b * (1 - denso) + 26 * denso)).toInt())
        }
        return cor(r.toInt(), g.toInt(), b.toInt())
    }

    fun ceu(x: Int, y: Int) = ceu(x, y, 0.0)

    fun ceuAceso(x: Int, y: Int) = ceu(x, y, 1.0)

    /** Onde o vulcão fica no panorama (o norte do mapa: o ângulo -90 graus) e o tamanho do cone, em pontos do panorama. */
    private const val VULCAO_X = Tema.CEU_L * 3 / 4
    private const val LARGURA_DO_CONE = 62.0
    private const val ALTURA_DO_CONE = 78.0

    val paredes: Map<String, IntArray> = mapOf(
        "basalto" to textura(::basaltoColunar),
        "obsidiana" to textura(::obsidiana),
        "obsidiana-rachada" to textura(::obsidianaRachada),
        "chapa-forja" to textura(::chapa),
        "tijolo-forja" to textura(::tijoloDaForja),
        "escora-mina" to textura(::escora),
        "portao-ferro" to textura(::portaoDeFerro),
        "porta-obsidiana" to textura(::portaDoTemplo),
        "corrente" to textura(::corrente),
    )

    val pisos: Map<String, IntArray> = mapOf(
        "basalto-chao" to textura(::basalto),
        "cinza" to textura(::cinza),
        "margem" to textura(::margem),
        "magma" to textura(::magma),
        "crosta" to textura { x, y -> crosta(x, y, 0.0) },
        "crosta-quente" to textura { x, y -> crosta(x, y, 1.0) },
        "passarela" to textura(::passarela),
        "terra-mina" to textura(::terraDaMina),
        "trilho-h" to textura(::trilhoH),
        "trilho-v" to textura { x, y -> trilhoH(y, x) },
        "laje-forja" to textura(::lajeDaForja),
        "laje-obsidiana" to textura(::lajeDoTemplo),
        "teto-rocha" to textura(::tetoDeRocha),
        "teto-ferro" to textura(::tetoDeFerro),
        "teto-obsidiana" to textura(::tetoDeObsidiana),
        "enxofre" to textura(::enxofre),
    )
}
