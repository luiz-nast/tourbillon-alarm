package com.implacavel.alarme.jogo

/**
 * A pele do tema Fornalha nos bichos: o mesmo desenho do Rastejo, da Bolha, do Cuspidor, do Casco e do Chefe com outra [Paleta]
 * (carvão com brasa nas juntas, bolha de magma, cobre azinhavrado, casco de obsidiana clara com chifres de brasa e o chefe de obsidiana em brasa). O som, as
 * regras e os números são os do tipo comum; só os sprites e a bola do Cuspidor e a rajada do Chefe mudam de cor.
 */
object PelesDeFornalha {
    /** Preguiçosos: o desenho chama [SpritesDeBichos], que me chama de volta ao nascer. */
    val todas: Map<String, Quadros> by lazy { mapOf(
        "rastejo-fornalha" to Quadros(0.9, 0.85, DesenhosDeBichos.rastejo(Paleta(0x2E2A30, 0xFF6A18, 0xFFB040, 0xFFF080))),
        "bolha-fornalha" to Quadros(0.85, 0.85, DesenhosDeBichos.bolha(Paleta(0xFFA020, 0xFFE070, 0x7A2A10, 0x201018)), DesenhosDeBichos.estouroDaBolha()),
        "cuspidor-fornalha" to Quadros(0.95, 1.0, DesenhosDeBichos.cuspidor(Paleta(0x4A8A78, 0xB0F0D0, 0xE0C070, 0xFF5020))),
        "casco-fornalha" to Quadros(1.3, 1.0, DesenhosDeBichos.casco(Paleta(0x7C6E88, 0xFF8A20, 0xFF5A18, 0xFFE060))),
        "chefe-fornalha" to Quadros(1.9, 2.1, DesenhosDeBichos.chefe(Paleta(0x241A28, 0xFF5A18, 0xFFB040, 0xFFF0A0, brilho = 0xFF8A20))),
    ) }

    /** A bola de magma do Cuspidor e a rajada do Chefe (`cuspe-` e `rajada-` mais o nome do tema). */
    val projeteis: Map<String, Sprite> by lazy { mapOf(
        "cuspe-fornalha" to DesenhosDeBichos.bolaDeLuz(0xFF6A18, 0xFFE070),
        "rajada-fornalha" to DesenhosDeBichos.bolaDeLuz(0xFF2A10, 0xFFD890),
    ) }
}

val RASTEJO_DE_FORNALHA = rastejo("rastejo-fornalha")
val BOLHA_DE_FORNALHA = bolha("bolha-fornalha")
val CUSPIDOR_DE_FORNALHA = cuspidor("cuspidor-fornalha", "cuspe-fornalha")
val CASCO_DE_FORNALHA = casco("casco-fornalha")
val CHEFE_DE_FORNALHA = Chefe("chefe-fornalha", RASTEJO_DE_FORNALHA, "rajada-fornalha")
