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
| 5. Contrato com o Divo (banco falso) | PARCIAL, veja abaixo |
| 6. Restaurar | feito: lista de acessibilidade voltou a só `io.github.luiz_nast.divo/...ServicoDeTeste` |

Screenshots: `docs/screens/guarda-menu.png`, `guarda-depois-toque.png`, `guarda-sem-alarme.png`, `guarda-banco.png`.

## Passo 5: o que se viu

Com o guarda ligado, abrir `io.github.luiz_nast.divo.bancofalso/.BancoFalso` fez só o `ServicoDeTeste` do Divo
se desligar (log `Divo: ServicoDeTeste: desligou-se`) e religar ~4 s depois do HOME (`religou em 4025 ms`).
O guarda NÃO se desligou: o `BANCOS` dele é a lista dos bancos reais, e o pacote do banco falso não está lá.
Não é defeito do guarda; o caminho `ehDeBanco` -> broadcast `DESLIGUEI` -> `disableSelf` só se prova com um banco real
(ou com o banco falso na lista, o que mexeria no código). `ehDeBanco` tem teste unitário em `GuardaTest`.

Anomalia vista uma vez: entre dois scripts o guarda apareceu desligado, com a janela do banco falso aberta, sem eu
a ter aberto (o emulador é compartilhado com outros testes). Não se repetiu em 3 tentativas depois.

## O que o emulador não prova

- O menu de desligar da Samsung (One UI): classe, rótulos e janela são outros.
- O atalho da tecla lateral (Bixby/menu) do celular.
- O reinício forçado (segurar o botão ~7 s): é do hardware, o guarda não vê.
- Os bancos reais (Nubank etc.) e o Divo release com o guarda na família.
