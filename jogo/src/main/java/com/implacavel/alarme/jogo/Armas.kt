package com.implacavel.alarme.jogo

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * Uma arma. [intervalo] é o tempo entre tiros; [municao] é o cheio (-1 é infinita); [velocidadeProjetil] 0 é tiro instantâneo
 * (senão o projétil voa nessa velocidade, em células por segundo); [area] > 0 explode no impacto; [magnetismo] é o cone de ajuda
 * na mira, em radianos; [melhorias] são as opções que o altar oferece para esta arma.
 *
 * O tiro instantâneo padrão: [leque] balas abertas em [abertura] radianos, com [desvio] de erro, que furam até [furos] alvos
 * (do mais perto ao mais longe) a até [alcance] células; [rastro] é o sprite da trilha que a bala deixa. [papel] é a frase do
 * HUD, [tier] diz em que altar a arma aparece (0 = vem na mão) e [coice] é o tamanho do recuo desenhado. Um jeito de atirar
 * diferente (arco, corrente, cone) herda e troca [disparar].
 */
open class Arma(
    val id: String,
    val nome: String,
    val dano: Int,
    val intervalo: Double,
    val municao: Int = -1,
    val velocidadeProjetil: Double = 0.0,
    val area: Double = 0.0,
    val magnetismo: Double = 0.1,
    val melhorias: List<Melhoria> = emptyList(),
    val papel: String = "",
    val tier: Int = 0,
    val coice: Double = 1.0,
    val leque: Int = 1,
    val abertura: Double = 0.12,
    val desvio: Double = 0.0,
    val furos: Int = 1,
    val alcance: Double = 40.0,
    val rastro: String? = null,
) {
    /** A arte da arma na mão, de [SpritesDeArmas] pelo [id]. */
    val arte: Arte by lazy { SpritesDeArmas.arte(id) }

    /** Os pixels da arte (quadrada, [SpritesDeArmas.TAM] de lado), para quem só quer o ícone. */
    val sprite: IntArray get() = arte.pixels

    /** O dano de um tiro e o intervalo entre tiros, já com as melhorias de [j]. */
    fun danoCom(j: Jogador) = dano + j.extra("$id.dano").toInt()

    /** O alcance do tiro, em células, já com as melhorias de [j]. */
    fun alcanceCom(j: Jogador) = alcance + j.extra("$id.alcance")

    fun intervaloCom(j: Jogador) = intervalo * j.multIntervalo / (1 + j.extra("$id.cadencia")).coerceAtLeast(0.4)

    /** O tiro, com [dano] já somado às melhorias: um projétil lento, ou balas instantâneas na linha da mira. */
    open fun disparar(p: Partida, dano: Int) {
        val j = p.jogador
        if (velocidadeProjetil > 0) {
            p.projeteis += Projetil(j.x, j.y, cos(j.angulo) * velocidadeProjetil, sin(j.angulo) * velocidadeProjetil, dano, area, id)
            return
        }
        val n = leque + j.extra("$id.leque").toInt()
        val abre = (if (leque > 1) abertura else ABERTURA_DUPLA) + j.extra("$id.abertura")
        val empurrados = LinkedHashMap<Bicho, Double>()
        var acertou = false
        for (i in 0 until n) {
            val bala = j.angulo + (if (n > 1) (i / (n - 1.0) - 0.5) * abre else 0.0) +
                (if (desvio > 0) p.acaso.nextDouble(-desvio, desvio) else 0.0)
            acertou = atingir(p, bala, dano, leque > 1, empurrados) || acertou
        }
        if (!acertou) p.baterNaMira()
        val empurra = j.extra("$id.empurra")
        for ((b, ang) in empurrados) if (b.vida > 0) empurrar(p, b, ang, empurra)
    }

    /** Empurra [b] [dist] células na direção [ang], em passos curtos: para na parede em vez de atravessá-la. */
    private fun empurrar(p: Partida, b: Bicho, ang: Double, dist: Double) {
        var andado = 0.0
        while (andado < dist) {
            val passo = min(PASSO_DO_EMPURRAO, dist - andado)
            val x = b.x + cos(ang) * passo
            val y = b.y + sin(ang) * passo
            if (p.bloqueia(x.toInt(), y.toInt())) return
            b.x = x
            b.y = y
            andado += passo
        }
    }

    /** Uma bala instantânea na direção [ang]: fere os alvos da linha e devolve se acertou algum. [solta] (leque) não desenha trilha por bala. */
    private fun atingir(p: Partida, ang: Double, dano: Int, solta: Boolean, empurrados: MutableMap<Bicho, Double>): Boolean {
        val j = p.jogador
        val alcance = alcanceCom(j)
        val paredes = j.extra("$id.parede").toInt()
        val alvos = p.alvosNaMira(this, ang, if (solta) CONE_DO_CHUMBO else magnetismo, paredes).filter { hypot(it.x - j.x, it.y - j.y) <= alcance }.take(furos + j.extra("$id.furos").toInt())
        val fim = alvos.lastOrNull()?.let { hypot(it.x - j.x, it.y - j.y) } ?: min(alcance, p.distanciaParede(j.x, j.y, ang, paredes))
        if (rastro != null && !solta) Efeitos.trilha(p, rastro, j.x + cos(ang) * 0.6, j.y + sin(ang) * 0.6, j.x + cos(ang) * fim, j.y + sin(ang) * fim, 1.1, 0.1)
        val empurra = j.extra("$id.empurra")
        val prende = j.extra("$id.prende")
        for (a in alvos) {
            p.acertar()
            a.levar(dano, p)
            if (prende > 0) p.estados.atordoar(a, prende)
            if (empurra > 0 && a is Bicho) empurrados.putIfAbsent(a, ang)
        }
        return ricochetear(p, alvos, j.x + cos(ang) * (fim - 0.05), j.y + sin(ang) * (fim - 0.05), dano) || alvos.isNotEmpty()
    }

    /** Com a melhoria de ricochete: onde a bala acabou (último alvo, fim do alcance ou parede), ela segue para o alvo mais perto que não foi atingido e que se vê dali. */
    private fun ricochetear(p: Partida, atingidos: List<Alvo>, x: Double, y: Double, dano: Int): Boolean {
        if (p.jogador.extra("$id.ricochete") <= 0) return false
        val alvo = p.alvos().filter { c -> atingidos.none { it === c } && hypot(c.x - x, c.y - y) <= RICOCHETE && p.linhaLivre(x, y, c.x, c.y) }
            .minByOrNull { hypot(it.x - x, it.y - y) } ?: return false
        if (rastro != null) Efeitos.trilha(p, rastro, x, y, alvo.x, alvo.y, 0.5, 0.1)
        p.acertar()
        alvo.levar(dano, p)
        return true
    }

    private companion object {
        /** Cada chumbo de um leque é quase exato: um cone largo faria o bicho do meio roubar os chumbos dos outros. As armas de uma bala só (e o tiro duplo) usam o magnetismo da arma. */
        const val CONE_DO_CHUMBO = 0.04
        /** A abertura do tiro duplo de uma arma de uma bala só: as duas balas saem quase juntas. */
        const val ABERTURA_DUPLA = 0.02
        const val PASSO_DO_EMPURRAO = 0.4
        /** Até onde a bala ricocheteia, em células. */
        const val RICOCHETE = 5.0
    }
}

/** O Morteiro atira em arco: a granada voa por cima dos bichos até a distância do alvo (ou até onde a parede deixa) e explode ali. */
class Morteiro : Arma(
    "morteiro", "Mortar", dano = 5, intervalo = 1.1, municao = 12, velocidadeProjetil = 9.0, area = 2.2, magnetismo = 0.12, tier = 2, coice = 1.6, alcance = 14.0,
    papel = "Arcing blast, crowds",
    melhorias = listOf(
        melhoria("morteiro", "fragmenta", "Cluster shells: 4 fragments", "Slower fire", "estilhacos" to 4.0, "cadencia" to -0.25),
        melhoria("morteiro", "napalm", "Napalm shells: burn the blast", null, "napalm" to 3.0),
        melhoria("morteiro", "pesada", "Heavy shells: +3 damage", "Slower fire", "dano" to 3.0, "cadencia" to -0.3),
    ),
) {
    override fun disparar(p: Partida, dano: Int) {
        val j = p.jogador
        val alvo = p.alvoNaMira(this)
        val voo = (alvo?.let { hypot(it.x - j.x, it.y - j.y) } ?: (p.distanciaParede(j.x, j.y, j.angulo) - 0.3)).coerceIn(1.5, alcanceCom(j))
        p.projeteis += Projetil(
            j.x, j.y, cos(j.angulo) * velocidadeProjetil, sin(j.angulo) * velocidadeProjetil, dano, area + j.extra("$id.area"), id,
            voo = voo, figura = SpritesDeArmas.efeitos.getValue("granada").first(), queima = j.extra("$id.napalm"), estilhacos = j.extra("$id.estilhacos").toInt(),
        )
    }
}

/** O Raio acerta o alvo da mira e pula para o mais perto de cada um, até 4 bichos (e objetos) no total. */
class Raio : Arma(
    "raio", "Arc gun", dano = 2, intervalo = 0.5, municao = 36, magnetismo = 0.14, tier = 2, coice = 0.4, papel = "Chains between 4 foes", alcance = 16.0,
    melhorias = listOf(
        melhoria("raio", "saltos", "Long arc: jumps to 2 more", null, "saltos" to 2.0),
        melhoria("raio", "atordoa", "Stun arc: freezes foes for 1.5 s", null, "atordoa" to 1.5),
        melhoria("raio", "carga", "Overcharge: +2 damage", "Slower fire", "dano" to 2.0, "cadencia" to -0.3),
    ),
) {
    override fun disparar(p: Partida, dano: Int) {
        val j = p.jogador
        val alcance = alcanceCom(j)
        val primeiro = p.alvoNaMira(this)?.takeIf { hypot(it.x - j.x, it.y - j.y) <= alcance }
        if (primeiro == null) {
            val fim = min(alcance, p.distanciaParede(j.x, j.y, j.angulo))
            Efeitos.trilha(p, "raio", j.x, j.y, j.x + cos(j.angulo) * fim, j.y + sin(j.angulo) * fim, 0.28, 0.12, tremor = 0.12)
            p.baterNaMira()
            return
        }
        val atingidos = mutableListOf(primeiro)
        var de = Ponto(j.x, j.y)
        var atual: Alvo? = primeiro
        while (atual != null) {
            Efeitos.trilha(p, "raio", de.x, de.y, atual.x, atual.y, 0.28, 0.12, tremor = 0.12)
            de = Ponto(atual.x, atual.y)
            val aqui = de
            atual = if (atingidos.size >= SALTOS + j.extra("$id.saltos").toInt()) null else p.alvos()
                .filter { c -> atingidos.none { it === c } && hypot(c.x - aqui.x, c.y - aqui.y) <= PULO && p.linhaLivre(aqui.x, aqui.y, c.x, c.y) }
                .minByOrNull { hypot(it.x - aqui.x, it.y - aqui.y) }
            atual?.let { atingidos += it }
        }
        val atordoa = j.extra("$id.atordoa")
        for (a in atingidos) {
            p.acertar()
            a.levar(dano, p)
            if (atordoa > 0) p.estados.atordoar(a, atordoa)
        }
    }

    private companion object {
        const val SALTOS = 4
        const val PULO = 5.0
    }
}

/** O Lança-chamas fere todo alvo num cone curto a cada tiro e põe fogo nele: o fogo segue ferindo, 1 por segundo, por uns 3 s. */
class LancaChamas : Arma(
    "lanca-chamas", "Flamer", dano = 1, intervalo = 0.12, municao = 90, magnetismo = 0.2, tier = 1, coice = 0.25, papel = "Short cone, burns over time", alcance = 4.0,
    melhorias = listOf(
        melhoria("lanca-chamas", "alcance", "Pressure tank: longer flame", "Slower fire", "alcance" to 1.5, "cadencia" to -0.2),
        melhoria("lanca-chamas", "napalm", "Napalm mix: burns 3 s longer", null, "napalm" to 3.0),
        melhoria("lanca-chamas", "bico", "Hot nozzle: faster fire", null, "cadencia" to 0.3),
    ),
) {
    override fun disparar(p: Partida, dano: Int) {
        val j = p.jogador
        val alcance = alcanceCom(j)
        Efeitos.chama(p, alcance)
        val atingidos = p.alvos().filter {
            val d = hypot(it.x - j.x, it.y - j.y)
            val erro = abs((atan2(it.y - j.y, it.x - j.x) - j.angulo + PI).mod(2 * PI) - PI)
            d <= alcance + it.raio && erro < CONE + atan(it.raio / d.coerceAtLeast(0.1)) && p.linhaLivre(j.x, j.y, it.x, it.y)
        }
        if (atingidos.isNotEmpty()) p.acertar()
        for (a in atingidos) {
            a.levar(dano, p)
            if (a !is Bicho || a.vida > 0) p.estados.queimar(a, 3.0 + j.extra("$id.napalm"), id)
        }
    }

    private companion object {
        const val CONE = 0.3
    }
}

val PISTOLA = Arma(
    "pistola", "Pistol", dano = 1, intervalo = 0.25, papel = "Reliable, endless ammo", coice = 0.7, rastro = "traco",
    melhorias = listOf(
        melhoria("pistola", "pesada", "Heavy rounds: +1 damage", "Slower fire", "dano" to 1.0, "cadencia" to -0.3),
        melhoria("pistola", "leve", "Quick trigger: faster fire", null, "cadencia" to 0.25),
        melhoria("pistola", "duplo", "Double tap: 2 bullets a shot", "Slower fire", "leque" to 1.0, "cadencia" to -0.15),
        melhoria("pistola", "perfura", "Piercing: through 1 foe", null, "furos" to 1.0),
    ),
)

val ESCOPETA = Arma(
    "escopeta", "Shotgun", dano = 1, intervalo = 0.85, municao = 20, magnetismo = 0.14, tier = 1, coice = 1.5, papel = "Wide spread, close range",
    leque = 7, abertura = 0.5, desvio = 0.02, alcance = 9.0,
    melhorias = listOf(
        melhoria("escopeta", "largo", "Wide choke: +3 pellets", "Shorter range", "leque" to 3.0, "abertura" to 0.15, "alcance" to -2.5),
        melhoria("escopeta", "empurra", "Slam: pushes foes back", "Slower fire", "empurra" to 1.2, "cadencia" to -0.2),
        melhoria("escopeta", "bomba", "Quick pump: faster fire", null, "cadencia" to 0.3),
    ),
)

val METRALHA = Arma(
    "metralha", "Machine gun", dano = 1, intervalo = 0.09, municao = 90, magnetismo = 0.09, tier = 1, coice = 0.35, papel = "Steady burst, mid range",
    desvio = 0.035, alcance = 24.0, rastro = "traco",
    melhorias = listOf(
        melhoria("metralha", "frio", "Cooled barrel: faster fire", null, "cadencia" to 0.3),
        melhoria("metralha", "ricochete", "Ricochet: bullets bounce to a 2nd foe", "Slower fire", "ricochete" to 1.0, "cadencia" to -0.15),
        melhoria("metralha", "pesada", "Heavy slugs: +1 damage", "Slower fire", "dano" to 1.0, "cadencia" to -0.35),
    ),
)

val ARPAO = Arma(
    "arpao", "Harpoon", dano = 3, intervalo = 1.0, municao = 16, magnetismo = 0.05, tier = 2, coice = 1.1, papel = "Pierces the whole line",
    furos = 6, alcance = 30.0, rastro = "arpao",
    melhorias = listOf(
        melhoria("arpao", "farpa", "Barbed tip: +2 damage", "Slower fire", "dano" to 2.0, "cadencia" to -0.25),
        melhoria("arpao", "prende", "Pinning shaft: foes stuck 2 s", null, "prende" to 2.0),
        melhoria("arpao", "parede", "Wall piercer: through thin walls", null, "parede" to 1.0),
    ),
)

val RIFLE = Arma(
    "rifle", "Rifle", dano = 5, intervalo = 0.9, municao = 16, magnetismo = 0.03, tier = 2, coice = 1.3, papel = "One strong, precise shot",
    alcance = 40.0, rastro = "traco",
    melhorias = listOf(
        melhoria("rifle", "ponta", "Hollow points: +3 damage", "Slower fire", "dano" to 3.0, "cadencia" to -0.3),
        melhoria("rifle", "fura", "Armor piercing: through 2 foes", null, "furos" to 2.0),
        melhoria("rifle", "ferrolho", "Smooth bolt: faster fire", null, "cadencia" to 0.3),
    ),
)

val MORTEIRO = Morteiro()
val RAIO = Raio()
val LANCA_CHAMAS = LancaChamas()

/** As armas que o altar pode dar, na ordem do HUD (a Pistola já vem na mão). Uma fatia nova acrescenta uma linha. */
val ARMAS = listOf(PISTOLA, ESCOPETA, METRALHA, ARPAO, MORTEIRO, RAIO, LANCA_CHAMAS, RIFLE)
