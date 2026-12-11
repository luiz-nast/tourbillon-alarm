"""Gera mapas/floresta.txt (128 x 128): a mata, sete lugares com nome ligados por um circuito e por trilhas que saem do marco.
Uso: python3 jogo/ferramentas/gera_floresta.py jogo/src/main/resources/mapas/floresta.txt [previa.png] [--entradas]
Tudo é determinístico (semente fixa): o mapa sai igual toda vez. Para mudar um lugar, mexa na função dele e rode de novo.
Convenção: x para a direita, y para baixo; um lugar tem um centro, um raio de clareira e três entradas (o circuito entra e sai, e uma trilha vem do marco)."""
import math
import random
import struct
import sys
import zlib

W = H = 128
rnd = random.Random(20261210)


class Cel:
    __slots__ = ("piso", "parede", "alt", "flags", "obj", "teto", "telhado")

    def __init__(self):
        self.piso = "folhagem"
        self.parede = None
        self.alt = 1.5
        self.flags = frozenset()
        self.obj = None
        self.teto = None
        self.telhado = None

    def chave(self):
        return (self.piso, self.parede, self.alt, tuple(sorted(self.flags)), self.obj, self.teto, self.telhado)


g = [[Cel() for _ in range(W)] for _ in range(H)]
reservado = [[False] * W for _ in range(H)]  # nada de árvore nem moita aqui
dentro = lambda x, y: 0 <= x < W and 0 <= y < H


def c(x, y):
    return g[y][x]


def ruido(escala, sal):
    r = random.Random(sal)
    n = int(2 * W / escala) + 3
    grade = [[r.random() for _ in range(n)] for _ in range(n)]

    def f(x, y):
        gx, gy = x / escala, y / escala
        ix, iy = int(gx), int(gy)
        fx, fy = gx - ix, gy - iy
        sx, sy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
        a = grade[iy][ix] * (1 - sx) + grade[iy][ix + 1] * sx
        b = grade[iy + 1][ix] * (1 - sx) + grade[iy + 1][ix + 1] * sx
        return a * (1 - sy) + b * sy
    return f


n_grande, n_media, n_fina = ruido(22, 1), ruido(9, 2), ruido(4, 3)
n_mata = lambda x, y: 0.5 * n_grande(x, y) + 0.32 * n_media(x, y) + 0.18 * n_fina(x, y)
n_campo = ruido(16, 4)
n_arv = ruido(18, 5)
n_moita = ruido(10, 6)


# ---------- geometria

def celulas_no_raio(cx, cy, r, irreg=0.0):
    """As células a menos de r do centro; com irreg > 0 a borda ondula (clareira de verdade, não um disco de compasso)."""
    for y in range(max(0, int(cy - r * 1.3 - 1)), min(H, int(cy + r * 1.3 + 2))):
        for x in range(max(0, int(cx - r * 1.3 - 1)), min(W, int(cx + r * 1.3 + 2))):
            k = 1 + irreg * (n_media(x * 0.8 + cx, y * 0.8 + cy) - 0.5) * 2 if irreg else 1
            if math.hypot(x + 0.5 - cx, y + 0.5 - cy) <= r * k:
                yield x, y


def amostras(pts, passo=0.5):
    for (ax, ay), (bx, by) in zip(pts, pts[1:]):
        n = max(1, int(math.hypot(bx - ax, by - ay) / passo))
        for i in range(n + 1):
            yield ax + (bx - ax) * i / n, ay + (by - ay) * i / n


def torcer(pts, forca, sal):
    """Põe um pontinho a mais entre cada par de pontos, fora da reta, para a trilha não ficar de régua."""
    r = random.Random(sal)
    saida = [pts[0]]
    for (ax, ay), (bx, by) in zip(pts, pts[1:]):
        comp = math.hypot(bx - ax, by - ay)
        for k in (1, 2):
            t = k / 3
            nx, ny = -(by - ay) / comp, (bx - ax) / comp
            d = r.uniform(-forca, forca)
            saida.append((ax + (bx - ax) * t + nx * d, ay + (by - ay) * t + ny * d))
        saida.append((bx, by))
    return saida


# ---------- o desenho do mapa (só números): lugares e rotas

HUB = (76, 62)
LAGO = (42, 62)
CIRCUITO = [(28, 100), (22, 86), (24, 72), (27, 62), (26, 48), (32, 36), (40, 28), (46, 26), (54, 24), (70, 18), (86, 21), (98, 28), (108, 31),
            (115, 44), (116, 62), (113, 82), (101, 90), (97, 98), (95, 106), (84, 109), (62, 106), (44, 108)]
CIRCUITO_FINO = torcer([(float(x), float(y)) for x, y in CIRCUITO + [CIRCUITO[0]]], 1.6, 11)
# o circuito do arquivo: os pontos do desenho (o anel), sem os pontinhos de torção, que servem só para escavar
ESPIGOES = {
    "titan-camp": [HUB, (86, 63), (98, 61), (106, 62), (116, 62)],
    "titan-tower": [HUB, (80, 54), (88, 44), (98, 34), (106, 25)],
    "tower-door": [(106, 25), (106, 31)],
    "titan-mill": [HUB, (80, 70), (86, 82), (91, 88), (97, 92)],
    "titan-glade": [HUB, (72, 72), (68, 86), (63, 102)],
    "titan-hamlet": [HUB, (66, 70), (56, 80), (46, 90), (40, 98), (34, 101)],
    "titan-bridge": [HUB, (70, 54), (62, 42), (54, 30), (50, 26)],
    "titan-lake": [HUB, (68, 62), (60, 62), (56, 62)],
    "ford": [(30, 14), (46, 10), (58, 14), (68, 18)],
}
ESPIGOES = {k: torcer([(float(x), float(y)) for x, y in v], 1.4, 20 + i) for i, (k, v) in enumerate(ESPIGOES.items())}

LUGARES = [
    ("Willow Hamlet", 29, 99, 15),
    ("Mirror Lake", 31, 63, 12),
    ("Mossy Bridge", 46, 26, 9),
    ("Hawk Watch", 106, 23, 12),
    ("Lost Camp", 107, 62, 12),
    ("Pinewood Sawmill", 98, 100, 15),
    ("Lantern Glade", 62, 106, 11),
    ("Old Crimson", HUB[0], HUB[1], 10),
]

# ---------- 1. a distância de cada célula à trilha mais perto

dtrilha = [[99.0] * W for _ in range(H)]


def marcar_trilha(pts):
    for x, y in amostras(pts, 0.5):
        for cx, cy in celulas_no_raio(x, y, 4.5):
            d = math.hypot(cx + 0.5 - x, cy + 0.5 - y)
            if d < dtrilha[cy][cx]:
                dtrilha[cy][cx] = d


marcar_trilha(CIRCUITO_FINO)
for pts in ESPIGOES.values():
    marcar_trilha(pts)

clareira = [[False] * W for _ in range(H)]
for nome, lx, ly, raio in LUGARES:
    for x, y in celulas_no_raio(lx, ly, raio, 0.22):
        clareira[y][x] = True

# ---------- 2. o terreno: chão, mata em manchas e a borda

for y in range(H):
    for x in range(W):
        cel = c(x, y)
        campo = n_campo(x, y)
        campo += rnd.uniform(-0.035, 0.035)
        cel.piso = "relva" if campo > 0.6 else "musgo" if campo < 0.26 else "folhagem"
        borda = min(x, y, W - 1 - x, H - 1 - y)
        mata = n_mata(x, y) > 0.585
        if borda < 4 + 3 * n_media(x, y) or (mata and dtrilha[y][x] > 3.4 and not clareira[y][x]):
            cel.parede = "mata"
            cel.alt = 1.5


def limpar(x, y):
    cel = c(x, y)
    cel.parede = None
    cel.obj = None
    cel.flags = frozenset()
    cel.teto = None
    cel.telhado = None
    cel.alt = 1.5


# a trilha: terra batida no meio, ombros limpos
for y in range(H):
    for x in range(W):
        if dtrilha[y][x] < 1.9:
            limpar(x, y)
            c(x, y).piso = "trilha"
            reservado[y][x] = True
        elif dtrilha[y][x] < 2.8:
            reservado[y][x] = True
            if c(x, y).parede:
                limpar(x, y)

# ---------- peças de desenho


def piso(x0, y0, x1, y1, p, teto=None):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            if dentro(x, y):
                c(x, y).piso = p
                if teto:
                    c(x, y).teto = teto
                reservado[y][x] = True


def parede(x, y, tex, alt=1.5, flags=(), telhado=None):
    cel = c(x, y)
    cel.parede, cel.alt, cel.flags, cel.telhado = tex, alt, frozenset(flags), telhado
    cel.obj = None
    reservado[y][x] = True


def moldura(x0, y0, x1, y1, tex, alt=1.5, telhado=None):
    for x in range(x0, x1 + 1):
        parede(x, y0, tex, alt, telhado=telhado)
        parede(x, y1, tex, alt, telhado=telhado)
    for y in range(y0, y1 + 1):
        parede(x0, y, tex, alt, telhado=telhado)
        parede(x1, y, tex, alt, telhado=telhado)


def porta(x, y, tex, p, teto=None, telhado=None):
    cel = c(x, y)
    cel.parede, cel.alt, cel.flags, cel.piso, cel.obj, cel.telhado = tex, 1.5, frozenset(["porta"]), p, None, telhado
    if teto:
        cel.teto = teto


def janela(x, y):
    c(x, y).flags = frozenset(["janela"])


def abertura(x, y, p, teto=None):
    cel = c(x, y)
    cel.parede, cel.flags, cel.obj, cel.piso, cel.telhado = None, frozenset(), None, p, None
    if teto:
        cel.teto = teto


def obj(x, y, o, esconde=False):
    if dtrilha[y][x] < 1.6:  # o miolo da trilha fica livre
        return
    cel = c(x, y)
    assert cel.parede is None or cel.parede == "agua", (x, y, o, cel.parede)
    cel.obj = o
    if esconde:
        cel.flags = frozenset(["esconde"])
    reservado[y][x] = True


def deco(x, y, o, folga=2.4):
    """Põe `o` só se a célula está livre e longe da trilha."""
    cel = c(x, y)
    if dentro(x, y) and cel.parede is None and cel.obj is None and dtrilha[y][x] > folga and cel.piso not in ("agua", "agua-rasa"):
        obj(x, y, o)


def limpa_disco(cx, cy, r, piso_=None):
    for x, y in celulas_no_raio(cx, cy, r, 0.22):
        limpar(x, y)
        if piso_:
            c(x, y).piso = piso_


# ---------- 3. a água: o lago, o riacho, a ponte, o píer

def agua():
    lx, ly = LAGO
    for y in range(H):
        for x in range(W):
            dx, dy = (x + 0.5 - lx) / 13.5, (y + 0.5 - ly) / 16.5
            r = math.hypot(dx, dy) + (n_fina(x * 1.3, y * 1.3) - 0.5) * 0.22
            if r < 0.80:
                limpar(x, y)
                c(x, y).piso = "agua"
                c(x, y).parede, c(x, y).alt = "agua", 0.5
            elif r < 0.93:
                limpar(x, y)
                c(x, y).piso = "agua-rasa"
            elif r < 1.12:
                limpar(x, y)
                c(x, y).piso = "areia-do-lago"
            if r < 1.12:
                reservado[y][x] = True
    # o riacho desce do norte até o lago, com um vau no meio e a ponte onde o circuito cruza
    curso = torcer([(46.0, -2.0), (47.0, 12.0), (45.5, 26.0), (46.0, 36.0), (43.0, 47.0)], 1.0, 31)
    for x, y in amostras(curso, 0.4):
        for cx, cy in celulas_no_raio(x, y, 2.4):
            d = math.hypot(cx + 0.5 - x, cy + 0.5 - y)
            if cy < 4:
                continue
            if d < 1.4:
                limpar(cx, cy)
                c(cx, cy).piso = "agua"
                c(cx, cy).parede, c(cx, cy).alt = "agua", 0.5
            elif d < 2.4 and c(cx, cy).parede != "agua":
                limpar(cx, cy)
                c(cx, cy).piso = "agua-rasa" if d < 1.9 else "areia-do-lago"
            reservado[cy][cx] = True
    # o vau (água rasa, dá para atravessar)
    for y in range(9, 14):
        for x in range(40, 54):
            if c(x, y).parede == "agua":
                c(x, y).parede, c(x, y).alt, c(x, y).piso = None, 1.5, "agua-rasa"
    # o banco de areia do lago: um vau no sul que liga as duas margens
    for y in range(73, 77):
        for x in range(28, 56):
            if c(x, y).parede == "agua":
                c(x, y).parede, c(x, y).alt, c(x, y).piso = None, 1.5, "agua-rasa"


agua()

# a ponte de pedra: o tabuleiro de lado a lado, parapeito baixo, pilares e rampas de pedra nas pontas
for x in range(41, 52):
    for y in range(24, 29):
        limpar(x, y)
        c(x, y).piso = "laje-da-ponte"
        reservado[y][x] = True
for x in range(42, 51):
    for y in (23, 29):  # sobre a água o parapeito sobe a 1,0 e vira o arco: acima da água de 0,5 a face dele aparece de fora
        sobre_a_agua = c(x, y).piso == "agua"
        parede(x, y, "ponte-arco" if sobre_a_agua else "pedra-musgo", 1.0 if sobre_a_agua else 0.5)
for x, y in [(41, 23), (51, 23), (41, 29), (51, 29)]:
    parede(x, y, "pedra-musgo", 1.5)
for x in (40, 52):
    obj(x, 23, "lampiao")
    obj(x, 29, "lampiao")
for x, y in [(40, 27), (40, 25), (52, 25), (52, 27)]:
    c(x, y).piso = "trilha"
obj(44, 22, "pedra-musgosa")
obj(48, 30, "pedra-musgosa")
obj(38, 24, "pedra-grande")
obj(55, 28, "pedra-grande")

# o píer: tabuado do lado oeste do lago para dentro da água
for x in range(26, 41):
    for y in (63, 64, 65):
        cel = c(x, y)
        cel.parede, cel.alt, cel.obj, cel.flags = None, 1.5, None, frozenset()
        cel.piso = "deck"
        reservado[y][x] = True
obj(33, 62, "barco")
c(33, 62).piso = "agua-rasa"
obj(39, 63, "lampiao")
obj(39, 65, "lampiao")
obj(30, 66, "pedra-musgosa")
for x, y in [(27, 56), (28, 57), (26, 70), (27, 71), (34, 49), (50, 52), (55, 58), (56, 68), (54, 72), (36, 76), (46, 77)]:
    if c(x, y).piso in ("areia-do-lago", "agua-rasa") and c(x, y).parede is None:
        obj(x, y, "junco")

# ---------- 4. o marco: a árvore vermelha gigante, com a clareira e as raízes em volta

limpa_disco(HUB[0], HUB[1], 10.5)
for x, y in celulas_no_raio(HUB[0], HUB[1], 10.5):
    c(x, y).piso = "relva" if math.hypot(x + 0.5 - HUB[0], y + 0.5 - HUB[1]) > 5 else "musgo"
    reservado[y][x] = True
ARVORE = (HUB[0], HUB[1] - 4)
for dx in range(-1, 2):
    for dy in range(-1, 2):
        if (dx, dy) != (0, 1):  # o lado do sul fica aberto: dá para chegar ao pé do tronco
            c(ARVORE[0] + dx, ARVORE[1] + dy).obj = "raiz" if (dx, dy) != (0, 0) else "arvore-gigante"
MARCO = (HUB[0], HUB[1] + 3)
for a in range(0, 360, 40):
    x, y = int(HUB[0] + 7.5 * math.cos(math.radians(a))), int(HUB[1] + 7.5 * math.sin(math.radians(a)))
    deco(x, y, rnd.choice(["pedra-musgosa", "pedra-grande", "toco"]), 3.2)

# ---------- 5. a vila: três cabanas de verdade


def cabana(x0, y0, x1, y1, porta_em, janelas, divisoria=None, piso_="tabua"):
    """Uma cabana: paredes de tora, telhado de tábua, forro de madeira, janelas; `divisoria` = (eixo, posição, porta) parte em dois cômodos."""
    moldura(x0, y0, x1, y1, "cabana", telhado="telha-madeira")
    piso(x0 + 1, y0 + 1, x1 - 1, y1 - 1, piso_, "forro-madeira")
    for x, y in janelas:
        janela(x, y)
    px, py = porta_em
    porta(px, py, "porta", piso_, "forro-madeira", telhado="telha-madeira")
    if divisoria:
        eixo, pos, pp = divisoria
        if eixo == "x":
            for y in range(y0 + 1, y1):
                parede(pos, y, "tabua-parede")
                c(pos, y).teto = "forro-madeira"
            porta(pos, pp, "porta-interna", piso_, "forro-madeira")
        else:
            for x in range(x0 + 1, x1):
                parede(x, pos, "tabua-parede")
                c(x, pos).teto = "forro-madeira"
            porta(pos, pp, "porta-interna", piso_, "forro-madeira")


def vila():
    cx, cy = 29, 99
    limpa_disco(cx, cy, 15, "relva")
    for x, y in celulas_no_raio(cx, cy, 15):
        reservado[y][x] = True
    # a rua é o próprio circuito: a praça de terra batida fica no cotovelo dele, com o poço
    for x, y in celulas_no_raio(cx + 2, cy + 1, 5):
        c(x, y).piso = "trilha"
    obj(cx + 3, cy - 1, "poco")
    obj(cx + 5, cy + 3, "lampiao")
    obj(cx - 3, cy - 3, "lampiao")
    # cabana A, da família, a oeste da rua: dois cômodos (quarto e sala), lareira, mesa posta
    cabana(8, 89, 19, 98, (19, 93), [(10, 89), (13, 89), (17, 89), (8, 92), (8, 95), (11, 98), (17, 98), (19, 90), (19, 96)], divisoria=("x", 13, 94))
    for x, y, o in [(9, 90, "cama"), (10, 90, "cama"), (9, 97, "estante"), (10, 97, "estante"), (12, 90, "criado-mudo"), (12, 94, "cadeira"), (9, 93, "planta"),
                    (15, 90, "lareira"), (16, 90, "lareira"), (18, 92, "mesa"), (17, 92, "mesa"), (16, 93, "cadeira"), (18, 94, "cadeira"), (17, 97, "banco"),
                    (18, 97, "caixa"), (15, 97, "balcao-cozinha"), (16, 97, "fogao"), (14, 97, "balcao-cozinha")]:
        obj(x, y, o)
    # cabana B, do caçador, a leste: um cômodo, lareira, cama, estante, mesa
    cabana(30, 86, 39, 94, (30, 90), [(32, 86), (35, 86), (38, 86), (39, 89), (39, 92), (34, 94), (37, 94), (30, 88), (30, 92)])
    for x, y, o in [(31, 87, "cama"), (32, 87, "cama"), (38, 87, "lareira"), (37, 87, "lareira"), (31, 93, "estante"), (32, 93, "estante"), (38, 93, "caixa"), (38, 92, "barril"),
                    (35, 90, "mesa"), (34, 90, "mesa"), (34, 92, "cadeira"), (36, 92, "cadeira"), (31, 89, "criado-mudo")]:
        obj(x, y, o)
    # cabana C, o celeiro, ao sul: fardos, barris, caixas, uma bancada
    cabana(22, 106, 33, 113, (27, 106), [(24, 106), (31, 106), (22, 109), (33, 110), (24, 113), (31, 113)], piso_="serragem")
    for x, y, o in [(23, 107, "caixa"), (23, 108, "caixa"), (24, 107, "barril"), (32, 107, "barril"), (32, 108, "barril"), (32, 112, "toras"), (31, 112, "toras"),
                    (23, 112, "pranchas"), (24, 112, "pranchas"), (27, 110, "serra"), (23, 110, "balcao-caixa"), (29, 112, "caixa")]:
        obj(x, y, o)
    # o terreiro: cerca baixa de um lado, lenha e uma horta de moitas
    for x in range(8, 19):
        parede(x, 104, "cerca-rustica", 0.5)
    for y in range(104, 111):
        parede(8, y, "cerca-rustica", 0.5)
    c(13, 104).parede = None
    c(8, 108).parede = None
    for x, y in [(10, 106), (11, 107), (14, 106), (15, 108), (12, 109)]:
        obj(x, y, "moita", esconde=True)
    for x, y, o in [(41, 99, "toras"), (42, 99, "toras"), (41, 105, "tronco"), (44, 96, "barril"), (4, 96, "pedra-grande"), (5, 90, "pedra-musgosa"), (20, 86, "toco"), (6, 101, "toco")]:
        deco(x, y, o, 2.4)


vila()

# ---------- 6. a serraria: galpão aberto, mesas de serra, pátio de toras


def serraria():
    cx, cy = 98, 100
    limpa_disco(cx, cy, 15, "folhagem")
    for x, y in celulas_no_raio(cx, cy, 15):
        reservado[y][x] = True
        dx = max(88 - x, 0, x - 107)
        dy = max(94 - y, 0, y - 103)
        perto = math.hypot(dx, dy)
        if perto < 2 + 3 * n_media(x, y) or (perto < 7 and rnd.random() < 0.3 * (7 - perto) / 7):
            c(x, y).piso = "serragem"
        elif rnd.random() < 0.3:
            c(x, y).piso = "relva"
    moldura(88, 94, 107, 103, "serraria", telhado="telha-madeira")
    piso(89, 95, 106, 102, "serragem", "forro-madeira")
    # cinco aberturas: duas de cada lado comprido e uma em cada ponta (o circuito e a trilha entram por elas)
    for x in (93, 94, 95, 96, 97, 100, 101, 102):
        abertura(x, 103, "serragem", "forro-madeira")
    for x in (95, 96, 97, 98, 99):
        abertura(x, 94, "serragem", "forro-madeira")
    for y in (97, 98, 99):
        abertura(88, y, "serragem", "forro-madeira")
        abertura(107, y, "serragem", "forro-madeira")
    # a viga do meio: dois pilares e a mesa de serra grande
    for x in (91, 104):
        parede(x, 98, "serraria")
    for x, y, o in [(93, 97, "serra"), (99, 97, "serra"), (102, 100, "serra"), (91, 96, "toras"), (91, 97, "toras"), (90, 101, "pranchas"), (91, 101, "pranchas"),
                    (105, 96, "pranchas"), (105, 101, "toras"), (104, 96, "barril"), (97, 101, "caixa"), (96, 101, "caixa"), (95, 96, "tronco"), (89, 95, "barril")]:
        obj(x, y, o)
    # o pátio de toras: fileiras que servem de cobertura
    for x, y in [(86, 89), (87, 89), (88, 89), (95, 89), (96, 89), (97, 89), (110, 89), (111, 89), (84, 104), (84, 105), (85, 105), (110, 106), (111, 106), (112, 106),
                 (86, 111), (87, 111), (102, 110), (103, 110), (104, 110)]:
        deco(x, y, "toras", 2.4)
    for x, y in [(90, 88), (92, 107), (106, 108), (112, 94), (84, 95), (112, 100), (94, 112), (100, 111), (82, 100)]:
        deco(x, y, rnd.choice(["tronco", "toco", "pranchas"]), 2.4)
    obj(108, 92, "lampiao")
    obj(87, 92, "lampiao")


serraria()

# ---------- 7. o acampamento abandonado


def acampamento():
    cx, cy = 106, 62
    limpa_disco(cx, cy, 12, "folhagem")
    for x, y in celulas_no_raio(cx, cy, 12):
        reservado[y][x] = True
        if math.hypot(x + 0.5 - cx, y + 0.5 - cy) < 5:
            c(x, y).piso = "trilha"
    obj(cx, cy - 4, "fogueira")  # o miolo do lugar é a trilha, que fica livre: a fogueira fica ao lado dela
    for dx, dy in [(-2, -4), (2, -3), (0, -6), (-1, -2)]:
        obj(cx + dx, cy + dy, "tronco" if dx else "toco")
    for x, y in [(101, 57), (111, 57), (102, 67), (111, 67)]:
        obj(x, y, "barraca")
    obj(99, 64, "carroca")
    for x, y in [(97, 67), (98, 67), (97, 68), (112, 61), (113, 62), (112, 63), (106, 55), (107, 55), (106, 69), (105, 69), (112, 54), (113, 70)]:
        deco(x, y, rnd.choice(["caixa", "barril", "caixa", "lixeira"]), 2.4)
    for x in range(97, 120):
        if dtrilha[53][x] > 2.4 and x % 3 != 0:
            parede(x, 53, "cerca-rustica", 0.5)
    for y in range(70, 74):
        for x in range(100, 118):
            if y == 70 and dtrilha[y][x] > 2.4 and x % 4 != 0:
                parede(x, y, "cerca-rustica", 0.5)
    deco(102, 61, "lampiao", 2.0)
    deco(110, 63, "lampiao", 2.0)


acampamento()

# ---------- 8. a clareira dos cogumelos que brilham


def clareira_dos_cogumelos():
    cx, cy = 62, 106
    limpa_disco(cx, cy, 11.5, "micelio")
    for x, y in celulas_no_raio(cx, cy, 11.5):
        reservado[y][x] = True
        d = math.hypot(x + 0.5 - cx, y + 0.5 - cy)
        if d > 8.6:
            c(x, y).piso = "musgo"
        if dtrilha[y][x] < 1.9:
            c(x, y).piso = "micelio" if d < 8 else "trilha"
    anel = [(cx + 8 * math.cos(math.radians(a)), cy + 8 * math.sin(math.radians(a))) for a in range(0, 360, 36)]
    for i, (x, y) in enumerate(anel):
        xi, yi = int(x), int(y)
        deco(xi, yi, "cogumelo-gigante", 3.0)
    for _ in range(80):
        a, r = rnd.uniform(0, 6.28), rnd.uniform(1, 10)
        x, y = int(cx + r * math.cos(a)), int(cy + r * math.sin(a))
        if dentro(x, y) and c(x, y).obj is None and c(x, y).parede is None and dtrilha[y][x] > 2.2 and c(x, y).piso != "agua":
            obj(x, y, "cogumelo")
    for x, y in [(59, 102), (66, 104), (60, 110), (65, 109)]:
        deco(x, y, "pedra-musgosa", 2.4)


clareira_dos_cogumelos()

# ---------- 9. a torre de vigia, num afloramento de rocha


def torre():
    cx, cy = 106, 20
    limpa_disco(cx, cy, 12.5, "folhagem")
    for x, y in celulas_no_raio(cx, cy, 17):  # sem árvore nem moita até 17 células: a torre inteira se vê da trilha ao sul
        reservado[y][x] = True
        d = math.hypot(x + 0.5 - cx, y + 0.5 - cy)
        if d < 7:
            c(x, y).piso = "musgo" if rnd.random() < 0.4 else "folhagem"
    # o anel de rocha com três passagens (oeste, sul e sudoeste)
    for a in range(0, 360):
        for r in (8.4, 9.2):
            x, y = int(cx + r * math.cos(math.radians(a))), int(cy + r * math.sin(math.radians(a)))
            if dentro(x, y) and dtrilha[y][x] > 2.9:
                parede(x, y, "rocha", 1.5)
    # a torre: sete por sete, pedra com musgo, janelas estreitas, porta ao sul, chão de tábua
    moldura(cx - 3, cy - 3, cx + 3, cy + 3, "pedra-musgo", telhado="telha-madeira")
    piso(cx - 2, cy - 2, cx + 2, cy + 2, "deck", "forro-madeira")
    porta(cx, cy + 3, "porta", "deck", "forro-madeira", telhado="telha-madeira")
    for x, y in [(cx - 1, cy - 3), (cx + 1, cy - 3), (cx - 3, cy), (cx + 3, cy), (cx - 1, cy + 3), (cx + 1, cy + 3), (cx - 3, cy - 2), (cx + 3, cy + 2)]:
        janela(x, y)
    obj(cx, cy, "torre-de-vigia")
    for x, y, o in [(cx - 2, cy - 2, "barril"), (cx + 2, cy - 2, "caixa"), (cx + 2, cy + 2, "caixa"), (cx - 2, cy + 2, "banco"), (cx - 2, cy + 1, "lampiao")]:
        obj(x, y, o)
    # rochas e pinheiros baixos em volta
    for x, y in [(98, 16), (99, 28), (113, 28), (114, 15), (110, 12), (101, 12), (115, 22)]:
        deco(x, y, "pedra-grande", 2.6)
    deco(cx - 4, cy + 6, "lampiao", 2.0)
    deco(cx + 4, cy + 6, "lampiao", 2.0)


torre()

# ---------- 10. um segredo: o cofre de pedra atrás da parede rachada (altar extra)


def cofre():
    x0, y0 = 118, 84
    for x, y in celulas_no_raio(x0 + 2, y0 + 2, 5):
        limpar(x, y)
        reservado[y][x] = True
    moldura(x0, y0, x0 + 4, y0 + 4, "pedra-musgo", telhado="telha-madeira")
    piso(x0 + 1, y0 + 1, x0 + 3, y0 + 3, "laje-da-ponte", "forro-madeira")
    parede(x0, y0 + 2, "rachada-pedra", 1.5, flags=["quebravel"])
    obj(x0 + 1, y0 + 2, "altar-extra")
    obj(x0 + 3, y0 + 1, "caixa")
    obj(x0 + 3, y0 + 3, "barril")
    c(x0 - 1, y0 + 2).piso = "trilha"


cofre()

# ---------- 11. espalhar: árvores (três tipos, dois tamanhos), moitas, pedras, troncos, samambaias


def arvore(x, y):
    t = n_arv(x * 1.1, y * 1.1)
    if t < 0.38:
        return "pinheiro-alto" if rnd.random() < 0.3 else "pinheiro"
    if t < 0.62:
        return "carvalho-velho" if rnd.random() < 0.25 else "carvalho"
    return "betula-nova" if rnd.random() < 0.3 else "betula"


def livre_para_arvore(x, y):
    cel = c(x, y)
    return cel.parede is None and cel.obj is None and not reservado[y][x] and cel.piso not in ("agua", "agua-rasa", "areia-do-lago", "deck", "trilha", "micelio") and not cel.flags


def vizinho_obj(x, y):
    return any(dentro(x + dx, y + dy) and g[y + dy][x + dx].obj in ("pinheiro", "pinheiro-alto", "carvalho", "carvalho-velho", "betula", "betula-nova") for dx in (-1, 0, 1) for dy in (-1, 0, 1))


def mancha_de_moita(cx, cy, r, dens):
    for x, y in celulas_no_raio(cx, cy, r):
        cel = c(x, y)
        if cel.parede is None and cel.obj is None and cel.piso in ("folhagem", "musgo", "relva") and dtrilha[y][x] > 2.2 and not cel.flags and math.hypot(x + 0.5 - 29, y + 0.5 - 99) > 12 and rnd.random() < dens:  # a rua da vila fica limpa
            cel.obj = "moita"
            cel.flags = frozenset(["esconde"])
            reservado[y][x] = True


# moitas coladas ao circuito, uma a cada ~6 células, alternando o lado: a emboscada do Espreita (a regra o leva à moita mais perto, a até 4 células)
_lado = 1
_anel = [(float(a) + 0.5, float(b) + 0.5) for a, b in CIRCUITO + [CIRCUITO[0]]]
for (ax, ay), (bx, by) in zip(_anel, _anel[1:]):
    comp = math.hypot(bx - ax, by - ay)
    n = max(1, int(comp / 6))
    for i in range(n):
        t = (i + 0.5) / n
        _lado = -_lado
        mancha_de_moita(ax + (bx - ax) * t - (by - ay) / comp * 3.0 * _lado, ay + (by - ay) * t + (bx - ax) / comp * 3.0 * _lado, 1.8, 0.95)

for y in range(H):
    for x in range(W):
        if not livre_para_arvore(x, y) or dtrilha[y][x] < 3.0:
            continue
        dens = 0.075 + 0.07 * n_moita(x * 1.7, y * 1.7)
        if clareira[y][x]:
            dens *= 0.35
        if rnd.random() < dens and not vizinho_obj(x, y):
            obj(x, y, arvore(x, y))

# as bordas das manchas de mata ganham árvores por cima, para a mata parecer alta
for y in range(1, H - 1):
    for x in range(1, W - 1):
        cel = c(x, y)
        if cel.parede is None and cel.obj is None and not reservado[y][x] and any(g[y + dy][x + dx].parede == "mata" for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))) and rnd.random() < 0.3 and dtrilha[y][x] > 3.0 and not vizinho_obj(x, y):
            obj(x, y, arvore(x, y))


# moitas à beira das trilhas (emboscada) e campos de moita entre as rotas
for t in range(1400):
    x, y = rnd.randrange(6, W - 6), rnd.randrange(6, H - 6)
    d = dtrilha[y][x]
    if 2.4 < d < 5.2 and not clareira[y][x] and rnd.random() < 0.12 and c(x, y).parede is None:
        mancha_de_moita(x, y, rnd.uniform(1.8, 3.0), 0.92)
for cx, cy, r in [(60, 46, 6), (88, 72, 6), (58, 88, 6), (84, 36, 5), (70, 100, 5), (14, 74, 5), (60, 18, 5), (92, 52, 5)]:
    mancha_de_moita(cx, cy, r, 0.88)

for y in range(H):
    for x in range(W):
        cel = c(x, y)
        if cel.parede is None and cel.obj is None and not cel.flags and cel.piso in ("folhagem", "musgo", "relva") and dtrilha[y][x] > 2.0 and not reservado[y][x]:
            r = rnd.random()
            if r < 0.018:
                cel.obj = rnd.choice(["pedra-musgosa", "pedra-grande", "tronco", "toco"])
            elif r < 0.05:
                cel.obj = "samambaia"

# ---------- 12. consertos: nada de bolsão, nada de objeto dentro de parede


def passavel(x, y):
    cel = c(x, y)
    o = cel.obj
    barra = o in BARRAM
    return (cel.parede is None or "porta" in cel.flags) and not barra


BARRAM = {"pinheiro", "pinheiro-alto", "carvalho", "carvalho-velho", "betula", "betula-nova", "arvore-gigante", "tronco", "toco", "raiz", "pedra-grande", "pedra-musgosa", "cogumelo-gigante", "toras",
          "pranchas", "serra", "barraca", "carroca", "poco", "barco", "lareira", "torre-de-vigia", "mesa", "cama", "estante", "balcao-cozinha", "fogao", "balcao-caixa", "banco", "sofa"}


def componentes():
    visto = [[False] * W for _ in range(H)]
    comps = []
    for y in range(H):
        for x in range(W):
            if visto[y][x] or not passavel(x, y):
                continue
            pilha, comp = [(x, y)], []
            visto[y][x] = True
            while pilha:
                px, py = pilha.pop()
                comp.append((px, py))
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    nx, ny = px + dx, py + dy
                    if dentro(nx, ny) and not visto[ny][nx] and passavel(nx, ny):
                        visto[ny][nx] = True
                        pilha.append((nx, ny))
            comps.append(comp)
    return comps


for comp in sorted(componentes(), key=len)[:-1]:
    if len(comp) > 400:
        print("aviso: um pedaço de", len(comp), "células fica isolado em", comp[0], file=sys.stderr)
    for x, y in comp:
        cel = c(x, y)
        if cel.obj is None and not cel.teto and cel.piso not in ("agua", "agua-rasa"):
            cel.parede, cel.alt, cel.flags = "mata", 1.5, frozenset()

# decoração sem acesso (árvore dentro de um miolo de mata) sai: todo objeto precisa de um vizinho que o jogador alcance
principal = max(componentes(), key=len)
alcancavel = {(x, y) for x, y in principal}
for y in range(H):
    for x in range(W):
        cel = c(x, y)
        if cel.obj and cel.obj not in ("altar-extra", "arvore-gigante", "raiz", "torre-de-vigia") and (x, y) not in alcancavel \
                and not any((x + dx, y + dy) in alcancavel for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
            cel.obj = None

# o circuito, o ponto de nascer e o marco (onde o chefe nasce)
NASCER = (34, 101)
OLHAR = -41  # graus (0 = leste, y para baixo): de frente para a vila, com a árvore vermelha ao fundo
for x, y in (NASCER, MARCO):
    assert passavel(x, y), (x, y, c(x, y).obj, c(x, y).parede)
for pts in [CIRCUITO + [CIRCUITO[0]]]:
    for x, y in amostras([(float(a) + 0.5, float(b) + 0.5) for a, b in pts], 0.25):
        assert passavel(int(x), int(y)), ("o circuito passa por obstáculo em", int(x), int(y), c(int(x), int(y)).obj, c(int(x), int(y)).parede)

# ---------- 13. saída: legenda gerada e grade

ALFABETO = list("abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789.,;!?@$%&*+-=/\\<>^_~|()[]{}\"'`#") + [chr(i) for i in range(0xC0, 0x250)]
legenda = {}
linhas = []
for y in range(H):
    linha = []
    for x in range(W):
        k = c(x, y).chave()
        if k not in legenda:
            legenda[k] = ALFABETO[len(legenda)]
        linha.append(legenda[k])
    linhas.append("".join(linha))


def texto_da_legenda(k):
    piso_, parede_, alt, flags, o, teto, telhado = k
    partes = [f"piso={piso_}"]
    if parede_:
        partes.append(f"parede={parede_}")
        partes.append(f"altura={alt:g}")
    partes += list(flags)
    if o:
        partes.append(f"objeto={o}")
    if teto:
        partes.append(f"teto={teto}")
    if telhado:
        partes.append(f"telhado={telhado}")
    return " ".join(partes)


args = [a for a in sys.argv[1:] if not a.startswith("--")]
saida = args[0] if args else "floresta.txt"
cab = ["id: floresta", "nome: Forest", "tema: floresta", f"nascer: {NASCER[0]} {NASCER[1]}", f"olhar: {OLHAR}", f"marco: {MARCO[0]} {MARCO[1]}",
       "circuito: " + " ".join(f"{x},{y}" for x, y in CIRCUITO)]
cab += [f"lugar: {x} {y} {r} {nome}" for nome, x, y, r in LUGARES]
with open(saida, "w", encoding="utf-8") as f:
    f.write("\n".join(cab) + "\nlegenda:\n")
    f.write("\n".join(f"{ch}: {texto_da_legenda(k)}" for k, ch in legenda.items()) + "\ngrade:\n")
    f.write("\n".join(linhas) + "\n")
print(f"{saida}: {W}x{H}, {len(legenda)} tipos de célula", file=sys.stderr)

# ---------- 14. prévia vista de cima (PNG), para o olho de quem desenha

if len(args) > 1:
    E = 6
    cores = {"relva": (96, 156, 70), "folhagem": (84, 100, 52), "musgo": (60, 120, 70), "trilha": (170, 130, 90), "agua": (40, 100, 150), "agua-rasa": (110, 180, 190),
             "areia-do-lago": (200, 184, 130), "deck": (150, 120, 90), "laje-da-ponte": (170, 170, 160), "serragem": (214, 186, 130), "micelio": (30, 150, 140),
             "tabua": (150, 100, 60), "forro": (0, 0, 0)}
    px = bytearray()
    for y in range(H):
        linha = bytearray()
        for x in range(W):
            cel = c(x, y)
            col = cores.get(cel.piso, (120, 120, 120))
            if cel.parede:
                col = {"mata": (20, 60, 30), "rocha": (110, 110, 110), "agua": (30, 80, 130), "cabana": (120, 70, 40), "serraria": (140, 120, 90), "pedra-musgo": (130, 140, 120),
                       "cerca-rustica": (160, 120, 80)}.get(cel.parede, (90, 60, 40))
                if "porta" in cel.flags:
                    col = (230, 190, 90)
            elif cel.obj:
                col = {"moita": (40, 140, 60), "arvore-gigante": (255, 40, 40), "cogumelo": (80, 255, 220), "cogumelo-gigante": (80, 255, 220)}.get(cel.obj, (30, 90, 40) if "inheiro" in cel.obj or "carv" in cel.obj or "betul" in cel.obj else (200, 180, 160))
            linha += bytes(col) * E
        for _ in range(E):
            px += b"\x00" + bytes(linha)
    png = b"\x89PNG\r\n\x1a\n"
    def pedaco(t, d):
        return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d))
    png += pedaco(b"IHDR", struct.pack(">IIBBBBB", W * E, H * E, 8, 2, 0, 0, 0)) + pedaco(b"IDAT", zlib.compress(bytes(px), 6)) + pedaco(b"IEND", b"")
    open(args[1], "wb").write(png)


def arcos(lx, ly, r, ok):
    """Quantos trechos separados da circunferência de raio r em volta do lugar têm células `ok` (as entradas)."""
    passos = 360
    marcas = [ok(c(int(lx + 0.5 + r * math.cos(2 * math.pi * i / passos)), int(ly + 0.5 + r * math.sin(2 * math.pi * i / passos)))) for i in range(passos)]
    return sum(1 for i in range(passos) if marcas[i] and not marcas[i - 1])


if "--entradas" in sys.argv:
    for nome, lx, ly, raio in LUGARES:
        print(nome, [arcos(lx, ly, raio * f, lambda cel: cel.piso in ("trilha", "deck", "laje-da-ponte") and cel.parede is None) for f in (0.5, 0.6, 0.7, 0.8, 0.9, 1.0, 1.1, 1.2)], file=sys.stderr)
