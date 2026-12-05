package com.implacavel.alarme

// O que o guarda reconhece (docs/PLANO_DIVO_DESLIGAR.md). Tudo sem acento e em minúsculas (veja [semAcento]).
private val CLASSES_DO_MENU = listOf("globalactions", "shutdown", "power") // "power" já cobre PowerOff e PowerMenu
private val ROTULOS_DO_MENU = listOf("desligar", "reiniciar", "power off", "restart", "turn off")
internal val ROTULOS_DE_CANCELAR = listOf("cancelar", "cancel", "fechar", "close")

// Copiada de BANCOS em divo/app/src/main/java/io/github/luiz_nast/divo/Familia.kt (contrato em divo/docs/CONTRATO.md)
private val BANCOS = setOf(
    "com.nu.production", "br.com.intermedium", "com.itau", "br.com.bb.android", "com.bradesco",
    "com.santander.app", "br.com.gabba.Caixa", "com.mercadopago.wallet", "com.picpay",
)

/** A janela é do sistema (a interface dele, `android`)? Um app comum com "Desligar" na tela não é o menu. */
internal fun ehDoSistema(pacote: String?) = pacote?.lowercase()?.let { it == "android" || "sysui" in it || "systemui" in it } == true

/** A janela é o menu de desligar do sistema: do sistema E (a classe é a do menu OU um rótulo visível é de desligar/reiniciar). */
internal fun ehMenuDeDesligar(pacote: String?, classe: String?, rotulos: List<String>): Boolean {
    if (!ehDoSistema(pacote)) return false
    val daClasse = classe != null && CLASSES_DO_MENU.any { it in semAcento(classe) }
    return daClasse || rotulos.any { r -> ROTULOS_DO_MENU.any { it in semAcento(r) } }
}

/** O pacote é de um banco da família do Divo (o guarda se desliga antes dele abrir). */
// No debug o banco falso do Divo conta, pra provar o contrato no emulador; o release não muda
internal fun ehDeBanco(pacote: String?) = pacote in BANCOS || (BuildConfig.DEBUG && pacote == "io.github.luiz_nast.divo.bancofalso")
