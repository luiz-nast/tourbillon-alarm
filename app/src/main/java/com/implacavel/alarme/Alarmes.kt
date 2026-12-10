package com.implacavel.alarme

import android.content.ContentResolver
import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lista de alarmes salvos, fonte única da verdade: a tela observa [lista]; receivers e serviço
 * leem e gravam por aqui. Tudo roda na thread principal, então não há concorrência.
 * Grava JSON em [prefsProtegidas], que pode ser lido antes do primeiro desbloqueio.
 */
object Alarmes {
    private lateinit var prefs: SharedPreferences
    private lateinit var resolver: ContentResolver
    private val _lista = MutableStateFlow<List<Alarme>>(emptyList())
    val lista: StateFlow<List<Alarme>> = _lista.asStateFlow()

    /**
     * Chamado uma vez em [App.onCreate], depois do [Ajustes.carregar] (os tempos antigos migram os alarmes antigos). Uma
     * lista no formato antigo é migrada ([lerAlarmes]) e regravada no novo; os lembretes de remédio saem dela e vão pros
     * avisos ([Ajustes.avisosDeRemedio]), gravados antes de a lista mudar, e são desagendados (o disparo e a hora no
     * Chiron). Uma entrada ilegível da lista antiga se perde na regravação (o [lerAlarmes] a ignorava, e a primeira carga
     * já regrava): aceito, é entrada que nunca tocaria.
     */
    fun carregar(ctx: Context) {
        prefs = ctx.prefsProtegidas("alarmes")
        resolver = ctx.contentResolver
        val lido = lerAlarmes(prefs.getString("lista", null), Ajustes.temposAntigos()) { Log.e(TAG, "Alarmes: entrada ilegível, ignorada", it) }
        publicar(lido.alarmes) // avisa também na partida: uma leitura do Chiron antes deste ponto viu a lista vazia
        if (!lido.migrou) return
        lido.avisos.forEach { Log.i(TAG, "Alarmes: lembrete de remédio saiu da lista: ${hhmm(it.hora, it.minuto)}, dias ${it.dias.sorted()}, \"${it.rotulo}\"") }
        Log.i(TAG, "Alarmes: ${lido.alarmes.size} migrados pra corrente, ${lido.avisos.size} lembretes de remédio")
        Ajustes.guardarAvisosDeRemedio(lido.avisos)
        lido.idsDeRemedio.forEach { Agendador.cancelar(ctx, it) }
        gravar(lido.alarmes)
    }

    fun buscar(id: Int): Alarme? = _lista.value.firstOrNull { it.id == id }

    fun novoId(): Int = (_lista.value.maxOfOrNull { it.id } ?: 0) + 1

    /** Insere ou substitui (pelo id), mantendo a lista em ordem de horário. */
    fun salvar(alarme: Alarme) =
        gravar((_lista.value.filter { it.id != alarme.id } + alarme).sortedWith(compareBy({ it.hora }, { it.minuto })))

    fun remover(id: Int) = gravar(_lista.value.filter { it.id != id })

    private fun gravar(lista: List<Alarme>) {
        // commit e não apply: receivers podem ser encerrados pelo sistema logo em seguida
        prefs.edit(commit = true) { putString("lista", JSONArray(lista.map { it.paraJson() }).toString()) }
        publicar(lista)
    }

    /** Troca a [lista] e avisa quem observa o provider dos alarmes ([FonteDosAlarmes]). */
    private fun publicar(lista: List<Alarme>) {
        _lista.value = lista
        resolver.notifyChange(URI_ALARMES, null)
    }
}

/** O que a lista gravada tinha: os [alarmes], os [avisos] dos lembretes de remédio que ficaram de fora (os ids deles em [idsDeRemedio], pra desagendar) e se algo era de antes da corrente ([migrou]: a lista tem que ser regravada). */
internal class Lido(val alarmes: List<Alarme>, val avisos: List<AvisoDeRemedio>, val migrou: Boolean, val idsDeRemedio: List<Int> = emptyList())

/**
 * Os alarmes do JSON salvo em [texto], migrando os de antes da corrente pros [temposAntigos] ([Alarme.deJson]). Entrada
 * ilegível (ou o JSON todo) fica de fora, avisando [falhou]: uma só não pode derrubar o [App] a cada partida, porque aí
 * nenhum alarme tocaria. Quem lê não regrava (quem regrava é o [Alarmes.carregar], se migrou).
 */
internal fun lerAlarmes(texto: String?, temposAntigos: JSONObject? = null, falhou: (Throwable) -> Unit = {}): Lido {
    val json = runCatching { JSONArray(texto ?: "[]") }.getOrElse { falhou(it); return Lido(emptyList(), emptyList(), false) }
    val avisos = mutableListOf<AvisoDeRemedio>()
    val idsDeRemedio = mutableListOf<Int>()
    var migrou = false
    val alarmes = (0 until json.length()).mapNotNull { i ->
        runCatching {
            val o = json.getJSONObject(i)
            if (!o.has("corrente")) {
                migrou = true
                migrar(o, temposAntigos).aviso?.let { avisos += it; idsDeRemedio += o.getInt("id"); return@runCatching null }
            }
            Alarme.deJson(o, temposAntigos)
        }.onFailure(falhou).getOrNull()
    }
    return Lido(alarmes, avisos, migrou, idsDeRemedio)
}
