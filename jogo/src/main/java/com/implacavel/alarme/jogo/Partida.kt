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
enum class TipoDeEvento { TIRO, ACERTO, AVISO_DE_BICHO, BICHO_MORREU, DANO, MORREU, VOLTOU, NASCEU_ENCONTRO, ALTAR_A_VISTA, ALTAR_PEGO, EXPLOSAO, PORTA, VIDRO }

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
    /** Bichos caindo (a animação de morte): já não contam, só o [Render] os desenha, por [TipoDeBicho.DURACAO_DA_MORTE]. */
    val mortos = mutableListOf<Bicho>()
    /** Quem nasce nos encontros: os bichos do tema (o `:jogoteste` troca por um só, para ver cada tipo). */
    var bichosDoTema = tema.bichos
    val projeteis = mutableListOf<Projetil>()
    val itens = mutableListOf<Item>()
    val objetos = mutableListOf<ObjetoVivo>()
    val veiculos = mutableListOf<VeiculoNoMapa>()
    /** 0 = fechada, 1 = aberta (porta aberta, parede quebrada); índice y * largura + x. */
    val abertura = FloatArray(mapa.largura * mapa.altura)
    /** A janela que já perdeu o vidro (mesmo índice): a moldura fica, o corpo segue barrado, o projétil e a vista passam sem tinta. */
    val vidroQuebrado = BooleanArray(mapa.largura * mapa.altura)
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
    var veiculo: Veiculo? = null
        private set
    /**
     * O que as [RegraDoTema] ligam e o núcleo já lê. Voltam ao padrão antes de cada passo das regras: a regra liga de novo a cada passo.
     * [escondido]: os bichos não perseguem nem avisam (moita). [visibilidade]: 1 = normal, menos que 1 aproxima a névoa e escurece (nevasca, tempestade).
     * [multChao]: multiplica a velocidade do jogador (areia que prende, moita lenta); 0 prende.
     */
    var escondido = false
    var visibilidade = 1.0
    var multChao = 1.0
    /** Pedidos ao render: [tremor] (0..1) e [dor] (0..1, o vermelho de quem levou dano) decaem sozinhos; [particulas] voam e caem. */
    var tremor = 0.0
        private set
    var dor = 0.0
        private set
    val particulas = Particulas()
    /** 1 = normal; menos que 1 é câmera lenta (o detector e o tempo de voltar seguem em tempo real). A morte do chefe pede [cameraLenta]. */
    var escalaDeTempo = 1.0
    private var lentoRestante = 0.0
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
    private var tempoVeiculo = 0.0
    private var proximoAltar = limiares.count { it <= mortesIniciais }
    private var chefeNasceu = false
    private val vistos = mutableSetOf<TipoDeBicho>()
    private var ultimoAltar = mapa.nascer
    /** O campo de distâncias até a célula do jogador, refeito (no mesmo array) só quando ele troca de célula. */
    private val campo = IntArray(mapa.largura * mapa.altura)
    private var campoCelula = -1

    init {
        for (cy in 0 until mapa.altura) for (cx in 0 until mapa.largura) {
            val nome = mapa.celula(cx, cy).objeto ?: continue
            val x = cx + 0.5
            val y = cy + 0.5
            OBJETOS.firstOrNull { it.id == nome }?.let { objetos += ObjetoVivo(it, x, y) } ?: veiculos.add(VeiculoNoMapa(VEICULOS.first { it.id == nome }, x, y))
        }
        achar(mapa.trilha.size)
        // O Chefe chama Rastejos, mesmo num tema que não os tem.
        (tema.bichos + tema.chefe + RASTEJO).distinct().forEach { it.quadros.preparar() }
    }

    fun passo(dt: Double, entrada: Entrada): Estado {
        eventos = mutableListOf()
        if (lentoRestante > 0) { lentoRestante -= dt; if (lentoRestante <= 0) escalaDeTempo = 1.0 }
        tremor = maxOf(0.0, tremor - dt * DECAIMENTO_DO_TREMOR)
        dor = maxOf(0.0, dor - dt * DECAIMENTO_DA_DOR)
        particulas.passo(dt * escalaDeTempo)
        if (voltandoEm > 0) {
            voltandoEm -= dt
            if (voltandoEm <= 0) renascer()
        } else {
            val t = dt * escalaDeTempo * (if (escolha != null) CAMERA_LENTA else 1.0)
            escolher(entrada.escolher)
            escondido = false
            visibilidade = 1.0
            multChao = 1.0
            regras.forEach { it.passo(this, t) }
            andar(t, entrada)
            atirar(t, entrada)
            projeteis.toList().forEach { projetil(it, t) }
            bichos.toList().forEach { it.tipo.passo(it, this, t) }
            mortos.removeAll { it.tempo += t; it.tempo > TipoDeBicho.DURACAO_DA_MORTE }
            itens.toList().forEach { item(it, t) }
            portas(t)
            encontros(t)
            altares()
            if (jogador.vida <= 0) morrer()
        }
        val escala = if (veiculo != null) 1.0 / 3 else 1.0
        val andando = detector.passo(dt, jogador.x, jogador.y, escala)
        parado = if (andando) 0.0 else parado + dt
        return Estado(
            ceil(jogador.vida).toInt(), jogador.vidaMax, mortes, voltandoEm > 0, voltandoEm, andando, veiculo != null, podeDirigir, escolha, eventos,
        )
    }

    private val podeDirigir get() = veiculo == null && veiculos.any { perto(it.x, it.y, ALCANCE_DO_VEICULO) }

    fun evento(tipo: TipoDeEvento, quem: String = "") { eventos += Evento(tipo, quem) }

    /** A tela treme com [forca] (0..1), se for mais que o tremor em curso. */
    fun tremer(forca: Double) { if (forca > tremor) tremor = minOf(1.0, forca) }

    /** O tempo anda a [escala] do normal por [segundos] reais. */
    fun cameraLenta(segundos: Double, escala: Double) { lentoRestante = segundos; escalaDeTempo = escala }

    private fun perto(x: Double, y: Double, raio: Double) = hypot(jogador.x - x, jogador.y - y) < raio

    private fun alvos(): List<Alvo> = bichos + objetos

    // ---- jogador

    /** A célula barra o corpo? Parede que não passa e porta fechada barram, de qualquer altura. */
    fun bloqueia(cx: Int, cy: Int): Boolean {
        val c = mapa.celula(cx, cy)
        return c.parede != null && !c.passa && abertura[cy * mapa.largura + cx] <= 0.6f
    }

    private fun cabe(x: Double, y: Double) =
        !bloqueia(floor(x - RAIO_JOGADOR).toInt(), floor(y - RAIO_JOGADOR).toInt()) && !bloqueia(floor(x + RAIO_JOGADOR).toInt(), floor(y - RAIO_JOGADOR).toInt()) &&
            !bloqueia(floor(x - RAIO_JOGADOR).toInt(), floor(y + RAIO_JOGADOR).toInt()) && !bloqueia(floor(x + RAIO_JOGADOR).toInt(), floor(y + RAIO_JOGADOR).toInt())

    private fun andar(dt: Double, e: Entrada) {
        val j = jogador
        if (veiculo == null && e.dirigir) veiculos.firstOrNull { perto(it.x, it.y, ALCANCE_DO_VEICULO) }?.let {
            veiculo = it.tipo
            tempoVeiculo = it.tipo.duracao
            veiculos -= it
        }
        val v = veiculo
        if (v != null) {
            tempoVeiculo -= dt
            if (tempoVeiculo <= 0) veiculo = null
        }
        j.angulo += e.virar.coerceIn(-1.0, 1.0) * GIRO * dt
        val andarX = if (v != null) 0.0 else e.andarX
        val andarY = if (v != null) 1.0 else e.andarY
        val tamanho = hypot(andarX, andarY).coerceAtLeast(1.0)
        val velocidade = VELOCIDADE * j.multVelocidade * (v?.velocidade ?: 1.0) * multChao * dt
        val frente = andarY / tamanho * velocidade
        val lado = andarX / tamanho * velocidade
        val dx = cos(j.angulo) * frente - sin(j.angulo) * lado
        val dy = sin(j.angulo) * frente + cos(j.angulo) * lado
        // Um eixo de cada vez: bater de lado numa parede desliza em vez de parar.
        if (cabe(j.x + dx, j.y)) j.x += dx
        if (cabe(j.x, j.y + dy)) j.y += dy
        if (v != null && v.atropela) bichos.filter { perto(it.x, it.y, ATROPELA) }.forEach { it.levar(it.vida, this) }
    }

    private fun atirar(dt: Double, e: Entrada) {
        val j = jogador
        val a = j.arma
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
        if (dano >= TIRO_FORTE) tremer(minOf(0.5, 0.25 + (dano - TIRO_FORTE) * 0.03))
        if (a.velocidadeProjetil == 0.0) quebrarVidros(a)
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
    fun barraVista(cx: Int, cy: Int) = bloqueia(cx, cy) && mapa.celula(cx, cy).let { it.altura >= ALTURA_QUE_FECHA_A_VISTA && !it.janela }

    /** Anda pelas células da linha de (x, y) no ângulo [ang] (DDA) até a distância [ate]: [f] recebe a célula e a distância em que a linha entra nela (só se for menor que [ate]) e devolve true para parar. */
    private inline fun percorrer(x: Double, y: Double, ang: Double, ate: Double, f: (Int, Int, Double) -> Boolean) {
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
        while (d < ate) {
            if (ladoX < ladoY) { d = ladoX; ladoX += saltoX; cx += passoX } else { d = ladoY; ladoY += saltoY; cy += passoY }
            if (d >= ate || f(cx, cy, d)) return
        }
    }

    /** Distância até a primeira célula que barra a vista e o tiro ([barraVista]), a partir de (x, y) no ângulo [ang]. */
    fun distanciaParede(x: Double, y: Double, ang: Double): Double {
        var achou = ALCANCE_DO_TIRO
        percorrer(x, y, ang, ALCANCE_DO_TIRO) { cx, cy, d -> barraVista(cx, cy).also { if (it) achou = d } }
        return achou
    }

    /** Dá para ver (x1, y1) a partir de (x0, y0), sem parede no meio? */
    fun linhaLivre(x0: Double, y0: Double, x1: Double, y1: Double) = distanciaParede(x0, y0, atan2(y1 - y0, x1 - x0)) >= hypot(x1 - x0, y1 - y0)

    /** O corpo passa em linha reta de (x0, y0) a (x1, y1)? Nenhuma célula do caminho [bloqueia] (a mureta barra o corpo, não a vista). */
    fun caminhoLivre(x0: Double, y0: Double, x1: Double, y1: Double): Boolean {
        val passos = ceil(hypot(x1 - x0, y1 - y0) / 0.25).toInt()
        return (1..passos).none { bloqueia((x0 + (x1 - x0) * it / passos).toInt(), (y0 + (y1 - y0) * it / passos).toInt()) }
    }

    /** Dano a quem recebe: a vida é decimal para a lava gastar aos poucos; o evento só sai de golpes inteiros. */
    fun ferir(dano: Double) {
        jogador.vida -= dano * dificuldade.dano
        dor = maxOf(dor, if (dano >= 1) minOf(1.0, 0.45 + dano / 40) else DOR_DA_LAVA)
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
        mortos.clear()
        projeteis.clear()
        veiculo = null
        tempoEncontro = RESPIRO
        detector.reiniciar()
        achar(mapa.trilha.size)
        evento(TipoDeEvento.VOLTOU)
    }

    // ---- bichos, tiros e itens

    /** O campo de distâncias (BFS) até a célula do jogador: cada célula tem os passos até ele, -1 onde não chega. */
    fun campoDoJogador(): IntArray {
        val celula = jogador.x.toInt() + jogador.y.toInt() * mapa.largura
        if (celula != campoCelula) { mapa.distancias(jogador.x.toInt(), jogador.y.toInt(), campo); campoCelula = celula }
        return campo
    }

    /** A vizinha (4 vizinhos) de [cx], [cy] de menor valor no [campo], abaixo de [aqui] (mais perto do alvo) ou, com [afastar], de maior valor acima dele; o índice da célula, ou -1. */
    fun vizinha(campo: IntArray, cx: Int, cy: Int, aqui: Int, afastar: Boolean): Int {
        var melhor = -1
        var valor = aqui
        for (k in 0 until 4) {
            val x = cx + VIZINHA_X[k]
            val y = cy + VIZINHA_Y[k]
            if (x !in 0 until mapa.largura || y !in 0 until mapa.altura) continue
            val v = campo[y * mapa.largura + x]
            if (v >= 0 && (if (afastar) v > valor else v < valor)) { melhor = y * mapa.largura + x; valor = v }
        }
        return melhor
    }

    /** Anda [passo] até (x, y), em linha reta. */
    fun mover(b: Bicho, x: Double, y: Double, passo: Double) {
        val d = hypot(x - b.x, y - b.y)
        val andou = minOf(d, passo)
        if (d > 0) { b.x += (x - b.x) / d * andou; b.y += (y - b.y) / d * andou }
    }

    /** Anda [passo] até o jogador: na célula dele vai nele; senão, ao centro da vizinha mais perto dele pelo BFS (parado se não há caminho). */
    fun aproximar(b: Bicho, passo: Double) {
        val campo = campoDoJogador()
        val cx = b.x.toInt()
        val cy = b.y.toInt()
        if (cx == jogador.x.toInt() && cy == jogador.y.toInt()) return mover(b, jogador.x, jogador.y, passo)
        val aqui = campo.getOrElse(cy * mapa.largura + cx) { -1 }
        if (aqui < 0) return
        val i = vizinha(campo, cx, cy, aqui, afastar = false)
        if (i >= 0) mover(b, i % mapa.largura + 0.5, i / mapa.largura + 0.5, passo)
    }

    /** O bicho cai. Com [contar] falso (a Bolha que estoura sozinha) não vai para a meta, os abatidos nem solta loot. */
    internal fun matar(b: Bicho, contar: Boolean = true) {
        bichos -= b
        b.fase = Fase.MORRENDO
        b.tempo = 0.0
        mortos += b
        evento(TipoDeEvento.BICHO_MORREU, b.tipo.id)
        particulas.gosma(b.x, b.y, 0.45, Particulas.corDoBicho(b.tipo), 18)
        if (b.tipo === tema.chefe) cameraLenta(0.5, 0.3)
        if (contar) {
            mortes++
            abatidos.merge(autor, 1, Int::plus)
            // O elite sempre solta vida e munição em dobro.
            if (b.elite || sorteio.nextDouble() < dificuldade.chanceDeVida) itens += Item(b.x, b.y, TipoDeItem.VIDA)
            if (jogador.arma.municao >= 0) repeat(if (b.elite) 2 else 1) { itens += Item(b.x, b.y, TipoDeItem.MUNICAO) }
        }
        b.tipo.aoMorrer(b, this)
    }

    internal fun quebrar(o: ObjetoVivo) {
        objetos -= o
        o.tipo.aoQuebrar(this, o)
    }

    /** Dano [dano] a todo alvo a [raio] de (x, y), e ao jogador. */
    fun explodir(x: Double, y: Double, raio: Double, dano: Int) {
        evento(TipoDeEvento.EXPLOSAO)
        particulas.fogo(x, y, raio)
        tremer(1.2 - hypot(jogador.x - x, jogador.y - y) / 8)
        alvos().filter { hypot(it.x - x, it.y - y) < raio + it.raio }.forEach { it.levar(dano, this, area = true) }
        if (perto(x, y, raio)) ferir(dano.toDouble())
    }

    private fun projetil(p: Projetil, dt: Double) {
        p.x += p.vx * dt
        p.y += p.vy * dt
        val cx = floor(p.x).toInt()
        val cy = floor(p.y).toInt()
        val parede = bloqueia(cx, cy) && !(mapa.celula(cx, cy).janela && vidroQuebrado[cy * mapa.largura + cx]) // o vidro quebrado deixa o projétil passar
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
        if (alvo == null) bater(cx, cy)
        autor = p.autor
        if (alvo != null) acertar(alvo)
        if (p.area > 0) explodir(p.x, p.y, p.area, p.dano) else alvo?.levar(p.dano, this)
        autor = AMBIENTE
    }

    /** Tiro que bateu na célula (cx, cy): solta lascas da cor dela e, se é `quebravel`, abre (a janela vira cacos). */
    private fun bater(cx: Int, cy: Int) {
        val c = mapa.celula(cx, cy)
        if (!bloqueia(cx, cy)) return
        if (c.janela) { quebrarVidro(cx, cy); return }
        faiscaNaFace(cx, cy, 0.5, Particulas.corDaParede(c.parede ?: return), 10)
        if (c.quebravel) { abertura[cy * mapa.largura + cx] = 1f; acertar(null) }
    }

    /** Faíscas na face da célula (cx, cy) que olha para o jogador, a 0,55 do centro: de dentro da parede o render as esconderia. */
    private fun faiscaNaFace(cx: Int, cy: Int, z: Double, cor: Int, n: Int) {
        val j = jogador
        val d = hypot(j.x - cx - 0.5, j.y - cy - 0.5).coerceAtLeast(0.01)
        particulas.faisca(cx + 0.5 + (j.x - cx - 0.5) / d * 0.55, cy + 0.5 + (j.y - cy - 0.5) / d * 0.55, z, cor, n)
    }

    /** O vidro da janela (cx, cy) quebra: a moldura fica e os cacos voam. */
    private fun quebrarVidro(cx: Int, cy: Int) {
        vidroQuebrado[cy * mapa.largura + cx] = true
        faiscaNaFace(cx, cy, 0.85, COR_DO_VIDRO, 26)
        evento(TipoDeEvento.VIDRO)
    }

    /** O tiro instantâneo atravessa o vidro e o quebra: a primeira janela inteira na linha da mira, antes da parede que barra a vista e de qualquer alvo que o tiro acerte antes dela. */
    private fun quebrarVidros(a: Arma) {
        val j = jogador
        val frente = alvoNaMira(a)?.let { (it.x - j.x) * cos(j.angulo) + (it.y - j.y) * sin(j.angulo) } ?: Double.MAX_VALUE
        percorrer(j.x, j.y, j.angulo, minOf(frente, distanciaParede(j.x, j.y, j.angulo))) { cx, cy, _ ->
            (mapa.celula(cx, cy).janela && !vidroQuebrado[cy * mapa.largura + cx]).also { if (it) quebrarVidro(cx, cy) }
        }
    }

    /** O tiro instantâneo sem alvo: se a primeira parede na mira é `quebravel`, quebra. */
    internal fun baterNaMira() {
        val j = jogador
        val d = distanciaParede(j.x, j.y, j.angulo) + 0.01
        bater(floor(j.x + cos(j.angulo) * d).toInt(), floor(j.y + sin(j.angulo) * d).toInt())
    }

    /** O tiro do jogador acertou [alvo] (ou a parede, se nulo): a mira, o som do acerto e as faíscas no alvo. */
    internal fun acertar(alvo: Alvo?) {
        evento(TipoDeEvento.ACERTO)
        if (alvo != null) particulas.faisca(alvo.x, alvo.y, 0.5, Particulas.corDoAlvo(alvo), 6)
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
        val tipos = sortearTipos()
        repeat(sorteio.nextInt(dificuldade.minEncontro, dificuldade.maxEncontro + 1)) {
            val ponto = (1..10).map { Ponto(centro.x + sorteio.nextDouble(-1.5, 1.5), centro.y + sorteio.nextDouble(-1.5, 1.5)) }
                .firstOrNull { !bloqueia(it.x.toInt(), it.y.toInt()) } ?: centro
            bichos += Bicho(tipos.random(sorteio), ponto.x, ponto.y, sorteio.nextDouble() < chanceDeElite(dificuldade))
        }
        evento(TipoDeEvento.NASCEU_ENCONTRO)
    }

    /** Os tipos de um encontro: no máximo dois, e um tipo que o jogador ainda não viu vem sozinho. */
    private fun sortearTipos(): List<TipoDeBicho> {
        val dois = bichosDoTema.shuffled(sorteio).take(MAX_TIPOS_POR_ENCONTRO)
        val novo = dois.firstOrNull { it !in vistos }
        return (if (novo != null) listOf(novo) else dois).also { vistos += it }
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
        /** Dano de um tiro a partir do qual a tela treme. */
        private const val TIRO_FORTE = 3
        private const val DECAIMENTO_DO_TREMOR = 2.5
        private const val DECAIMENTO_DA_DOR = 1.5
        /** O vermelho fraco de quem fica em cima de lava. */
        private const val DOR_DA_LAVA = 0.2
        private const val COR_DO_VIDRO = 0xFFBFE3F5.toInt()
        private const val ALCANCE_DO_TIRO = 40.0
        private const val ALCANCE_DO_VEICULO = 1.5
        private const val ATROPELA = 0.8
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
        private val VIZINHA_X = intArrayOf(1, -1, 0, 0)
        private val VIZINHA_Y = intArrayOf(0, 0, 1, -1)
        private const val MAX_TIPOS_POR_ENCONTRO = 2
        private const val DISTANCIA_MIN = 10
        private const val DISTANCIA_MAX = 16
        private const val JANELA_DA_TRILHA = 25
        private const val CAMPO_DE_VISAO = 0.7
    }
}
