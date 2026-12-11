"""Gera mapas/cidade.txt (192 x 192): ruas, quarteirões, casas, 8 lugares com nome e o circuito entre eles.
Uso: python3 jogo/ferramentas/gera_cidade.py jogo/src/main/resources/mapas/cidade.txt [prévia.txt]
A legenda tem uma linha por tipo de célula (passa de 300), por isso o mapa vem de retângulos e móveis, como a vitrine.
O circuito sai de um BFS entre os pontos de passagem, simplificado onde a reta é livre (as mesmas contas da `Mapa.trilha`)."""
import math
import sys
from collections import deque

W = H = 192
# ---- as colunas e as linhas da cidade (x0, x1) e (y0, y1), incluindo a borda de 1 célula
C1, S1, C2, S2, C3, S3, C4 = (1, 38), (39, 49), (50, 87), (88, 98), (99, 136), (137, 147), (148, 190)
R1_, R1, R2_, AV, R3_, R2, R4_ = (1, 34), (35, 45), (46, 79), (80, 97), (98, 131), (132, 142), (143, 190)

BARRA = {'mesa', 'escrivaninha', 'mesa-professora', 'sofa', 'cama', 'estante', 'geladeira', 'fogao', 'balcao-cozinha', 'balcao-caixa', 'prateleira',
         'bomba', 'bloco', 'banco', 'poste', 'carro-parado', 'carro-parado-azul', 'carro-parado-amarelo', 'fonte', 'arvore-praca', 'cacamba',
         'totem-posto', 'torre-acesa'}


def novo(piso='grama'):
    return dict(piso=piso, parede=None, altura=1.5, flags=frozenset(), objeto=None, teto=None, telhado=None)


g = [[novo() for _ in range(W)] for _ in range(H)]


def dentro(x, y): return 0 <= x < W and 0 <= y < H


def piso(x0, y0, x1, y1, p, teto=None):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            g[y][x]['piso'] = p
            if teto: g[y][x]['teto'] = teto


def teto(x0, y0, x1, y1, t):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1): g[y][x]['teto'] = t


def parede(x, y, tex, altura=1.5, flags=(), telhado=None):
    g[y][x].update(parede=tex, altura=altura, flags=frozenset(flags), telhado=telhado, objeto=None)


def moldura(x0, y0, x1, y1, tex, altura=1.5, telhado=None):
    for x in range(x0, x1 + 1): parede(x, y0, tex, altura, telhado=telhado); parede(x, y1, tex, altura, telhado=telhado)
    for y in range(y0, y1 + 1): parede(x0, y, tex, altura, telhado=telhado); parede(x1, y, tex, altura, telhado=telhado)


def linha_h(x0, x1, y, tex, altura=1.5, telhado=None):
    for x in range(x0, x1 + 1): parede(x, y, tex, altura, telhado=telhado)


def linha_v(x, y0, y1, tex, altura=1.5, telhado=None):
    for y in range(y0, y1 + 1): parede(x, y, tex, altura, telhado=telhado)


def porta(x, y, tex, p, telhado=None):
    g[y][x].update(parede=tex, altura=1.5, flags=frozenset(['porta']), piso=p, telhado=telhado, objeto=None)


def vao(x, y, p):  # abertura sem porta
    g[y][x].update(parede=None, flags=frozenset(), piso=p, telhado=None, objeto=None)


def janela(x, y):
    assert g[y][x]['parede'] and 'porta' not in g[y][x]['flags'], ('janela fora de parede', x, y)
    g[y][x]['flags'] = frozenset(['janela'])


def obj(x, y, o, forcar=False):
    c = g[y][x]
    assert dentro(x, y) and c['parede'] is None and (c['objeto'] is None or forcar), (x, y, o, c['objeto'], c['parede'])
    c['objeto'] = o


def tenta(x, y, o):
    if dentro(x, y) and g[y][x]['parede'] is None and g[y][x]['objeto'] is None and g[y][x]['piso'] not in ('asfalto', 'faixa', 'faixa-h', 'av-pontilhada-h', 'zebra', 'zebra-h'):
        g[y][x]['objeto'] = o
        return True
    return False


def livre(x, y): return dentro(x, y) and g[y][x]['parede'] is None and g[y][x]['objeto'] is None


# ---- ruas
def avenida(x0, x1):
    piso(x0, 80, x1, 97, 'passeio')
    piso(x0, 83, x1, 94, 'asfalto')
    piso(x0, 85, x1, 85, 'av-pontilhada-h'); piso(x0, 92, x1, 92, 'av-pontilhada-h')
    piso(x0, 88, x1, 89, 'canteiro')


# a grade de ruas: primeiro as calçadas de todas, depois o asfalto (o cruzamento fica de asfalto, com os cantos de calçada)
def ruas():
    ns = [S1, S2, S3]
    for s in ns: piso(s[0], 1, s[0] + 10, H - 2, 'passeio')
    for r in (R1, R2): piso(1, r[0], W - 2, r[0] + 10, 'passeio')
    piso(1, 80, W - 2, 97, 'passeio')
    for s in ns:
        piso(s[0] + 3, 1, s[0] + 7, H - 2, 'asfalto'); piso(s[0] + 5, 1, s[0] + 5, H - 2, 'faixa')
    for r in (R1, R2):
        piso(1, r[0] + 3, W - 2, r[0] + 7, 'asfalto'); piso(1, r[0] + 5, W - 2, r[0] + 5, 'faixa-h')
    piso(1, 83, W - 2, 94, 'asfalto')
    piso(1, 85, W - 2, 85, 'av-pontilhada-h'); piso(1, 92, W - 2, 92, 'av-pontilhada-h')
    piso(1, 88, W - 2, 89, 'canteiro')
    # cruzamentos: o miolo é asfalto liso (sem faixa do outro sentido) e há faixa de pedestre nas bocas
    for s in ns:
        for r in (R1, R2):
            piso(s[0] + 3, r[0] + 3, s[0] + 7, r[0] + 7, 'asfalto')
        piso(s[0] + 3, 83, s[0] + 7, 94, 'asfalto')
        # o canteiro abre no cruzamento: refúgio de pedestre, mas o meio continua pista
        piso(s[0] + 3, 88, s[0] + 7, 89, 'asfalto')
    for s in ns:
        for yy in (R1[0], R1[0] + 1, R2[0], R2[0] + 1, R1[0] + 9, R1[0] + 10, R2[0] + 9, R2[0] + 10, 80, 81, 96, 97):
            piso(s[0] + 3, yy, s[0] + 7, yy, 'zebra-h')
    for r in (R1, R2):
        for xx in tuple(s[0] + d for s in ns for d in (0, 1, 9, 10)):
            piso(xx, r[0] + 3, xx, r[0] + 7, 'zebra')
    for s in ns:
        for xx in (s[0], s[0] + 1, s[0] + 9, s[0] + 10):
            piso(xx, 83, xx, 94, 'zebra')
            piso(xx, 85, xx, 85, 'zebra'); piso(xx, 92, xx, 92, 'zebra')


# ---- peças reutilizáveis
def predio(x0, y0, x1, y1, fachada, p, t, telhado='laje'):
    moldura(x0, y0, x1, y1, fachada, telhado=telhado)
    piso(x0 + 1, y0 + 1, x1 - 1, y1 - 1, p, t)


def janelas(pts):
    for x, y in pts: janela(x, y)


def moveis(lista):
    for x, y, o in lista: obj(x, y, o)


def arvores(pts):
    for x, y in pts: tenta(x, y, 'arvore-praca')


# ---- a casa (12 x 10, de frente para o sul; `norte` espelha em y e `esp` em x). Três plantas: A (quatro cômodos), B (planta aberta) e C (em L, com o canto nordeste virado quintal)
def casa(x0, y0, planta='A', fach='casa-tijolo', norte=False, esp=False):
    L = {}

    def c(x, y, **kw): L.setdefault((x, y), {}).update(kw)
    madeira = fach == 'casa-madeira'
    P = frozenset(['porta'])
    for y in range(10):
        for x in range(12):
            borda = x in (0, 11) or y in (0, 9)
            c(x, y, parede=fach if borda else None, telhado='telha' if borda else None, piso='taco', teto=None if borda else 'forro-gesso')
    if planta == 'A':
        for y in range(1, 5):
            for x in range(1, 5): c(x, y, piso='carpete')
            for x in range(6, 11): c(x, y, piso='taco', teto='forro-madeira')
        for y in range(6, 9):
            for x in range(7, 11): c(x, y, piso='ceramica')
            for x in range(2, 5):
                if y >= 7: c(x, y, piso='tapete')
        for y in range(0, 6): c(5, y, parede='interna-bege', telhado=None)
        for x in range(1, 11): c(x, 5, parede='interna-azulejo' if x >= 7 else 'interna-bege', telhado=None)
        for y in range(5, 9): c(6, y, parede='interna-azulejo' if y >= 6 else 'interna-bege', telhado=None)
        for (x, y) in ((3, 5), (8, 5)): c(x, y, parede='porta-interna', flags=P, piso='taco')
        c(6, 7, parede='porta-interna', flags=P, piso='taco')
        c(3, 9, parede='porta-casa', flags=P, piso='taco', teto=None); c(8, 0, parede='porta-casa', flags=P, piso='taco', teto=None)
        win = [(2, 0), (10, 0), (0, 2), (11, 2), (0, 7), (11, 7), (1, 9), (5, 9), (8, 9), (9, 9)]
        mob = [(2, 1, 'cama'), (3, 1, 'cama'), (1, 1, 'criado-mudo'), (4, 1, 'criado-mudo'), (1, 4, 'estante'), (2, 4, 'estante'), (4, 4, 'planta'),
               (10, 1, 'estante'), (10, 2, 'estante'), (10, 3, 'estante'), (8, 2, 'escrivaninha'), (8, 3, 'cadeira'), (6, 1, 'planta'), (6, 4, 'caixa'),
               (1, 6, 'sofa'), (2, 6, 'sofa'), (1, 8, 'planta'), (5, 8, 'estante'), (5, 6, 'lixeira'),
               (7, 6, 'fogao'), (8, 6, 'balcao-cozinha'), (9, 6, 'balcao-cozinha'), (10, 6, 'geladeira'), (9, 8, 'mesa'), (8, 8, 'cadeira'), (10, 8, 'cadeira')]
    elif planta == 'C':
        for x in range(7, 12):
            for y in range(4): c(x, y, parede=None, telhado=None, piso='grama', teto=None)
        for y in range(5): c(6, y, parede=fach, telhado='telha', teto=None)
        for x in range(6, 12): c(x, 4, parede=fach, telhado='telha', teto=None)
        for y in range(1, 5):
            for x in range(1, 6): c(x, y, piso='carpete')
        for x in range(8, 11):
            for y in range(6, 9): c(x, y, piso='ceramica')
        for x in range(1, 6): c(x, 5, parede='interna-bege', telhado=None)
        for y in range(6, 9): c(7, y, parede='interna-azulejo', telhado=None)
        c(3, 5, parede='porta-interna', flags=P, piso='taco'); c(7, 7, parede='porta-interna', flags=P, piso='taco')
        c(4, 9, parede='porta-casa', flags=P, piso='taco', teto=None); c(11, 7, parede='porta-casa', flags=P, piso='ceramica', teto=None)
        win = [(2, 0), (4, 0), (0, 2), (0, 7), (6, 2), (9, 4), (11, 5), (2, 9), (8, 9), (9, 9)]
        mob = [(1, 1, 'cama'), (2, 1, 'cama'), (5, 1, 'criado-mudo'), (1, 4, 'estante'), (5, 4, 'planta'), (9, 2, 'arvore-praca'),
               (1, 7, 'sofa'), (2, 7, 'sofa'), (4, 8, 'mesa'), (3, 8, 'cadeira'), (1, 6, 'planta'), (6, 8, 'estante'), (8, 5, 'lixeira'),
               (8, 6, 'balcao-cozinha'), (9, 6, 'fogao'), (10, 6, 'geladeira'), (10, 8, 'caixa')]
    else:
        for y in range(1, 5):
            for x in range(1, 4): c(x, y, piso='carpete')
            for x in range(5, 8): c(x, y, piso='tapete', teto='forro-madeira')
            for x in range(9, 11): c(x, y, piso='ceramica')
        for y in range(6, 9):
            for x in range(1, 11): c(x, y, piso='taco' if x < 7 else 'ceramica')
        for y in range(0, 6):
            for x in (4, 8): c(x, y, parede='interna-bege' if x == 4 else 'interna-azulejo', telhado=None)
        for x in range(1, 11): c(x, 5, parede='interna-bege', telhado=None)
        for x in (2, 6, 9): c(x, 5, parede='porta-interna', flags=P, piso='taco')
        c(5, 9, parede='porta-casa', flags=P, piso='taco', teto=None); c(11, 7, parede='porta-casa', flags=P, piso='ceramica', teto=None)
        win = [(2, 0), (6, 0), (9, 0), (0, 2), (0, 7), (11, 2), (2, 9), (8, 9), (9, 9), (3, 9)]
        mob = [(1, 1, 'cama'), (2, 1, 'cama'), (3, 1, 'criado-mudo'), (1, 4, 'estante'), (5, 1, 'escrivaninha'), (6, 2, 'cadeira'), (7, 1, 'estante'), (7, 4, 'planta'),
               (9, 1, 'lixeira'), (10, 4, 'caixa'), (1, 7, 'sofa'), (2, 7, 'sofa'), (4, 8, 'mesa'), (3, 8, 'cadeira'), (6, 7, 'estante'), (1, 6, 'planta'),
               (7, 6, 'balcao-cozinha'), (8, 6, 'balcao-cozinha'), (9, 6, 'fogao'), (10, 6, 'geladeira'), (9, 8, 'balcao-cozinha'), (10, 8, 'caixa')]
    for x, y in win: c(x, y, flags=frozenset(['janela']))
    if madeira: mob = [(x, y, 'caixa' if o == 'estante' and (x + y) % 2 else o) for x, y, o in mob]
    for x, y, o in mob: c(x, y, objeto=o)
    for (lx, ly), kw in L.items():
        gx = x0 + (11 - lx if esp else lx)
        gy = y0 + (9 - ly if norte else ly)
        cel = g[gy][gx]
        for k, v in kw.items(): cel[k] = v
        if kw.get('parede'): cel['objeto'] = None
        if cel['parede'] and 'altura' not in kw: cel['altura'] = 1.5


FACHADAS = ('casa-tijolo', 'casa-madeira', 'casa-azul', 'casa-ocre', 'casa-verde')
ENFEITES = ('planta', 'lixeira', 'banco', 'hidrante', 'carro-parado', 'planta', 'cacamba')


def vila(x0, x1, ya, yb, seed=0):
    """Duas fileiras de casas que se olham por uma viela de paralelepípedo: a de cima (y0 = ya) de frente para o sul, a de baixo (termina em yb) para o norte."""
    n = (x1 - x0 + 1) // 13
    sobra = (x1 - x0 + 1 - n * 12) // (n + 1)
    lane = (ya + 10, yb - 10 + 0)  # a viela entre as portas
    piso(x0, ya + 10, x1, yb - 10, 'paralelepipedo')
    for fila, (y0, norte) in enumerate(((ya, False), (yb - 9, True))):
        for i in range(n):
            hx = x0 + sobra + i * (12 + sobra)
            k = seed + i + fila * 2
            esquina = i in (0, n - 1)
            recuo = (k * 7 + fila) % 2  # a casa avança 1 célula para a viela e deixa um quintal atrás
            hy = y0 + recuo if not norte else y0 - recuo
            fach = ('casa-ocre', 'casa-verde')[k % 2] if esquina else FACHADAS[(k * 3 + fila) % len(FACHADAS)]
            casa(hx, hy, planta='ABC'[k % 3], fach=fach, norte=norte, esp=(k % 4 >= 2))
            for yy in (range(y0, hy) if not norte else range(hy + 10, y0 + 10)):  # o quintal que o recuo deixa atrás
                for xx in range(hx, hx + 12): g[yy][xx]['piso'] = 'grama'
            frente = hy + 10 if not norte else hy - 1  # a linha da frente, na viela
            tenta(hx + (1 if k % 2 else 10), frente, ENFEITES[(k + fila) % len(ENFEITES)])
            for tx, ty in [(hx - 1, hy + (3 if not norte else 6)), (hx + 12, hy + 5)]: tenta(tx, ty, 'arvore-praca')
            if esquina:  # a casa de esquina ganha árvores na lateral da rua
                for ty in (hy + 2, hy + 7): tenta(hx - 1 if i == 0 else hx + 12, ty, 'arvore-praca')
    meio = (x0 + x1) // 2
    ym = (lane[0] + lane[1]) // 2
    piso(meio - 3, ym - 1, meio + 3, ym + 1, 'praca')  # a pracinha no meio da viela quebra a reta
    for dx, o in ((0, 'arvore-praca'), (-2, 'banco'), (2, 'banco')): tenta(meio + dx, ym, o)
    for i in range(n):  # entre as casas, um enfeite no eixo da viela
        cx = x0 + sobra + i * (12 + sobra) + 6
        if abs(cx - meio) > 4: tenta(cx, ym, ('arvore-praca', 'lixeira', 'banco', 'hidrante')[(seed + i) % 4])
    return n * 2


def fundos(x0, x1, ya, yb, sebe_lado):
    """O quintal dos fundos de uma quadra, cercado de sebe baixa de frente para a rua: `sebe_lado` é a linha da sebe."""
    for x in range(x0, x1 + 1):
        if (x - x0) % 12 not in (5, 6): parede(x, sebe_lado, 'sebe', 0.5)
    for y in range(ya, yb + 1):
        for x in range(x0, x1 + 1):
            if (x * 7 + y * 13) % 29 == 0: tenta(x, y, 'arvore-praca')


# ======================================================================================
# O desenho
# ======================================================================================
def escola():
    """Escola: x 3..36, y 48..62; quadra e pátio ao sul."""
    X0, Y0, X1, Y1 = 3, 48, 36, 62
    piso(1, 46, 38, 79, 'grama')
    predio(X0, Y0, X1, Y1, 'escola', 'escola-piso', 'forro-gesso')
    # corredor y 55..56; salas ao norte (y 49..53) e serviços ao sul (y 58..61)
    for x in (12, 20, 28): linha_v(x, Y0 + 1, 54, 'interna-verde', telhado=None)
    linha_h(X0 + 1, X1 - 1, 54, 'interna-verde'); linha_h(X0 + 1, X1 - 1, 57, 'interna-verde')
    for x in (12, 28): linha_v(x, 58, Y1 - 1, 'interna-verde')
    for xc in (8, 16, 24, 32): porta(xc, 54, 'porta-interna', 'escola-piso')
    porta(8, 57, 'porta-interna', 'escola-piso'); porta(32, 57, 'porta-interna', 'escola-piso')
    for x in (19, 20, 21): vao(x, 57, 'escola-piso')  # o saguão abre para o corredor
    piso(X0 + 1, 58, 11, Y1 - 1, 'carpete', 'forro-gesso'); piso(29, 58, X1 - 1, Y1 - 1, 'ceramica', 'forro-luz'); piso(13, 58, 27, Y1 - 1, 'escola-piso', 'forro-luz')
    piso(X0 + 1, 55, X1 - 1, 56, 'escola-piso', 'forro-luz')
    for x0, x1 in ((4, 11), (13, 19), (21, 27), (29, 35)):
        piso(x0, 49, x1, 53, 'escola-piso', 'forro-gesso')
    # entradas: saguão ao sul (duas folhas), porta da lateral leste, porta de serviço da cantina
    porta(19, Y1, 'portao-escola', 'escola-piso'); porta(20, Y1, 'portao-escola', 'escola-piso')
    porta(X1, 55, 'porta-casa', 'escola-piso'); porta(33, Y1, 'porta-casa', 'ceramica')
    # janelas: as salas ao norte e as laterais
    janelas([(x, Y0) for x in (6, 9, 15, 18, 23, 26, 31, 34)] + [(X0, 51), (X1, 51), (X0, 60), (X1, 60), (5, Y1), (9, Y1), (15, Y1), (24, Y1), (26, Y1), (29, Y1), (36 - 1, Y1)])
    for x0 in (4, 13, 21, 29):  # as quatro salas
        cx = x0 + 3
        moveis([(cx - 1, 53, 'lousa-esq'), (cx, 53, 'lousa-meio'), (cx + 1, 53, 'lousa-dir')]) if x0 not in (13, 21) else moveis([(cx - 1, 53, 'lousa-esq'), (cx, 53, 'lousa-dir')])
        obj(cx, 52, 'mesa-professora')
        for yy in (49, 50, 51):
            for dx in (-2, 0, 2, 3 if x0 in (4, 29) else -3):
                xx = cx + dx
                if livre(xx, yy) and xx != cx and not (yy == 49 and xx in (6, 9, 15, 18, 23, 26, 31, 34)): obj(xx, yy, 'carteira')
        tenta(x0, 52, 'planta')
    moveis([(5, 59, 'escrivaninha'), (6, 59, 'cadeira'), (9, 59, 'estante'), (10, 59, 'estante'), (5, 61, 'planta'), (10, 61, 'caixa'),
            (15, 59, 'banco'), (17, 59, 'banco'), (23, 59, 'banco'), (25, 59, 'banco'), (14, 61, 'planta'), (26, 61, 'planta'), (20, 59, 'balcao-caixa'), (21, 59, 'balcao-caixa'),
            (30, 59, 'balcao-caixa'), (31, 59, 'balcao-caixa'), (33, 59, 'balcao-caixa'), (30, 61, 'mesa'), (31, 61, 'cadeira'), (34, 61, 'mesa'), (35, 59, 'geladeira'), (35, 61, 'lixeira'),
            (4, 55, 'lixeira'), (35, 56, 'planta'), (4, 56, 'planta')])
    # pátio e quadra
    piso(8, 68, 31, 77, 'quadra')
    moldura(7, 67, 32, 78, 'alambrado', 1.0)
    for p in [(19, 67), (20, 67), (19, 78), (20, 78), (7, 72), (32, 72), (32, 73)]: vao(p[0], p[1], 'quadra' if p[1] in (67, 78) or p[0] in (7, 32) else 'grama')
    for x, y in [(10, 73), (29, 73)]: obj(x, y, 'bloco')
    piso(19, 63, 20, 66, 'caminho'); piso(19, 79, 20, 79, 'caminho'); piso(18, 63, 21, 64, 'praca')
    for x, y in [(9, 69), (30, 76), (12, 76), (27, 69)]: obj(x, y, 'banco')
    moldura(1, 79, 38, 79, 'cerca', 0.5)
    for x in (19, 20, 21): vao(x, 79, 'caminho')
    for y in range(46, 80):
        if y not in (54, 55, 56, 57): parede(38, y, 'cerca', 0.5)
    for x in range(1, 39):
        if x not in (9, 10, 11): parede(x, 46, 'cerca', 0.5)
    arvores([(5, 65), (14, 65), (25, 65), (34, 65), (4, 70), (4, 76), (35, 70), (35, 76), (3, 52 - 6)])
    for x, y in [(18, 64), (22, 64), (13, 78 - 1), (3, 66), (36, 66)]: tenta(x, y, 'poste')
    for x, y in [(4, 47), (36, 47)]: tenta(x, y, 'cacamba')
    tenta(2, 47, 'lixeira'); tenta(6, 47, 'hidrante')


def praca():
    """Praça com coreto: x 50..87, y 46..79."""
    X0, Y0, X1, Y1 = 50, 46, 87, 79
    piso(X0, Y0, X1, Y1, 'grama')
    # a rosa dos caminhos e a praça do coreto
    piso(67, Y0, 69, Y1, 'caminho'); piso(X0, 61, X1, 63, 'caminho')
    piso(58, 54, 78, 70, 'praca')
    piso(60, 46, 61, 53, 'caminho'); piso(76, 71, 77, 79, 'caminho'); piso(X0, 54, 57, 55, 'caminho'); piso(79, 70, X1, 71, 'caminho')
    # os canteiros de cerca-viva em volta, com vãos nos caminhos
    for (xa, ya, xb, yb) in [(52, 48, 65, 59), (71, 48, 85, 59), (52, 65, 65, 77), (71, 73, 85, 77)]:
        moldura(xa, ya, xb, yb, 'sebe', 0.5)
        for (vx, vy) in [(xa, (ya + yb) // 2), (xb, (ya + yb) // 2), ((xa + xb) // 2, ya), ((xa + xb) // 2, yb)]: vao(vx, vy, 'grama')
    # os cantos onde o caminho passa
    for x in range(X0, X1 + 1):
        for y in (61, 62, 63):
            if g[y][x]['parede']: vao(x, y, 'caminho')
    for y in range(Y0, Y1 + 1):
        for x in (67, 68, 69):
            if g[y][x]['parede']: vao(x, y, 'caminho')
    # o coreto: sete por sete, teto de madeira, colunas nos cantos
    piso(65, 59, 71, 65, 'taco', 'forro-madeira')
    for x, y in [(65, 59), (71, 59), (65, 65), (71, 65), (68, 59), (68, 65), (65, 62), (71, 62)]: parede(x, y, 'madeira', 1.5, telhado='telha')
    for (x, y) in [(66, 60), (70, 60), (66, 64), (70, 64)]: obj(x, y, 'banco')
    obj(68, 62, 'caixa'); tenta(67, 62, 'planta'); tenta(69, 62, 'planta')
    # fontes e bancos
    obj(59, 62, 'fonte'); obj(77, 62, 'fonte'); tenta(68, 55, 'fonte')
    for x, y in [(62, 60), (62, 64), (74, 60), (74, 64), (64, 56), (72, 56), (64, 68), (72, 68), (58, 56), (78, 68)]: tenta(x, y, 'banco')
    for x, y in [(60, 58), (76, 58), (60, 66), (76, 66), (66, 52), (70, 52), (66, 72), (70, 72), (55, 62), (83, 62), (68, 48), (68, 77)]: tenta(x, y, 'poste')
    arvores([(54, 50), (58, 50), (62, 50), (73, 50), (78, 50), (83, 50), (54, 57), (63, 57), (73, 57), (83, 57), (54, 67), (63, 67), (54, 75), (60, 75), (62, 71),
             (73, 75), (83, 75), (80, 67), (79, 63), (57, 60), (57, 64), (79, 60), (81, 53), (56, 53)])
    for x, y in [(66, 57), (70, 57), (66, 67), (70, 67), (60, 61), (76, 63), (80, 62), (56, 62)]: tenta(x, y, 'lixeira')
    tenta(61, 54, 'hidrante'); tenta(75, 70, 'hidrante')
    # o quiosque de lanches: 8 x 5, no canto sudoeste, com balcão e mesas
    qx, qy = 53, 69
    predio(qx, qy, qx + 8, qy + 5, 'quiosque', 'mercado-piso', 'forro-luz', 'telha')
    porta(qx + 4, qy + 5, 'porta-casa', 'mercado-piso'); porta(qx + 8, qy + 2, 'porta-casa', 'mercado-piso'); porta(qx, qy + 2, 'porta-casa', 'mercado-piso')
    janelas([(qx + 2, qy + 5), (qx + 6, qy + 5), (qx + 2, qy), (qx + 6, qy), (qx + 8, qy + 4)])
    moveis([(qx + 2, qy + 1, 'balcao-caixa'), (qx + 3, qy + 1, 'balcao-caixa'), (qx + 4, qy + 1, 'balcao-caixa'), (qx + 5, qy + 1, 'geladeira'), (qx + 6, qy + 3, 'mesa'), (qx + 7, qy + 3, 'cadeira'),
            (qx + 2, qy + 3, 'mesa'), (qx + 1, qy + 3, 'cadeira'), (qx + 1, qy + 1, 'caixa')])
    piso(qx + 4, qy + 6, qx + 4, qy + 7, 'caminho')


def mercado():
    """Mercado: prédio x 102..133, y 48..66; estacionamento ao sul."""
    X0, Y0, X1, Y1 = 102, 48, 133, 66
    piso(99, 46, 136, 79, 'vaga')
    piso(99, 46, 136, 47, 'laje-posto')
    predio(X0, Y0, X1, Y1, 'mercado', 'mercado-piso', 'forro-luz')
    # depósito a nordeste e o escritório do gerente a noroeste
    linha_v(122, Y0 + 1, 56, 'interna-bege'); linha_h(122, X1 - 1, 56, 'interna-bege')
    piso(123, 49, X1 - 1, 55, 'laje-posto', 'forro-gesso')
    porta(122, 52, 'porta-interna', 'laje-posto'); porta(126, 56, 'porta-interna', 'mercado-piso')
    linha_v(108, Y0 + 1, 53, 'interna-bege'); linha_h(103, 108, 53, 'interna-bege')
    piso(103, 49, 107, 52, 'carpete', 'forro-gesso')
    porta(106, 53, 'porta-interna', 'mercado-piso')
    # entradas: frente (duas folhas), lado leste e doca ao norte
    porta(116, Y1, 'porta-toldo', 'mercado-piso'); porta(117, Y1, 'porta-toldo', 'mercado-piso')
    obj(116, Y1 + 1, 'toldo'); obj(117, Y1 + 1, 'toldo')
    porta(X1, 62, 'porta-vidro', 'mercado-piso'); porta(126, Y0, 'porta-casa', 'laje-posto')
    janelas([(x, Y1) for x in (104, 105, 109, 110, 111, 123, 124, 128, 129)] + [(X0, 58), (X0, 61), (X1, 58), (X1, 64), (105, Y0), (112, Y0), (118, Y0), (130, Y0)])
    # prateleiras em corredores (fileiras com folga) e as geladeiras ao fundo
    for y in (57, 59, 61):
        for x in list(range(104, 112)) + list(range(114, 120)) + list(range(122, 130)):
            if livre(x, y) and (x - 104) % 9 != 4 and not (x in (116, 117, 126) and y >= 61): obj(x, y, 'prateleira')
    for x in range(109, 121):
        if livre(x, 49) and x not in (113, 114): obj(x, 49, 'geladeira')
    for x in (104, 105, 106, 107, 123, 124, 130, 131, 132):
        if livre(x, 64): obj(x, 64, 'balcao-caixa')
    for x in (119, 120, 121, 125, 127, 129):
        if livre(x, 63): obj(x, 63, 'balcao-caixa')
    moveis([(104, 50, 'escrivaninha'), (105, 51, 'cadeira'), (107, 50, 'estante'), (107, 52, 'planta'), (125, 51, 'caixa'), (126, 51, 'caixa'), (127, 50, 'caixa'), (128, 53, 'barril'), (131, 52, 'bloco'), (132, 50, 'caixa'),
            (130, 55, 'caixa'), (103, 65, 'planta'), (132, 65, 'planta'), (110, 62, 'lixeira'), (113, 62, 'caixa'), (120, 59, 'caixa'), (121, 65, 'lixeira')])
    # o estacionamento: vagas riscadas, carros parados, carrinhos (blocos) e postes
    for x in range(100, 136, 3):
        for y in (70, 71, 72, 74, 75, 76): g[y][x]['piso'] = 'vaga-v'
    for x, y, o in [(101, 71, 'carro-parado'), (104, 71, 'carro-parado-azul'), (113, 75, 'carro-parado-amarelo'), (122, 75, 'carro-parado'), (128, 71, 'carro-parado-azul'), (131, 75, 'carro-parado'), (134, 71, 'carro-parado-amarelo'),
                    (107, 75, 'carro-parado'), (125, 71, 'carro-parado-amarelo')]: obj(x, y, o, forcar=True)
    for x, y in [(110, 71), (119, 75)]: obj(x, y, 'carro')
    for x, y in [(100, 68), (113, 68), (122, 68), (135, 68), (100, 78), (118, 78), (135, 78)]: tenta(x, y, 'poste')
    for x, y in [(115, 68), (118, 68), (134, 77), (100, 77)]: tenta(x, y, 'bloco')
    tenta(120, 68, 'placa'); tenta(130, 68, 'lixeira'); tenta(105, 68, 'hidrante')
    for x, y in [(107, 47), (110, 47), (113, 47), (130, 47), (133, 47)]: tenta(x, y, 'cacamba' if x in (107, 130) else 'caixa')
    arvores([(99, 69), (136, 69), (99, 79), (136, 79)])


def posto():
    """Posto: cobertura com bombas, loja a leste, lava-rápido a noroeste: x 148..190, y 46..79."""
    piso(148, 46, 190, 79, 'laje-posto')
    piso(148, 46, 190, 48, 'grama'); piso(160, 77, 190, 79, 'grama')
    # cobertura das bombas (teto de luzes), três ilhas
    teto(154, 61, 172, 71, 'forro-luz')
    for yb in (63, 67, 70):
        for xb in (158, 163, 168): obj(xb, yb, 'bomba')
    for x in (154, 172):
        for y in (61, 71): parede(x, y, 'posto', 1.5, telhado='laje')
    # lava-rápido: túnel aberto nas duas pontas
    predio(148, 50, 168, 58, 'posto', 'laje-posto', 'forro-gesso')
    vao(148, 54, 'laje-posto'); vao(168, 54, 'laje-posto'); vao(148, 55, 'laje-posto'); vao(168, 55, 'laje-posto')
    janelas([(153, 58), (157, 58), (162, 58), (153, 50), (157, 50), (162, 50)])
    moveis([(152, 52, 'barril'), (166, 57, 'caixa'), (151, 57, 'caixa'), (165, 52, 'bloco')])
    obj(158, 54, 'carro-parado-azul'); obj(161, 55, 'lixeira')
    # a loja: 16 x 11 com depósito, banheiros e o balcão
    X0, Y0, X1, Y1 = 174, 50, 189, 61
    predio(X0, Y0, X1, Y1, 'posto', 'mercado-piso', 'forro-luz')
    linha_v(184, Y0 + 1, 54, 'interna-azulejo'); linha_h(184, X1 - 1, 54, 'interna-azulejo')
    piso(185, 51, X1 - 1, 53, 'ceramica', 'forro-gesso'); porta(184, 52, 'porta-interna', 'ceramica')
    porta(178, Y1, 'porta-vidro', 'mercado-piso'); porta(179, Y1, 'porta-vidro', 'mercado-piso')
    porta(X1, 57, 'porta-casa', 'mercado-piso'); porta(176, Y0, 'porta-casa', 'mercado-piso')
    janelas([(x, Y1) for x in (175, 182, 186)] + [(X0, 56), (X0, 53), (X1, 53), (181, Y0), (186, Y0)])
    moveis([(177, 56, 'balcao-caixa'), (178, 56, 'balcao-caixa'), (179, 56, 'balcao-caixa'), (180, 56, 'balcao-caixa'), (176, 52, 'geladeira'), (177, 52, 'geladeira'), (178, 52, 'geladeira'),
            (181, 52, 'prateleira'), (182, 52, 'prateleira'), (181, 58, 'prateleira'), (182, 58, 'prateleira'), (183, 58, 'prateleira'), (181, 55, 'prateleira'), (182, 55, 'prateleira'),
            (186, 52, 'lixeira'), (187, 53, 'caixa'), (186, 58, 'planta'), (176, 59, 'planta'), (188, 59, 'caixa'), (188, 55, 'lixeira')])
    # o tanque nos fundos e as coisas que explodem
    for x, y in [(176, 48), (177, 48), (180, 47), (183, 48), (186, 47), (187, 48)]: tenta(x, y, 'barril')
    for x, y in [(150, 62), (149, 66), (150, 70)]: tenta(x, y, 'carro-parado' if y != 66 else 'carro-parado-amarelo')
    for x, y in [(160, 65), (165, 65)]: obj(x, y, 'carro')
    obj(176, 66, 'carro-parado-azul')
    for x, y in [(155, 62), (171, 62), (155, 70), (171, 70), (174, 64), (148, 60), (190 - 1, 64)]: tenta(x, y, 'poste')
    tenta(152, 75, 'totem-posto')
    tenta(172, 74, 'placa'); tenta(158, 60, 'lixeira'); tenta(163, 60, 'hidrante'); tenta(166, 60, 'cone'); tenta(167, 72, 'cone')
    # cercas de arame nos lados leste e sul
    for y in range(62, 80):
        if y not in (70, 71, 72): parede(190, y, 'alambrado', 1.0)
    arvores([(150, 78), (156, 77), (178, 76), (186, 76), (188, 70), (173, 77)])


def estacionamento():
    """Estacionamento: x 50..87, y 98..131, cercado de arame, três portões, uma garagem coberta e muitas fileiras de carros."""
    piso(50, 98, 87, 131, 'vaga')
    moldura(51, 100, 86, 130, 'alambrado', 1.0)
    for x in (66, 67, 68, 69): vao(x, 100, 'vaga')
    for y in (111, 112, 113): vao(86, y, 'vaga')
    for x in (66, 67, 68, 69): vao(x, 130, 'vaga')
    for y in (112, 113): vao(51, y, 'vaga')
    # garagem coberta a oeste: pilares de concreto e teto
    teto(52, 102, 64, 128, 'forro-gesso')
    for y in range(103, 128, 5):
        for x in (53, 58, 63):
            if livre(x, y): parede(x, y, 'concreto', 1.5, telhado='laje')
    # as fileiras de vagas: faixa riscada a cada 3 colunas
    for (ya, yb) in [(102, 105), (108, 111), (114, 117), (120, 123), (126, 129)]:
        for x in range(52, 86, 3):
            for y in range(ya, yb + 1):
                if g[y][x]['parede'] is None: g[y][x]['piso'] = 'vaga-v'
    # cabine do guarda e a cancela
    predio(72, 101, 76, 104, 'concreto', 'laje-posto', 'forro-gesso')
    porta(74, 104, 'porta-casa', 'laje-posto'); janela(72, 102); janela(76, 102); obj(74, 102, 'escrivaninha'); obj(75, 102, 'cadeira')
    pares = [(y, x) for y in (103, 104, 109, 110, 115, 116, 121, 122, 127, 128) for x in range(53, 86, 3)]
    n = 0
    modelos = ['carro-parado', 'carro-parado-azul', 'carro-parado-amarelo']
    dirigiveis = {(104, 56), (110, 62), (116, 77), (122, 68), (128, 83), (104, 80)}
    for y, x in pares:
        if not livre(x, y) or g[y][x]['teto'] and g[y][x]['piso'] == 'laje-posto': continue # a cabine do guarda fica sem carro
        if (y, x) in dirigiveis: obj(x, y, 'carro')
        elif (x * 7 + y * 3) % 5 != 0:
            obj(x, y, modelos[(x + y) % 3]); n += 1
    for x, y in [(55, 106), (61, 107), (70, 107), (80, 106), (55, 118), (61, 119), (70, 119), (80, 118), (61, 124), (80, 124), (70, 112), (84, 108)]: tenta(x, y, 'poste')
    for x, y in [(52, 101), (85, 101), (52, 129), (85, 129), (60, 106), (78, 125)]: tenta(x, y, 'cone' if (x + y) % 2 else 'lixeira')
    for x, y in [(57, 99), (82, 99), (57, 131), (82, 131)]: tenta(x, y, 'placa')
    arvores([(51, 98), (87, 98), (51, 131), (87, 131)])


def escritorios():
    """Prédio de escritórios: x 102..133, y 100..124."""
    X0, Y0, X1, Y1 = 102, 100, 133, 124
    piso(99, 98, 136, 131, 'praca')
    piso(99, 125, 136, 131, 'laje-posto'); piso(99, 98, 136, 99, 'passeio')
    predio(X0, Y0, X1, Y1, 'escritorio', 'escritorio-piso', 'forro-luz')
    for x in range(X0, X1 + 1): g[Y0][x]['parede'] = 'predio-vidro'
    # saguão ao norte, com a recepção e as poltronas
    linha_h(X0 + 1, X1 - 1, 107, 'interna-bege')
    for x in (116, 117, 118): vao(x, 107, 'escritorio-piso')
    for x in (108, 128): porta(x, 107, 'porta-vidro', 'escritorio-piso')
    # corredor y 108..109 e as salas de y 110..117 (cinco), a copa e o servidor ao sul
    linha_h(X0 + 1, X1 - 1, 110, 'interna-bege'); linha_h(X0 + 1, X1 - 1, 118, 'interna-bege')
    for x in (109, 115, 121, 127): linha_v(x, 110, 117, 'interna-bege')
    for xc in (106, 112, 118, 124, 130): porta(xc, 110, 'porta-interna', 'escritorio-piso')
    for x0, x1, p in [(103, 108, 'carpete'), (110, 114, 'taco'), (116, 120, 'carpete'), (122, 126, 'taco'), (128, 132, 'carpete')]: piso(x0, 111, x1, 117, p, 'forro-gesso')
    piso(X0 + 1, 108, X1 - 1, 109, 'escritorio-piso', 'forro-luz')
    linha_v(115, 119, 123, 'interna-azulejo'); linha_v(128, 119, 123, 'interna-bege')
    piso(103, 119, 114, 123, 'ceramica', 'forro-luz'); piso(116, 119, 127, 123, 'escritorio-piso', 'forro-luz'); piso(129, 119, 132, 123, 'laje-posto', 'forro-gesso')
    porta(115, 121, 'porta-interna', 'ceramica'); porta(128, 121, 'porta-interna', 'laje-posto')
    for x in (108, 124): porta(x, 118, 'porta-interna', 'escritorio-piso')
    # entradas: saguão ao norte (duas folhas), a porta lateral oeste e a de carga ao sul
    porta(117, Y0, 'porta-giratoria', 'escritorio-piso'); porta(118, Y0, 'porta-giratoria', 'escritorio-piso')
    porta(X0, 104, 'porta-vidro', 'escritorio-piso'); porta(120, Y1, 'porta-casa', 'laje-posto')
    janelas([(x, Y0) for x in (105, 108, 111, 114, 121, 124, 127, 130)] + [(X0, 114), (X0, 121), (X1, 104), (X1, 114), (X1, 121), (105, Y1), (110, Y1), (125, Y1), (130, Y1), (X1, 108), (X0, 109)])
    moveis([(112, 103, 'balcao-caixa'), (113, 103, 'balcao-caixa'), (114, 103, 'balcao-caixa'), (121, 103, 'balcao-caixa'), (122, 103, 'balcao-caixa'), (123, 103, 'balcao-caixa'),
            (104, 102, 'sofa'), (105, 102, 'sofa'), (130, 102, 'sofa'), (131, 102, 'sofa'), (104, 105, 'planta'), (132, 105, 'planta'), (110, 105, 'planta'), (126, 105, 'planta'), (116, 102, 'planta'), (119, 102, 'planta'),
            (116, 105, 'banco'), (120, 105, 'banco'), (103, 108, 'lixeira'), (132, 109, 'lixeira')])
    for xs in [(104, 105), (111, 113), (117, 119), (123, 125), (129, 131)]:  # as cinco salas de trabalho
        yy = 112
        for x in xs:
            tenta(x, yy, 'escrivaninha'); tenta(x, yy + 1, 'cadeira'); tenta(x, yy + 4, 'escrivaninha'); tenta(x, yy + 5, 'cadeira')
    for x, y in [(103, 115), (109 - 1, 111), (110, 111), (115 + 1, 111), (121 + 1, 116), (128, 116), (132, 111)]: tenta(x, y, 'planta')
    for x, y in [(103, 111), (114, 111), (120, 116), (126, 111), (132, 116)]: tenta(x, y, 'estante')
    # copa: balcão, geladeira e mesas; área aberta; servidor
    moveis([(104, 120, 'balcao-cozinha'), (105, 120, 'balcao-cozinha'), (106, 120, 'balcao-cozinha'), (107, 120, 'geladeira'), (110, 122, 'mesa'), (111, 122, 'cadeira'), (109, 122, 'cadeira'), (113, 122, 'lixeira'), (104, 123, 'planta')])
    for x in (117, 119, 121, 123, 125):
        for y in (120, 122):
            tenta(x, y, 'escrivaninha')
            if y == 120: tenta(x, y + 1, 'cadeira')
    for x, y in [(130, 119), (131, 119), (132, 119), (130, 122), (131, 122), (132, 122)]: tenta(x, y, 'estante')
    tenta(129, 120, 'caixa'); tenta(132, 120, 'caixa')
    # a calçada da frente, com a escada de acesso, jardineiras e carros
    for x, y in [(105, 99), (114, 99), (121, 99), (131, 99), (101, 112), (135, 112)]: tenta(x, y, 'poste')
    for x, y in [(110, 98), (125, 98), (100, 104), (135, 104), (135, 120), (100, 120)]: tenta(x, y, 'arvore-praca')
    for x, y in [(112, 99), (123, 99), (100, 108), (135, 108)]: tenta(x, y, 'banco')
    obj(129, 127, 'carro-parado-azul'); obj(125, 128, 'carro-parado'); obj(131, 129, 'carro-parado-amarelo'); obj(105, 127, 'carro'); obj(110, 129, 'carro-parado'); obj(122, 128, 'cacamba')
    for x, y in [(104, 126), (113, 126), (118, 127), (135, 126)]: tenta(x, y, 'caixa')


def beco():
    """O beco: duas fileiras de prédios, o beco de paralelepípedo entre elas (x 18..21), x 1..38, y 98..131."""
    piso(1, 98, 38, 131, 'passeio')
    piso(18, 98, 21, 131, 'paralelepipedo')
    # prédio oeste: x 2..17 y 100..130, de fundos para o beco; três cômodos com porta de fundos
    predio(2, 100, 17, 130, 'beco-tijolo', 'taco', 'forro-gesso')
    linha_h(3, 16, 112, 'interna-bege'); linha_h(3, 16, 120, 'interna-azulejo')
    piso(3, 101, 16, 111, 'carpete'); piso(3, 113, 16, 119, 'taco'); piso(3, 121, 16, 129, 'ceramica')
    porta(8, 112, 'porta-interna', 'taco'); porta(14, 120, 'porta-interna', 'taco'); porta(5, 120, 'porta-interna', 'taco')
    porta(17, 110, 'porta-casa', 'taco'); porta(17, 126, 'porta-casa', 'ceramica'); porta(10, 100, 'porta-casa', 'carpete')
    janelas([(2, 104), (2, 108), (2, 116), (2, 125), (17, 104), (17, 115), (17, 122), (6, 130), (12, 130), (5, 100), (14, 100)])
    moveis([(4, 102, 'sofa'), (5, 102, 'sofa'), (10, 102, 'mesa'), (11, 103, 'cadeira'), (15, 102, 'estante'), (15, 103, 'estante'), (15, 109, 'planta'), (4, 110, 'lixeira'), (9, 109, 'caixa'),
            (4, 115, 'mesa'), (5, 115, 'cadeira'), (9, 115, 'mesa'), (10, 115, 'cadeira'), (14, 114, 'balcao-caixa'), (15, 114, 'balcao-caixa'), (4, 118, 'planta'),
            (4, 123, 'balcao-cozinha'), (5, 123, 'balcao-cozinha'), (6, 123, 'fogao'), (11, 125, 'geladeira'), (12, 125, 'geladeira'), (4, 128, 'caixa'), (15, 128, 'barril'), (9, 127, 'mesa')])
    # prédio leste: x 22..37, com a passagem de uma rua à outra: a loja de esquina
    predio(22, 100, 37, 130, 'beco-tijolo', 'taco', 'forro-gesso')
    linha_h(23, 36, 111, 'interna-bege'); linha_h(23, 36, 121, 'interna-bege')
    piso(23, 101, 36, 110, 'mercado-piso', 'forro-luz'); piso(23, 112, 36, 120, 'taco', 'forro-gesso'); piso(23, 122, 36, 129, 'laje-posto', 'forro-gesso')
    for x in (29, 30): vao(x, 111, 'taco')
    porta(33, 121, 'porta-interna', 'taco')
    porta(22, 115, 'porta-casa', 'taco'); porta(37, 115, 'porta-vidro', 'taco'); porta(30, 100, 'porta-casa', 'mercado-piso'); porta(26, 130, 'porta-casa', 'laje-posto')
    janelas([(22, 104), (22, 108), (22, 125), (37, 105), (37, 124), (26, 100), (34, 100), (24, 130), (34, 130), (37, 119), (22, 119)])
    moveis([(25, 102, 'prateleira'), (26, 102, 'prateleira'), (28, 102, 'prateleira'), (31, 102, 'prateleira'), (32, 102, 'prateleira'), (34, 102, 'balcao-caixa'), (35, 102, 'balcao-caixa'),
            (25, 106, 'prateleira'), (26, 106, 'prateleira'), (31, 106, 'prateleira'), (32, 106, 'prateleira'), (35, 108, 'geladeira'), (24, 109, 'caixa'),
            (25, 113, 'sofa'), (26, 113, 'sofa'), (34, 113, 'estante'), (35, 113, 'estante'), (32, 118, 'mesa'), (31, 118, 'cadeira'), (25, 118, 'cama'), (26, 118, 'cama'), (35, 119, 'planta'),
            (24, 124, 'caixa'), (25, 124, 'caixa'), (35, 124, 'caixa'), (34, 127, 'barril'), (28, 126, 'bloco'), (24, 128, 'bloco')])
    # o beco: caçambas, caixas e cones fechando e abrindo a passagem, muretas de cobertura
    for x, y in [(19, 104), (20, 109), (18, 115), (21, 121), (19, 127)]: obj(x, y, 'cacamba')
    for x, y in [(21, 103), (18, 108), (21, 113), (18, 118), (20, 124), (21, 128), (18, 101)]: tenta(x, y, 'caixa')
    for x, y in [(20, 100), (19, 106), (20, 117), (19, 123), (20, 130)]: tenta(x, y, 'lixeira')
    for x, y in [(21, 107), (18, 111), (21, 119), (18, 126)]: tenta(x, y, 'barril')
    for x, y in [(19, 99), (20, 131)]: tenta(x, y, 'cone')
    for x, y in [(20, 112), (19, 112), (21, 126)]: (parede(x, y, 'concreto', 0.5) if livre(x, y) else None)
    tenta(18, 98, 'hidrante')
    # a pichação mora em tapumes de rua (a parede de cômodo tem a mesma textura nas duas faces): só onde ninguém olha de dentro
    for x, ys in [(18, (105, 106, 107, 117, 118, 119, 128, 129)), (21, (101, 102, 103, 110, 111, 113, 122, 123))]:
        for y in ys:
            if livre(x, y): parede(x, y, 'beco-grafite')
    # calçadas dos dois lados, postes e árvores
    for x, y in [(8, 98), (30, 98), (8, 131), (30, 131), (1, 114), (38, 114), (12, 98), (26, 98)]: tenta(x, y, 'poste')
    arvores([(4, 98), (16, 98), (34, 98), (4, 131), (16, 131), (34, 131), (38, 100), (38, 128)])
    for x, y in [(2, 98), (22, 131), (36, 98)]: tenta(x, y, 'lixeira')


def avenida_lugar():
    """Objetos da avenida: trânsito parado, barreiras de concreto, cones, semáforos, postes e árvores no canteiro."""
    for x in range(2, 190):
        if g[88][x]['piso'] == 'canteiro' and x % 6 == 0 and not any(s[0] - 1 <= x <= s[0] + 11 for s in (S1, S2, S3)):
            tenta(x, 88, 'arvore-praca')
        if x % 14 == 3 and not any(s[0] - 1 <= x <= s[0] + 11 for s in (S1, S2, S3)):
            tenta(x, 89, 'poste')
    for s in (S1, S2, S3):
        for dx, dy in [(2, 82), (9, 82), (2, 95), (9, 95), (2, 86), (9, 91)]: tenta(s[0] + dx, dy, 'semaforo')
        for dy in (R1[0], R2[0]):
            for dx, ddy in [(2, 2), (9, 2), (2, 8), (9, 8)]: tenta(s[0] + dx, dy + ddy, 'semaforo')
    for x in range(10, 188, 12):
        for y in (80, 97):
            if (x // 12) % 2 == 0: tenta(x, y, 'poste')
    # o trânsito parado e a barricada do lugar "Main Avenue" (x 104..136)
    carros = [(106, 83, 'carro-parado'), (108, 87, 'carro-parado-azul'), (111, 84, 'carro-parado-amarelo'), (113, 91, 'carro-parado'), (115, 87, 'carro-parado-azul'), (118, 83, 'carro-parado'),
              (121, 94, 'carro-parado-amarelo'), (123, 90, 'carro-parado'), (126, 86, 'carro-parado-azul'), (128, 84, 'carro-parado-amarelo'), (131, 91, 'carro-parado'), (133, 94, 'carro-parado-azul'),
              (119, 87, 'carro'), (124, 93, 'carro')]
    for x, y, o in carros: obj(x, y, o, forcar=True)
    for x, y in [(110, 86), (111, 87), (116, 90), (117, 91), (125, 83), (126, 84), (130, 87), (131, 86), (135, 93), (135, 94)]: parede(x, y, 'concreto', 0.5)
    for x, y in [(109, 85), (112, 92), (120, 85), (122, 92), (129, 85), (134, 92), (114, 90), (127, 87)]: tenta(x, y, 'cone')
    # a oeste da escola e no resto da avenida: poucos carros, para não congestionar
    for x, y, o in [(14, 84, 'carro-parado'), (30, 87, 'carro-parado-azul'), (24, 93, 'carro-parado-amarelo'), (62, 83, 'carro-parado'), (70, 94, 'carro-parado-azul'), (78, 86, 'carro-parado-amarelo'),
                    (150, 84, 'carro-parado-azul'), (162, 90, 'carro-parado'), (170, 94, 'carro-parado-amarelo'), (180, 87, 'carro-parado-azul'),
                    (24, 91, 'carro'), (74, 91, 'carro'), (160, 87, 'carro'), (176, 93, 'carro')]: obj(x, y, o, forcar=True)
    # as ruas locais: carros parados na beira e postes nas calçadas
    for s in (S1, S2, S3):
        for y in (20, 28, 52, 70, 108, 124, 150, 168):
            tenta(s[0] + 3, y, 'carro-parado' if (y // 4) % 3 == 0 else 'carro-parado-azul' if (y // 4) % 3 == 1 else 'carro-parado-amarelo')
        for y in range(8, 190, 14):
            if y not in range(80, 98): tenta(s[0] + (0 if (y // 14) % 2 else 10), y, 'poste')
        for y in range(11, 190, 14):
            if y not in range(80, 98): tenta(s[0] + (2 if (y // 14) % 2 else 8), y, 'arvore-praca')
    for r in (R1, R2):
        for x in range(8, 190, 14):
            if not any(s[0] - 1 <= x <= s[0] + 11 for s in (S1, S2, S3)): tenta(x, r[0] + (0 if (x // 14) % 2 else 10), 'poste')
        for x in range(11, 190, 14):
            if not any(s[0] - 1 <= x <= s[0] + 11 for s in (S1, S2, S3)): tenta(x, r[0] + (2 if (x // 14) % 2 else 8), 'arvore-praca')
        for x in (18, 60, 108, 160):
            tenta(x, r[0] + 3, 'carro-parado'); tenta(x + 40, r[0] + 7, 'carro-parado-azul')
        tenta(76, r[0] + 3, 'carro'); tenta(124, r[0] + 7, 'carro')
    for x, y in [(34, 83), (64, 96), (140, 97), (190 - 3, 96), (47, 81), (50, 97), (88, 82)]: tenta(x, y, 'placa')
    for x, y in [(36, 81), (56, 81), (82, 96), (142, 81), (172, 96), (148, 96)]: tenta(x, y, 'banco')
    for x, y in [(40, 81), (74, 81), (130, 96), (181, 81), (24, 96)]: tenta(x, y, 'lixeira')
    for x, y in [(44, 96), (84, 81), (104, 96), (168, 81)]: tenta(x, y, 'hidrante')


def rotatoria():
    """O marco: a torre, em uma ilha de 3 x 3 no cruzamento do meio da avenida com a rua do meio (x 92..94, y 88..90)."""
    piso(91, 87, 95, 91, 'asfalto')
    piso(92, 88, 94, 90, 'praca')
    for x in range(92, 95):
        for y in range(88, 91): g[y][x]['objeto'] = None
    obj(93, 89, 'torre-acesa')
    for x, y in [(92, 88), (94, 88), (92, 90), (94, 90)]: obj(x, y, 'cone')
    for x, y in [(90, 86), (96, 86), (90, 92), (96, 92)]: tenta(x, y, 'semaforo')
    for x, y in [(91, 80), (95, 80), (91, 97), (95, 97)]: tenta(x, y, 'poste')


def parque():
    """Parque: x 50..87, y 143..190, com lago, caminhos e um posto de guardas."""
    X0, Y0, X1, Y1 = 50, 143, 87, 190
    piso(X0, Y0, X1, Y1, 'grama')
    piso(66, Y0, 70, Y1, 'caminho'); piso(X0, 160, X1, 164, 'caminho'); piso(X0, 178, X1, 182, 'caminho')
    # lago: bordas de pedra e água (piso 'lava' não: usa 'quadra' azul como espelho d'água, barrado por murete)
    for (xa, ya, xb, yb) in [(54, 146, 64, 157), (72, 168, 84, 177)]:
        piso(xa, ya, xb, yb, 'quadra')
        moldura(xa - 1, ya - 1, xb + 1, yb + 1, 'concreto', 0.5)
        vao((xa + xb) // 2, ya - 1, 'caminho'); vao((xa + xb) // 2, yb + 1, 'caminho')
    for x, y in [(60, 152), (78, 172)]: tenta(x, y, 'fonte')
    posto_x, posto_y = 55, 168
    predio(posto_x, posto_y, posto_x + 8, posto_y + 5, 'cabana', 'tabua', 'forro-madeira', 'telha')
    porta(posto_x + 4, posto_y, 'porta-casa', 'tabua'); porta(posto_x + 8, posto_y + 3, 'porta-casa', 'tabua'); porta(posto_x, posto_y + 3, 'porta-casa', 'tabua')
    janelas([(posto_x + 2, posto_y), (posto_x + 6, posto_y), (posto_x + 2, posto_y + 5), (posto_x + 6, posto_y + 5)])
    moveis([(posto_x + 1, posto_y + 1, 'escrivaninha'), (posto_x + 2, posto_y + 1, 'cadeira'), (posto_x + 7, posto_y + 1, 'estante'), (posto_x + 7, posto_y + 4, 'caixa'), (posto_x + 4, posto_y + 4, 'mesa')])
    arvores([(52, 144), (58, 145), (68, 148), (72, 150), (84, 150), (52, 160 - 2), (75, 158), (84, 159), (52, 175), (63, 176), (72, 165), (80, 165), (52, 186), (60, 187), (73, 186), (84, 186), (62, 172), (80, 180), (56, 163), (64, 163), (74, 163)])
    for x, y in [(64, 161), (72, 161), (64, 179), (72, 179), (68, 150), (68, 172), (68, 186), (86, 162), (51, 162)]: tenta(x, y, 'poste')
    for x, y in [(65, 163), (71, 163), (65, 181), (71, 181), (67, 154), (69, 170), (67, 184)]: tenta(x, y, 'banco')
    for x, y in [(66, 162), (70, 180), (68, 156)]: tenta(x, y, 'lixeira')


def bairros():
    """Casas em vilas: as quadras de cima (r1), a da direita (c4, r3) e as de baixo (r4), com capela, campo e oficina por perto."""
    n = 0
    for i, c in enumerate((C1, C2, C3, C4)):
        n += vila(c[0], c[1], 3, 28, seed=i)
        fundos(c[0], c[1], 29, 34, 34)
    n += vila(C4[0], C4[1], 100, 129, seed=1)
    for i, c in enumerate((C1, C3, C4)):
        n += vila(c[0], c[1], 146, 171, seed=i + 1)
    return n


def capela(x0, y0):
    """Capela de pedra de 14 x 12 com o altar ao fundo, bancos e três portas."""
    X0, Y0, X1, Y1 = x0, y0, x0 + 13, y0 + 11
    piso(X0 - 2, Y0 - 2, X1 + 2, Y1 + 3, 'caminho')
    predio(X0, Y0, X1, Y1, 'templo', 'laje-templo', 'forro-gesso', 'telha')
    linha_h(X0 + 1, X1 - 1, Y0 + 3, 'interna-bege')
    for x in (X0 + 6, X0 + 7): vao(x, Y0 + 3, 'laje-templo')
    porta(X0 + 6, Y1, 'porta-casa', 'laje-templo'); porta(X0 + 7, Y1, 'porta-casa', 'laje-templo'); porta(X0, Y0 + 8, 'porta-casa', 'laje-templo'); porta(X1, Y0 + 8, 'porta-casa', 'laje-templo')
    janelas([(X0, Y0 + 5), (X1, Y0 + 5), (X0 + 3, Y1), (X1 - 3, Y1), (X0 + 3, Y0), (X1 - 3, Y0), (X0, Y0 + 2), (X1, Y0 + 2)])
    for y in (Y0 + 5, Y0 + 7, Y0 + 9):
        for x in list(range(X0 + 2, X0 + 6)) + list(range(X0 + 8, X0 + 12)): obj(x, y, 'banco')
    moveis([(X0 + 6, Y0 + 1, 'bloco'), (X0 + 7, Y0 + 1, 'bloco'), (X0 + 2, Y0 + 1, 'planta'), (X0 + 11, Y0 + 1, 'planta'), (X0 + 2, Y0 + 2, 'caixa'), (X0 + 11, Y0 + 2, 'caixa')])


def campo(x0, y0, x1, y1):
    """Campo de várzea: gramado com cerca baixa, dois gols de bloco e arquibancada de bancos."""
    piso(x0, y0, x1, y1, 'grama')
    moldura(x0, y0, x1, y1, 'cerca', 0.5)
    for x in ((x0 + x1) // 2 - 1, (x0 + x1) // 2, (x0 + x1) // 2 + 1): vao(x, y1, 'caminho'); vao(x, y0, 'caminho')
    for y in ((y0 + y1) // 2, (y0 + y1) // 2 + 1): vao(x0, y, 'caminho'); vao(x1, y, 'caminho')
    my = (y0 + y1) // 2
    for x in range(x0 + 2, x1 - 1, 3): obj(x, y0 + 2, 'banco')
    for dy in (-2, 3): obj(x0 + 3, my + dy, 'bloco'); obj(x1 - 3, my + dy, 'bloco')
    arvores([(x0 + 1, y1 - 1), (x1 - 1, y1 - 1), (x0 + 1, y0 + 4), (x1 - 1, y0 + 4)])


def oficina(x0, y0):
    """Oficina mecânica: galpão de 18 x 11 com dois fossos de trabalho, carros e barris; pátio de carros à frente."""
    X0, Y0, X1, Y1 = x0, y0, x0 + 17, y0 + 10
    piso(X0 - 2, Y0 - 1, X1 + 2, Y1 + 5, 'laje-posto')
    predio(X0, Y0, X1, Y1, 'concreto', 'laje-posto', 'forro-gesso', 'laje')
    for x in (X0 + 3, X0 + 4, X0 + 5, X0 + 11, X0 + 12, X0 + 13): vao(x, Y1, 'laje-posto')
    porta(X0, Y0 + 5, 'porta-casa', 'laje-posto'); porta(X1, Y0 + 5, 'porta-casa', 'laje-posto'); porta(X0 + 8, Y0, 'porta-casa', 'laje-posto')
    janelas([(X0 + 2, Y0), (X0 + 14, Y0), (X0, Y0 + 2), (X1, Y0 + 2), (X0, Y0 + 8), (X1, Y0 + 8), (X0 + 8, Y1)])
    moveis([(X0 + 4, Y0 + 5, 'carro-parado-amarelo'), (X0 + 12, Y0 + 5, 'carro-parado-azul'), (X0 + 1, Y0 + 1, 'estante'), (X0 + 2, Y0 + 1, 'estante'), (X0 + 15, Y0 + 1, 'estante'), (X0 + 16, Y0 + 1, 'caixa'),
            (X0 + 16, Y0 + 9, 'barril'), (X0 + 15, Y0 + 9, 'barril'), (X0 + 1, Y0 + 9, 'bloco'), (X0 + 8, Y0 + 2, 'escrivaninha'), (X0 + 9, Y0 + 2, 'cadeira'), (X0 + 8, Y0 + 8, 'caixa')])
    obj(X0 + 5, Y1 + 3, 'carro-parado'); obj(X0 + 12, Y1 + 3, 'carro'); obj(X0 + 8, Y1 + 4, 'barril'); obj(X0 + 17, Y1 + 3, 'cacamba'); obj(X0 + 1, Y1 + 3, 'cacamba')


def bordas():
    """A borda do mapa: fachada de prédio de apartamentos, 1 célula."""
    moldura(0, 0, W - 1, H - 1, 'predio-apto', 1.5, telhado='laje')
    for x in range(W):
        for y in (0, H - 1): g[y][x]['piso'] = 'passeio'


# ======================================================================================
def montar():
    ruas()
    bairros()
    escola(); praca(); mercado(); posto(); estacionamento(); escritorios(); beco(); parque()
    capela(8, 176); campo(100, 176, 134, 188); oficina(154, 174)
    avenida_lugar(); rotatoria()
    bordas()


# ---- análise
def passavel(x, y):
    if not dentro(x, y): return False
    c = g[y][x]
    if c['parede'] is not None and 'porta' not in c['flags']: return False
    return c['objeto'] not in BARRA


def bfs(x0, y0):
    campo = {(x0, y0): 0}
    f = deque([(x0, y0)])
    while f:
        x, y = f.popleft()
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            n = (x + dx, y + dy)
            if n not in campo and passavel(*n):
                campo[n] = campo[(x, y)] + 1
                f.append(n)
    return campo


def caminho(a, b):
    ant = {a: None}
    f = deque([a])
    while f:
        p = f.popleft()
        if p == b: break
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            n = (p[0] + dx, p[1] + dy)
            if n not in ant and passavel(*n):
                ant[n] = p; f.append(n)
    assert b in ant, ('sem caminho', a, b)
    r = []
    p = b
    while p: r.append(p); p = ant[p]
    return r[::-1]


FOLGA = 0.3


def trilha_ok(a, b):
    n = max(1, math.ceil(math.hypot(b[0] - a[0], b[1] - a[1])))
    for i in range(n + 1):
        x = a[0] + (b[0] - a[0]) * i / n; y = a[1] + (b[1] - a[1]) * i / n
        # a Mapa guarda o centro (x + 0,5) e a célula é o piso dele; o jogador (raio 0,25) tem de caber: o altar e o renascer caem nos pontos da trilha
        if not all(passavel(int(x + 0.5 + dx), int(y + 0.5 + dy)) for dx in (-FOLGA, 0, FOLGA) for dy in (-FOLGA, 0, FOLGA)): return False
    return True


def simplificar(p):
    """Do caminho de células, fica o menor número de pontos cujas retas seguem livres (cresce a reta até a primeira que bate)."""
    out = [p[0]]
    i = 0
    while i < len(p) - 1:
        j = i + 1
        while j + 1 < len(p) and trilha_ok(p[i], p[j + 1]): j += 1
        out.append(p[j]); i = j
    return out


def abrir_passagens():
    """Móvel que barra tampa um cômodo inteiro: tira o móvel que separa o alcançável do bolsão (o mínimo, um por vez)."""
    tirados = 0
    while True:
        campo = bfs(*NASCER)
        achou = None
        for y in range(H):
            for x in range(W):
                c = g[y][x]
                if c['objeto'] in BARRA and c['parede'] is None and not c['objeto'].startswith(('carro', 'torre', 'totem')):
                    viz = [(x + dx, y + dy) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))]
                    if any(v in campo for v in viz) and any(v not in campo and passavel(*v) for v in viz):
                        achou = c; break
            if achou: break
        if not achou: return tirados
        achou['objeto'] = None
        tirados += 1


# pontos de passagem do circuito (células): cada um já passável
ROTA = [
    (20, 84), (19, 76), (19, 66), (19, 60), (30, 56), (36, 55), (40, 56), (49, 56), (57, 62), (68, 63), (86, 62), (93, 62), (98, 62), (101, 70), (116, 68), (117, 64), (117, 58), (126, 57), (133, 62), (140, 62), (150, 64),
    (178, 64), (178, 58), (180, 55), (189 - 4, 57), (186, 66), (186, 78), (186, 84), (142, 88), (140, 96), (140, 112), (134, 113), (126, 113), (118, 108), (118, 102), (117, 99), (110, 96), (97, 95), (93, 93), (93, 87),
    (93, 95), (93, 106), (87, 112), (78, 112), (68, 112), (68, 120), (68, 129), (68, 131), (68, 138), (93, 138), (93, 164), (118, 182), (142, 176), (172, 184), (172, 158), (142, 150), (142, 138), (110, 138), (44, 138), (44, 186), (24, 172), (21, 134), (20, 125), (20, 110), (20, 99), (20, 96), (24, 90), (20, 84),
]
LUGARES = [
    (19, 62, 9, 'Old School'), (68, 62, 11, 'Bandstand Square'), (117, 58, 12, 'Corner Market'), (168, 65, 11, 'Fuel Stop'), (120, 111, 12, 'Glass Tower'),
    (68, 114, 13, 'Car Park'), (20, 114, 9, 'Back Alley'), (135, 88, 12, 'Main Avenue'),
]
NASCER = (20, 84)
MARCO = (93, 86)


def escrever(destino, previa=None):
    def chave(cel): return (cel['piso'], cel['parede'], cel['altura'] if cel['parede'] else None, cel['flags'], cel['objeto'], cel['teto'], cel['telhado'])
    pool = [chr(c) for c in range(33, 127) if chr(c) not in ':']
    pool += [chr(c) for c in range(0x00C0, 0x0250)] + [chr(c) for c in range(0x0370, 0x0400)] + [chr(c) for c in range(0x0400, 0x0500)]
    leg, usados = {}, {}

    def letra(k):
        if k not in usados:
            usados[k] = pool.pop(0)
            leg[usados[k]] = k
        return usados[k]
    linhas = [''.join(letra(chave(c)) for c in row) for row in g]

    def attrs(k):
        piso_, par, alt, flags, o, teto_, telh = k
        a = [f'piso={piso_}']
        if par: a += [f'parede={par}', f'altura={alt:g}']
        a += sorted(flags)
        if o: a.append(f'objeto={o}')
        if teto_: a.append(f'teto={teto_}')
        if telh: a.append(f'telhado={telh}')
        return ' '.join(a)
    cab = ['id: cidade', 'nome: City', 'tema: cidade', f'nascer: {NASCER[0]} {NASCER[1]}', f'marco: {MARCO[0]} {MARCO[1]}']
    cab.append('circuito: ' + ' '.join(f'{x},{y}' for x, y in CIRCUITO))
    cab += [f'lugar: {x} {y} {r} {n}' for x, y, r, n in LUGARES]
    sai = cab + ['legenda:'] + [f'{ch}: {attrs(k)}' for ch, k in leg.items()] + ['grade:'] + linhas
    open(destino, 'w', encoding='utf-8').write('\n'.join(sai) + '\n')
    print(len(leg), 'peças na legenda', file=sys.stderr)
    if previa:
        sim = {}
        out = []
        for y in range(H):
            lin = ''
            for x in range(W):
                c = g[y][x]
                if c['parede']: ch = '+' if 'porta' in c['flags'] else ('o' if 'janela' in c['flags'] else '#')
                elif c['objeto'] in ('carro',): ch = 'C'
                elif c['objeto'] in BARRA: ch = '%'
                elif c['objeto']: ch = ','
                elif c['teto']: ch = '_'
                elif c['piso'] in ('asfalto', 'faixa', 'faixa-h', 'av-pontilhada-h', 'zebra', 'zebra-h'): ch = '='
                elif c['piso'] == 'canteiro': ch = '"'
                elif c['piso'] in ('passeio',): ch = ':'
                else: ch = '.'
                lin += ch
            out.append(lin)
        for x, y in CIRCUITO: out[y] = out[y][:x] + 'X' + out[y][x + 1:]
        open(previa, 'w').write('\n'.join(out) + '\n')


if __name__ == '__main__':
    montar()
    print('móveis tirados para abrir passagem:', abrir_passagens(), file=sys.stderr)
    origem = NASCER
    campo = bfs(*origem)
    for nome, p in [('nascer', NASCER), ('marco', MARCO)] + [(f'rota{i}', p) for i, p in enumerate(ROTA)]:
        assert p in campo, f'{nome} {p} inalcançável (passável: {passavel(*p)})'
    pts = []
    for a, b in zip(ROTA, ROTA[1:]):
        pts += caminho(a, b)[:-1]
    pts.append(ROTA[-1])
    CIRCUITO = simplificar(pts)
    # o circuito é um anel: o último ponto é o primeiro e sai
    CIRCUITO = CIRCUITO[:-1] if CIRCUITO[-1] == CIRCUITO[0] else CIRCUITO
    for a, b in zip(CIRCUITO, CIRCUITO[1:] + CIRCUITO[:1]): assert trilha_ok(a, b), ('reta ocupada', a, b)
    carros = sum(1 for row in g for c in row if c['objeto'] == 'carro')
    objs = sum(1 for row in g for c in row if c['objeto'])
    print('circuito', len(CIRCUITO), 'pontos; carros dirigíveis', carros, '; objetos', objs, file=sys.stderr)
    escrever(sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else None)
