package com.implacavel.alarme.jogo

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** A regra de cada tipo de bicho, o elite, o flanco e a morte, numa arena aberta (sem os encontros do tema atrapalhando). */
class BichosTest {
    private val dt = 1.0 / 30

    /** Nasce no lugar de quem não faz nada: os encontros do tema enchem a arena de bichos parados e inofensivos. */
    private val inerte = TipoDeBicho("rastejo", vida = 2, velocidade = 0.0, alcance = 0.0, aviso = 9.0, recuo = 9.0, dano = 0)

    /** Arena [l] x [a], paredes em volta; [mexer] troca caracteres (`#` parede, `m` moita). O jogador nasce no meio, olhando para leste, com vida de sobra. */
    private fun arena(l: Int = 40, a: Int = 30, tema: String = "floresta", mexer: (Array<CharArray>) -> Unit = {}): Partida {
        val g = Array(a) { y -> CharArray(l) { x -> if (x == 0 || y == 0 || x == l - 1 || y == a - 1) '#' else '.' } }
        mexer(g)
        val mapa = Mapa.ler(
            "id: arena\nnome: Arena\ntema: $tema\nnascer: ${l / 2} ${a / 2}\nmarco: 3 3\ncircuito: 3,3 ${l - 4},3 ${l - 4},${a - 4} 3,${a - 4}\n" +
                "legenda:\n.: piso=grama\n#: parede=pedra altura=1.5\nm: piso=grama esconde\nw: parede=pedra altura=1\ngrade:\n" + g.joinToString("\n") { String(it) },
        )
        return Partida(mapa, 1000, Dificuldade.NORMAL, 1).also {
            it.bichosDoTema = listOf(inerte)
            it.jogador.vidaMax = 1000
            it.jogador.vida = 1000.0
        }
    }

    private fun Partida.rodar(segundos: Double, entrada: Entrada = Entrada()) = repeat((segundos / dt).toInt()) { passo(dt, entrada) }

    private fun Partida.longe(b: Bicho) = hypot(b.x - jogador.x, b.y - jogador.y)

    private fun Partida.poe(tipo: TipoDeBicho, dx: Double, dy: Double = 0.0, elite: Boolean = false) =
        Bicho(tipo, jogador.x + dx, jogador.y + dy, elite).also { bichos += it }

    @Test fun cadaTipoAvisaEntreMeioESegundoAntesDoGolpe() {
        listOf(RASTEJO, LIGEIRO, CUSPIDOR, CASCO, BOLHA, ESPREITA, CHEFE_DO_EXEMPLO).forEach { assertTrue("${it.id}: aviso de ${it.aviso} s", it.aviso in 0.5..0.8) }
    }

    @Test fun golpeDoRastejoDaParaDesviar() {
        val p = arena()
        val b = p.poe(RASTEJO, 0.8)
        p.passo(dt, Entrada())
        assertEquals(Fase.AVISO, b.fase)
        p.jogador.x -= 2.5 // recua durante o aviso
        p.rodar(1.0)
        assertEquals(1000.0, p.jogador.vida, 0.0)
        p.jogador.x = b.x - 0.8 // quem fica leva
        p.rodar(2.5)
        assertTrue(p.jogador.vida < 1000)
    }

    @Test fun ligeiroMordeERecuaEVemEmZigueZague() {
        val p = arena()
        val b = p.poe(LIGEIRO, 0.7)
        p.rodar(LIGEIRO.aviso + 0.1)
        assertEquals(1000.0 - LIGEIRO.dano * p.dificuldade.dano, p.jogador.vida, 1e-6) // mordeu
        val colado = p.longe(b)
        p.rodar(0.5)
        assertTrue("recuou: ${p.longe(b)} > $colado", p.longe(b) > colado + 0.8)
        // O zigue-zague: o desvio para os lados da reta até o jogador passa de meia célula.
        val q = arena()
        val z = q.poe(LIGEIRO, 9.0)
        var desvio = 0.0
        repeat((2.0 / dt).toInt()) {
            q.passo(dt, Entrada())
            desvio = maxOf(desvio, abs(z.y - q.jogador.y))
        }
        assertTrue("desvio $desvio", desvio > 0.5)
    }

    @Test fun naMoitaOLigeiroPerdeOJogadorEFicaParado() {
        val p = arena()
        val b = p.poe(LIGEIRO, 9.0, 2.0)
        val x = b.x
        val y = b.y
        p.escondido = true
        repeat(60) { LIGEIRO.passo(b, p, dt) }
        assertEquals(x, b.x, 0.0)
        assertEquals(y, b.y, 0.0)
    }

    @Test fun bolhaQueEstouraSozinhaNaoContaMorteNemSoltaLoot() {
        val p = arena()
        p.poe(BOLHA, 1.5, elite = true)
        p.rodar(BOLHA.aviso + 0.3)
        assertEquals(0, p.mortes)
        assertTrue(p.itens.isEmpty())
        assertTrue(p.abatidos.isEmpty())
    }

    @Test fun encontroTemNoMaximoDoisTiposEOTipoNovoVemSozinho() {
        val p = arena()
        p.bichosDoTema = listOf(RASTEJO, LIGEIRO, CUSPIDOR, CASCO, BOLHA, ESPREITA)
        val vistos = mutableSetOf<TipoDeBicho>()
        repeat(30 * 3000) {
            if (it % 150 == 0) p.andarUmTrecho() // andando: parado, o bando seguinte não nasce
            val antes = p.bichos.size
            p.passo(dt, Entrada())
            val todos = p.bichos.drop(antes).map { it.tipo }.toSet()
            val novos = todos - BOLHA // a bolha nasce à parte do encontro
            if (novos.isNotEmpty()) {
                assertTrue("tipos $novos", novos.size <= 2)
                if (novos.any { it !in vistos }) assertEquals("um tipo novo vem sozinho: $novos", 1, novos.size)
            }
            vistos += todos
            p.bichos.clear()
        }
        assertEquals(6, vistos.size)
    }

    @Test fun contornarEmMapaGrandeNaoEngasga() {
        val p = arena(192, 192)
        p.dificuldade = Dificuldade.HARD
        p.jogador.vidaMax = 1_000_000
        p.jogador.vida = 1e6 // ninguém morre durante a medida
        repeat(10) { p.poe(CASCO, 11.0, (it - 5) * 0.9) }
        p.rodar(1.0) // aquece o JIT
        // O jogador anda (um BFS por célula nova); folga larga e o melhor de 5 rodadas, para a máquina ocupada não derrubar o teste.
        val media = (1..5).minOf {
            val t = System.nanoTime()
            repeat(30) { p.passo(dt, Entrada(andarY = 1.0)) }
            (System.nanoTime() - t) / 30e6
        }
        assertTrue("média $media ms por quadro", media < 5.0)
    }

    @Test fun bichoQueContornaNuncaFicaDentroDeMureta() {
        // O jogador numa caixa de mureta de altura 1 (não barra a vista, barra o corpo), com saída a oeste: o bicho tem de achar a saída pela grade.
        val p = arena { g ->
            for (x in 17..23) { g[12][x] = 'w'; g[18][x] = 'w' }
            for (y in 12..18) { g[y][17] = if (y == 15) '.' else 'w'; g[y][23] = 'w' }
        }
        p.dificuldade = Dificuldade.HARD
        val grupo = List(8) { p.poe(RASTEJO, 9.0, (it - 3.5) * 0.4) }
        repeat((15.0 / dt).toInt()) {
            p.passo(dt, Entrada())
            grupo.forEach { assertFalse("dentro de mureta em ${it.x},${it.y}", p.bloqueia(it.x.toInt(), it.y.toInt())) }
        }
    }

    @Test fun cuspidorMantemDistanciaEAtiraBolaQueSeDesvia() {
        val p = arena()
        val b = p.poe(CUSPIDOR, 14.0)
        p.rodar(1.0)
        repeat((8.0 / dt).toInt()) { p.passo(dt, Entrada()) }
        assertTrue("distância ${p.longe(b)}", p.longe(b) in 4.0..9.0)
        // Chega perto demais: ele recua, em vez de ficar na cara.
        val q = arena()
        val c = q.poe(CUSPIDOR, 2.0)
        q.rodar(1.0)
        assertTrue(q.longe(c) > 3.0)
        // A bola: nasce do bicho, é só do bicho (não fere outro bicho) e erra quem andou de lado durante o aviso.
        val r = arena()
        val d = r.poe(CUSPIDOR, 7.0)
        var bola: Projetil? = null
        repeat((4.0 / dt).toInt()) {
            r.passo(dt, Entrada(andarX = 1.0)) // anda de lado o tempo todo
            if (bola == null) bola = r.projeteis.firstOrNull()
        }
        assertTrue(bola != null && bola!!.doBicho && bola!!.sprite == "cuspe")
        assertEquals(1000.0, r.jogador.vida, 0.0)
        assertTrue(d in r.bichos)
    }

    @Test fun bichoDeLongeSoAtiraComLinhaDeVisaoEDepoisProcuraUma() {
        // Uma parede de 1,5 corta a arena ao meio com uma passagem lá no fundo: o Cuspidor tem de dar a volta.
        val p = arena { g -> for (y in 1..22) g[y][24] = '#' }
        val b = p.poe(CUSPIDOR, 6.0)
        assertFalse(p.linhaLivre(b.x, b.y, p.jogador.x, p.jogador.y))
        var viu = false
        repeat((40.0 / dt).toInt()) {
            val antes = b.fase
            p.passo(dt, Entrada())
            if (antes == Fase.ANDAR && b.fase == Fase.AVISO) {
                viu = true
                assertTrue("avisou sem linha de visão", p.linhaLivre(b.x, b.y, p.jogador.x, p.jogador.y))
            }
        }
        assertTrue("nunca achou linha de tiro", viu)
    }

    @Test fun cascoFechadoLevaPoucoEAbertoLevaMuito() {
        val p = arena()
        val fechado = p.poe(CASCO, 5.0)
        repeat(7) { fechado.levar(1, p) }
        assertEquals(1, fechado.vida) // 8 tiros de pistola para matar
        val forte = p.poe(CASCO, 5.0)
        forte.levar(6, p) // arma forte com o casco fechado: um terço
        assertEquals(6, forte.vida)
        val aberto = p.poe(CASCO, 6.0)
        aberto.fase = Fase.AVISO
        aberto.levar(1, p)
        assertEquals(4, aberto.vida)
        aberto.levar(1, p)
        assertTrue(aberto !in p.bichos) // 2 tiros de pistola com o casco aberto
        val recuando = p.poe(CASCO, 6.0)
        recuando.fase = Fase.RECUO
        recuando.levar(1, p)
        assertEquals(4, recuando.vida) // aberto também depois do golpe
    }

    @Test fun explosaoLevaCascoFechadoDeDanoCheio() {
        val p = arena()
        val c = p.poe(CASCO, 5.0)
        p.explodir(c.x, c.y, 1.0, 6)
        assertEquals(2, c.vida)
    }

    @Test fun comOJogadorAndandoOEstouroDaBolhaContaSoOVizinho() {
        val p = arena()
        p.andarUmPouco()
        p.poe(BOLHA, 1.5)
        p.poe(RASTEJO, 2.6, 0.5)
        p.rodar(BOLHA.aviso + 0.3)
        assertEquals("a Bolha que estoura sozinha não conta, o vizinho sim", 1, p.mortes)
    }

    @Test fun bolhaExplodeEmAreaEFereVizinhoEOJogador() {
        val p = arena()
        val bolha = p.poe(BOLHA, 1.5)
        val vizinho = p.poe(RASTEJO, 2.6, 0.5)
        val longe = p.poe(RASTEJO, 9.0)
        var vidaNaExplosao = 1000.0
        repeat(((BOLHA.aviso + 0.3) / dt).toInt()) {
            if (p.passo(dt, Entrada()).eventos.any { it.tipo == TipoDeEvento.EXPLOSAO } && vidaNaExplosao == 1000.0) vidaNaExplosao = p.jogador.vida
        }
        assertEquals(1000.0 - BOLHA.dano * p.dificuldade.dano, vidaNaExplosao, 1e-6)
        assertFalse(bolha in p.bichos)
        assertFalse("o vizinho devia morrer na explosão", vizinho in p.bichos)
        assertTrue(longe in p.bichos)
        assertEquals("parado, o estouro do ambiente não fecha a etapa (D6)", 0, p.mortes)
        // Morta a tiro, estoura também, e leva quem está em volta.
        val q = arena()
        q.jogador.angulo = 0.0
        val tiro = q.poe(BOLHA, 6.0)
        val ao_lado = q.poe(RASTEJO, 6.5, 0.8)
        q.rodar(0.6, Entrada(atirar = true))
        assertFalse(tiro in q.bichos)
        assertFalse(ao_lado in q.bichos)
        assertEquals(1000.0, q.jogador.vida, 0.0) // longe do alcance
    }

    private fun arenaComMoita() = arena(tema = "fornalha") { g -> for (y in 8..12) for (x in 24..28) g[y][x] = 'm' }

    @Test fun espreitaSomeNaMoitaESalta() {
        val p = arenaComMoita()
        p.jogador.x = 15.5; p.jogador.y = 10.5
        val b = Bicho(ESPREITA, 26.5, 10.5).also { p.bichos += it }
        p.passo(dt, Entrada())
        assertTrue(b.oculto)
        assertSame(SpritesDeBichos.VAZIO, b.tipo.sprite(b))
        // Fora da moita aparece.
        val q = arenaComMoita()
        val c = Bicho(ESPREITA, q.jogador.x + 8, q.jogador.y).also { q.bichos += it }
        q.passo(dt, Entrada())
        assertFalse(c.oculto)
        assertNotSame(SpritesDeBichos.VAZIO, c.tipo.sprite(c))
        // O bote cai onde o jogador estava: parado, leva; andando de lado, desvia.
        val parado = arena()
        val e1 = parado.poe(ESPREITA, 3.0)
        val aviso = (0..2).flatMap { parado.passo(dt, Entrada()).eventos }
        assertTrue(aviso.contains(Evento(TipoDeEvento.AVISO_DE_BICHO, "espreita")))
        parado.rodar(ESPREITA.aviso + 0.1)
        assertTrue(parado.jogador.vida < 1000)
        assertTrue("saltou até o jogador: ${parado.longe(e1)}", parado.longe(e1) < 1.3)
        assertTrue("caiu em cima dele e o sprite some: ${parado.longe(e1)}", parado.longe(e1) > 0.5)
        val desvia = arena()
        desvia.poe(ESPREITA, 3.0)
        desvia.passo(dt, Entrada())
        desvia.jogador.y += 3.0 // saiu do lugar durante o aviso
        desvia.rodar(ESPREITA.aviso + 0.1)
        assertEquals(1000.0, desvia.jogador.vida, 0.0)
    }

    @Test fun chefeSoltaRajadaEmLequeEChamaRastejos() {
        val p = arena()
        val chefe = p.poe(CHEFE_DO_EXEMPLO, 8.0)
        var leque = emptyList<Projetil>()
        repeat((CHEFE_DO_EXEMPLO.aviso * 2 / dt).toInt()) { p.passo(dt, Entrada()); if (leque.isEmpty() && p.projeteis.isNotEmpty()) leque = p.projeteis.toList() }
        assertEquals(7, leque.size)
        val angulos = leque.map { atan2(it.vy, it.vx) }
        assertTrue("ângulos distintos", angulos.toSet().size == 7 && angulos.max() - angulos.min() > 0.8)
        assertTrue(leque.all { it.doBicho && it.sprite == "rajada" })
        // A terceira rajada chama dois Rastejos.
        val q = arena().also { it.jogador.vida = 1e9 } // o bando do encontro não pode matá-lo e limpar os Rastejos
        val c = q.poe(CHEFE_DO_EXEMPLO, 8.0)
        val antes = q.bichos.count { it.tipo === RASTEJO }
        repeat((40.0 / dt).toInt()) { q.passo(dt, Entrada()); q.projeteis.clear(); if (c.golpes >= 3) return@repeat }
        assertTrue("golpes ${c.golpes}", c.golpes >= 3)
        assertTrue(q.bichos.count { it.tipo === RASTEJO } >= antes + 2)
        assertEquals(40, CHEFE_DO_EXEMPLO.vida)
        assertTrue(chefe in p.bichos)
    }

    /** Os Rastejos que o chefe chama nascem colados nele: se ele flanqueia por trás do jogador, a menos de 14 células, não vêm. */
    @Test fun osRastejosDoChefeNaoNascemAtrasEPerto() {
        for ((dx, chamou) in listOf(-8.0 to false, 8.0 to true)) {
            val p = arena().also { it.jogador.vida = 1e9; it.jogador.angulo = 0.0 }
            val chefe = p.poe(CHEFE_DO_EXEMPLO, dx).also { it.golpes = 2 }
            var t = 0.0
            while (chefe.golpes < 3 && t < 40.0) { p.passo(dt, Entrada()); p.projeteis.clear(); t += dt }
            assertTrue("o chefe não golpeou", chefe.golpes >= 3)
            assertEquals("chefe a $dx células", chamou, p.bichos.any { it.tipo === RASTEJO && hypot(it.x - chefe.x, it.y - chefe.y) < 2.0 })
        }
    }

    @Test fun chefeTemPeleSemMudarARegra() {
        val outra = Chefe("chefe-teste")
        assertEquals(CHEFE_DO_EXEMPLO.vida, outra.vida)
        assertEquals(CHEFE_DO_EXEMPLO.aviso, outra.aviso, 0.0)
    }

    @Test fun eliteTemDobroDeVidaAuraEDoDeLoot() {
        val p = arena().apply { andarUmPouco() }
        p.jogador.armas += Arma("pistola", "Teste", dano = 1, intervalo = 0.2, municao = 10)
        p.jogador.arma = p.jogador.armas.last()
        val comum = p.poe(RASTEJO, 5.0)
        val elite = p.poe(RASTEJO, 6.0, elite = true)
        assertEquals(2, comum.vida)
        assertEquals(4, elite.vida)
        assertNotSame(RASTEJO.sprite(comum), RASTEJO.sprite(elite))
        elite.levar(4, p)
        assertEquals(1, p.itens.count { it.tipo == TipoDeItem.VIDA }) // o elite sempre solta vida
        assertEquals(2, p.itens.count { it.tipo == TipoDeItem.MUNICAO }) // munição em dobro
    }

    @Test fun umEmDozeNasceEliteEUmEmSeisNoHard() {
        for ((dificuldade, esperado) in listOf(Dificuldade.NORMAL to 1 / 12.0, Dificuldade.HARD to 1 / 6.0)) {
            val p = arena()
            p.dificuldade = dificuldade
            p.bichosDoTema = listOf(RASTEJO)
            var total = 0
            var elites = 0
            repeat(30 * 4000) {
                if (it % 150 == 0) p.andarUmTrecho() // andando: parado, o bando seguinte não nasce
                val antes = p.bichos.size
                p.passo(dt, Entrada())
                p.bichos.drop(antes).forEach { total++; if (it.elite) elites++ }
                p.bichos.clear()
            }
            assertTrue("$dificuldade: só $total bichos", total > 300)
            assertEquals("$dificuldade", esperado, elites.toDouble() / total, 0.04)
            assertEquals(esperado, chanceDeElite(dificuldade), 1e-9)
        }
    }

    @Test fun bichoMortoCaiPorUmSegundoEDepoisSome() {
        val p = arena().apply { andarUmPouco() }
        val b = p.poe(RASTEJO, 4.0)
        b.levar(2, p)
        assertFalse(b in p.bichos)
        assertTrue(b in p.mortos && b.fase == Fase.MORRENDO)
        assertEquals(1, p.mortes)
        p.rodar(0.5)
        assertTrue(b in p.mortos)
        assertNotSame(RASTEJO.sprite(b), RASTEJO.quadros.andar[0].normal)
        p.rodar(TipoDeBicho.DURACAO_DA_MORTE)
        assertTrue(p.mortos.isEmpty())
        assertEquals(1, p.mortes)
    }

    @Test fun flancoEspalhaOsAngulosDeChegada() {
        val p = arena(48, 48)
        p.dificuldade = Dificuldade.HARD
        p.jogador.angulo = 0.0
        val grupo = List(8) { p.poe(RASTEJO, 11.0, (it - 3.5) * 0.4) }
        val chegada = mutableMapOf<Bicho, Double>()
        repeat((40.0 / dt).toInt()) {
            p.passo(dt, Entrada())
            for (b in grupo) if (b !in chegada && b.fase == Fase.AVISO) chegada[b] = atan2(b.y - p.jogador.y, b.x - p.jogador.x)
            if (p.jogador.vida < 1000) p.jogador.vida = 1000.0
        }
        assertEquals("nem todos chegaram: ${chegada.size}", grupo.size, chegada.size)
        // Quatro setores de 90°: frente, esquerda, trás, direita (em relação a leste, que era a frente).
        val setores = chegada.values.map { ((it + PI / 4 + 2 * PI).mod(2 * PI) / (PI / 2)).toInt() }.groupingBy { it }.eachCount()
        assertTrue("setores $setores", setores.size >= 3)
        assertTrue("fila: $setores", setores.values.max() <= chegada.size * 0.6)
    }

    @Test fun bichoQueAchaOAnguloDeChegadaNaoFicaIndoEVoltando() {
        // Quatro células à frente e duas ao lado: o ângulo dele fica na beira da tolerância, onde um vai e volta o prenderia.
        val p = arena()
        p.dificuldade = Dificuldade.HARD
        val b = p.poe(RASTEJO, 4.2, -2.0)
        var chegou = false
        repeat((10.0 / dt).toInt()) { p.passo(dt, Entrada()); if (b.fase == Fase.AVISO) chegou = true }
        assertTrue("o bicho nunca chegou: ${b.x - p.jogador.x},${b.y - p.jogador.y}", chegou)
    }

    @Test fun noEasyParteVemEmLinha() {
        // No EASY só metade flanqueia: o resto é DIRETO.
        val p = arena(48, 48)
        p.dificuldade = Dificuldade.EASY
        val grupo = List(8) { p.poe(RASTEJO, 11.0, (it - 3.5) * 0.4) }
        p.rodar(6.0)
        val diretos = grupo.filter { it.lado == Flanco.DIRETO }
        assertTrue("no EASY uns vêm em linha", diretos.isNotEmpty() && diretos.size < grupo.size)
    }

    @Test fun bichoDeLongeNaoVeAtravesDeParedeDeUmEMeio() {
        val p = arena { g -> for (y in 1..28) g[y][24] = '#' }
        val b = p.poe(CUSPIDOR, 6.0)
        p.rodar(2.0)
        assertTrue(p.projeteis.none { it.doBicho })
        assertEquals(Fase.ANDAR, b.fase)
    }

    @Test fun cadaTipoTemQuadrosDistintosESilhuetaPropria() {
        val tipos = listOf(RASTEJO, LIGEIRO, CUSPIDOR, CASCO, BOLHA, ESPREITA, CHEFE_DO_EXEMPLO)
        for (t in tipos) {
            val q = t.quadros
            assertEquals(4, q.andar.size)
            assertEquals(3, q.mortos.size)
            val unicos = (q.andar + q.aviso + q.mortos).map { it.normal.pixels.toList() }.toSet()
            assertTrue("${t.id}: quadros repetidos", unicos.size >= q.andar.size - 1 + q.aviso.size + q.mortos.size) // o passo de pés juntos repete uma vez
            assertTrue("${t.id}: o golpe tem desenho", q.golpe.normal.pixels.any { it ushr 24 != 0 })
            assertTrue("${t.id}: a dor é branca", q.andar[0].dor.pixels.filter { it ushr 24 != 0 }.all { (it and 0xFF) > 190 })
            assertTrue("${t.id}: a aura cresce o desenho", q.andar[0].aura[0].pixels.count { it ushr 24 != 0 } > q.andar[0].normal.pixels.count { it ushr 24 != 0 })
        }
        // Silhuetas que não se confundem: a sobreposição de dois tipos é bem menor que a de um tipo com ele mesmo.
        val mascara = tipos.associateWith { t -> t.quadros.andar[0].normal.pixels.map { it ushr 24 != 0 } }
        for (a in tipos) for (b in tipos) if (a.id < b.id) {
            val ma = mascara.getValue(a)
            val mb = mascara.getValue(b)
            val sobra = ma.indices.count { ma[it] && mb[it] }.toDouble() / ma.indices.count { ma[it] || mb[it] }
            assertTrue("${a.id} x ${b.id}: sobreposição ${"%.2f".format(sobra)}", sobra < 0.8)
        }
    }

    @Test fun avisoGolpeAndarEDorAparecemNoSprite() {
        val p = arena()
        for (t in listOf(RASTEJO, LIGEIRO, CUSPIDOR, CASCO, BOLHA, ESPREITA, CHEFE_DO_EXEMPLO)) {
            val b = p.poe(t, 6.0)
            val andando = t.sprite(b)
            b.fase = Fase.AVISO
            assertSame(t.quadros.aviso[0].normal, t.sprite(b))
            b.fase = Fase.RECUO
            b.tempo = 0.0
            assertSame(t.quadros.golpe.normal, t.sprite(b))
            b.fase = Fase.ANDAR
            b.dor = 0.0
            assertSame(t.quadros.andar[0].dor, t.sprite(b))
            b.dor = 9.0
            assertSame(andando, t.sprite(b))
        }
    }
}
