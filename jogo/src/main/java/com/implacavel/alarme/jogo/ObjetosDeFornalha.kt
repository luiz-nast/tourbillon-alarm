package com.implacavel.alarme.jogo

/**
 * Os objetos do tema Fornalha (a legenda do mapa diz `objeto=<id>`; os sprites estão em [SpritesDeFornalha]). Barram o corpo e o
 * tiro lento, nunca a vista: pilar, estátua, caldeirão, bigorna, forno, vagonete, gêiser, rocha e a pilha de lingotes. O barril de
 * magma explode em área maior que o barril comum; a pilha de lingotes quebra e solta item. Ossos, braseiro, cristal e a rocha
 * pequena só enfeitam.
 */
val OBJETOS_DE_FORNALHA = listOf(
    Explosivo("barril-magma", vida = 1, barra = false, raio = 3.0, dano = 50),
    Objeto("pilar-obsidiana", barra = true), Objeto("estatua-obsidiana", barra = true), Objeto("caldeirao", barra = true), Objeto("bigorna", barra = true),
    Objeto("forno", barra = true), Objeto("vagonete", barra = true), Objeto("geiser", barra = true), Objeto("rocha", barra = true),
    Caixote("lingotes", vida = 2, barra = true),
    Objeto("ossos"), Objeto("braseiro"), Objeto("cristal-brasa"), Objeto("rocha-pequena"),
)
