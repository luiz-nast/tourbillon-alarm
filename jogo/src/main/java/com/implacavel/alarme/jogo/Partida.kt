package com.implacavel.alarme.jogo

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.tan
import kotlin.random.Random

/**
 * O que muda com a dificuldade (a meta de mortes nunca muda): bichos por encontro, velocidade dos bichos, tempo do aviso
 * (1 = normal), dano recebido, chance de vida por morte, auto-fire ao mirar e escuridão da luz do tema.
 */
enum class Dificuldade(
    val minEncontro: Int,
    val maxEncontro: Int,
    val velocidade: Double,
    val aviso: Double,
    val dano: Double,
    val chanceDeVida: Double,
    val autoFire: Boolean,
    val escuridao: Double,
) {
    EASY(4, 6, 0.8, 1.5, 0.6, 0.35, true, 0.7),
    NORMAL(5, 8, 1.0, 1.0, 1.0, 0.2, false, 1.0),
    HARD(7, 10, 1.25, 0.75, 1.4, 0.1, false, 1.4),
}

/**
 * Entrada de um passo: andar x (-1 esquerda, 1 direita) e y (-1 trás, 1 frente), virar (-1 esquerda, 1 direita), atirar,
 * dirigir (entra no veículo perto) e escolher (índice da carta do altar, -1 = nenhuma).
 */
data class Entrada(
    val andarX: Double = 0.0,
    val andarY: Double = 0.0,
    val virar: Double = 0.0,
    val atirar: Boolean = false,
    val dirigir: Boolean = false,
    val escolher: Int = -1,
)

/** Coisas que a tela transforma em som ou tremida. [quem] é o id da arma (TIRO) ou do bicho (AVISO_DE_BICHO, BICHO_MORREU). */
enum class TipoDeEvento { TIRO, ACERTO, AVISO_DE_BICHO, BICHO_MORREU, DANO, MORREU, VOLTOU, NASCEU_ENCONTRO, ALTAR_A_VISTA, ALTAR_PEGO, EXPLOSAO, PORTA }

data class Evento(val tipo: TipoDeEvento, val quem: String = "")

/** O que a tela precisa depois de cada passo. [voltandoEm] é o tempo que falta, em segundos, quando [morto]; [escolha] são as cartas do altar. */
data class Estado(
    val vida: Int,
    val vidaMax: Int,
    val mortes: Int,
    val morto: Boolean,
    val voltandoEm: Double,
    val andando: Boolean,
    val emVeiculo: Boolean,
    val podeDirigir: Boolean,
    val escolha: List<Melhoria>?,
    val eventos: List<Evento>,
)

class Altar(val x: Double, val y: Double, val indice: Int)

/** Um tiro lento. [doBicho] fere o jogador (e ignora bichos e objetos); senão fere os [Alvo]s. [sprite] é o id em [SpritesDeObjetos]. */
class Projetil(
    var x: Double, var y: Double, val vx: Double, val vy: Double, val dano: Int, val area: Double, val autor: String,
    val doBicho: Boolean = false, val sprite: String = "projetil",
)

enum class TipoDeItem(val sprite: String) { VIDA("vida"), MUNICAO("municao") }

class Item(var x: Double, var y: Double, val tipo: TipoDeItem)

/**
 * O jogo inteiro, sem Android: jogador, bichos, tiros, encontros, altares e contagem. A tela chama [passo] a cada quadro e
 * o [Render] desenha. [mortes] (de bichos) só sobe: morrer não tira nada. Posições em células; ângulo em radianos.
 * Os encontros nascem à frente no circuito; nos marcos de 20/40/60/80% da [meta] aparece um altar; em 90%, o chefe do tema.
 * [mortesIniciais] são as mortes que a corrente já tinha: [mortes] e os marcos contam o total, e os altares já passados não nascem.
 */
class Partida(val mapa: Mapa, val meta: Int, var dificuldade: Dificuldade, semente: Long, mortesIniciais: Int = 0) {
    val tema = TEMAS.first { it.id == mapa.tema }
    /** As regras do tema desta partida: estado delas mora aqui, não no tema. */
    private val regras = tema.regras.map { it() }
    val jogador = Jogador(mapa.nascer.x, mapa.nascer.y)
    val bichos = mutableListOf<Bicho>()
    val projeteis = mutableListOf<Projetil>()
    val itens = mutableListOf<Item>()
    val objetos = mutableListOf<ObjetoVivo>()
    /** Os veículos parados; o que o jogador dirige não está aqui, está em [dirigindo]. */
    val veiculos = mutableListOf<VeiculoNoMapa>()
    /** Os pontos de estacionamento do mapa, fixos: um veículo destruído volta a aparecer num deles. */
    private val vagas = mutableListOf<Vaga>()
    private class Pendente(val tipo: Veiculo, var falta: Double)
    private val pendentes = mutableListOf<Pendente>()
    /** 0 = fechada, 1 = aberta (porta aberta, parede quebrada); índice y * largura + x. */
    val abertura = FloatArray(mapa.largura * mapa.altura)
    var altar: Altar? = null
        private set
    var mortes = mortesIniciais
        private set
    var mortesDoJogador = 0
        private set
    /** Mortes de bichos por id da arma ("ambiente" para o que não foi tiro, como o barril sozinho). */
    val abatidos = mutableMapOf<String, Int>()
    var escolha: List<Melhoria>? = null
        private set
    var voltandoEm = 0.0
        private set
    /** Segundos desde o último tiro: o desenho da arma recua com isto. */
    var desdeOTiro = 99.0
        private set
    var dirigindo: VeiculoNoMapa? = null
        private set
    /**
     * O que as [RegraDoTema] ligam e o núcleo já lê. Voltam ao padrão antes de cada passo das regras: a regra liga de novo a cada passo.
     * [escondido]: os bichos não perseguem nem avisam (moita). [visibilidade]: 1 = normal, menos que 1 aproxima a névoa e escurece (nevasca, tempestade).
     * [multChao]: multiplica a velocidade do jogador (areia que prende, moita lenta); 0 prende.
     */
    var escondido = false
    var visibilidade = 1.0
    var multChao = 1.0
    /** Índice do ponto da [Mapa.trilha] mais perto do jogador. */
    var progresso = 0
        private set

    private val sorteio = Random(semente)
    private val detector = DetectorDeMovimento()
    private val limiares = listOf(0.2, 0.4, 0.6, 0.8).map { ceil(meta * it).toInt() }
    private val limiarDoChefe = ceil(meta * 0.9).toInt()
    private var eventos = mutableListOf<Evento>()
    private var autor = AMBIENTE
    private var recarga = 0.0
    private var tempoEncontro = PRIMEIRO_ENCONTRO
    private var parado = 0.0
    private var golpeDoVeiculo = 0.0
    private var proximoAltar = limiares.count { it <= mortesIniciais }
    private var chefeNasceu = false
    private var ultimoAltar = mapa.nascer
    private var campo = IntArray(0)
    private var campoCelula = -1

    init {
        for (cy in 0 until mapa.altura) for (cx in 0 until mapa.largura) {
            val nome = mapa.celula(cx, cy).objeto ?: continue
            val x = cx + 0.5
            val y = cy + 0.5
            OBJETOS.firstOrNull { it.id == nome }?.let { objetos += ObjetoVivo(it, x, y) } ?: vagas.add(Vaga(VEICULOS.first { it.id == nome }, x, y, rumoDaVaga(cx, cy)))
        }
        vagas.forEach { veiculos += VeiculoNoMapa(it.tipo, it.x, it.y, it.angulo) }
        vagas.map { it.tipo }.distinct().forEach { it.sprites } // fotografa agora, não no meio de um quadro
        achar(mapa.trilha.size)
    }

    fun passo(dt: Double, entrada: Entrada): Estado {
        eventos = mutableListOf()
        if (voltandoEm > 0) {
            voltandoEm -= dt
            if (voltandoEm <= 0) renascer()
        } else {
            val t = if (escolha != null) dt * CAMERA_LENTA else dt
            escolher(entrada.escolher)
            escondido = false
            visibilidade = 1.0
            multChao = 1.0
            regras.forEach { it.passo(this, t) }
            andar(t, entrada)
            atirar(t, entrada)
            projeteis.toList().forEach { projetil(it, t) }
            bichos.toList().forEach { it.tipo.passo(it, this, t) }
            itens.toList().forEach { item(it, t) }
            portas(t)
            reaparecer(t)
            encontros(t)
            altares()
            if (jogador.vida <= 0) morrer()
        }
        val andando = detector.passo(dt, jogador.x, jogador.y, if (dirigindo != null) ESCALA_DE_VEICULO else 1.0)
        parado = if (andando) 0.0 else parado + dt
        return Estado(
            ceil(jogador.vida).toInt(), jogador.vidaMax, mortes, voltandoEm > 0, voltandoEm, andando, dirigindo != null, podeDirigir, escolha, eventos,
        )
    }

    /** O botão DRIVE vale: dentro de um veículo (para sair) ou perto de um parado (para entrar). */
    val podeDirigir get() = dirigindo != null || veiculos.any { perto(it.x, it.y, ALCANCE_DO_VEICULO) }

    fun evento(tipo: TipoDeEvento, quem: String = "") { eventos += Evento(tipo, quem) }

    private fun perto(x: Double, y: Double, raio: Double) = hypot(jogador.x - x, jogador.y - y) < raio

    private fun alvos(): List<Alvo> = bichos + objetos

    // ---- jogador

    /** A célula barra o corpo? Parede que não passa e porta fechada barram, de qualquer altura. */
    fun bloqueia(cx: Int, cy: Int): Boolean {
        val c = mapa.celula(cx, cy)
        return c.parede != null && !c.passa && abertura[cy * mapa.largura + cx] <= 0.6f
    }

    /** Um corpo de [raio] (um quadrado) cabe em (x, y), sem tocar parede que barra? */
    internal fun cabe(x: Double, y: Double, raio: Double = RAIO_JOGADOR) =
        !bloqueia(floor(x - raio).toInt(), floor(y - raio).toInt()) && !bloqueia(floor(x + raio).toInt(), floor(y - raio).toInt()) &&
            !bloqueia(floor(x - raio).toInt(), floor(y + raio).toInt()) && !bloqueia(floor(x + raio).toInt(), floor(y + raio).toInt())

    private fun andar(dt: Double, e: Entrada) {
        val j = jogador
        if (e.dirigir) if (dirigindo == null) dirigir() else sair()
        dirigindo?.let { return conduzir(it, dt, e) }
        j.angulo += e.virar.coerceIn(-1.0, 1.0) * GIRO * dt
        val tamanho = hypot(e.andarX, e.andarY).coerceAtLeast(1.0)
        val velocidade = VELOCIDADE * j.multVelocidade * multChao * dt
        val frente = e.andarY / tamanho * velocidade
        val lado = e.andarX / tamanho * velocidade
        val dx = cos(j.angulo) * frente - sin(j.angulo) * lado
        val dy = sin(j.angulo) * frente + cos(j.angulo) * lado
        // Um eixo de cada vez: bater de lado numa parede desliza em vez de parar.
        if (cabe(j.x + dx, j.y)) j.x += dx
        if (cabe(j.x, j.y + dy)) j.y += dy
    }

    // ---- veículos

    /** Entra no veículo parado mais perto (se há um ao alcance): a câmera passa a olhar pelo nariz dele. */
    fun dirigir() {
        val v = veiculos.filter { perto(it.x, it.y, ALCANCE_DO_VEICULO) }.minByOrNull { hypot(it.x - jogador.x, it.y - jogador.y) } ?: return
        veiculos -= v
        dirigindo = v
        jogador.x = v.x
        jogador.y = v.y
        jogador.angulo = v.angulo
    }

    /** Sai: o veículo para onde está (com a vida que tem) e o jogador desce ao lado dele, onde couber. */
    fun sair() {
        val v = dirigindo ?: return
        v.vx = 0.0
        v.vy = 0.0
        veiculos += v
        dirigindo = null
        listOf(1, -1).map { v.angulo + it * PI / 2 }.firstOrNull { cabe(v.x + cos(it) * LADO_DA_PORTA, v.y + sin(it) * LADO_DA_PORTA) }
            ?.let { jogador.x = v.x + cos(it) * LADO_DA_PORTA; jogador.y = v.y + sin(it) * LADO_DA_PORTA }
    }

    private fun conduzir(v: VeiculoNoMapa, dt: Double, e: Entrada) {
        val j = jogador
        v.angulo = j.angulo // o arrastar da tela já girou o jogador
        val impacto = v.conduzir(this, dt, e.andarY, (e.virar + e.andarX).coerceIn(-1.0, 1.0))
        j.x = v.x
        j.y = v.y
        j.angulo = v.angulo
        atropelar(v, dt)
        if (impacto > IMPACTO_SEM_DANO) avariar((impacto - IMPACTO_SEM_DANO) * DANO_DO_IMPACTO)
    }

    /** Quem o veículo pega, rápido, morre como "atropelar"; o que aguenta mais que o golpe (elite, chefe) leva o golpe e custa vida ao veículo, a cada meio segundo. */
    private fun atropelar(v: VeiculoNoMapa, dt: Double) {
        golpeDoVeiculo -= dt
        if (v.velocidade < VELOCIDADE_DO_ATROPELO) return
        autor = ATROPELAR
        for (b in bichos.filter { hypot(it.x - v.x, it.y - v.y) < v.tipo.raio + it.raio }) {
            if (b.vida <= DANO_DO_ATROPELO) b.levar(b.vida, this)
            else if (golpeDoVeiculo <= 0) { b.levar(DANO_DO_ATROPELO, this); golpeDoVeiculo = 0.5; avariar(DANO_DO_ATROPELO.toDouble()) }
        }
        autor = AMBIENTE
    }

    /** Tira [dano] da vida do veículo; ao zerar ele explode (o jogador sai antes e sente a explosão). */
    private fun avariar(dano: Double) {
        val v = dirigindo ?: return
        v.vida -= dano
        if (dano >= 1) evento(TipoDeEvento.DANO)
        if (v.vida > 0) return
        dirigindo = null
        pendentes += Pendente(v.tipo, TEMPO_DE_REAPARECER)
        explodir(v.x, v.y, 3.0, 30)
    }

    /** O veículo destruído volta numa vaga livre, longe do jogador, depois de [TEMPO_DE_REAPARECER] s (sem vaga longe, espera). */
    private fun reaparecer(dt: Double) {
        val j = jogador
        pendentes.removeAll { pendente ->
            pendente.falta -= dt
            if (pendente.falta > 0) return@removeAll false
            val vaga = vagas.filter { v ->
                v.tipo === pendente.tipo && hypot(v.x - j.x, v.y - j.y) >= DISTANCIA_DE_REAPARECER && veiculos.none { hypot(it.x - v.x, it.y - v.y) < 1.0 }
            }.randomOrNull(sorteio)
            vaga?.let { veiculos += VeiculoNoMapa(it.tipo, it.x, it.y, it.angulo) } != null
        }
    }

    /** O nariz do veículo da célula (cx, cy) aponta para onde há mais chão do mesmo piso (a rua), até 12 células; empate resolvido pela paridade da célula. */
    private fun rumoDaVaga(cx: Int, cy: Int): Double {
        val rua = mapa.celula(cx, cy).piso
        val livres = listOf(1 to 0, 0 to 1, -1 to 0, 0 to -1).map { (dx, dy) -> (1..12).takeWhile { mapa.celula(cx + it * dx, cy + it * dy).let { c -> c.passavel && c.piso == rua } }.size }
        val melhores = livres.indices.filter { livres[it] == livres.max() }
        return melhores[(cx + cy) % melhores.size] * PI / 2
    }

    private fun atirar(dt: Double, e: Entrada) {
        val j = jogador
        val a = if (dirigindo != null) PISTOLA else j.arma // pela janela do veículo, só a Pistola
        desdeOTiro += dt
        recarga -= dt
        if (recarga > 0) return
        if (!e.atirar && !(dificuldade.autoFire && alvoNaMira(a) != null)) return
        if (a.municao >= 0) {
            val resta = j.municao[a.id] ?: 0
            if (resta <= 0) { j.arma = j.armas.first(); return }
            j.municao[a.id] = resta - 1
        }
        recarga = a.intervalo * j.multIntervalo
        desdeOTiro = 0.0
        evento(TipoDeEvento.TIRO, a.id)
        val dano = a.dano + j.danoExtra
        autor = a.id
        a.disparar(this, dano)
        autor = AMBIENTE
    }

    /** O alvo mais perto na linha da mira, mais perto que a parede; o magnetismo da arma alarga a linha em cone. */
    internal fun alvoNaMira(a: Arma): Alvo? {
        val j = jogador
        val dx = cos(j.angulo)
        val dy = sin(j.angulo)
        val parede = distanciaParede(j.x, j.y, j.angulo)
        val cone = tan(a.magnetismo)
        return alvos().filter {
            val frente = (it.x - j.x) * dx + (it.y - j.y) * dy
            frente in 0.0..parede && abs((it.x - j.x) * dy - (it.y - j.y) * dx) < it.raio + frente * cone
        }.minByOrNull { (it.x - j.x) * dx + (it.y - j.y) * dy }
    }

    /** A célula barra a vista e o tiro? Só a parede que o render não deixa ver por cima (altura 1,5); muretas de 0,5 e 1 não. */
    fun barraVista(cx: Int, cy: Int) = bloqueia(cx, cy) && mapa.celula(cx, cy).altura >= ALTURA_QUE_FECHA_A_VISTA

    /** Distância até a primeira célula que barra a vista e o tiro ([barraVista]), a partir de (x, y) no ângulo [ang] (DDA). */
    fun distanciaParede(x: Double, y: Double, ang: Double): Double {
        val dx = cos(ang)
        val dy = sin(ang)
        var cx = floor(x).toInt()
        var cy = floor(y).toInt()
        val passoX = if (dx < 0) -1 else 1
        val passoY = if (dy < 0) -1 else 1
        val saltoX = if (dx == 0.0) 1e30 else abs(1 / dx)
        val saltoY = if (dy == 0.0) 1e30 else abs(1 / dy)
        var ladoX = if (dx < 0) (x - cx) * saltoX else (cx + 1 - x) * saltoX
        var ladoY = if (dy < 0) (y - cy) * saltoY else (cy + 1 - y) * saltoY
        var d = 0.0
        while (d < ALCANCE_DO_TIRO) {
            if (ladoX < ladoY) { d = ladoX; ladoX += saltoX; cx += passoX } else { d = ladoY; ladoY += saltoY; cy += passoY }
            if (barraVista(cx, cy)) return d
        }
        return ALCANCE_DO_TIRO
    }

    /** Dá para ver (x1, y1) a partir de (x0, y0), sem parede no meio? */
    fun linhaLivre(x0: Double, y0: Double, x1: Double, y1: Double) = distanciaParede(x0, y0, atan2(y1 - y0, x1 - x0)) >= hypot(x1 - x0, y1 - y0)

    /** Dano a quem recebe: a vida é decimal para a lava gastar aos poucos; o evento só sai de golpes inteiros. */
    fun ferir(dano: Double) {
        if (dirigindo != null) return avariar(dano * dificuldade.dano) // os bichos atacam o veículo, não o jogador dentro
        jogador.vida -= dano * dificuldade.dano
        if (dano >= 1) evento(TipoDeEvento.DANO)
    }

    private fun morrer() {
        jogador.vida = 0.0
        voltandoEm = TEMPO_VOLTA
        mortesDoJogador++
        evento(TipoDeEvento.MORREU)
    }

    /** Volta no último altar, de vida cheia, com armas e melhorias; os bichos somem: ponto seguro de verdade. */
    private fun renascer() {
        jogador.x = ultimoAltar.x
        jogador.y = ultimoAltar.y
        jogador.vida = jogador.vidaMax.toDouble()
        bichos.clear()
        projeteis.clear()
        dirigindo = null
        tempoEncontro = RESPIRO
        campoCelula = -1
        detector.reiniciar()
        achar(mapa.trilha.size)
        evento(TipoDeEvento.VOLTOU)
    }

    // ---- bichos, tiros e itens

    /** Anda [passo] em direção ao jogador: na célula dele vai nele; senão, ao centro da vizinha mais perto dele pelo BFS. */
    fun aproximar(b: Bicho, passo: Double) {
        val j = jogador
        val celula = j.x.toInt() + j.y.toInt() * mapa.largura
        if (celula != campoCelula) { campo = mapa.distancias(j.x.toInt(), j.y.toInt()); campoCelula = celula }
        val cx = b.x.toInt()
        val cy = b.y.toInt()
        val alvo = if (cx == j.x.toInt() && cy == j.y.toInt()) Ponto(j.x, j.y) else {
            val aqui = campo.getOrElse(cy * mapa.largura + cx) { -1 }
            if (aqui < 0) return
            listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
                .map { (dx, dy) -> Triple(cx + dx, cy + dy, campo.getOrElse((cy + dy) * mapa.largura + cx + dx) { -1 }) }
                .filter { it.third in 0 until aqui }
                .minByOrNull { it.third }
                ?.let { Ponto(it.first + 0.5, it.second + 0.5) } ?: return
        }
        val d = hypot(alvo.x - b.x, alvo.y - b.y)
        val andou = minOf(d, passo)
        if (d > 0) { b.x += (alvo.x - b.x) / d * andou; b.y += (alvo.y - b.y) / d * andou }
    }

    internal fun matar(b: Bicho) {
        bichos -= b
        mortes++
        abatidos.merge(autor, 1, Int::plus)
        evento(TipoDeEvento.BICHO_MORREU, b.tipo.id)
        if (sorteio.nextDouble() < dificuldade.chanceDeVida) itens += Item(b.x, b.y, TipoDeItem.VIDA)
        if (jogador.arma.municao >= 0) itens += Item(b.x, b.y, TipoDeItem.MUNICAO)
    }

    internal fun quebrar(o: ObjetoVivo) {
        objetos -= o
        o.tipo.aoQuebrar(this, o)
    }

    /** Dano [dano] a todo alvo a [raio] de (x, y), e ao jogador. */
    fun explodir(x: Double, y: Double, raio: Double, dano: Int) {
        evento(TipoDeEvento.EXPLOSAO)
        alvos().filter { hypot(it.x - x, it.y - y) < raio + it.raio }.forEach { it.levar(dano, this) }
        if (perto(x, y, raio)) ferir(dano.toDouble())
    }

    private fun projetil(p: Projetil, dt: Double) {
        p.x += p.vx * dt
        p.y += p.vy * dt
        val parede = bloqueia(floor(p.x).toInt(), floor(p.y).toInt())
        if (p.doBicho) {
            val jogador = perto(p.x, p.y, RAIO_JOGADOR)
            if (!jogador && !parede) return
            projeteis -= p
            if (jogador) ferir(p.dano.toDouble())
            return
        }
        val alvo = alvos().firstOrNull { hypot(it.x - p.x, it.y - p.y) < it.raio }
        if (alvo == null && !parede) return
        projeteis -= p
        if (alvo == null) bater(floor(p.x).toInt(), floor(p.y).toInt())
        autor = p.autor
        if (alvo != null) acertar()
        if (p.area > 0) explodir(p.x, p.y, p.area, p.dano) else alvo?.levar(p.dano, this)
        autor = AMBIENTE
    }

    /** Tiro que bateu na célula (cx, cy): se ela é `quebravel`, abre. */
    private fun bater(cx: Int, cy: Int) {
        if (bloqueia(cx, cy) && mapa.celula(cx, cy).quebravel) { abertura[cy * mapa.largura + cx] = 1f; acertar() }
    }

    /** O tiro instantâneo sem alvo: se a primeira parede na mira é `quebravel`, quebra. */
    internal fun baterNaMira() {
        val j = jogador
        val d = distanciaParede(j.x, j.y, j.angulo) + 0.01
        bater(floor(j.x + cos(j.angulo) * d).toInt(), floor(j.y + sin(j.angulo) * d).toInt())
    }

    /** O tiro do jogador acertou algo: a mira e o som do acerto. */
    internal fun acertar() {
        evento(TipoDeEvento.ACERTO)
    }

    private fun item(i: Item, dt: Double) {
        val j = jogador
        val d = hypot(j.x - i.x, j.y - i.y)
        if (d < COLETA) {
            itens -= i
            when (i.tipo) {
                TipoDeItem.VIDA -> j.vida = minOf(j.vidaMax.toDouble(), j.vida + VIDA_DO_ITEM)
                TipoDeItem.MUNICAO -> if (j.arma.municao >= 0) j.municao.merge(j.arma.id, j.arma.municao / 4 + 1, Int::plus)
            }
        } else if (d <= j.ima) {
            i.x += (j.x - i.x) / d * VOO_DO_ITEM * dt
            i.y += (j.y - i.y) / d * VOO_DO_ITEM * dt
        }
    }

    private fun portas(dt: Double) {
        for (i in mapa.portas) {
            val cx = i % mapa.largura + 0.5
            val cy = i / mapa.largura + 0.5
            val alguem = perto(cx, cy, ALCANCE_DA_PORTA) || bichos.any { hypot(it.x - cx, it.y - cy) < ALCANCE_DA_PORTA }
            val antes = abertura[i]
            val passo = (VELOCIDADE_DA_PORTA * dt).toFloat()
            abertura[i] = if (alguem) minOf(1f, antes + passo) else maxOf(0f, antes - passo)
            if (antes == 0f && abertura[i] > 0f) evento(TipoDeEvento.PORTA)
        }
    }

    // ---- encontros, altares e chefe

    /** Acha na trilha o ponto mais perto do jogador, a até [janela] pontos do atual (a trilha é um anel). */
    private fun achar(janela: Int) {
        val t = mapa.trilha
        progresso = (-janela..janela).map { (progresso + it).mod(t.size) }.minBy { hypot(t[it].x - jogador.x, t[it].y - jogador.y) }
    }

    private fun visivel(x: Double, y: Double): Boolean {
        val j = jogador
        val erro = (atan2(y - j.y, x - j.x) - j.angulo + PI).mod(2 * PI) - PI
        return abs(erro) < CAMPO_DE_VISAO && linhaLivre(j.x, j.y, x, y)
    }

    private fun encontros(dt: Double) {
        achar(JANELA_DA_TRILHA)
        if (!chefeNasceu && mortes >= limiarDoChefe) nascerChefe()
        tempoEncontro -= dt
        if (tempoEncontro > 0 || bichos.size >= MAX_VIVOS) return
        tempoEncontro = RESPIRO
        // Quem fica parado leva o encontro mais perto, devagar (no máximo 6 células a menos).
        val aproximar = minOf(6.0, parado / 5).toInt()
        val centro = (1..8).map { mapa.trilha[(progresso + sorteio.nextInt(DISTANCIA_MIN, DISTANCIA_MAX + 1) - aproximar).mod(mapa.trilha.size)] }
            .let { candidatos -> candidatos.firstOrNull { !visivel(it.x, it.y) } ?: candidatos.last() }
        repeat(sorteio.nextInt(dificuldade.minEncontro, dificuldade.maxEncontro + 1)) {
            val ponto = (1..10).map { Ponto(centro.x + sorteio.nextDouble(-1.5, 1.5), centro.y + sorteio.nextDouble(-1.5, 1.5)) }
                .firstOrNull { !bloqueia(it.x.toInt(), it.y.toInt()) } ?: centro
            bichos += Bicho(tema.bichos.random(sorteio), ponto.x, ponto.y)
        }
        evento(TipoDeEvento.NASCEU_ENCONTRO)
    }

    private fun nascerChefe() {
        chefeNasceu = true
        bichos += Bicho(tema.chefe, mapa.marco.x, mapa.marco.y)
        evento(TipoDeEvento.NASCEU_ENCONTRO, tema.chefe.id)
    }

    private fun altares() {
        val a = altar
        if (a == null) {
            if (proximoAltar < limiares.size && mortes >= limiares[proximoAltar]) {
                val p = mapa.trilha[(progresso + DISTANCIA_DO_ALTAR).mod(mapa.trilha.size)]
                altar = Altar(p.x, p.y, proximoAltar++)
                evento(TipoDeEvento.ALTAR_A_VISTA)
            }
            return
        }
        if (!perto(a.x, a.y, ALCANCE_DO_ALTAR)) return
        altar = null
        ultimoAltar = Ponto(a.x, a.y)
        evento(TipoDeEvento.ALTAR_PEGO)
        // Os altares 1 e 3 dão uma arma nova; os 2 e 4 (e o 1 e o 3 sem arma para dar), uma escolha entre duas melhorias.
        val nova = if (a.indice % 2 == 0) ARMAS.filter { it !in jogador.armas }.randomOrNull(sorteio) else null
        if (nova != null) {
            jogador.armas += nova
            jogador.arma = nova
            if (nova.municao >= 0) jogador.municao[nova.id] = nova.municao
        } else {
            val cartas = listOfNotNull(
                jogador.arma.melhorias.filter { it !in jogador.melhorias }.randomOrNull(sorteio),
                MELHORIAS_GERAIS.filter { it !in jogador.melhorias }.randomOrNull(sorteio),
            )
            escolha = cartas.ifEmpty { null }
        }
    }

    private fun escolher(i: Int) {
        val carta = escolha?.getOrNull(i) ?: return
        carta.aplicar(jogador)
        jogador.melhorias += carta
        escolha = null
    }

    companion object {
        const val VELOCIDADE = 3.0
        const val GIRO = 6.0
        const val RAIO_JOGADOR = 0.25
        /** Segundos de "morto" até voltar. */
        const val TEMPO_VOLTA = 4.0
        const val AMBIENTE = "ambiente"
        /** Com a escolha do altar aberta, o jogo anda a esta fração do tempo. */
        private const val CAMERA_LENTA = 0.2
        private const val ALTURA_QUE_FECHA_A_VISTA = 1.5f
        private const val ALCANCE_DO_TIRO = 40.0
        private const val ALCANCE_DO_VEICULO = 1.5
        const val ATROPELAR = "atropelar"
        private const val VELOCIDADE_DO_ATROPELO = 2.0
        private const val DANO_DO_ATROPELO = 8
        private const val IMPACTO_SEM_DANO = 3.0
        private const val DANO_DO_IMPACTO = 6.0
        private const val TEMPO_DE_REAPARECER = 30.0
        private const val DISTANCIA_DE_REAPARECER = 24.0
        private const val LADO_DA_PORTA = 1.1
        private const val ALCANCE_DA_PORTA = 2.2
        private const val VELOCIDADE_DA_PORTA = 2.5
        private const val ALCANCE_DO_ALTAR = 1.0
        private const val DISTANCIA_DO_ALTAR = 12
        private const val COLETA = 0.4
        private const val VOO_DO_ITEM = 8.0
        private const val VIDA_DO_ITEM = 25.0
        private const val PRIMEIRO_ENCONTRO = 3.0
        private const val RESPIRO = 8.0
        private const val MAX_VIVOS = 16
        private const val DISTANCIA_MIN = 10
        private const val DISTANCIA_MAX = 16
        private const val JANELA_DA_TRILHA = 25
        private const val CAMPO_DE_VISAO = 0.7
    }
}
