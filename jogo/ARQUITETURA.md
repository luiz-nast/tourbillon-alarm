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
| `Objetos.kt` | `Objeto` (`BARRIL`), lista `OBJETOS`; `Veiculo` (`BUGGY`), lista `VEICULOS` |
| `Jogador.kt` | vida, posição, armas, melhorias |
| `DetectorDeMovimento.kt` | o detector da escada de bipes (a `Partida` o alimenta; `Estado.andando`; veículo conta 1/3) |
| `Render.kt` | o raycaster: escreve num `IntArray` a partir da `Partida` e do `Tema`, em faixas num `ExecutorService` que a tela entrega (o chamador roda a primeira); chão, teto, paredes (janela, telhado), sprites com sombra, partículas, arma e efeitos de tela; o render não aloca nada por quadro (o executor da tela aloca um nó de fila por faixa e por fase, ~300 bytes por quadro: `RenderTest` mede os dois); `resumoDasFases()` dá os ms por fase para o log |
| `Particulas.kt` | o bando fixo de partículas (gosma por bicho, faíscas de impacto, fogo): a `Partida` emite e anda com elas, o `Render` desenha |
| `Pintura.kt`, `Paredes.kt`, `Pisos.kt`, `SpritesDeBichos.kt`, `SpritesDeArmas.kt`, `SpritesDeObjetos.kt` | texturas e sprites gerados por código, uma classe por família. Parede e piso são **128 x 128 e têm de ladrilhar** (`Pintura.textura`, `suave`, `mancha`: tudo dá a volta); sprites são 64 x 64 (`Pintura.L`) ou maiores: o `Sprite` e a arma na mão medem o lado pelo tamanho do array; o `TexturasTest` falha se uma textura de parede ou piso não tiver 128 |
| `Piloto.kt` | o bot: `Piloto().entrada(partida): Entrada` |
| `Simulacao.kt` | `Simulacao.rodar(...)`: joga sem render e devolve `Metricas`; `Medidor` é o mesmo da tela |

`.../jogo/tela/` é a **tela** (usa Android): `TelaDoJogoNova` (a `SurfaceView`, o laço, o toque, o HUD mínimo) e `Sons` (AudioTrack).
`jogo/src/main/resources/mapas/` tem os mapas (`<id>.txt`) e o `indice.txt`.

## Como acrescentar (uma linha numa lista, sem mexer na `Partida`)
- **Bicho:** um `TipoDeBicho` em `Bichos.kt` (herde e troque `passo` ou `golpe` para tiro, salto, explosão); o sprite em `SpritesDeBichos.todas` (o mesmo id); ponha-o em `Tema.bichos` do tema onde mora. Para atirar, o `golpe` faz `p.projeteis += Projetil(..., doBicho = true, sprite = "id")`: ele fere só o jogador. Para o aviso visível (garras, brilho), sobrescreva `sprite(bicho)`.
- **Arma:** uma `Arma` em `Armas.kt` + o nome na lista `ARMAS` (o altar 1 ou 3 a sorteia); o sprite da mão em `SpritesDeArmas.todas`. `velocidadeProjetil > 0` voa, `area > 0` explode, `municao >= 0` gasta. Um jeito de atirar diferente (leque, perfurar, corrente): herde `Arma` e sobrescreva `disparar(partida, dano)` e chame `partida.acertar(alvo)` para cada alvo atingido (as faíscas saem nele).
- **Melhoria:** `Melhoria(id, nome, custo) { jogador -> ... }` em `Arma.melhorias` (a primeira carta do altar) ou em `MELHORIAS_GERAIS` (a segunda). O que ela muda mora no `Jogador`.
- **Objeto:** `Objeto("id")` em `Objetos.kt` (sobrescreva `aoQuebrar`) + a linha em `OBJETOS` + o sprite em `SpritesDeObjetos.todas`. No mapa, `objeto=<id>` na legenda.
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
Extras: `--es mapa <id>`, `--ei meta N` (padrão 70), `--es dificuldade EASY|NORMAL|HARD`, `--ez piloto true`, `--ei segundos N` (fecha sozinho), `--es em x,y,angulo` (onde nasce) e `--es cena vidro|flash|impacto|dano|gosma` (uma cena parada no quadro certo para o print: atira ou leva dano e congela, pelo gancho `TelaDoJogoNova.roteiro`).
