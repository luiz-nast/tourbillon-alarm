package com.implacavel.alarme.jogo

import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** O carro e o buggy: dirigir, inércia, colisão, atropelar, vida própria, explosão, reaparecer, o 1/3 do detector, sprites e capô. */
class VeiculosTest {
    private val dt = 1.0 / 30

    /** Um bairro de teste (`veiculos`, fora do índice) com o jogador de pé ao lado de um carro. */
    private fun partida() = Partida(Mapa.carregar("veiculos"), 70, Dificuldade.NORMAL, 1).also { it.jogador.x = 8.5 }

    /** Já dentro do carro, virado para leste, na rua de cima. */
    private fun dentro(): Partida = partida().also {
        it.passo(dt, Entrada(dirigir = true))
        it.jogador.angulo = 0.0
        it.jogador.vida = 1e9
        assertNotNull(it.dirigindo)
    }

    private fun correr(p: Partida, segundos: Double, entrada: Entrada = Entrada(andarY = 1.0)) = repeat((segundos / dt).toInt()) { p.passo(dt, entrada) }

    @Test fun entraESaiPeloBotao() {
        val p = partida()
        val carro = p.veiculos.minBy { hypot(it.x - p.jogador.x, it.y - p.jogador.y) }
        assertTrue(p.passo(dt, Entrada()).podeDirigir)
        assertTrue(p.passo(dt, Entrada(dirigir = true)).emVeiculo)
        assertTrue(p.dirigindo === carro && carro !in p.veiculos)
        carro.vida = 77.0
        assertFalse(p.passo(dt, Entrada(dirigir = true)).emVeiculo) // o mesmo botão sai
        assertTrue(carro in p.veiculos && carro.vida == 77.0 && p.jogador.vida > 0)
        assertTrue("desceu ao lado, não em cima", hypot(p.jogador.x - carro.x, p.jogador.y - carro.y) in 0.9..1.3)
        assertTrue(p.cabe(p.jogador.x, p.jogador.y))
    }

    @Test fun naoTemLimiteDeTempo() {
        val p = dentro()
        repeat(30 * 120) { p.bichos.clear(); p.passo(dt, Entrada()) }
        assertNotNull(p.dirigindo)
    }

    @Test fun aceleraComInerciaEFicaMaisLentoNaRe() {
        val p = dentro()
        val v = p.dirigindo!!
        correr(p, 0.3)
        assertTrue("não chega à velocidade máxima de uma vez", v.frente in 1.0..CARRO.velocidade - 2)
        correr(p, 3.0)
        assertEquals(CARRO.velocidade, v.frente, 0.6)
        val solto = v.frente
        p.passo(dt, Entrada())
        correr(p, 0.5, Entrada())
        assertTrue("solto, ele continua rolando e perde velocidade", v.frente in 0.3 * solto..0.8 * solto)
        val re = dentro().also { correr(it, 2.0, Entrada(andarY = -1.0)) }.dirigindo!!
        assertTrue(re.frente < -2 && re.frente > -CARRO.velocidade * 0.5)
    }

    @Test fun curvaForteDerrapa() {
        val p = dentro()
        val v = p.dirigindo!!
        correr(p, 3.0)
        correr(p, 0.5, Entrada(andarY = 1.0, virar = 1.0))
        val lado = -v.vx * sin(v.angulo) + v.vy * cos(v.angulo)
        assertTrue("o carro anda de lado ($lado) além de para a frente", abs(lado) > 0.8 && v.frente > 3)
        assertTrue(v.angulo > 0.2)
    }

    private fun corredor() = Mapa.ler(
        "id: c\nnome: C\ntema: exemplo\nnascer: 3 2\nmarco: 10 2\ncircuito: 3,2 20,2\nlegenda:\n.: piso=grama\n#: parede=pedra altura=1.5\nC: piso=grama objeto=carro\n" +
            "grade:\n" + "#".repeat(30) + "\n#" + ".".repeat(28) + "#\n#.C" + ".".repeat(26) + "#\n#" + ".".repeat(28) + "#\n" + "#".repeat(30),
    )

    @Test fun naoAtravessaParedeNemDepressa() {
        val p = Partida(corredor(), 70, Dificuldade.NORMAL, 1)
        p.jogador.vida = 1e9
        p.passo(dt, Entrada(dirigir = true))
        val v = p.dirigindo!!
        p.jogador.angulo = 0.0
        repeat(30 * 8) { p.bichos.clear(); p.passo(dt, Entrada(andarY = 1.0)); assertTrue("x=${v.x}", v.x < 29 - v.tipo.raio + 1e-6) }
        assertTrue("o impacto tira vida do veículo", v.vida < v.tipo.vida)
        assertEquals(1e9, p.jogador.vida, 1e-3) // quem apanha é o carro
        v.x = 20.0; v.y = 2.5; v.vx = 200.0; v.vy = 0.0 // um passo de 0,05 s anda 10 células
        p.jogador.x = v.x; p.jogador.y = v.y
        p.passo(0.05, Entrada(andarY = 1.0))
        assertTrue("atravessou: x=${v.x}", v.x < 29 - v.tipo.raio + 1e-6)
    }

    @Test fun atropelarMataEContaComoAtropelar() {
        val p = dentro()
        val b = Bicho(RASTEJO, p.jogador.x + 6, p.jogador.y).also { p.bichos += it }
        repeat(30 * 4) { if (b in p.bichos) p.passo(dt, Entrada(andarY = 1.0)) }
        assertFalse(b in p.bichos)
        assertEquals(1, p.mortes)
        assertEquals(1, p.abatidos[Partida.ATROPELAR])
        assertNull(p.abatidos["pistola"])
    }

    @Test fun encostarParadoNaoMata() {
        val p = dentro()
        p.bichos += Bicho(RASTEJO, p.jogador.x + 0.5, p.jogador.y)
        repeat(3) { p.passo(dt, Entrada()) }
        assertEquals(0, p.mortes)
    }

    @Test fun bichoQueAguentaLevaOGolpeECustaVidaAoVeiculo() {
        val p = dentro()
        val v = p.dirigindo!!
        val chefe = Bicho(CHEFE_DO_EXEMPLO, p.jogador.x + 1.2, p.jogador.y).also { p.bichos += it }
        v.vx = 6.0
        p.passo(dt, Entrada(andarY = 1.0))
        assertEquals(CHEFE_DO_EXEMPLO.vida - 8, chefe.vida)
        assertTrue(v.vida < v.tipo.vida)
    }

    @Test fun bichosAtacamOVeiculoNaoOJogador() {
        val p = dentro()
        val v = p.dirigindo!!
        p.bichos += Bicho(RASTEJO, p.jogador.x + 0.7, p.jogador.y).also { it.fase = Fase.AVISO; it.tempo = 0.59 }
        repeat(4) { p.passo(dt, Entrada()) }
        assertEquals(CARRO.vida - 10, v.vida, 1e-6)
        assertEquals(1e9, p.jogador.vida, 1e-3)
    }

    /** Um tiro de bicho no carro com [vida] restando: sai do carro e explode no mesmo passo. */
    private fun destruir(p: Partida): List<Evento> {
        p.dirigindo!!.vida = 1.0
        p.projeteis += Projetil(p.jogador.x, p.jogador.y, 0.0, 0.0, 10, 0.0, "bicho", doBicho = true)
        return p.passo(dt, Entrada()).eventos
    }

    @Test fun explodeQuandoAVidaAcabaEFereQuemEstaPerto() {
        val p = dentro()
        val perto = Bicho(RASTEJO, p.jogador.x + 1.0, p.jogador.y + 1.0).also { p.bichos += it }
        val eventos = destruir(p)
        assertTrue(eventos.any { it.tipo == TipoDeEvento.EXPLOSAO })
        assertNull(p.dirigindo)
        assertTrue("o jogador sente a explosão", p.jogador.vida < 1e9)
        assertFalse(perto in p.bichos)
    }

    @Test fun veiculoDestruidoVoltaLongeDepoisDeTrintaSegundos() {
        val p = dentro()
        p.dirigindo!!.let { it.x = 40.5; it.y = 5.5; p.jogador.x = it.x; p.jogador.y = it.y } // longe da vaga de onde saiu
        val antes = p.veiculos.size
        destruir(p)
        repeat((29.0 / dt).toInt()) { p.bichos.clear(); p.passo(dt, Entrada()) }
        assertEquals("ainda não", antes, p.veiculos.size)
        repeat((2.0 / dt).toInt()) { p.bichos.clear(); p.passo(dt, Entrada()) }
        assertEquals(antes + 1, p.veiculos.size)
        val novo = p.veiculos.maxBy { hypot(it.x - p.jogador.x, it.y - p.jogador.y) }
        assertTrue("reapareceu perto do jogador", hypot(novo.x - p.jogador.x, novo.y - p.jogador.y) >= 24)
        assertEquals(novo.tipo.vida, novo.vida, 1e-9)
    }

    @Test fun semVagaLivreELongeNaoReaparece() {
        val p = dentro() // as outras três vagas têm carro; a de onde este saiu está perto do jogador
        val antes = p.veiculos.size
        destruir(p)
        repeat((40.0 / dt).toInt()) { p.bichos.clear(); p.passo(dt, Entrada()) }
        assertEquals(antes, p.veiculos.size)
    }

    @Test fun veiculoContaUmTercoDaDistanciaNoDetector() {
        val aPe = partida()
        assertTrue((1..45).map { aPe.passo(dt, Entrada(andarY = 1.0)).andando }.last()) // 4,5 células a pé
        val p = dentro()
        val x0 = p.jogador.x
        var andou = false
        while (p.jogador.x - x0 < 8.0) andou = p.passo(dt, Entrada(andarY = 1.0)).andando || andou
        assertFalse("8 células de carro valem 2,7: não chega a 3", andou)
        while (p.jogador.x - x0 < 12.0) andou = p.passo(dt, Entrada(andarY = 1.0)).andando || andou
        assertTrue("12 células de carro valem 4", andou)
    }

    @Test fun dentroDoVeiculoSoAPistolaAtira() {
        val p = dentro()
        p.jogador.arma = Arma("rifle", "Rifle", dano = 5, intervalo = 0.1)
        val b = Bicho(RASTEJO, p.jogador.x + 8, p.jogador.y).also { p.bichos += it }
        repeat(30 * 2) { if (b in p.bichos) p.passo(dt, Entrada(atirar = true)) }
        assertEquals(1, p.abatidos["pistola"])
        assertNull(p.abatidos["rifle"])
    }

    @Test fun carroEstacionadoFicaAlinhadoComARua() {
        val p = partida()
        val c = p.veiculos.first { it.tipo === CARRO && it.x < 10 } // rua de cima, que corre de leste a oeste
        assertEquals(1.0, cos(c.angulo), 1e-9)
        val d = p.veiculos.first { it.tipo === CARRO && it.x > 60 } // rua da direita, de norte a sul
        assertEquals(1.0, abs(sin(d.angulo)), 1e-9)
    }

    @Test fun osOitoAngulosSaoOitoImagens() {
        for (tipo in VEICULOS) {
            assertEquals(8, tipo.sprites.size)
            assertEquals(8, tipo.sprites.map { it.pixels.toList() }.toSet().size)
            tipo.sprites.forEach { s -> assertTrue(s.pixels.count { it ushr 24 != 0 } in 400..3600) }
        }
        val v = VeiculoNoMapa(CARRO, 10.0, 10.0, 0.0) // nariz a leste
        assertTrue("de trás", v.sprite(0.0, 10.0) === CARRO.sprites[0])
        assertTrue("de frente", v.sprite(20.0, 10.0) === CARRO.sprites[4])
        assertTrue("de lado, nariz à direita de quem olha para leste... visto do sul", v.sprite(10.0, 20.0) === CARRO.sprites[2])
        assertTrue("visto do norte, o nariz fica à esquerda", v.sprite(10.0, 0.0) === CARRO.sprites[6])
    }

    @Test fun capoApareceNoLugarDaArma() {
        val executor = Executors.newSingleThreadExecutor()
        val p = dentro()
        correr(p, 1.0)
        val w = 320
        val h = 180
        val com = IntArray(w * h)
        Render(executor).renderizar(com, w, h, p)
        p.sair()
        val sem = IntArray(w * h)
        Render(executor).renderizar(sem, w, h, p)
        executor.shutdownNow()
        val i = (h * 0.92).toInt() * w + w / 2
        val c = com[i]
        assertTrue("o capô é da cor do carro", ((c shr 16) and 255) > 2 * ((c shr 8) and 255))
        assertTrue(com.contentEquals(sem).not())
    }

    @Test fun pilotoDirigeEAtropelaSemPrender() {
        val p = partida()
        val piloto = Piloto(dirige = true)
        val medidor = Medidor(p)
        repeat(30 * 120) { medidor.passo(dt, p.passo(dt, piloto.entrada(p))) }
        val m = medidor.resultado()
        println("veiculos 120 s: $m")
        assertTrue("o piloto devia entrar no carro", p.dirigindo != null || p.abatidos.isNotEmpty())
        assertTrue("atropelou ${p.abatidos}", (p.abatidos[Partida.ATROPELAR] ?: 0) >= 3)
        assertTrue(PI > 3)
    }
}
