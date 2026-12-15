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
 * O que muda com a dificuldade (a meta de mortes nunca muda; a vida dos bichos também não: nada de esponja de bala):
 * bichos por encontro, velocidade dos bichos, velocidade dos projéteis deles, tempo do aviso do golpe (1 = normal), dano
 * recebido (o HARD é no máximo o dobro do NORMAL; as mortes do HARD vêm dos bichos, do elite, dos projéteis e do flanco, não do dano),
 * chance de vida por morte, auto-fire ao mirar (só com o jogador andando: parado e sem tocar, nenhuma dificuldade fecha a etapa), escuridão da luz do tema, os [grupos] em que o encontro se divide
 * (o EASY, um, e o NORMAL, dois, nascem pela frente; o HARD, três, e o terceiro vem de trás e longe) (a distância em que nascem é a mesma nas três: [LONGE_DO_BANDO] células de raio, com caminho até 1,5 vez isso).
 * O bando nasce de onde o jogador está, não da trilha, no arco da tela à frente dele, a 14 a 16 células (na tela, onde a névoa cobre só 20 a 30%: o Render mistura o recém-nascido ao fundo, transparente a opaco em 1,5 s), e nunca no semicírculo de trás a menos de 14 células.
 * Quem morre volta a um mapa quieto por [CALMA_AO_VOLTAR] s, e o bando cresce de [PRIMEIRO_BANDO] ao cheio em [RAMPA] s: o HARD, sem isso, derrubava de novo logo depois de voltar.
 * Não há relógio do ritmo: o tempo da partida vem de a luta ser contínua (o bando seguinte nasce quando o atual cai e o jogador andou [ANDADA] células desde o último; parado, o mapa fica quieto) e do tamanho do bando.
 * O mapa é uma grade de regiões ([REGIAO] células de lado), cada uma com a carga de um bando que nasce quando o jogador chega perto dela; a região esgotada e sem bicho vivo fica limpa e não renasce, salvo se a carga que falta não alcança a meta (a mais antiga volta a encher) ou o jogador anda [ESPERA_MAXIMA] s sem o bando seguinte nascer em região com carga.
 *
 * Os números saem da simulação (`EquilibrioTest` confere o tempo, o vazio e um piso de mortes por mapa, com a trilha e o andarilho, e o que o dono vê com o humano; `TabelaDeMetricasTest`, com `METRICAS=1`,
 * gera a tabela). As metas estão em `METRICAS.md`.
 */
enum class Dificuldade(
    val minEncontro: Int,
    val maxEncontro: Int,
    val velocidade: Double,
    val projetil: Double,
    val aviso: Double,
    val dano: Double,
    val chanceDeVida: Double,
    val autoFire: Boolean,
    val escuridao: Double,
    val grupos: Int,
) {
    EASY(6, 7, 0.8, 0.8, 1.5, 0.6, 0.35, true, 0.7, 1),
    NORMAL(8, 12, 1.4, 1.2, 0.8, 2.3, 0.1, false, 1.0, 2),
    HARD(11, 16, 1.6, 1.56, 0.45, 4.2, 0.08, false, 1.4, 3),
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

/**
 * Coisas que a tela transforma em som ou tremida. [quem] é o id da arma (TIRO) ou do bicho (AVISO_DE_BICHO, BICHO_FERIDO,
 * BICHO_MORREU); os outros não levam id. VIDRO é o vidro de uma janela quebrando.
 */
enum class TipoDeEvento {
    TIRO, ACERTO, AVISO_DE_BICHO, BICHO_FERIDO, BICHO_MORREU, DANO, MORREU, VOLTOU, NASCEU_ENCONTRO, ALTAR_A_VISTA, ALTAR_PEGO, EXPLOSAO, PORTA, QUEBROU, VIDRO, ATROPELOU,
}

data class Evento(val tipo: TipoDeEvento, val quem: String = "") {
    /** Onde aconteceu, em células (NaN: junto do jogador): a tela dá volume e lado por aqui. Fora do `equals`, que compara só o fato. */
    var x = Double.NaN
        internal set
    var y = Double.NaN
        internal set
}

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
    /** > 0: vai em arco por cima dos bichos e explode depois de voar tantas células. [figura] troca o sprite pelo id; [queima] (s) põe fogo em quem a explosão pega; [estilhacos] saem da explosão em arcos curtos. */
    val voo: Double = 0.0, val figura: Sprite? = null, val queima: Double = 0.0, val estilhacos: Int = 0,
) {
    var percorrido = 0.0
    /** Altura do pé do sprite: sobe e desce em parábola durante o [voo]. */
    val elevacao get() = if (voo > 0) 0.3 + 3.2 * (percorrido / voo) * (1 - percorrido / voo) else 0.0
}

enum class TipoDeItem(val sprite: String) { VIDA("vida"), MUNICAO("municao") }

/** Um item no chão. A munição leva o id da [arma] a que pertence (vazio: a da mão quando for pega). */
class Item(var x: Double, var y: Double, val tipo: TipoDeItem, val arma: String = "")

/**
 * O jogo inteiro, sem Android: jogador, bichos, tiros, encontros, altares e contagem. A tela chama [passo] a cada quadro e
 * o [Render] desenha. [mortes] (de bichos) só sobe: morrer não tira nada. Posições em células; ângulo em radianos.
 * Os encontros nascem à frente de onde o jogador está; nos marcos de 20/40/60/80% da [meta] aparece um altar; em 90% (com meta pequena, 12 mortes antes do fim), o chefe do tema.
 * [mortesIniciais] são as mortes que a corrente já tinha: [mortes] e os marcos contam o total, e os altares já passados não nascem, mas dão as armas.
 */
class Partida(val mapa: Mapa, val meta: Int, var dificuldade: Dificuldade, semente: Long, mortesIniciais: Int = 0) {
    val tema = TEMAS.first { it.id == mapa.tema }
    /** As regras do tema desta partida: estado delas mora aqui, não no tema. */
    private val regras = tema.regras.map { it() }
    val jogador = Jogador(mapa.nascer.x, mapa.nascer.y).also { it.angulo = mapa.olhar }
    val bichos = mutableListOf<Bicho>()
    /** Bichos caindo (a animação de morte): já não contam, só o [Render] os desenha, por [TipoDeBicho.DURACAO_DA_MORTE]. */
    val mortos = mutableListOf<Bicho>()
    /** Quem nasce nos encontros: os bichos do tema (o `:jogoteste` troca por um só, para ver cada tipo). */
    var bichosDoTema = tema.bichos
    val projeteis = mutableListOf<Projetil>()
    val itens = mutableListOf<Item>()
    /** Os objetos do mapa que ainda existem, para o desenho; [quebraveis] são os que levam tiro e [tocaveis] os que agem quando o jogador chega. */
    val objetos = mutableListOf<ObjetoVivo>()
    private val quebraveis = mutableListOf<ObjetoVivo>()
    private val tocaveis = mutableListOf<ObjetoVivo>()
    /** Células com um móvel que barra o corpo e o tiro lento (a vista e o tiro instantâneo passam); some quando ele quebra. */
    private val ocupada = BooleanArray(mapa.largura * mapa.altura)
    private class Agendado(var espera: Double, val acao: () -> Unit)
    private val agenda = mutableListOf<Agendado>()
    /** Os veículos parados; o que o jogador dirige não está aqui, está em [dirigindo]. */
    val veiculos = mutableListOf<VeiculoNoMapa>()
    /** 0 = fechada, 1 = aberta (porta aberta, parede quebrada); índice y * largura + x. */
    val abertura = FloatArray(mapa.largura * mapa.altura)
    /** A textura do piso de cada célula (mesmo índice), que as regras de tema podem trocar na hora: a crosta que racha vira lava. O [Render] desenha desta lista. */
    val pisos = Array(mapa.largura * mapa.altura) { Pisos.todas.getValue(mapa.celula(it % mapa.largura, it / mapa.largura).piso) }
    /** A janela que já perdeu o vidro (mesmo índice): a moldura fica, o corpo segue barrado, o projétil e a vista passam sem tinta. */
    val vidroQuebrado = BooleanArray(mapa.largura * mapa.altura)
    var altar: Altar? = null // sem `private set`: o :jogoteste monta a cena do print
    var mortes = mortesIniciais
        private set
    var mortesDoJogador = 0
        private set
    /** Mortes de bichos por id da arma ("ambiente" para o que não foi tiro, como o barril sozinho). */
    val abatidos = mutableMapOf<String, Int>()
    var escolha: List<Melhoria>? = null
    var voltandoEm = 0.0
        private set
    /** Segundos jogados (em tempo real: a câmera lenta não conta), para quem decide por tempo, como o [Piloto]. */
    var tempo = 0.0
        private set
    /** Segundos desde o último tiro: o desenho da arma recua com isto. */
    var desdeOTiro = 99.0
        private set
    var dirigindo: VeiculoNoMapa? = null
        private set
    /**
     * O que as [RegraDoTema] ligam e o núcleo já lê. Voltam ao padrão antes de cada passo das regras: a regra liga de novo a cada passo.
     * [escondido]: os bichos não perseguem nem avisam (moita). [visibilidade]: 1 = normal, menos que 1 aproxima a névoa e escurece (nevasca, tempestade).
     * [multChao]: multiplica a velocidade do jogador (areia que prende, moita lenta); 0 prende. [cobertura] (0..1): a moldura de folhas
     * nas bordas da tela de quem está na moita (1 = escondido). [afundo]: quanto o olho desce, em células (areia movediça).
     */
    var escondido = false
    var cobertura = 0.0
    var visibilidade = 1.0
    /** [tempestade] (0..1): o céu se cobre da cor da névoa e riscos claros cruzam a tela (o Deserto e a nevasca da Geleira ligam; a [visibilidade] sozinha é a névoa de quem a usa, como a moita e a rua escura). */
    var tempestade = 0.0
    var multChao = 1.0
    var afundo = 0.0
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
    /** Só desenho: chamas, faíscas, relâmpagos. */
    val efeitos = Bando()
    /** Fogo e atordoamento dos alvos. */
    val estados = Estados(this)
    /** Distância andada desde o começo, em células: o balanço da arma na mão sai daqui. [balanco] vai de 0 (parado) a 1 (andando). */
    var caminhado = 0.0
        private set
    var balanco = 0.0
        private set
    /** Segundos desde que a arma da mão mudou, e a que saiu: a troca (0,3 s) desce uma e sobe a outra. */
    var desdeATroca = 99.0
        private set
    var armaSaindo: Arma = jogador.arma
        private set

    /** A sequência de mortes rápidas (o ×2 e o ×3 da tela). */
    val combo = Combo()
    /** O lugar com nome em que o jogador está, se está em algum. */
    val lugar: Lugar? get() = mapa.lugares.firstOrNull { it.contem(jogador.x, jogador.y) }
    /** Para onde a bússola aponta agora. */
    private val bussola = Bussola(this)
    val destino: Destino? get() = bussola.destino()
    /** O próximo lugar do circuito, mesmo com altar no mapa (o [destino] é o altar). */
    val lugarSeguinte: Destino? get() = bussola.lugar()

    private var anterior: Arma? = null
    private val sorteio = Random(semente)
    /** O sorteio do jogo: as armas o usam para o erro de pontaria. */
    internal val acaso get() = sorteio
    /** As vagas do mapa: um veículo destruído volta a aparecer numa delas. */
    private val frota = Frota(mapa, sorteio)
    private val detector = DetectorDeMovimento()
    private val limiares = Progressao.limiares(meta)
    private val limiarDoChefe = minOf(ceil(meta * 0.9).toInt(), maxOf(meta - 12, limiares.last() + 1)) // com meta pequena, 12 mortes de luta antes do fim (nunca antes do último altar), não 7 em segundos
    private var eventos = mutableListOf<Evento>()
    private var autor = AMBIENTE
    private var recarga = 0.0
    private var golpeDoVeiculo = 0.0
    private var proximoAltar = limiares.count { it <= mortesIniciais }
    private var chefeNasceu = false
    private val vistos = mutableSetOf<TipoDeBicho>()
    private var ultimoAltar = mapa.nascer
    /** O campo de distâncias até a célula do jogador, refeito (no mesmo array) só quando ele troca de célula. */
    private val campo = IntArray(mapa.largura * mapa.altura)
    private var campoCelula = -1

    /** Põe um objeto vivo em (x, y), já como alvo e como toque se o tipo for. */
    fun acrescentar(tipo: Objeto, x: Double, y: Double) {
        val o = ObjetoVivo(tipo, x, y)
        objetos += o
        if (tipo.vida > 0) quebraveis += o
        if (tipo.toca) tocaveis += o
    }

    init {
        for (cy in 0 until mapa.altura) for (cx in 0 until mapa.largura) {
            val nome = mapa.celula(cx, cy).objeto ?: continue
            val x = cx + 0.5
            val y = cy + 0.5
            val tipo = objetoDe(nome)
            if (tipo == null) { veiculos += frota.vaga(VEICULOS.first { it.id == nome }, cx, cy); continue }
            acrescentar(tipo, x, y)
            ocupada[cy * mapa.largura + cx] = tipo.barra
        }
        achar(mapa.trilha.size)
        // O Chefe chama Rastejos, mesmo num tema que não os tem.
        (tema.bichos + tema.chefe + RASTEJO).distinct().forEach { tema.quadrosDe(it).preparar() }
        repeat(proximoAltar) { i -> Progressao.arma(jogador, i, sorteio)?.let(::receber) } // a partida retomada leva as armas dos altares que a corrente já passou
    }

    fun passo(dt: Double, entrada: Entrada): Estado {
        eventos = mutableListOf()
        tempo += dt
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
            tempestade = 0.0
            multChao = 1.0
            cobertura = 0.0
            afundo = 0.0
            regras.forEach { it.passo(this, t) }
            estados.passo(t)
            efeitos.passo(t)
            andar(t, entrada)
            atirar(t, entrada)
            projeteis.toList().forEach { projetil(it, t) }
            bichos.toList().forEach { if (!estados.atordoado(it)) it.tipo.passo(it, this, t) }
            mortos.removeAll { it.tempo += t; it.tempo > TipoDeBicho.DURACAO_DA_MORTE }
            itens.toList().forEach { item(it, t) }
            if (itens.size > MAX_ITENS) itens.subList(0, itens.size - MAX_ITENS).clear() // o mais antigo some: uma partida longa não enche o chão
            portas(t)
            cenario(t)
            frota.reaparecer(t, jogador.x, jogador.y, veiculos)
            encontros(t)
            altares()
            combo.passo(t)
            if (jogador.vida <= 0) morrer()
        }
        desdeATroca += dt
        bichoNaMira = voltandoEm <= 0 && alvoNaMira(jogador.arma, soBichos = true)?.let { it is Bicho && it.idade >= Render.SURGIR } == true
        val andando = detector.passo(dt, jogador.x, jogador.y, if (dirigindo != null) ESCALA_DE_VEICULO else 1.0)
        return Estado(
            ceil(jogador.vida).toInt(), jogador.vidaMax, mortes, voltandoEm > 0, voltandoEm, andando, dirigindo != null, podeDirigir, escolha, eventos,
        )
    }

    /** Fotografa já os 8 ângulos dos veículos do mapa (custa de 0,4 s a 2 s): a tela chama na thread do laço, antes do primeiro quadro, e não no meio de um. */
    fun prepararSprites() = veiculos.map { it.tipo }.distinct().forEach { it.sprites }

    /** O botão DRIVE vale: dentro de um veículo (para sair) ou perto de um parado (para entrar). */
    val podeDirigir get() = dirigindo != null || veiculos.any { perto(it.x, it.y, ALCANCE_DO_VEICULO) }
    /** Há bicho na linha do tiro (o barril não conta), medido no fim do último passo: a mira do HUD e o [atrito] leem isto. */
    var bichoNaMira = false
        private set

    /** O quanto a câmera resiste ao arrastar quando há bicho na mira: 1 solto, menos que 1 mais preso ao bicho. */
    val atrito get() = if (bichoNaMira) ATRITO_NO_ALVO else 1.0

    fun evento(tipo: TipoDeEvento, quem: String = "", x: Double = Double.NaN, y: Double = Double.NaN) { eventos += Evento(tipo, quem).also { it.x = x; it.y = y } }

    /** A tela treme com [forca] (0..1), se for mais que o tremor em curso. */
    fun tremer(forca: Double) { if (forca > tremor) tremor = minOf(1.0, forca) }

    /** O tempo anda a [escala] do normal por [segundos] reais. */
    fun cameraLenta(segundos: Double, escala: Double) { lentoRestante = segundos; escalaDeTempo = escala }

    /** Roda [f] com [id] como autor das mortes que ela causar (o fogo credita a arma que o acendeu). */
    internal fun comoAutor(id: String, f: () -> Unit) {
        val antes = autor
        autor = id
        f()
        autor = antes
    }

    // ---- troca de arma

    /** Põe [a] na mão, com o tempo da troca (0,3 s) antes do próximo tiro. */
    private fun naMao(a: Arma) {
        if (a === jogador.arma) return
        jogador.anterior = jogador.arma
        armaSaindo = jogador.arma
        jogador.arma = a
        desdeATroca = 0.0
        recarga = maxOf(recarga, TEMPO_DA_TROCA)
    }

    private fun comMunicao(a: Arma) = a.municao < 0 || (jogador.municao[a.id] ?: 0) > 0

    /** Troca para a arma anterior (as duas últimas se alternam); sem anterior, para a próxima da lista. Arma sem munição não entra na mão. */
    fun trocarArma() {
        val armas = jogador.armas
        val proxima = jogador.anterior?.takeIf { it in armas && comMunicao(it) }
            ?: (1 until armas.size).map { armas[(armas.indexOf(jogador.arma) + it) % armas.size] }.firstOrNull(::comMunicao)
        proxima?.let(::naMao)
    }

    /** Põe na mão a arma de [id], se o jogador a tem e ela tem munição. */
    fun escolherArma(id: String) {
        jogador.armas.firstOrNull { it.id == id && comMunicao(it) }?.let(::naMao)
    }

    /** O jogador ganha [arma] (munição cheia) e a põe na mão; se já a tinha, só enche a munição. */
    fun receber(arma: Arma) {
        if (arma !in jogador.armas) jogador.armas += arma
        if (arma.municao >= 0) jogador.municao[arma.id] = arma.municao
        naMao(arma)
    }

    private fun perto(x: Double, y: Double, raio: Double) = hypot(jogador.x - x, jogador.y - y) < raio

    /** Os alvos do tiro: os bichos e os móveis quebráveis (o resto do cenário não leva tiro). */
    internal fun alvos(): List<Alvo> = bichos + quebraveis

    /** Distâncias (BFS) até (cx, cy) pelo estado vivo: carro, bomba ou bloco quebrado deixam de barrar. Refaz o [campo] dado, se vier. */
    fun distancias(cx: Int, cy: Int, campo: IntArray = IntArray(mapa.largura * mapa.altura)): IntArray = mapa.distancias(cx, cy, campo, ocupada)

    /** Sobe a cada móvel que deixa de barrar, para quem guarda um campo de [distancias] saber que ele envelheceu. */
    var geracaoDoMapa = 0
        private set

    // ---- jogador

    /** A célula barra o corpo? Parede que não passa e porta fechada barram, de qualquer altura; móvel que barra também. */
    fun bloqueia(cx: Int, cy: Int): Boolean {
        val c = mapa.celula(cx, cy)
        return if (c.parede != null) !c.passa && abertura[cy * mapa.largura + cx] <= 0.6f else c.objeto != null && ocupada[cy * mapa.largura + cx]
    }

    /** Um corpo de [raio] (um quadrado, meio-aberto: encostar na célula vizinha, como o carro no centro da vaga, não é tocar) cabe em (x, y), sem tocar parede que barra? */
    internal fun cabe(x: Double, y: Double, raio: Double = RAIO_JOGADOR): Boolean {
        val x0 = floor(x - raio).toInt()
        val x1 = floor(x + raio - 1e-9).toInt()
        val y0 = floor(y - raio).toInt()
        val y1 = floor(y + raio - 1e-9).toInt()
        return !bloqueia(x0, y0) && !bloqueia(x1, y0) && !bloqueia(x0, y1) && !bloqueia(x1, y1)
    }

    private fun andar(dt: Double, e: Entrada) {
        val j = jogador
        if (e.dirigir) if (dirigindo == null) dirigir() else sair()
        dirigindo?.let { balanco = 0.0; return conduzir(it, dt, e) }
        j.angulo += e.virar.coerceIn(-1.0, 1.0) * GIRO * dt
        val tamanho = hypot(e.andarX, e.andarY).coerceAtLeast(1.0)
        val velocidade = VELOCIDADE * j.multVelocidade * multChao * dt
        val frente = e.andarY / tamanho * velocidade
        val lado = e.andarX / tamanho * velocidade
        val dx = cos(j.angulo) * frente - sin(j.angulo) * lado
        val dy = sin(j.angulo) * frente + cos(j.angulo) * lado
        // Um eixo de cada vez: bater de lado numa parede desliza em vez de parar.
        val ax = j.x
        val ay = j.y
        if (cabe(j.x + dx, j.y)) j.x += dx
        if (cabe(j.x, j.y + dy)) j.y += dy
        val andou = hypot(j.x - ax, j.y - ay)
        caminhado += andou
        balanco += ((if (andou > 0) 1.0 else 0.0) - balanco) * minOf(1.0, dt * 8)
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
        detector.ancorar(jogador.x, jogador.y)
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
        detector.ancorar(jogador.x, jogador.y)
    }

    /** (x, y) está livre para um veículo de [raio]: sem parede e sem outro veículo parado. */
    internal fun livre(x: Double, y: Double, raio: Double) = cabe(x, y, raio) && veiculos.none { hypot(it.x - x, it.y - y) < raio + it.tipo.raio }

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
        for (i in bichos.indices.reversed()) {
            val b = bichos.getOrNull(i) ?: continue // um golpe pode tirar outros da lista
            if (hypot(b.x - v.x, b.y - v.y) >= v.tipo.raio + b.raio) continue
            if (b.vida <= DANO_DO_ATROPELO) { evento(TipoDeEvento.ATROPELOU, "", b.x, b.y); tremer(0.4); b.levar(b.vida, this) }
            else if (golpeDoVeiculo <= 0) { evento(TipoDeEvento.ATROPELOU, "", b.x, b.y); tremer(0.4); b.levar(DANO_DO_ATROPELO, this); golpeDoVeiculo = 0.5; avariar(DANO_DO_ATROPELO.toDouble()) }
            if (dirigindo == null) break // explodiu: o resto morre pela explosão, como ambiente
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
        frota.destruido(v.tipo)
        autor = AMBIENTE
        explodir(v.x, v.y, 3.0, 30)
    }

    private fun atirar(dt: Double, e: Entrada) {
        val j = jogador
        val a = if (dirigindo != null) PISTOLA else j.arma // pela janela do veículo, só a Pistola
        desdeOTiro += dt
        recarga -= dt
        if (recarga > 0) return
        if (!e.atirar && !(dificuldade.autoFire && detector.fazendo && alvoAlcancavel(a))) return
        if (a.municao >= 0) {
            val resta = j.municao[a.id] ?: 0
            if (resta <= 0) { naMao(j.armas.first()); return }
            j.municao[a.id] = resta - 1
        }
        recarga = a.intervaloCom(j)
        desdeOTiro = 0.0
        evento(TipoDeEvento.TIRO, a.id)
        val dano = j.danoDoTiro(a.danoCom(j))
        if (dano >= TIRO_FORTE) tremer(minOf(0.5, 0.25 + (dano - TIRO_FORTE) * 0.03))
        if (a.velocidadeProjetil == 0.0) quebrarVidros(a)
        // Magnetismo: o projétil sai para o alvo dentro do cone da arma, não para onde a mira passou raspando (o tiro instantâneo já usa o cone em alvosNaMira).
        val mira = j.angulo
        if (a.velocidadeProjetil > 0) alvoNaMira(a)?.let { j.angulo = atan2(it.y - j.y, it.x - j.x) }
        comoAutor(a.id) { a.disparar(this, dano) }
        j.angulo = mira
        if (a.municao >= 0 && j.municao[a.id] == 0) naMao(j.armas.first()) // acabou: volta à Pistola
    }

    /** O alvo mais perto na mira é um bicho dentro do alcance da arma? O auto-fire só atira nesse caso (nunca num barril ou móvel) e só no bicho que já surgiu do fundo ([Render.SURGIR]): o recém-nascido ainda é quase invisível. */
    private fun alvoAlcancavel(a: Arma): Boolean {
        val alcance = a.alcanceCom(jogador)
        return alvoNaMira(a)?.let { it is Bicho && it.idade >= Render.SURGIR && hypot(it.x - jogador.x, it.y - jogador.y) <= alcance } == true
    }

    /**
     * O alvo mais perto na linha da mira, mais perto que a parede e à vista (sem quina no meio); o magnetismo da arma alarga a linha em cone. Com [soBichos], o
     * barril não conta (o tiro o acerta, mas a mira, o atrito e o auto-fire só reagem a bicho). Sem alocar: roda a cada quadro.
     */
    internal fun alvoNaMira(a: Arma, soBichos: Boolean = false): Alvo? {
        val j = jogador
        val dx = cos(j.angulo)
        val dy = sin(j.angulo)
        val parede = distanciaParede(j.x, j.y, j.angulo)
        val cone = tan(a.magnetismo)
        var melhor: Alvo? = null
        var menor = Double.MAX_VALUE
        for (i in 0 until bichos.size + if (soBichos) 0 else quebraveis.size) {
            val it: Alvo = if (i < bichos.size) bichos[i] else quebraveis[i - bichos.size]
            val frente = (it.x - j.x) * dx + (it.y - j.y) * dy
            if (frente in 0.0..parede && frente < menor && abs((it.x - j.x) * dy - (it.y - j.y) * dx) < it.raio + frente * cone && linhaLivre(j.x, j.y, it.x, it.y)) { melhor = it; menor = frente }
        }
        return melhor
    }

    /** Os alvos na linha da mira em [ang], do mais perto ao mais longe, até a parede (que [paredes] células finas deixam passar) e à vista; o [magnetismo] (o da arma, se não for dado) alarga a linha em cone. */
    internal fun alvosNaMira(a: Arma, ang: Double, magnetismo: Double = a.magnetismo, paredes: Int = 0): List<Alvo> {
        val j = jogador
        val dx = cos(ang)
        val dy = sin(ang)
        val parede = distanciaParede(j.x, j.y, ang, paredes)
        val cone = tan(magnetismo)
        return alvos().filter {
            val frente = (it.x - j.x) * dx + (it.y - j.y) * dy
            frente in 0.0..parede && abs((it.x - j.x) * dy - (it.y - j.y) * dx) < it.raio + frente * cone &&
                distanciaParede(j.x, j.y, atan2(it.y - j.y, it.x - j.x), paredes) >= hypot(it.x - j.x, it.y - j.y)
        }.sortedBy { (it.x - j.x) * dx + (it.y - j.y) * dy }
    }

    /** A célula barra a vista e o tiro? Só a parede que o render não deixa ver por cima (altura 1,5); muretas de 0,5 e 1 não. */
    fun barraVista(cx: Int, cy: Int) = bloqueia(cx, cy) && mapa.celula(cx, cy).let { it.parede != null && it.altura >= ALTURA_QUE_FECHA_A_VISTA && !it.janela }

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

    /** Distância até a primeira célula que barra a vista e o tiro ([barraVista]), a partir de (x, y) no ângulo [ang]. [furar] células dessas o tiro atravessa: com 1, uma parede fina passa e uma grossa (duas células seguidas) barra; a borda do mapa sempre barra. */
    fun distanciaParede(x: Double, y: Double, ang: Double, furar: Int = 0): Double {
        var achou = ALCANCE_DO_TIRO
        var restam = furar
        percorrer(x, y, ang, ALCANCE_DO_TIRO) { cx, cy, d ->
            (cx !in 0 until mapa.largura || cy !in 0 until mapa.altura || (barraVista(cx, cy) && restam-- <= 0)).also { if (it) achou = d }
        }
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
        if (dirigindo == null && tempo < gracaAte) return // a graça: nenhum dano, nem a lava
        val golpe = dano >= 1
        val bruto = dano * dificuldade.dano * if (dirigindo == null) 1 + jogador.extra(VULNERAVEL) else 1.0
        val levado = if (golpe) limitar(bruto) else bruto
        if (dirigindo != null) return avariar(levado) // os bichos atacam o veículo, não o jogador dentro
        val baixa = VIDA_BAIXA * jogador.vidaMax
        val bem = jogador.vida > baixa
        jogador.vida -= levado
        if (bem) bemEm = tempo
        val seguro = golpe && tempo - bemEm < AVISO && jogador.vida < 1.0 // quem estava bem há pouco sobra vivo: o aviso antes de cair
        if (seguro) jogador.vida = 1.0
        if (seguro || bem && jogador.vida < baixa) gracaAte = tempo + GRACA // o golpe ou a lava que o põe na vida baixa, ou o golpe que o segura no piso, ganha a graça: um respiro sem dano
        dor = maxOf(dor, if (golpe) minOf(1.0, 0.45 + dano / 40) else DOR_DA_LAVA)
        if (golpe) evento(TipoDeEvento.DANO)
    }

    private var golpeDesde = -JANELA_DO_GOLPE
    /** O último instante em que um golpe ou a lava pegou o jogador acima de [VIDA_BAIXA]: até [AVISO] s depois ninguém cai a zero. */
    private var bemEm = -AVISO
    private var gracaAte = 0.0
    private var golpeSoma = 0.0

    /** Os golpes (e explosões) da mesma [JANELA_DO_GOLPE] dividem o teto de [GOLPE_MAXIMO] da vida máxima: dois no mesmo instante não somam além dele. */
    private fun limitar(golpe: Double): Double {
        if (tempo - golpeDesde > JANELA_DO_GOLPE) { golpeDesde = tempo; golpeSoma = 0.0 }
        return golpe.coerceAtMost(GOLPE_MAXIMO * jogador.vidaMax - golpeSoma).also { golpeSoma += it }
    }

    private fun morrer() {
        jogador.vida = 0.0
        voltandoEm = TEMPO_VOLTA
        combo.zerar()
        mortesDoJogador++
        evento(TipoDeEvento.MORREU)
    }

    /** Volta no último altar, de vida cheia, com armas e melhorias; os bichos somem: ponto seguro de verdade. */
    private fun renascer() {
        if (bichos.any { it.tipo === tema.chefe }) chefeNasceu = false // o chefe apagado volta pelo centro do grupo
        jogador.x = ultimoAltar.x
        jogador.y = ultimoAltar.y
        ondeNasceuOBando = Ponto(jogador.x, jogador.y) // voltar ao altar não conta como andar
        jogador.vida = jogador.vidaMax.toDouble()
        esgotadas.forEach { cargas[it] = CARGA_DA_REGIAO } // os bichos somem sem cair: a região deles não ficou limpa
        esgotadas.clear()
        bichos.clear()
        rarefeito = 0.0
        desdeOBando = 0.0
        calma = CALMA_AO_VOLTAR
        desdeAVolta = 0.0
        mortos.clear()
        estados.limpar()
        projeteis.clear()
        efeitos.limpar()
        dirigindo?.let { frota.destruido(it.tipo) }
        dirigindo = null
        detector.reiniciar()
        achar(mapa.trilha.size)
        evento(TipoDeEvento.VOLTOU)
    }

    // ---- bichos, tiros e itens

    /** O campo de distâncias (BFS) até a célula do jogador: cada célula tem os passos até ele, -1 onde não chega. */
    fun campoDoJogador(): IntArray {
        val celula = jogador.x.toInt() + jogador.y.toInt() * mapa.largura
        if (celula != campoCelula) { distancias(jogador.x.toInt(), jogador.y.toInt(), campo); campoCelula = celula }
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

    /** O bicho cai. Com [contar] falso (a Bolha que estoura sozinha) não vai para a meta, os abatidos nem solta loot; o estouro do ambiente (Bolha, barril solto) também só conta com o jogador andando (D6). */
    internal fun matar(b: Bicho, contar: Boolean = true) {
        bichos -= b
        b.fase = Fase.MORRENDO
        b.tempo = 0.0
        mortos += b
        estados.esquecer(b)
        evento(TipoDeEvento.BICHO_MORREU, b.tipo.id, b.x, b.y)
        particulas.gosma(b.x, b.y, 0.45, Particulas.corDoBicho(b.quadros), 18)
        if (b.tipo === tema.chefe) cameraLenta(0.5, 0.3)
        if (contar && (autor != AMBIENTE || detector.fazendo)) {
            mortes++
            combo.matou()
            abatidos.merge(autor, 1, Int::plus)
            // O elite solta munição em dobro e, fora do HARD (onde a vida é rara), sempre solta vida.
            if ((b.elite && dificuldade != Dificuldade.HARD) || sorteio.nextDouble() < dificuldade.chanceDeVida) itens += Item(b.x, b.y, TipoDeItem.VIDA)
            armaDaMunicao()?.let { repeat(if (b.elite) 2 else 1) { n -> itens += Item(b.x, b.y, TipoDeItem.MUNICAO, it.id) } }
            jogador.curaPorMorte.takeIf { it > 0 }?.let { jogador.vida = minOf(jogador.vidaMax.toDouble(), jogador.vida + it) }
        }
        b.tipo.aoMorrer(b, this)
    }

    /** A arma que recebe a munição de uma morte: a da mão, ou (com a Pistola na mão) a que está com menos munição. */
    private fun armaDaMunicao(): Arma? = jogador.arma.takeIf { it.municao >= 0 }
        ?: jogador.armas.filter { it.municao >= 0 }.minByOrNull { (jogador.municao[it.id] ?: 0).toDouble() / it.municao }

    internal fun quebrar(o: ObjetoVivo) {
        objetos -= o
        estados.esquecer(o)
        quebraveis -= o
        ocupada[o.y.toInt() * mapa.largura + o.x.toInt()] = false
        campoCelula = -1
        geracaoDoMapa++
        o.tipo.aoQuebrar(this, o)
    }

    /** Roda [acao] daqui a [espera] segundos, com o mesmo autor de agora (a cadeia de barris conta para a arma que a começou). */
    fun agendar(espera: Double, acao: () -> Unit) {
        val dono = autor
        agenda += Agendado(espera) { autor = dono; acao(); autor = AMBIENTE }
    }

    /** Uma bola de fogo já, e o dano de [explodir] logo depois: a cadeia de barris corre de um em um. */
    fun explosao(x: Double, y: Double, raio: Double, dano: Int) {
        efeitos.soltar(if (raio > 3) SpritesDeMoveis.CHAMA_GRANDE else SpritesDeMoveis.CHAMA, x, y, 0.0, 0.0, 0.0, 0.0, 0.9)
        agendar(ATRASO_DA_EXPLOSAO) { explodir(x, y, raio, dano) }
    }

    /** Pode cair um item em (x, y): vida com a chance da dificuldade (rara no HARD) ou, metade das vezes, munição da arma que gasta. */
    fun soltar(x: Double, y: Double) {
        val tipo = when {
            sorteio.nextDouble() < dificuldade.chanceDeVida -> TipoDeItem.VIDA
            jogador.arma.municao >= 0 && sorteio.nextBoolean() -> TipoDeItem.MUNICAO
            else -> return
        }
        itens += Item(x, y, tipo)
    }

    private fun cenario(dt: Double) {
        for (a in agenda.toList()) { a.espera -= dt; if (a.espera <= 0) { agenda -= a; a.acao() } }
        // com a escolha de um altar aberta, o toque espera: oferecer() trocaria as cartas
        if (escolha == null) tocaveis.firstOrNull { perto(it.x, it.y, ALCANCE_DO_TOQUE) }?.let { tocaveis -= it; objetos -= it; it.tipo.aoTocar(this, it) }
    }

    /** Dano [dano] a todo alvo a [raio] de (x, y), e ao jogador se [doJogador] (a granada dele não o fere: o Morteiro vale no meio do bando). */
    fun explodir(x: Double, y: Double, raio: Double, dano: Int, doJogador: Boolean = true) {
        evento(TipoDeEvento.EXPLOSAO, "", x, y)
        particulas.fogo(x, y, raio)
        Efeitos.explosao(this, x, y, raio)
        tremer(1.2 - hypot(jogador.x - x, jogador.y - y) / 8)
        alvos().filter { hypot(it.x - x, it.y - y) < raio + it.raio }.forEach { it.levar(dano, this, area = true) }
        if (doJogador && perto(x, y, raio)) ferir(dano.toDouble())
    }

    private fun projetil(p: Projetil, dt: Double) {
        p.x += p.vx * dt
        p.y += p.vy * dt
        p.percorrido += hypot(p.vx, p.vy) * dt
        val arco = p.voo > 0
        val cx = floor(p.x).toInt()
        val cy = floor(p.y).toInt()
        val parede = if (arco) barraVista(cx, cy) else bloqueia(cx, cy) && !(mapa.celula(cx, cy).janela && vidroQuebrado[cy * mapa.largura + cx]) // o vidro quebrado deixa o projétil passar
        if (p.doBicho) {
            val jogador = perto(p.x, p.y, RAIO_JOGADOR)
            if (!jogador && !parede) return
            projeteis -= p
            if (jogador) ferir(p.dano.toDouble())
            return
        }
        // o móvel que barra enche a célula: o tiro lento que entra nela o acerta, mesmo fora do raio do sprite
        val alvo = if (arco) null else alvos().firstOrNull { hypot(it.x - p.x, it.y - p.y) < it.raio || (it is ObjetoVivo && it.tipo.barra && it.x.toInt() == cx && it.y.toInt() == cy) }
        if (alvo == null && !parede && !(arco && p.percorrido >= p.voo)) return
        projeteis -= p
        if (alvo == null) bater(cx, cy)
        comoAutor(p.autor) {
            if (alvo != null) acertar(alvo)
            if (p.area > 0) {
                if (p.queima > 0) alvos().filter { hypot(it.x - p.x, it.y - p.y) < p.area + it.raio }.forEach { estados.queimar(it, p.queima, p.autor) }
                explodir(p.x, p.y, p.area, p.dano, doJogador = false)
                repeat(p.estilhacos) { projeteis += estilhaco(p, it) }
            } else alvo?.levar(p.dano, this)
        }
    }

    /** O [i]-ésimo estilhaço da explosão de [p]: um arco curto, de explosão pequena e meio dano. */
    private fun estilhaco(p: Projetil, i: Int): Projetil {
        val a = (i + 0.5) * 2 * PI / p.estilhacos
        return Projetil(p.x, p.y, cos(a) * VOO_DO_ESTILHACO, sin(a) * VOO_DO_ESTILHACO, maxOf(1, p.dano / 2), 1.0, p.autor, voo = 2.5, figura = SpritesDeArmas.efeitos.getValue("traco").first())
    }

    /** Tiro que bateu na célula (cx, cy): solta lascas da cor dela e, se é `quebravel`, abre; a janela só perde o vidro (`quebrarVidro`). */
    private fun bater(cx: Int, cy: Int) {
        val c = mapa.celula(cx, cy)
        if (!bloqueia(cx, cy)) return
        if (c.janela) { quebrarVidro(cx, cy); return }
        faiscaNaFace(cx, cy, 0.5, Particulas.corDaParede(c.parede ?: return), 10)
        if (c.quebravel) { abertura[cy * mapa.largura + cx] = 1f; acertar(null); evento(TipoDeEvento.QUEBROU, "", cx + 0.5, cy + 0.5) }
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
        evento(TipoDeEvento.VIDRO, "", cx + 0.5, cy + 0.5)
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
    internal fun acertar(alvo: Alvo? = null) {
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
                TipoDeItem.MUNICAO -> (j.armas.firstOrNull { it.id == i.arma } ?: j.arma).takeIf { it.municao >= 0 }?.let {
                    j.municao[it.id] = minOf(it.municao, (j.municao[it.id] ?: 0) + it.municao / 4 + 1)
                }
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
            if (antes == 0f && abertura[i] > 0f) evento(TipoDeEvento.PORTA, "", cx, cy)
        }
    }

    // ---- encontros, altares e chefe

    /** Os caminhos do jogador até onde está o bicho (o mesmo campo de custos do [Piloto]). */
    private val caminhos by lazy { Rota(this) }

    /** O custo de caminho (a `Rota` pesa lava, areia, moita e a vizinha de perigo: só no chão comum é em células) do jogador a (x, y), -1 se não chega ou se passa de [LIMITE_DO_CAMINHO] (o campo só vai até lá). */
    internal fun caminhoAte(x: Double, y: Double): Double {
        caminhos.ate(jogador.x.toInt(), jogador.y.toInt(), LIMITE_DO_CAMINHO)
        return caminhos.custoEm(x.toInt(), y.toInt()).let { if (it !in 0..LIMITE_DO_CAMINHO) -1.0 else it / 10.0 }
    }

    /** (x, y) fica dentro da grade, a uma célula da borda (onde o corpo e a vista ainda cabem). */
    internal fun noMapa(x: Double, y: Double) = x in 1.0..mapa.largura - 1.0 && y in 1.0..mapa.altura - 1.0

    /** (x, y) fica no semicírculo de trás do jogador, a menos de [LONGE_DE_TRAS] células: onde um bicho nascer assusta e não deixa ver o bando chegar. */
    internal fun atrasEPerto(x: Double, y: Double) = hypot(x - jogador.x, y - jogador.y) < LONGE_DE_TRAS && adiante(x, y) < 0

    /** (x, y) fica a menos de [PISO_DE_NASCER] células do jogador, em qualquer direção: nenhum bicho nasce aí. */
    internal fun pertoDemais(x: Double, y: Double) = hypot(x - jogador.x, y - jogador.y) < PISO_DE_NASCER

    /** Acha na trilha o ponto mais perto do jogador, a até [janela] pontos do atual (a trilha é um anel). */
    private fun achar(janela: Int) {
        val t = mapa.trilha
        progresso = (-janela..janela).map { (progresso + it).mod(t.size) }.minBy { hypot(t[it].x - jogador.x, t[it].y - jogador.y) }
    }

    /** O ângulo, em radianos de 0 a PI, entre o olhar do jogador e (x, y). */
    private fun desvio(x: Double, y: Double) = abs((atan2(y - jogador.y, x - jogador.x) - jogador.angulo + PI).mod(2 * PI) - PI)

    internal fun visivel(x: Double, y: Double, campo: Double = CAMPO_DE_VISAO) = desvio(x, y) < campo && linhaLivre(jogador.x, jogador.y, x, y)

    /** Há quantos segundos há poucos bichos na luta (o bando caiu), e há quantos o último bando nasceu. */
    private var rarefeito = 0.0
    private var desdeOBando = 0.0
    /** Onde o jogador estava quando o último bando nasceu (nulo antes do primeiro): o seguinte só nasce depois de ele andar [ANDADA] células em linha reta daí; parado, o mapa fica quieto. */
    private var ondeNasceuOBando: Ponto? = null
    /** As regiões, grade de [REGIAO] x [REGIAO] células lida da esquerda para a direita: [cargas] é a carga de bichos de cada uma, que nasce de uma vez, no bando que chega perto dela (0: esgotada ou sem chão). */
    internal val colunas = ceil(mapa.largura / REGIAO.toDouble()).toInt()
    internal val cargas = IntArray(colunas * ceil(mapa.altura / REGIAO.toDouble()).toInt()) { r ->
        if ((0 until REGIAO * REGIAO).any { mapa.celula(r % colunas * REGIAO + it % REGIAO, r / colunas * REGIAO + it / REGIAO).parede == null }) CARGA_DA_REGIAO else 0
    }
    /** As regiões sem carga com bicho dela ainda vivo, e as limpas (a mais antiga primeiro: é a que volta a encher). */
    private val esgotadas = mutableSetOf<Int>()
    private val limpas = mutableSetOf<Int>()
    /** Quantas vezes uma região ficou limpa (para a medição do quanto o jogador explorou). */
    internal var regioesLimpas = 0
    private var olharAntes = jogador.angulo
    /** Segundos que faltam de calma depois de renascer: nenhum bando nasce antes (junto com a espera do altar, a maior das duas vale, não a soma). */
    private var calma = 0.0
    private var primeiroEncontro = true
    /** Segundos desde que voltou da morte: o bando cresce de [PRIMEIRO_BANDO] ao cheio em [RAMPA] s (um bando cheio do HARD logo depois da calma derrubava de novo: laço de morte). Sem morte, já é o cheio. */
    private var desdeAVolta = RAMPA

    internal fun regiaoDe(x: Double, y: Double) = y.toInt() / REGIAO * colunas + x.toInt() / REGIAO

    /** A região [r] ainda não foi limpa: tem carga por nascer ou bicho dela vivo (a limpa não renasce, salvo a regra de a etapa fechar). */
    internal fun cheia(r: Int) = cargas[r] > 0 || r in esgotadas

    private fun encontros(dt: Double) {
        achar(JANELA_DA_TRILHA)
        desdeAVolta += dt
        if (!chefeNasceu && mortes >= limiarDoChefe) nascerChefe()
        // A cada quadro com mais de MAX_VIVOS - minEncontro vivos (o bando seguinte não caberia), quem ficou para trás, longe e fora da tela, abre a vaga (o mais longe primeiro): no HARD, o grupo de trás some aos 5 s se ainda está a mais de 12 células.
        bichos.forEach { it.foraDaTela = if (desvio(it.x, it.y) < CAMPO_DE_VISAO) 0.0 else it.foraDaTela + dt }
        val vaga = bichos.size + dificuldade.minEncontro - MAX_VIVOS
        if (vaga > 0) bichos.filter { it.tipo !== tema.chefe && it.idade > RECEM_NASCIDO && it.foraDaTela > SUMICO_FORA_DA_TELA && desvio(it.x, it.y) > PI / 2 && hypot(it.x - jogador.x, it.y - jogador.y) > PERTO_DO_BANDO }
            .sortedByDescending { hypot(it.x - jogador.x, it.y - jogador.y) }.take(vaga).forEach { bichos -= it; estados.esquecer(it); if (it.regiao >= 0) { esgotadas -= it.regiao; cargas[it.regiao] = CARGA_DA_REGIAO } } // sumiu sem cair: a região dele não ficou limpa
        // só conta quem está na luta: à frente, ou colado, ou recém-nascido (o bando que acabou de nascer, longe, ainda vem); o bando que o jogador passou e segue de longe, atrás, não segura o seguinte
        rarefeito = if (bichos.count { it.idade < RECEM_NASCIDO || hypot(it.x - jogador.x, it.y - jogador.y).let { d -> d < PERTO_DO_BANDO && (adiante(it.x, it.y) >= 0 || d < COLADO) } } <= POUCOS_BICHOS) rarefeito + dt else 0.0
        if (primeiroEncontro || detector.fazendo) desdeOBando += dt // o bando forçado só conta o tempo andado: quem fica parado não o ganha (o aquecimento do começo vem sempre)
        esgotadas.filter { r -> bichos.none { it.regiao == r } }.forEach { esgotadas -= it; limpas += it; regioesLimpas++ }
        // A etapa sempre fecha para quem anda: se a carga que falta nascer mais os vivos não alcança o que falta da meta, a região limpa há mais tempo volta a encher.
        if (cargas.sum() + bichos.size < meta - mortes) limpas.firstOrNull()?.let { limpas -= it; cargas[it] = CARGA_DA_REGIAO }
        calma = maxOf(0.0, calma - dt)
        // Luta contínua: o encontro seguinte nasce quando o bando atual caiu para poucos, depois de um respiro curto (longo só com o jogador perto do altar), ou à força se o bando não cai.
        val andou = ondeNasceuOBando?.let { hypot(it.x - jogador.x, it.y - jogador.y) >= ANDADA } ?: true
        val hora = andou && (if (primeiroEncontro) desdeOBando >= PRIMEIRO_ENCONTRO else rarefeito >= (if (altar?.let { hypot(it.x - jogador.x, it.y - jogador.y) < ALTAR_PERTO } == true) ESPERA_COM_ALTAR else RESPIRO) || desdeOBando >= ESPERA_MAXIMA)
        // O bando nasce no rumo do olhar: com a vista girando (mais de GIRO_RAPIDO rad/s) ele nasceria de lado e chegaria pelas costas; espera a vista firmar (o bando forçado não espera).
        val girando = abs((jogador.angulo - olharAntes + PI).mod(2 * PI) - PI) > dt * GIRO_RAPIDO
        olharAntes = jogador.angulo
        if (!hora || calma > 0 || girando && desdeOBando < ESPERA_MAXIMA || bichos.size >= MAX_VIVOS) return
        val comCarga = desdeOBando < ESPERA_MAXIMA // no bando forçado, sem região com carga à frente vale a limpa: quem anda sempre acha bicho
        val centros = listOf(centroDoGrupo(0, comCarga) ?: return) + (1 until dificuldade.grupos).mapNotNull { centroDoGrupo(it, comCarga) } // sem o grupo da frente o bando espera: nenhum ponto com caminho que não seja atrás e perto, e em região com carga (andando [ESPERA_MAXIMA] s sem achar, vale a região limpa): o bando espera o quadro seguinte
        // O primeiro encontro é um aquecimento (a partida não acaba numa cadeia de barris nem num atropelo); nenhum passa do teto de bichos vivos.
        val tipos = sortearTipos()
        val primeiro = if (dificuldade == Dificuldade.HARD) PRIMEIRO_BANDO_DO_HARD else PRIMEIRO_BANDO
        val cheio = sorteio.nextInt(dificuldade.minEncontro, dificuldade.maxEncontro + 1)
        val tamanho = if (primeiroEncontro) PRIMEIRO_BANDO else primeiro + ((cheio - primeiro) * minOf(1.0, desdeAVolta / RAMPA)).toInt()
        var bolhas = bichos.count { it.tipo === BOLHA }
        val novos = (0 until minOf(tamanho, MAX_VIVOS - bichos.size)).map { i ->
            val centro = centros[i % centros.size]
            val regiao = regiaoDe(centro.x, centro.y)
            val aVista = visivel(centro.x, centro.y) // o centro à vista (campo aberto) leva o grupo à vista, espalhado: escondido, todo ponto à vista é recusado
            // longe de barril: um bando colado nele cai todo numa explosão em cadeia; nenhum bicho do espalhado nasce atrás e perto, nem perto demais, nem à vista se o centro está escondido
            val ok = (1..10).map { Ponto(centro.x + sorteio.nextDouble(-1.5, 1.5), centro.y + sorteio.nextDouble(-1.5, 1.5)) }.filter { noMapa(it.x, it.y) && !bloqueia(it.x.toInt(), it.y.toInt()) && !atrasEPerto(it.x, it.y) && !pertoDemais(it.x, it.y) && (aVista || !visivel(it.x, it.y)) && caminhoAte(it.x, it.y) >= 0 }
            val longeDoBarril = { p: Ponto -> quebraveis.none { it.tipo is Explosivo && hypot(it.x - p.x, it.y - p.y) < LONGE_DO_BARRIL } }
            // a bolha mata de uma vez e fica fora dos tipos do encontro: poucas, raras e só de longe; sem vaga, sem sorte ou sem ponto longe, nasce o bicho do encontro
            val pontoDaBolha = ok.firstOrNull { hypot(it.x - jogador.x, it.y - jogador.y) >= DISTANCIA_DA_BOLHA && longeDoBarril(it) }
            val bolha = BOLHA in bichosDoTema && bolhas < MAX_BOLHAS && pontoDaBolha != null && sorteio.nextDouble() < CHANCE_DA_BOLHA
            val tipo = if (bolha) BOLHA else tipos.random(sorteio)
            if (bolha) bolhas++
            val ponto = (if (bolha) pontoDaBolha else ok.firstOrNull(longeDoBarril) ?: ok.firstOrNull()) ?: return // nenhum ponto passa nos filtros: o bando espera o quadro seguinte, não cai no centro
            Bicho(tipo, ponto.x, ponto.y, sorteio.nextDouble() < chanceDeElite(dificuldade), tema.quadrosDe(tipo)).also { it.regiao = regiao }
        }
        novos.map { it.regiao }.distinct().forEach { cargas[it] = 0; limpas -= it; esgotadas += it } // o bando leva a carga inteira da região onde nasceu
        ondeNasceuOBando = Ponto(jogador.x, jogador.y)
        rarefeito = 0.0
        desdeOBando = 0.0
        primeiroEncontro = false
        bichos += novos
        vistos += tipos
        evento(TipoDeEvento.NASCEU_ENCONTRO, "", centros[0].x, centros[0].y)
    }

    /** Até [TENTATIVAS] pontos sorteados a [LONGE_DO_BANDO] a [LONGE_DO_BANDO] + [LARGURA_DO_RAIO] células de raio, com caminho até 1,5 vez isso: à frente (até [ARCO_DA_FRENTE] rad do olhar), ou de trás a [LONGE_DE_TRAS] ou mais; nenhum atrás e perto nem sem caminho até o jogador. */
    private fun candidatos(deTras: Boolean, comCarga: Boolean): List<Ponto> {
        val j = jogador
        val minimo = if (deTras) LONGE_DE_TRAS else LONGE_DO_BANDO.toDouble()
        val maximo = minimo + LARGURA_DO_RAIO
        return (1..TENTATIVAS).mapNotNull {
            val desvio = (if (deTras) sorteio.nextDouble(PI / 2, PI) else sorteio.nextDouble(0.0, ARCO_DA_FRENTE)) * if (sorteio.nextBoolean()) 1 else -1
            val raio = sorteio.nextDouble(minimo, maximo)
            Ponto(j.x + raio * cos(j.angulo + desvio), j.y + raio * sin(j.angulo + desvio)).takeIf {
                noMapa(it.x, it.y) && cabe(it.x, it.y) && !atrasEPerto(it.x, it.y) && caminhoAte(it.x, it.y) in 0.0..maximo * 1.5 && campoDoJogador()[it.y.toInt() * mapa.largura + it.x.toInt()] >= 0 && (!comCarga || cargas[regiaoDe(it.x, it.y)] > 0)
            }
        }
    }

    /**
     * Onde nasce o grupo [k] do encontro, a partir de onde o jogador está: o grupo [ATRAS], do HARD, vem de trás, mas só a [LONGE_DE_TRAS] células ou mais; os outros vêm pela frente de quem anda, a [LONGE_DO_BANDO] células,
     * no arco da tela ([ARCO_DA_FRENTE]), com caminho até eles e o mais adiantado no rumo do olhar, à vista de preferência (sem nenhum à vista, só o escondido com caminho de até [CAMINHO_ESCONDIDO] vez a distância reta): a 14 a 16 células a névoa cobre pouco, então o bando nasce na tela e o Render o faz surgir do fundo (transparente a opaco em 1,5 s); parado ou andando, o raio é o mesmo.
     * Um bicho escondido atrás de parede, perto, é passado por quem anda (os bichos são mais lentos) e chega por trás sem ser visto: medido, o escondido triplicava o contato sem ver por minuto.
     * Sem ponto à frente nem fora da regra da carga (de cara para uma parede) só o HARD recebe o grupo de trás, longe. Nulo se não achou nenhum: nasce assim que há ponto; na lava ou na areia que prende, espera o jogador sair.
     */
    private fun centroDoGrupo(k: Int, comCarga: Boolean): Ponto? {
        val tras = { candidatos(true, comCarga).randomOrNull(sorteio) }
        if (k == ATRAS) return tras()
        val frente = candidatos(false, comCarga)
        return (frente.filter { visivel(it.x, it.y) }.ifEmpty { frente.filter { caminhoAte(it.x, it.y) <= CAMINHO_ESCONDIDO * hypot(it.x - jogador.x, it.y - jogador.y) } }).maxByOrNull { adiante(it.x, it.y) } ?: if (dificuldade == Dificuldade.HARD && (!comCarga || candidatos(false, false).isEmpty())) tras() else null
    }

    /** Quantas células (x, y) está adiante do jogador, no rumo do olhar (negativo, atrás). */
    private fun adiante(x: Double, y: Double) = (x - jogador.x) * cos(jogador.angulo) + (y - jogador.y) * sin(jogador.angulo)

    /** Os tipos de um encontro: no máximo dois, e um tipo que o jogador ainda não viu vem sozinho (a bolha não entra: nasce à parte, ver [MAX_BOLHAS]). */
    private fun sortearTipos(): List<TipoDeBicho> {
        val dois = (bichosDoTema - BOLHA).shuffled(sorteio).take(MAX_TIPOS_POR_ENCONTRO)
        val novo = dois.firstOrNull { it !in vistos }
        return if (novo != null) listOf(novo) else dois
    }

    private fun nascerChefe() {
        if (calma > 0) return
        val c = centroDoGrupo(0, comCarga = false) ?: return
        chefeNasceu = true
        bichos += Bicho(tema.chefe, c.x, c.y, quadros = tema.quadrosDe(tema.chefe))
        evento(TipoDeEvento.NASCEU_ENCONTRO, tema.chefe.id, c.x, c.y)
    }

    private fun altares() {
        val a = altar
        if (a == null) {
            if (proximoAltar < limiares.size && mortes >= limiares[proximoAltar]) {
                val p = lugarDoAltar(progresso)
                altar = Altar(p.x, p.y, proximoAltar++)
                evento(TipoDeEvento.ALTAR_A_VISTA, "", p.x, p.y)
            }
            return
        }
        if (!perto(a.x, a.y, ALCANCE_DO_ALTAR)) return
        altar = null
        ultimoAltar = Ponto(a.x, a.y)
        evento(TipoDeEvento.ALTAR_PEGO, "", a.x, a.y)
        // Ver Progressao: arma nova nos altares de índice par, escolha entre duas melhorias (uma com custo) nos outros.
        val nova = Progressao.arma(jogador, a.indice, sorteio)
        if (nova != null) receber(nova) else escolha = Progressao.cartas(jogador, sorteio).ifEmpty { null }
    }

    /** Onde nasce o altar com o jogador em [daTrilha]: o primeiro ponto da trilha, a partir de [DISTANCIA_DO_ALTAR] adiante, onde o corpo cabe (o renascer põe o jogador nele). */
    internal fun lugarDoAltar(daTrilha: Int): Ponto {
        val n = mapa.trilha.size
        return (0 until n).map { mapa.trilha[(daTrilha + DISTANCIA_DO_ALTAR + it).mod(n)] }.first { cabe(it.x, it.y) }
    }

    /** Abre a escolha entre duas melhorias do altar (a da arma na mão e uma geral). */
    internal fun oferecer() {
        escolha = Progressao.cartas(jogador, sorteio).ifEmpty { null }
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
        /** Segundos de troca de arma: desce a que estava na mão, sobe a nova. */
        const val TEMPO_DA_TROCA = 0.3
        /** Com a escolha do altar aberta, o jogo anda a esta fração do tempo. */
        private const val CAMERA_LENTA = 0.2
        private const val ATRITO_NO_ALVO = 0.6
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
        const val ATROPELAR = "atropelar"
        private const val VELOCIDADE_DO_ATROPELO = 2.0
        private const val DANO_DO_ATROPELO = 8
        private const val IMPACTO_SEM_DANO = 3.0
        private const val DANO_DO_IMPACTO = 6.0
        private const val LADO_DA_PORTA = 1.1
        private const val ALCANCE_DA_PORTA = 2.2
        private const val VELOCIDADE_DA_PORTA = 2.5
        private const val ALCANCE_DO_ALTAR = 1.0
        private const val ALCANCE_DO_TOQUE = 0.9
        private const val ATRASO_DA_EXPLOSAO = 0.12
        private const val DISTANCIA_DO_ALTAR = 12
        /** O mais que os golpes de uma [JANELA_DO_GOLPE] tiram, já com a dificuldade, em fração da vida máxima (o buggy tem 100, como a vida cheia). */
        private const val GOLPE_MAXIMO = 0.4
        private const val JANELA_DO_GOLPE = 0.5
        /** Quanto tempo depois de estar bem o piso de 1 de vida segura o jogador, e a graça (s sem dano) que o golpe ou a lava da vida baixa, ou o piso, dá: da vida cheia a zero, no mínimo [AVISO] + [GRACA] s. */
        private const val AVISO = 2.0
        private const val GRACA = 1.2
        /** Abaixo disso (fração da vida máxima) a vida já avisa: o golpe pode derrubar. */
        private const val VIDA_BAIXA = 0.25
        private const val COLETA = 0.4
        private const val VOO_DO_ITEM = 8.0
        /** O teto de itens soltos no chão (vida e munição que ninguém pegou): o mais antigo sai primeiro. */
        internal const val MAX_ITENS = 64
        private const val VOO_DO_ESTILHACO = 7.0
        private const val VIDA_DO_ITEM = 25.0
        private const val PRIMEIRO_ENCONTRO = 3.0
        private const val PRIMEIRO_BANDO = 4
        private const val PRIMEIRO_BANDO_DO_HARD = 3
        /** Segundos para o bando voltar ao tamanho cheio depois de voltar da morte. */
        private const val RAMPA = 120.0
        /** O bicho com menos disto (s) de vida ainda vem: conta como na luta e, atrás, não dá a vaga ao bando seguinte. */
        private const val RECEM_NASCIDO = 5.0
        /** Segundos fora da tela para a vaga poder tirar o bicho: quem acabou de sair do campo de visão não some. */
        private const val SUMICO_FORA_DA_TELA = 2.0
        /** Bicho atrás, a menos disto (células), ainda conta para o bando não ter caído. */
        private const val COLADO = 3.0
        private const val LONGE_DO_BARRIL = 4.5
        /** Nada nasce no semicírculo de trás a menos disto (células) do jogador. */
        internal const val LONGE_DE_TRAS = 14.0
        /** Nada nasce a menos disto (células) do jogador, em qualquer direção (o espalhado do bando chega a 12,5 do centro: o piso não muda o fluxo normal, só fecha o resto). */
        internal const val PISO_DE_NASCER = 10.0
        /** A bolha vive no máximo [MAX_BOLHAS] por vez, nasce com [CHANCE_DA_BOLHA] de chance quando sorteada, e só a [DISTANCIA_DA_BOLHA] células ou mais do jogador (mais que o piso dos outros: fica entre os pontos mais longes do bando; o raio do bando, 14 a 16, não chega a 20 sem mexer onde o bando nasce). */
        internal const val MAX_BOLHAS = 2
        private const val CHANCE_DA_BOLHA = 0.1
        internal const val DISTANCIA_DA_BOLHA = 17.0
        /** O grupo que nasce de trás (o terceiro, só no HARD), os pontos sorteados por grupo e o arco, em radianos, à frente onde os outros nascem (dentro do campo da tela, `atan(Render.PLANO)` = 0,64). */
        private const val ATRAS = 2
        private const val TENTATIVAS = 40
        /** O raio, em linha reta, do sorteio de onde o bando nasce (o mesmo nas três dificuldades; o caminho até o ponto pode custar até 1,5 vez o máximo) e a largura do sorteio. */
        private const val LONGE_DO_BANDO = 14
        private const val LARGURA_DO_RAIO = 2
        /** O custo de caminho (décimos de célula: 240 = 24 células de chão) até onde o campo do jogador vai: cobre o raio de nascer. */
        internal const val LIMITE_DO_CAMINHO = 240
        private const val ARCO_DA_FRENTE = 0.6
        /** O ponto escondido (nenhum à vista) só vale com caminho de até 1,2 vez a distância reta: o bando sai da cobertura à frente, não dá a volta por fora da tela (D1). */
        private const val CAMINHO_ESCONDIDO = 1.2
        /** Bicho a menos disto (células) do jogador está na luta; mais longe, não (o bando seguinte não espera quem fica para trás). */
        internal const val PERTO_DO_BANDO = 12.0
        /** Segundos que o bando espera cair para poucos antes de o seguinte nascer (para recarregar e pegar o loot), e quando o jogador está perto do altar (para dar tempo de pegá-lo). */
        internal const val RESPIRO = 1.5
        internal const val ESPERA_COM_ALTAR = 8.0
        /** Quem morre volta a um mapa quieto: nenhum bando nasce nestes segundos (senão a morte vira laço: volta, o bando chega, morre). */
        internal const val CALMA_AO_VOLTAR = 7.0
        /** O jogador a menos disto (células) do altar: só então a espera é a [ESPERA_COM_ALTAR] (quem caça longe dele não fica sem bicho). */
        internal const val ALTAR_PERTO = 15.0
        /** Com tantos bichos na luta ou menos, o bando conta como caído e o próximo encontro pode nascer. */
        private const val POUCOS_BICHOS = 2
        /** Segundos andados que o jogo espera o bando cair antes de mandar o encontro seguinte mesmo assim, e só então numa região já limpa se não há com carga à frente; as [ANDADA] células em linha reta valem sempre (o tempo parado não conta, e quem anda em círculo no lugar não ganha bando). */
        internal const val ESPERA_MAXIMA = 20.0
        /** O lado, em células, de cada região do mapa; a carga de uma região, só para a conta de a etapa fechar (um bando do NORMAL, 8 a 12); e a distância em linha reta que o jogador anda desde o último bando para o seguinte poder nascer. */
        internal const val REGIAO = 8
        internal const val CARGA_DA_REGIAO = 12
        internal const val ANDADA = 12.0
        private const val GIRO_RAPIDO = 1.0
        /** O teto de bichos vivos: nenhum encontro o passa (a `RegraDaCidade` também conta com ele). */
        internal const val MAX_VIVOS = 16
        private val VIZINHA_X = intArrayOf(1, -1, 0, 0)
        private val VIZINHA_Y = intArrayOf(0, 0, 1, -1)
        private const val MAX_TIPOS_POR_ENCONTRO = 2
        private const val JANELA_DA_TRILHA = 25
        private const val CAMPO_DE_VISAO = 0.7
    }
}
