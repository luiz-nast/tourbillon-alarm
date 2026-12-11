package com.implacavel.alarme

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.implacavel.alarme.jogo.Mapa
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** A voz do app nunca fica abaixo disso: muda, a missão perderia as falas. */
const val VOLUME_DA_VOZ_MIN = 0.10f

/** O que o dono escreve sobre si pra IA ([Ajustes.sobreMim]) vai até esse tanto de letras (a IA lê tudo antes de falar). */
const val SOBRE_MIM_MAX_LETRAS = 600

/**
 * Ajustes e estado que precisam sobreviver ao processo: o volume da voz, o volume da música ([Tempos]), a corrente do
 * teste, a chave "Ring first" e o "Game map" dos testes, os avisos dos lembretes de remédio que saíram, o que o dono contou de si e o que a IA anotou dele na última conversa ([memoriaDaIa]), e o alarme em andamento (e onde a
 * missão dele está). Gravado em [prefsProtegidas], como os alarmes. Os sons ficam em [Sons].
 */
object Ajustes {
    private lateinit var prefs: SharedPreferences

    /**
     * O alarme que tocou e ainda não foi cumprido. Só [AlarmeService] apaga, quando a missão é
     * cumprida (e a saída de emergência pelo cabo, [PararPeloCabo], que só o adb chama). Se o processo morrer no meio
     * (celular desligado, app encerrado ou caído), o [App] vê isto ao voltar e religa o alarme; um teste, ele só apaga.
     * Gravação ilegível conta como nenhum, pra não derrubar o app.
     */
    var emAndamento: EmAndamento?
        get() = runCatching { prefs.getString("alarmeEmAndamento", null)?.let { EmAndamento.deJson(JSONObject(it)) } }.getOrNull()
        set(valor) = prefs.edit(commit = true) {
            if (valor == null) remove("alarmeEmAndamento") else putString("alarmeEmAndamento", valor.paraJson().toString())
        }

    /**
     * Volume de alarme de antes de um alarme que já foi cumprido mas ainda está comemorando (os sons do
     * fim tocam no fim da subida). Gravado antes de apagar o [emAndamento]: se o app morrer na comemoração, o [App]
     * devolve o volume ao voltar, e um alarme que dispare nesse meio guarda este como o "de antes".
     */
    var volumeParaDevolver: Int?
        get() = prefs.getInt("volumeParaDevolver", -1).takeIf { it >= 0 }
        set(valor) = prefs.edit(commit = true) { if (valor == null) remove("volumeParaDevolver") else putInt("volumeParaDevolver", valor) }

    /**
     * O alarme (pelo [EmAndamento.desde]) em que a IA do celular já foi carregada. Se o app recomeça o mesmo
     * alarme do zero (morreu no meio, por qualquer motivo), a IA fica de fora: pode ter sido ela. Gravado na hora
     * (commit), pra valer mesmo se o app cair carregando o modelo.
     */
    var iaTentadaEm: Long
        get() = prefs.getLong("iaTentadaEm", 0L)
        set(valor) = prefs.edit(commit = true) { putLong("iaTentadaEm", valor) }

    /**
     * Onde a corrente do alarme em andamento estava ([Progresso]), gravado pelo serviço a cada poucos segundos. Só vale
     * pro alarme do mesmo [Progresso.desde]; gravação ilegível conta como nenhuma.
     */
    var progresso: Progresso?
        get() = runCatching { prefs.getString("progresso", null)?.let { Progresso.deJson(JSONObject(it)) } }.getOrNull()
        set(valor) = prefs.edit(commit = true) { if (valor == null) remove("progresso") else putString("progresso", valor.paraJson().toString()) }

    private val _volumeDaVoz = MutableStateFlow(VOLUME_DA_VOZ)

    /** Volume da voz do app, de 0,1 a 1 do volume de alarme, escolhido na tela principal (Settings). De começo, [VOLUME_DA_VOZ]. */
    val volumeDaVoz: StateFlow<Float> = _volumeDaVoz.asStateFlow()

    fun escolherVolumeDaVoz(fracao: Float) {
        val valor = fracao.coerceIn(VOLUME_DA_VOZ_MIN, 1f)
        prefs.edit { putFloat("volumeDaVoz", valor) }
        _volumeDaVoz.value = valor
    }

    private val _tempos = MutableStateFlow(TEMPOS_PADRAO)

    /** O volume da música dos despertadores ([Tempos]), escolhido na tela principal (Settings). */
    val tempos: StateFlow<Tempos> = _tempos.asStateFlow()

    fun escolherTempos(novos: Tempos) {
        val t = novos.ajustado()
        prefs.edit {
            putFloat("volumeInicio", t.volumeInicio)
            putFloat("volumeFim", t.volumeFim)
        }
        _tempos.value = t
    }

    /**
     * Tudo que as prefs guardam, como JSON: só a migração dos alarmes de antes da corrente lê dele os tempos antigos
     * (as chaves de antes, que ninguém mais grava; veja [migrar]).
     */
    fun temposAntigos(): JSONObject = JSONObject(prefs.all)

    private val _correnteDoTeste = MutableStateFlow(CORRENTE_DO_TESTE_PADRAO)

    /** A corrente que o botão de teste roda, montada pelo dono nos ajustes (Tests): com os tempos curtos de teste ([meta]), menos o Game. */
    val correnteDoTeste: StateFlow<List<Etapa>> = _correnteDoTeste.asStateFlow()

    fun escolherCorrenteDoTeste(corrente: List<Etapa>) {
        prefs.edit { putString("correnteDoTeste", corrente.paraJson().toString()) }
        _correnteDoTeste.value = corrente
    }

    private val _tocarAntes = MutableStateFlow(false)

    /** "Ring first" (Settings › Tests): o teste toca em 10 s, com o STOP e a saudação; desligado (de começo), a atividade abre na hora. Só dos testes. */
    val tocarAntes: StateFlow<Boolean> = _tocarAntes.asStateFlow()

    fun escolherTocarAntes(ligado: Boolean) {
        prefs.edit { putBoolean("tocarAntes", ligado) }
        _tocarAntes.value = ligado
    }

    private val _mapaDoTeste = MutableStateFlow<String?>(null)

    /** "Game map" (Settings › Tests): o id do mapa de todo teste com Game; `null` (de começo) é Random. Só dos testes: o alarme de verdade sorteia. */
    val mapaDoTeste: StateFlow<String?> = _mapaDoTeste.asStateFlow()

    fun escolherMapaDoTeste(id: String?) {
        prefs.edit { if (id == null) remove("mapaDoTeste") else putString("mapaDoTeste", id) }
        _mapaDoTeste.value = id
    }

    private val _avisosDeRemedio = MutableStateFlow<List<AvisoDeRemedio>>(emptyList())

    /**
     * Os lembretes de remédio que saíram da lista na migração, pra tela principal mostrar uma vez ([descartarAvisosDeRemedio]):
     * hora, dias e rótulo de cada um, pra o dono recriar no Chiron.
     */
    val avisosDeRemedio: StateFlow<List<AvisoDeRemedio>> = _avisosDeRemedio.asStateFlow()

    fun guardarAvisosDeRemedio(novos: List<AvisoDeRemedio>) {
        val todos = (_avisosDeRemedio.value + novos).distinct()
        prefs.edit(commit = true) { putString("avisosDeRemedio", JSONArray(todos.map { it.paraJson() }).toString()) }
        _avisosDeRemedio.value = todos
    }

    /** O dono viu o aviso (o botão OK): a lista se apaga. */
    fun descartarAvisosDeRemedio() {
        prefs.edit(commit = true) { remove("avisosDeRemedio") }
        _avisosDeRemedio.value = emptyList()
    }

    private val _sobreMim = MutableStateFlow("")

    /** O que o dono contou de si pra IA da manhã (Settings › "About you"): quem é, o que quer, do que gosta. Vai inteiro na instrução dela. */
    val sobreMim: StateFlow<String> = _sobreMim.asStateFlow()

    fun escreverSobreMim(texto: String) {
        val valor = texto.take(SOBRE_MIM_MAX_LETRAS)
        prefs.edit { putString("sobreMim", valor) }
        _sobreMim.value = valor
    }

    private val _palavras = MutableStateFlow("")

    /**
     * As palavras que o dono usa e o reconhecedor de voz erra (Settings › "Your words": nomes, termos do trabalho), em
     * texto, separadas por vírgula. Vão pro reconhecedor (que tende a elas) e pra IA (que sabe que podem vir trocadas).
     */
    val palavras: StateFlow<String> = _palavras.asStateFlow()

    fun escreverPalavras(texto: String) {
        val valor = texto.take(PALAVRAS_MAX_LETRAS)
        prefs.edit { putString("palavras", valor) }
        _palavras.value = valor
    }

    private val _memoriaDaIa = MutableStateFlow("")
    private val _memoriaEm = MutableStateFlow(0L)

    /**
     * O que a IA anotou do dono na última conversa ([limparAnotacoes]): no fim de cada conversa ela escreve as notas
     * do zero (nada se acumula), e na manhã seguinte lê, se ainda valem ([memoriaVale], 36 h: a janela de um dia que
     * o dono pediu). O dono vê e apaga nos ajustes ("What the AI remembers").
     */
    val memoriaDaIa: StateFlow<String> = _memoriaDaIa.asStateFlow()

    /** Quando (epoch, ms) a IA escreveu [memoriaDaIa]; 0 = nunca. */
    val memoriaEm: StateFlow<Long> = _memoriaEm.asStateFlow()

    /** As anotações pra instrução desta manhã: as da última conversa, se foram escritas há menos de um dia e meio; senão, nada. */
    fun memoriaDaIaValida(agora: Long = System.currentTimeMillis()): String =
        if (memoriaVale(_memoriaEm.value, agora)) _memoriaDaIa.value else ""

    fun guardarMemoriaDaIa(texto: String, agora: Long = System.currentTimeMillis()) {
        val valor = limparAnotacoes(texto)
        val quando = if (valor.isEmpty()) 0L else agora
        prefs.edit {
            putString("memoriaDaIa", valor)
            putLong("memoriaEm", quando)
        }
        _memoriaDaIa.value = valor
        _memoriaEm.value = quando
    }

    /** Chamado uma vez em [App.onCreate]. */
    fun carregar(ctx: Context) {
        prefs = ctx.prefsProtegidas("ajustes")
        _volumeDaVoz.value = prefs.getFloat("volumeDaVoz", VOLUME_DA_VOZ).coerceIn(VOLUME_DA_VOZ_MIN, 1f)
        _tempos.value = Tempos.deJson(JSONObject(prefs.all)) // as chaves das prefs são as do JSON dos Tempos
        _tocarAntes.value = prefs.getBoolean("tocarAntes", false)
        _mapaDoTeste.value = prefs.getString("mapaDoTeste", null)?.takeIf { it in Mapa.sorteaveis }
        prefs.getString("correnteDoTeste", null)?.let { json -> runCatching { correnteDeJson(JSONArray(json)) }.onSuccess { _correnteDoTeste.value = it } }
        prefs.getString("avisosDeRemedio", null)?.let { json ->
            runCatching { JSONArray(json).let { a -> (0 until a.length()).map { AvisoDeRemedio.deJson(a.getJSONObject(it)) } } }.onSuccess { _avisosDeRemedio.value = it }
        }
        _sobreMim.value = prefs.getString("sobreMim", "").orEmpty().take(SOBRE_MIM_MAX_LETRAS)
        _palavras.value = prefs.getString("palavras", "").orEmpty().take(PALAVRAS_MAX_LETRAS)
        _memoriaDaIa.value = limparAnotacoes(prefs.getString("memoriaDaIa", "").orEmpty())
        _memoriaEm.value = prefs.getLong("memoriaEm", 0L)
    }
}
