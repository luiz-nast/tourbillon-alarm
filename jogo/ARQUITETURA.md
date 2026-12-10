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
| `Armas.kt`, `Melhorias.kt` | as 8 armas (`Arma` e as subclasses `Morteiro`, `Raio`, `LancaChamas`), lista `ARMAS`; `Melhoria`, `MELHORIAS_GERAIS`, `Progressao` (altares e cartas) |
| `Efeitos.kt` | `Bando` de `Efeito` (desenho de chama, brasa, relâmpago, traço: um bando fixo e pré-alocado em `Partida.efeitos`; explosão e faísca de acerto são das `Particulas` do motor), `Estados` (fogo e atordoamento; `Partida.estados`) e `Efeitos` (quem solta o quê) |
| `Objetos.kt` | `Objeto` (vida, barra, toca), `BARRIL`, lista `OBJETOS`; `Veiculo` (`BUGGY`), lista `VEICULOS` |
| `Moveis.kt`, `SpritesDeMoveis.kt`, `Predios.kt` | os móveis (lista `MOVEIS`) e seus sprites; as fachadas, portas, paredes internas, pisos e forros dos prédios |
| `Jogador.kt` | vida, posição, armas, melhorias |
| `DetectorDeMovimento.kt` | o detector da escada de bipes (a `Partida` o alimenta; `Estado.andando`; veículo conta 1/3) |
| `Render.kt` | o raycaster: escreve num `IntArray` a partir da `Partida` e do `Tema`, em faixas num `ExecutorService` que a tela entrega (o chamador roda a primeira); chão, teto, paredes (janela, telhado), sprites com sombra, partículas, arma e efeitos de tela; o render não aloca nada por quadro (o executor da tela aloca um nó de fila por faixa e por fase, ~300 bytes por quadro: `RenderTest` mede os dois); `resumoDasFases()` dá os ms por fase para o log |
| `Particulas.kt` | o bando fixo de partículas (gosma por bicho, faíscas de impacto, fogo): a `Partida` emite e anda com elas, o `Render` desenha |
| `Pintura.kt`, `Paredes.kt`, `Pisos.kt`, `SpritesDeBichos.kt`, `SpritesDeArmas.kt`, `SpritesDeObjetos.kt` | texturas e sprites gerados por código, uma classe por família. Parede e piso são **128 x 128 e têm de ladrilhar** (`Pintura.textura`, `suave`, `mancha`: tudo dá a volta); sprites são 64 x 64 (`Pintura.L`) ou maiores: o `Sprite` e a arma na mão medem o lado pelo tamanho do array; o `TexturasTest` falha se uma textura de parede ou piso não tiver 128 |
| `Pincel.kt`, `DesenhosDeBichos.kt` | o pincel de pixel art (forma com luz em degraus, contorno escuro por dentro) e o desenho de cada bicho por `Pose` (andar, aviso, golpe); `SpritesDeBichos` guarda a lista, a `Paleta` (a pele por tema), a dor, a aura do elite e a queda |
| `Piloto.kt` | o bot: `Piloto().entrada(partida): Entrada` |
| `Simulacao.kt` | `Simulacao.rodar(...)`: joga sem render e devolve `Metricas`; `Medidor` é o mesmo da tela |

`.../jogo/tela/` é a **tela** (usa Android): `TelaDoJogoNova` (a `SurfaceView`, o laço, o toque, o HUD mínimo), `ArmaNaTela` (a arma na mão em resolução cheia, pela `SpritesDeArmas.pose`, o jato de fogo do Lança-chamas e o arco do Raio, projetado com `Render.paraTela` a partir de `partida.efeitos.relampago`) e `Sons` (AudioTrack).
`jogo/src/main/resources/mapas/` tem os mapas (`<id>.txt`) e o `indice.txt`.

## Como acrescentar (uma linha numa lista, sem mexer na `Partida`)
- **Bicho:** um `TipoDeBicho` em `Bichos.kt` (herde e troque `andar`, `golpe`, `recuar`, `danoRecebido` ou `aoMorrer`; `andarDeLonge` e `atirar` servem a quem ataca de longe, `Flanco.avancar` e `Flanco.recuar` a quem anda); o desenho em `DesenhosDeBichos` (uma função que recebe a `Paleta` e pinta uma `Pose`) e a linha em `SpritesDeBichos.todas` (o mesmo id); ponha-o em `Tema.bichos` do tema onde mora. Para atirar, o `golpe` faz `atirar(b, p, "id-do-sprite", velocidade)`: o projétil fere só o jogador, e o sprite dele entra em `SpritesDeBichos.projeteis`. O bicho oculto (`Bicho.oculto`) não é desenhado; o elite nasce em `Partida.encontros` (1 em 12, 1 em 6 no HARD); um encontro sorteia no máximo 2 tipos, e um tipo que ainda não apareceu vem sozinho (a regra do GDD vale para os tipos do tema; qual é o "novo" de cada mapa é das fatias de mapa). `Partida.matar(b, contar = false)` derruba sem pontuar nem soltar loot (a Bolha que estoura sozinha).
- **Pele de tema (chefe ou qualquer bicho):** uma linha nova em `SpritesDeBichos.todas` com outro id e o mesmo desenho com outra `Paleta` (`"chefe-lava" to Quadros(1.9, 2.1, DesenhosDeBichos.chefe(Paleta(...)))`), e `Chefe("chefe-lava")` no `Tema.chefe`. A regra é a mesma; só a cor muda.
- **Ver um bicho no emulador:** `adb -s emulator-5554 shell am start -n com.implacavel.jogoteste/.AtividadeTeste --es bicho casco --es dificuldade EASY` (só nasce esse tipo, já com `--ei n N` na frente, padrão 3, o primeiro a `--ei dist N` células, padrão 7, e `--ei lado N` células de lado (fora da mira, para o auto-fire do EASY não os matar); `--ez elite true` faz o último elite, `--ez aviso true` já os põe em aviso e `--ef congelar S` para o jogo quando o primeiro bicho chega a S segundos de idade, com a última imagem na tela).
- **Arma:** uma `Arma` em `Armas.kt` + o nome em `ARMAS`; a arte da mão em `SpritesDeArmas.receitas` (de lado, em (s, h): s do cano para trás, h para cima; `ancora` põe o pulso; e a boca do cano em `bocas`). O auto-fire só atira com alvo dentro do `alcanceCom`. A `Arma` padrão atira instantâneo: `leque`, `abertura`, `desvio`, `furos` (quantos alvos fura), `alcance`, `rastro`; `velocidadeProjetil > 0` voa, `area > 0` explode, `municao >= 0` gasta (o valor é o cheio). Um jeito diferente herda e troca `disparar` (exemplos: `Morteiro` em arco com `Projetil.voo`, `Raio` em corrente, `LancaChamas` em cone com fogo via `partida.estados.queimar`; `estados.atordoar` para parar um bicho: o chefe é imune e quem acorda fica 1 s imune). As melhorias de uma arma usam `melhoria("arma", "id", nome, custo, "efeito" to valor)`: soma em `jogador.extra("arma.efeito")`, que a arma lê (`leque`, `furos`, `alcance`, `dano`, `cadencia`, `empurra`, `prende`, `saltos`, `atordoa`, `napalm`, `estilhacos`, `ricochete`, `parede`). As melhorias do GDD: Metralha ricocheteia (a bala segue para o bicho mais perto do ponto onde acabou), Arpão passa uma parede fina (`distanciaParede(..., furar)`), Morteiro fragmenta (4 estilhaços em arco curto na explosão). Duas escolhas do GDD mudaram de forma, de propósito: a "poça de fogo" do Morteiro é o napalm (queima quem a explosão pega, sem poça no chão) e o "sem superaquecer" da Metralha é a cadência, porque o jogo não tem calor. A granada do jogador não o fere (`explodir(..., doJogador = false)`); o barril fere. O "Glass cannon" é +25% de dano, com o resto fracionário levado ao tiro seguinte (`Jogador.danoDoTiro`).
- **Munição:** a morte solta `Item(MUNICAO, arma)` da arma na mão (com a Pistola na mão, da arma com menos munição); o item voa até `jogador.ima` e enche até o cheio; ao zerar, a mão volta à Pistola (`jogador.anterior` guarda a que saiu). `trocarArma()` alterna as duas últimas (pula arma sem munição; `escolherArma` também a recusa), `escolherArma(id)` pega pelo id, `receber(arma)` dá e põe na mão; toda troca leva 0,3 s (`TEMPO_DA_TROCA`) sem atirar, e a pose (`SpritesDeArmas.pose`) desce uma e sobe a outra.
- **Altares** (`Progressao`): nas frações 14/20/40/60/80% de N, sempre crescentes (N=10: mortes 2,3,4,6,8; N=70: 10,14,28,42,56; N=1000: 140,200,400,600,800). **Decisão:** o altar extra de 14% faz a 2ª arma chegar na morte 10 da partida de 70 (em vez de mexer no 1º altar de 20%). Os de índice 0, 2 e 4 dão arma (o 0 sorteia as de `tier` 1, os outros as de `tier` 2); o 1 e o 3 dão duas cartas (uma da arma na mão, uma geral), e uma das duas sempre tem custo escrito.
- **Melhoria:** `Melhoria(id, nome, custo) { jogador -> ... }` em `Arma.melhorias` (a primeira carta do altar) ou em `MELHORIAS_GERAIS` (a segunda). O que ela muda mora no `Jogador`.
- **Objeto:** `Objeto(id, vida, barra, toca)` em `OBJETOS` (Objetos.kt) ou, se for móvel, em `MOVEIS` (Moveis.kt; `objetoDe(id)` acha nos dois) + o sprite em `SpritesDeMoveis.todas` (ou `SpritesDeObjetos.todas`) pelo mesmo id. No mapa, `objeto=<id>` na legenda. `vida` 0 é cenário (não leva tiro); acima disso quebra: `Caixote` solta item e poeira, `Explosivo` explode (`Partida.explosao`: bola de fogo já e dano 0,12 s depois, então a cadeia de barris, bombas e carros corre de um em um). `barra` bloqueia o corpo e o tiro lento do jogador e dos bichos, **nunca a vista nem o tiro instantâneo** (cobertura: a mesa e o balcão); o `Mapa` já trata a célula como não passável, então bichos e piloto contornam. `toca` roda `aoTocar` quando o jogador chega a 0,9 célula (o `altar-extra`: vida cheia e a escolha de duas melhorias). Chama e poeira de cenário saem de `partida.efeitos.soltar(quadros, ...)`, o mesmo `Bando` das armas.
- **Veículo:** `Veiculo` + a linha em `VEICULOS` + o sprite (mesmo id); o mapa o põe com `objeto=<id>`.
- **Regra de tema:** uma `class : RegraDoTema` em `Tema.kt` (o gancho `passo(partida, dt)` roda antes de andar; a `Partida` cria uma instância por partida, então o estado da regra vive nela; lê `Celula.esconde/danoPorSegundo/escorrega/prende`); ponha o construtor (`::MinhaRegra`) em `Tema.regras`. A `RegraDaLava` é o exemplo. A regra não mexe no núcleo: ela **liga campos da `Partida`** que o núcleo já lê, e que voltam ao padrão antes de cada passo das regras: `escondido` (bicho não persegue nem avisa: moita), `visibilidade` (1 = normal; menos que 1 aproxima névoa e escurece no `Render`: nevasca, tempestade) e `multChao` (multiplica a velocidade do jogador: moita lenta, areia, 0 prende). Gelo com inércia pede um estado de velocidade na própria regra, que empurra o jogador a cada passo (um `deslizar` na `Partida` que respeite `bloqueia`, se faltar, é da fatia da Geleira).
- **Tema:** uma linha em `TEMAS` (céu, névoa, luz, som, bichos, chefe, regras).
- **Textura:** uma linha em `Paredes.todas` ou `Pisos.todas` (128 x 128, ladrilhando: o `TexturasTest` confere); o nome vai na legenda do mapa. Hoje: paredes `pedra`, `tijolo`, `madeira`, `concreto`, `porta`, `telha`; pisos `grama`, `terra`, `caminho`, `lava`, `asfalto`, `faixa` e `faixa-h` (asfalto com faixa tracejada vertical e horizontal), `zebra`, `calcada`, `assoalho` (piso de casa), `azulejo`, `forro` (teto).
- **Céu do tema:** `Tema(..., ceuProprio = { x, y -> argb })`: uma função dos pixels do panorama de 512 x 128 (y = 0 é o zênite, o fim é o horizonte, x dá a volta). Sem ele vale o degradê com nuvens. Aurora, vulcão e deserto entram por aqui.
- **Pedidos ao render (a `Partida` expõe):** `tremer(forca)` (0..1; a tela treme e o tremor passa sozinho; explosão perto e tiro com dano >= 3 já pedem), `dor` (0..1, o vermelho nas bordas; `ferir` acende), `cameraLenta(segundos, escala)` e `escalaDeTempo` (o mundo anda mais devagar; o detector e o tempo de voltar seguem reais; a morte do chefe já pede 0,5 s a 30%), `particulas` (`gosma`, `faisca`, `fogo`; a cor da gosma é o corpo do bicho com o matiz girado e a saturação no máximo: `Particulas.corDoBicho`). O flash do cano é `desdeOTiro < 50 ms`.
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
`escorrega`, `prende`, `quebravel`, `objeto=<id>`, `teto=<piso>`, `telhado=<parede>`, `janela`. Altura 1.5 fecha a vista; as mais baixas deixam ver o que está atrás.
`teto=<textura>` (um nome de **piso**, de preferência `forro`) põe teto sobre a célula, na altura das paredes de 1,5: dentro de casa vê-se o teto, onde não há, o céu. `telhado=<textura>` (um nome de **parede**, `telha`) pinta o topo da parede (25% da altura, com a sombra do beiral) **visto de fora**, decidido por face: só aparece quando o raio chega à parede vindo de uma célula sem `teto`. `janela` é uma parede de altura 1,5 com uma faixa de vidro no meio (de 30% a 72% da altura): o vidro é azulado, deixa ver (o bicho atrás aparece), não barra a vista nem o tiro instantâneo, mas barra o corpo; o tiro (instantâneo, que atravessa e quebra o vidro quando nenhum alvo o toma antes, ou projétil) a quebra de vez (`partida.vidroQuebrado`, evento `VIDRO`, cacos): a verga, o peitoril e a moldura ficam, a célula segue barrando o corpo, e a vista e o projétil passam sem a tinta azul. Cada célula de janela tem uma moldura nas bordas e no meio: emende várias para uma janela larga.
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
Extras: `--es mapa <id>`, `--ei meta N` (padrão 70), `--es dificuldade EASY|NORMAL|HARD`, `--ez piloto true`, `--ei segundos N` (fecha sozinho), `--es em x,y,angulo` (onde nasce), `--es cena vidro|flash|impacto|dano|gosma` (uma cena parada no quadro certo para o print: atira ou leva dano e congela, pelo gancho `TelaDoJogoNova.roteiro`), `--es bicho <id>` (ver abaixo), `--es arma <id>` (começa com ela na mão), `--ez atirar true` (segura o tiro), `--ei congelarTiro MS` (congela o jogo MS depois do 1º tiro) e `--ez alvos true` (4 bichos parados à frente).

`:jogoteste`: `TelaDoJogoNova.pedir(f)` põe um pedido na fila da partida; `entradaDeTeste` e `congelado` são os ganchos de teste; `cercar`, `--es arma` e `--ei congelar` vivem na `AtividadeTeste`.
