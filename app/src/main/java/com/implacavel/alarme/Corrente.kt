// A corrente de atividades: o despertador deixa de ser "câmera + frases" ou "conversa + caminhada" e passa a ser uma lista
// de etapas (câmera, frases, conversa, caminhada, jogo), cada uma com o seu valor. Aqui só o modelo, sem o Android (fora o
// JSON): a etapa e o JSON dela, a migração dos alarmes antigos, as metas, a duração e a regra de dois alarmes juntos.
// Testado em CorrenteTest.
package com.implacavel.alarme

import org.json.JSONArray
import org.json.JSONObject

/** O prazo pra sair de casa com as ondas, na caminhada (era ajuste, agora é fixo). */
const val PRAZO_SAIR_MS = 5 * 60_000L

/** Olhos abertos acima disto contam como olhando na câmera única: a média do fácil (0.40) e do exigente (0.55) de antes. */
const val LIMIAR_OLHO_ABERTO_CAMERA = 0.475f

/** Estimativa da duração: uma frase dita leva isto. */
const val MS_POR_FRASE = 15_000L

/** Estimativa da duração: um inimigo morto no jogo leva isto. */
const val MS_POR_MORTE = 5_000L

private const val CAMERA_TESTE_MS = 30_000L
private const val FRASES_TESTE = 2L
private const val MORTES_TESTE = 3L

/** O que cada etapa pede: [padrao] e [rotulo] (a interface é em inglês). O valor é minutos, frases ou mortes ([unidade]). */
enum class Atividade(val padrao: Int, val rotulo: String, val unidade: String) {
    CAMERA(20, "Camera", "min"),
    REPEAT(10, "Repeat", "phrases"),
    TALK(8, "Talk", "min"),
    WALK(8, "Walk", "min"),
    GAME(70, "Game", "kills"),
}

/** A faixa do valor de qualquer etapa: sem teto baixo, 1000 frases vale. */
val FAIXA_DA_ETAPA = 1..9999

/** Uma etapa da corrente: a [atividade] e o [valor] dela, sempre dentro de [FAIXA_DA_ETAPA]. */
data class Etapa(val atividade: Atividade, val valor: Int) {
    fun paraJson(): JSONObject = JSONObject().put("a", atividade.name).put("v", valor)

    companion object {
        /** De um JSON gravado; nome desconhecido dá null (a etapa é ignorada) e valor fora da faixa é ajustado. */
        fun deJson(o: JSONObject): Etapa? {
            val atividade = Atividade.entries.firstOrNull { it.name == o.optString("a") } ?: return null
            return Etapa(atividade, o.optInt("v", atividade.padrao).coerceIn(FAIXA_DA_ETAPA))
        }
    }
}

fun List<Etapa>.paraJson(): JSONArray = JSONArray(map { it.paraJson() })

/** A corrente de um JSONArray gravado, sem as etapas que não se entendem. */
fun correnteDeJson(a: JSONArray?): List<Etapa> =
    if (a == null) emptyList() else (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(Etapa::deJson) }

/** O lembrete de remédio de um alarme antigo: não vira corrente, a tela avisa o dono. */
data class AvisoDeRemedio(val hora: Int, val minuto: Int, val dias: Set<Int>, val rotulo: String)

/** O que sobra de um alarme antigo: a [corrente] nova, ou (corrente vazia) o [aviso] de remédio. */
data class Migrado(val corrente: List<Etapa>, val aviso: AvisoDeRemedio? = null)

/**
 * Migra o [alarme] antigo (JSON com missao, remedio, caminhada) pros [tempos] antigos gravados (null = [TEMPOS_PADRAO]).
 * Sem missão é remédio, como [Alarme.normalizado] já decidia.
 */
fun migrar(alarme: JSONObject, tempos: JSONObject?): Migrado {
    val t = tempos?.let(Tempos::deJson) ?: TEMPOS_PADRAO
    if (!alarme.optBoolean("missao", true)) {
        val dias = alarme.optJSONArray("dias")?.let { a -> (0 until a.length()).map { a.getInt(it) }.toSet() }.orEmpty()
        return Migrado(emptyList(), AvisoDeRemedio(alarme.optInt("hora"), alarme.optInt("minuto"), dias, alarme.optString("rotulo")))
    }
    val corrente = if (alarme.optBoolean("caminhada", false)) {
        listOf(Etapa(Atividade.TALK, t.conversaMin), Etapa(Atividade.WALK, t.caminhadaMin))
    } else {
        listOfNotNull(
            Etapa(Atividade.CAMERA, t.cameraFacilMin),
            if (t.frases > 0) Etapa(Atividade.REPEAT, t.frases) else null,
            Etapa(Atividade.CAMERA, t.cameraDificilMin),
        )
    }
    return Migrado(corrente)
}

/** O que a [etapa] pede: ms em CAMERA/TALK/WALK, contagem em REPEAT/GAME. No [teste], valores curtos fixos. */
fun meta(etapa: Etapa, teste: Boolean): Long = when (etapa.atividade) {
    Atividade.CAMERA -> if (teste) CAMERA_TESTE_MS else minutos(etapa.valor)
    Atividade.REPEAT -> if (teste) FRASES_TESTE else etapa.valor.toLong()
    Atividade.TALK -> if (teste) CONVERSA_TESTE_MS else minutos(etapa.valor)
    Atividade.WALK -> if (teste) CAMINHADA_TESTE_MS else minutos(etapa.valor)
    Atividade.GAME -> if (teste) MORTES_TESTE else etapa.valor.toLong()
}

/** Duração estimada da corrente inteira, em ms (a caminhada leva também o [PRAZO_SAIR_MS]). */
fun duracaoEstimadaMs(etapas: List<Etapa>): Long = etapas.sumOf {
    when (it.atividade) {
        Atividade.CAMERA, Atividade.TALK -> minutos(it.valor)
        Atividade.WALK -> minutos(it.valor) + PRAZO_SAIR_MS
        Atividade.REPEAT -> it.valor * MS_POR_FRASE
        Atividade.GAME -> it.valor * MS_POR_MORTE
    }
}

/** Dois alarmes juntos: troca pra [outra] (do começo) só se ela pede mais que o [restanteAtualMs]; empate fica a atual. */
fun deveTrocar(restanteAtualMs: Long, outra: List<Etapa>): Boolean = duracaoEstimadaMs(outra) > restanteAtualMs
