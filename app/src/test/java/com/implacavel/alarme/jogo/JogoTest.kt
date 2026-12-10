package com.implacavel.alarme.jogo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** O motor do jogo (jogo/): raios, colisão, inimigos, tiro, mortes, dificuldade e o tempo do desenho. */
class JogoTest {
    private val corredor = Mapa(
        listOf(
            "#########",
            "#J......#",
            "#########",
        ),
    )
    private val comParede = Mapa(
        listOf(
            "#########",
            "#J..#...#",
            "#########",
        ),
    )
    private val anel = Mapa(
        listOf(
            "#######",
            "#J....#",
            "#.###.#",
            "#.###.#",
            "#.....#",
            "#######",
        ),
    )
    private val sala = Mapa(
        listOf(
            "#######",
            "#J....#",
            "#.....#",
            "#######",
        ),
    )

    private fun rodar(jogo: Jogo, segundos: Double, entrada: Entrada = Entrada(), dt: Double = 1.0 / 30, aCada: (Estado) -> Unit = {}) {
        repeat((segundos / dt).toInt()) { aCada(jogo.passo(dt, entrada)) }
    }

    @Test fun mapaPadraoEstaBemFormado() {
        val m = Mapa.PADRAO
        assertEquals(24, m.largura)
        assertTrue(m.nascimentos.size >= 6)
        assertTrue(m.livre(m.inicio.x, m.inicio.y))
        val campo = m.distancias(m.inicio.x.toInt(), m.inicio.y.toInt())
        m.nascimentos.forEach { assertTrue("nascimento $it isolado", campo[it.y.toInt() * m.largura + it.x.toInt()] >= 0) }
    }

    @Test fun raioMedeADistanciaAUmaParedeConhecida() {
        val r = Raycaster(corredor)
        assertEquals(6.5, r.distanciaParede(1.5, 1.5, 0.0), 1e-9) // parede em x = 8
        assertEquals(0.5, r.distanciaParede(1.5, 1.5, Math.PI / 2), 1e-9) // parede em y = 2
        assertEquals(0.5, r.distanciaParede(1.5, 1.5, -Math.PI / 2), 1e-9) // parede em y = 1
        assertEquals(0.5, r.distanciaParede(1.5, 1.5, Math.PI), 1e-9) // parede em x = 1
    }

    @Test fun renderizaParedesChaoETeto() {
        val jogo = Jogo(Mapa.PADRAO, semente = 1)
        val buf = IntArray(64 * 36)
        jogo.renderizar(buf, 64, 36)
        assertTrue(buf.all { it ushr 24 == 0xFF })
        assertNotEquals(buf[0], buf[64 * 35]) // teto e chão têm tons diferentes
    }

    @Test fun inimigoApareceNoDesenho() {
        val jogo = Jogo(corredor, semente = 1)
        val sem = IntArray(64 * 36).also { jogo.renderizar(it, 64, 36) }
        jogo.inimigos += Inimigo(4.5, 1.5)
        val com = IntArray(64 * 36).also { jogo.renderizar(it, 64, 36) }
        assertFalse(sem.contentEquals(com))
    }

    @Test fun inimigoAtrasDeParedeNaoApareceNoDesenho() {
        val jogo = Jogo(comParede, semente = 1)
        val sem = IntArray(64 * 36).also { jogo.renderizar(it, 64, 36) }
        jogo.inimigos += Inimigo(6.5, 1.5)
        val com = IntArray(64 * 36).also { jogo.renderizar(it, 64, 36) }
        assertTrue(sem.contentEquals(com))
    }

    @Test fun naoAtravessaParedeEDesliza() {
        val jogo = Jogo(sala, semente = 1)
        jogo.angulo = 0.0
        rodar(jogo, 5.0, Entrada(andarY = 1.0))
        assertTrue("parou antes da parede, x=${jogo.x}", jogo.x < 6.0)
        assertTrue(jogo.x > 5.5)
        // Anda na diagonal contra a parede do fundo: o x trava, o y continua.
        jogo.x = 3.5; jogo.y = 1.5; jogo.angulo = Math.PI / 4
        rodar(jogo, 0.2, Entrada(andarY = 1.0))
        assertTrue("deslizou no x e no y", jogo.x > 3.5 && jogo.y > 1.5)
        rodar(jogo, 3.0, Entrada(andarY = 1.0))
        assertTrue(jogo.y < 3.0 && jogo.x < 6.0)
    }

    @Test fun viraSemAndar() {
        val jogo = Jogo(sala, semente = 1)
        rodar(jogo, 1.0, Entrada(virar = 1.0))
        assertEquals(Jogo.GIRO, jogo.angulo, 0.1)
        assertEquals(1.5, jogo.x, 1e-9)
    }

    @Test fun inimigosChegamAoJogadorPeloCircuito() {
        val jogo = Jogo(anel, Dificuldade.NORMAL, semente = 1)
        jogo.inimigos += Inimigo(5.5, 4.5)
        var chegou = false
        rodar(jogo, 15.0) { if (jogo.vida < Jogo.VIDA_MAX) chegou = true }
        assertTrue(chegou)
    }

    @Test fun inimigosNascemEVieramDeNascimentosDistantes() {
        val jogo = Jogo(Mapa.PADRAO, Dificuldade.NORMAL, semente = 7)
        jogo.x = 11.5; jogo.y = 6.5
        jogo.vida = 100000
        rodar(jogo, 20.0)
        assertEquals(Dificuldade.NORMAL.maxVivos, jogo.inimigos.size)
        val campo = Mapa.PADRAO.distancias(11, 6)
        assertTrue(jogo.inimigos.all { campo[it.y.toInt() * 24 + it.x.toInt()] >= 0 })
    }

    @Test fun inimigosChegamPeloMapaPadrao() {
        val jogo = Jogo(Mapa.PADRAO, Dificuldade.NORMAL, semente = 3)
        var distanciaMinima = 99.0
        rodar(jogo, 40.0) { jogo.inimigos.forEach { distanciaMinima = minOf(distanciaMinima, Math.hypot(it.x - jogo.x, it.y - jogo.y)) } }
        assertTrue("o mais perto chegou a $distanciaMinima", distanciaMinima < Jogo.ALCANCE_ATAQUE)
    }

    @Test fun tiroAcertaNaMira() {
        val jogo = Jogo(corredor, semente = 1)
        jogo.inimigos += Inimigo(4.5, 1.5)
        val e = jogo.passo(0.05, Entrada(atirar = true))
        assertTrue(e.acertou)
        assertTrue(Evento.TIRO in e.eventos && Evento.ACERTO in e.eventos)
        assertEquals(Jogo.VIDA_INIMIGO - 1, jogo.inimigos[0].vida)
    }

    @Test fun tiroErraSeOInimigoEstaForaDaMira() {
        val jogo = Jogo(sala, semente = 1)
        jogo.inimigos += Inimigo(4.5, 2.4)
        assertFalse(jogo.passo(0.05, Entrada(atirar = true)).acertou)
    }

    @Test fun tiroNaoAtravessaParede() {
        val jogo = Jogo(comParede, semente = 1)
        jogo.inimigos += Inimigo(6.5, 1.5)
        val e = jogo.passo(0.05, Entrada(atirar = true))
        assertFalse(e.acertou)
        assertEquals(Jogo.VIDA_INIMIGO, jogo.inimigos[0].vida)
    }

    @Test fun tiroPegaOPrimeiroDaFila() {
        val jogo = Jogo(corredor, semente = 1)
        val longe = Inimigo(6.5, 1.5)
        val perto = Inimigo(3.5, 1.5)
        jogo.inimigos += listOf(longe, perto)
        jogo.passo(0.05, Entrada(atirar = true))
        assertEquals(Jogo.VIDA_INIMIGO - 1, perto.vida)
        assertEquals(Jogo.VIDA_INIMIGO, longe.vida)
    }

    @Test fun matarContaEMorrerNaoTiraMortes() {
        val jogo = Jogo(corredor, semente = 1)
        jogo.inimigos += Inimigo(5.5, 1.5)
        rodar(jogo, 1.0, Entrada(atirar = true))
        assertEquals(1, jogo.mortes)
        assertTrue(jogo.inimigos.isEmpty())

        jogo.vida = 1
        jogo.inimigos += Inimigo(1.9, 1.5).also { it.ataqueEm = 0.0 }
        var morreu = false
        rodar(jogo, 0.2) { morreu = morreu || it.morto }
        assertTrue(morreu)
        assertEquals(1, jogo.mortes)

        var voltou = false
        rodar(jogo, Jogo.TEMPO_VOLTA + 0.5) { voltou = voltou || Evento.VOLTOU in it.eventos }
        val e = jogo.passo(0.05, Entrada())
        assertTrue(voltou)
        assertFalse(e.morto)
        assertEquals(Jogo.VIDA_MAX, e.vida)
        assertEquals(1, e.mortes)
        assertEquals(corredor.inicio.x, jogo.x, 1e-9)
    }

    @Test fun mortoNaoAndaNemAtira() {
        val jogo = Jogo(corredor, semente = 1)
        jogo.vida = 0
        jogo.passo(0.05, Entrada())
        val x = jogo.x
        val e = jogo.passo(0.1, Entrada(andarY = 1.0, atirar = true))
        assertTrue(e.morto)
        assertEquals(x, jogo.x, 1e-9)
        assertTrue(e.eventos.isEmpty())
    }

    @Test fun dificuldadeMudaOsInimigosENaoAsMortes() {
        fun danoEm(d: Dificuldade): Int {
            val jogo = Jogo(corredor, d, semente = 1)
            jogo.inimigos += Inimigo(2.2, 1.5)
            rodar(jogo, 2.0)
            return Jogo.VIDA_MAX - jogo.vida
        }
        assertTrue(danoEm(Dificuldade.EASY) < danoEm(Dificuldade.NORMAL))
        assertTrue(danoEm(Dificuldade.NORMAL) < danoEm(Dificuldade.HARD))
        val e = Dificuldade.EASY
        val h = Dificuldade.HARD
        assertTrue(e.velocidade < h.velocidade && e.dano < h.dano && e.intervaloNascer > h.intervaloNascer && e.maxVivos < h.maxVivos)

        for (d in Dificuldade.values()) {
            val jogo = Jogo(corredor, d, semente = 1)
            jogo.inimigos += Inimigo(5.5, 1.5)
            rodar(jogo, 1.0, Entrada(atirar = true))
            assertEquals("mortes em $d", 1, jogo.mortes)
        }
    }

    @Test fun renderizar320x180CemVezesEmTempoRazoavel() {
        val jogo = Jogo(Mapa.PADRAO, semente = 1)
        rodar(jogo, 10.0, Entrada(virar = 0.3)) // alguns inimigos em campo
        val buf = IntArray(320 * 180)
        jogo.renderizar(buf, 320, 180) // aquece a JVM
        val t0 = System.nanoTime()
        repeat(100) { jogo.renderizar(buf, 320, 180) }
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("renderizar 320x180 x100: $ms ms")
        assertTrue("100 quadros em $ms ms", ms < 20_000)
    }
}
