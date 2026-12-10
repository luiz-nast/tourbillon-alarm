package com.implacavel.alarme.jogo

/** Quebra com [vida] tiros, levanta poeira e solta um item (munição da arma na mão, ou vida). */
class Caixote(id: String, vida: Int, barra: Boolean = false) : Objeto(id, vida, barra) {
    override fun aoQuebrar(p: Partida, o: ObjetoVivo) {
        p.efeitos.soltar(SpritesDeMoveis.POEIRA, o.x, o.y, 0.0, 0.0, 0.0, 0.0, 0.5)
        p.soltar(o.x, o.y)
    }
}

/** Explode ao quebrar, em [raio] células e com [dano], em cadeia com o que estiver perto (ver [Partida.explosao]). */
class Explosivo(id: String, vida: Int, barra: Boolean, private val raio: Double, private val dano: Int) : Objeto(id, vida, barra) {
    override fun aoQuebrar(p: Partida, o: ObjetoVivo) = p.explosao(o.x, o.y, raio, dano)
}

/** O altar escondido atrás de uma parede `quebravel`: andar até ele cura tudo e abre a escolha entre duas melhorias. */
private val ALTAR_EXTRA = object : Objeto("altar-extra", toca = true) {
    override fun aoTocar(p: Partida, o: ObjetoVivo) {
        p.jogador.vida = p.jogador.vidaMax.toDouble()
        p.evento(TipoDeEvento.ALTAR_PEGO)
        p.oferecer()
    }
}

/**
 * Móveis e peças de cenário para casas, lojas, ruas e parques. Os que têm `barra` bloqueiam o corpo (e o tiro lento) pelo
 * tamanho; as mesas e os balcões são a cobertura: a vista e o tiro instantâneo passam. Os pequenos só enfeitam. Quebram: caixa,
 * lixeira e bloco (soltam item), a bomba de gasolina e os carros (explodem).
 */
val MOVEIS = listOf(
    Objeto("mesa", barra = true), Objeto("escrivaninha", barra = true), Objeto("criado-mudo"), Objeto("mesa-professora", barra = true), Objeto("cadeira"), Objeto("sofa", barra = true), Objeto("cama", barra = true),
    Objeto("estante", barra = true), Objeto("geladeira", barra = true), Objeto("fogao", barra = true), Objeto("balcao-cozinha", barra = true), Objeto("balcao-caixa", barra = true),
    Objeto("prateleira", barra = true), Objeto("carteira"), Objeto("lousa"), Objeto("lousa-esq"), Objeto("lousa-meio"), Objeto("lousa-dir"), Objeto("planta"),
    Explosivo("bomba", vida = 3, barra = true, raio = 3.5, dano = 60),
    Caixote("lixeira", vida = 1), Caixote("caixa", vida = 2), Caixote("bloco", vida = 3, barra = true),
    Objeto("hidrante"), Objeto("banco", barra = true), Objeto("poste", barra = true), Objeto("placa"),
    Explosivo("carro-parado", vida = 10, barra = true, raio = 3.2, dano = 45),
    Explosivo("carro-parado-azul", vida = 10, barra = true, raio = 3.2, dano = 45),
    Explosivo("carro-parado-amarelo", vida = 10, barra = true, raio = 3.2, dano = 45),
    Objeto("fonte", barra = true), Objeto("arvore-praca", barra = true), ALTAR_EXTRA,
)

/** O objeto de [id] no [OBJETOS] ou nos [MOVEIS]. */
fun objetoDe(id: String?): Objeto? = OBJETOS.firstOrNull { it.id == id } ?: MOVEIS.firstOrNull { it.id == id }
