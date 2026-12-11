package com.implacavel.alarme.jogo.tela

import com.implacavel.alarme.jogo.Evento
import com.implacavel.alarme.jogo.Jogador
import com.implacavel.alarme.jogo.Partida
import com.implacavel.alarme.jogo.TipoDeEvento
import kotlin.math.hypot

/**
 * Do evento do jogo ao som certo, com volume pela distância e lado pela posição: a ponte entre a [Partida] e a [Misturador].
 * Sem Android (testável); quem fala com o áudio é a [Saida]. [banco] pode devolver null enquanto os sons ainda geram.
 */
class Sons(private val mesa: Misturador, private val banco: () -> Banco? = Banco::padrao, private val agora: () -> Long = System::nanoTime) {
    private var temaVisto: String? = null
    private var somAmbiente: Som? = null
    private var veiculoVisto: Any? = null
    private var somMotor: Som? = null
    private var x = Double.NaN
    private var y = Double.NaN
    private var velocidade = 0.0
    private var ultimaMorte = 0L
    private var sequencia = 0

    /** Chamado uma vez por quadro: liga o laço do tema e o motor do veículo (o tom segue a velocidade real). */
    fun passo(p: Partida, dt: Double) {
        val b = banco() ?: return
        if (p.tema.som !== temaVisto) { temaVisto = p.tema.som; somAmbiente = b.ambiente[p.tema.som] }
        mesa.laco(AMBIENTE, somAmbiente)
        val v = p.dirigindo?.tipo
        if (v !== veiculoVisto) { veiculoVisto = v; somMotor = v?.let { b.motor[it.id] } }
        val j = p.jogador
        if (!x.isNaN() && dt > 0) velocidade += (hypot(j.x - x, j.y - y) / dt - velocidade) * 0.2
        x = j.x; y = j.y
        mesa.laco(MOTOR, somMotor, (0.7 + velocidade * 0.19).coerceIn(0.7, 2.4))
    }

    /** Toca o som de [e], visto do [jogador]. */
    fun tocar(e: Evento, jogador: Jogador) {
        val b = banco() ?: return
        val dx = if (e.x.isNaN()) 0.0 else e.x - jogador.x
        val dy = if (e.y.isNaN()) 0.0 else e.y - jogador.y
        // O aviso de encontro e de altar é uma pista: não some com a distância.
        val piso = if (e.tipo == TipoDeEvento.NASCEU_ENCONTRO || e.tipo == TipoDeEvento.ALTAR_A_VISTA) PISTA else 0.0
        val ganho = if (e.x.isNaN()) 1.0 else maxOf(Espaco.ganho(hypot(dx, dy)), piso)
        val lado = Espaco.lado(dx, dy, jogador.angulo)
        fun soar(s: Som?, minimo: Int = 0) { if (s != null) mesa.tocar(s, ganho, lado, 1.0, minimo) }
        when (e.tipo) {
            TipoDeEvento.TIRO -> soar(b.tiro[e.quem] ?: b.tiro.getValue("pistola"))
            TipoDeEvento.ACERTO -> soar(b.acerto)
            TipoDeEvento.AVISO_DE_BICHO -> soar(b.aviso[voz(b, e.quem)])
            TipoDeEvento.BICHO_FERIDO -> soar(b.dor[voz(b, e.quem)], ENTRE_DORES) // a dor não metralha: o lança-chamas e a metralha feririam a cada 0,1 s
            TipoDeEvento.BICHO_MORREU -> { soar(b.morte[voz(b, e.quem)]); combo(b) }
            TipoDeEvento.DANO -> soar(b.dano)
            TipoDeEvento.MORREU -> soar(b.morreu)
            TipoDeEvento.VOLTOU -> soar(b.voltou)
            TipoDeEvento.NASCEU_ENCONTRO -> soar(if (e.quem.isEmpty()) b.nascer else b.nascerChefe)
            TipoDeEvento.ALTAR_A_VISTA -> soar(b.altarVista)
            TipoDeEvento.ALTAR_PEGO -> soar(b.altarPego)
            TipoDeEvento.EXPLOSAO -> soar(b.explosao)
            TipoDeEvento.PORTA -> soar(b.porta)
            TipoDeEvento.QUEBROU -> soar(b.pedra)
            TipoDeEvento.VIDRO -> soar(b.vidro)
            TipoDeEvento.ATROPELOU -> soar(b.atropelo)
            else -> Unit
        }
    }

    /** Matar de novo em até 2 s soma ao combo: o "ping" sobe um tom a cada morte (×2 no tom original). */
    private fun combo(b: Banco) {
        val t = agora()
        sequencia = if (t - ultimaMorte < JANELA_DO_COMBO) sequencia + 1 else 1
        ultimaMorte = t
        if (sequencia >= 2) mesa.tocar(b.combo, 1.0, 0.0, 1.0 + 0.12 * (sequencia - 2).coerceAtMost(5))
    }

    /** Uma pele de tema ("chefe-gelo", "casco-gelo") fala com a voz do tipo (o que vem antes do traço); um id que não conhecemos usa a do Rastejo. */
    private fun voz(b: Banco, id: String) = id.substringBefore('-').takeIf { it in b.aviso } ?: "rastejo"

    private companion object {
        const val AMBIENTE = 0
        const val MOTOR = 1
        const val PISTA = 0.35
        const val ENTRE_DORES = TAXA * 28 / 100
        const val JANELA_DO_COMBO = 2_000_000_000L
    }
}
