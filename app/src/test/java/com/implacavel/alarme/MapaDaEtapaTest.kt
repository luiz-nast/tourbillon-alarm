package com.implacavel.alarme

import com.implacavel.alarme.jogo.Mapa
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Qual mapa a etapa Game usa: a retomada, o ajuste de teste e o sorteio. */
class MapaDaEtapaTest {
    private val a = Mapa.sorteaveis[0]
    private val b = Mapa.sorteaveis[1]
    private val c = Mapa.sorteaveis[2]
    private val sorteio = { c }

    @Test fun semNadaOSorteioDecide() = assertEquals(c, mapaDaEtapa(null, false, { null }, sorteio))

    @Test fun naRetomadaVoltaOMesmoMapaEOSorteioNaoRoda() =
        assertEquals(a, mapaDaEtapa(a, false, { null }) { error("sorteou de novo") })

    @Test fun oAjusteDeTesteVenceOSorteio() = assertEquals(b, mapaDaEtapa(null, true, { b }, sorteio))

    @Test fun aPartidaQueCaiuVenceAteOAjusteDeTeste() = assertEquals(a, mapaDaEtapa(a, true, { b }, sorteio))

    @Test fun umAlarmeDeVerdadeNuncaLeOAjusteDeTeste() {
        var leu = false
        assertEquals(c, mapaDaEtapa(null, false, { leu = true; b }, sorteio))
        assertFalse(leu)
    }

    @Test fun idQueNaoExisteEIgnorado() {
        assertEquals(c, mapaDaEtapa(null, true, { "marte" }, sorteio))
        assertEquals(c, mapaDaEtapa("marte", false, { null }, sorteio))
        assertEquals(b, mapaDaEtapa("marte", true, { b }, sorteio))
    }

    @Test fun osNomesDaInterfaceSaoOsDoMapaEEmIngles() =
        assertEquals(setOf("Forest", "Furnace", "City", "Glacier", "Desert"), Mapa.sorteaveis.map(Mapa::nomeDe).toSet())

    @Test fun oProgressoLembraOMapaEUmaGravacaoVelhaLeSemMapa() {
        assertEquals(a, Progresso.deJson(Progresso(desde = 1, mapa = a).paraJson()).mapa)
        assertEquals(null, Progresso.deJson(Progresso(desde = 1).paraJson()).mapa)
    }
}
