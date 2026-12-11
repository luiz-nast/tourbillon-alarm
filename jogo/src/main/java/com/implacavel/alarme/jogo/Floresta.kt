package com.implacavel.alarme.jogo

/** Os objetos da Floresta (`objeto=<id>` na legenda); o sprite de cada um está em [SpritesDeFloresta]. Árvores, pedras e peças grandes barram o corpo; a moita, o cogumelo e a fogueira não. */
val OBJETOS_DA_FLORESTA = listOf(
    Objeto("pinheiro", barra = true), Objeto("pinheiro-alto", barra = true), Objeto("carvalho", barra = true), Objeto("carvalho-velho", barra = true),
    Objeto("betula", barra = true), Objeto("betula-nova", barra = true), Objeto("arvore-gigante", barra = true, marco = true),
    Objeto("moita"), Objeto("samambaia"), Objeto("junco"), Objeto("cogumelo"), Objeto("fogueira"), Objeto("lampiao"),
    Objeto("tronco", barra = true), Objeto("toco", barra = true), Objeto("raiz", barra = true), Objeto("pedra-grande", barra = true), Objeto("pedra-musgosa", barra = true),
    Objeto("cogumelo-gigante", barra = true), Objeto("toras", barra = true), Caixote("pranchas", vida = 3, barra = true), Objeto("serra", barra = true),
    Objeto("barraca", barra = true), Objeto("carroca", barra = true), Objeto("poco", barra = true), Objeto("barco", barra = true), Objeto("lareira", barra = true),
    Objeto("torre-de-vigia", barra = true, marco = true),
)

/** O guardião da Floresta: o chefe de sempre, na pele de casca e musgo. */
val CHEFE_DA_FLORESTA = Chefe("chefe-floresta")

/**
 * A Floresta: hora dourada na mata (céu de [TexturasDeFloresta.ceu], névoa verde-musgo), a moita que esconde e os quatro bichos que
 * moram nela, de pele própria. O ambiente sonoro segue o `vento` do exemplo: o som próprio da mata (folhas, pássaros, riacho) fica para a fatia de som.
 */
val TEMA_DA_FLORESTA = Tema(
    "floresta", ceuTopo = 0x3E6C80, ceuHorizonte = 0xE0D49C, nevoa = 0xFF9BB596.toInt(), luz = 0.0048, som = "vento",
    bichos = listOf(RASTEJO, LIGEIRO, ESPREITA, BOLHA), chefe = CHEFE_DA_FLORESTA, regras = listOf(::RegraDaMoita), ceuProprio = TexturasDeFloresta::ceu,
    peles = mapOf("rastejo" to "rastejo-floresta", "ligeiro" to "ligeiro-floresta", "bolha" to "bolha-floresta", "espreita" to "espreita-floresta"),
)
