package com.implacavel.alarme.jogo

import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A arte das armas na mão: existe, cada uma é diferente das outras e o contorno fecha. Com `JOGO_PNG=<pasta>`, grava a folha de contato. */
class ArmasVisuaisTest {
    private val dt = 1.0 / 30

    private fun mascara(a: Arma) = a.arte.pixels.map { it ushr 24 > 127 }

    @Test fun todaArmaTemArteGrandeComBocaDentroDaImagem() {
        ARMAS.forEach {
            assertEquals(it.id, SpritesDeArmas.TAM * SpritesDeArmas.TAM, it.arte.pixels.size)
            assertTrue("${it.id}: boca fora da imagem", it.arte.bocaX in 0f..1f && it.arte.bocaY in 0f..1f)
            val cheio = mascara(it).count { c -> c }
            assertTrue("${it.id}: desenho vazio ou enchendo a imagem ($cheio)", cheio in 9_000..70_000)
        }
    }

    @Test fun aMaoELuvaDeCouroClaroComDedosSeparadosEnaoACinzaDeAntes() {
        for (a in ARMAS) {
            val px = a.arte.pixels
            // couro claro: vermelho bem acima do verde e este acima do azul; a luva de antes era (96, 84, 70)
            val couro = px.count { it ushr 24 > 200 && ((it shr 16) and 255) in 150..235 && ((it shr 8) and 255) in 90..190 && ((it shr 16) and 255) - ((it shr 8) and 255) > 35 && ((it shr 8) and 255) - (it and 255) > 25 }
            assertTrue("${a.id}: pouco couro claro ($couro): a mão sumiu ou voltou à garra", couro >= 3_000)
            // dedos separados: numa linha, uma faixa curta (até 8 px) de contorno escuro entre dois trechos de couro claro; o contorno de fora não tem couro claro dos dois lados
            fun claro(i: Int) = px[i] ushr 24 > 200 && ((px[i] shr 16) and 255) > 150 && ((px[i] shr 16) and 255) - ((px[i] shr 8) and 255) > 35
            fun escuro(i: Int) = px[i] ushr 24 > 200 && ((px[i] shr 16) and 255) < 130
            var fendas = 0
            for (y in 0 until SpritesDeArmas.TAM) {
                var x = 0
                while (x < SpritesDeArmas.TAM) {
                    val i = y * SpritesDeArmas.TAM + x
                    if (!claro(i)) { x++; continue }
                    var f = x + 1
                    while (f < SpritesDeArmas.TAM && escuro(y * SpritesDeArmas.TAM + f)) f++
                    if (f in x + 2..x + 9 && f < SpritesDeArmas.TAM && claro(y * SpritesDeArmas.TAM + f)) fendas++
                    x = f
                }
            }
            assertTrue("${a.id}: dedos sem fenda entre eles ($fendas)", fendas >= 40)
        }
    }

    @Test fun cadaArmaTemSilhuetaPropria() {
        for (a in ARMAS) for (b in ARMAS) if (a.id < b.id) {
            val ma = mascara(a)
            val mb = mascara(b)
            val dif = ma.indices.count { ma[it] != mb[it] }
            val uniao = ma.indices.count { ma[it] || mb[it] }
            assertTrue("${a.id} e ${b.id} têm silhuetas parecidas (${dif * 100 / uniao}% de diferença)", dif * 100 / uniao >= 15)
        }
    }

    @Test fun cadaArmaTemSeuFormatoDeClaraoELancaChamasNaoTem() {
        val formas = ARMAS.filter { it.id != "lanca-chamas" }.map { a -> a.id to a.arte.flashes.map { it.contentHashCode() } }
        ARMAS.filter { it.id != "lanca-chamas" }.forEach { assertEquals("${it.id}: 3 quadros", 3, it.arte.flashes.size) }
        assertEquals("os clarões são todos diferentes entre as armas", formas.size, formas.map { it.second }.toSet().size)
        assertTrue("o lança-chamas desenha o jato na tela, sem clarão de bala", LANCA_CHAMAS.arte.flashes.isEmpty())
    }

    @Test fun arpaoEMorteiroFicamSemProjetilAteRecarregar() {
        for (arma in listOf(ARPAO, MORTEIRO)) {
            assertTrue("${arma.id}: arte sem o projétil", arma.arte.vazia != null && !arma.arte.vazia.contentEquals(arma.arte.pixels))
            val p = Partida(Mapa.carregar("exemplo"), 1000, Dificuldade.NORMAL, 2).also { it.jogador.vida = 1e9; it.receber(arma); it.passo(1.0, Entrada()) }
            assertTrue("pronta: com o projétil", SpritesDeArmas.pose(p).carregada)
            p.passo(dt, Entrada(atirar = true))
            assertFalse("${arma.id}: logo depois do tiro, sem o projétil", SpritesDeArmas.pose(p).carregada)
            repeat(40) { p.passo(dt, Entrada()) }
            assertTrue("${arma.id}: recarregada", SpritesDeArmas.pose(p).carregada)
        }
        assertNull(PISTOLA.arte.vazia)
    }

    @Test fun raioDesenhaOArcoPelosBichosAtingidosEApagaEm02Segundos() {
        val p = Partida(Mapa.carregar("exemplo"), 1000, Dificuldade.NORMAL, 2).also { it.jogador.vida = 1e9; it.jogador.angulo = 0.0; it.receber(RAIO); it.passo(1.0, Entrada()) }
        listOf(3.0 to 0.0, 4.5 to 0.9, 5.5 to -0.8, 7.0 to 0.3).forEach { (dx, dy) -> p.bichos += Bicho(RASTEJO, p.jogador.x + dx, p.jogador.y + dy).also { it.vida = 99 } }
        p.passo(dt, Entrada(atirar = true))
        val arco = p.efeitos.relampago
        assertTrue(arco.vivo)
        assertEquals("o cano e os 4 bichos", 5, arco.n)
        assertEquals(p.jogador.x, arco.x[0], 1e-9)
        val tela = FloatArray(2)
        assertTrue(Render.paraTela(p.jogador, arco.x[1], arco.y[1], 0.45, 800f, 400f, tela))
        assertEquals("o primeiro bicho está na mira, no meio da tela", 400f, tela[0], 1f)
        assertFalse("atrás de quem olha não projeta", Render.paraTela(p.jogador, p.jogador.x - 3, p.jogador.y, 0.45, 800f, 400f, tela))
        repeat(8) { p.passo(dt, Entrada()) }
        assertFalse("apagou", arco.vivo)
    }

    /** Com `JOGO_PNG`, uma cena por arma (o render do núcleo com os efeitos, e a arma por cima como a tela faz) para ver se o tiro é bonito. */
    @Test fun cenasDeTiro() {
        val pasta = System.getenv("JOGO_PNG") ?: return
        File(pasta).mkdirs()
        val w = 320
        val h = 180
        val escala = 4
        for (arma in ARMAS) {
            val p = Partida(Mapa.carregar("exemplo"), 1000, Dificuldade.NORMAL, 2)
            p.jogador.vida = 1e9
            p.jogador.angulo = 0.0
            p.receber(arma)
            p.passo(1.0, Entrada())
            listOf(3.0 to 0.0, 4.5 to 0.9, 5.5 to -0.8, 7.0 to 0.3).forEach { (dx, dy) -> p.bichos += Bicho(RASTEJO, p.jogador.x + dx, p.jogador.y + dy).also { it.vida = 99 } }
            val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
            val pixels = IntArray(w * h)
            repeat(if (arma.intervalo < 0.2) 7 else 4) { p.passo(dt, Entrada(atirar = true)) }
            if (arma.id == "morteiro") repeat(10) { p.passo(dt, Entrada()) }
            Render(executor).renderizar(pixels, w, h, p)
            executor.shutdownNow()
            val quadro = BufferedImage(w * escala, h * escala, BufferedImage.TYPE_INT_ARGB)
            for (y in 0 until h * escala) for (x in 0 until w * escala) quadro.setRGB(x, y, pixels[y / escala * w + x / escala])
            val pose = SpritesDeArmas.pose(p)
            val tam = h * escala * 66 / 100
            val x0 = (w * escala * 0.57).toInt() - (pose.arma.arte.bocaX * tam).toInt() + (pose.dx * tam).toInt()
            val y0 = h * escala - (tam * 0.99).toInt() + (pose.dy * tam).toInt()
            val arte = pose.arma.arte
            for (y in 0 until tam) for (x in 0 until tam) {
                val c = arte.pixels[(y * SpritesDeArmas.TAM / tam) * SpritesDeArmas.TAM + x * SpritesDeArmas.TAM / tam]
                val xx = x0 + x
                val yy = y0 + y
                if (c ushr 24 > 127 && xx in 0 until w * escala && yy in 0 until h * escala) quadro.setRGB(xx, yy, c or (0xFF shl 24))
            }
            ImageIO.write(quadro, "png", File(pasta, "cena-${arma.id}.png"))
        }
    }

    @Test fun folhaDeContato() {
        val pasta = System.getenv("JOGO_PNG") ?: return
        File(pasta).mkdirs()
        val t = SpritesDeArmas.TAM
        val folha = BufferedImage(t * 4, t * 2, BufferedImage.TYPE_INT_ARGB)
        ARMAS.forEachIndexed { i, a ->
            val x0 = i % 4 * t
            val y0 = i / 4 * t
            for (y in 0 until t) for (x in 0 until t) {
                val fundo = 0xFF000000.toInt() or ((30 + y / 6) shl 16) or ((50 + y / 5) shl 8) or (40 + y / 8)
                val c = a.arte.pixels[y * t + x]
                val al = (c ushr 24) / 255.0
                val m = { s: Int -> (((c shr s) and 255) * al + ((fundo shr s) and 255) * (1 - al)).toInt() }
                folha.setRGB(x0 + x, y0 + y, 0xFF000000.toInt() or (m(16) shl 16) or (m(8) shl 8) or m(0))
            }
        }
        ImageIO.write(folha, "png", File(pasta, "armas.png"))
        ARMAS.forEachIndexed { i, a ->
            val grande = BufferedImage(t * 2, t * 2, BufferedImage.TYPE_INT_ARGB)
            val g = grande.createGraphics()
            g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            g.drawImage(folha.getSubimage(i % 4 * t, i / 4 * t, t, t), 0, 0, t * 2, t * 2, null)
            g.dispose()
            ImageIO.write(grande, "png", File(pasta, "${a.id}.png"))
        }
    }
}
