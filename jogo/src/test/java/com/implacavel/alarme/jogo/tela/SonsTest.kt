package com.implacavel.alarme.jogo.tela

import com.implacavel.alarme.jogo.Bicho
import com.implacavel.alarme.jogo.Dificuldade
import com.implacavel.alarme.jogo.Entrada
import com.implacavel.alarme.jogo.Evento
import com.implacavel.alarme.jogo.Jogador
import com.implacavel.alarme.jogo.Mapa
import com.implacavel.alarme.jogo.Partida
import com.implacavel.alarme.jogo.RASTEJO
import com.implacavel.alarme.jogo.TEMAS
import com.implacavel.alarme.jogo.TipoDeEvento
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A síntese (determinística, sem estourar), a mistura (vozes, prioridade, distância, lado) e o caminho do evento ao som. */
class SonsTest {
    private val banco = Banco()
    private val bichos = listOf("rastejo", "ligeiro", "cuspidor", "casco", "bolha", "espreita", "chefe")
    private val armas = listOf("pistola", "escopeta", "metralha", "arpao", "morteiro", "raio", "lanca-chamas", "rifle")

    private fun pico(a: FloatArray) = a.maxOf { abs(it) }
    private fun rms(a: FloatArray) = sqrt(a.sumOf { (it * it).toDouble() } / a.size)

    /** Os dois canais de [quadros] quadros misturados, como somas de energia (esquerda, direita). */
    private fun energia(mesa: Misturador, quadros: Int = 4096): Pair<Double, Double> {
        val saida = ShortArray(quadros * 2)
        mesa.misturar(saida, quadros)
        var e = 0.0
        var d = 0.0
        for (q in 0 until quadros) { e += saida[2 * q].toDouble() * saida[2 * q]; d += saida[2 * q + 1].toDouble() * saida[2 * q + 1] }
        return e to d
    }

    private fun alguem(x: Double, y: Double, angulo: Double = 0.0) = Jogador(x, y).also { it.angulo = angulo }

    // ---- síntese

    @Test fun todoSomSaiIgualNaoEstouraEPreencheOEspaco() {
        val outro = Banco()
        assertTrue(banco.todos.size >= 50)
        banco.todos.forEach { (nome, som) ->
            assertArrayEquals("$nome muda entre gerações", som.amostras, outro.todos.getValue(nome).amostras, 0f)
            assertTrue("$nome estoura: ${pico(som.amostras)}", pico(som.amostras) <= 1f)
            assertTrue("$nome é quase mudo: ${pico(som.amostras)}", pico(som.amostras) > 0.5f)
            assertTrue("$nome tem NaN", som.amostras.none { it.isNaN() })
            assertTrue("$nome tem nível de rádio fora do ar: ${rms(som.amostras)}", rms(som.amostras) > 0.02)
            if (!som.laco) assertTrue("$nome termina com estalo", abs(som.amostras.last()) < 0.01f && abs(som.amostras.first()) < 0.1f)
        }
    }

    @Test fun osLacosFechamSemEmenda() {
        banco.todos.filter { it.value.laco }.forEach { (nome, som) ->
            val a = som.amostras
            val passoMedio = (1 until a.size).sumOf { abs(a[it] - a[it - 1]).toDouble() } / (a.size - 1)
            assertTrue("$nome dá um salto na volta", abs(a.first() - a.last()) < passoMedio * 4 + 0.02)
        }
    }

    @Test fun cadaArmaCadaBichoEcadaTemaTemSom() {
        armas.forEach { assertNotNull("arma $it", banco.tiro[it]) }
        com.implacavel.alarme.jogo.ARMAS.forEach { assertNotNull("arma do núcleo ${it.id}", banco.tiro[it.id]) }
        bichos.forEach { assertTrue("bicho $it", banco.aviso[it] != null && banco.dor[it] != null && banco.morte[it] != null) }
        TEMAS.forEach { t ->
            assertNotNull("ambiente ${t.som}", banco.ambiente[t.som])
            (t.bichos + t.chefe).forEach { assertTrue("${it.id} sem voz", it.id.startsWith("chefe") || it.id in banco.aviso) }
        }
        assertEquals(setOf("vento", "borbulhar", "cidade", "uivo", "areia"), banco.ambiente.keys)
    }

    @Test fun asArmasSoamDiferentes() {
        // (duração, cruzamentos de zero por segundo: o brilho, ponto do peso da energia no tempo)
        fun impressao(a: FloatArray): Triple<Double, Double, Double> {
            val duracao = a.size.toDouble() / TAXA
            val zeros = (1 until a.size).count { (a[it] >= 0) != (a[it - 1] >= 0) } / duracao
            val peso = a.indices.sumOf { it * a[it].toDouble() * a[it] } / a.sumOf { it.toDouble() * it } / a.size
            return Triple(duracao, zeros, peso)
        }
        val marcas = armas.associateWith { impressao(banco.tiro.getValue(it).amostras) }
        for (i in armas.indices) for (j in i + 1 until armas.size) {
            val (a, b) = marcas.getValue(armas[i]) to marcas.getValue(armas[j])
            val perto = abs(a.first - b.first) / a.first < 0.15 && abs(a.second - b.second) / a.second < 0.2 && abs(a.third - b.third) < 0.05
            assertFalse("${armas[i]} e ${armas[j]} soam iguais: $a $b", perto)
        }
    }

    @Test fun osBichosFalamComVozesDiferentesEOChefeEhOMaisGrave() {
        fun zeros(a: FloatArray) = (1 until a.size).count { (a[it] >= 0) != (a[it - 1] >= 0) } / (a.size.toDouble() / TAXA)
        val brilho = bichos.associateWith { zeros(banco.aviso.getValue(it).amostras) }
        assertEquals(bichos.size, brilho.values.map { (it / 50).toInt() }.toSet().size)
        assertTrue(brilho.getValue("chefe") < brilho.getValue("rastejo") && brilho.getValue("ligeiro") > brilho.getValue("cuspidor"))
        assertTrue(banco.morte.getValue("chefe").amostras.size > banco.morte.getValue("rastejo").amostras.size * 2)
    }

    // ---- mistura

    @Test fun nuncaHaMaisVozesQueOLimiteEQuemEFortePassaNaFrente() {
        val mesa = Misturador()
        val fraco = Som(FloatArray(TAXA) { 0.5f }, prioridade = 1)
        val forte = Som(FloatArray(TAXA) { 0.5f }, prioridade = 9)
        repeat(40) { assertTrue(mesa.ativas <= Misturador.VOZES); mesa.tocar(Som(FloatArray(TAXA) { 0.5f }, 1), 1.0, 0.0) }
        assertEquals(Misturador.VOZES, mesa.ativas)
        assertTrue("o forte tem de entrar com tudo cheio", mesa.tocar(forte, 1.0, 0.0))
        assertEquals(Misturador.VOZES, mesa.ativas)
        repeat(Misturador.VOZES) { mesa.tocar(Som(FloatArray(TAXA) { 0.5f }, 9), 1.0, 0.0) }
        assertFalse("o fraco não derruba os fortes", mesa.tocar(fraco, 1.0, 0.0))
    }

    @Test fun omesmoSomNaoEmpilhaAlemDoLimite() {
        val mesa = Misturador()
        val tiro = Som(FloatArray(TAXA) { 0.5f }, 3)
        repeat(8) { mesa.tocar(tiro, 1.0, 0.0) }
        assertEquals(Misturador.IGUAIS, mesa.ativas)
    }

    @Test fun somLongeEMaisBaixoEOLadoSegueAPosicao() {
        val perto = Som(FloatArray(TAXA) { 0.5f }, 3)
        fun toca(dx: Double, dy: Double): Pair<Double, Double> {
            val mesa = Misturador()
            val d = Math.hypot(dx, dy)
            mesa.tocar(perto, Espaco.ganho(d), Espaco.lado(dx, dy, 0.0))
            return energia(mesa)
        }
        // o jogador olha para o leste (angulo 0): a direita da tela é o sul (y cresce), a esquerda o norte
        val (el, dl) = toca(0.0, 6.0)
        assertTrue("sul tem de sair pela direita", dl > el * 4)
        val (en, dn) = toca(0.0, -6.0)
        assertTrue("norte tem de sair pela esquerda", en > dn * 4)
        val (ef, df) = toca(8.0, 0.0)
        assertEquals("à frente fica no meio", ef, df, ef * 0.05)
        val (ep, dp) = toca(3.0, 0.0)
        val (ee, de) = toca(18.0, 0.0)
        assertTrue("18 células tem de ser bem mais baixo que 3", ee + de < (ep + dp) / 10)
        assertEquals(0.0, Espaco.ganho(Espaco.ALCANCE), 0.0)
        assertTrue(Espaco.ganho(1.0) > Espaco.ganho(5.0) && Espaco.ganho(5.0) > Espaco.ganho(15.0))
    }

    @Test fun olharParaOutroLadoTrocaOPan() {
        // o som está ao sul; quem olha para o sul o ouve de frente, quem olha para o oeste o ouve à esquerda
        assertEquals(0.0, Espaco.lado(0.0, 8.0, Math.PI / 2), 1e-9)
        assertTrue(Espaco.lado(0.0, 8.0, Math.PI) < -0.9)
        assertTrue(Espaco.lado(0.0, 8.0, 0.0) > 0.9)
    }

    @Test fun lacoMudaDeTomSemEstalo() {
        val mesa = Misturador()
        val onda = Som(FloatArray(2205) { kotlin.math.sin(2 * Math.PI * 440 * it / TAXA).toFloat() }, 0, laco = true)
        fun zeros(passo: Double): Int {
            val m = Misturador()
            m.laco(1, onda, passo)
            m.misturar(ShortArray(2 * 4096), 4096) // deixa o ganho e o tom assentarem
            val s = ShortArray(2 * 2205)
            m.misturar(s, 2205)
            return (1 until 2205).count { (s[2 * it] >= 0) != (s[2 * it - 2] >= 0) }
        }
        val grave = zeros(1.0)
        val agudo = zeros(2.0)
        assertTrue("passo 2 tem de dobrar o tom: $grave $agudo", agudo in (grave * 1.8).toInt()..(grave * 2.2).toInt())
        mesa.laco(1, onda)
        mesa.misturar(ShortArray(2 * 4096), 4096)
        mesa.laco(1, null)
        val s = ShortArray(2 * 16384)
        mesa.misturar(s, 16384)
        val salto = (1 until 16384).maxOf { abs(s[2 * it] - s[2 * it - 2]) }
        assertTrue("desligar não pode cortar seco: salto $salto", salto < 2000)
        assertEquals("depois de ~0,7 s o laço calou", 0, (16000 until 16384).maxOf { abs(s[2 * it].toInt()) })
    }

    @Test fun mesmoSomNaoRedisparaDentroDoIntervalo() {
        val mesa = Misturador()
        val s = banco.dor.getValue("rastejo")
        assertTrue(mesa.tocar(s, 1.0, 0.0, 1.0, 1000))
        assertFalse(mesa.tocar(s, 1.0, 0.0, 1.0, 1000))
        mesa.misturar(ShortArray(2 * 1001), 1001)
        assertTrue(mesa.tocar(s, 1.0, 0.0, 1.0, 1000))
    }

    @Test fun vidroQuebradoTocaOVidroEParedeQuebradaAPedra() {
        fun energiaDe(tipo: TipoDeEvento): Double {
            val mesa = Misturador()
            Sons(mesa, { banco }).tocar(Evento(tipo), alguem(0.0, 0.0))
            return energia(mesa).first
        }
        val referencia = Misturador().also { it.tocar(banco.vidro, 1.0, 0.0) }
        assertEquals(energia(referencia).first, energiaDe(TipoDeEvento.VIDRO), 1e-9)
        val pedra = Misturador().also { it.tocar(banco.pedra, 1.0, 0.0) }
        assertEquals(energia(pedra).first, energiaDe(TipoDeEvento.QUEBROU), 1e-9)
    }

    @Test fun oLimitadorSeguraASomaSemDarAVolta() {
        val mesa = Misturador()
        repeat(10) { mesa.tocar(Som(FloatArray(TAXA) { 1f }, 0), 1.0, 0.0) } // 10 x 0,7 = 7: sem limitador, dá a volta no Short
        val saida = ShortArray(2 * 2048)
        mesa.misturar(saida, 2048)
        assertTrue("soma deu a volta", saida.all { it > 0 })
        assertTrue("limitador não satura perto de 1: ${saida.max()}", saida.all { it > 0.99 * Short.MAX_VALUE })

        val baixo = Misturador().also { it.tocar(Som(FloatArray(TAXA) { 1f }, 0), 0.5, 0.0) } // 0,35: abaixo do limiar
        val passou = ShortArray(2 * 2048).also { baixo.misturar(it, 2048) }
        val esperado = 0.5 * 0.7 * Math.cos(Math.PI / 4) * Short.MAX_VALUE // ganho x mestre x centro
        assertTrue("abaixo do limiar passa inteiro", passou.all { abs(it - esperado) < 2 })
    }

    @Test fun oTomDoMotorSobeComAVelocidade() {
        fun saida(andar: Double, dirigir: Boolean): ShortArray {
            val mesa = Misturador()
            val sons = Sons(mesa, { banco })
            val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
            val buggy = p.veiculos.single()
            p.jogador.x = buggy.x
            p.jogador.y = buggy.y
            if (dirigir) p.passo(1.0 / 30, Entrada(dirigir = true))
            repeat(400) { p.jogador.x += andar; sons.passo(p, 1.0 / 30) }
            mesa.misturar(ShortArray(2 * 4096), 4096) // o tom assenta aos poucos
            return ShortArray(2 * 4096).also { mesa.misturar(it, 4096) }
        }
        // a mistura é linear abaixo do limiar: tirar a mesma cena sem o veículo deixa só o motor
        fun cruzamentos(andar: Double): Int {
            val com = saida(andar, true)
            val sem = saida(andar, false)
            val motor = IntArray(4096) { com[2 * it] - sem[2 * it] }
            return (1 until 4096).count { (motor[it] >= 0) != (motor[it - 1] >= 0) }
        }
        val parado = cruzamentos(0.0)
        val rapido = cruzamentos(0.3)
        assertTrue("o tom tem de subir com a velocidade: $parado $rapido", rapido > parado * 1.3)
    }

    // ---- do evento ao som

    @Test fun eventoVirouSomNoLadoCerto() {
        val mesa = Misturador()
        val sons = Sons(mesa, { banco })
        val eu = alguem(10.0, 10.0)
        sons.tocar(Evento(TipoDeEvento.AVISO_DE_BICHO, "ligeiro").also { it.x = 10.0; it.y = 14.0 }, eu) // ao sul: direita
        assertEquals(1, mesa.ativas)
        val (e, d) = energia(mesa)
        assertTrue(d > e * 3)
        sons.tocar(Evento(TipoDeEvento.TIRO, "escopeta"), eu)
        sons.tocar(Evento(TipoDeEvento.TIRO, "arma-que-ninguem-conhece"), eu) // cai na pistola
        assertEquals(3, mesa.ativas)
    }

    @Test fun oAvisoDoEncontroDistanteAindaSeOuveMasUmTiroLongeNao() {
        val mesa = Misturador()
        val sons = Sons(mesa, { banco })
        val eu = alguem(10.0, 10.0)
        sons.tocar(Evento(TipoDeEvento.EXPLOSAO).also { it.x = 60.0; it.y = 10.0 }, eu)
        assertEquals(0, mesa.ativas)
        sons.tocar(Evento(TipoDeEvento.NASCEU_ENCONTRO).also { it.x = 35.0; it.y = 10.0 }, eu)
        assertEquals(1, mesa.ativas)
    }

    @Test fun comboSobeACadaMorteRapida() {
        var agora = 0L
        val mesa = Misturador()
        val sons = Sons(mesa, { banco }, { agora })
        val eu = alguem(0.0, 0.0)
        fun matar() { sons.tocar(Evento(TipoDeEvento.BICHO_MORREU, "rastejo").also { it.x = 4.0; it.y = 0.0 }, eu); agora += 500_000_000L }
        matar()
        assertEquals("a 1ª morte só tem o som da morte", 1, mesa.ativas)
        matar()
        assertEquals("a 2ª, em 0,5 s, soma o ping do combo", 3, mesa.ativas)
        agora += 5_000_000_000L
        val antes = mesa.ativas
        matar()
        assertEquals("passados 5 s o combo recomeça", antes + 1, mesa.ativas)
    }

    @Test fun oMotorSoLigaDentroDoVeiculoEAmbienteSegueOTema() {
        val mesa = Misturador()
        val sons = Sons(mesa, { banco })
        val p = Partida(Mapa.carregar("exemplo"), 10, Dificuldade.NORMAL, 1)
        sons.passo(p, 1.0 / 30)
        val so = energia(mesa).let { it.first + it.second }
        assertTrue("o ambiente de ${p.tema.som} toca desde o primeiro quadro", so > 0)
        val buggy = p.veiculos.single()
        p.jogador.x = buggy.x
        p.jogador.y = buggy.y
        p.passo(1.0 / 30, Entrada(dirigir = true))
        repeat(30) { sons.passo(p, 1.0 / 30) }
        val com = energia(mesa).let { it.first + it.second }
        assertTrue("o motor soma ao ambiente", com > so * 2)
    }

    // ---- as amostras para o dono ouvir (fora do repo)

    @Test fun gravaWavsDeAmostraEmBuild() {
        val destino = File("build/sons-wav").also { it.mkdirs() }
        fun wav(nome: String, amostras: ShortArray, canais: Int) {
            val dados = ByteBuffer.allocate(amostras.size * 2).order(ByteOrder.LITTLE_ENDIAN).also { b -> amostras.forEach { b.putShort(it) } }.array()
            val cab = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            cab.put("RIFF".toByteArray()).putInt(36 + dados.size).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(canais.toShort())
                .putInt(TAXA).putInt(TAXA * canais * 2).putShort((canais * 2).toShort()).putShort(16).put("data".toByteArray()).putInt(dados.size)
            File(destino, "$nome.wav").writeBytes(ByteArrayOutputStream().also { it.write(cab.array()); it.write(dados) }.toByteArray())
        }
        fun mono(s: Som) = ShortArray(s.amostras.size) { (s.amostras[it] * 0.9f * Short.MAX_VALUE).toInt().toShort() }
        listOf("tiro:escopeta", "tiro:raio", "explosao", "aviso:chefe").forEach { wav(it.replace(':', '-'), mono(banco.todos.getValue(it)), 1) }
        wav("ambiente-borbulhar", mono(banco.ambiente.getValue("borbulhar")), 1)
        // uma cena de 4 s: o jogador olha para o leste; um rastejo avisa à direita, uma explosão à esquerda, a rajada no meio
        val mesa = Misturador()
        val sons = Sons(mesa, { banco })
        val eu = alguem(0.0, 0.0)
        val cena = ShortArray(2 * TAXA * 4)
        val bloco = ShortArray(2 * 512)
        val eventos = mapOf(
            0 to Evento(TipoDeEvento.NASCEU_ENCONTRO).also { it.x = 12.0; it.y = 0.0 },
            20 to Evento(TipoDeEvento.AVISO_DE_BICHO, "rastejo").also { it.x = 5.0; it.y = 4.0 },
            50 to Evento(TipoDeEvento.TIRO, "metralha"), 53 to Evento(TipoDeEvento.TIRO, "metralha"), 56 to Evento(TipoDeEvento.TIRO, "metralha"),
            60 to Evento(TipoDeEvento.EXPLOSAO).also { it.x = 6.0; it.y = -5.0 },
            120 to Evento(TipoDeEvento.BICHO_MORREU, "rastejo").also { it.x = 3.0; it.y = 3.0 },
            140 to Evento(TipoDeEvento.ALTAR_PEGO),
        )
        for (q in 0 until cena.size / bloco.size) {
            eventos[q]?.let { sons.tocar(it, eu) }
            mesa.laco(0, banco.ambiente.getValue("vento"))
            mesa.misturar(bloco, 512)
            bloco.copyInto(cena, q * bloco.size)
        }
        wav("cena-mistura", cena, 2)
        assertTrue(File(destino, "cena-mistura.wav").length() > 100_000)
    }
}
