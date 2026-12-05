# Teste do guarda do desligar (emulador Android 16, emulator-5554)

APK debug (só ARM nas libs nativas) instalou normalmente: o emulador x86_64 traduz arm64.
Permissões dadas: `POST_NOTIFICATIONS` e `USE_FULL_SCREEN_INTENT`.

Pra o menu abrir no emulador foi preciso `settings put global power_button_long_press 1` (o padrão dele é o
Assistente). Depois do teste o ajuste foi apagado. O power longo foi `input keyevent --longpress KEYCODE_POWER`.

| Passo | Resultado |
|---|---|
| 1. Alarme mudo pelo cabo (`BalancoPeloCabo`), 8 s | PASS: `Serviço: tocando ...` no log |
| 2. Ligar o guarda por `enabled_accessibility_services` | PASS: `guarda: ligado` em ~3 s |
| 3. Menu de desligar com alarme tocando | PASS: log `guarda: menu de desligar com o alarme tocando`; `guarda-menu.png` mostra a sobreposição vermelha por cima; `dumpsys window` lista a janela `com.implacavel.alarme` (overlay); a AlarmeActivity voltou à frente |
| 3b. Toque em "Power off" (698,938, limites do `uiautomator dump` do menu sem guarda) | PASS: o toque caiu na sobreposição, o emulador seguiu vivo 10 s depois (`sys.boot_completed=1`); `guarda-depois-toque.png` |
| 4. Parar o alarme e abrir o menu | PASS: menu normal (`global_actions_container` presente, nenhuma janela de overlay, nenhuma linha do guarda no log, 6 s depois também); `guarda-sem-alarme.png` |
| 5. Contrato com o Divo (banco falso) | PASS, veja abaixo |
| 6. Restaurar | feito: lista de acessibilidade voltou a só `io.github.luiz_nast.divo/...ServicoDeTeste` |

Screenshots: `docs/screens/guarda-menu.png`, `guarda-depois-toque.png`, `guarda-sem-alarme.png`, `guarda-banco.png`, `guarda-menu-7s.png`.

## Passo 5: o que se viu (rodada com `notificationTimeout="0"`)

Em debug o `ehDeBanco` também aceita `io.github.luiz_nast.divo.bancofalso`; o release não muda. Só o guarda ligado
(`enabled_accessibility_services` = só ele). Ao abrir `io.github.luiz_nast.divo.bancofalso/.BancoFalso` 3 vezes (HOME + 4 s entre elas):

| Rodada | Checagem 1 | Checagem 2 | Checagem 3 (~1,5 s depois) | Do início do banco a `guarda: banco na frente` |
|---|---|---|---|---|
| 1 | BLOQUEADO | BLOQUEADO | LIBERADO | 126 ms |
| 2 | BLOQUEADO | BLOQUEADO | LIBERADO | 192 ms |
| 3 | BLOQUEADO | BLOQUEADO | LIBERADO | 219 ms |

- Antes (`notificationTimeout="100"`) o aviso vinha ~0,7 s depois; agora ~0,13 a 0,22 s. As checagens 1 e 2 do banco falso (onCreate/onResume, ~6 ms depois do start)
  ainda pegam o guarda ligado: o evento de janela só chega depois delas, e isso o guarda não muda. A 3 já vê o guarda desligado.
- O aviso sai duas vezes em alguns casos (rodadas 2 e 3: dois eventos de janela do banco); o Divo recebe dois broadcasts iguais, sem efeito a mais.
- `enabled_accessibility_services` ficou `null` com o banco na frente.
- Ao reinstalar o APK com o guarda ligado o serviço fica em "Crashed services" do `dumpsys accessibility` e não religa por `settings put`:
  apague a chave (`settings delete secure enabled_accessibility_services`) e escreva de novo.

## Passo 7: sobreposição só sai sem o menu (alarme mudo tocando, `power_button_long_press` = 1)

A sobreposição fica enquanto uma janela ativa do sistema for o menu (checada a cada 500 ms); sai depois de 1,5 s sem ele.
Só a janela ativa conta: a sombra de notificações recolhida tem o rótulo "Turn off" (de uma notificação) e mantinha a sobreposição pra sempre.
Janela `ActionsDialog` = menu; sobreposição = janela `com.implacavel.alarme` (nome do pacote puro) no `dumpsys window windows`.

- Power longo com o alarme tocando: menu abriu, a sobreposição subiu, o Voltar do guarda fechou o menu em < 0,5 s (no emulador o Voltar funciona), e a sobreposição saiu ~1,5 a 2,6 s depois (amostras do adb a cada ~0,7 s).
- Menu reaberto a cada ~1,2 s por 8 s (o emulador não segura o menu, o Voltar o fecha): a sobreposição ficou o tempo todo e saiu ~1,2 s depois do último menu fechar. `guarda-menu-7s.png`.
- Alarme parado com `PararPeloCabo` (`Serviço: parou`), `power_button_long_press` apagado, acessibilidade de volta a só `io.github.luiz_nast.divo/...ServicoDeTeste`.
- Não provado: o menu preso na tela por mais de 5 s (o S24 FE, onde o Voltar não o fecha). No emulador o guarda sempre o fecha antes; a lógica é só a do `menuNaTela`.

## O que o emulador não prova

- O menu de desligar da Samsung (One UI): classe, rótulos e janela são outros.
- O atalho da tecla lateral (Bixby/menu) do celular.
- O reinício forçado (segurar o botão ~7 s): é do hardware, o guarda não vê.
- Os bancos reais (Nubank etc.) e o Divo release com o guarda na família (no release o banco falso não conta).
