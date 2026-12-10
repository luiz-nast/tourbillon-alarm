"""Gera mapas/fornalha.txt (128 x 128): a Fornalha, um circuito de sete lugares com nome ao redor de uma caldeira.
Uso: python3 jogo/ferramentas/gera_fornalha.py jogo/src/main/resources/mapas/fornalha.txt [previa.png]
Retângulos, rios, lagos e móveis viram a grade e a legenda (uma linha por tipo de célula), como em gera_vitrine.py.
Sem semente solta: o sorteio é fixo, então o mapa sai igual a cada rodada. Confere no fim: circuito sem lava nem parede, tudo ligado."""
import math, random, struct, sys, zlib
from collections import deque

W = H = 128
R = random.Random(7)
LAVA = 16  # dano por segundo da lava e da crosta rachada


def novo():
    return dict(piso='basalto-chao', parede=None, altura=1.5, flags=frozenset(), objeto=None, teto=None, dano=0)


g = [[novo() for _ in range(W)] for _ in range(H)]


def h(x, y, s=0):
    n = (x * 374761393 + y * 668265263 + s * 1274126177) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 32768.0 - 1


def suave(x, y, esc, s=0):
    gx, gy = x / esc, y / esc
    ix, iy = math.floor(gx), math.floor(gy)
    fx, fy = gx - ix, gy - iy
    fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
    a, b, c, d = h(ix, iy, s), h(ix + 1, iy, s), h(ix, iy + 1, s), h(ix + 1, iy + 1, s)
    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy


def ok(x, y): return 0 <= x < W and 0 <= y < H


def eh_lava(c): return c['piso'] in ('magma', 'crosta')


def lava(x, y):
    g[y][x].update(piso='magma', dano=LAVA, parede=None, altura=1.5, flags=frozenset(), objeto=None, teto=None)


def chao(x, y, piso, teto=None):
    g[y][x].update(piso=piso, dano=0, parede=None, altura=1.5, flags=frozenset(), teto=teto)


def crosta(x, y):
    g[y][x].update(piso='crosta', dano=LAVA, parede=None, altura=1.5, flags=frozenset(), objeto=None, teto=None)


def parede(x, y, tex, altura=1.5, flags=()):
    g[y][x].update(parede=tex, altura=altura, flags=frozenset(flags), objeto=None)


def retangulo(x0, y0, x1, y1, f):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1): f(x, y)


def moldura(x0, y0, x1, y1, tex, altura=1.5):
    for x in range(x0, x1 + 1): parede(x, y0, tex, altura); parede(x, y1, tex, altura)
    for y in range(y0, y1 + 1): parede(x0, y, tex, altura); parede(x1, y, tex, altura)


def porta(x, y, tex, piso, teto=None):
    g[y][x].update(parede=tex, altura=1.5, flags=frozenset(['porta']), piso=piso, teto=teto, objeto=None)


def abrir(x, y, piso, teto=None): chao(x, y, piso, teto); g[y][x]['objeto'] = None


def janela(x, y): g[y][x]['flags'] = frozenset(['janela'])


def obj(x, y, o):
    c = g[y][x]
    if c['parede'] is not None or c['objeto'] is not None or eh_lava(c):
        print('aviso: sem lugar para', o, 'em', (x, y), file=sys.stderr)
        return
    c['objeto'] = o


def lago(cx, cy, rx, ry, sal, irreg=0.2, f=lava):
    for y in range(int(cy - ry * 1.5), int(cy + ry * 1.5) + 1):
        for x in range(int(cx - rx * 1.5), int(cx + rx * 1.5) + 1):
            if not ok(x, y): continue
            d = math.hypot((x - cx) / rx, (y - cy) / ry)
            if d < 1 + irreg * suave(x, y, 5, sal) + irreg * 0.6 * suave(x, y, 2.5, sal + 1): f(x, y)


def rio(pts, largs, sal, f=lava):
    for (ax, ay), (bx, by), la, lb in zip(pts, pts[1:], largs, largs[1:]):
        n = int(math.hypot(bx - ax, by - ay) * 2) + 1
        for i in range(n + 1):
            t = i / n
            x, y, r = ax + (bx - ax) * t, ay + (by - ay) * t, (la + (lb - la) * t) / 2
            for yy in range(int(y - r - 3), int(y + r + 4)):
                for xx in range(int(x - r - 3), int(x + r + 4)):
                    if ok(xx, yy) and math.hypot(xx - x, yy - y) < r + 1.4 * suave(xx, yy, 6, sal): f(xx, yy)


def ilha(cx, cy, r, sal, piso='basalto-chao'):
    for y in range(int(cy - r * 1.5), int(cy + r * 1.5) + 1):
        for x in range(int(cx - r * 1.5), int(cx + r * 1.5) + 1):
            if ok(x, y) and math.hypot(x - cx, y - cy) < r + 0.5 * suave(x, y, 3, sal): chao(x, y, piso)


# ---------------------------------------------------------------- a lava (rios e lagos desenhados)
LX, LY = 102, 26  # o lago de magma
lago(LX, LY, 17, 12, 11)
rio([(63, 4), (63, 18), (62, 30), (63, 40)], [9, 11, 11, 9], 12)  # a garganta onde passa a ponte de correntes
lago(63, 42, 5, 5, 13)
rio([(87, 38), (87, 55), (88, 75), (87, 90)], [6, 7, 7, 6], 14)  # o rio de brasa a leste da caldeira
lago(87, 92, 6, 5, 15)

# ---------------------------------------------------------------- a borda (por cima da lava, que não escapa do mapa)
for y in range(H):
    for x in range(W):
        t = 3 + int(2 * (1 + suave(x, y, 9, 1)) + 0.5 * (1 + suave(x, y, 3, 2)))
        if min(x, y, W - 1 - x, H - 1 - y) < t: parede(x, y, 'basalto')

def sem_pocinha(minimo=12):
    """Lava só em rios e lagos: o que sobrou do ruído em pedaços menores que [minimo] células vira chão."""
    visto = set()
    for y in range(H):
        for x in range(W):
            if (x, y) in visto or not eh_lava(g[y][x]): continue
            comp, fila = [], deque([(x, y)])
            visto.add((x, y))
            while fila:
                cx, cy = fila.popleft()
                comp.append((cx, cy))
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    n = (cx + dx, cy + dy)
                    if ok(*n) and n not in visto and eh_lava(g[n[1]][n[0]]): visto.add(n); fila.append(n)
            if len(comp) < minimo:
                for cx, cy in comp: chao(cx, cy, 'basalto-chao')


# ---------------------------------------------------------------- a ponte de correntes (22 de comprimento sobre a garganta)
retangulo(52, 25, 74, 27, lambda x, y: chao(x, y, 'passarela' if 55 <= x <= 71 else 'cinza'))
for x in range(52, 75):
    for y in (24, 28):
        c = g[y][x]
        c.update(piso='passarela' if 55 <= x <= 71 else 'cinza', dano=0)
        parede(x, y, 'corrente', 0.5)
# o píer do meio, com a calçada de crosta que sobe do sul (a terceira rota)
retangulo(60, 21, 66, 31, lambda x, y: chao(x, y, 'laje-forja'))
for x in range(59, 68):
    for y in (20, 32): parede(x, y, 'corrente', 0.5); g[y][x].update(piso='laje-forja', dano=0)
for y in range(20, 33):
    for x in (59, 67): parede(x, y, 'corrente', 0.5); g[y][x].update(piso='laje-forja', dano=0)
for x in (59, 67):
    for y in (25, 26, 27): abrir(x, y, 'laje-forja')  # o convés entra no píer
for x in (62, 63, 64): abrir(x, 32, 'laje-forja')
retangulo(62, 33, 64, 44, crosta)
for x in range(61, 66):
    for y in range(45, 47): chao(x, y, 'cinza')
# as torres do portão, uma em cada ponta, com cobertura e um corredor de 3 de largura
for x0 in (46, 75):
    moldura(x0, 21, x0 + 5, 31, 'chapa-forja')
    retangulo(x0 + 1, 22, x0 + 4, 30, lambda x, y: chao(x, y, 'laje-forja', 'teto-ferro'))
    for y in (25, 26, 27):
        abrir(x0, y, 'cinza'); abrir(x0 + 5, y, 'cinza')
        for x in (x0 + 1, x0 + 2, x0 + 3, x0 + 4): chao(x, y, 'laje-forja', 'teto-ferro')
    for x in (x0 + 2, x0 + 3): janela(x, 21); janela(x, 31)

# ---------------------------------------------------------------- a fundição (galpão com caldeirões)
FX0, FY0, FX1, FY1 = 8, 12, 42, 34
moldura(FX0, FY0, FX1, FY1, 'tijolo-forja')
retangulo(FX0 + 1, FY0 + 1, FX1 - 1, FY1 - 1, lambda x, y: chao(x, y, 'laje-forja', 'teto-ferro'))
for x in (14, 15, 22, 23, 30, 31, 36): janela(x, FY0)
for x in (13, 14, 32, 33, 36): janela(x, FY1)
for y in (16, 29): janela(FX0, y); janela(FX1, y)
for x, y in [(FX1, 22), (FX1, 23), (24, FY1), (25, FY1), (FX0, 22), (FX0, 23)]: porta(x, y, 'portao-ferro', 'laje-forja', 'teto-ferro')
retangulo(15, 22, 35, 24, lava)  # o canal de metal fundido, com duas passarelas
for x in list(range(21, 24)) + list(range(29, 32)):
    for y in (22, 23, 24): chao(x, y, 'passarela', 'teto-ferro')
for x in range(15, 36):
    for y in (22, 23, 24): g[y][x]['teto'] = 'teto-ferro'
for x in (12, 25, 38): obj(x, 13, 'forno')
for x in (17, 21, 29, 33): obj(x, 13, 'caldeirao')
for x, y in [(16, 18), (34, 18), (16, 28), (34, 28)]: obj(x, y, 'pilar-obsidiana')
for x, y in [(12, 18), (38, 18), (12, 29), (38, 29)]: obj(x, y, 'bigorna')
for x, y in [(13, 20), (37, 20), (28, 30), (22, 18), (28, 18)]: obj(x, y, 'lingotes')
for x, y in [(10, 31), (11, 31), (40, 31), (41, 31), (9, 14), (41, 14), (20, 26), (32, 26)]: obj(x, y, 'barril-magma')
for x, y in [(14, 26), (36, 26), (26, 17), (10, 24), (40, 24)]: obj(x, y, 'braseiro')
for x, y in [(17, 31), (18, 31), (33, 31), (19, 32), (35, 14), (36, 14), (14, 14)]: obj(x, y, 'caixa')
for x, y in [(30, 32), (31, 32), (10, 17)]: obj(x, y, 'bloco')
for x, y in [(9, 22), (9, 23), (41, 20)]: g[y][x]['objeto'] = None

# ---------------------------------------------------------------- o templo de obsidiana
TX0, TY0, TX1, TY1 = 98, 62, 120, 88
moldura(TX0, TY0, TX1, TY1, 'obsidiana')
retangulo(TX0 + 1, TY0 + 1, TX1 - 1, TY1 - 1, lambda x, y: chao(x, y, 'laje-obsidiana', 'teto-obsidiana'))
for x, y in [(TX0, 74), (TX0, 75), (108, TY0), (109, TY0)]: porta(x, y, 'porta-obsidiana', 'laje-obsidiana', 'teto-obsidiana')
for x in (107, 108, 109, 110, 111): abrir(x, TY1, 'laje-obsidiana', 'teto-obsidiana')  # o arco do sul, sem porta
for x in (108, 109, 110): lava(x, 74); lava(x, 75); lava(x, 76)  # a fonte de magma no meio, com teto
for x in (108, 109, 110):
    for y in (74, 75, 76): g[y][x]['teto'] = 'teto-obsidiana'
for y in (66, 70, 78, 82):
    obj(103, y, 'pilar-obsidiana'); obj(115, y, 'pilar-obsidiana')
for x, y in [(104, 64), (114, 64), (104, 86), (114, 86)]: obj(x, y, 'estatua-obsidiana')
for x, y in [(101, 68), (117, 68), (101, 84), (117, 84), (106, 72), (112, 78)]: obj(x, y, 'braseiro')
for x, y in [(100, 64), (118, 86), (100, 86)]: obj(x, y, 'barril-magma')
# o segredo: uma parede rachada na face leste e o altar extra do outro lado
parede(TX1, 75, 'obsidiana-rachada', flags=['quebravel'])
for y in range(72, 79):
    for x in range(TX1 + 1, TX1 + 6):
        if y in (72, 78) or x == TX1 + 5: parede(x, y, 'obsidiana')
        else: chao(x, y, 'laje-obsidiana', 'teto-obsidiana')
obj(TX1 + 1, 75, 'altar-extra')

# ---------------------------------------------------------------- a caldeira central
CX, CY = 64, 68
for y in range(CY - 17, CY + 18):
    for x in range(CX - 17, CX + 18):
        d = math.hypot(x - CX, y - CY)
        if d < 7: lava(x, y)
        if d <= 3.2: chao(x, y, 'cinza')
        if 13 <= d <= 15.2:
            gap = abs(x - CX) <= 2 and abs(y - CY) > 8 or abs(y - CY) <= 2 and x > CX
            if not gap: parede(x, y, 'basalto', 1.5 if (abs(x - CX) < 6 or abs(y - CY) < 6) else 1.0)
            else: chao(x, y, 'cinza')
# três entradas para a arena do chefe: a norte é crosta, a leste é passarela de correntes, a sul é calçada de pedra
retangulo(63, CY - 7, 65, CY - 3, crosta)
retangulo(CX + 4, CY - 1, CX + 7, CY + 1, lambda x, y: chao(x, y, 'passarela'))
for x in range(CX + 4, CX + 8):
    for y in (CY - 2, CY + 2): parede(x, y, 'corrente', 0.5); g[y][x].update(piso='passarela', dano=0)
retangulo(63, CY + 4, 65, CY + 7, lambda x, y: chao(x, y, 'cinza'))
for k in range(8):
    a = k * math.pi / 4 + math.pi / 8
    x, y = round(CX + 10 * math.cos(a)), round(CY + 10 * math.sin(a))
    if g[y][x]['parede'] is None and not eh_lava(g[y][x]): obj(x, y, 'pilar-obsidiana')
for x, y in [(CX - 2, CY - 2), (CX + 2, CY - 2), (CX - 2, CY + 2), (CX + 2, CY + 2)]: obj(x, y, 'braseiro')
for x, y in [(CX - 11, CY + 3), (CX + 11, CY - 4), (CX - 6, CY - 10), (CX + 5, CY + 10)]: obj(x, y, 'cristal-brasa')

# ---------------------------------------------------------------- o lago de magma: ilhas e as três travessias da ilha do meio
ilha(LX, LY, 4.5, 21)
ilha(LX - 13, LY - 5, 3, 22)
ilha(LX + 9, LY + 7, 3.5, 23)
ilha(LX + 6, LY - 8, 2.5, 24)
for y in range(LY + 5, 41):  # a passarela de correntes do sul, até a ilha
    for x in (LX - 1, LX, LX + 1): chao(x, y, 'passarela')
    for x in (LX - 2, LX + 2): parede(x, y, 'corrente', 0.5); g[y][x].update(piso='passarela', dano=0)
for y in range(36, 41):
    for x in (LX + 8, LX + 9): chao(x, y, 'cinza')  # a calçada de pedra até a ilha do sudeste
retangulo(LX - 18, LY - 6, LX - 15, LY - 4, crosta)  # da margem oeste à ilhota
retangulo(LX - 10, LY - 5, LX - 6, LY - 3, crosta)  # da ilhota à ilha do meio
for x, y in [(LX, LY - 5), (LX + 1, LY - 5), (LX + 2, LY - 6), (LX + 3, LY - 6), (LX + 4, LY - 6), (LX + 4, LY - 7)]: crosta(x, y)
for x, y in [(LX - 3, LY), (LX + 3, LY), (LX, LY + 3), (LX - 2, LY - 2), (LX + 2, LY - 2)]: obj(x, y, 'pilar-obsidiana')
for x, y in [(LX, LY), (LX - 1, LY + 1)]: obj(x, y, 'lingotes')
obj(LX + 1, LY - 1, 'braseiro'); obj(LX - 1, LY - 1, 'braseiro')
obj(LX - 13, LY - 5, 'braseiro'); obj(LX - 12, LY - 4, 'ossos')
for x, y in [(LX + 9, LY + 7), (LX + 10, LY + 7), (LX + 8, LY + 8)]: obj(x, y, 'barril-magma')
obj(LX + 6, LY - 8, 'cristal-brasa'); obj(LX + 7, LY - 8, 'cristal-brasa')

# ---------------------------------------------------------------- o rio de brasa: duas pontes de crosta e a barragem de pedra
for ya, yb in [(56, 58), (72, 74)]:
    for y in range(ya, yb + 1):
        for x in range(80, 95):
            if g[y][x]['piso'] == 'magma': crosta(x, y)
for y in range(83, 86):
    for x in range(79, 96):
        if g[y][x]['piso'] == 'magma': chao(x, y, 'cinza')

# ---------------------------------------------------------------- as minas: rocha maciça com galerias, trilhos e uma cratera de lava
MX0, MY0, MX1, MY1 = 5, 72, 43, 116
for y in range(MY0, MY1 + 1):
    for x in range(MX0, MX1 + 1):
        if g[y][x]['parede'] is None: parede(x, y, 'basalto')


def galeria(x0, y0, x1, y1, piso='terra-mina'):
    retangulo(x0, y0, x1, y1, lambda x, y: chao(x, y, piso, 'teto-rocha'))


for y in range(84, 109):  # a caverna
    for x in range(10, 40):
        if math.hypot((x - 24) / 13.5, (y - 96) / 13) < 1 + 0.12 * suave(x, y, 4, 31): chao(x, y, 'terra-mina', 'teto-rocha')
galeria(22, 72, 25, 86)  # a boca do norte
galeria(34, 94, 46, 98)  # a boca do leste
galeria(30, 104, 33, 112); galeria(30, 111, 52, 114)  # a galeria do sudeste
galeria(8, 90, 12, 94); galeria(6, 98, 12, 102)  # os nichos do oeste, com cristal
for x in (21, 26):  # as escoras de madeira na boca e ao longo da galeria do norte
    for y in (72, 73, 76, 80, 84): parede(x, y, 'escora-mina')
for x in (36, 40, 44):
    for y in (93, 99): parede(x, y, 'escora-mina')
for y in (93, 99):
    for x in (39, 40): parede(x, y, 'escora-mina')
for y in range(88, 105):  # o laço de trilhos em volta da cratera
    chao(15, y, 'trilho-v', 'teto-rocha'); chao(33, y, 'trilho-v', 'teto-rocha')
for x in range(16, 33):
    chao(x, 88, 'trilho-h', 'teto-rocha'); chao(x, 104, 'trilho-h', 'teto-rocha')
for y in range(73, 88): chao(24, y, 'trilho-v', 'teto-rocha')
for x in range(34, 47): chao(x, 96, 'trilho-h', 'teto-rocha')
for y in range(93, 100):
    for x in range(21, 28):
        if math.hypot(x - 24, y - 96) < 3.6: lava(x, y); g[y][x]['teto'] = 'teto-rocha'
for x, y in [(15, 96), (24, 104), (18, 88), (15, 91), (28, 104)]: obj(x, y, 'vagonete')
for x, y in [(10, 92), (9, 100), (11, 101), (14, 98)]: obj(x, y, 'cristal-brasa')
for x, y in [(8, 91), (7, 99), (12, 100), (18, 90), (30, 106)]: obj(x, y, 'ossos')
for x, y in [(12, 96), (36, 100), (18, 102), (30, 90), (22, 84)]: obj(x, y, 'caixa')
for x, y in [(36, 90), (36, 104), (19, 106), (20, 86), (30, 86)]: obj(x, y, 'barril-magma')
for x, y in [(17, 92), (31, 100), (22, 78), (27, 78), (36, 100)]: obj(x, y, 'braseiro')

# ---------------------------------------------------------------- o campo de gêiseres
for y in range(97, 119):
    for x in range(44, 98):
        if g[y][x]['parede'] is None and not eh_lava(g[y][x]) and g[y][x]['piso'] == 'basalto-chao' and suave(x, y, 7, 40) > 0.15: chao(x, y, 'enxofre')
lago(78, 107, 5, 4, 41)
lago(54, 110, 4, 3, 42)
lago(68, 116, 3, 2.2, 43)
ilha(78, 107, 1.6, 44, 'enxofre')
for x, y in [(78, 106), (78, 108)]: obj(x, y, 'braseiro')
retangulo(70, 106, 73, 107, crosta)  # a travessia de crosta até a ilha
GEISERES = []
tent = 0
while len(GEISERES) < 18 and tent < 4000:
    tent += 1
    x, y = R.randint(46, 95), R.randint(99, 117)
    c = g[y][x]
    if c['parede'] or eh_lava(c) or c['objeto'] or any(math.hypot(x - a, y - b) < 5 for a, b in GEISERES): continue
    if any(eh_lava(g[y + dy][x + dx]) for dx in range(-2, 3) for dy in range(-2, 3) if ok(x + dx, y + dy)): continue
    if abs(y - 105) < 3 and 60 < x < 88: continue  # deixa livre o corredor do circuito
    GEISERES.append((x, y))
    obj(x, y, 'geiser')
for k in range(7):  # lajes de basalto no campo: cobertura baixa em volta dos gêiseres
    x, y = R.randint(48, 94), R.randint(100, 116)
    if all(not g[y + dy][x + dx]['parede'] and not eh_lava(g[y + dy][x + dx]) and not g[y + dy][x + dx]['objeto'] for dx in (0, 1) for dy in (0, 1)) and not (abs(y - 105) < 3 and 60 < x < 88):
        for dx in (0, 1):
            for dy in (0, 1): parede(x + dx, y + dy, 'basalto', 1.0)

# ---------------------------------------------------------------- o acampamento e as estradas
retangulo(12, 55, 38, 68, lambda x, y: chao(x, y, 'cinza'))
for x, y in [(14, 57), (36, 57), (14, 66), (36, 66)]: obj(x, y, 'braseiro')
for x, y in [(18, 58), (19, 58), (30, 66), (31, 67)]: obj(x, y, 'barril-magma')
for x, y in [(30, 58), (31, 58), (17, 65)]: obj(x, y, 'caixa')
for x, y in [(30, 61), (30, 63), (34, 62), (36, 60), (36, 64), (33, 66)]: obj(x, y, 'cristal-brasa')  # a primeira vista (a leste do nascer) já é a Fornalha
for x, y in [(28, 60), (28, 64)]: obj(x, y, 'braseiro')
for x0, y0, x1, y1 in [(15, 59, 19, 59), (31, 59, 35, 59), (15, 64, 18, 64), (32, 64, 35, 64), (27, 56, 27, 58), (27, 65, 27, 67)]:  # murinhos de cobertura
    retangulo(x0, y0, x1, y1, lambda x, y: parede(x, y, 'basalto', 1.0))
for x, y in [(21, 57), (22, 66), (33, 56), (16, 62), (35, 61)]: obj(x, y, 'rocha-pequena')
for x, y in [(13, 60), (13, 63), (37, 62), (38, 60)]: obj(x, y, 'ossos' if x < 20 else 'bloco')
retangulo(22, 35, 27, 54, lambda x, y: chao(x, y, 'cinza'))
for y in range(36, 56):
    for x in (20, 21, 28, 29):
        if y % 7 not in (0, 1, 2): parede(x, y, 'basalto', 1.5 if y % 3 else 1.0)
retangulo(43, 20, 45, 28, lambda x, y: chao(x, y, 'cinza'))  # o pátio entre a fundição e a torre
retangulo(81, 20, 84, 32, lambda x, y: chao(x, y, 'cinza'))
retangulo(74, 33, 84, 50, lambda x, y: chao(x, y, 'cinza') if g[y][x]['piso'] == 'basalto-chao' else None)

def ruina(x0, y0, x1, y1, vaos, tex='basalto'):
    """Um recinto em ruínas: paredes baixas (dá para ver e atirar por cima), cantos altos e [vaos] aberturas (lado, posição)."""
    for x in range(x0, x1 + 1):
        for y in (y0, y1): parede(x, y, tex, 1.5 if x in (x0, x1) or (x - x0) % 5 == 0 else 1.0)
    for y in range(y0, y1 + 1):
        for x in (x0, x1): parede(x, y, tex, 1.5 if y in (y0, y1) or (y - y0) % 5 == 0 else 1.0)
    for lado, k in vaos:
        for d in (0, 1):
            x, y = (x0 + k + d, y0) if lado == 'n' else (x0 + k + d, y1) if lado == 's' else (x0, y0 + k + d) if lado == 'o' else (x1, y0 + k + d)
            chao(x, y, 'basalto-chao')
    retangulo(x0 + 1, y0 + 1, x1 - 1, y1 - 1, lambda x, y: chao(x, y, 'cinza'))


ruina(96, 46, 107, 53, [('o', 3), ('s', 5), ('n', 6)])
for x, y in [(99, 49), (104, 50)]: obj(x, y, 'braseiro')
obj(102, 48, 'barril-magma'); obj(98, 51, 'ossos'); obj(105, 52, 'lingotes')
ruina(104, 98, 115, 108, [('n', 4), ('o', 6), ('s', 7)])
for x, y in [(106, 100), (113, 106)]: obj(x, y, 'cristal-brasa')
obj(109, 103, 'braseiro'); obj(111, 100, 'ossos'); obj(107, 106, 'caixa'); obj(112, 102, 'barril-magma')
ruina(45, 70, 54, 77, [('n', 3), ('o', 3), ('s', 5)])
obj(48, 73, 'braseiro'); obj(51, 75, 'barril-magma'); obj(50, 72, 'bloco')

# ---------------------------------------------------------------- o circuito (rota entre os lugares) e os lugares
CIRCUITO = [(24, 62), (24, 47), (24, 38), (24, 33), (22, 30), (22, 21), (40, 21), (41, 22), (45, 22), (45, 26), (53, 26), (73, 26), (80, 26), (82, 32), (78, 44), (79, 58),
            (80, 68), (75, 68), (64, 68), (64, 80), (64, 96), (74, 101), (84, 103), (94, 103), (100, 95), (108, 92), (109, 86), (106, 80), (101, 75), (96, 75), (96, 84),
            (80, 85), (50, 91), (40, 96), (33, 96), (33, 91), (28, 88), (24, 87), (24, 73), (24, 62)]
LUGARES = [(25, 23, 18, 'The Foundry'), (63, 26, 12, 'Chain Bridge'), (92, 36, 18, 'Magma Lake'), (64, 68, 17, 'Ember Heart'),
           (109, 75, 16, 'Obsidian Temple'), (70, 108, 20, 'Geyser Field'), (24, 96, 17, 'The Mines')]
NASCER, MARCO = (24, 62), (64, 68)


def trilha():
    pts = []
    for a, b in zip(CIRCUITO, CIRCUITO[1:]):
        n = max(1, math.ceil(math.hypot(b[0] - a[0], b[1] - a[1])))
        pts += [(a[0] + 0.5 + (b[0] - a[0]) * i / n, a[1] + 0.5 + (b[1] - a[1]) * i / n) for i in range(n)]
    return pts


TRILHA = trilha()
perto_da_trilha = lambda x, y, d: any(math.hypot(x + 0.5 - a, y + 0.5 - b) < d for a, b in TRILHA)

# ---------------------------------------------------------------- a margem da lava, a cobertura e o cenário
# ---------------------------------------------------------------- o chão entre os lugares: derrame frio, escória, ruínas de forno, ramal de trilho
livres = lambda x, y: ok(x, y) and g[y][x]['piso'] in ('basalto-chao', 'margem', 'cinza', 'enxofre') and g[y][x]['parede'] is None and g[y][x]['objeto'] is None and g[y][x]['teto'] is None


def monte(cx, cy, rx, ry, ang, sal):
    """Um monte de escória: elipse girada de borda irregular, 1,5 no miolo, 1 e 0,5 nas bordas. Nunca em cima da trilha."""
    c, s = math.cos(ang), math.sin(ang)
    m = int(max(rx, ry)) + 2
    for y in range(cy - m, cy + m + 1):
        for x in range(cx - m, cx + m + 1):
            if not livres(x, y) or perto_da_trilha(x, y, 2.2): continue
            d = math.hypot(((x - cx) * c + (y - cy) * s) / rx, (-(x - cx) * s + (y - cy) * c) / ry) + 0.3 * suave(x, y, 2.5, sal)
            if d < 1: parede(x, y, 'basalto', 1.5 if d < 0.5 else 1.0 if d < 0.8 else 0.5)


def ruina_de_forno(x0, y0, x1, y1, vaos, chamine, dentro):
    """Um forno em ruínas: paredes de tijolo da forja, a chaminé (2 x 2 alta) num canto e o que sobrou lá dentro."""
    ruina(x0, y0, x1, y1, vaos, 'tijolo-forja')
    for dx in (0, 1):
        for dy in (0, 1): parede(chamine[0] + dx, chamine[1] + dy, 'tijolo-forja')
    for x, y, o in dentro: obj(x, y, o)


# o derrame: sai da base da caldeira, esfria e vira um leito de cinza que cruza o caminho; uma crosta o atravessa
rio([(57, 83), (53, 85), (48, 85)], [3, 4, 3], 60)
rio([(48, 86), (47, 92), (48, 100)], [4, 5, 4], 61, lambda x, y: chao(x, y, 'cinza') if g[y][x]['piso'] != 'magma' else None)
for y in range(82, 89):
    for x in range(51, 55):
        if g[y][x]['piso'] == 'magma': crosta(x, y)
# o ramal de trilho da mina para o leste, com um vagonete tombado e a carga espalhada
for x in range(47, 62): chao(x, 96, 'trilho-h')
for y in (95, 97): parede(62, y, 'escora-mina', 1.0)
parede(62, 96, 'escora-mina')
for x, y, o in [(58, 95, 'vagonete'), (59, 97, 'caixa'), (55, 95, 'ossos'), (52, 97, 'rocha-pequena'), (60, 96, 'lingotes'), (54, 97, 'ossos')]: obj(x, y, o)
# o forno em ruínas da planície
ruina_de_forno(68, 91, 77, 96, [('o', 2), ('s', 5)], (75, 92), [(70, 93, 'forno'), (72, 94, 'bigorna'), (71, 92, 'braseiro'), (73, 93, 'bloco'), (69, 97, 'bloco'), (78, 93, 'ossos')])
for cx, cy, rx, ry, a in [(58, 88, 2.4, 1.3, 0.4), (73, 87, 3.0, 1.5, 2.6), (53, 91, 1.6, 1.6, 0), (80, 90, 2.0, 1.2, 1.1), (66, 86, 1.5, 1.0, 0.9), (60, 92, 1.4, 2.2, 1.9)]: monte(cx, cy, rx, ry, a, int(cx))
for x, y, o in [(56, 88, 'ossos'), (64, 90, 'rocha-pequena'), (78, 87, 'cristal-brasa'), (61, 89, 'ossos')]: obj(x, y, o)
# o nordeste: um forno velho, escória e ossos à beira da lava
ruina_de_forno(100, 6, 111, 11, [('s', 4), ('o', 2)], (109, 7), [(102, 8, 'forno'), (104, 9, 'bigorna'), (105, 7, 'braseiro'), (107, 9, 'caldeirao'), (103, 12, 'bloco'), (112, 9, 'ossos')])
for cx, cy, rx, ry, a in [(78, 9, 3.2, 1.8, 0.3), (90, 7, 2.2, 1.4, 1.2), (118, 12, 3.4, 2.0, 2.2), (84, 13, 1.6, 1.6, 0), (95, 12, 2.6, 1.3, 0.1), (116, 8, 1.8, 2.8, 0.8), (72, 12, 1.5, 2.4, 1.6),
                          (112, 40, 3.0, 1.7, 0.6), (116, 50, 2.6, 2.6, 0), (110, 55, 2.0, 1.2, 2.0), (118, 34, 1.7, 2.6, 1.0)]: monte(cx, cy, rx, ry, a, int(cx + cy))
for x, y, o in [(80, 11, 'ossos'), (92, 10, 'cristal-brasa'), (97, 10, 'ossos'), (88, 12, 'rocha-pequena'), (114, 13, 'ossos'), (120, 38, 'cristal-brasa'), (114, 44, 'ossos')]: obj(x, y, o)

sem_pocinha()
for y in range(H):
    for x in range(W):
        c = g[y][x]
        if c['piso'] == 'basalto-chao' and c['parede'] is None and any(eh_lava(g[y + dy][x + dx]) for dx in (-1, 0, 1) for dy in (-1, 0, 1) if ok(x + dx, y + dy)): c['piso'] = 'margem'
# paredões de rocha em campo aberto: quebram a vista e fazem as rotas
zonas = [(FX0 - 3, FY0 - 3, FX1 + 3, FY1 + 3), (45, 17, 82, 34), (TX0 - 3, TY0 - 3, TX1 + 9, TY1 + 3), (MX0, MY0, MX1 + 12, MY1 + 2), (CX - 19, CY - 19, CX + 19, CY + 19), (10, 52, 40, 70), (80, 4, 123, 56)]
dentro_de_zona = lambda x, y: any(a <= x <= c and b <= y <= d for a, b, c, d in zonas)
colocados = 0
tent = 0
while colocados < 46 and tent < 6000:
    tent += 1
    x, y, rx, ry = R.randint(8, 118), R.randint(8, 118), R.uniform(1.2, 4.0), R.uniform(1.0, 2.6)
    r = max(rx, ry)
    if dentro_de_zona(x, y) or perto_da_trilha(x, y, r + 4.5) or not livres(x, y): continue
    if any(not livres(x + dx, y + dy) for dx in range(-5, 6) for dy in range(-5, 6) if math.hypot(dx, dy) < r + 1.5): continue
    colocados += 1
    monte(x, y, rx, ry, R.uniform(0, math.pi), 51 + colocados % 9)
# objetos de cobertura e de cenário em volta do circuito, nunca em cima dele
cenario = ['rocha', 'rocha', 'rocha', 'pilar-obsidiana', 'barril-magma', 'ossos', 'cristal-brasa', 'braseiro', 'rocha-pequena']
i = 0
for px, py in TRILHA[::4]:
    i += 1
    for _ in range(3):
        a = R.uniform(0, 6.283)
        d = R.uniform(2.6, 6.5)
        x, y = int(px + math.cos(a) * d), int(py + math.sin(a) * d)
        if livres(x, y) and not perto_da_trilha(x, y, 2.2) and not dentro_de_zona(x, y):
            obj(x, y, R.choice(cenario))
            break

# cobertura garantida: fora dos lugares, nunca mais de 7 células de trilha sem rocha ou parede a 4 células
COBRE = {'pilar-obsidiana', 'estatua-obsidiana', 'caldeirao', 'bigorna', 'forno', 'vagonete', 'geiser', 'rocha', 'lingotes', 'caixa', 'bloco'}
dentro_de_lugar = lambda x, y: any(math.hypot(x - a, y - b) < r for a, b, r, _ in LUGARES)


def com_cobertura(x, y):
    return any(ok(x + dx, y + dy) and (g[y + dy][x + dx]['parede'] or g[y + dy][x + dx]['objeto'] in COBRE) for dx in range(-4, 5) for dy in range(-4, 5) if math.hypot(dx, dy) <= 4)


def vao_maximo():
    vao = pior = 0
    for px, py in TRILHA:
        x, y = int(px), int(py)
        vao = 0 if dentro_de_lugar(x, y) or com_cobertura(x, y) else vao + 1
        pior = max(pior, vao)
    return pior


for _ in range(300):
    vao = 0
    for px, py in TRILHA:
        x, y = int(px), int(py)
        vao = 0 if dentro_de_lugar(x, y) or com_cobertura(x, y) else vao + 1
        if vao < 6: continue
        for t in range(40):  # um monte (ou uma rocha) de lado, de forma e tamanho sorteados
            a, d = R.uniform(0, 6.283), R.uniform(3.0, 4.5)
            mx, my = int(x + math.cos(a) * d), int(y + math.sin(a) * d)
            if not livres(mx, my) or dentro_de_zona(mx, my) or perto_da_trilha(mx, my, 2.6): continue
            if R.random() < 0.35: obj(mx, my, 'rocha')
            else: monte(mx, my, R.uniform(1.2, 3.0), R.uniform(1.0, 2.0), R.uniform(0, math.pi), 70 + t)
            break
        vao = 0
    if vao_maximo() <= 7: break
print('maior trecho de trilha sem cobertura:', vao_maximo(), file=sys.stderr)
# cenário miúdo (rochas pequenas, ossos, brasas) e manchas de cinza espalhadas pelo chão aberto
for _ in range(30):
    cx, cy, r = R.randint(10, 118), R.randint(10, 118), R.uniform(1.8, 3.8)
    for y in range(int(cy - r - 2), int(cy + r + 3)):
        for x in range(int(cx - r - 2), int(cx + r + 3)):
            if livres(x, y) and g[y][x]['piso'] == 'basalto-chao' and not dentro_de_zona(x, y) and math.hypot(x - cx, y - cy) < r + 0.9 * suave(x, y, 2.5, 80): g[y][x]['piso'] = 'cinza'
miudos = 0
for _ in range(6000):
    if miudos >= 240: break
    x, y = R.randint(8, 118), R.randint(8, 118)
    if not livres(x, y) or dentro_de_zona(x, y) or perto_da_trilha(x, y, 1.6): continue
    perto_da_lava = any(eh_lava(g[y + dy][x + dx]) for dx in range(-3, 4) for dy in range(-3, 4) if ok(x + dx, y + dy))
    obj(x, y, R.choice(['ossos', 'ossos', 'cristal-brasa']) if perto_da_lava else R.choice(['rocha-pequena', 'rocha-pequena', 'ossos', 'cristal-brasa']))
    miudos += 1

# ---------------------------------------------------------------- tapar o que o circuito não alcança (nada de bolsão com bicho preso)
inicio = NASCER
vistos = {inicio}
fila = deque([inicio])
BARRA = {'pilar-obsidiana', 'estatua-obsidiana', 'caldeirao', 'bigorna', 'forno', 'vagonete', 'geiser', 'rocha', 'lingotes', 'caixa', 'bloco'}


def andavel(c): return c['parede'] is None or 'porta' in c['flags']


def livre_de_movel(c): return c['objeto'] not in BARRA


while fila:
    x, y = fila.popleft()
    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        n = (x + dx, y + dy)
        if ok(*n) and n not in vistos and andavel(g[n[1]][n[0]]) and livre_de_movel(g[n[1]][n[0]]): vistos.add(n); fila.append(n)
for y in range(H):
    for x in range(W):
        c = g[y][x]
        if (x, y) not in vistos and andavel(c) and livre_de_movel(c) and not (c['objeto'] == 'altar-extra'):
            if c['teto'] and c['piso'] == 'laje-obsidiana' and x > TX1: continue  # o cômodo do segredo, atrás da parede rachada
            c.update(parede='basalto', altura=1.5, flags=frozenset(), objeto=None, teto=None, piso='basalto-chao', dano=0)

# ---------------------------------------------------------------- verificação
erros = []
for a, b in zip(CIRCUITO, CIRCUITO[1:]):
    n = math.ceil(math.hypot(b[0] - a[0], b[1] - a[1]))
    for i in range(n):
        x, y = int(a[0] + 0.5 + (b[0] - a[0]) * i / n), int(a[1] + 0.5 + (b[1] - a[1]) * i / n)
        c = g[y][x]
        if not andavel(c) or not livre_de_movel(c) or c['dano'] or eh_lava(c): erros.append(('circuito', a, b, (x, y), c['piso'], c['parede'], c['objeto']))
        if c['parede'] and 'porta' not in c['flags']: erros.append(('circuito em parede', (x, y)))
assert g[MARCO[1]][MARCO[0]]['parede'] is None and g[MARCO[1]][MARCO[0]]['objeto'] is None
if erros:
    for e in erros[:25]: print('ERRO', e, file=sys.stderr)
    print(len(erros), 'erros no circuito', file=sys.stderr)

# ---------------------------------------------------------------- legenda e saída
def chave(c): return (c['piso'], c['parede'], c['altura'] if c['parede'] else None, c['flags'], c['objeto'], c['teto'], c['dano'])


pool = list("abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789!@$%&*+~<>?/;,-_^|(){}[]\"'") + list("ÀÁÂÃÄÅÆÇÈÉÊËÌÍÎÏÐÑÒÓÔÕÖØÙÚÛÜÝÞßàáâãäåæçèéêëìíîïðñòóôõöøùúûüýþÿ")
pool += [chr(c) for c in range(0x0100, 0x0250)]
fixos = {chave(novo()): '.', chave(dict(novo(), parede='basalto')): '#'}
leg, usados = {}, {}


def letra(k):
    if k not in usados:
        usados[k] = fixos.get(k) or pool.pop(0)
        leg[usados[k]] = k
    return usados[k]


linhas = [''.join(letra(chave(c)) for c in row) for row in g]


def attrs(k):
    piso, par, alt, flags, o, teto, dano = k
    a = [f'piso={piso}']
    if par: a += [f'parede={par}', f'altura={alt:g}']
    a += sorted(flags)
    if dano: a.append(f'dano={dano}')
    if o: a.append(f'objeto={o}')
    if teto: a.append(f'teto={teto}')
    return ' '.join(a)


sai = ['id: fornalha', 'nome: Fornalha', 'tema: fornalha', f'nascer: {NASCER[0]} {NASCER[1]}', f'marco: {MARCO[0]} {MARCO[1]}',
       'circuito: ' + ' '.join(f'{x},{y}' for x, y in CIRCUITO[:-1])]
sai += [f'lugar: {x} {y} {r} {nome}' for x, y, r, nome in LUGARES]
sai += ['legenda:'] + [f'{ch}: {attrs(k)}' for ch, k in sorted(leg.items(), key=lambda kv: (kv[0] not in '.#', list(usados.values()).index(kv[0])))]
sai += ['grade:'] + linhas
open(sys.argv[1], 'w').write('\n'.join(sai) + '\n')
print(len(leg), 'peças na legenda,', len(TRILHA), 'células de trilha', file=sys.stderr)

# ---------------------------------------------------------------- prévia (PNG sem biblioteca) em jogo/…/previa.png
if len(sys.argv) > 2:
    S = 6
    cores = {'magma': (255, 130, 20), 'crosta': (150, 70, 40), 'passarela': (140, 150, 170), 'cinza': (120, 114, 120), 'margem': (90, 50, 40), 'basalto-chao': (60, 54, 64),
             'laje-forja': (110, 100, 100), 'laje-obsidiana': (60, 50, 110), 'terra-mina': (110, 86, 60), 'trilho-h': (170, 140, 100), 'trilho-v': (170, 140, 100), 'enxofre': (210, 190, 60)}
    px = bytearray()
    for y in range(H * S):
        px.append(0)
        for x in range(W * S):
            c = g[y // S][x // S]
            col = cores.get(c['piso'], (200, 0, 200))
            if c['parede']:
                col = (30, 30, 36) if c['parede'] in ('basalto', 'obsidiana') else (150, 70, 50)
                if c['altura'] < 1.5: col = (90, 90, 100)
                if 'porta' in c['flags']: col = (240, 220, 80)
                if 'janela' in c['flags']: col = (120, 200, 230)
            if c['objeto'] and (x % S in range(1, S - 1)) and (y % S in range(1, S - 1)): col = (60, 220, 90) if c['objeto'] != 'barril-magma' else (255, 60, 60)
            if c['teto'] and not c['parede']: col = tuple(int(v * 0.8) for v in col)
            if any(abs(x / S - (a + 0.5)) < 0.3 and abs(y / S - (b + 0.5)) < 0.3 for a, b in TRILHA[::1]) and (x % 2 == 0): col = (255, 255, 255)
            px += bytes(col)
    raw = bytes(px)
    chunk = lambda t, d: struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xFFFFFFFF)
    open(sys.argv[2], 'wb').write(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', W * S, H * S, 8, 2, 0, 0, 0)) + chunk(b'IDAT', zlib.compress(raw, 6)) + chunk(b'IEND', b''))
