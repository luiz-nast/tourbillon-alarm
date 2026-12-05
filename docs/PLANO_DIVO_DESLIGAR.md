# Plano: o guarda do desligar (branch `divo-desligar`)

Objetivo: com um alarme tocando, o menu de desligar do celular não desliga nem reinicia. Isso volta a ser possível
porque o Divo (`~/garage/divo`) tira a acessibilidade da família antes de abrir o banco. O alarme continua não
dependendo do guarda: sem a acessibilidade ligada, ele toca igual.

Esta branch só vai pra main depois da validação com o Nubank real, com o dono.

## O que já se sabe

- No S24 FE (One UI 8), o Voltar não fecha o menu de desligar (README, "No power menu block"). O `GuardaDoDesligar`
  do Veyron (relógio) fecha o menu com o "Cancelar" ou o Voltar, e se ele não fecha, com o Home. No celular isso
  não basta.
- O reinício forçado (botão lateral + volume para baixo por 7 s) é do hardware. Nada bloqueia isso sem root.

## Como (`GuardaDoDesligar.kt`, um `AccessibilityService`)

- **Reconhecer o menu:** igual ao Veyron. A janela é do sistema (`android`/systemui) e tem a classe do menu
  (`globalactions`, `shutdown`, `power`) ou um rótulo de desligar/reiniciar. É uma função pura, com teste
  (`ehMenuDeDesligar`).
- **Com um alarme tocando** (`AlarmeService.tocando.value != null` ou `Ajustes.emAndamento != null`) e o menu na
  tela:
  1. Uma sobreposição `TYPE_ACCESSIBILITY_OVERLAY` de tela cheia, por cima de tudo (inclusive do menu), que come
     todo toque. Mostra "Alarm ringing. Finish the mission to turn it off." e um botão "Back to the alarm", que
     abre a tela do alarme.
  2. Tenta fechar o menu, com o "Cancelar" ou o Voltar (como o Veyron) e, passados 400 ms, o Home. A tela do alarme
     volta.
  3. A sobreposição sai quando o menu some, ou depois de 5 s sem menu.
- **Sem alarme tocando:** não faz nada, nem lê a tela dos apps.
- **Contrato do Divo** (`~/garage/divo/docs/CONTRATO.md`): no `TYPE_WINDOW_STATE_CHANGED` de um banco, manda o
  `DESLIGUEI` pro Divo e chama `disableSelf()`.
- **Configuração:**
  - eventos `typeWindowStateChanged|typeWindowsChanged`;
  - `canRetrieveWindowContent` verdadeiro, mas só lê a janela do sistema;
  - `flagRetrieveInteractiveWindows`;
  - sem `packageNames` (o menu é do systemui, e os bancos também precisam chegar).
- **Componente:** `com.implacavel.alarme/com.implacavel.alarme.GuardaDoDesligar`. Já está em `FAMILIA` do Divo.

## Teste (emulador, sem o dono)

1. Alarme de teste mudo, pelo cabo: `BalancoPeloCabo --ez tocar true --ez mudo true`, depois `--ez stop true`.
2. Liga o guarda por `settings put secure enabled_accessibility_services`.
3. Abre o menu de desligar, com o power longo (`input keyevent --longpress KEYCODE_POWER`) ou o
   `cmd statusbar`/global actions.
4. Confere e tira um print:
   - o log do guarda;
   - a sobreposição na frente (`dumpsys window`);
   - um toque onde fica "Power off" não desliga (o emulador segue vivo);
   - o menu fecha, e a tela do alarme volta.
5. Sem alarme tocando, o menu abre e fica normal.
6. Contrato: abrir o banco falso do Divo desliga o guarda.

O que o emulador não prova: o menu da Samsung (One UI) e o Nubank real. Isso fica pra validação no celular.
