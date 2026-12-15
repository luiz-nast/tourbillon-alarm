package com.implacavel.alarme.jogo

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * O bot que joga como um bom jogador (é o mesmo do gancho pelo cabo e das simulações):
 * - segue a rota entre os lugares (a trilha do circuito) por um caminho que evita lava e areia ([Rota]), e vai ao altar;
 * - vira para o bicho visível mais perto e atira, com a arma certa para a distância e o tamanho do bando;
 * - foge do golpe que o bicho avisa e da Bolha, desvia de projétil e anda de lado quando o bando aperta;
 * - pega a vida e a munição que ficaram um pouco fora do ímã;
 * - com [dirige], entra no veículo parado perto quando o bando é grande, atropela e sai quando ele está para explodir ou a luta acaba;
 * - se não sai do lugar, dá um passo de lado e refaz o caminho: nunca fica preso em porta nem em móvel.
 * - o [andarilho] larga a trilha por trechos e anda à toa pelo mapa, como o dono caçando bicho;
 * - o [humano] só vê o campo da tela (`atan(Render.PLANO)`) e o bicho que o [Render] já mostra pela metade (idade de [Render.SURGIR] / 2): escolhe alvo só dentro dele e, ao apanhar, vira para o bicho mais perto, de onde vier.
 * - a [bussola] é um humano que só segue a bússola da tela ([Partida.destino]: o altar, senão o próximo lugar), sem a trilha nem o rumo do circuito.
 * - o [lento] (com o humano andarilho) anda a [VELOCIDADE_DO_LENTO] da velocidade e gira pela metade: o dono às 4h, mais lento que o robô.
 * Um piloto por partida: guarda o campo de caminhos e o tempo das suas decisões.
 */
class Piloto(var dirige: Boolean = true, semente: Long = 1, private val andarilho: Boolean = false, humano: Boolean = false, private val bussola: Boolean = false, private val lento: Boolean = false) {
    private val humano = humano || bussola
    private val acaso = Random(semente)
    private var rota: Rota? = null
    private var alvoNaTrilha = -1
    /**
     * O destino que o piloto da bússola segue: só troca ao chegar nele ou quando há altar (o `progresso` da partida salta entre dois ramos da trilha que passam perto e a bússola pisca entre dois lugares: quem a segue ficava indo e voltando).
     * Se em [DESISTE] s não chega mais perto (dá voltas num anel de paredes), segue a trilha por esse tempo: sem bicho para puxá-lo (o bando só nasce com 12 células andadas), ele ficava ali para sempre.
     */
    private var alvoDaBussola: Ponto? = null
    private var maisPerto = 0.0
    private var chegouMaisPertoEm = 0.0
    private var desistiAte = 0.0
    private var proximaTroca = 0.0
    private var marcaX = 0.0
    private var marcaY = 0.0
    private var marcaEm = 0.0
    private var desatolarAte = 0.0
    private var ladoDoDesatolar = 1.0
    private var semAmeacaDesde = 0.0
    private var carroMarcaX = 0.0
    private var carroMarcaY = 0.0
    private var carroMarcaEm = 0.0
    private var semCarroAte = 0.0
    private var decididoEm = -1.0
    private var alvoVisto: Bicho? = null
    private var fuga = 0.0 to 0.0
    private var tremida = 0.0
    private var lutaDesde = -1.0
    private var vagando = true
    private var trechoAte = acaso.nextDouble(60.0, 90.0)
    private var vagarPara: Ponto? = null
    private var vidaVista = Double.MAX_VALUE

    fun entrada(p: Partida): Entrada {
        if (p.voltandoEm > 0) { alvoNaTrilha = -1; return Entrada() }
        // Entre as duas cartas do altar, a que não custa nada; senão, a primeira.
        p.escolha?.let { cartas -> return Entrada(escolher = cartas.indexOfFirst { it.custo == null }.coerceAtLeast(0)) }
        val rota = rota ?: Rota(p).also { rota = it }
        val j = p.jogador
        // Uma pessoa não reage a cada quadro: o alvo e a fuga são reavaliados a cada REACAO s (e na hora, se o alvo morreu).
        if (p.tempo - decididoEm >= REACAO || alvoVisto?.let { it.vida <= 0 } == true) {
            decididoEm = p.tempo
            val apanhou = j.vida < vidaVista
            vidaVista = j.vida
            alvoVisto = p.bichos.filter { !it.oculto && hypot(it.x - j.x, it.y - j.y) < minOf(VISTA, (4 + 0.93 * (Render.ALCANCE - 4)) * p.visibilidade) && p.linhaLivre(j.x, j.y, it.x, it.y) && (!humano || it.idade >= Render.SURGIR / 2 && (apanhou || abs(diferenca(atan2(it.y - j.y, it.x - j.x), j.angulo)) < Medidor.CAMPO_DA_TELA)) }
                .minByOrNull { hypot(it.x - j.x, it.y - j.y) * if (it.tipo === BOLHA) 0.6 else 1.0 }
            fuga = fuga(p)
            tremida = acaso.nextDouble(-TREMIDA, TREMIDA)
        }
        val alvo = alvoVisto
        if (p.dirigindo != null) return dirigindo(p, rota, alvo)
        escolherArma(p, alvo)

        val perto = p.bichos.count { hypot(it.x - j.x, it.y - j.y) < PERTO_DO_BANDO }
        val veiculo = if (dirige && perto >= BANDO_PARA_DIRIGIR && p.tempo > semCarroAte) p.veiculos.filter { hypot(it.x - j.x, it.y - j.y) < LONGE_PARA_O_VEICULO }.minByOrNull { hypot(it.x - j.x, it.y - j.y) } else null
        if (veiculo != null && p.podeDirigir) { carroMarcaEm = p.tempo; carroMarcaX = veiculo.x; carroMarcaY = veiculo.y; return Entrada(dirigir = true) }
        val destino = destino(p, veiculo)
        rota.ate(destino.x.toInt(), destino.y.toInt())
        val ponto = rota.rumo(j.x, j.y) ?: destino
        val rumo = unitario(ponto.x - j.x, ponto.y - j.y)
        // Com bicho perto, ele segura o avanço e luta (a fuga manda); sem bicho, segue a rota inteira.
        val peso = if (segurando(p, alvo)) PESO_DA_ROTA_NA_LUTA else 1.0
        val andar = rumo.x * peso + fuga.first to rumo.y * peso + fuga.second
        val livre = livre(p, rota, andar.first, andar.second, rumo)
        val mira = alvo?.let { atan2(it.y - j.y, it.x - j.x) } ?: if (livre.first != 0.0 || livre.second != 0.0) atan2(livre.second, livre.first) else j.angulo
        val erro = diferenca(mira, j.angulo)
        // A mão treme: gira para o alvo mais a tremida, e atira quando a mira de verdade cai em cima dele.
        val rumoDaMira = if (alvo != null) erro + tremida else erro
        val ritmo = if (lento) VELOCIDADE_DO_LENTO else 1.0
        val tolerancia = alvo?.let { maxOf(0.05, atan(it.raio / hypot(it.x - j.x, it.y - j.y).coerceAtLeast(0.5))) } ?: 0.0
        return Entrada(
            andarX = (-livre.first * sin(j.angulo) + livre.second * cos(j.angulo)) * ritmo,
            andarY = (livre.first * cos(j.angulo) + livre.second * sin(j.angulo)) * ritmo,
            virar = (rumoDaMira * 4).coerceIn(-GIRO_DO_PILOTO, GIRO_DO_PILOTO) * if (lento) 0.5 else 1.0,
            atirar = alvo != null && abs(erro) < tolerancia,
        )
    }

    /** Está parado lutando: há bicho à vista a menos de [LUTA] células e a luta não passou de [LUTA_MAX] s (o bicho que não vem, atrás de uma janela ou na lava, não prende o piloto). */
    private fun segurando(p: Partida, alvo: Bicho?): Boolean {
        val j = p.jogador
        if (alvo == null || hypot(alvo.x - j.x, alvo.y - j.y) >= LUTA) { lutaDesde = -1.0; return false }
        if (lutaDesde < 0) lutaDesde = p.tempo
        return p.tempo - lutaDesde < LUTA_MAX
    }

    /** Para onde ir: o veículo (se vai entrar), o altar, a vida ou munição fora do ímã, ou o ponto da trilha à frente (que só muda quando o jogador chega perto dele). */
    private fun destino(p: Partida, veiculo: VeiculoNoMapa?): Ponto {
        val j = p.jogador
        veiculo?.let { return Ponto(it.x, it.y) }
        p.altar?.let { return Ponto(it.x, it.y) }
        if (p.bichos.none { hypot(it.x - j.x, it.y - j.y) < PERTO_DO_ITEM }) {
            val queroVida = j.vida < j.vidaMax * 0.75
            p.itens.filter { (it.tipo == TipoDeItem.VIDA && queroVida || it.tipo == TipoDeItem.MUNICAO) && !perigosa(p, it.x, it.y) && hypot(it.x - j.x, it.y - j.y).let { d -> d > j.ima && d < LONGE_PARA_O_ITEM } }
                .minByOrNull { hypot(it.x - j.x, it.y - j.y) }?.let { return Ponto(it.x, it.y) }
        }
        if (bussola && p.tempo >= desistiAte) {
            p.destino?.let { d -> if (d.altar || alvoDaBussola.let { it == null || hypot(it.x - j.x, it.y - j.y) < CHEGOU }) { alvoDaBussola = Ponto(d.x, d.y); maisPerto = Double.MAX_VALUE } }
            alvoDaBussola?.let {
                val d = hypot(it.x - j.x, it.y - j.y)
                if (d < maisPerto - CHEGOU) { maisPerto = d; chegouMaisPertoEm = p.tempo }
                if (p.tempo - chegouMaisPertoEm < DESISTE) return it
                desistiAte = p.tempo + DESISTE
                alvoDaBussola = null
            }
        }
        if (andarilho) vagar(p)?.let { return it }
        val trilha = p.mapa.trilha
        // O alvo anda só para a frente: ao chegar perto dele, o próximo, ADIANTE células adiante (o índice mais perto do jogador não serve, a trilha reta passa por cima de lava e a volta fica ao lado da ida).
        if (alvoNaTrilha >= 0) {
            val d = hypot(trilha[alvoNaTrilha].x - j.x, trilha[alvoNaTrilha].y - j.y)
            if (d < CHEGOU) alvoNaTrilha = (alvoNaTrilha + ADIANTE).mod(trilha.size) else if (d > LONGE_DO_ALVO) alvoNaTrilha = -1
        }
        if (alvoNaTrilha < 0) alvoNaTrilha = (p.progresso + ADIANTE).mod(trilha.size)
        // o ponto da trilha em cima de lava ou areia não serve de destino: vai ao primeiro seguro depois dele
        var passos = 0
        while (passos++ < trilha.size && perigosa(p, trilha[alvoNaTrilha].x, trilha[alvoNaTrilha].y)) alvoNaTrilha = (alvoNaTrilha + 1).mod(trilha.size)
        return trilha[alvoNaTrilha]
    }

    /** O andarilho começa vagando e alterna o vagar (60 a 90 s) e a trilha (15 a 30 s): vaga de ponto em ponto, sorteados a 15 a 30 células e com caminho até eles. Nulo na trilha. */
    private fun vagar(p: Partida): Ponto? {
        if (p.tempo > trechoAte) {
            vagando = !vagando
            trechoAte = p.tempo + if (vagando) acaso.nextDouble(60.0, 90.0) else acaso.nextDouble(15.0, 30.0)
            alvoNaTrilha = -1
            vagarPara = null
        }
        if (!vagando) return null
        val j = p.jogador
        if (vagarPara?.let { hypot(it.x - j.x, it.y - j.y) < CHEGOU } != false) {
            val rota = rota!!
            vagarPara = (1..20).map { val a = acaso.nextDouble(2 * PI); val r = acaso.nextDouble(15.0, 30.0); Ponto(j.x + cos(a) * r, j.y + sin(a) * r) }
                .firstOrNull { p.noMapa(it.x, it.y) && p.cabe(it.x, it.y) && !perigosa(p, it.x, it.y) && run { rota.ate(it.x.toInt(), it.y.toInt()); rota.custoEm(j.x.toInt(), j.y.toInt()) >= 0 } }
        }
        return vagarPara
    }

    /** O item que caiu na lava ou na areia que prende não vale o caminho. */
    private fun perigosa(p: Partida, x: Double, y: Double) = p.mapa.celula(x.toInt(), y.toInt()).let { it.danoPorSegundo > 0 || it.prende }

    /** O que foge e desvia: o golpe avisado, a Bolha, o bando em cima e o projétil que vem. Devolve o vetor (não unitário) a somar ao rumo. */
    private fun fuga(p: Partida): Pair<Double, Double> {
        val j = p.jogador
        var x = 0.0
        var y = 0.0
        for (b in p.bichos) {
            val d = hypot(b.x - j.x, b.y - j.y)
            val peso = when {
                b.tipo === BOLHA && b.fase != Fase.RECUO && d < 4.0 -> 3.0 * (4 - d) / 4
                b.fase == Fase.AVISO && d < b.tipo.alcance * 1.4 && b.tipo.alcance < 3 && b.tempo >= VER_O_AVISO && b.tempo < b.tipo.aviso * p.dificuldade.aviso - 0.1 -> 2.5
                else -> continue
            }
            val u = unitario(j.x - b.x, j.y - b.y)
            x += u.x * peso
            y += u.y * peso
        }
        for (t in p.projeteis) {
            if (!t.doBicho) continue
            val rx = t.x - j.x
            val ry = t.y - j.y
            val v2 = t.vx * t.vx + t.vy * t.vy
            val quando = -(rx * t.vx + ry * t.vy) / v2.coerceAtLeast(1e-9)
            if (quando < 0 || quando > 1.6 || t.percorrido < t.vx.let { hypot(it, t.vy) } * VER_O_AVISO) continue
            val errox = rx + t.vx * quando
            val erroy = ry + t.vy * quando
            if (hypot(errox, erroy) > 0.9) continue
            // sai para o lado oposto ao que a bala ia passar (ou para o lado que sobrar, se ia no meio)
            val lado = if (hypot(errox, erroy) < 0.1) Ponto(-t.vy, t.vx).let { unitario(it.x, it.y) } else unitario(-errox, -erroy)
            x += lado.x * 3
            y += lado.y * 3
        }
        return x to y
    }

    /**
     * O vetor unitário de [x], [y] se o passo à frente cabe e não pisa em perigo (a menos que ele siga o [rumo] do campo de caminhos); senão o mais perto dele, girando de 40 em 40 graus, e
     * se o corpo não sai do lugar por um segundo, um passo de lado por 0,8 s com o campo de caminhos refeito.
     */
    private fun livre(p: Partida, rota: Rota, x: Double, y: Double, rumo: Ponto): Pair<Double, Double> {
        val j = p.jogador
        val agora = p.tempo
        if (agora - marcaEm > JANELA_DE_PRESO) {
            val preso = marcaEm > 0 && hypot(j.x - marcaX, j.y - marcaY) < ANDOU_POUCO && hypot(x, y) > 0.5 && agora > desatolarAte
            marcaX = j.x; marcaY = j.y; marcaEm = agora
            if (preso) { desatolarAte = agora + 0.8; ladoDoDesatolar = if (acaso.nextBoolean()) 1.0 else -1.0; alvoNaTrilha = -1 }
        }
        val u = unitario(x, y)
        if (u.x == 0.0 && u.y == 0.0) return 0.0 to 0.0
        val base = atan2(u.y, u.x) + if (agora < desatolarAte) ladoDoDesatolar * PI / 2 else 0.0
        for (k in 0..8) {
            val giro = (if (k % 2 == 1) 1 else -1) * ((k + 1) / 2) * PASSO_DO_GIRO
            val a = base + giro
            val px = j.x + cos(a) * 0.6
            val py = j.y + sin(a) * 0.6
            // o corpo tem largura: os dois lados do passo também não podem pisar no perigo
            val lado = LARGURA_DO_PASSO
            val ladosLivres = !rota.perigosa((j.x + cos(a) * 0.4 - sin(a) * lado).toInt(), (j.y + sin(a) * 0.4 + cos(a) * lado).toInt()) &&
                !rota.perigosa((j.x + cos(a) * 0.4 + sin(a) * lado).toInt(), (j.y + sin(a) * 0.4 - cos(a) * lado).toInt())
            // o campo de caminhos já pesou o perigo: se o único caminho passa por ele, o rumo dele vale; já a fuga e o desvio nunca empurram para dentro
            val sigoORumo = k == 0 && u.x * rumo.x + u.y * rumo.y > 0.9
            if (p.cabe(px, py) && (sigoORumo || (ladosLivres && !rota.perigosa(px.toInt(), py.toInt())))) return cos(a) to sin(a)
        }
        return cos(base) to sin(base)
    }

    /** A arma que serve à distância e ao bando; só troca de tempos em tempos, porque trocar custa 0,3 s sem atirar. */
    private fun escolherArma(p: Partida, alvo: Bicho?) {
        if (alvo == null || p.tempo < proximaTroca) return
        val j = p.jogador
        val d = hypot(alvo.x - j.x, alvo.y - j.y)
        val bando = p.bichos.count { hypot(it.x - alvo.x, it.y - alvo.y) < 4.0 }
        val ordem = when {
            d > 16 -> listOf("rifle", "arpao", "metralha")
            d > 7 -> if (bando >= 3) listOf("raio", "morteiro", "arpao", "metralha", "rifle") else listOf("metralha", "rifle", "arpao", "raio", "morteiro")
            d > 3.5 -> if (bando >= 3) listOf("escopeta", "raio", "morteiro", "metralha", "arpao") else listOf("metralha", "escopeta", "rifle", "raio")
            else -> listOf("lanca-chamas", "escopeta", "metralha", "raio")
        }
        val id = ordem.firstOrNull { id -> j.armas.any { it.id == id } && (j.municao[id] ?: 0) > 0 } ?: PISTOLA.id
        if (id != j.arma.id) { p.escolherArma(id); proximaTroca = p.tempo + TROCA_MINIMA }
    }

    /** Dentro do veículo: vai atropelar o bicho mais perto ou segue a rota, e sai quando a luta acabou ou ele está para explodir. */
    private fun dirigindo(p: Partida, rota: Rota, alvo: Bicho?): Entrada {
        val j = p.jogador
        val v = p.dirigindo!!
        if (p.bichos.any { hypot(it.x - j.x, it.y - j.y) < VISTA }) semAmeacaDesde = p.tempo
        if (hypot(v.x - carroMarcaX, v.y - carroMarcaY) > CARRO_ANDOU) { carroMarcaEm = p.tempo; carroMarcaX = v.x; carroMarcaY = v.y }
        // Sai também do carro encalhado (na parede, atrás de bicho) em vez de forçá-lo até o fim da luta.
        if (v.vida < v.tipo.vida * 0.25 || p.tempo - semAmeacaDesde > SAIR_SEM_AMEACA || p.tempo - carroMarcaEm > CARRO_ENCALHADO) {
            semCarroAte = p.tempo + SEM_CARRO_DEPOIS_DE_SAIR
            return Entrada(dirigir = true)
        }
        // com alvo, vai reto nele: a rota (um Dijkstra no mapa todo) só se calcula sem alvo, e para o mesmo destino da caminhada, que só muda ao chegar perto
        val destino = alvo?.let { Ponto(it.x, it.y) } ?: destino(p, null)
        if (alvo == null) rota.ate(destino.x.toInt(), destino.y.toInt())
        val ponto = if (alvo != null) destino else rota.rumo(j.x, j.y) ?: destino
        val erro = diferenca(atan2(ponto.y - j.y, ponto.x - j.x), j.angulo)
        val a = alvo?.let { abs(diferenca(atan2(it.y - j.y, it.x - j.x), j.angulo)) }
        return Entrada(andarY = if (abs(erro) > 0.7) 0.4 else 1.0, virar = (erro * 3).coerceIn(-1.0, 1.0), atirar = a != null && a < 0.15)
    }

    private fun unitario(x: Double, y: Double): Ponto = hypot(x, y).let { if (it < 1e-6) Ponto(0.0, 0.0) else Ponto(x / it, y / it) }

    /** a - b em [-PI, PI). */
    private fun diferenca(a: Double, b: Double) = (a - b + PI).mod(2 * PI) - PI

    private companion object {
        const val VISTA = 18.0
        /** Pontos da trilha à frente que ele mira, e quantos antes dele a mira troca. */
        const val ADIANTE = 12
        const val CHEGOU = 3.0
        const val DESISTE = 20.0
        const val LONGE_DO_ALVO = 45.0
        const val LONGE_PARA_O_VEICULO = 10.0
        const val BANDO_PARA_DIRIGIR = 4
        const val PERTO_DO_BANDO = 12.0
        const val SAIR_SEM_AMEACA = 4.0
        const val CARRO_ANDOU = 1.5
        const val CARRO_ENCALHADO = 3.0
        /** Depois de sair do carro, não volta a ele por este tempo (senão entra e encalha de novo). */
        const val SEM_CARRO_DEPOIS_DE_SAIR = 10.0
        const val PERTO_DO_ITEM = 5.0
        const val LONGE_PARA_O_ITEM = 7.0
        const val TROCA_MINIMA = 1.0
        const val LARGURA_DO_PASSO = 0.3
        const val GIRO_DO_PILOTO = 0.4
        const val VELOCIDADE_DO_LENTO = 0.6
        const val REACAO = 0.2
        /** Quanto uma pessoa leva para ver o aviso do golpe (ou o projétil saindo) e começar a se mexer. */
        const val VER_O_AVISO = 0.45
        const val LUTA = 9.0
        const val LUTA_MAX = 7.0
        const val PESO_DA_ROTA_NA_LUTA = 0.0
        /** O quanto a mira balança para cada lado, em radianos. */
        const val TREMIDA = 0.16
        const val JANELA_DE_PRESO = 1.0
        const val ANDOU_POUCO = 0.3
        const val PASSO_DO_GIRO = 0.7
    }
}
