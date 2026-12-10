# O módulo `:jogo`: o mapa para as próximas fatias

Biblioteca Android (`com.android.library`) com duas camadas. O `:app` ainda **não** depende dele (só na integração).

## Onde cada coisa mora
`jogo/src/main/java/com/implacavel/alarme/jogo/` é o **núcleo**: Kotlin puro, **sem `android.`** (o `NucleoTest` varre os fontes e falha).

| Arquivo | O que tem |
|---|---|
| `Partida.kt` | `Partida(mapa, meta, dificuldade, semente, mortesIniciais).passo(dt, Entrada): Estado`; `Dificuldade`, `Entrada`, `Evento`, `Estado`; encontros, altares, chefe, tiro, projéteis, itens, portas, morrer e voltar |
| `Mapa.kt` | `Mapa` (lê o arquivo de texto), `Celula`, BFS, `trilha` |
| `Tema.kt` | `Tema`, `RegraDoTema` (+ `RegraDaLava`), lista `TEMAS` |
| `Bichos.kt` | `TipoDeBicho` (fases ANDAR, AVISO, RECUO, MORRENDO), `Bicho` (com `elite`), `Alvo`; os 7 tipos: `RASTEJO`, `LIGEIRO`, `CUSPIDOR`, `CASCO`, `BOLHA`, `ESPREITA` e o `Chefe` (`CHEFE_DO_EXEMPLO`); `chanceDeElite` |
| `Flanco.kt` | a IA de flanco: cada bicho escolhe um lado de chegada e contorna o jogador pelo caminho da grade; `recuar` para quem mantém distância |
| `Armas.kt`, `Melhorias.kt` | `Arma`, `PISTOLA`, lista `ARMAS`; `Melhoria`, lista `MELHORIAS_GERAIS` |
| `Objetos.kt` | `Objeto` (`BARRIL`), lista `OBJETOS`; `Veiculo` (`BUGGY`), lista `VEICULOS` |
| `Jogador.kt` | vida, posição, armas, melhorias |
| `DetectorDeMovimento.kt` | o detector da escada de bipes (a `Partida` o alimenta; `Estado.andando`; veículo conta 1/3) |
| `Render.kt` | o raycaster: escreve num `IntArray` a partir da `Partida` e do `Tema`, em faixas num `ExecutorService` que a tela entrega |
| `Pintura.kt`, `Paredes.kt`, `Pisos.kt`, `SpritesDeBichos.kt`, `SpritesDeArmas.kt`, `SpritesDeObjetos.kt` | texturas e sprites gerados por código, uma classe por família |
| `Pincel.kt`, `DesenhosDeBichos.kt` | o pincel de pixel art (forma com luz em degraus, contorno escuro por dentro) e o desenho de cada bicho por `Pose` (andar, aviso, golpe); `SpritesDeBichos` guarda a lista, a `Paleta` (a pele por tema), a dor, a aura do elite e a queda |
| `Piloto.kt` | o bot: `Piloto().entrada(partida): Entrada` |
| `Simulacao.kt` | `Simulacao.rodar(...)`: joga sem render e devolve `Metricas`; `Medidor` é o mesmo da tela |

`.../jogo/tela/` é a **tela** (usa Android): `TelaDoJogoNova` (a `SurfaceView`, o laço, o toque, o HUD mínimo) e `Sons` (AudioTrack).
`jogo/src/main/resources/mapas/` tem os mapas (`<id>.txt`) e o `indice.txt`.

## Como acrescentar (uma linha numa lista, sem mexer na `Partida`)
- **Bicho:** um `TipoDeBicho` em `Bichos.kt` (herde e troque `andar`, `golpe`, `recuar`, `danoRecebido` ou `aoMorrer`; `andarDeLonge` e `atirar` servem a quem ataca de longe, `Flanco.avancar` e `Flanco.recuar` a quem anda); o desenho em `DesenhosDeBichos` (uma função que recebe a `Paleta` e pinta uma `Pose`) e a linha em `SpritesDeBichos.todas` (o mesmo id); ponha-o em `Tema.bichos` do tema onde mora. Para atirar, o `golpe` faz `atirar(b, p, "id-do-sprite", velocidade)`: o projétil fere só o jogador, e o sprite dele entra em `SpritesDeBichos.projeteis`. O bicho oculto (`Bicho.oculto`) não é desenhado; o elite nasce em `Partida.encontros` (1 em 12, 1 em 6 no HARD); um encontro sorteia no máximo 2 tipos, e um tipo que ainda não apareceu vem sozinho (a regra do GDD vale para os tipos do tema; qual é o "novo" de cada mapa é das fatias de mapa). `Partida.matar(b, contar = false)` derruba sem pontuar nem soltar loot (a Bolha que estoura sozinha).
- **Pele de tema (chefe ou qualquer bicho):** uma linha nova em `SpritesDeBichos.todas` com outro id e o mesmo desenho com outra `Paleta` (`"chefe-lava" to Quadros(1.9, 2.1, DesenhosDeBichos.chefe(Paleta(...)))`), e `Chefe("chefe-lava")` no `Tema.chefe`. A regra é a mesma; só a cor muda.
- **Ver um bicho no emulador:** `adb -s emulator-5554 shell am start -n com.implacavel.jogoteste/.AtividadeTeste --es bicho casco --es dificuldade EASY` (só nasce esse tipo, já com `--ei n N` na frente, padrão 3, o primeiro a `--ei dist N` células, padrão 7, e `--ei lado N` células de lado (fora da mira, para o auto-fire do EASY não os matar); `--ez elite true` faz o último elite, `--ez aviso true` já os põe em aviso e `--ef congelar S` para o jogo quando o primeiro bicho chega a S segundos de idade, com a última imagem na tela).
- **Arma:** uma `Arma` em `Armas.kt` + o nome na lista `ARMAS` (o altar 1 ou 3 a sorteia); o sprite da mão em `SpritesDeArmas.todas`. `velocidadeProjetil > 0` voa, `area > 0` explode, `municao >= 0` gasta. Um jeito de atirar diferente (leque, perfurar, corrente): herde `Arma` e sobrescreva `disparar(partida, dano)`.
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
Extras: `--es mapa <id>`, `--ei meta N` (padrão 70), `--es dificuldade EASY|NORMAL|HARD`, `--ez piloto true`, `--ei segundos N` (fecha sozinho).
