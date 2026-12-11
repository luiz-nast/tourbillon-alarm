package com.implacavel.alarme.jogo

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** As texturas de 128 x 128, os atributos novos do mapa (`teto`, `telhado`, `janela`) e o céu por tema. */
class TexturasTest {
    private val todas = Paredes.todas.map { "parede ${it.key}" to it.value } + Pisos.todas.map { "piso ${it.key}" to it.value }

    @Test fun todaTexturaTem128PorLado() = todas.forEach { (nome, t) -> assertEquals(nome, 128 * 128, t.size) }

    @Test fun asFamiliasComunsExistem() {
        listOf("tijolo", "pedra", "madeira", "concreto", "telha", "porta").forEach { assertTrue(it, it in Paredes.todas) }
        listOf("asfalto", "faixa", "calcada", "grama", "terra", "assoalho", "azulejo", "forro", "lava", "caminho").forEach { assertTrue(it, it in Pisos.todas) }
    }

    @Test fun texturasTemDetalheEhLadrilham() = todas.forEach { (nome, t) ->
        assertTrue("$nome tem detalhe", t.toSet().size > 50)
        // A emenda (da coluna 127 para a 0, e da linha 127 para a 0) pesa quanto qualquer outra vizinhança
        fun salto(a: Int, b: Int) = (0..2).sumOf { abs(((a shr (8 * it)) and 255) - ((b shr (8 * it)) and 255)) }
        val emenda = (0 until 128).sumOf { salto(t[it * 128 + 127], t[it * 128]) + salto(t[127 * 128 + it], t[it]) }
        val dentro = (0 until 128).sumOf { salto(t[it * 128 + 63], t[it * 128 + 64]) + salto(t[63 * 128 + it], t[64 * 128 + it]) }
        assertTrue("$nome não ladrilha: emenda $emenda, dentro $dentro", emenda <= dentro * 2 + 400)
    }

    /** `Pisos.todas` e `Paredes.todas` juntam tabelas com `+`: um id repetido sobrescreve a peça comum sem aviso. */
    @Test fun nenhumIdSeRepeteEntreAsTabelasDasPecas() {
        val pisos = listOf(Predios.pisos.keys, TexturasDeFloresta.pisos.keys, TexturasDeFornalha.pisos.keys, TexturasDeCidade.pisos.keys, TexturasDeGeleira.pisos.keys, TexturasDeDeserto.pisos.keys)
        val paredes = listOf(Predios.paredes.keys, TexturasDeFloresta.paredes.keys, TexturasDeFornalha.paredes.keys, TexturasDeCidade.paredes.keys, TexturasDeGeleira.paredes.keys, TexturasDeDeserto.paredes.keys)
        val objetos = listOf(SpritesDeMoveis.todas.keys, SpritesDeFloresta.objetos.keys, SpritesDeFornalha.todas.keys, SpritesDeCidade.todas.keys, SpritesDeGeleira.objetos.keys, SpritesDeDeserto.objetos.keys)
        val bichos = listOf(PelesDaFloresta.quadros.keys, PelesDeFornalha.todas.keys, PelesDaCidade.todas.keys, SpritesDeGeleira.peles.keys, SpritesDeDeserto.peles.keys)
        for ((nome, tabelas) in listOf("pisos" to pisos, "paredes" to paredes, "objetos" to objetos, "bichos" to bichos)) {
            val ids = tabelas.flatten()
            assertEquals("$nome repetidos: ${ids.groupBy { it }.filter { it.value.size > 1 }.keys}", ids.size, ids.toSet().size)
        }
        val comuns = setOf("asfalto", "faixa", "calcada", "grama", "terra", "assoalho", "azulejo", "forro", "lava", "caminho", "tijolo", "pedra", "madeira", "concreto", "telha", "porta", "faixa-h", "zebra")
        assertTrue("sobrescreve peça comum", (pisos + paredes).flatten().none { it in comuns })
    }

    @Test fun mapaLeTetoTelhadoEJanela() {
        val m = sala(".: piso=assoalho teto=forro\nW: piso=grama parede=tijolo janela telhado=telha\n#: parede=tijolo", ".W#")
        assertEquals("forro", m.celula(0, 0).teto)
        val janela = m.celula(1, 0)
        assertTrue(janela.janela)
        assertFalse("o vidro quebra (vidroQuebrado), mas a janela não vira passagem", janela.quebravel)
        assertEquals("telha", janela.telhado)
        assertEquals(null, m.celula(2, 0).teto)
    }

    @Test fun atributoComNomeErradoDizOQueFalta() {
        val teto = runCatching { sala(".: piso=grama teto=laje", ".") }.exceptionOrNull()
        assertTrue(teto is IllegalArgumentException && "laje" in teto.message!!)
        val janela = runCatching { sala(".: piso=grama janela", ".") }.exceptionOrNull()
        assertTrue(janela is IllegalArgumentException && "janela" in janela.message!!)
        val telhado = runCatching { sala("#: parede=pedra telhado=palha", "#") }.exceptionOrNull()
        assertTrue(telhado is IllegalArgumentException && "palha" in telhado.message!!)
    }

    @Test fun temaAceitaCeuProprioEOPadraoTemDegradeENuvens() {
        val proprio = Tema("x", 0, 0, 0, 0.0, "", emptyList(), CHEFE_DO_EXEMPLO, emptyList(), ceuProprio = { _, y -> 0xFF000000.toInt() or y })
        assertEquals(Tema.CEU_L * Tema.CEU_A, proprio.ceu.size)
        assertEquals(0xFF000000.toInt() or 5, proprio.ceu[5 * Tema.CEU_L + 17])
        val padrao = TEMAS.first().ceu
        assertTrue(padrao.toSet().size > 100)
        assertNotEquals(padrao[0], padrao[(Tema.CEU_A - 1) * Tema.CEU_L])
    }
}
