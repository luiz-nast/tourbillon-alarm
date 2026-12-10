# O módulo `:jogo`: o mapa para as próximas fatias

Biblioteca Android (`com.android.library`) com duas camadas. O `:app` ainda **não** depende dele (só na integração).

## Onde cada coisa mora
`jogo/src/main/java/com/implacavel/alarme/jogo/` é o **núcleo**: Kotlin puro, **sem `android.`** (o `NucleoTest` varre os fontes e falha).

| Arquivo | O que tem |
|---|---|
| `Partida.kt` | `Partida(mapa, meta, dificuldade, semente, mortesIniciais).passo(dt, Entrada): Estado`; `Dificuldade`, `Entrada`, `Evento`, `Estado`; encontros, altares, chefe, tiro, projéteis, itens, portas, morrer e voltar |
| `Mapa.kt` | `Mapa` (lê o arquivo de texto), `Celula`, BFS, `trilha` |
| `Tema.kt` | `Tema`, `RegraDoTema` (+ `RegraDaLava`), lista `TEMAS` |
| `Bichos.kt` | `TipoDeBicho` (fases ANDAR, AVISO, RECUO), `Bicho`, `Alvo`; `RASTEJO` e o chefe do exemplo |
| `Armas.kt`, `Melhorias.kt` | as 8 armas (`Arma` e as subclasses `Morteiro`, `Raio`, `LancaChamas`), lista `ARMAS`; `Melhoria`, `MELHORIAS_GERAIS`, `Progressao` (altares e cartas) |
| `Efeitos.kt` | `Bando` de `Efeito` (desenho de chama, brasa, relâmpago, traço: um bando fixo e pré-alocado em `Partida.efeitos`; explosão e faísca de acerto são das `Particulas` do motor), `Estados` (fogo e atordoamento; `Partida.estados`) e `Efeitos` (quem solta o quê) |
| `Objetos.kt` | `Objeto` (`BARRIL`), lista `OBJETOS`; `Veiculo` (`BUGGY`), lista `VEICULOS` |
| `Jogador.kt` | vida, posição, armas, melhorias |
| `DetectorDeMovimento.kt` | o detector da escada de bipes (a `Partida` o alimenta; `Estado.andando`; veículo conta 1/3) |
| `Render.kt` | o raycaster: escreve num `IntArray` a partir da `Partida` e do `Tema`, em faixas num `ExecutorService` que a tela entrega |
| `Pintura.kt`, `Paredes.kt`, `Pisos.kt`, `SpritesDeBichos.kt`, `SpritesDeArmas.kt`, `SpritesDeObjetos.kt` | texturas e sprites gerados por código, uma classe por família |
| `Piloto.kt` | o bot: `Piloto().entrada(partida): Entrada` |
| `Simulacao.kt` | `Simulacao.rodar(...)`: joga sem render e devolve `Metricas`; `Medidor` é o mesmo da tela |

`.../jogo/tela/` é a **tela** (usa Android): `TelaDoJogoNova` (a `SurfaceView`, o laço, o toque, o HUD mínimo), `ArmaNaTela` (a arma na mão em resolução cheia, pela `SpritesDeArmas.pose`, o jato de fogo do Lança-chamas e o arco do Raio, projetado com `Render.paraTela` a partir de `partida.efeitos.relampago`) e `Sons` (AudioTrack).
`jogo/src/main/resources/mapas/` tem os mapas (`<id>.txt`) e o `indice.txt`.

## Como acrescentar (uma linha numa lista, sem mexer na `Partida`)
- **Bicho:** um `TipoDeBicho` em `Bichos.kt` (herde e troque `passo` ou `golpe` para tiro, salto, explosão); o sprite em `SpritesDeBichos.todas` (o mesmo id); ponha-o em `Tema.bichos` do tema onde mora. Para atirar, o `golpe` faz `p.projeteis += Projetil(..., doBicho = true, sprite = "id")`: ele fere só o jogador. Para o aviso visível (garras, brilho), sobrescreva `sprite(bicho)`.
- **Arma:** uma `Arma` em `Armas.kt` + o nome em `ARMAS`; a arte da mão em `SpritesDeArmas.receitas` (de lado, em (s, h): s do cano para trás, h para cima; `ancora` põe o pulso; e a boca do cano em `bocas`). O auto-fire só atira com alvo dentro do `alcanceCom`. A `Arma` padrão atira instantâneo: `leque`, `abertura`, `desvio`, `furos` (quantos alvos fura), `alcance`, `rastro`; `velocidadeProjetil > 0` voa, `area > 0` explode, `municao >= 0` gasta (o valor é o cheio). Um jeito diferente herda e troca `disparar` (exemplos: `Morteiro` em arco com `Projetil.voo`, `Raio` em corrente, `LancaChamas` em cone com fogo via `partida.estados.queimar`; `estados.atordoar` para parar um bicho: o chefe é imune e quem acorda fica 1 s imune). As melhorias de uma arma usam `melhoria("arma", "id", nome, custo, "efeito" to valor)`: soma em `jogador.extra("arma.efeito")`, que a arma lê (`leque`, `furos`, `alcance`, `dano`, `cadencia`, `empurra`, `prende`, `saltos`, `atordoa`, `napalm`, `estilhacos`, `ricochete`, `parede`). As melhorias do GDD: Metralha ricocheteia (a bala segue para o bicho mais perto do ponto onde acabou), Arpão passa uma parede fina (`distanciaParede(..., furar)`), Morteiro fragmenta (4 estilhaços em arco curto na explosão). Duas escolhas do GDD mudaram de forma, de propósito: a "poça de fogo" do Morteiro é o napalm (queima quem a explosão pega, sem poça no chão) e o "sem superaquecer" da Metralha é a cadência, porque o jogo não tem calor. A granada do jogador não o fere (`explodir(..., doJogador = false)`); o barril fere. O "Glass cannon" é +25% de dano, com o resto fracionário levado ao tiro seguinte (`Jogador.danoDoTiro`).
- **Munição:** a morte solta `Item(MUNICAO, arma)` da arma na mão (com a Pistola na mão, da arma com menos munição); o item voa até `jogador.ima` e enche até o cheio; ao zerar, a mão volta à Pistola (`jogador.anterior` guarda a que saiu). `trocarArma()` alterna as duas últimas (pula arma sem munição; `escolherArma` também a recusa), `escolherArma(id)` pega pelo id, `receber(arma)` dá e põe na mão; toda troca leva 0,3 s (`TEMPO_DA_TROCA`) sem atirar, e a pose (`SpritesDeArmas.pose`) desce uma e sobe a outra.
- **Altares** (`Progressao`): nas frações 14/20/40/60/80% de N, sempre crescentes (N=10: mortes 2,3,4,6,8; N=70: 10,14,28,42,56; N=1000: 140,200,400,600,800). **Decisão:** o altar extra de 14% faz a 2ª arma chegar na morte 10 da partida de 70 (em vez de mexer no 1º altar de 20%). Os de índice 0, 2 e 4 dão arma (o 0 sorteia as de `tier` 1, os outros as de `tier` 2); o 1 e o 3 dão duas cartas (uma da arma na mão, uma geral), e uma das duas sempre tem custo escrito.
- **Melhoria:** `Melhoria(id, nome, custo) { jogador -> ... }` em `Arma.melhorias` (a primeira carta do altar) ou em `MELHORIAS_GERAIS` (a segunda). O que ela muda mora no `Jogador`.
- **Objeto:** `Objeto("id")` em `Objetos.kt` (sobrescreva `aoQuebrar`) + a linha em `OBJETOS` + o sprite em `SpritesDeObjetos.todas`. No mapa, `objeto=<id>` na legenda.
- **Veículo:** `Veiculo` + a linha em `VEICULOS` + o sprite (mesmo id); o mapa o põe com `objeto=<id>`.
- **Regra de tema:** uma `class : RegraDoTema` em `Tema.kt` (o gancho `passo(partida, dt)` roda antes de andar; a `Partida` cria uma instância por partida, então o estado da regra vive nela; lê `Celula.esconde/danoPorSegundo/escorrega/prende`); ponha o construtor (`::MinhaRegra`) em `Tema.regras`. A `RegraDaLava` é o exemplo. A regra não mexe no núcleo: ela **liga campos da `Partida`** que o núcleo já lê, e que voltam ao padrão antes de cada passo das regras: `escondido` (bicho não persegue nem avisa: moita), `visibilidade` (1 = normal; menos que 1 aproxima névoa e escurece no `Render`: nevasca, tempestade) e `multChao` (multiplica a velocidade do jogador: moita lenta, areia, 0 prende). Gelo com inércia pede um estado de velocidade na própria regra, que empurra o jogador a cada passo (um `deslizar` na `Partida` que respeite `bloqueia`, se faltar, é da fatia da Geleira).
- **Tema:** uma linha em `TEMAS` (céu, névoa, luz, som, bichos, chefe, regras).
- **Textura:** uma linha em `Paredes.todas` ou `Pisos.todas`; o nome vai na legenda do mapa.
- **Mapa:** um arquivo em `resources/mapas/` e o id no `indice.txt`. **Sem código novo**; o `NucleoTest` já carrega todo mapa do índice e confere os pontos, e o `SimulacaoTest` joga cada um.
- **Evento:** um valor em `TipoDeEvento` (e `partida.evento(...)` onde ele acontece); a `Sons` e a tela reagem.

## O arquivo de mapa
```
id: exemplo            (igual ao nome do arquivo)
nome: Clareira
tema: exemplo          (um id de TEMAS)
nascer: 4 4            (célula x y; o jogador nasce e, antes do 1º altar, volta aqui)
marco: 20 19           (onde o chefe nasce; célula livre)
circuito: 4,4 35,4 35,23 4,23   (anel fechado; as retas entre os pontos têm de ser passáveis)
legenda:
.: piso=grama
#: parede=pedra altura=1.5
D: piso=caminho parede=porta altura=1.5 porta
L: piso=lava dano=12
B: piso=grama objeto=barril
grade:
(linhas de caracteres da legenda, todas do mesmo tamanho)
```
Atributos da legenda (separados por espaço): `piso=<textura>` (padrão `terra`), `parede=<textura>` com `altura=0.5|1|1.5`
(padrão 1.5), `passa` (parede atravessável), `porta` (abre quando alguém chega perto), `esconde`, `dano=<por segundo>`,
`escorrega`, `prende`, `quebravel`, `objeto=<id>`. Altura 1.5 fecha a vista; as mais baixas deixam ver o que está atrás.
Hoje a `Partida` e o `Render` usam piso, parede, altura, passa, porta, dano e objeto; `esconde`, `escorrega`, `prende` e
`quebravel` são lidos só pelas fatias (regras de tema e objetos). Quebrar uma parede é `partida.abertura[y * largura + x] = 1f`: `bloqueia` e o render já tratam abertura > 0,6 em qualquer célula como passagem. Tiro (instantâneo ou projétil do jogador) que bate numa célula `quebravel` já a abre. Um `Objeto` posto dentro da parede não leva tiro (o tiro para na face): objeto quebrável fica numa célula livre. `bloqueia` barra o corpo e o projétil em qualquer altura; `barraVista` (altura 1,5) barra a vista, a mira, o autoFire, `linhaLivre` e o Piloto: muretas de 0,5 e 1 deixam passar o tiro instantâneo.

## Rodar
```
export JAVA_HOME=$HOME/Android/jdk-21 ANDROID_HOME=$HOME/Android/Sdk
flock /tmp/garage-gradle.lock ./gradlew :jogo:testDebugUnitTest              # núcleo, sem Android, rápido
flock /tmp/garage-gradle.lock ./gradlew :jogoteste:assembleDebug
```
A simulação com o piloto (`SimulacaoTest`) imprime as `Metricas` de cada mapa e dificuldade: tempo até N, mortes do jogador,
% andando, maior tempo parado, abates por arma e bichos presos. Para um mapa novo: `Simulacao.rodar(Mapa.carregar(id), 70, Dificuldade.HARD)`.

## Ver no emulador (`:jogoteste`)
`com.implacavel.jogoteste`, nunca o `com.implacavel.alarme`. Pelo trinco do emulador (`flock /tmp/chiron-emulador.lock`, `adb -s emulator-5554`):
```
adb install -r jogoteste/build/outputs/apk/debug/jogoteste-debug.apk
adb shell am start -n com.implacavel.jogoteste/.AtividadeTeste --es mapa exemplo --ei meta 10 --es dificuldade NORMAL --ez piloto true --ei segundos 40
adb logcat -d -s JogoTeste        # quadros por segundo a cada 5 s e, ao fechar, "Métricas: ..."
```
Extras: `--es mapa <id>`, `--ei meta N` (padrão 70), `--es dificuldade EASY|NORMAL|HARD`, `--ez piloto true`, `--ei segundos N` (fecha sozinho), `--es arma <id>` (começa com ela na mão), `--ez atirar true` (segura o tiro), `--ei congelar MS` (congela o jogo MS depois do 1º tiro, para o print pegar o clarão) e `--ez alvos true` (4 bichos parados à frente).

`:jogoteste`: `TelaDoJogoNova.pedir(f)` põe um pedido na fila da partida; `entradaDeTeste` e `congelado` são os ganchos de teste; `cercar`, `--es arma` e `--ei congelar` vivem na `AtividadeTeste`.
