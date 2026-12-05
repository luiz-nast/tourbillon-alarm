package com.implacavel.alarme

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView

private const val ESPERA_MS = 400L // o cancelar/voltar precisa de um tempo pra fechar o menu; se ele segue ativo, vai o Home
private const val SEM_MENU_MS = 1_500L // sem ver o menu por este tempo, a sobreposição sai (com o menu na tela ela fica)
private const val CONFERE_MS = 500L

/**
 * O guarda do desligar (README, "Power menu guard"): com um alarme tocando e o menu de desligar do sistema na tela,
 * cobre tudo com uma sobreposição que come os toques, tenta fechar o menu e traz a tela do alarme de volta. Sem alarme
 * tocando não faz nada nem lê a tela dos apps. O alarme não depende dele. Quando um banco vai pra frente, avisa o Divo e
 * se desliga (divo/docs/CONTRATO.md). Não filtra teclas: o reinício forçado é do hardware.
 */
class GuardaDoDesligar : AccessibilityService() {
    private val principal = Handler(Looper.getMainLooper())
    private var sobreposicao: View? = null
    private var vistoEm = 0L
    private var fechando = false
    // Enquanto o menu seguir na tela a sobreposição fica (no S24 FE o Voltar não fecha o menu); sai depois de SEM_MENU_MS sem ele
    private val tirar = object : Runnable {
        override fun run() {
            if (menuNaTela()) vistoEm = SystemClock.uptimeMillis()
            if (SystemClock.uptimeMillis() - vistoEm >= SEM_MENU_MS) tirarSobreposicao() else principal.postDelayed(this, CONFERE_MS)
        }
    }

    override fun onServiceConnected() {
        Log.i(TAG, "guarda: ligado")
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        runCatching { aoMudarAJanela(e) }.onFailure { Log.w(TAG, "guarda: ${it.message}") }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        principal.removeCallbacksAndMessages(null)
        tirarSobreposicao()
        super.onDestroy()
    }

    private fun aoMudarAJanela(e: AccessibilityEvent) {
        val estado = e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        if (estado && ehDeBanco(e.packageName?.toString())) return avisarODivo()
        if (AlarmeService.tocando.value == null && Ajustes.emAndamento == null) return tirarSobreposicao()
        val janela = windows.firstOrNull { it.id == e.windowId } // no TYPE_WINDOWS_CHANGED o evento não traz pacote nem classe, a janela sim
        val raiz = janela?.root ?: if (estado) e.source ?: rootInActiveWindow else null
        val pacote = (e.packageName ?: raiz?.packageName)?.toString()
        val classe = (e.className ?: janela?.title)?.toString()
        // Só a tela do sistema é lida (o menu mora ali): o texto dos apps do dono não passa pelo guarda
        val rotulos = if (ehDoSistema(pacote)) mutableListOf<String>().also { coletar(raiz, it) } else emptyList()
        if (!ehMenuDeDesligar(pacote, classe, rotulos)) return // com a sobreposição na tela, o `tirar` confere sozinho
        vistoEm = SystemClock.uptimeMillis()
        Log.i(TAG, "guarda: menu de desligar com o alarme tocando")
        mostrarSobreposicao()
        fechar(raiz, e.windowId)
    }

    // O broadcast vem antes do disableSelf: desligado, o serviço pode não rodar mais
    private fun avisarODivo() {
        Log.i(TAG, "guarda: banco na frente, avisa o Divo e se desliga")
        sendBroadcast(
            Intent("io.github.luiz_nast.divo.DESLIGUEI")
                .setComponent(ComponentName("io.github.luiz_nast.divo", "io.github.luiz_nast.divo.Recado"))
                .putExtra("componente", ComponentName(this, javaClass).flattenToString()) // o Divo religa só o que estava ligado
        )
        disableSelf()
    }

    // Alguma janela ativa do sistema (fora a nossa) é o menu de desligar? Ativa: a sombra de notificações recolhida também tem rótulos "Turn off"
    private fun menuNaTela() = windows.any { j ->
        val raiz = j.takeIf { it.isActive }?.root
        val pacote = raiz?.packageName?.toString()
        pacote != packageName && ehDoSistema(pacote) &&
            ehMenuDeDesligar(pacote, j.title?.toString(), mutableListOf<String>().also { coletar(raiz, it) })
    }

    // Os textos e descrições visíveis da janela, menos o que o dono digita (campo de texto ou senha)
    private fun coletar(n: AccessibilityNodeInfo?, saida: MutableList<String>, fundo: Int = 0) {
        if (n == null || !n.isVisibleToUser || fundo > 10 || saida.size >= 40) return
        if (!n.isEditable && !n.isPassword) listOfNotNull(n.text, n.contentDescription).forEach { saida += it.toString() }
        for (i in 0 until n.childCount) coletar(n.getChild(i), saida, fundo + 1)
    }

    // Cancelar se o menu tem o botão; senão o voltar. Passada a espera, se a janela segue ativa o Home a tira; e a tela do alarme volta.
    // No S24 FE: aberta junto com o Home, a tela ia pra trás do launcher; por isso ela abre uma espera depois do Home, com a
    // sobreposição ainda na tela (logo depois de um Home, o Android só deixa abrir tela quem tem uma janela visível).
    private fun fechar(raiz: AccessibilityNodeInfo?, idDaJanela: Int) {
        if (fechando) return // o mesmo menu chega em mais de um evento
        fechando = true
        if (!cancelar(raiz)) performGlobalAction(GLOBAL_ACTION_BACK)
        principal.postDelayed({
            val home = runCatching { windows.any { it.id == idDaJanela && it.isActive } }.getOrDefault(true)
            if (home) performGlobalAction(GLOBAL_ACTION_HOME)
            principal.postDelayed({
                fechando = false
                runCatching { abrirAlarme() }.onFailure { Log.w(TAG, "guarda: ${it.message}") }
            }, if (home) ESPERA_MS else 0)
        }, ESPERA_MS)
    }

    // O nó que é exatamente um rótulo de cancelar (texto ou descrição), ou o primeiro ancestral clicável dele
    private fun cancelar(raiz: AccessibilityNodeInfo?) = raiz != null && ROTULOS_DE_CANCELAR.firstNotNullOfOrNull { rotulo ->
        raiz.findAccessibilityNodeInfosByText(rotulo).firstOrNull { n -> listOfNotNull(n.text, n.contentDescription).any { semAcento(it.toString()) == rotulo } }
    }?.let { n -> generateSequence(n) { it.parent }.firstOrNull { it.isClickable }?.performAction(AccessibilityNodeInfo.ACTION_CLICK) } == true

    private fun abrirAlarme() =
        startActivity(Intent(this, AlarmeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION))

    private fun mostrarSobreposicao() {
        if (sobreposicao != null) return
        val aviso = TextView(this).apply {
            text = "Alarm ringing. Finish the mission to turn it off."
            setTextColor(Color.WHITE)
            textSize = 24f
            gravity = Gravity.CENTER
        }
        val botao = Button(this).apply {
            text = "Back to the alarm"
            setOnClickListener { abrirAlarme(); if (!menuNaTela()) tirarSobreposicao() }
        }
        val tela = FrameLayout(this).apply {
            setBackgroundColor(Color.rgb(120, 0, 0))
            setOnTouchListener { _, _ -> true } // come todo toque que não é do botão
            addView(aviso, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER).apply { setMargins(48, 0, 48, 0) })
            addView(botao, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = 160 })
        }
        val parametros = WindowManager.LayoutParams(
            -1, -1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE,
        )
        getSystemService(WindowManager::class.java).addView(tela, parametros)
        sobreposicao = tela
        principal.postDelayed(tirar, CONFERE_MS)
    }

    private fun tirarSobreposicao() {
        principal.removeCallbacks(tirar)
        sobreposicao?.let { runCatching { getSystemService(WindowManager::class.java).removeView(it) } }
        sobreposicao = null
    }
}
