package com.implacavel.alarme.jogo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Os eventos que a tela transforma em som: eles dizem onde aconteceram, e os novos existem. */
class EventosDeSomTest {
    private val dt = 1.0 / 30

    @Test fun bichoFeridoAvisaAntesDeMorrer() {
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
        val bicho = Bicho(RASTEJO, p.jogador.x + 4, p.jogador.y).also { p.bichos += it }
        p.jogador.angulo = 0.0
        val eventos = (1..40).flatMap { p.passo(dt, Entrada(atirar = true)).eventos }
        val ferido = eventos.first { it.tipo == TipoDeEvento.BICHO_FERIDO }
        val morte = eventos.first { it.tipo == TipoDeEvento.BICHO_MORREU }
        assertEquals("rastejo", ferido.quem)
        assertEquals(p.jogador.x + 4, ferido.x, 1.0) // o bicho já andou um pouco até o tiro
        assertEquals(p.jogador.y, morte.y, 1e-9)
        assertTrue(bicho.x <= ferido.x && morte.x <= ferido.x)
        assertTrue(eventos.indexOf(ferido) < eventos.indexOf(morte))
    }

    @Test fun avisoEExplosaoDizemOnde() {
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
        val bicho = Bicho(RASTEJO, p.jogador.x + 0.8, p.jogador.y).also { p.bichos += it }
        val aviso = p.passo(dt, Entrada()).eventos.first { it.tipo == TipoDeEvento.AVISO_DE_BICHO }
        assertEquals(bicho.y, aviso.y, 1e-9)
        val q = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
        val barril = q.objetos.first()
        q.jogador.x = barril.x - 6
        q.jogador.y = barril.y
        q.jogador.angulo = 0.0
        val explosao = (1..30).flatMap { q.passo(dt, Entrada(atirar = true)).eventos }.first { it.tipo == TipoDeEvento.EXPLOSAO }
        assertEquals(barril.x, explosao.x, 1e-9)
        assertEquals(barril.y, explosao.y, 1e-9)
    }

    @Test fun eventoSemLugarFicaJuntoDoJogador() {
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
        p.jogador.angulo = 0.0
        p.bichos += Bicho(RASTEJO, p.jogador.x + 4, p.jogador.y)
        val tiro = (1..3).flatMap { p.passo(dt, Entrada(atirar = true)).eventos }.first { it.tipo == TipoDeEvento.TIRO }
        assertTrue(tiro.x.isNaN() && tiro.y.isNaN())
        assertEquals(Evento(TipoDeEvento.TIRO, "pistola"), tiro) // x e y ficam fora do equals
    }

    @Test fun atropelarSoaNoLugarDoBicho() {
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
        val buggy = p.veiculos.single()
        p.jogador.x = buggy.x
        p.jogador.y = buggy.y
        p.jogador.angulo = 0.0
        p.passo(dt, Entrada(dirigir = true))
        val bicho = Bicho(RASTEJO, p.jogador.x + 1.0, p.jogador.y).also { p.bichos += it }
        val eventos = (1..10).flatMap { p.passo(dt, Entrada()).eventos }
        val atropelo = eventos.first { it.tipo == TipoDeEvento.ATROPELO }
        assertEquals(bicho.y, atropelo.y, 1e-9)
        assertTrue(p.mortes == 1)
    }

    @Test fun paredeQuebradaDizAtexturaEOLugar() {
        val mapa = Mapa.ler(
            """
            id: quebra
            nome: Teste
            tema: exemplo
            nascer: 1 1
            marco: 5 3
            circuito: 1,2 6,2 6,3 1,3
            legenda:
            .: piso=grama
            #: parede=pedra altura=1.5
            Q: piso=grama parede=vitral altura=1.5 quebravel
            grade:
            ########
            #..Q...#
            #......#
            #......#
            ########
            """.trimIndent().replace("vitral", "pedra"),
        )
        val p = Partida(mapa, 10, Dificuldade.NORMAL, 1)
        p.jogador.x = 1.5
        p.jogador.y = 1.5
        p.jogador.angulo = 0.0
        val eventos = (1..10).flatMap { p.passo(dt, Entrada(atirar = true)).eventos }
        val quebrou = eventos.first { it.tipo == TipoDeEvento.QUEBROU }
        assertEquals("pedra", quebrou.quem)
        assertEquals(3.5, quebrou.x, 1e-9)
        assertEquals(1.5, quebrou.y, 1e-9)
    }
}
