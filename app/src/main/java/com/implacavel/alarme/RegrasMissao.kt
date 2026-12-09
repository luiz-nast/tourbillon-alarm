// Regras das etapas da corrente que o serviço roda depois do STOP (a câmera, as frases, e os modos pro Mistral). Funções puras, testadas em MissaoTest.
package com.implacavel.alarme

import java.net.URI
import kotlin.math.ceil
import kotlin.math.sqrt

/** O que a câmera está vendo agora. */
enum class Leitura { SEM_CAMERA, SEM_ROSTO, OLHOS_FECHADOS, OLHANDO }

/** Aceita "stop" e jeitos de falar ou transcrever com sotaque ("estop", "istópi", "stopi"). */
fun disseStop(texto: String): Boolean {
    return Regex("\\b[ei]?stop").containsMatchIn(semAcento(texto))
}

/**
 * A certeza do ML Kit de que os olhos estão abertos, de 0 (fechados) a 1 (abertos): a média dos olhos
 * que ele vê. Null sem nenhum olho.
 */
fun olhoAberto(olhoEsquerdo: Float?, olhoDireito: Float?): Float? =
    listOfNotNull(olhoEsquerdo, olhoDireito).takeIf { it.isNotEmpty() }?.average()?.toFloat()

/**
 * Olhando = a média dos olhos abertos acima do [LIMIAR_OLHO_ABERTO_CAMERA] (um só, fixo), com o rosto em qualquer ângulo
 * (não precisa estar de frente: quem está acordando não fica reto). Sem informação de nenhum olho, conta como fechado.
 */
fun classificarRosto(olhoEsquerdo: Float?, olhoDireito: Float?): Leitura {
    val aberto = olhoAberto(olhoEsquerdo, olhoDireito)
    return if (aberto != null && aberto > LIMIAR_OLHO_ABERTO_CAMERA) Leitura.OLHANDO else Leitura.OLHOS_FECHADOS
}

/**
 * Tempo de olhos abertos acumulado no anel da câmera, depois de [passoMs] (o tempo real desde a
 * última conferência): só sobe se a pessoa está [olhando] agora. Sem isso, para na hora e nunca desce.
 */
fun avancarOlhar(olhadoMs: Long, olhando: Boolean, passoMs: Long): Long = if (olhando) olhadoMs + passoMs else olhadoMs

/** A cada tanto de câmera completa, a voz avisa ("10 minutes passed"). */
const val MARCO_MS = 10 * 60_000L

/**
 * Marco de [MARCO_MS] completado quando o anel passou de [antesMs] pra [depoisMs], em minutos (10, 30),
 * ou null. O fim ([metaMs]) não conta: a etapa já acaba.
 */
fun marcoCompletado(antesMs: Long, depoisMs: Long, metaMs: Long): Int? {
    val marco = depoisMs / MARCO_MS * MARCO_MS
    return if (marco > antesMs && marco in 1 until metaMs) (marco / 60_000).toInt() else null
}

/**
 * O modo da manhã que o Mistral lê ([FonteDoModo]), pela [atividade] da etapa que a tela do alarme mostra (null na música,
 * no bom dia e na comemoração). Decisão do dono: na caminhada, Instagram livre; na câmera (a etapa com o YouTube), YouTube
 * livre; qualquer outra etapa da atividade (a música, o bom dia, a conversa, as frases, a comemoração) é CONVERSA: tudo
 * trancado. Fora da atividade ([emAtividade]: um alarme com missão tocando), "nenhuma".
 */
fun modoDaManha(emAtividade: Boolean, atividade: Atividade?): String = when {
    !emAtividade -> "nenhuma"
    atividade == Atividade.WALK -> "CAMINHADA"
    atividade == Atividade.CAMERA -> "CAMERA"
    else -> "CONVERSA"
}

/** Por quanto tempo o Mistral crê no modo lido: depois disso sem ler de novo (o Tourbillon morto), as regras dele. */
const val MODO_VALE_MS = 90_000L

/** Até quando (epoch, ms) vale o [modo] lido em [agora]: [MODO_VALE_MS] na atividade, 0 fora dela. */
fun modoValeAte(modo: String, agora: Long): Long = if (modo == "nenhuma") 0L else agora + MODO_VALE_MS

/**
 * Prazo de cada frase da Repeat: depois dele, falar sem acertar a frase não conta mais como fazer a atividade
 * (senão uma TV ligada, ou resmungar da cama, seguraria a escada de bipes pra sempre).
 */
const val PRAZO_FRASE_MS = 30_000L

/**
 * A pessoa repetiu a [frase] no que o reconhecedor [ouviu]: pelo menos 70% das palavras dela, aceitando
 * uma letra trocada nas palavras grandes (o reconhecedor erra sotaque) e as contrações ("I'm" = "I am").
 */
fun repetiu(frase: String, ouviu: String): Boolean {
    val acertos = acertos(palavras(frase), ouviu)
    return acertos.isNotEmpty() && acertos.count { it } >= ceil(acertos.size * 0.7)
}

/**
 * Cada palavra da [frase], como aparece na tela, e se ela já está no que o reconhecedor [ouviu] (a tela
 * pinta de verde enquanto a pessoa fala), pela mesma conta de [repetiu].
 */
fun palavrasDitas(frase: String, ouviu: String): List<Pair<String, Boolean>> {
    val pedacos = frase.split(" ").filter { it.isNotBlank() }
    val porPedaco = pedacos.map(::palavras) // "I'm" são duas: "i" e "am"
    val acertos = acertos(porPedaco.flatten(), ouviu).iterator()
    return pedacos.zip(porPedaco) { pedaco, ps -> pedaco to ps.map { acertos.next() }.all { it } }
}

/**
 * Pra cada palavra do [alvo], se ela está no que foi [ouviu]. Cada palavra ouvida vale pra uma só do
 * alvo ("I rise early" não conta o "I" e o "rise" duas vezes); primeiro as iguais, depois as parecidas.
 */
private fun acertos(alvo: List<String>, ouviu: String): List<Boolean> {
    val sobra = palavras(ouviu).toMutableList()
    val iguais = alvo.map { sobra.remove(it) }
    return alvo.zip(iguais) { p, igual ->
        if (igual) return@zip true
        val i = if (p.length >= 4) sobra.indexOfFirst { distancia(it, p) <= 1 } else -1
        if (i >= 0) sobra.removeAt(i)
        i >= 0
    }
}

private fun palavras(texto: String): List<String> =
    semAcento(texto).replace("i'm", "i am").replace("n't", " not").replace("'re", " are").replace("'ll", " will")
        .replace("'ve", " have").replace("it's", "it is").replace("'", "")
        .split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }

/** Quantas letras trocar, pôr ou tirar pra uma palavra virar a outra. */
private fun distancia(a: String, b: String): Int {
    var anterior = IntArray(b.length + 1) { it }
    for (i in a.indices) {
        val atual = IntArray(b.length + 1)
        atual[0] = i + 1
        for (j in b.indices) atual[j + 1] = minOf(anterior[j + 1] + 1, atual[j] + 1, anterior[j] + if (a[i] == b[j]) 0 else 1)
        anterior = atual
    }
    return anterior[b.length]
}

/**
 * O limiar do balanço forte (m/s²): o desvio-padrão do tamanho da aceleração em [AMOSTRAS_DO_BALANCO] amostras (~1 s).
 * Nas 3 caminhadas gravadas no S24 FE (10-17), andando normal o máximo foi 4,2 (5,6 contando o pegar e guardar). 8 é um balanço
 * firme e sustentado (uns 4 cm pra cima e pra baixo, 3 vezes por segundo), sem precisar esmurrar.
 */
const val LIMIAR_DO_BALANCO = 8.0

/** Amostras do acelerômetro na janela do balanço: ~1 s no SENSOR_DELAY_GAME (~50 por segundo no S24 FE). */
const val AMOSTRAS_DO_BALANCO = 50

/** A força do balanço nas últimas [amostras] (o tamanho da aceleração, m/s², com a gravidade): 1 = [LIMIAR_DO_BALANCO]; 0 sem ~1 s de amostras. */
fun forcaDoBalanco(amostras: Collection<Float>): Float {
    if (amostras.size < AMOSTRAS_DO_BALANCO) return 0f
    val media = amostras.average()
    return (sqrt(amostras.sumOf { (it - media) * (it - media) } / amostras.size) / LIMIAR_DO_BALANCO).toFloat()
}

/** As últimas [amostras] são de um balanço forte, o que desce a escada de bipes? */
fun balancandoForte(amostras: Collection<Float>): Boolean = forcaDoBalanco(amostras) >= 1f

/** Ainda não balançou (ou a atividade é outra). */
const val SEM_BALANCO = Long.MIN_VALUE / 2

/** Depois da sacudida o detector ainda dá passo por 2 s e o GPS vale por até 4 s: nesse tempo, só a escada descendo manda. */
const val JANELA_DO_BALANCO_MS = 7_000L

/** O passo ou o GPS de [agora] vale como sinal de vida da Walk? Não, se o celular balançou forte há pouco ([balancouEm]). */
fun valeComoCaminhada(agora: Long, balancouEm: Long): Boolean = agora - balancouEm > JANELA_DO_BALANCO_MS

/** Sites que a página do YouTube abre: o próprio YouTube e o Google (aviso de cookies e login). */
private val SITES_DA_PAGINA = listOf("youtube.com", "youtu.be", "google.com", "google.com.br")

/**
 * Na página do YouTube da etapa da câmera, só abre (ali mesmo) link de site. Os outros ("intent:",
 * "vnd.youtube:", "market:"...) abririam outro app por cima do alarme. Na página [principal], só o
 * YouTube e o Google: o resto também fica sem efeito. Partes de dentro da página (anúncios, vídeos
 * embutidos) vêm de qualquer site.
 */
fun linkFicaNaPagina(url: String, principal: Boolean = true): Boolean {
    val endereco = runCatching { URI(url) }.getOrNull() ?: return false
    if (endereco.scheme?.lowercase() !in setOf("https", "http")) return false
    val site = endereco.host?.lowercase() ?: return false
    return !principal || SITES_DA_PAGINA.any { site == it || site.endsWith(".$it") }
}
