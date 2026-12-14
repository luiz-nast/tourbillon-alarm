package com.implacavel.alarme.jogo

import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** O piloto como jogador: rota, lava, projétil, arma certa, altar, veículo, porta e móvel. */
class PilotoTest {
    private val dt = 1.0 / 30

    /** Um mapa pequeno: o jogador nasce em (nx, ny) e o circuito vai de (nx, ny) ao ponto (fx, fy) e volta (ou segue [circuito]). */
    private fun mapa(nx: Int, ny: Int, fx: Int, fy: Int, vararg linhas: String, circuito: String = "$nx,$ny $fx,$fy") = Mapa.ler(
        "id: t\nnome: T\ntema: floresta\nnascer: $nx $ny\nmarco: $nx $ny\ncircuito: $circuito\nlegenda:\n" +
            ".: piso=grama\n#: parede=pedra altura=1.5\nL: piso=lava dano=12\nM: piso=grama objeto=mesa\nD: piso=taco parede=porta-interna altura=1.5 porta\n" +
            "grade:\n" + linhas.joinToString("\n"),
    )

    /** Joga [segundos] com o piloto, sem bichos (os encontros nascem e somem a cada passo), e chama [aCada] depois de cada passo. */
    private fun jogar(p: Partida, segundos: Double, piloto: Piloto = Piloto(), aCada: (Partida) -> Unit = {}) {
        repeat((segundos / dt).toInt()) {
            p.passo(dt, piloto.entrada(p))
            p.bichos.clear()
            aCada(p)
        }
    }

    private fun emLava(p: Partida) = p.mapa.celula(p.jogador.x.toInt(), p.jogador.y.toInt()).danoPorSegundo > 0

    @Test fun contornaALavaEmVezDeAtravessar() {
        // a reta de (2, 3) a (21, 3) cruza a lava; o caminho livre passa por cima ou por baixo dela
        val p = Partida(
            mapa(2, 3, 21, 3, "######################", "#....................#", "#.......LLLLL........#", "#.......LLLLL........#", "#.......LLLLL........#", "#....................#", "######################", circuito = "2,3 20,3 20,5 2,5"),
            70, Dificuldade.NORMAL, 1,
        )
        var pisouNaLava = false
        var maisLonge = 0.0
        jogar(p, 40.0) { pisouNaLava = pisouNaLava || emLava(p); maisLonge = maxOf(maisLonge, it.jogador.x) }
        assertFalse("pisou na lava", pisouNaLava)
        assertEquals("passou", 100.0, p.jogador.vida, 1e-9)
        assertTrue("não passou da lava: x máximo $maisLonge", maisLonge > 13)
    }

    @Test fun atravessaALavaSoQuandoNaoHaOutroCaminho() {
        // um corredor de uma célula: a ponte de lava é a única passagem, e o piloto passa (o caminho mais barato) em vez de ficar parado
        val p = Partida(mapa(1, 1, 28, 1, "##############################", "#.LL.........................#", "##############################"), 70, Dificuldade.NORMAL, 1)
        p.jogador.vida = 1e9
        jogar(p, 10.0)
        assertTrue("ficou preso antes da lava: ${p.jogador.x}", p.jogador.x > 6)
    }

    @Test fun desviaDoProjetilQueVem() {
        fun vida(comPiloto: Boolean): Double {
            val p = Partida(mapa(12, 6, 3, 6, "#########################", "#.......................#", "#.......................#", "#.......................#", "#.......................#", "#.......................#", "#.......................#", "#.......................#", "#.......................#", "#.......................#", "#.......................#", "#.......................#", "#.......................#", "#########################"), 70, Dificuldade.NORMAL, 1)
            p.jogador.angulo = Math.PI // de frente para o projétil
            // um projétil lento do bicho, a 6 células, no meio da linha do jogador, já com 3 células de voo (o tempo de ver a bola saindo)
            p.projeteis += Projetil(18.5, p.jogador.y, -5.0, 0.0, 10, 0.0, "cuspidor", doBicho = true).also { it.percorrido = 3.0 }
            val piloto = Piloto()
            repeat(60) { p.passo(dt, if (comPiloto) piloto.entrada(p) else Entrada()); p.bichos.clear() }
            return p.jogador.vida
        }
        assertEquals("parado, a bola acerta", 100.0 - 10 * Dificuldade.NORMAL.dano, vida(false), 1e-9)
        assertEquals("o piloto sai da frente", 100.0, vida(true), 1e-9)
    }

    /** Com a metralha na mão (a que ele escolheria no meio da distância), só o ramo do rifle explica a troca: o bicho está a 17 células, dentro da vista e além de 16. */
    @Test fun escolheEscopetaDePertoERifleDeLonge() {
        fun armaContra(distancia: Double): String {
            val p = Partida(mapa(2, 2, 30, 2, "#".repeat(34), "#" + ".".repeat(32) + "#", "#" + ".".repeat(32) + "#", "#".repeat(34)), 70, Dificuldade.NORMAL, 1)
            p.receber(ESCOPETA)
            p.receber(METRALHA)
            p.receber(RIFLE)
            p.escolherArma(PISTOLA.id)
            p.jogador.x = 2.5; p.jogador.y = 2.5
            p.bichos += Bicho(RASTEJO, 2.5 + distancia, 2.5)
            Piloto().entrada(p)
            return p.jogador.arma.id
        }
        assertEquals("escopeta", armaContra(3.0))
        assertEquals("rifle", armaContra(17.0))
    }

    @Test fun vaiBuscarAVidaForaDoImaEIgnoraOItemNaLava() {
        // o circuito desce pela esquerda: só a regra do item o leva para a direita; a vida a 6 células fica fora do ímã (2)
        val p = Partida(mapa(3, 3, 3, 9, "####################", "#..................#", "#..................#", "#..................#", "#..................#", "#..................#", "#..................#", "#..................#", "#..................#", "#..................#", "#..................#", "####################"), 70, Dificuldade.NORMAL, 1)
        p.jogador.vida = 40.0
        p.itens += Item(9.5, 3.5, TipoDeItem.VIDA)
        jogar(p, 8.0)
        assertTrue("não pegou a vida: ${p.jogador.vida}", p.jogador.vida > 40.0 && p.itens.isEmpty())
        // a mesma vida em cima da lava: ele não pisa nela
        val q = Partida(mapa(3, 3, 3, 9, "####################", "#..................#", "#..................#", "#.....LLLL.........#", "#.....LLLL.........#", "#..................#", "#..................#", "#..................#", "#..................#", "#..................#", "#..................#", "####################"), 70, Dificuldade.NORMAL, 1)
        q.jogador.vida = 40.0
        q.itens += Item(8.5, 3.5, TipoDeItem.VIDA)
        var pisouNaLava = false
        jogar(q, 8.0) { pisouNaLava = pisouNaLava || emLava(q) }
        assertFalse("pisou na lava atrás do item", pisouNaLava)
    }

    @Test fun naoTrocaDeArmaSemMunicao() {
        val p = Partida(Mapa.carregar("exemplo"), 70, Dificuldade.NORMAL, 1)
        p.receber(ESCOPETA)
        p.jogador.municao[ESCOPETA.id] = 0
        p.jogador.x = 10.5; p.jogador.y = 10.5
        p.bichos += Bicho(RASTEJO, 13.5, 10.5)
        Piloto().entrada(p)
        assertEquals(PISTOLA.id, p.jogador.arma.id)
    }

    /** A semente 1 sorteia, em cada altar, uma carta sem custo (em 1 de 12 sementes as duas cartas custam e ele fica com a primeira). */
    @Test fun pegaOsAltaresEEscolheAMelhoriaSemCusto() {
        val p = Partida(Mapa.carregar("exemplo"), 70, Dificuldade.EASY, 1)
        val piloto = Piloto()
        repeat(30 * 240) { if (p.mortes < 40) p.passo(dt, piloto.entrada(p)) } // os altares vêm aos 10, 14 e 28 mortes: duas armas e uma melhoria (o seguinte, aos 42)
        assertTrue("sem arma nova: ${p.jogador.armas.map { it.id }}", p.jogador.armas.size >= 3)
        assertTrue("sem melhoria", p.jogador.melhorias.isNotEmpty())
        assertTrue("escolheu uma carta com custo", p.jogador.melhorias.all { it.custo == null })
    }

    @Test fun entraNoCarroQuandoOBandoAperta() {
        val p = Partida(Mapa.carregar("veiculos"), 70, Dificuldade.NORMAL, 1)
        val carro = p.veiculos.minBy { hypot(it.x - p.jogador.x, it.y - p.jogador.y) }
        p.jogador.x = carro.x - 1.0; p.jogador.y = carro.y
        p.jogador.vida = 1e9
        repeat(5) { k -> p.bichos += Bicho(RASTEJO, carro.x + 6 + k, carro.y + 1.0) }
        val piloto = Piloto()
        var entrou = false
        repeat(30 * 3) { p.passo(dt, piloto.entrada(p)); entrou = entrou || p.dirigindo === carro }
        assertTrue("não entrou no carro", entrou)
        val sem = Piloto(dirige = false)
        val q = Partida(Mapa.carregar("veiculos"), 70, Dificuldade.NORMAL, 1).also { it.jogador.x = carro.x - 1.0; it.jogador.y = carro.y; it.jogador.vida = 1e9 }
        repeat(5) { k -> q.bichos += Bicho(RASTEJO, carro.x + 6 + k, carro.y + 1.0) }
        repeat(30 * 3) { q.passo(dt, sem.entrada(q)) }
        assertTrue("entrou com dirige = false", q.dirigindo == null)
    }

    @Test fun saiDoCarroQuandoNaoHaMaisBicho() {
        val p = Partida(Mapa.carregar("veiculos"), 70, Dificuldade.NORMAL, 1)
        val carro = p.veiculos.minBy { hypot(it.x - p.jogador.x, it.y - p.jogador.y) }
        p.jogador.x = carro.x - 1.0; p.jogador.y = carro.y
        p.jogador.vida = 1e9
        p.passo(dt, Entrada(dirigir = true))
        assertNotNull(p.dirigindo)
        val piloto = Piloto()
        jogar(p, 12.0, piloto)
        assertTrue("seguiu dirigindo sem bicho nenhum", p.dirigindo == null)
    }

    @Test fun passaPelaPortaEPeloMovelSemFicarPreso() {
        // duas salas ligadas por duas portas (um anel de circuito), mesas no caminho: ele dá a volta inteira sem travar
        val p = Partida(
            Mapa.ler(
                "id: t\nnome: T\ntema: floresta\nnascer: 1 1\nmarco: 1 1\ncircuito: 1,1 17,1 17,4 1,4\nlegenda:\n" +
                    ".: piso=grama\n#: parede=pedra altura=1.5\nM: piso=grama objeto=mesa\nD: piso=taco parede=porta-interna altura=1.5 porta\ngrade:\n" +
                    listOf("###################", "#...M.....D.......#", "#...M.....#.......#", "#.........#.......#", "#.MMM.....D.......#", "###################").joinToString("\n"),
            ),
            70, Dificuldade.NORMAL, 1,
        )
        var maisLonge = 0.0
        var voltou = false
        jogar(p, 60.0) { maisLonge = maxOf(maisLonge, it.jogador.x); voltou = voltou || (maisLonge > 14 && it.jogador.x < 4) }
        assertTrue("não passou da porta: x máximo $maisLonge", maisLonge > 14)
        assertTrue("não voltou pela outra porta", voltou)
    }

    @Test fun naoFicaPresoNoCantoDeUmaParede() {
        // o circuito pede para ir para dentro de uma parede (ponto na parede): ele chega perto e não trava em tremida
        val p = Partida(mapa(2, 2, 10, 2, "############", "#..........#", "#..........#", "#....##....#", "############"), 70, Dificuldade.NORMAL, 1)
        val parado = Medidor(p)
        val piloto = Piloto()
        repeat(30 * 30) { parado.passo(dt, p.passo(dt, piloto.entrada(p))); p.bichos.clear() }
        assertTrue("maior parado ${parado.resultado().maiorParado}", parado.resultado().maiorParado < 20.0)
    }

    @Test fun fogeDaBolhaOuMataAntesDeExplodir() {
        val p = Partida(Mapa.carregar("exemplo"), 70, Dificuldade.NORMAL, 1)
        p.jogador.x = 10.5; p.jogador.y = 10.5; p.jogador.angulo = 0.0
        p.bichos += Bicho(BOLHA, 13.5, 10.5)
        val piloto = Piloto()
        repeat(30 * 3) { p.passo(dt, piloto.entrada(p)) }
        assertTrue("a bolha explodiu em cima dele: ${p.jogador.vida}", p.jogador.vida > 90.0)
    }

    /** O quanto o piloto vira com um Rastejo a 4 células, `lado` (1 esquerda, -1 direita) a 90 graus do olhar: fora do campo da tela, só o humano que apanhou o vê. */
    private fun virar(piloto: Piloto, lado: Double, apanhou: Boolean, idade: Double = Render.SURGIR): Double {
        val p = Partida(Mapa.carregar("grande"), 70, Dificuldade.EASY, 1)
        p.jogador.angulo = 0.0
        val b = Bicho(RASTEJO, p.jogador.x, p.jogador.y + 4 * lado).also { it.idade = idade; p.bichos += it }
        assertTrue("sem linha livre até o bicho", p.linhaLivre(p.jogador.x, p.jogador.y, b.x, b.y))
        piloto.entrada(p)
        if (apanhou) p.jogador.vida -= 5
        repeat(7) { p.passo(dt, Entrada()) }
        return piloto.entrada(p).virar
    }

    @Test fun oHumanoSoVeOQueEstaNaTelaEViraAoApanhar() {
        assertEquals("o piloto comum vira para o bicho ao lado", 0.4, virar(Piloto(), 1.0, false), 1e-9)
        assertEquals("o humano não vê o bicho a 90 graus", virar(Piloto(humano = true), 1.0, false), virar(Piloto(humano = true), -1.0, false), 1e-9)
        assertEquals("apanhou: vira para a esquerda", 0.4, virar(Piloto(humano = true), 1.0, true), 1e-9)
        assertEquals("apanhou: vira para a direita", -0.4, virar(Piloto(humano = true), -1.0, true), 1e-9)
        assertEquals("o humano não vê o recém-nascido, quase transparente", 0.0, virar(Piloto(humano = true), 1.0, true, idade = 0.0), 1e-9)
    }
}
