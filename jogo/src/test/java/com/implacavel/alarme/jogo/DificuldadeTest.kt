package com.implacavel.alarme.jogo

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** O que a dificuldade muda nos encontros (e o respiro, igual nas três): de onde o bando nasce, o tamanho do bando e a volta de uma morte. */
class DificuldadeTest {
    private val dt = 1.0 / 30

    /** Os instantes (s) em que um encontro nasce, com os bichos sumindo a cada passo e o jogador andando um trecho depois de cada bando (parado, o seguinte não nasce). */
    private fun encontros(d: Dificuldade, ate: Double, mapa: String = "grande", maximo: Int = Int.MAX_VALUE, manter: (Bicho) -> Boolean = { false }, aCada: (Partida) -> Unit = {}): List<Double> {
        val p = Partida(Mapa.carregar(mapa), 70, d, 1)
        p.jogador.vida = 1e9
        val instantes = mutableListOf<Double>()
        var t = 0.0
        while (t < ate && instantes.size < maximo) {
            if (t.mod(5.0) < dt) p.andarUmTrecho() // andando sempre: o tempo parado não conta para o forçado
            val e = p.passo(dt, Entrada())
            if (e.eventos.any { it.tipo == TipoDeEvento.NASCEU_ENCONTRO }) { instantes += t; aCada(p); p.andarUmTrecho() }
            p.bichos.removeAll { !manter(it) }
            t += dt
        }
        return instantes
    }

    @Test fun oProximoEncontroVemDepoisDoRespiro() {
        for (d in Dificuldade.entries) {
            val nasceu = encontros(d, 3 + Partida.RESPIRO * 2.5)
            assertEquals("$d: o primeiro encontro vem logo", 3.0, nasceu[0], 0.1)
            assertEquals("$d: o segundo vem depois do respiro", Partida.RESPIRO, nasceu[1] - nasceu[0], 0.1)
            assertEquals("$d: o terceiro também", Partida.RESPIRO, nasceu[2] - nasceu[1], 0.1)
        }
    }

    @Test fun oEncontroTemOTamanhoDaDificuldadeEHardEhMaiorQueNormal() {
        for (d in Dificuldade.entries) {
            val tamanhos = mutableListOf<Int>()
            encontros(d, 60.0) { tamanhos += it.bichos.size }
            tamanhos.removeAt(0) // o primeiro encontro é o aquecimento de 4 bichos
            assertTrue("$d: ${tamanhos.min()} a ${tamanhos.max()} bichos", tamanhos.all { it in d.minEncontro..d.maxEncontro })
            assertTrue("$d: o tamanho varia", tamanhos.toSet().size > 1)
        }
        assertTrue(Dificuldade.HARD.minEncontro > Dificuldade.NORMAL.minEncontro)
        assertTrue(Dificuldade.NORMAL.minEncontro > Dificuldade.EASY.maxEncontro)
    }

    /** O bando nasce de onde o jogador está: nenhum bicho atrás e a menos de 14 células em dificuldade alguma; só o HARD cerca por trás, de longe. Parado no nascer do `grande` e da fornalha, o EASY e o NORMAL vêm só da frente e dos lados (sem ponto à frente, de cara para uma parede, o bando espera: não vem de trás). */
    @Test fun oBandoNaoNasceAtrasEPertoEOHardCercaPorTrasDeLonge() {
        for (mapa in listOf("grande", "fornalha")) for (d in Dificuldade.entries) {
            val atras = mutableListOf<Double>()
            var todos = 0
            encontros(d, 120.0, mapa) { p ->
                for (b in p.bichos) {
                    todos++
                    if ((b.x - p.jogador.x) * cos(p.jogador.angulo) + (b.y - p.jogador.y) * sin(p.jogador.angulo) < 0) atras += hypot(b.x - p.jogador.x, b.y - p.jogador.y)
                    assertTrue("$d: bicho nasceu atrás e perto", !p.atrasEPerto(b.x, b.y))
                }
            }
            assertTrue("$mapa $d: poucos bichos ($todos)", todos > 30)
            if (d == Dificuldade.HARD) assertTrue("$mapa: o HARD cerca por trás só de longe: $atras", atras.all { it >= Partida.LONGE_DE_TRAS } && (mapa != "grande" || atras.isNotEmpty()))
            else assertTrue("$mapa $d: o bando vem só da frente e dos lados ($atras)", atras.isEmpty())
        }
    }

    /** Nenhum bicho de bando nasce a menos de [Partida.PISO_DE_NASCER] células do jogador, em direção alguma, em mapa algum (a emboscada da cidade e os reforços do chefe ficam fora: decisão do dono). */
    @Test fun nadaNasceAMenosDoPisoEmDirecaoAlguma() {
        for (mapa in listOf("grande", "fornalha", "cidade", "geleira", "deserto", "floresta")) for (d in Dificuldade.entries) {
            var todos = 0
            encontros(d, 120.0, mapa) { p ->
                for (b in p.bichos) {
                    todos++
                    assertTrue("$mapa $d: bicho nasceu a ${hypot(b.x - p.jogador.x, b.y - p.jogador.y)}", !p.pertoDemais(b.x, b.y))
                }
            }
            assertTrue("$mapa $d: poucos bichos ($todos)", todos > 0)
        }
    }

    /** Em 200 encontros por mapa, nenhuma bolha nasce a menos de [Partida.DISTANCIA_DA_BOLHA] células, nem mais de [Partida.MAX_BOLHAS] de uma vez, e só nos temas que a têm (a cidade e a geleira não). */
    @Test fun aBolhaSoNasceLongeEEmPoucas() {
        var total = 0
        for (mapa in listOf("grande", "fornalha", "cidade", "geleira", "deserto", "floresta")) {
            var n = 0
            var doMapa = 0
            encontros(Dificuldade.NORMAL, 3000.0, mapa, 200) { p ->
                n++
                val bolhas = p.bichos.filter { it.tipo === BOLHA }
                total += bolhas.size
                doMapa += bolhas.size
                assertTrue("$mapa: ${bolhas.size} bolhas de uma vez", bolhas.size <= Partida.MAX_BOLHAS)
                for (b in bolhas) assertTrue("$mapa: bolha nasceu a ${hypot(b.x - p.jogador.x, b.y - p.jogador.y)}", hypot(b.x - p.jogador.x, b.y - p.jogador.y) >= Partida.DISTANCIA_DA_BOLHA)
            }
            assertTrue("$mapa: só $n encontros", n >= 200)
            if (mapa == "cidade" || mapa == "geleira") assertEquals("$mapa: o tema não tem Bolha", 0, doMapa)
        }
        assertTrue("a bolha nasce às vezes ($total)", total > 0)
    }

    /** As bolhas que seguem vivas entre um bando e outro contam para o teto de [Partida.MAX_BOLHAS]: ele vale para o total, não por bando. */
    @Test fun oTetoDeBolhasContaAsQueJaEstaoVivas() {
        for (mapa in listOf("deserto", "fornalha")) encontros(Dificuldade.NORMAL, 3000.0, mapa, 200, { it.tipo === BOLHA }) { p ->
            assertTrue("$mapa: ${p.bichos.count { it.tipo === BOLHA }} bolhas vivas", p.bichos.count { it.tipo === BOLHA } <= Partida.MAX_BOLHAS)
        }
    }

    /** O bando nasce com caminho até o jogador (-1 é sem caminho ou além do [Partida.LIMITE_DO_CAMINHO]: longe demais), e nunca colado nele. */
    @Test fun oBandoNasceNaDistanciaCertaComCaminho() {
        for (d in Dificuldade.entries) {
            val distancias = mutableListOf<Double>()
            encontros(d, 60.0) { p -> p.bichos.forEach { distancias += p.caminhoAte(it.x, it.y) } }
            assertTrue("$d: um bicho nasceu sem caminho até o jogador ou longe demais (${distancias.min()})", distancias.all { it >= 0 })
            assertTrue("$d: um bicho nasceu a ${distancias.min()} células de caminho, perto demais", distancias.all { it >= 4 })
        }
    }

    /** Quem morre volta sem bicho e a um mapa quieto: o bando seguinte só nasce depois da calma de [Partida.CALMA_AO_VOLTAR] s (com o altar perto a espera dele não se soma a ela, a maior das duas vale) e é o pequeno do aquecimento, de 4 bichos (3 no HARD; depois cresce, ver [depoisDeVoltarOBandoCresceAoCheio]): o bando cheio do HARD derrubava de novo, em laço. */
    @Test fun quemMorreVoltaACalma() {
        for (d in Dificuldade.entries) for (comAltar in listOf(false, true)) {
            val p = Partida(Mapa.carregar("grande"), 70, d, 1)
            p.jogador.vida = 1e9
            var nasceu = -1.0
            var voltou = -1.0
            var seguinte = -1.0
            var tamanho = 0
            var t = 0.0
            while (t < 40 && seguinte < 0) {
                if (nasceu >= 0 && voltou < 0 && t >= nasceu + 1) p.jogador.vida = 0.0
                val tipos = p.passo(dt, Entrada()).eventos.map { it.tipo }
                if (TipoDeEvento.NASCEU_ENCONTRO in tipos) { if (nasceu < 0) nasceu = t else { seguinte = t; tamanho = p.bichos.size } }
                if (TipoDeEvento.VOLTOU in tipos) { voltou = t; p.jogador.vida = 1e9; p.andarUmTrecho(); if (comAltar) p.altar = Altar(p.jogador.x + 5, p.jogador.y, 0) }
                if (seguinte < 0) p.bichos.clear()
                t += dt
            }
            assertTrue("$d: não voltou", voltou > 0 && seguinte > 0)
            val espera = if (comAltar) maxOf(Partida.CALMA_AO_VOLTAR, Partida.ESPERA_COM_ALTAR) else Partida.CALMA_AO_VOLTAR
            assertEquals("$d (altar perto: $comAltar): o bando seguinte veio ${seguinte - voltou} s depois de voltar", espera, seguinte - voltou, 0.2)
            assertEquals("$d: o bando depois de voltar", if (d == Dificuldade.HARD) 3 else 4, tamanho)
        }
    }

    /** Depois de voltar da morte o bando cresce do aquecimento (3 no HARD) ao cheio em 120 s, e só depois disso vale o tamanho da dificuldade. */
    @Test fun depoisDeVoltarOBandoCresceAoCheio() {
        val d = Dificuldade.HARD
        val p = Partida(Mapa.carregar("grande"), 70, d, 1)
        p.jogador.vida = 1e9
        val tamanhos = mutableListOf<Pair<Double, Int>>()
        var voltou = -1.0
        var t = 0.0
        while (t < 200 && (voltou < 0 || t - voltou < 130)) {
            if (voltou < 0 && t > 4) p.jogador.vida = 0.0
            val tipos = p.passo(dt, Entrada()).eventos.map { it.tipo }
            if (TipoDeEvento.VOLTOU in tipos) { voltou = t; p.jogador.vida = 1e9 }
            if (voltou >= 0 && TipoDeEvento.NASCEU_ENCONTRO in tipos) tamanhos += t - voltou to p.bichos.size
            if (TipoDeEvento.VOLTOU in tipos || TipoDeEvento.NASCEU_ENCONTRO in tipos) p.andarUmTrecho()
            p.bichos.clear()
            t += dt
        }
        assertTrue("não voltou da morte", voltou >= 0)
        assertEquals("o primeiro bando depois de voltar", 3, tamanhos.first().second)
        assertTrue("em 40 s o bando ainda é menos que a metade do caminho até o cheio: $tamanhos", tamanhos.filter { it.first < 40 }.all { it.second <= 3 + (d.maxEncontro - 3) / 3 })
        assertTrue("em 125 s o bando é o cheio: $tamanhos", tamanhos.filter { it.first > 125 }.all { it.second in d.minEncontro..d.maxEncontro })
    }

    @Test fun oProximoEncontroEsperaOBandoCairMasNaoParaSempre() {
        val d = Dificuldade.NORMAL
        val vivos = { p: Partida -> while (p.bichos.size < 4) p.bichos += Bicho(RASTEJO, p.jogador.x + 5 * cos(p.jogador.angulo), p.jogador.y + 5 * sin(p.jogador.angulo)) } // um bando que não cai e está na luta
        val p = Partida(Mapa.carregar("grande"), 70, d, 1)
        p.jogador.vida = 1e9
        val nasceu = mutableListOf<Double>()
        var t = 0.0
        while (t < 40) {
            if (nasceu.isNotEmpty() && t.mod(5.0) < dt) { p.andarUmTrecho(); p.bichos.clear() } // andando: o tempo parado não conta para o forçado
            if (nasceu.isNotEmpty()) vivos(p)
            if (p.passo(dt, Entrada()).eventos.any { it.tipo == TipoDeEvento.NASCEU_ENCONTRO }) { nasceu += t; p.bichos.clear(); p.andarUmTrecho() }
            t += dt
        }
        assertTrue("o encontro seguinte nasceu em ${nasceu.getOrNull(1)} s com o bando de pé", nasceu.size == 2 && nasceu[1] - nasceu[0] in Partida.ESPERA_MAXIMA - 1..Partida.ESPERA_MAXIMA + 2)
    }

    /** Uma partida do "grande" com o aquecimento já nascido e sem bichos: o relógio do primeiro encontro não conta mais. */
    private fun depoisDoAquecimento(): Partida {
        val p = Partida(Mapa.carregar("grande"), 70, Dificuldade.NORMAL, 1)
        p.jogador.vida = 1e9
        checkNotNull(ateOProximo(p, 10.0)) { "o aquecimento não nasceu em 10 s" }
        p.bichos.clear()
        p.andarUmTrecho()
        return p
    }

    /** Os segundos até nascer o próximo encontro (null se não nasce em [ate]), com os bichos de [p] intactos. */
    private fun ateOProximo(p: Partida, ate: Double): Double? {
        var t = 0.0
        while (t < ate) { if (p.passo(dt, Entrada()).eventos.any { it.tipo == TipoDeEvento.NASCEU_ENCONTRO }) return t; t += dt }
        return null
    }

    /** Um bando velho a 20 células à frente dele, mais longe que [Partida.PERTO_DO_BANDO], não segura o seguinte (o recém-nascido, que ainda vem, segura: ver [oRecemNascidoSegurarOSeguinte]). */
    @Test fun oBandoLongeDaLutaNaoSeguraOSeguinte() {
        val p = depoisDoAquecimento()
        repeat(4) { p.bichos += Bicho(RASTEJO, p.jogador.x + 20, p.jogador.y).also { it.idade = 9.0 } }
        assertEquals(Partida.RESPIRO, ateOProximo(p, 5.0)!!, 0.1)
    }

    /** Com a vista girando mais de 1 rad/s o bando espera: nasceria no rumo de um olhar de passagem. Firmada a vista, nasce. */
    @Test fun oBandoEsperaAVistaFirmar() {
        val p = depoisDoAquecimento()
        var t = 0.0
        while (t < 5.0) {
            p.jogador.angulo += 2.0 * dt
            assertTrue("nasceu bando com a vista girando, em $t s", p.passo(dt, Entrada()).eventos.none { it.tipo == TipoDeEvento.NASCEU_ENCONTRO })
            t += dt
        }
        assertTrue("a vista firmou e o bando não nasceu", ateOProximo(p, 0.2) != null)
    }

    /** Quem gira o olhar sem parar não fica sem bando: o forçado (ESPERA_MAXIMA, 30 s) não espera a vista firmar. */
    @Test fun quemGiraSemPararRecebeOBandoForcado() {
        val p = depoisDoAquecimento()
        var t = 0.0
        while (t < 31.0 && p.passo(dt, Entrada()).eventos.none { it.tipo == TipoDeEvento.NASCEU_ENCONTRO }) {
            p.jogador.angulo += 2.0 * dt
            if (t.mod(5.0) < dt) p.andarUmTrecho() // andando: o tempo parado não conta para o forçado
            t += dt
        }
        assertTrue("girando sem parar, o bando não nasceu em 31 s", t < 31.0)
    }

    /** Com o altar a menos de 15 células o bando seguinte espera [Partida.ESPERA_COM_ALTAR]; com o altar longe (quem caça fora da trilha), só o [Partida.RESPIRO]. */
    @Test fun soOAltarPertoSeguraOBando() {
        val perto = depoisDoAquecimento().also { it.altar = Altar(it.jogador.x + 5, it.jogador.y, 0) }
        assertEquals(Partida.ESPERA_COM_ALTAR, ateOProximo(perto, 12.0)!!, 0.1)
        val longe = depoisDoAquecimento().also { it.altar = Altar(it.jogador.x + 40, it.jogador.y, 0) }
        assertEquals(Partida.RESPIRO, ateOProximo(longe, 12.0)!!, 0.1)
    }

    /** O bando recém-nascido (menos de 5 s), ainda longe, conta como na luta: o bando seguinte não nasce em cima dele. */
    @Test fun oRecemNascidoSegurarOSeguinte() {
        val p = depoisDoAquecimento()
        repeat(4) { p.bichos += Bicho(RASTEJO, p.jogador.x + 20, p.jogador.y) }
        assertNull("o bando seguinte não nasce com o recém-nascido ainda com menos de 5 s", ateOProximo(p, 4.5))
    }

    /** O bando que ficou para trás, longe e velho, só some quando o seguinte não cabe no teto de vivos (o mais longe primeiro); com vaga, fica (quem ainda vem a esta hora volta à luta). */
    @Test fun oBandoQueFicouParaTrasSomeSoSeOSeguinteNaoCabe() {
        val p = depoisDoAquecimento()
        p.jogador.x += 40
        p.jogador.angulo = 0.0
        val minimo = Dificuldade.NORMAL.minEncontro
        val longe = List(Partida.MAX_VIVOS - minimo) { Bicho(RASTEJO, p.jogador.x - 20, p.jogador.y).also { it.idade = 7.0; it.foraDaTela = 3.0 } }.also { p.bichos += it }
        p.passo(dt, Entrada())
        assertEquals("com vaga para o bando seguinte ninguém some", Partida.MAX_VIVOS - minimo, p.bichos.size)
        val maisPerto = List(2) { Bicho(RASTEJO, p.jogador.x - 14, p.jogador.y).also { it.idade = 7.0; it.foraDaTela = 3.0 } }.also { p.bichos += it }
        val recem = Bicho(RASTEJO, p.jogador.x - 20, p.jogador.y).also { p.bichos += it }
        val visto = Bicho(RASTEJO, p.jogador.x - 22, p.jogador.y).also { it.idade = 7.0; it.foraDaTela = 1.0; p.bichos += it } // saiu da tela há 1 s, e o mais longe: sem a regra seria o primeiro a sumir
        p.passo(dt, Entrada())
        assertEquals("sem vaga, os 4 mais longe (a 20 células) somem", Partida.MAX_VIVOS - minimo, p.bichos.size)
        assertEquals("os que somem são os de 20 células, não os de 14", 4, longe.count { it !in p.bichos })
        assertTrue("os de 14 células e o recém-nascido ficam", recem in p.bichos && p.bichos.containsAll(maisPerto))
        assertTrue("quem saiu da tela há menos de 2 s fica", visto in p.bichos)
    }

    @Test fun osProjeteisDoBichoSeguemADificuldade() {
        fun velocidade(d: Dificuldade): Double {
            val p = Partida(Mapa.carregar("exemplo"), 70, d, 1)
            p.jogador.x = 10.5; p.jogador.y = 10.5
            val cuspidor = Bicho(CUSPIDOR, 16.5, 10.5)
            p.bichos += cuspidor
            cuspidor.fase = Fase.AVISO
            cuspidor.tempo = CUSPIDOR.aviso * d.aviso
            p.passo(dt, Entrada())
            return p.projeteis.first { it.doBicho }.let { hypot(it.vx, it.vy) }
        }
        assertEquals(4.5 * Dificuldade.EASY.projetil, velocidade(Dificuldade.EASY), 1e-9)
        assertEquals(4.5 * Dificuldade.HARD.projetil, velocidade(Dificuldade.HARD), 1e-9)
        assertTrue(Dificuldade.HARD.projetil > Dificuldade.NORMAL.projetil && Dificuldade.NORMAL.projetil > Dificuldade.EASY.projetil)
    }

    /** Sem bicho perto, a rua não fica vazia por mais que o respiro (depois do primeiro bando): o bando seguinte nasce dentro dele, ou, sem região com carga à frente, em [Partida.ESPERA_MAXIMA] s. */
    @Test fun aRuaNuncaFicaVaziaPorMaisQueAEsperaMaxima() {
        for (d in Dificuldade.entries) {
            val p = Partida(Mapa.carregar("grande"), 70, d, 1)
            p.jogador.vida = 1e9
            var t = 0.0
            var ultimo = -1.0
            var maior = 0.0
            while (t < 400) {
                p.passo(dt, Entrada())
                t += dt
                if (p.bichos.isNotEmpty()) { if (ultimo >= 0) maior = maxOf(maior, t - ultimo); ultimo = t; p.bichos.clear(); p.andarUmTrecho() }
            }
            assertTrue("$d: ficou $maior s sem bicho vivo, mais que a espera de ${Partida.ESPERA_MAXIMA} s", maior <= Partida.ESPERA_MAXIMA + 0.2)
        }
    }

    /** Andando (parado o bando não nasce, a escada de bipes é quem cobra), o bando nasce no mesmo anel de 14 a 16 células (o centro) e espalhado em 1,5: nenhum bicho a menos de 12 células do jogador. */
    @Test fun oBandoNaoColaNoJogador() {
        for (d in Dificuldade.entries) {
            val distancias = mutableListOf<Double>()
            encontros(d, 60.0) { p -> distancias += p.bichos.minOf { hypot(it.x - p.jogador.x, it.y - p.jogador.y) } }
            assertTrue("$d: só ${distancias.size} encontros", distancias.size >= 3)
            assertTrue("$d: um bicho nasceu a ${distancias.min()} células do jogador", distancias.all { it >= 12.0 })
        }
    }

    /** O encontro e o bicho solto nascem com a vida do tipo (o elite, o dobro) em toda dificuldade: a dificuldade não faz esponja de bala. */
    @Test fun aVidaDosBichosNaoSegueADificuldade() {
        for (d in Dificuldade.entries) {
            val p = Partida(Mapa.carregar("grande"), 70, d, 1)
            p.jogador.vida = 1e9
            var vistos = 0
            repeat(30 * 400) {
                if (it % 150 == 0) p.andarUmTrecho()
                p.passo(dt, Entrada())
                p.bichos.forEach { vistos++; assertEquals("$d: ${it.tipo.id}", it.tipo.vida * (if (it.elite) 2 else 1), it.vida.toInt()) }
                p.bichos.clear()
            }
            assertTrue("$d: só $vistos bichos", vistos > 20)
        }
    }

    /** A fração das mortes de elite que soltam vida, com a mesma semente. */
    private fun vidaDoElite(d: Dificuldade): Double {
        val p = Partida(Mapa.carregar("grande"), 70, d, 1).apply { andarUmPouco() } // parado, a morte do ambiente não conta
        repeat(2000) { p.matar(Bicho(RASTEJO, p.jogador.x, p.jogador.y, elite = true)) }
        return p.itens.count { it.tipo == TipoDeItem.VIDA } / 2000.0
    }

    /** D6: parado e sem tocar, nenhuma dificuldade fecha a etapa, nem pelo estouro da Bolha e do barril (a morte do ambiente só conta com o jogador andando). */
    @Test fun paradoSemTocarNinguemFechaAEtapa() {
        for (id in listOf("floresta", "fornalha", "deserto")) for (d in Dificuldade.entries) {
            val p = Partida(Mapa.carregar(id), 70, d, 3).also { it.jogador.vida = 1e9 }
            repeat(30 * 60 * 20) { p.passo(dt, Entrada()); p.jogador.vida = 1e9 }
            assertEquals("$id $d: 20 min parado", 0, p.mortes)
        }
    }

    /** Parado, sem andar, o bando seguinte não nasce (o aquecimento do começo vem sempre); andando [Partida.ANDADA] células, nasce no respiro. */
    @Test fun paradoOProximoBandoNaoNasce() {
        for (d in Dificuldade.entries) {
            val p = Partida(Mapa.carregar("grande"), 250, d, 1).also { it.jogador.vida = 1e9 }
            assertNotNull("$d: o aquecimento não nasceu", ateOProximo(p, 10.0))
            p.bichos.clear()
            assertNull("$d: nasceu bando com o jogador parado", ateOProximo(p, 120.0))
            p.andarUmTrecho()
            assertTrue("$d: andou e o bando não veio", ateOProximo(p, 5.0)!! <= Partida.RESPIRO + 0.1)
        }
    }

    /** Andar em círculo de raio 2 por 120 s (o detector o vê andando) não gera bando: o forçado de [Partida.ESPERA_MAXIMA] s também pede [Partida.ANDADA] células em linha reta. */
    @Test fun andarEmCirculoNoLugarNaoGeraBando() {
        for (d in Dificuldade.entries) {
            val p = Partida(Mapa.carregar("grande"), 250, d, 1).also { it.jogador.vida = 1e9 }
            assertNotNull("$d: o aquecimento não nasceu", ateOProximo(p, 10.0))
            p.bichos.clear()
            val (x, y) = p.jogador.x to p.jogador.y
            var t = 0.0
            while (t < 120.0) {
                p.jogador.x = x + 2 * cos(t * 2); p.jogador.y = y + 2 * sin(t * 2)
                assertTrue("$d: nasceu bando andando em círculo, em $t s", p.passo(dt, Entrada()).eventos.none { it.tipo == TipoDeEvento.NASCEU_ENCONTRO })
                t += dt
            }
        }
    }

    /** Voltar ao altar, longe de onde o último bando nasceu, não conta como andar: parado depois de renascer, o mapa fica quieto. */
    @Test fun renascerNaoContaComoAndar() {
        val p = Partida(Mapa.carregar("grande"), 250, Dificuldade.NORMAL, 1).also { it.jogador.vida = 1e9 }
        ateOProximo(p, 10.0)
        p.bichos.clear() // o bando caiu
        p.andarUmTrecho()
        assertNotNull(ateOProximo(p, 5.0))
        p.jogador.vida = 1.0
        p.ferir(1000.0)
        assertNull("nasceu bando com o jogador parado depois de renascer", ateOProximo(p, 120.0))
    }

    /** O bando forçado só conta o tempo andado: quem anda uma vez e para diante de um bando preso (5 células à frente) não ganha outro em 40 s. */
    @Test fun oForcadoNaoContaOTempoParado() {
        val p = depoisDoAquecimento()
        var t = 0.0
        while (t < 40) {
            while (p.bichos.size < 4) p.bichos += Bicho(RASTEJO, p.jogador.x + 5 * cos(p.jogador.angulo), p.jogador.y + 5 * sin(p.jogador.angulo))
            assertTrue("nasceu bando com o jogador parado em $t s", p.passo(dt, Entrada()).eventos.none { it.tipo == TipoDeEvento.NASCEU_ENCONTRO })
            t += dt
        }
    }

    /** A etapa fecha para quem anda (nos mapas reais, com a meta de 250, quem a fecha é o forçado na região limpa: andando, o maior vão é de 20,0 a 22,6 s): com a meta além da carga de todas as regiões, as limpas voltam a encher (a carga do mapa sobe) e nasce bando sem parar. */
    @Test fun quemAndaNuncaFicaSemBicho() {
        val p = Partida(Mapa.carregar("exemplo"), 5000, Dificuldade.NORMAL, 1).also { it.jogador.vida = 1e9 }
        var antes = p.cargas.sum()
        var encheu = false
        var bandos = 0
        repeat(30 * 600) {
            if (it % 150 == 0) p.andarUmTrecho()
            if (p.passo(dt, Entrada()).eventos.any { e -> e.tipo == TipoDeEvento.NASCEU_ENCONTRO }) bandos++
            p.bichos.clear()
            if (p.cargas.sum() > antes) encheu = true
            antes = p.cargas.sum()
        }
        assertTrue("só $bandos bandos em 600 s", bandos > 10)
        assertTrue("nenhuma região limpa voltou a encher", encheu)
    }

    @Test fun oEliteDoHardNaoAnulaARaridadeDaVida() {
        assertEquals(1.0, vidaDoElite(Dificuldade.NORMAL), 1e-9)
        assertEquals(Dificuldade.HARD.chanceDeVida, vidaDoElite(Dificuldade.HARD), 0.02)
    }

    @Test fun osNumerosDoHardSaoDeVerdade() {
        val h = Dificuldade.HARD
        val n = Dificuldade.NORMAL
        assertTrue("o dano do HARD é no máximo 2x o do NORMAL", h.dano >= 1.6 && h.dano > n.dano && n.dano >= 1.0 && h.dano <= 2 * n.dano)
        assertTrue("nenhum bicho comum derruba de vida cheia com um golpe", TEMAS.flatMap { it.bichos + it.chefe }.all { it.dano * h.dano < 100 })
        assertTrue(h.chanceDeVida <= 0.08 && h.chanceDeVida < n.chanceDeVida)
        assertTrue(h.velocidade >= 1.25 && h.projetil >= 1.3 * n.projetil && h.aviso <= 0.75)
        assertTrue("o bando do HARD é pelo menos 1,25x o do NORMAL", h.minEncontro + h.maxEncontro >= 1.25 * (n.minEncontro + n.maxEncontro) && h.grupos > n.grupos)
        assertEquals(1.0 / 6, chanceDeElite(h), 1e-9)
        assertTrue(Dificuldade.EASY.autoFire && !n.autoFire && !h.autoFire)
    }

    /** Nenhum golpe (nem a explosão do barril) tira mais que o teto de vida cheia (e golpes no mesmo instante não somam além dele), e um golpe não destrói o buggy nem o carro. */
    @Test fun umGolpeNaoDerrubaDeVidaCheiaNemDestroiUmVeiculo() {
        for (d in Dificuldade.entries) {
            val p = Partida(Mapa.carregar("deserto"), 70, d, 1)
            repeat(5) { p.ferir(1000.0) }
            assertTrue("$d: um golpe deixou o piloto com ${p.jogador.vida}", p.jogador.vida >= 60)
            val v = p.veiculos.first()
            p.jogador.x = v.x; p.jogador.y = v.y
            p.passo(dt, Entrada(dirigir = true))
            val antes = p.dirigindo!!.vida
            p.ferir(1000.0)
            assertTrue("$d: um golpe destruiu o veículo (${p.dirigindo?.vida})", p.dirigindo != null && p.dirigindo!!.vida >= antes - 60)
        }
    }

    /** Com a vida acima de um quarto, nenhum golpe mata (sobra 1); abaixo disso ele pode. */
    @Test fun aVidaBaixaTemOAvisoAntesDeCair() {
        val p = Partida(Mapa.carregar("deserto"), 70, Dificuldade.HARD, 1)
        p.jogador.vida = 30.0
        p.ferir(1000.0)
        assertTrue("morreu de vida 30", p.jogador.vida >= 1.0)
        repeat(90) { p.passo(dt, Entrada()) } // passou o aviso e a graça
        p.jogador.vida = 20.0
        p.ferir(1000.0)
        assertTrue("sobreviveu abaixo do aviso", p.jogador.vida <= 0.0)
    }

    /** O golpe ou a lava que põe o jogador na vida baixa, ou o golpe que o segura no piso, dá uma graça sem dano: da vida cheia a zero leva no mínimo 2,5 s, com golpe a cada quadro ou espaçado aos 0, 0,5 e 2,0 s (o pior caso do aviso). */
    @Test fun daVidaCheiaAZeroLevaDoisSegundosEMeio() {
        for (d in Dificuldade.entries) for (espacado in listOf(false, true)) {
            val p = Partida(Mapa.carregar("deserto"), 70, d, 1)
            repeat(30) { p.passo(dt, Entrada()) } // a janela do teto já abriu
            var t = 0.0
            var quadro = 0
            while (t < 60) {
                if (!espacado || quadro == 0 || quadro == 15 || quadro >= 60) p.ferir(1000.0)
                quadro++
                if (p.jogador.vida <= 0.0) break
                p.passo(dt, Entrada())
                t += dt
            }
            assertTrue("$d espaçado=$espacado: da vida cheia a zero em $t s", t in 2.5..60.0)
        }
    }

    /** Golpes no mesmo quadro não derrubam quem estava acima de [VIDA_BAIXA]: o piso de 1 ou a graça seguram. */
    @Test fun doisGolpesSeguidosNaoDerrubamQuemEstavaBem() {
        val p = Partida(Mapa.carregar("deserto"), 70, Dificuldade.NORMAL, 1)
        p.jogador.vida = 35.0
        p.ferir(7.0)
        p.ferir(10.0)
        p.ferir(40.0)
        assertTrue("dois golpes no mesmo quadro derrubaram (${p.jogador.vida})", p.jogador.vida >= 1.0)
    }

    /** O encontro forçado com o bando ainda de pé nunca passa do teto de bichos vivos. */
    @Test fun oEncontroNuncaPassaDoTetoDeBichosVivos() {
        val p = Partida(Mapa.carregar("grande"), 70, Dificuldade.HARD, 1)
        p.jogador.vida = 1e9
        var maior = 0
        var t = 0.0
        while (t < 60.0) {
            while (p.bichos.size < Partida.MAX_VIVOS - 1) p.bichos += Bicho(RASTEJO, p.jogador.x + 20, p.jogador.y)
            p.passo(dt, Entrada())
            maior = maxOf(maior, p.bichos.size)
            t += dt
        }
        assertTrue("chegou a $maior bichos vivos", maior <= Partida.MAX_VIVOS)
    }
}
