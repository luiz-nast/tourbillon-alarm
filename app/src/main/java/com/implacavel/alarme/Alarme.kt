package com.implacavel.alarme

import org.json.JSONArray
import org.json.JSONObject
import java.time.ZonedDateTime
import kotlin.math.ceil
import kotlin.math.pow
import kotlin.math.roundToInt

/** Volume do alarme tocando: começa em [inicio] e sobe em linha reta até [fim] em [ms] (frações do volume de alarme do celular). */
data class Subida(val inicio: Float, val fim: Float, val ms: Long)

/**
 * Alarme e teste, de começo: de 10% a 40% em 30 s, exato (mesmo com o celular mais alto). É música, pra ouvir um
 * pouco antes de acordar, e o teste é feito em casa, com a família por perto. O dono muda o começo e o fim nos
 * ajustes ([Tempos]); a subida de cada alarme fica gravada nele quando toca ([EmAndamento.subida]).
 */
val SUBIDA_ALARME = Subida(0.10f, 0.40f, 30_000)

/**
 * A voz do app (bom dia, avisos, frases, a IA, parabéns) de começo: 30%. O dono muda na tela principal (Ajustes ▾,
 * [Ajustes.volumeDaVoz]); instalado de novo, volta pra cá. 45% ficou alto.
 */
const val VOLUME_DA_VOZ = 0.30f

/**
 * Um alarme salvo pelo usuário, com as regras de quando ele toca (e, no fim do arquivo, o
 * [EmAndamento], o alarme que tocou e ainda não foi cumprido). Sem dependência do Android (fora a
 * serialização JSON), por isso as regras são testadas em AlarmeTest.
 *
 * @property dias dias em que repete, no padrão DayOfWeek.value (1 = segunda … 7 = domingo).
 *   Vazio = toca uma vez e se desliga sozinho.
 * @property som o som deste alarme: o nome de um arquivo da biblioteca ([Sons]); null = o padrão da biblioteca (ou,
 *   sem padrão, o toque de alarme do celular).
 * @property corrente o que o alarme pede depois do STOP, etapa por etapa, em ordem ([Etapa]; veja Corrente.kt). Vazia é
 *   válida: dizer STOP, o bom dia e a comemoração.
 */
data class Alarme(
    val id: Int,
    val hora: Int,
    val minuto: Int,
    val rotulo: String = "",
    val dias: Set<Int> = emptySet(),
    val ativo: Boolean = true,
    val som: String? = null,
    val corrente: List<Etapa> = emptyList(),
    /** Só o teste ([deTeste]) com o ajuste "Ring first" desligado: a atividade abre na hora, sem música, STOP nem saudação ([pulaToque]). */
    val direto: Boolean = false,
) {
    val horario: String get() = hhmm(hora, minuto)

    /** Nome pra mostrar: o rótulo, ou "Alarm" se ele estiver em branco. */
    val nome: String get() = rotulo.ifBlank { "Alarm" }

    /** O alarme do botão de teste ([ID_TESTE]; o -1 do teste "talk + walk" de antes também): cada etapa pede bem menos tempo (veja [meta]). */
    val deTeste: Boolean get() = id <= ID_TESTE

    /** Pula a música e o STOP. Um alarme de verdade nunca: [direto] só vale no teste. */
    val pulaToque: Boolean get() = deTeste && direto

    /** Próximo horário que bate com hora, minuto e dias, estritamente depois de [agora]. */
    fun proximoDisparo(agora: ZonedDateTime): ZonedDateTime {
        var alvo = agora.withHour(hora).withMinute(minuto).withSecond(0).withNano(0)
        if (!alvo.isAfter(agora)) alvo = alvo.plusDays(1)
        if (dias.isNotEmpty()) {
            while (alvo.dayOfWeek.value !in dias) alvo = alvo.plusDays(1)
        }
        return alvo
    }

    fun paraJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("hora", hora)
        .put("minuto", minuto)
        .put("rotulo", rotulo)
        .put("dias", JSONArray(dias.sorted()))
        .put("ativo", ativo)
        .put("corrente", corrente.paraJson())
        .apply { if (som != null) put("som", som) }
        .apply { if (direto) put("direto", true) }

    companion object {
        /** Id reservado pro botão de teste. Os alarmes salvos começam em 1. */
        const val ID_TESTE = 0

        /** O alarme do botão de teste, com a [corrente] que o dono montou nos ajustes. */
        fun teste(corrente: List<Etapa>, direto: Boolean = false) = Alarme(id = ID_TESTE, hora = 0, minuto = 0, rotulo = "Test", corrente = corrente, direto = direto)

        /**
         * De um JSON gravado. Sem "corrente" é um alarme de antes dela: migra com [migrar], pros [temposAntigos] gravados
         * (um alarme de remédio fica com a corrente vazia; quem lê a lista o separa, veja [lerAlarmes]).
         */
        fun deJson(o: JSONObject, temposAntigos: JSONObject? = null) = Alarme(
            id = o.getInt("id"),
            hora = o.getInt("hora"),
            minuto = o.getInt("minuto"),
            rotulo = o.optString("rotulo"),
            dias = diasDeJson(o.optJSONArray("dias")),
            ativo = o.optBoolean("ativo", true),
            som = o.optString("som").ifEmpty { null },
            direto = o.optBoolean("direto", false),
            corrente = if (o.has("corrente")) correnteDeJson(o.optJSONArray("corrente")) else migrar(o, temposAntigos).corrente,
        )
    }
}

/**
 * O alarme que tocou e ainda não foi cumprido, com tudo pra ele voltar igual se o app morrer: o
 * [alarme] como estava (a foto, com a corrente de quando tocou), quando tocou ([desde], epoch em ms), a [musica] (URI: o
 * som da biblioteca que o alarme toca, [Sons.uriDoAlarme]; null = o toque do celular), o [volume] de alarme de antes (a
 * Sirene o devolve no fim; veja [volumeAgora]) e os [tempos] dos ajustes na hora em que tocou (a subida do volume da
 * música). Editar o alarme, trocar o som ou mexer nos ajustes depois não muda nada: mexer nos ajustes com o alarme
 * tocando encurtaria a missão, e isso seria uma saída.
 */
data class EmAndamento(val alarme: Alarme, val desde: Long, val musica: String?, val volume: Int, val tempos: Tempos = TEMPOS_PADRAO) {
    /**
     * Outro alarme disparou no meio, [agora] (epoch em ms), com a música dele ([musicaDoOutro]). Teste no meio de um
     * alarme não muda nada. Alarme de verdade no meio do teste toma o lugar dele, com a corrente e a música dele,
     * tocando desde agora e com o volume de antes do teste. Dois alarmes de verdade viram um ([deveTrocar]): fica a
     * corrente do outro, do começo, se ela pede mais que o que falta da atual ([restanteMs], pelo [progresso] gravado);
     * senão a atual continua. A música é a deste, ou a do outro se este não tiver.
     */
    fun juntar(outro: Alarme, agora: Long, musicaDoOutro: String? = musica, progresso: Progresso? = null): EmAndamento = when {
        outro.deTeste -> this
        alarme.deTeste -> copy(alarme = outro, desde = agora, musica = musicaDoOutro)
        else -> copy(
            alarme = if (deveTrocar(restanteMs(progresso), outro.corrente)) outro else alarme,
            musica = musica ?: musicaDoOutro,
        )
    }

    /** O que falta da corrente atual, em ms estimados: as etapas de [Progresso.etapa] em diante, menos o que a etapa de agora já fez. O [progresso] de outro alarme não conta. */
    fun restanteMs(progresso: Progresso?): Long {
        val p = progresso?.takeIf { it.desde == desde } ?: return duracaoEstimadaMs(alarme.corrente)
        val resto = alarme.corrente.drop(p.etapa)
        val feito = when (resto.firstOrNull()?.atividade) {
            Atividade.CAMERA -> p.olhadoMs
            Atividade.REPEAT -> p.frasesFeitas * MS_POR_FRASE
            Atividade.TALK -> p.conversadoMs
            Atividade.WALK -> p.andadoMs
            Atividade.GAME -> p.mortes * MS_POR_MORTE
            null -> 0L
        }
        return (duracaoEstimadaMs(resto) - feito).coerceAtLeast(0L)
    }

    /**
     * Volume de alarme em [agoraMs] (epoch), numa escala até [maximo], pela subida do alarme ([subida]: a dos
     * [tempos] gravados; num teste, [SUBIDA_ALARME], a de sempre, pra um teste em casa nunca tocar alto) desde que tocou ([desde]); no fim dela, fica lá. Depois de o app cair, continua de onde estava.
     * Relógio que voltou (antes de [desde]) conta como subida feita: o volume só sobe. A Sirene põe o volume nele no
     * começo e não deixa abaixar dele (subir pode).
     */
    fun volumeAgora(maximo: Int, agoraMs: Long): Int {
        val s = subida
        val passou = agoraMs - desde
        val subiu = if (passou < 0) 1f else (passou.toFloat() / s.ms).coerceAtMost(1f)
        return (maximo * (s.inicio + (s.fim - s.inicio) * subiu)).roundToInt()
    }

    /** Volume dos sons de aviso (bipe positivo, plim, parabéns): o do fim da subida (de começo, 40%), sempre, mesmo que a subida não tenha acabado. */
    fun volumeDosAvisos(maximo: Int): Int = (maximo * subida.fim).roundToInt()

    /** A subida do volume deste alarme (veja [volumeAgora]). */
    val subida: Subida get() = if (alarme.deTeste) SUBIDA_ALARME else tempos.subida

    /**
     * Volume da voz do app: o degrau do volume de alarme logo acima da [fracao] do máximo (a escolhida na tela
     * principal; de começo, [VOLUME_DA_VOZ]), de 1 ao máximo. O resto vem do [ganhoDaVoz]: com 15 degraus, 30% e 35%
     * cairiam no mesmo degrau.
     */
    fun volumeDaVoz(maximo: Int, fracao: Float = VOLUME_DA_VOZ): Int = ceil(maximo * fracao - 0.001).toInt().coerceIn(1, maximo)

    /**
     * Quanto da fala toca dentro do degrau de [volumeDaVoz] (de 0 a 1), pra ficar na [fracao] escolhida, pela conta
     * simples (os degraus como se fossem iguais). A Sirene usa [ganhoEntreDegraus], em dB, quando o Android diz os dB.
     */
    fun ganhoDaVoz(maximo: Int, fracao: Float = VOLUME_DA_VOZ): Float = (maximo * fracao / volumeDaVoz(maximo, fracao)).coerceIn(0.05f, 1f)

    fun paraJson(): JSONObject = JSONObject()
        .put("alarme", alarme.paraJson())
        .put("desde", desde)
        .put("volume", volume)
        .put("tempos", tempos.paraJson())
        .apply { if (musica != null) put("musica", musica) }

    companion object {
        fun deJson(o: JSONObject) = EmAndamento(
            // Foto de antes da corrente: os tempos dela, gravados junto, dão a corrente ([migrar])
            alarme = Alarme.deJson(o.getJSONObject("alarme"), o.optJSONObject("tempos")),
            desde = o.getLong("desde"),
            musica = if (o.has("musica")) o.getString("musica") else null,
            volume = o.getInt("volume"),
            // Gravação de antes dos ajustes: os tempos de sempre
            tempos = o.optJSONObject("tempos")?.let(Tempos::deJson) ?: TEMPOS_PADRAO,
        )
    }
}

/**
 * Onde a corrente do alarme em andamento estava ([desde] diz de qual alarme): a posição nela ([etapa], o índice) e o
 * progresso da etapa de agora: o anel da câmera ([olhadoMs]), as [frasesFeitas] da Repeat, o tempo de conversa pura e
 * os [extras], o tempo andado, quanto faltava do prazo pra sair ([prazoRestanteMs]; null = ainda não começou) e as
 * [mortes] do jogo e o [mapa] da partida (o mesmo ao voltar). O serviço grava a cada poucos segundos ([Ajustes.progresso]): se o app morrer ou o celular desligar, o
 * alarme volta tocando e, depois do STOP, continua daqui. Uma gravação de antes da corrente lê como a etapa 0.
 */
data class Progresso(
    val desde: Long,
    val etapa: Int = 0,
    val olhadoMs: Long = 0,
    val frasesFeitas: Int = 0,
    val conversadoMs: Long = 0,
    val extras: Int = 0,
    val andadoMs: Long = 0,
    val prazoRestanteMs: Long? = null,
    val mortes: Int = 0,
    val mapa: String? = null,
) {
    fun paraJson(): JSONObject = JSONObject()
        .put("desde", desde)
        .put("etapa", etapa)
        .put("olhadoMs", olhadoMs)
        .put("frasesFeitas", frasesFeitas)
        .put("conversadoMs", conversadoMs)
        .put("extras", extras)
        .put("andadoMs", andadoMs)
        .put("mortes", mortes)
        .apply {
            prazoRestanteMs?.let { put("prazoRestanteMs", it) }
            mapa?.let { put("mapa", it) }
        }

    companion object {
        fun deJson(o: JSONObject) = Progresso(
            desde = o.getLong("desde"),
            etapa = o.optInt("etapa").coerceAtLeast(0), // o "etapa" de antes era um nome (texto): lê 0
            olhadoMs = o.optLong("olhadoMs"),
            frasesFeitas = o.optInt("frasesFeitas"),
            conversadoMs = o.optLong("conversadoMs"),
            extras = o.optInt("extras"),
            andadoMs = o.optLong("andadoMs"),
            prazoRestanteMs = if (o.has("prazoRestanteMs")) o.getLong("prazoRestanteMs") else null,
            mortes = o.optInt("mortes"),
            mapa = o.optString("mapa").ifEmpty { null },
        )
    }
}

/**
 * O ganho da fala no degrau de cima, pra ela soar [fracaoDoDegrau] (de 0 a 1) do caminho entre o degrau de baixo
 * ([dbBaixo]) e o de cima ([dbCima]), em dB: os degraus do volume do Android são em dB, e o ganho do MediaPlayer é
 * linear. Com 15 degraus de uns 3 dB, 30% e 35% soam diferente.
 */
fun ganhoEntreDegraus(fracaoDoDegrau: Float, dbBaixo: Float, dbCima: Float): Float {
    if (!dbBaixo.isFinite() || !dbCima.isFinite() || dbCima <= dbBaixo) return 1f
    val fracao = fracaoDoDegrau.coerceIn(0f, 1f)
    return 10.0.pow(((fracao - 1) * (dbCima - dbBaixo) / 20).toDouble()).toFloat().coerceIn(0.05f, 1f)
}
