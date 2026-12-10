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
| `Armas.kt`, `Melhorias.kt` | `Arma`, `PISTOLA`, lista `ARMAS`; `Melhoria`, lista `MELHORIAS_GERAIS` |
| `Objetos.kt` | `Objeto` (vida, barra, toca), `Efeito`, `BARRIL`, lista `OBJETOS`; `Veiculo` (`BUGGY`), lista `VEICULOS` |
| `Moveis.kt`, `SpritesDeMoveis.kt`, `Predios.kt` | os móveis (lista `MOVEIS`) e seus sprites; as fachadas, portas, paredes internas, pisos e forros dos prédios |
| `Jogador.kt` | vida, posição, armas, melhorias |
| `DetectorDeMovimento.kt` | o detector da escada de bipes (a `Partida` o alimenta; `Estado.andando`; veículo conta 1/3) |
| `Render.kt` | o raycaster: escreve num `IntArray` a partir da `Partida` e do `Tema`, em faixas num `ExecutorService` que a tela entrega |
| `Pintura.kt`, `Paredes.kt`, `Pisos.kt`, `SpritesDeBichos.kt`, `SpritesDeArmas.kt`, `SpritesDeObjetos.kt` | texturas e sprites gerados por código, uma classe por família |
| `Piloto.kt` | o bot: `Piloto().entrada(partida): Entrada` |
| `Simulacao.kt` | `Simulacao.rodar(...)`: joga sem render e devolve `Metricas`; `Medidor` é o mesmo da tela |

`.../jogo/tela/` é a **tela** (usa Android): `TelaDoJogoNova` (a `SurfaceView`, o laço, o toque, o HUD mínimo) e `Sons` (AudioTrack).
`jogo/src/main/resources/mapas/` tem os mapas (`<id>.txt`) e o `indice.txt`.

## Como acrescentar (uma linha numa lista, sem mexer na `Partida`)
- **Bicho:** um `TipoDeBicho` em `Bichos.kt` (herde e troque `passo` ou `golpe` para tiro, salto, explosão); o sprite em `SpritesDeBichos.todas` (o mesmo id); ponha-o em `Tema.bichos` do tema onde mora. Para atirar, o `golpe` faz `p.projeteis += Projetil(..., doBicho = true, sprite = "id")`: ele fere só o jogador. Para o aviso visível (garras, brilho), sobrescreva `sprite(bicho)`.
- **Arma:** uma `Arma` em `Armas.kt` + o nome na lista `ARMAS` (o altar 1 ou 3 a sorteia); o sprite da mão em `SpritesDeArmas.todas`. `velocidadeProjetil > 0` voa, `area > 0` explode, `municao >= 0` gasta. Um jeito de atirar diferente (leque, perfurar, corrente): herde `Arma` e sobrescreva `disparar(partida, dano)`.
- **Melhoria:** `Melhoria(id, nome, custo) { jogador -> ... }` em `Arma.melhorias` (a primeira carta do altar) ou em `MELHORIAS_GERAIS` (a segunda). O que ela muda mora no `Jogador`.
- **Objeto:** `Objeto(id, vida, barra, toca)` em `OBJETOS` (Objetos.kt) ou, se for móvel, em `MOVEIS` (Moveis.kt; `objetoDe(id)` acha nos dois) + o sprite em `SpritesDeMoveis.todas` (ou `SpritesDeObjetos.todas`) pelo mesmo id. No mapa, `objeto=<id>` na legenda. `vida` 0 é cenário (não leva tiro); acima disso quebra: `Caixote` solta item e poeira, `Explosivo` explode (`Partida.explosao`: bola de fogo já e dano 0,12 s depois, então a cadeia de barris, bombas e carros corre de um em um). `barra` bloqueia o corpo e o tiro lento do jogador e dos bichos, **nunca a vista nem o tiro instantâneo** (cobertura: a mesa e o balcão); o `Mapa` já trata a célula como não passável, então bichos e piloto contornam. `toca` roda `aoTocar` quando o jogador chega a 0,9 célula (o `altar-extra`: vida cheia e a escolha de duas melhorias). Um `Efeito` (chama, poeira) é uma lista de `Sprite` que a `Partida` põe em `efeitos` e o `Render` desenha.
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

## Peças para casas, lojas e ruas (`Predios.kt`, `Moveis.kt`; a vitrine usa todas)
`resources/mapas/vitrine.txt` (fora do `indice.txt`; `Mapa.carregar("vitrine")`) é o catálogo e o exemplo para copiar: rua com faixa e calçada, uma casa de 4 cômodos, mercado com depósito, escola, posto, parque, as fachadas de amostra e o galpão do segredo. A legenda dela mostra cada peça em uso.
- **Fachadas** (`parede=`): `casa-tijolo`, `casa-madeira`, `mercado`, `escola`, `escritorio`, `posto`, `cabana`, `iglu`, `templo`. **Internas:** `interna-bege`, `interna-verde`, `interna-azulejo`. **Portas** (com `porta`): `porta-interna`, `porta-casa`, `porta-vidro`. **Baixas** (`altura=0.5` ou `1`): `cerca`, `sebe`. **Segredo** (com `quebravel`): `rachada-pedra`, `rachada-tijolo`, `rachada-templo`, `rachada-gelo`, com um fio de luz na fenda; o `objeto=altar-extra` fica numa célula vizinha, dentro.
- **Pisos** (`piso=`): `taco`, `tapete`, `ceramica`, `carpete`, `mercado-piso`, `escola-piso`, `escritorio-piso`, `laje-posto`, `rua`, `rua-faixa-h`, `faixa-pedestre`, `passeio`, `tabua`, `neve-batida`, `laje-templo`. **Forros** (para o `teto=` da fatia do motor; mesma tabela de `Pisos`): `forro-gesso`, `forro-madeira`, `forro-luz`.
- **Móveis** (`objeto=`): `mesa` (de jantar), `escrivaninha`, `criado-mudo`, `mesa-professora`, `cadeira`, `sofa`, `cama`, `estante`, `geladeira`, `fogao`, `balcao-cozinha`, `balcao-caixa` (mercado e posto), `prateleira`, `carteira`, `lousa` (inteira) e `lousa-esq`/`lousa-meio`/`lousa-dir` (partes sem moldura entre si, para um quadro-negro largo), `planta`, `bomba`, `lixeira`, `caixa`, `bloco`, `hidrante`, `banco`, `poste`, `placa`, `carro-parado`, `carro-parado-azul`, `carro-parado-amarelo` (cenário; o dirigível `carro` é da fatia de veículos), `fonte`, `arvore-praca`, `altar-extra`, e o `barril`. Quebram: `caixa`, `lixeira`, `bloco` (soltam item), `bomba`, `carro-parado*`, `barril` (explodem).
- **Janela** é o atributo `janela` da fatia do motor (parede de 1,5 com faixa de vidro): a vitrine o usa em fachadas de `parede=<tipo> janela`; o `Mapa` atual o ignora, então a janela só aparece quando o motor entrar. As texturas se repetem a cada 32 pontos na vertical (a parede de 1,5 mostra a textura uma vez e meia): por isso não têm rodapé nem beiral.
- Cada tipo de célula da grade é uma linha da legenda, então a legenda de um mapa de prédios é longa (a vitrine passa de cem); gere-a com um script a partir de retângulos e móveis, em vez de escrever à mão: `jogo/ferramentas/gera_vitrine.py` gera a vitrine e serve de modelo (`python3 jogo/ferramentas/gera_vitrine.py <saída>.txt`).
- Escolha consciente: todo móvel que barra deixa passar a vista e o tiro instantâneo, até geladeira, estante e carro parado; só a parede de 1,5 fecha a vista. Quem quiser um móvel alto que feche a vista acrescenta um `Objeto.alto` e o lê em `barraVista`.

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
Para prints: `--ef x <x> --ef y <y> --ef graus <graus>` põem o jogador (0 olha para +x; `TelaDoJogoNova.posicionar`). Tiro e câmera lenta não têm gancho: o tiro vai por `adb shell input tap` no botão e a cadeia de explosão se vê num `screenrecord`.
