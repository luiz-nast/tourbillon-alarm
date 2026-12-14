package com.implacavel.alarme.jogo

import java.io.File
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** As regras do núcleo e os mapas de `mapas/`. */
class NucleoTest {
    private val dt = 1.0 / 30

    @Test fun nucleoNaoImportaAndroid() {
        val base = File("src/main/java/com/implacavel/alarme/jogo")
        val fontes = base.walkTopDown().filter { it.extension == "kt" && !it.startsWith(File(base, "tela")) }.toList()
        assertTrue(fontes.size > 10)
        fontes.forEach { assertFalse("${it.name} usa android", Regex("\\bandroidx?\\.").containsMatchIn(it.readText())) }
    }

    @Test fun todoMapaCarregaECabe() {
        Mapa.ids.forEach { id ->
            val m = Mapa.carregar(id)
            assertEquals(id, m.id)
            val campo = m.distancias(m.nascer.x.toInt(), m.nascer.y.toInt())
            val alcanca = { p: Ponto -> campo[p.y.toInt() * m.largura + p.x.toInt()] >= 0 }
            assertTrue("$id: o ponto de nascer está preso", m.celula(m.nascer.x.toInt(), m.nascer.y.toInt()).passavel)
            assertTrue("$id: marco inalcançável", alcanca(m.marco))
            m.trilha.forEach { assertTrue("$id: a trilha passa por parede em $it", m.celula(it.x.toInt(), it.y.toInt()).passavel && alcanca(it)) }
            for (cy in 0 until m.altura) for (cx in 0 until m.largura) {
                // móvel que barra ou segredo atrás de parede quebrável: vale um vizinho alcançável, ou um quebrável que tenha o seu
                val alcancavel = { x: Int, y: Int -> campo.getOrElse(y * m.largura + x) { -1 } >= 0 }
                val vizinhos = { x: Int, y: Int -> listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1).map { (dx, dy) -> x + dx to y + dy } }
                // enfeite (vida 0, sem toca) pode ficar dentro de um anel de rocha: ninguém precisa chegar nele
                val enfeite = { id: String -> OBJETOS.any { it.id == id && it.vida == 0 && !it.toca } }
                if (m.celula(cx, cy).objeto.let { it != null && !enfeite(it) }) assertTrue("$id: objeto em ($cx, $cy) inalcançável", alcancavel(cx, cy) || vizinhos(cx, cy).any { (x, y) ->
                    alcancavel(x, y) || (m.celula(x, y).quebravel && vizinhos(x, y).any { (x2, y2) -> alcancavel(x2, y2) }) })
            }
        }
    }

    @Test fun mapaMalFeitoDizOQueFalta() {
        val erro = runCatching { Mapa.ler("id: x\nlegenda:\n.: piso=areia\ngrade:\n.") }.exceptionOrNull()
        assertTrue(erro is IllegalArgumentException && "areia" in erro.message!!)
    }

    @Test fun mortesSoSobemEMorrerVoltaNoAltarEmQuatroSegundos() {
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1, mortesIniciais = 3)
        p.bichos += Bicho(RASTEJO, p.jogador.x + 3, p.jogador.y)
        p.jogador.vida = 0.0
        val morreu = p.passo(dt, Entrada())
        assertTrue(morreu.morto && p.mortesDoJogador == 1)
        repeat((3.9 / dt).toInt()) { assertTrue(p.passo(dt, Entrada()).morto) }
        repeat(10) { p.passo(dt, Entrada()) }
        assertFalse(p.passo(dt, Entrada()).morto)
        assertEquals(p.jogador.vidaMax.toDouble(), p.jogador.vida, 1e-9)
        assertTrue(p.bichos.isEmpty())
        assertEquals(3, p.mortes)
        assertEquals(p.mapa.nascer.x, p.jogador.x, 1e-9)
    }

    @Test fun morrerVoltaNoAltarPego() {
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1, mortesIniciais = 1)
        p.bichos += Bicho(RASTEJO, p.jogador.x + 4, p.jogador.y)
        repeat(30) { p.passo(dt, Entrada(atirar = true)) }
        val altar = p.altar!!
        p.jogador.x = altar.x
        p.jogador.y = altar.y
        p.passo(dt, Entrada())
        p.jogador.vida = 0.0
        repeat((Partida.TEMPO_VOLTA / dt).toInt() + 5) { p.passo(dt, Entrada()) }
        assertEquals(altar.x, p.jogador.x, 1e-9)
        assertEquals(altar.y, p.jogador.y, 1e-9)
    }

    @Test fun mortesIniciaisContamNosMarcos() {
        val p = Partida(Mapa.carregar("exemplo"), 70, Dificuldade.NORMAL, 1, mortesIniciais = 50)
        repeat(3) { p.passo(dt, Entrada()) }
        assertEquals(50, p.mortes)
        assertNull(p.altar) // 14, 28 e 42 já passaram; o próximo é o de 56
        assertEquals("a partida retomada leva as armas dos altares passados (os de índice 0 e 2)", 3, p.jogador.armas.size)
        val chefe = Partida(Mapa.carregar("exemplo"), 70, Dificuldade.NORMAL, 1, mortesIniciais = 63)
        chefe.passo(dt, Entrada())
        assertTrue(chefe.bichos.any { it.tipo === chefe.tema.chefe })
    }

    /** O chefe nasce pelo centro do grupo (perto de quem joga, não no marco) e, se o jogador morre com ele vivo, volta depois da calma. */
    @Test fun oChefeNasceNaFrenteEVoltaDepoisDeMorrer() {
        val p = Partida(Mapa.carregar("exemplo"), 70, Dificuldade.NORMAL, 1, mortesIniciais = 63)
        p.passo(dt, Entrada())
        val chefe = p.bichos.single { it.tipo === p.tema.chefe }
        assertTrue("nasce a menos de 20 células do jogador", hypot(chefe.x - p.jogador.x, chefe.y - p.jogador.y) < 20.0)
        p.jogador.vida = 0.0
        repeat((Partida.TEMPO_VOLTA / dt).toInt() + 5) { p.passo(dt, Entrada()) }
        assertTrue("o renascer apagou o chefe", p.bichos.none { it.tipo === p.tema.chefe })
        repeat(((Partida.CALMA_AO_VOLTAR + 1) / dt).toInt()) { p.passo(dt, Entrada()) }
        assertTrue("passada a calma o chefe volta", p.bichos.any { it.tipo === p.tema.chefe })
    }

    @Test fun bichoQueAtiraFereOJogadorEMaisNinguem() {
        val atirador = object : TipoDeBicho("rastejo", vida = 2, velocidade = 0.0, alcance = 9.0, aviso = 0.1, recuo = 9.0, dano = 7) {
            override fun golpe(b: Bicho, p: Partida, distancia: Double) {
                p.projeteis += Projetil(b.x, b.y, -8.0, 0.0, dano, 0.0, id, doBicho = true)
            }
        }
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
        val b = Bicho(atirador, p.jogador.x + 4, p.jogador.y).also { p.bichos += it }
        repeat(60) { p.passo(dt, Entrada()) }
        assertTrue(p.jogador.vida < 100)
        assertTrue(b in p.bichos)
        assertEquals(0, p.mortes)
    }

    @Test fun paredeQuebravelAbreComAbertura() {
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
        val i = (0 until p.mapa.largura * p.mapa.altura).first { p.bloqueia(it % p.mapa.largura, it / p.mapa.largura) && it !in p.mapa.portas }
        p.abertura[i] = 1f
        assertFalse(p.bloqueia(i % p.mapa.largura, i / p.mapa.largura))
    }

    @Test fun tiroMataOBichoNaMiraEContaUma() {
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
        p.jogador.angulo = 0.0
        val alvo = Bicho(RASTEJO, p.jogador.x + 4, p.jogador.y).also { p.bichos += it }
        val eventos = (1..30).flatMap { p.passo(dt, Entrada(atirar = true)).eventos }
        assertEquals(1, p.mortes)
        assertFalse(alvo in p.bichos)
        assertTrue(eventos.any { it.tipo == TipoDeEvento.ACERTO } && eventos.any { it == Evento(TipoDeEvento.BICHO_MORREU, "rastejo") })
        assertEquals(1, p.abatidos["pistola"])
    }

    @Test fun bichoAvisaAntesDoGolpe() {
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
        p.bichos += Bicho(RASTEJO, p.jogador.x + 0.8, p.jogador.y)
        val primeiro = p.passo(dt, Entrada())
        assertTrue(primeiro.eventos.contains(Evento(TipoDeEvento.AVISO_DE_BICHO, "rastejo")))
        assertEquals(100, primeiro.vida)
        repeat(((RASTEJO.aviso + 0.2) / dt).toInt()) { p.passo(dt, Entrada()) }
        assertTrue(p.jogador.vida < 100)
    }

    @Test fun barrilExplodeEmCadeiaEMataOBichoPerto() {
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
        val barril = p.objetos.first()
        p.jogador.x = barril.x - 6
        p.jogador.y = barril.y
        p.jogador.angulo = 0.0
        p.bichos += Bicho(RASTEJO, barril.x + 1, barril.y)
        val eventos = (1..30).flatMap { p.passo(dt, Entrada(atirar = true)).eventos }
        assertTrue(eventos.any { it.tipo == TipoDeEvento.EXPLOSAO })
        assertEquals(1, p.mortes)
        assertEquals(1, p.abatidos["pistola"])
    }

    @Test fun projetilLentoComAreaExplodeNoImpacto() {
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
        val morteiro = Arma("pistola", "Teste", dano = 5, intervalo = 1.0, velocidadeProjetil = 8.0, area = 2.0)
        p.jogador.arma = morteiro
        p.jogador.angulo = 0.0
        repeat(3) { p.bichos += Bicho(RASTEJO, p.jogador.x + 6, p.jogador.y + it * 0.5 - 0.5) }
        p.passo(dt, Entrada(atirar = true))
        assertEquals(1, p.projeteis.size)
        repeat(60) { p.passo(dt, Entrada()) }
        assertEquals(3, p.mortes)
        assertTrue(p.projeteis.isEmpty())
    }

    @Test fun portaAbreQuandoAlguemChegaPerto() {
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
        val porta = p.mapa.portas.single()
        assertTrue(p.bloqueia(porta % p.mapa.largura, porta / p.mapa.largura))
        p.jogador.x = porta % p.mapa.largura + 0.5
        p.jogador.y = porta / p.mapa.largura + 2.0
        val eventos = (1..30).flatMap { p.passo(dt, Entrada()).eventos }
        assertTrue(eventos.any { it.tipo == TipoDeEvento.PORTA })
        assertFalse(p.bloqueia(porta % p.mapa.largura, porta / p.mapa.largura))
    }

    @Test fun lavaQueimaPorSegundo() {
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
        p.jogador.x = 9.5
        p.jogador.y = 8.5
        repeat(30) { p.passo(dt, Entrada()) }
        assertEquals(100.0 - 12 * p.dificuldade.dano, p.jogador.vida, 0.5)
    }

    @Test fun dificuldadeTrocaSemMexerNaMetaNemNasMortes() {
        val p = Partida(Mapa.carregar("exemplo"), 70, Dificuldade.NORMAL, 1, mortesIniciais = 20)
        p.dificuldade = Dificuldade.HARD
        repeat(30) { p.passo(dt, Entrada()) }
        assertEquals(70, p.meta)
        assertEquals(20, p.mortes)
        assertNull(p.altar)
    }

    @Test fun altarEscolhaEMelhoriaFuncionamJuntos() {
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
        val piloto = Piloto()
        var escolheu = false
        repeat(30 * 120) {
            val e = p.passo(dt, piloto.entrada(p))
            if (e.escolha != null) escolheu = true
        }
        assertTrue("o piloto devia ter pegado um altar e escolhido", escolheu && p.jogador.melhorias.isNotEmpty())
        assertNotNull(p.jogador.melhorias.first())
    }

    @Test fun todoRegistroTemSprite() {
        TEMAS.forEach { t -> (t.bichos + t.chefe).forEach { assertTrue("${t.id}/${it.id}", it.quadros.andar.isNotEmpty()) } }
        ARMAS.forEach { assertTrue(it.id, it.sprite.isNotEmpty()) }
        (OBJETOS + MOVEIS).forEach { assertNotNull(it.id, it.sprite) }
        VEICULOS.forEach { assertEquals(it.id, 8, it.sprites.size) }
    }

    @Test fun muretaNaoBarraATiroNemAVista() {
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
        p.jogador.x = 29.5; p.jogador.y = 22.5; p.jogador.angulo = -Math.PI / 2
        assertTrue(p.bloqueia(29, 19) && !p.barraVista(29, 19))
        val b = Bicho(RASTEJO, 29.5, 17.5).also { p.bichos += it }
        assertTrue(p.linhaLivre(29.5, 22.5, 29.5, 17.5))
        repeat(60) { p.passo(dt, Entrada(atirar = true)) }
        assertTrue(p.mortes >= 1 || b.vida < RASTEJO.vida)
    }

    private fun mapaComRachada() = Mapa.ler(
        "id: q\nnome: Q\ntema: floresta\nnascer: 1 1\nmarco: 1 1\ncircuito: 1,1 2,1\nlegenda:\n.: piso=grama\n#: parede=pedra altura=1.5\nq: parede=pedra altura=1.5 quebravel\n" +
            "grade:\n#####\n#.q.#\n#####",
    )

    @Test fun tiroQuebraParedeQuebravel() {
        val p = Partida(mapaComRachada(), 10, Dificuldade.NORMAL, 1)
        p.jogador.x = 1.5; p.jogador.y = 1.5; p.jogador.angulo = 0.0
        assertTrue(p.bloqueia(2, 1))
        p.passo(dt, Entrada(atirar = true))
        assertFalse(p.bloqueia(2, 1))
        val l = Partida(mapaComRachada(), 10, Dificuldade.NORMAL, 1)
        l.jogador.x = 1.5; l.jogador.y = 1.5; l.jogador.angulo = 0.0
        l.jogador.arma = Arma("pistola", "T", dano = 1, intervalo = 1.0, velocidadeProjetil = 8.0)
        repeat(30) { l.passo(dt, Entrada(atirar = true)) }
        assertFalse(l.bloqueia(2, 1))
    }

    @Test fun regraLigaEscondidoEMultiplicadorDeChao() {
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
        val b = Bicho(RASTEJO, p.jogador.x + 3, p.jogador.y).also { p.bichos += it }
        p.escondido = true
        p.multChao = 0.0
        val x = p.jogador.x
        p.passo(dt, Entrada(andarY = 1.0))
        assertFalse(p.escondido) // zera a cada passo; a regra liga de novo
        assertEquals(1.0, p.multChao, 0.0)
        assertTrue(p.jogador.x > x && b.fase == Fase.ANDAR)
    }
}
