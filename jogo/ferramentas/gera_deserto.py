"""Gera mapas/deserto.txt (160 x 160): lugares, estradas, mesas de rocha e adereços viram a grade e a legenda (uma linha por tipo de célula).
Uso: python3 jogo/ferramentas/gera_deserto.py jogo/src/main/resources/mapas/deserto.txt [previa.png]
Confere no fim que tudo que é andável se alcança a partir do nascer, que o circuito é livre e que cada objeto tem acesso.
O desenho (norte em cima): o oásis a noroeste, a pirâmide quebrada com o farol ao norte, as ruínas do templo e o mercado de tendas
a leste, a vila de adobe a sudeste, o posto abandonado ao sul, o cânion a sudoeste e o cemitério de ossos gigantes a oeste. O circuito
é a estrada que liga os oito, no sentido horário; trilhas de areia cruzam o miolo aberto (o campo do buggy)."""
import math
import random
import struct
import sys
import zlib

W = H = 160
R = random.Random(2026)


def novo(piso='duna'):
    return dict(piso=piso, parede=None, altura=1.5, flags=frozenset(), objeto=None, teto=None, telhado=None)


g = [[novo() for _ in range(W)] for _ in range(H)]
reservado = [[False] * W for _ in range(H)]  # onde os adereços soltos não entram
protegido = set()  # células que a checagem de alcance não pode tapar (o altar escondido)


def dentro(x, y): return 0 <= x < W and 0 <= y < H


def c(x, y): return g[y][x]


def nz(x, y, sal=0):
    h = (x * 374761393 + y * 668265263 + sal * 1274126177) & 0xFFFFFFFF
    h = ((h ^ (h >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((h ^ (h >> 16)) & 0xFFFF) / 65535.0


def sn(x, y, passo, sal=0):
    """Ruído suave 0..1 (interpolação entre pontos de uma grade de [passo] células)."""
    gx, gy = x / passo, y / passo
    x0, y0 = math.floor(gx), math.floor(gy)
    fx, fy = gx - x0, gy - y0
    fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
    a, b = nz(x0, y0, sal), nz(x0 + 1, y0, sal)
    d, e = nz(x0, y0 + 1, sal), nz(x0 + 1, y0 + 1, sal)
    return (a * (1 - fx) + b * fx) * (1 - fy) + (d * (1 - fx) + e * fx) * fy


def piso(x0, y0, x1, y1, p, teto=None):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            if dentro(x, y):
                c(x, y)['piso'] = p
                if teto: c(x, y)['teto'] = teto


def reservar(x0, y0, x1, y1):
    for y in range(max(0, y0), min(H - 1, y1) + 1):
        for x in range(max(0, x0), min(W - 1, x1) + 1): reservado[y][x] = True


def parede(x, y, tex, altura=1.5, flags=(), telhado=None, p=None):
    if not dentro(x, y): return
    k = c(x, y)
    k.update(parede=tex, altura=altura, flags=frozenset(flags), objeto=None, telhado=telhado)
    if p: k['piso'] = p


def limpar(x0, y0, x1, y1, p=None):
    """Tira parede e objeto de um retângulo (e põe o piso [p], se vier)."""
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            if dentro(x, y):
                k = c(x, y)
                k.update(parede=None, altura=1.5, flags=frozenset(), objeto=None, telhado=None)
                if p: k['piso'] = p


def moldura(x0, y0, x1, y1, tex, altura=1.5, telhado=None):
    for x in range(x0, x1 + 1): parede(x, y0, tex, altura, telhado=telhado); parede(x, y1, tex, altura, telhado=telhado)
    for y in range(y0, y1 + 1): parede(x0, y, tex, altura, telhado=telhado); parede(x1, y, tex, altura, telhado=telhado)


def obj(x, y, o):
    k = c(x, y)
    assert k['parede'] is None and k['objeto'] is None, (x, y, o, k)
    k['objeto'] = o


def porta(x, y, tex, p):
    c(x, y).update(parede=tex, altura=1.5, flags=frozenset(['porta']), piso=p, objeto=None)


def janela(x, y, tex='adobe'):
    k = c(x, y)
    k.update(parede=tex, altura=1.5, flags=frozenset(['janela']), objeto=None)


def blob(cx, cy, rx, ry, f, wob=0.3, sal=0, passo=6):
    for y in range(int(cy - ry * 1.5) - 1, int(cy + ry * 1.5) + 2):
        for x in range(int(cx - rx * 1.5) - 1, int(cx + rx * 1.5) + 2):
            if not dentro(x, y): continue
            d = math.hypot((x - cx) / rx, (y - cy) / ry)
            if d < 1 + wob * (sn(x, y, passo, sal) - 0.5) * 2: f(x, y, d)


def linha(pontos, largura, p, so_areia=False):
    """Pinta [p] numa polilinha de eixos paralelos, [largura] células (o centro cai na célula do ponto)."""
    a = largura // 2
    b = largura - a - 1
    for (x0, y0), (x1, y1) in zip(pontos, pontos[1:]):
        for y in range(min(y0, y1) - a, max(y0, y1) + b + 1):
            for x in range(min(x0, x1) - a, max(x0, x1) + b + 1):
                if dentro(x, y) and c(x, y)['parede'] is None: c(x, y)['piso'] = p


def sala(x0, y0, x1, y1, tex, p, teto, telhado, portas=(), janelas=(), tex_porta='porta-casa', tex_janela=None):
    """Um cômodo: parede em volta, piso e teto dentro, portas e janelas (células da parede)."""
    for y in range(y0 + 1, y1):
        for x in range(x0 + 1, x1):
            k = c(x, y)
            k.update(piso=p, teto=teto, parede=None, objeto=None)
    moldura(x0, y0, x1, y1, tex, telhado=telhado)
    for (x, y) in portas: porta(x, y, tex_porta, p)
    for (x, y) in janelas: janela(x, y, tex_janela or tex)
    reservar(x0, y0, x1, y1)


def interna(x0, y0, x1, y1, tex, portas=(), p=None, tex_porta='porta-interna'):
    """Uma parede interna de [x0, y0] a [x1, y1] com portas (células) no meio."""
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1): parede(x, y, tex, telhado=None)
    for (x, y) in portas: porta(x, y, tex_porta, p or c(x, y)['piso'])


# ---------------------------------------------------------------- terreno base
for y in range(H):
    for x in range(W):
        n = sn(x, y, 11, 1)
        if n > 0.62: c(x, y)['piso'] = 'areia-clara'
        elif sn(x, y, 7, 2) > 0.7 and n < 0.4: c(x, y)['piso'] = 'cascalho'

# a borda: penhascos de arenito, mais fundos onde o ruído manda
for y in range(H):
    for x in range(W):
        d = min(x, y, W - 1 - x, H - 1 - y)
        if d < 3 + 4 * sn(x, y, 7, 3):
            parede(x, y, 'arenito', 1.5 if d < 3 or sn(x, y, 3, 4) > 0.3 else 1.0, p='duna')

# ---------------------------------------------------------------- as mesas de rocha (cobertura e rotas) do miolo aberto
MESAS = [(58, 70, 6, 4), (66, 98, 5, 6), (92, 74, 8, 4), (98, 102, 6, 5), (52, 110, 5, 4), (74, 112, 4, 6), (111, 88, 4, 5),
         (110, 26, 7, 5), (60, 24, 6, 4), (146, 34, 5, 6), (150, 92, 4, 7), (96, 122, 5, 4), (88, 56, 4, 3), (16, 64, 4, 5), (148, 126, 5, 5), (20, 110, 3, 5)]
for i, (cx, cy, rx, ry) in enumerate(MESAS):
    def rocha(x, y, d, i=i):
        if c(x, y)['parede'] is None:
            alta = d < 0.62 or sn(x, y, 3, 5 + i) > 0.55
            parede(x, y, 'arenito', 1.5 if alta else 1.0, p='duna')
    blob(cx, cy, rx, ry, rocha, wob=0.35, sal=10 + i)
    reservar(cx - rx - 2, cy - ry - 2, cx + rx + 2, cy + ry + 2)

# ---------------------------------------------------------------- as estradas (o circuito) e as trilhas
CIRCUITO = [(36, 52), (80, 52), (106, 52), (106, 62), (132, 62), (132, 122), (122, 122), (122, 140), (70, 140), (60, 140), (60, 132),
            (42, 132), (42, 146), (28, 146), (28, 56), (36, 56)]
TRILHAS = [
    [(80, 53), (80, 100), (84, 100), (84, 129)],        # da praça da pirâmide ao posto, pelo miolo
    [(45, 92), (100, 92), (100, 105), (116, 105)],      # do cemitério ao mercado, cruzando a anterior
    [(46, 31), (72, 31)],                               # do oásis à porta oeste da pirâmide
    [(132, 48), (132, 42), (96, 42), (96, 29), (89, 29)],  # das ruínas à fenda leste da pirâmide
]
for pts in TRILHAS: linha(pts, 2, 'estrada')
linha(CIRCUITO + [CIRCUITO[0]], 3, 'estrada')
for pts in TRILHAS + [CIRCUITO + [CIRCUITO[0]]]:
    for (x0, y0), (x1, y1) in zip(pts, pts[1:]): reservar(min(x0, x1) - 3, min(y0, y1) - 3, max(x0, x1) + 3, max(y0, y1) + 3)

# ---------------------------------------------------------------- 1. o oásis
OX, OY = 30, 44
def grama(x, y, d):
    if c(x, y)['parede'] is None: c(x, y)['piso'] = 'grama' if sn(x, y, 2, 20) > max(0.0, (d - 0.5) * 2) and sn(x, y, 4, 25) < 0.8 else 'areia-clara'   # a borda se mistura com a areia, e manchas secas no meio
blob(OX, OY, 16, 12, grama, wob=0.25, sal=20)
blob(OX - 2, OY - 1, 9, 6, lambda x, y, d: c(x, y).update(piso='agua-rasa'), wob=0.35, sal=21)
blob(OX - 2, OY - 1, 6, 3.6, lambda x, y, d: c(x, y).update(piso='agua'), wob=0.3, sal=22)
for y in range(H):  # o anel de rocha em volta, com três vãos
    for x in range(W):
        r = math.hypot((x - OX) / 20, (y - OY) / 16)
        if 1.0 <= r <= 1.0 + 0.28 + 0.12 * sn(x, y, 4, 23) and c(x, y)['parede'] is None:
            parede(x, y, 'arenito', 1.5 if sn(x, y, 3, 24) > 0.35 else 1.0, p='duna')
limpar(44, 50, 62, 54); linha([(44, 52), (62, 52)], 3, 'estrada')       # leste: a estrada
limpar(26, 54, 30, 70); linha([(28, 54), (28, 70)], 3, 'estrada')       # sul: a estrada
limpar(42, 29, 56, 33); linha([(42, 31), (56, 31)], 2, 'estrada')       # nordeste: a trilha da pirâmide
reservar(OX - 22, OY - 18, OX + 22, OY + 18)
for k in range(15):  # palmeiras em volta da água
    a = k / 15 * 2 * math.pi + R.random() * 0.3
    x, y = round(OX - 2 + 12.5 * math.cos(a)), round(OY - 1 + 8.5 * math.sin(a))
    if dentro(x, y) and c(x, y)['parede'] is None and c(x, y)['objeto'] is None and c(x, y)['piso'] in ('grama', 'areia-clara', 'duna'): obj(x, y, 'palmeira')
for (x, y) in [(26, 36), (31, 37), (36, 40), (22, 47), (34, 49), (20, 41)]:  # moitas junto da água
    for dx, dy in [(0, 0), (1, 0), (0, 1)]:
        if c(x + dx, y + dy)['parede'] is None and c(x + dx, y + dy)['objeto'] is None and c(x + dx, y + dy)['piso'] in ('grama', 'areia-clara'): obj(x + dx, y + dy, 'arbusto')
for (x, y, o) in [(38, 49, 'tenda-ocre'), (40, 46, 'jarro'), (39, 52, 'jarro'), (41, 49, 'caixa'), (24, 50, 'pedra'), (36, 35, 'pedra'), (18, 44, 'pedra'), (33, 48, 'ossada')]:
    if c(x, y)['parede'] is None and c(x, y)['objeto'] is None and c(x, y)['piso'] != 'estrada': obj(x, y, o)

# ---------------------------------------------------------------- 2. a pirâmide quebrada com o farol (o marco)
PX, PY = 80, 30
# a praça pavimentada na frente da fenda sul, com colunas e estátuas
piso(77, 39, 83, 52, 'laje-templo'); piso(73, 39, 87, 41, 'laje-templo'); piso(75, 42, 85, 43, 'laje-templo')
for y in (44, 47, 50):
    for x in (76, 84): parede(x, y, 'coluna', p='laje-templo')
for (x, y, o) in [(78, 40, 'estatua'), (82, 40, 'estatua'), (73, 44, 'coluna-quebrada'), (87, 46, 'coluna-quebrada'), (72, 49, 'coluna-quebrada'), (88, 42, 'coluna-quebrada'),
                  (74, 55, 'pedra'), (90, 50, 'cacto'), (70, 44, 'cacto'), (91, 38, 'pedra'), (70, 36, 'ossada')]:
    if c(x, y)['parede'] is None and c(x, y)['objeto'] is None: obj(x, y, o)
for (x0, x1, alt) in [(72, 88, 2.0), (74, 86, 3.0), (76, 84, 4.0)]:  # os três degraus, de fora para dentro: a pirâmide sobe até 4 e se vê de longe
    d = (x0 - 72) // 2
    y0, y1 = 22 + d, 38 - d
    moldura(x0, y0, x1, y1, 'templo', alt); moldura(x0 + 1, y0 + 1, x1 - 1, y1 - 1, 'templo', alt)
for y in range(22, 39):  # o topo partido: pedaços do alto desabaram, um degrau mais baixo
    for x in range(72, 89):
        k = c(x, y)
        if k['parede'] == 'templo' and k['altura'] >= 3.0 and nz(x, y, 77) > 0.55: k['altura'] -= 1.0 if nz(x, y, 78) > 0.4 else 2.0
piso(78, 28, 82, 32, 'laje-templo'); piso(79, 33, 81, 38, 'laje-templo')
limpar(79, 33, 81, 38, 'laje-templo')            # a fenda sul, larga, por onde o chefe sai
limpar(72, 30, 77, 31, 'laje-templo')            # a porta oeste
limpar(83, 29, 88, 29, 'laje-templo')            # a fresta leste, de uma célula
for (x, y) in [(85, 22), (86, 22), (87, 22), (88, 22), (85, 23), (86, 23), (87, 23), (88, 23), (87, 24), (88, 24), (88, 25), (87, 25), (86, 24), (85, 24), (86, 25)]:
    limpar(x, y, x, y, 'duna')                  # o canto nordeste desabou
for (x, y) in [(86, 24), (87, 23), (88, 24), (85, 23)]: obj(x, y, 'bloco')
obj(80, 30, 'farol')
for (x, y, o) in [(78, 28, 'jarro'), (82, 32, 'caixa'), (82, 28, 'jarro'), (78, 32, 'ossada')]: obj(x, y, o)
reservar(66, 18, 94, 56)

# ---------------------------------------------------------------- 3. as ruínas do templo
RX0, RY0, RX1, RY1 = 118, 49, 146, 75
piso(RX0, RY0, RX1, RY1, 'laje-templo')
for y in range(RY0 + 1, RY1):
    for x in range(RX0 + 1, RX1):
        if sn(x, y, 3, 30) > 0.62: c(x, y)['piso'] = 'duna'
moldura(RX0, RY0, RX1, RY1, 'templo')
interna(130, RY0 + 1, 130, RY1 - 1, 'templo', p='laje-templo')         # entre o pátio e os salões
interna(131, 63, 145, 63, 'templo', p='laje-templo')                    # entre o salão e o santuário
interna(144, 64, 144, 74, 'templo', p='laje-templo')                    # o fundo do santuário
interna(145, 64, 145, 74, 'templo', p='laje-templo')
limpar(130, 61, 130, 63, 'laje-templo'); limpar(130, 70, 130, 71, 'laje-templo'); limpar(130, 52, 130, 53, 'laje-templo')   # portas do pátio
limpar(131, 63, 133, 63, 'laje-templo')                                 # o vão entre o salão e o santuário (o circuito passa)
limpar(RX0, 61, RX0, 63, 'estrada'); limpar(131, RY0, 133, RY0, 'estrada'); limpar(131, RY1, 133, RY1, 'estrada')   # os três portões
for k in range(RX0, RX1 + 1):   # o desgaste: pedaços de muro mais baixos
    for (x, y) in [(k, RY0), (k, RY1)] + [(RX0, k + (RY0 - RX0)), (RX1, k + (RY0 - RX0))]:
        if dentro(x, y) and RY0 <= y <= RY1 and c(x, y)['parede'] == 'templo' and nz(x, y, 31) > 0.72: c(x, y)['altura'] = 1.0 if nz(x, y, 32) > 0.4 else 0.5
for y in (52, 55, 58, 66, 69, 72):  # a colunata do pátio
    for x in (121, 127):
        parede(x, y, 'coluna', p='laje-templo')
for y in (52, 56, 60):  # o salão hipostilo
    for x in (135, 138, 141, 144 - 1):
        if (x, y) != (143, 60): parede(x, y, 'coluna', p='laje-templo')
for (x, y) in [(136, 67), (136, 71), (141, 67), (141, 71)]: parede(x, y, 'coluna', p='laje-templo')
c(144, 69).update(parede='rachada-templo', altura=1.5, flags=frozenset(['quebravel']))
c(145, 69).update(parede=None, piso='laje-templo', flags=frozenset(), objeto='altar-extra')
protegido.add((145, 69))
for (x, y, o) in [(120, 60, 'estatua'), (120, 64, 'estatua'), (132, 51, 'estatua'), (134, 74, 'estatua'), (129, 73, 'coluna-quebrada'), (124, 54, 'coluna-quebrada'), (125, 70, 'coluna-quebrada'),
                  (123, 66, 'bloco'), (126, 58, 'bloco'), (139, 54, 'bloco'), (142, 62, 'coluna-quebrada'), (138, 66, 'jarro'), (140, 73, 'jarro'), (133, 72, 'caixa'), (142, 72, 'jarro'),
                  (120, 70, 'cacto'), (122, 51, 'cacto'), (141, 52, 'pedra'), (136, 58, 'ossada'), (125, 64, 'ossada'), (131, 66, 'bloco')]:
    if c(x, y)['parede'] is None and c(x, y)['objeto'] is None: obj(x, y, o)
reservar(RX0 - 2, RY0 - 2, RX1 + 2, RY1 + 2)

# ---------------------------------------------------------------- 4. o mercado de tendas
MX0, MY0, MX1, MY1 = 116, 91, 148, 117
piso(129, 91, 135, 117, 'duna')
piso(130, 91, 134, 117, 'esteira')
piso(116, 100, 148, 102, 'duna'); piso(116, 108, 148, 110, 'duna')
TENDAS = [('tenda-vermelha', 118, 92, 126, 99, 'e'), ('tenda-azul', 118, 103, 126, 107, 'e'), ('tenda-ocre', 118, 111, 126, 116, 'e'),
          ('tenda-ocre', 138, 92, 146, 99, 'o'), ('tenda-vermelha', 138, 103, 146, 107, 'o'), ('tenda-azul', 138, 111, 146, 116, 'o')]
INTERIORES = [[('balcao-caixa', 120, 94), ('prateleira', 119, 98), ('caixa', 124, 94), ('barril', 124, 98), ('cadeira', 122, 97), ('jarro', 120, 96)],
              [('mesa', 121, 105), ('cadeira', 123, 105), ('caixa', 119, 104), ('jarro', 124, 106), ('prateleira', 119, 106)],
              [('banca', 120, 113), ('caixa', 124, 112), ('barril', 124, 115), ('jarro', 119, 115), ('prateleira', 121, 116 - 1)],
              [('estante', 140, 94), ('mesa', 143, 96), ('cadeira', 141, 98), ('caixa', 145, 94), ('jarro', 145, 98), ('barril', 140, 97)],
              [('cama', 141, 105), ('criado-mudo', 143, 104), ('caixa', 145, 106), ('jarro', 140, 104)],
              [('balcao-caixa', 142, 113), ('prateleira', 145, 114), ('barril', 140, 115), ('caixa', 144, 112), ('jarro', 141, 112)]]
for (tex, x0, y0, x1, y1, lado), itens in zip(TENDAS, INTERIORES):
    ym = (y0 + y1) // 2
    sala(x0, y0, x1, y1, tex, 'esteira', 'lona', None, portas=[(x1 if lado == 'e' else x0, ym), (x1 if lado == 'e' else x0, ym + 1)] if y1 - y0 > 4 else [(x1 if lado == 'e' else x0, ym)], tex_porta='porta-interna')
    for (o, x, y) in itens:
        if c(x, y)['parede'] is None and c(x, y)['objeto'] is None: obj(x, y, o)
for (x, y, o) in [(127, 93, 'banca'), (127, 99, 'tenda-vermelha'), (137, 97, 'banca'), (128, 105, 'banca'), (136, 98, 'tenda-azul'), (127, 112, 'banca'), (137, 116, 'banca'),
                  (130, 105, 'poco'), (134, 104, 'barril'), (135, 105, 'barril'), (134, 106, 'barril'), (129, 96, 'jarro'), (135, 112, 'jarro'), (129, 114, 'caixa'), (135, 94, 'caixa'),
                  (121, 101, 'jarro'), (143, 109, 'jarro'), (146, 101, 'caixa'), (118, 109, 'caixa'), (125, 109, 'ossada'), (147, 109, 'pedra'), (117, 101, 'cacto')]:
    if c(x, y)['parede'] is None and c(x, y)['objeto'] is None: obj(x, y, o)
reservar(MX0 - 2, MY0 - 2, MX1 + 2, MY1 + 2)

# ---------------------------------------------------------------- 5. a vila de adobe
VX0, VY0, VX1, VY1 = 104, 124, 140, 155
piso(VX0, VY0, VX1, VY1, 'duna')
piso(120, 125, 124, 154, 'estrada'); piso(105, 138, 139, 142, 'estrada')
moldura(VX0, VY0, VX1, VY1, 'adobe', 1.0, telhado=None)
limpar(121, VY0, 123, VY0, 'estrada'); limpar(VX0, 139, VX0, 141, 'estrada'); limpar(VX1, 139, VX1, 141, 'estrada')   # N, O e L
CAS = 'forro-madeira'
sala(106, 126, 116, 134, 'adobe', 'tabua', CAS, 'terraco', portas=[(109, 134)], janelas=[(108, 126), (114, 126), (106, 130), (116, 130)])
interna(111, 127, 111, 133, 'adobe', portas=[(111, 130)], p='tabua')
sala(126, 126, 136, 134, 'adobe', 'tabua', CAS, 'terraco', portas=[(129, 134)], janelas=[(128, 126), (134, 126), (126, 130), (136, 130)])
interna(131, 127, 131, 133, 'adobe', portas=[(131, 130)], p='tabua')
sala(106, 144, 114, 153, 'adobe', 'ceramica', CAS, 'terraco', portas=[(110, 144)], janelas=[(107, 144), (113, 144), (106, 149), (114, 149)])
sala(128, 144, 138, 153, 'adobe', 'tabua', CAS, 'terraco', portas=[(133, 144)], janelas=[(130, 144), (136, 144), (138, 149), (128, 149)])
sala(116, 144, 119, 150, 'adobe', 'terra', CAS, 'terraco', portas=[(119, 147)], janelas=[(116, 147)])
sala(125, 144, 127, 149, 'adobe', 'terra', CAS, 'terraco', portas=[(125, 146)])
# quintais cercados por muretas
for (x0, y0, x1, y1) in [(106, 136, 110, 137), (132, 136, 138, 137)]:
    for x in range(x0, x1 + 1): parede(x, y0, 'adobe', 0.5)
piso(112, 126, 115, 134, 'tapete'); piso(107, 127, 110, 133, 'ceramica'); piso(132, 127, 135, 133, 'tapete'); piso(127, 127, 130, 133, 'taco')
for (o, x, y) in [('fogao', 107, 127), ('balcao-cozinha', 108, 127), ('geladeira', 110, 127), ('mesa', 108, 131), ('cadeira', 107, 131), ('cadeira', 109, 131),
                  ('cama', 113, 128), ('criado-mudo', 115, 128), ('estante', 115, 133), ('planta', 112, 133),
                  ('sofa', 128, 128), ('mesa', 129, 131), ('cadeira', 128, 132), ('planta', 127, 133), ('cama', 133, 128), ('criado-mudo', 135, 128), ('estante', 135, 133), ('caixa', 132, 133),
                  ('balcao-caixa', 108, 146), ('prateleira', 112, 146), ('prateleira', 112, 150), ('prateleira', 108, 152), ('caixa', 113, 152), ('barril', 107, 152), ('jarro', 109, 150),
                  ('mesa', 131, 148), ('cadeira', 130, 149), ('cadeira', 132, 149), ('fogao', 136, 146), ('balcao-cozinha', 135, 146), ('geladeira', 137, 146), ('cama', 136, 152), ('criado-mudo', 134, 152), ('estante', 129, 152),
                  ('barril', 117, 149), ('caixa', 118, 145), ('jarro', 117, 146), ('caixa', 126, 148), ('jarro', 126, 145)]:
    if c(x, y)['parede'] is None and c(x, y)['objeto'] is None: obj(x, y, o)
for (x, y, o) in [(118, 136, 'poco'), (126, 137, 'palmeira'), (118, 130, 'cacto'), (126, 131, 'cacto'), (108, 139, 'jarro'), (137, 139, 'jarro'), (119, 154 - 2, 'cacto'), (124, 152, 'cacto'),
                  (112, 138, 'banca'), (128, 142, 'banca'), (115, 142, 'caixa'), (129, 138, 'caixa'), (121, 146, 'barril'), (123, 150, 'jarro'), (110, 141, 'ossada'), (136, 141, 'pedra'),
                  (107, 137, 'palmeira'), (138, 137, 'palmeira'), (120, 127, 'jarro'), (124, 127, 'jarro')]:
    if c(x, y)['parede'] is None and c(x, y)['objeto'] is None and c(x, y)['piso'] in ('duna', 'estrada'): obj(x, y, o)
reservar(VX0 - 2, VY0 - 2, VX1 + 2, VY1 + 2)

# ---------------------------------------------------------------- 6. o posto abandonado
SX0, SY0, SX1, SY1 = 70, 128, 98, 153
piso(SX0, SY0, SX1, SY1, 'laje-posto')
for y in range(SY0, SY1 + 1):
    for x in range(SX0, SX1 + 1):
        if sn(x, y, 3, 40) > 0.6: c(x, y)['piso'] = 'duna'
moldura(SX0, SY0, SX1, SY1, 'chapa', 1.0)
for (x, y) in [(x, y) for x in range(SX0, SX1 + 1) for y in (SY0, SY1)] + [(x, y) for y in range(SY0, SY1 + 1) for x in (SX0, SX1)]:
    if c(x, y)['parede'] and nz(x, y, 41) > 0.78: limpar(x, y, x, y, 'duna')    # a cerca caída em pedaços
limpar(SX1, 138, SX1, 141, 'estrada'); limpar(SX0, 138, SX0, 141, 'estrada'); limpar(83, SY0, 85, SY0, 'estrada')   # os portões: leste, oeste e norte
sala(74, 143, 84, 151, 'posto', 'mercado-piso', 'forro-gesso', 'concreto', portas=[(79, 143)], janelas=[(76, 143), (82, 143), (74, 147), (84, 147)], tex_porta='porta-vidro')
interna(80, 144, 80, 150, 'concreto', portas=[(80, 147)], p='mercado-piso')
piso(86, 131, 96, 137, 'laje-posto', 'forro-luz')
for (x, y, o) in [(86, 131, 'poste'), (96, 131, 'poste'), (86, 137, 'poste'), (96, 137, 'poste'), (88, 134, 'bomba'), (91, 134, 'bomba'), (94, 134, 'bomba'),
                  (76, 145, 'balcao-caixa'), (77, 145, 'balcao-caixa'), (82, 146, 'prateleira'), (82, 148, 'prateleira'), (76, 150, 'prateleira'), (78, 150, 'prateleira'), (75, 147, 'geladeira'),
                  (82, 150, 'caixa'), (83, 145, 'caixa'), (83, 149, 'barril'), (82, 144, 'barril'), (83, 151 - 1, 'barril'),
                  (89, 148, 'carro-parado-amarelo'), (93, 150, 'carro-parado-azul'), (73, 134, 'carro-parado'), (87, 145, 'barril'), (88, 146, 'barril'), (87, 147, 'caixa'),
                  (97, 130, 'letreiro'), (72, 131, 'cacto'), (97, 152, 'cacto'), (95, 144, 'ossada'), (76, 130, 'pedra'), (92, 142, 'lixeira'), (74, 138, 'jarro')]:
    if c(x, y)['parede'] is None and c(x, y)['objeto'] is None: obj(x, y, o)
reservar(SX0 - 2, SY0 - 2, SX1 + 2, SY1 + 2)

# ---------------------------------------------------------------- 7. o cânion
CORREDOR = [(70, 140), (60, 140), (60, 132), (42, 132), (42, 146), (28, 146), (28, 121)]
def jit(a, b, sal): return round(sn(a, b, 4, sal) * 3)
for y in range(121, 154):
    for x in range(20, 69):
        if 20 + jit(y, 0, 50) <= x <= 68 - jit(y, 1, 51) and 121 + jit(x, 2, 52) <= y <= 154 - jit(x, 3, 53):
            parede(x, y, 'arenito-escuro', 1.5, p='cascalho')
limpar(69, 137, 72, 142, 'cascalho')
for (x0, y0), (x1, y1) in zip(CORREDOR, CORREDOR[1:]):
    limpar(min(x0, x1) - 3, min(y0, y1) - 3, max(x0, x1) + 2, max(y0, y1) + 2, 'cascalho')
for (x, y) in CORREDOR[1:-1]:
    blob(x, y, 4.5, 4.5, lambda a, b, d: limpar(a, b, a, b, 'cascalho'), wob=0.2, sal=54)    # os cotovelos se alargam
limpar(50, 120, 51, 131, 'cascalho')   # a fenda do norte (a terceira entrada)
linha([(70, 140), (60, 140), (60, 132), (42, 132), (42, 146), (28, 146), (28, 121)], 2, 'estrada')
for (x, y) in [(48, 133), (56, 134), (44, 138), (60, 136), (36, 146), (31, 144), (40, 130), (62, 132), (50, 125), (28, 130), (30, 138), (58, 139), (43, 143), (33, 148)]:
    if c(x, y)['parede'] is None and c(x, y)['objeto'] is None and c(x, y)['piso'] != 'estrada': obj(x, y, 'pedra')
for (x, y, alt) in [(48, 130, 3.0), (49, 130, 3.0), (52, 135, 2.0), (53, 135, 3.0), (46, 148, 2.0), (34, 144, 3.0), (35, 144, 2.0), (30, 130, 2.0), (26, 128, 3.0)]:   # as agulhas de rocha: os pontos altos do cânion
    if c(x, y)['parede'] is None and c(x, y)['piso'] != 'estrada': parede(x, y, 'arenito-escuro', alt, p='cascalho')
for (x, y) in [(55, 133), (45, 136), (38, 147), (27, 135), (60, 143), (32, 145)]:
    if c(x, y)['parede'] is None and c(x, y)['objeto'] is None and c(x, y)['piso'] != 'estrada': obj(x, y, 'ossada')
for y in (129, 130, 134):  # a garganta: o corredor aperta para três células entre paredões altos
    for x in range(47, 51): parede(x, y, 'arenito-escuro', 3.0, p='cascalho')
for (x, y, o) in [(55, 131, 'pedra'), (41, 134, 'pedra'), (58, 135, 'pedra'), (38, 132, 'pedra'), (34, 147, 'pedra'), (44, 145, 'pedra'), (29, 142, 'pedra'), (26, 133, 'pedra'),
                  (46, 133, 'costela'), (36, 133, 'costela'), (31, 147, 'costela'), (62, 134, 'cranio'), (40, 148, 'cranio'), (54, 131, 'ossada'), (47, 146, 'ossada'), (30, 136, 'ossada'),
                  (57, 133, 'cacto'), (39, 145, 'cacto'), (66, 139, 'cacto'), (24, 124, 'pedra'), (52, 137, 'vertebra'), (45, 131, 'vertebra')]:
    if c(x, y)['parede'] is None and c(x, y)['objeto'] is None and c(x, y)['piso'] != 'estrada': obj(x, y, o)
reservar(18, 118, 72, 156)

# ---------------------------------------------------------------- 8. o cemitério de ossos gigantes
GX, GY = 28, 92
def pooss(x, y, d):
    if c(x, y)['parede'] is None and c(x, y)['piso'] != 'estrada': c(x, y)['piso'] = 'terra-de-ossos'
blob(GX, GY, 19, 20, pooss, wob=0.25, sal=60)
def esqueleto_a():  # o grande, deitado de leste a oeste: espinha baixa, costelas gigantes (arcos de sprite) dos dois lados e a caveira
    for x in range(12, 27):
        if x % 4 != 0: parede(x, 96, 'osso', 1.0, p='terra-de-ossos')
    for x in (13, 17, 21, 25):
        for dy in (-3, 3): obj(x, 96 + dy, 'costela')
    for x in (15, 19, 23):
        for dy in (-5, 5): obj(x, 96 + dy, 'costela')
    obj(9, 96, 'cranio')
    for x in (12, 16, 20, 24): obj(x, 96, 'vertebra')
esqueleto_a()
def esqueleto_b():  # o do leste, de norte a sul
    for y in range(77, 90):
        if y % 4 != 1: parede(38, y, 'osso', 1.0, p='terra-de-ossos')
    for y in (79, 82, 85, 88):
        for dx in (-3, 3): obj(38 + dx, y, 'costela')
    for y in (80, 86):
        for dx in (-5, 5): obj(38 + dx, y, 'costela')
    obj(38, 74, 'cranio')
esqueleto_b()
for (x, y) in [(10, 74), (14, 78), (18, 82), (22, 74), (12, 106), (18, 110), (35, 104), (40, 108), (42, 80), (8, 88), (24, 102), (34, 98)]:   # presas (marfim) soltas: pilares altos
    if c(x, y)['parede'] is None and c(x, y)['objeto'] is None and c(x, y)['piso'] != 'estrada': parede(x, y, 'osso', 3.0, p='terra-de-ossos')
for x in range(44, 46):   # a cerca de marfim do lado leste, com vãos de uma célula
    for y in range(74, 112, 2):
        if not (88 <= y <= 94) and c(x, y)['parede'] is None: parede(x, y, 'osso', 2.0, p='terra-de-ossos')
for (x, y, o) in [(8, 82, 'costela'), (16, 104, 'costela'), (34, 110, 'costela'), (42, 96, 'costela'), (14, 88, 'costela'), (36, 72, 'costela'), (24, 80, 'ossada'), (30, 104, 'ossada'), (20, 90, 'ossada'),
                  (12, 100, 'ossada'), (40, 92, 'ossada'), (33, 84, 'vertebra'), (22, 108, 'vertebra'), (10, 110, 'cranio'), (41, 86, 'vertebra'), (26, 78, 'vertebra'), (32, 108, 'pedra'), (18, 72, 'cacto')]:
    if c(x, y)['parede'] is None and c(x, y)['objeto'] is None and c(x, y)['piso'] != 'estrada': obj(x, y, o)
reservar(GX - 21, GY - 22, GX + 18, GY + 21)

# ---------------------------------------------------------------- dois lugares sem nome no miolo: o círculo de pedras e o acampamento da caravana
CX, CY = 68, 84
blob(CX, CY, 6.5, 6.5, lambda x, y, d: c(x, y).update(piso='cascalho') if c(x, y)['parede'] is None else None, wob=0.1, sal=90)
for k in range(14):  # catorze colunas, com três vãos
    if k % 5 == 0: continue
    a = k / 14 * 2 * math.pi
    x, y = round(CX + 5.5 * math.cos(a)), round(CY + 5.5 * math.sin(a))
    parede(x, y, 'coluna', p='cascalho')
for (x, y, o) in [(CX, CY, 'coluna-quebrada'), (CX - 2, CY + 1, 'ossada'), (CX + 2, CY - 1, 'jarro')]: obj(x, y, o)
reservar(CX - 8, CY - 8, CX + 8, CY + 8)
piso(98, 82, 102, 86, 'esteira')
for (x, y, o) in [(98, 82, 'tenda-ocre'), (102, 83, 'tenda-azul'), (100, 86, 'banca'), (96, 84, 'barril'), (96, 85, 'barril'), (97, 86, 'barril'), (100, 84, 'jarro'), (104, 85, 'caixa'),
                  (95, 82, 'ossada'), (105, 82, 'cacto'), (98, 88, 'cacto'), (103, 88, 'pedra')]: obj(x, y, o)
reservar(92, 78, 108, 92)

# ---------------------------------------------------------------- as poças de areia movediça (beirando as rotas, nunca em cima)
POCAS = [(66, 60, 3.5, 2.5), (96, 62, 3, 3), (58, 84, 4, 3), (70, 106, 3, 2.5), (100, 114, 3.5, 3), (112, 76, 3, 2.5), (92, 56, 2.6, 1.8), (48, 64, 3, 2), (124, 84, 2.5, 3),
         (22, 124, 2.5, 2), (84, 84, 3, 2.4), (108, 130, 2.5, 2), (56, 100, 2.4, 2), (76, 72, 2.6, 2)]
for i, (cx, cy, rx, ry) in enumerate(POCAS):
    def movedica(x, y, d, i=i):
        k = c(x, y)
        if k['parede'] is None and k['objeto'] is None and k['teto'] is None and k['piso'] not in ('estrada', 'laje-templo'): k.update(piso='areia-movedica-borda' if d > 0.62 else 'areia-movedica', flags=frozenset(['prende']))
    blob(cx, cy, rx, ry, movedica, wob=0.3, sal=70 + i)
    reservar(cx - 4, cy - 4, cx + 4, cy + 4)
# a borda: movediça sem vizinha de areia vira "borda"; o resto fica funda. (feito acima por distância)

# ---------------------------------------------------------------- adereços soltos no miolo aberto
def solto(o, n, alvo, dist, sal):
    colocados = []
    tentativas = 0
    while len(colocados) < n and tentativas < n * 60:
        tentativas += 1
        x, y = R.randrange(5, W - 5), R.randrange(5, H - 5)
        k = c(x, y)
        if reservado[y][x] or k['parede'] is not None or k['objeto'] is not None or k['piso'] not in alvo: continue
        if any(math.hypot(x - a, y - b) < dist for a, b in colocados): continue
        k['objeto'] = o
        colocados.append((x, y))
for o, n, alvo, dist in [('cacto', 90, ('duna', 'areia-clara', 'cascalho'), 4.0), ('pedra', 45, ('duna', 'areia-clara', 'cascalho'), 5.0), ('ossada', 30, ('duna', 'areia-clara'), 6.0),
                          ('coluna-quebrada', 10, ('duna', 'areia-clara'), 14.0), ('palmeira', 8, ('areia-clara',), 12.0), ('cranio', 4, ('duna',), 25.0), ('vertebra', 8, ('duna', 'areia-clara'), 14.0)]:
    solto(o, n, alvo, dist, 80)

# ---------------------------------------------------------------- os buggies (cada um é uma vaga: onde um destruído volta a aparecer)
for (x, y) in [(46, 53), (68, 51), (110, 63), (132, 84), (127, 121), (102, 141), (28, 100), (90, 92), (80, 78), (62, 140)]:
    k = c(x, y)
    assert k['parede'] is None and k['piso'] == 'estrada', (x, y, k)
    k['objeto'] = 'buggy'

# ---------------------------------------------------------------- confere: nada preso, o circuito livre, cada objeto com acesso
OBSTACULOS = {'cacto', 'arbusto', 'costela', 'palmeira', 'coluna', 'coluna-quebrada', 'estatua', 'tenda-vermelha', 'tenda-azul', 'tenda-ocre', 'banca', 'pedra', 'cranio', 'vertebra', 'poco', 'farol',
              'mesa', 'escrivaninha', 'mesa-professora', 'sofa', 'cama', 'estante', 'geladeira', 'fogao', 'balcao-cozinha', 'balcao-caixa', 'prateleira', 'bomba', 'bloco', 'banco', 'poste',
              'carro-parado', 'carro-parado-azul', 'carro-parado-amarelo', 'fonte', 'arvore-praca'}


def andavel(x, y):
    if not dentro(x, y): return False
    k = c(x, y)
    return (k['parede'] is None or 'porta' in k['flags']) and k['objeto'] not in OBSTACULOS


def alcance(origem):
    vistos = {origem}
    fila = [origem]
    for (x, y) in fila:
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            p = (x + dx, y + dy)
            if p not in vistos and andavel(*p): vistos.add(p); fila.append(p)
    return vistos


NASCER, MARCO = CIRCUITO[0], (80, 32)
alc = alcance(NASCER)
presos = [(x, y) for y in range(H) for x in range(W) if andavel(x, y) and (x, y) not in alc and (x, y) not in protegido]
tapados = 0
for (x, y) in presos:  # bolsões que ninguém alcança viram rocha
    if c(x, y)['objeto'] is None and c(x, y)['parede'] is None:
        parede(x, y, 'arenito', 1.0, p='duna'); tapados += 1
    elif c(x, y)['objeto'] is not None:
        c(x, y)['objeto'] = None; parede(x, y, 'arenito', 1.0, p='duna'); tapados += 1
alc = alcance(NASCER)
print(tapados, 'células presas viraram rocha', presos[:12], file=sys.stderr)
falhas = []
if MARCO not in alc: falhas.append(('marco inalcançável', MARCO))
for (x0, y0), (x1, y1) in zip(CIRCUITO, CIRCUITO[1:] + CIRCUITO[:1]):
    n = max(abs(x1 - x0), abs(y1 - y0))
    for i in range(n + 1):
        p = (x0 + (x1 - x0) * i // n, y0 + (y1 - y0) * i // n)
        if p not in alc: falhas.append(('circuito preso em', p))
for y in range(H):
    for x in range(W):
        o = c(x, y)['objeto']
        if o is None or o in ('altar-extra',): continue
        viz = [(x + dx, y + dy) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))]
        if not ((x, y) in alc or any(v in alc for v in viz)): falhas.append(('objeto sem acesso', o, x, y))

for f_ in falhas: print('FALHA', f_, file=sys.stderr)

# ---------------------------------------------------------------- legenda
def chave(k):
    return (k['piso'], k['parede'], k['altura'] if k['parede'] else None, k['flags'], k['objeto'], k['teto'], k['telhado'] if k['parede'] else None)


pool = list("abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789!@$%&*+~<>?/;,-_^|(){}[]\"'")
pool += [chr(i) for i in range(0xC0, 0x100) if i not in (0xD7, 0xF7)] + [chr(i) for i in range(0x391, 0x3CA) if i != 0x3A2] + [chr(i) for i in range(0x410, 0x450)]
fixos = {chave(novo()): '.'}
leg, usados = {}, {}


def letra(k):
    if k not in usados:
        usados[k] = fixos.get(k) or pool.pop(0)
        leg[usados[k]] = k
    return usados[k]


linhas = [''.join(letra(chave(c(x, y))) for x in range(W)) for y in range(H)]


def attrs(k):
    piso_, par, alt, flags, o, teto, telh = k
    a = [f'piso={piso_}']
    if par:
        a += [f'parede={par}', f'altura={alt:g}']
    a += sorted(flags)
    if o: a.append(f'objeto={o}')
    if teto: a.append(f'teto={teto}')
    if telh: a.append(f'telhado={telh}')
    return ' '.join(a)


sai = ['id: deserto', 'nome: Desert', 'tema: deserto', f'nascer: {NASCER[0]} {NASCER[1]}', f'marco: {MARCO[0]} {MARCO[1]}',
       'circuito: ' + ' '.join(f'{x},{y}' for x, y in CIRCUITO),
       'lugar: 30 44 18 Oasis', 'lugar: 80 34 20 Broken Pyramid', "lugar: 132 62 17 Temple Ruins", 'lugar: 132 104 17 Tent Market', 'lugar: 122 140 19 Adobe Village',
       'lugar: 84 141 15 Lost Station', 'lugar: 44 138 20 Canyon', "lugar: 28 92 20 Giants' Graveyard", 'legenda:']
sai += [f'{ch}: {attrs(k)}' for ch, k in leg.items()]
sai += ['grade:'] + linhas
open(sys.argv[1], 'w', encoding='utf-8').write('\n'.join(sai) + '\n')
print(len(leg), 'tipos de célula na legenda', file=sys.stderr)

# ---------------------------------------------------------------- prévia em PNG (uma célula = 5 pontos)
if len(sys.argv) > 2:
    ESC = 5
    COR = {'duna': (224, 184, 122), 'areia-clara': (240, 212, 156), 'cascalho': (190, 150, 104), 'estrada': (150, 112, 74), 'areia-movedica': (84, 54, 30), 'areia-movedica-borda': (140, 90, 40),
           'agua': (22, 138, 164), 'agua-rasa': (104, 204, 196), 'grama': (70, 150, 60), 'terra-de-ossos': (214, 204, 176), 'laje-templo': (210, 170, 110), 'esteira': (190, 70, 50),
           'tabua': (150, 100, 60), 'ceramica': (210, 190, 160), 'tapete': (130, 60, 60), 'taco': (160, 110, 64), 'laje-posto': (150, 150, 148), 'mercado-piso': (220, 220, 214), 'terra': (150, 110, 80)}
    PAR = {'arenito': (176, 106, 62), 'arenito-escuro': (110, 60, 46), 'templo': (120, 90, 54), 'coluna': (240, 220, 160), 'adobe': (186, 132, 84), 'osso': (250, 250, 240), 'chapa': (110, 120, 130),
           'sebe': (40, 110, 40), 'posto': (200, 50, 50), 'concreto': (110, 110, 112), 'rachada-templo': (255, 80, 200), 'porta-casa': (30, 180, 190), 'porta-interna': (30, 180, 190), 'porta-vidro': (30, 180, 190),
           'tenda-vermelha': (230, 40, 40), 'tenda-azul': (40, 90, 230), 'tenda-ocre': (230, 160, 30)}
    OBJ = {'buggy': (255, 255, 0), 'palmeira': (10, 120, 10), 'cacto': (30, 160, 60), 'farol': (255, 255, 255), 'altar-extra': (255, 0, 255), 'poco': (0, 0, 0), 'bomba': (255, 90, 0), 'barril': (255, 90, 0)}
    px = bytearray()
    for y in range(H * ESC):
        px.append(0)
        for x in range(W * ESC):
            k = c(x // ESC, y // ESC)
            col = PAR.get(k['parede'], (255, 0, 0)) if k['parede'] else COR.get(k['piso'], (255, 0, 0))
            if k['parede'] and k['altura'] < 1.5: col = tuple((a + b) // 2 for a, b in zip(col, COR['duna']))
            if k['parede'] and 'porta' in k['flags']: col = (0, 255, 255)
            if k['objeto'] and (x % ESC in (1, 2, 3)) and (y % ESC in (1, 2, 3)): col = OBJ.get(k['objeto'], (60, 60, 60))
            px += bytes(col)
    for (x, y), (x2, y2) in zip(CIRCUITO, CIRCUITO[1:] + CIRCUITO[:1]):   # o circuito, em azul
        n = max(abs(x2 - x), abs(y2 - y)) * ESC
        for i in range(n + 1):
            xx, yy = (x * ESC + (x2 - x) * ESC * i // n + 2), (y * ESC + (y2 - y) * ESC * i // n + 2)
            o = yy * (W * ESC * 3 + 1) + 1 + xx * 3
            px[o:o + 3] = bytes((0, 60, 255))
    def trecho(t, d): return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xFFFFFFFF)
    png = b'\x89PNG\r\n\x1a\n' + trecho(b'IHDR', struct.pack('>IIBBBBB', W * ESC, H * ESC, 8, 2, 0, 0, 0)) + trecho(b'IDAT', zlib.compress(bytes(px), 6)) + trecho(b'IEND', b'')
    open(sys.argv[2], 'wb').write(png)
sys.exit(1 if falhas else 0)
