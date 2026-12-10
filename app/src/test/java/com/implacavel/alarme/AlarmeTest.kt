package com.implacavel.alarme

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.ZoneId
import java.time.ZonedDateTime

/** Regras de quando o alarme toca ([Alarme.proximoDisparo]), nome, JSON, migração, testes e o alarme em andamento ([EmAndamento]). */
class AlarmeTest {
    private val zona = ZoneId.of("America/Sao_Paulo")
    private val CAMERA_E_FRASES = listOf(Etapa(Atividade.CAMERA, 20), Etapa(Atividade.REPEAT, 5), Etapa(Atividade.CAMERA, 20))

    // 29/09/2026 é uma terça-feira
    private fun em(mes: Int, dia: Int, hora: Int, minuto: Int) = ZonedDateTime.of(2026, mes, dia, hora, minuto, 0, 0, zona)

    @Test
    fun umaVezMaisTardeNoMesmoDia() {
        assertEquals(em(9, 29, 22, 0), Alarme(1, 22, 0).proximoDisparo(em(9, 29, 21, 30)))
    }

    @Test
    fun horarioQueJaPassouFicaParaAmanha() {
        assertEquals(em(9, 30, 7, 0), Alarme(1, 7, 0).proximoDisparo(em(9, 29, 21, 30)))
    }

    @Test
    fun exatamenteAgoraFicaParaAmanha() {
        assertEquals(em(9, 30, 7, 0), Alarme(1, 7, 0).proximoDisparo(em(9, 29, 7, 0)))
    }

    @Test
    fun diasUteisNaSextaDeNoitePulaParaSegunda() {
        val alarme = Alarme(1, 7, 0, dias = setOf(1, 2, 3, 4, 5))
        assertEquals(em(10, 5, 7, 0), alarme.proximoDisparo(em(10, 2, 21, 0)))
    }

    @Test
    fun soDomingo() {
        val alarme = Alarme(1, 9, 30, dias = setOf(7))
        assertEquals(em(10, 4, 9, 30), alarme.proximoDisparo(em(9, 29, 10, 0)))
    }

    @Test
    fun nomeSemRotuloViraAlarme() {
        assertEquals("Alarm", Alarme(1, 7, 0, rotulo = " ").nome)
        assertEquals("Wake up", Alarme(1, 7, 0, rotulo = "Wake up").nome)
    }

    @Test
    fun jsonIdaEVolta() {
        // A foto do alarme em andamento (Ajustes.emAndamento) depende disto
        val alarme = Alarme(3, 6, 45, rotulo = "Academia", dias = setOf(1, 3, 5), ativo = false, corrente = CAMERA_E_FRASES)
        assertEquals(alarme, Alarme.deJson(alarme.paraJson()))
        assertEquals(Alarme.teste(CAMERA_E_FRASES), Alarme.deJson(Alarme.teste(CAMERA_E_FRASES).paraJson()))
        // A corrente vazia também é um alarme: STOP, bom dia e comemoração
        val vazio = Alarme(4, 6, 0, rotulo = "Só STOP", dias = setOf(1, 2, 3, 4, 5))
        assertEquals(vazio, Alarme.deJson(vazio.paraJson()))
        assertTrue(vazio.paraJson().has("corrente"))
        // O som da biblioteca, por alarme; sem ele, nada no JSON (e o JSON antigo, sem "som", lê como nenhum)
        val comSom = Alarme(5, 7, 0, som = "Raya.mp3")
        assertEquals(comSom, Alarme.deJson(comSom.paraJson()))
        assertFalse(vazio.paraJson().has("som"))
        assertNull(Alarme.deJson(vazio.paraJson()).som)
    }

    @Test
    fun alarmeIlegivelNaoDerrubaALista() {
        val bom = Alarme(1, 7, 0)
        var falhas = 0
        assertEquals(listOf(bom), lerAlarmes("[${bom.paraJson()},{\"id\":2}]", null) { falhas++ }.alarmes)
        assertEquals(1, falhas)
        assertEquals(emptyList<Alarme>(), lerAlarmes("lixo").alarmes)
        assertEquals(emptyList<Alarme>(), lerAlarmes(null).alarmes)
    }

    @Test
    fun copiaDeSomParaDepoisDoLimite() {
        val grande = ByteArrayOutputStream()
        copiarAte(ByteArray(100_000).inputStream(), grande, limite = 10_000)
        assertTrue(grande.size() in 10_001..99_999) // passou do limite (o receber recusa) e não leu o resto
        val pequeno = ByteArrayOutputStream()
        copiarAte(ByteArray(5_000).inputStream(), pequeno, limite = 10_000)
        assertEquals(5_000, pequeno.size())
    }

    @Test
    fun nomesDaBibliotecaDeSons() {
        assertEquals("Raya.mp3", nomeSeguro("Raya.mp3"))
        assertEquals("a_b_c.mp3", nomeSeguro("a/b\\c.mp3"))
        assertEquals("Sound", nomeSeguro(null))
        assertEquals("Sound", nomeSeguro("  "))
        assertEquals("Sound", nomeSeguro(".."))
        assertEquals("Raya.mp3", nomeLivre("Raya.mp3", listOf("SEM CONTROLE.mp3")))
        assertEquals("Raya (2).mp3", nomeLivre("Raya.mp3", listOf("Raya.mp3")))
        assertEquals("Raya (3).mp3", nomeLivre("Raya.mp3", listOf("Raya.mp3", "Raya (2).mp3")))
        assertEquals("semextensao (2)", nomeLivre("semextensao", listOf("semextensao")))
    }

    @Test
    fun nomeDoSomSemExtensaoSoComElaQuandoRepete() {
        val todos = listOf("Rain.mp3", "Rain.wav", "Birdsong.wav", "semextensao")
        assertEquals("Birdsong", nomeDoSom("Birdsong.wav", todos))
        assertEquals("Rain.mp3", nomeDoSom("Rain.mp3", todos))
        assertEquals("semextensao", nomeDoSom("semextensao", todos))
    }

    @Test
    fun umTesteSoDeCorrente() {
        val teste = Alarme.teste(CAMERA_E_FRASES)
        assertTrue(teste.deTeste)
        assertEquals(CAMERA_E_FRASES, teste.corrente)
        // Id que nenhum alarme salvo tem (esses começam em 1)
        assertEquals(0, Alarme.ID_TESTE)
        assertFalse(Alarme(1, 7, 0).deTeste)
    }

    @Test
    fun alarmeAntigoMigraPelaCargaDaLista() {
        // Os tempos como as prefs os guardam, com as chaves de antes da corrente (fora do padrão), mais o volume
        val tempos = JSONObject(mapOf("volumeInicio" to 0.2f, "cameraFacilMin" to 12, "frases" to 3, "cameraDificilMin" to 25, "conversaMin" to 15, "caminhadaMin" to 22))
        fun antigo(id: Int, hora: Int, extra: String) = """{"id":$id,"hora":$hora,"minuto":0,"rotulo":"R$id","dias":[1,2,3,4,5,6,7],"ativo":true,$extra}"""
        val texto = "[" + listOf(
            antigo(1, 4, """"missao":true,"remedio":false,"caminhada":true"""),
            antigo(2, 6, """"missao":true,"remedio":false,"caminhada":false"""),
            antigo(3, 8, """"missao":false,"remedio":true,"caminhada":false"""),
            Alarme(4, 9, 0, corrente = listOf(Etapa(Atividade.WALK, 7))).paraJson().toString(),
        ).joinToString(",") + "]"
        val lido = lerAlarmes(texto, tempos)
        assertTrue(lido.migrou)
        // O 04:00 de todo dia: conversa e caminhada com os minutos gravados
        assertEquals(listOf(Etapa(Atividade.TALK, 15), Etapa(Atividade.WALK, 22)), lido.alarmes[0].corrente)
        assertEquals(listOf(Etapa(Atividade.CAMERA, 12), Etapa(Atividade.REPEAT, 3), Etapa(Atividade.CAMERA, 25)), lido.alarmes[1].corrente)
        // O remédio sai da lista e vira aviso; o que já era corrente fica como está
        assertEquals(listOf(1, 2, 4), lido.alarmes.map { it.id })
        assertEquals(listOf(AvisoDeRemedio(8, 0, (1..7).toSet(), "R3")), lido.avisos)
        assertEquals(listOf(3), lido.idsDeRemedio) // pra desagendar o disparo e a hora no Chiron
        assertEquals(listOf(Etapa(Atividade.WALK, 7)), lido.alarmes[2].corrente)
        // O próximo disparo do 04:00 é o mesmo de antes
        val agora = em(9, 29, 21, 30)
        assertEquals(em(9, 30, 4, 0), lido.alarmes[0].proximoDisparo(agora))
        // Regravada no formato novo, a lista lê igual e sem migrar de novo
        val regravada = lerAlarmes(JSONArray(lido.alarmes.map { it.paraJson() }).toString(), null)
        assertFalse(regravada.migrou)
        assertEquals(lido.alarmes, regravada.alarmes)
    }

    @Test
    fun oTesteTalkWalkDeAntesAindaEDeTeste() {
        assertTrue(Alarme(-1, 0, 0).deTeste)
        assertTrue(Alarme(Alarme.ID_TESTE, 0, 0).deTeste)
        assertFalse(Alarme(1, 4, 0).deTeste)
    }

    @Test
    fun cameraSemFrasesMigraSemRepeat() {
        val o = JSONObject("""{"id":1,"hora":6,"minuto":0,"missao":true,"caminhada":false}""")
        val lido = lerAlarmes("[$o]", JSONObject("""{"frases":0}"""))
        assertEquals(listOf(Etapa(Atividade.CAMERA, 20), Etapa(Atividade.CAMERA, 20)), lido.alarmes.single().corrente)
        // Sem tempos gravados, os de começo
        assertEquals(listOf(Etapa(Atividade.CAMERA, 20), Etapa(Atividade.REPEAT, 5), Etapa(Atividade.CAMERA, 20)), lerAlarmes("[$o]").alarmes.single().corrente)
    }

    @Test
    fun fotoDoAlarmeEmAndamentoIdaEVolta() {
        val em = EmAndamento(Alarme(3, 6, 45, rotulo = "Academia", corrente = CAMERA_E_FRASES), desde = 1_790_000_000_000, musica = "content://musica/1", volume = 7)
        assertEquals(em, EmAndamento.deJson(em.paraJson()))
        val semMusica = em.copy(musica = null)
        assertEquals(semMusica, EmAndamento.deJson(semMusica.paraJson()))
        // Os tempos dos ajustes na hora em que tocou vão junto (a subida do volume)
        val ajustado = em.copy(tempos = Tempos(volumeInicio = 0.25f, volumeFim = 0.80f))
        assertEquals(ajustado, EmAndamento.deJson(ajustado.paraJson()))
        // Gravação de antes dos ajustes: os tempos de sempre
        val antiga = em.paraJson().apply { remove("tempos") }
        assertEquals(TEMPOS_PADRAO, EmAndamento.deJson(antiga).tempos)
    }

    @Test
    fun fotoDeAntesDaCorrenteMigraComOsTemposGravadosJunto() {
        // Alarme tocando quando o app foi atualizado: a foto tem os tempos antigos junto
        val foto = JSONObject("""{"alarme":{"id":1,"hora":4,"minuto":0,"missao":true,"caminhada":true},"desde":5,"volume":3,"tempos":{"conversaMin":7,"caminhadaMin":9}}""")
        assertEquals(listOf(Etapa(Atividade.TALK, 7), Etapa(Atividade.WALK, 9)), EmAndamento.deJson(foto).alarme.corrente)
    }

    @Test
    fun volumeDaMusicaSegueOsAjustesMenosNoTeste() {
        // 25% a 80% em 30 s, nos 15 degraus do S24 FE
        val em = EmAndamento(Alarme(1, 7, 0), desde = 0, musica = null, volume = 3, tempos = Tempos(volumeInicio = 0.25f, volumeFim = 0.80f))
        assertEquals(4, em.volumeAgora(maximo = 15, agoraMs = 0)) // 25% (3,75)
        assertEquals(12, em.volumeAgora(maximo = 15, agoraMs = 30_000)) // 80%
        assertEquals(12, em.volumeDosAvisos(maximo = 15))
        // Um teste em casa fica na subida de sempre, 10% a 40%, mesmo com os ajustes altos (vizinhos e família por perto)
        val teste = em.copy(alarme = Alarme.teste(emptyList()))
        assertEquals(SUBIDA_ALARME, teste.subida)
        assertEquals(6, teste.volumeAgora(maximo = 15, agoraMs = 30_000)) // 40%
        assertEquals(6, teste.volumeDosAvisos(maximo = 15))
        // O alarme de verdade que toma o lugar do teste volta pra subida dos ajustes
        assertEquals(12, teste.juntar(Alarme(1, 7, 0), agora = 1_000).volumeDosAvisos(maximo = 15))
    }

    @Test
    fun doisAlarmesDeVerdadeViramUm() {
        val curta = listOf(Etapa(Atividade.CAMERA, 5))
        val longa = listOf(Etapa(Atividade.CAMERA, 30))
        val atual = EmAndamento(Alarme(1, 6, 55, corrente = curta), desde = 0, musica = null, volume = 5)
        // A outra pede mais que o que falta: fica a corrente dela, do começo, com a música e o volume de antes
        val junto = atual.juntar(Alarme(2, 7, 0, corrente = longa), agora = 300_000)
        assertEquals(longa, junto.alarme.corrente)
        assertEquals(2, junto.alarme.id)
        assertEquals(0L, junto.desde)
        assertEquals(5, junto.volume)
        // Pede menos: a atual continua
        assertEquals(junto, junto.juntar(Alarme(3, 7, 5, corrente = curta), agora = 600_000))
        assertEquals(junto, junto.juntar(Alarme(3, 7, 5), agora = 600_000))
        // Sem música, pega a do outro; com a sua, fica com ela
        assertEquals("file:///sons/a.mp3", junto.juntar(Alarme(4, 7, 5), agora = 600_000, musicaDoOutro = "file:///sons/a.mp3").musica)
        val comMusica = junto.copy(musica = "file:///sons/b.mp3")
        assertEquals("file:///sons/b.mp3", comMusica.juntar(Alarme(4, 7, 5), agora = 600_000, musicaDoOutro = "file:///sons/a.mp3").musica)
    }

    @Test
    fun oQueFaltaDaAtualVemDoProgresso() {
        // 30 min de câmera, 10 já olhados: faltam 20, e uma de 25 min toma o lugar; uma de 15 não
        val atual = EmAndamento(Alarme(1, 6, 0, corrente = listOf(Etapa(Atividade.CAMERA, 30))), desde = 7, musica = null, volume = 5)
        val progresso = Progresso(desde = 7, olhadoMs = minutos(10))
        assertEquals(minutos(20), atual.restanteMs(progresso))
        assertEquals(Alarme(2, 6, 0, corrente = listOf(Etapa(Atividade.CAMERA, 25))), atual.juntar(Alarme(2, 6, 0, corrente = listOf(Etapa(Atividade.CAMERA, 25))), 9, progresso = progresso).alarme)
        assertEquals(atual.alarme, atual.juntar(Alarme(2, 6, 0, corrente = listOf(Etapa(Atividade.CAMERA, 15))), 9, progresso = progresso).alarme)
        // O progresso de outro alarme não conta: falta a corrente inteira
        assertEquals(minutos(30), atual.restanteMs(Progresso(desde = 1, olhadoMs = minutos(10))))
        // Etapas já passadas não contam
        val duas = atual.copy(alarme = atual.alarme.copy(corrente = listOf(Etapa(Atividade.CAMERA, 30), Etapa(Atividade.CAMERA, 4))))
        assertEquals(minutos(4), duas.restanteMs(Progresso(desde = 7, etapa = 1)))
    }

    @Test
    fun alarmeDeVerdadeNoMeioDoTesteTomaOLugarDele() {
        val teste = EmAndamento(Alarme.teste(CAMERA_E_FRASES), desde = 0, musica = "content://musica/1", volume = 3)
        val real = Alarme(5, 7, 0, corrente = listOf(Etapa(Atividade.WALK, 8)))
        val junto = teste.juntar(real, agora = 99)
        assertEquals(EmAndamento(real, desde = 99, musica = "content://musica/1", volume = 3), junto)
        assertEquals(99L, junto.desde) // a subida do volume recomeça com ele
        // O contrário: o teste no meio do alarme de verdade não muda nada
        val deVerdade = EmAndamento(real, desde = 0, musica = null, volume = 3)
        assertEquals(deVerdade, deVerdade.juntar(Alarme.teste(CAMERA_E_FRASES), agora = 99))
        // Um teste no meio do outro: segue o primeiro
        assertEquals(teste, teste.juntar(Alarme.teste(emptyList()), agora = 99))
    }

    @Test
    fun achaveRingFirstDecideOTempoEOToast() {
        assertEquals(10 to false, Agendador.planoDoTeste(tocarAntes = true))
        assertEquals(1 to true, Agendador.planoDoTeste(tocarAntes = false))
        assertTrue(avisoDoTeste(toca = true, semLocalizacao = false).startsWith("Rings in 10 seconds."))
        assertEquals("Starting now.", avisoDoTeste(toca = false, semLocalizacao = false))
        // Sem a chave e sem localização, o teste só começa depois do pedido: o toast não diz que já começou
        assertFalse(avisoDoTeste(toca = false, semLocalizacao = true).contains("Starting now"))
        assertTrue(avisoDoTeste(toca = false, semLocalizacao = true).startsWith("Allow location"))
    }

    @Test
    fun soOTesteDiretoPulaOToque() {
        assertFalse(Alarme.teste(CAMERA_E_FRASES).pulaToque) // sem a marca `direto`: o teste de sempre
        assertTrue(Alarme.teste(CAMERA_E_FRASES, direto = true).pulaToque)
        // Alarme de verdade ignora a marca, mesmo que ela venha (gravação ou intent estranha)
        assertFalse(Alarme(5, 7, 0, direto = true).pulaToque)
        // Volta do JSON da foto (crash no meio): continua direto; o alarme de verdade que toma o lugar dele, não
        val teste = EmAndamento(Alarme.teste(CAMERA_E_FRASES, direto = true), desde = 0, musica = null, volume = 3)
        assertTrue(EmAndamento.deJson(JSONObject(teste.paraJson().toString())).alarme.pulaToque)
        assertFalse(teste.juntar(Alarme(5, 7, 0), agora = 99).alarme.pulaToque)
    }

    @Test
    fun progressoIdaEVolta() {
        val p = Progresso(
            desde = 1_000, etapa = 2, olhadoMs = 600_000, frasesFeitas = 3, conversadoMs = 300_000, extras = 1,
            andadoMs = 95_000, prazoRestanteMs = 12_000, mortes = 2,
        )
        assertEquals(p, Progresso.deJson(JSONObject(p.paraJson().toString())))
        // Sem prazo marcado ainda
        val simples = Progresso(desde = 2_000, olhadoMs = 30_000)
        assertEquals(simples, Progresso.deJson(JSONObject(simples.paraJson().toString())))
        assertNull(Progresso.deJson(JSONObject(simples.paraJson().toString())).prazoRestanteMs)
    }

    @Test
    fun volumeSobeDe10A40PorCentoEm30Segundos() {
        // 15 degraus de volume de alarme, como o Galaxy S24 FE; igual no teste e qualquer que fosse o volume antes
        for (em in listOf(EmAndamento(Alarme(1, 7, 0), desde = 1_000, musica = null, volume = 12), EmAndamento(Alarme.teste(emptyList()), desde = 1_000, musica = null, volume = 2))) {
            assertEquals(2, em.volumeAgora(maximo = 15, agoraMs = 1_000)) // 10% (1,5)
            assertEquals(4, em.volumeAgora(maximo = 15, agoraMs = 16_000)) // 25% na metade
            assertEquals(6, em.volumeAgora(maximo = 15, agoraMs = 31_000)) // 40%
            assertEquals(6, em.volumeAgora(maximo = 15, agoraMs = 600_000)) // e fica
            assertEquals(6, em.volumeAgora(maximo = 15, agoraMs = em.desde - 86_400_000)) // relógio voltou um dia: não baixa
        }
        // Os avisos saem sempre no fim da subida, mesmo logo no começo dela; a voz, de começo a 30%, um degrau abaixo
        val alarme = EmAndamento(Alarme(1, 7, 0), desde = 0, musica = null, volume = 2)
        assertEquals(6, alarme.volumeDosAvisos(maximo = 15)) // 40%
        assertEquals(5, alarme.volumeDaVoz(maximo = 15)) // 30% (4,5): o degrau 5, tocando a 90% dentro dele
        assertEquals(0.9f, alarme.ganhoDaVoz(maximo = 15), 0.001f)
        assertEquals(6, alarme.volumeDaVoz(maximo = 15, fracao = 0.35f)) // 35% não cai no mesmo degrau dos 30%
        assertEquals(0.875f, alarme.ganhoDaVoz(maximo = 15, fracao = 0.35f), 0.001f)
        assertEquals(9, alarme.volumeDaVoz(maximo = 15, fracao = 0.6f)) // conta exata (9,0000004) fica no 9
        assertEquals(1f, alarme.ganhoDaVoz(maximo = 15, fracao = 0.6f), 0.001f)
        assertEquals(1, alarme.volumeDaVoz(maximo = 15, fracao = 0.01f)) // nunca muda
        assertEquals(15, alarme.volumeDaVoz(maximo = 15, fracao = 1f))
        // Em dB (o Android diz quantos dB tem cada degrau): na metade do caminho entre degraus de 4 dB, 2 dB abaixo
        assertEquals(0.794f, ganhoEntreDegraus(0.5f, dbBaixo = -24f, dbCima = -20f), 0.001f)
        assertEquals(1f, ganhoEntreDegraus(1f, dbBaixo = -24f, dbCima = -20f), 0.001f)
        assertEquals(1f, ganhoEntreDegraus(0.5f, dbBaixo = Float.NEGATIVE_INFINITY, dbCima = -20f), 0.001f) // degrau mudo
        // Alarme salvo por uma versão antiga, com a opção de volume forte: abre igual, sem ela
        val antigo = JSONObject("""{"id":4,"hora":5,"minuto":5,"volumeForte":true}""")
        assertEquals(Alarme(4, 5, 5, corrente = migrar(antigo, null).corrente), Alarme.deJson(antigo))
    }

    @Test
    fun jsonDeVersaoAntigaAindaLe() {
        // Versões anteriores gravavam "sonecaAte", que agora é ignorado
        val antigo = JSONObject(
            """{"id":2,"hora":7,"minuto":0,"rotulo":"","dias":[],"ativo":true,"missao":true,"volumeMaximo":true,"sonecaAte":1790000000000}""",
        )
        assertEquals(Alarme(2, 7, 0, corrente = migrar(antigo, null).corrente), Alarme.deJson(antigo))
        assertEquals(CAMERA_E_FRASES.size, Alarme.deJson(antigo).corrente.size) // sem tempos gravados: câmera, frases e câmera de começo
    }

    @Test
    fun progressoGravadoNoFormatoAntigoLeComoEtapa0() {
        // Antes da corrente: "etapa" era um nome (texto) e havia o caminho e a metade verificada
        val antigo = Progresso.deJson(JSONObject("""{"desde":1000,"olhadoMs":5000,"metadeVerificada":true,"caminho":"CONVERSA_E_CAMINHADA","etapa":"CONVERSA","conversadoMs":7000}"""))
        assertEquals(Progresso(desde = 1000, olhadoMs = 5000, conversadoMs = 7000), antigo)
        assertEquals(0, Progresso.deJson(JSONObject("""{"desde":1}""")).etapa)
    }

}
