"""Gera mapas/geleira.txt (128 x 128): terreno, lago, estradas e os sete lugares viram a grade e a legenda.
Uso: python3 jogo/ferramentas/gera_geleira.py jogo/src/main/resources/mapas/geleira.txt
Tudo é determinístico (sementes fixas). O desenho está nas funções dos lugares; mexa nelas e gere de novo."""
import math
import random
import sys

W = H = 128
sorteio = random.Random(11)


def novo(piso='neve'):
    return dict(piso=piso, parede=None, altura=1.5, flags=frozenset(), objeto=None, teto=None, telhado=None)


g = [[novo() for _ in range(W)] for _ in range(H)]
reservado = [[False] * W for _ in range(H)]  # estrada, lugar e o que o terreno solto não pode cobrir
protegidos = []  # retângulos (prédios, navio, gruta) que as estradas não cortam: as portas já estão no desenho
lugares = []
circuito = []


def dentro(x, y):
    return 0 <= x < W and 0 <= y < H


def c(x, y):
    return g[y][x]


def ruido(x, y, sal):
    n = (x * 374761393 + y * 668265263 + sal * 1274126177) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0


def suave(x, y, sal, escala):
    """Ruído de valor suave, 0..1, com manchas de `escala` células."""
    gx, gy = math.floor(x / escala), math.floor(y / escala)
    fx, fy = x / escala - gx, y / escala - gy
    fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
    a = ruido(gx, gy, sal) * (1 - fx) + ruido(gx + 1, gy, sal) * fx
    b = ruido(gx, gy + 1, sal) * (1 - fx) + ruido(gx + 1, gy + 1, sal) * fx
    return a * (1 - fy) + b * fy


def poe(x, y, **kw):
    if dentro(x, y):
        c(x, y).update(kw)


def sinaliza(x, y, *flags):
    if dentro(x, y):
        c(x, y)['flags'] = c(x, y)['flags'] | frozenset(flags)


def limpa(x, y):
    """Terreno aberto: sem parede, objeto, teto nem marca de piso."""
    if dentro(x, y):
        c(x, y).update(parede=None, altura=1.5, flags=frozenset(), objeto=None, teto=None, telhado=None)


def piso(x0, y0, x1, y1, p, teto=None, flags=()):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            limpa(x, y)
            poe(x, y, piso=p, teto=teto, flags=frozenset(flags))
            reservado[y][x] = True


def parede(x, y, tex, altura=1.5, flags=()):
    if dentro(x, y):
        c(x, y).update(parede=tex, altura=altura, flags=frozenset(flags), objeto=None)
        reservado[y][x] = True


def moldura(x0, y0, x1, y1, tex, altura=1.5):
    for x in range(x0, x1 + 1):
        parede(x, y0, tex, altura); parede(x, y1, tex, altura)
    for y in range(y0, y1 + 1):
        parede(x0, y, tex, altura); parede(x1, y, tex, altura)


def porta(x, y, tex, p, teto=None):
    poe(x, y, parede=tex, altura=1.5, flags=frozenset(['porta']), piso=p, objeto=None, teto=teto)


def abertura(x, y, p, teto=None):
    limpa(x, y)
    poe(x, y, piso=p, teto=teto)
    reservado[y][x] = True


def janela(x, y):
    sinaliza(x, y, 'janela')


solto = False  # no terreno solto, um objeto que não cabe só é pulado; nos lugares, é erro de desenho


def obj(x, y, o):
    if not dentro(x, y):
        return False
    cel = c(x, y)
    if cel['parede'] is not None or cel['objeto'] is not None:
        if not solto:
            print(f'aviso: {o} em ({x}, {y}) não cabe: {cel["parede"] or cel["objeto"]}', file=sys.stderr)
        return False
    cel['objeto'] = o
    reservado[y][x] = True
    return True


def objs(lista, o):
    for x, y in lista:
        obj(x, y, o)


def disco(cx, cy, r, f):
    for y in range(int(cy - r - 1), int(cy + r + 2)):
        for x in range(int(cx - r - 1), int(cx + r + 2)):
            if dentro(x, y) and (x - cx) ** 2 + (y - cy) ** 2 <= r * r:
                f(x, y)


def protege(x0, y0, x1, y1):
    protegidos.append((x0, y0, x1, y1))


def protegido(x, y):
    return any(x0 <= x <= x1 and y0 <= y <= y1 for x0, y0, x1, y1 in protegidos)


def perto_do_circuito(x, y, folga=2.5):
    for (ax, ay), (bx, by) in zip(CIRCUITO, CIRCUITO[1:] + CIRCUITO[:1]):
        t = max(0.0, min(1.0, ((x - ax) * (bx - ax) + (y - ay) * (by - ay)) / ((bx - ax) ** 2 + (by - ay) ** 2)))
        if math.hypot(x - ax - t * (bx - ax), y - ay - t * (by - ay)) < folga:
            return True
    return False


def monte(cx, cy, rx, ry, alt=0.5, na_reserva=True):
    """Um monte de neve soprado pelo vento (parede baixa) numa elipse; nunca fecha o circuito. `na_reserva` False: só onde nada foi desenhado."""
    for y in range(int(cy - ry) - 1, int(cy + ry) + 2):
        for x in range(int(cx - rx) - 1, int(cx + rx) + 2):
            if (dentro(x, y) and ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2 <= 1 and c(x, y)['parede'] is None and c(x, y)['objeto'] is None
                    and not protegido(x, y) and not perto_do_circuito(x, y) and (na_reserva or not reservado[y][x])):
                parede(x, y, 'monte-de-neve', alt)


def estrada(pontos, largura=3, p='neve-pisada'):
    """Abre uma estrada de neve batida pelos pontos (retas), limpando o que houver."""
    for (ax, ay), (bx, by) in zip(pontos, pontos[1:]):
        n = int(max(abs(bx - ax), abs(by - ay))) * 2 + 1
        for i in range(n + 1):
            x = ax + (bx - ax) * i / n
            y = ay + (by - ay) * i / n
            disco(x + 0.5, y + 0.5, largura / 2, lambda xx, yy: None if protegido(xx, yy) else (limpa(xx, yy), poe(xx, yy, piso=p), reservado[yy].__setitem__(xx, True)))


# ------------------------------------------------------------------------------------------------ limite e lago
def limite():
    for y in range(H):
        for x in range(W):
            borda = min(x, y, W - 1 - x, H - 1 - y)
            espessura = 3 + 4 * suave(x, y, 1, 9) + (1.5 if borda < 2 else 0)
            if borda < espessura:
                poe(x, y, parede='rocha-nevada' if suave(x, y, 78, 14) < 0.45 else 'gelo-glacial', altura=1.5)


LAGO = (64, 66, 25, 17)


def forma_do_lago(x, y, folga=0.0):
    cx, cy, rx, ry = LAGO
    u, v = (x - cx) / rx, (y - cy) / ry
    return math.hypot(u, v) * (1 + 0.28 * (suave(x, y, 5, 7) - 0.5)) < 1 + folga


def rio(pontos, largura):
    """Um rio congelado: gelo que escorrega, de ponto a ponto, serpenteando."""
    for (ax, ay), (bx, by) in zip(pontos, pontos[1:]):
        n = int(max(abs(bx - ax), abs(by - ay))) * 2 + 1
        for i in range(n + 1):
            t = i / n
            x, y = ax + (bx - ax) * t, ay + (by - ay) * t
            desvio = (suave(x, y, 71, 6) - 0.5) * 5
            disco(x + desvio * (by - ay) / (abs(bx - ax) + abs(by - ay) + 1), y - desvio * (bx - ax) / (abs(bx - ax) + abs(by - ay) + 1), largura / 2,
                  lambda xx, yy: poe(xx, yy, piso='gelo', flags=frozenset(['escorrega'])) if c(xx, yy)['parede'] is None else None)


def lago():
    for y in range(H):
        for x in range(W):
            if forma_do_lago(x, y):
                cx, cy, rx, ry = LAGO
                fundo = math.hypot((x - cx) / rx, (y - cy) / ry)
                poe(x, y, piso='gelo-escuro' if fundo < 0.55 else 'gelo', flags=frozenset(['escorrega']))
            elif forma_do_lago(x, y, 0.1) and ruido(x, y, 6) < 0.55:
                poe(x, y, piso='gelo-branco', flags=frozenset(['escorrega']))  # a franja de gelo fino na margem
    rio([(86, 5), (84, 22), (88, 36), (80, 48), (76, 56)], 4)
    rio([(52, 80), (44, 92), (38, 100), (36, 116)], 4)
    ilhas = [(48, 58, 2.6), (78, 74, 3.0), (60, 80, 2.2), (70, 56, 2.4)]
    for ix, iy, r in ilhas:
        disco(ix, iy, r, lambda x, y: poe(x, y, piso='neve', flags=frozenset()))
        reservado[iy][ix] = True
    return ilhas


# ------------------------------------------------------------------------------------------------ lugares
def novo_lugar(nome, x, y, raio):
    lugares.append((x, y, raio, nome))


def muralha(cx, cy, r0, var, sal, tex_alta, tex_baixa, espessura=2, vao=None, alturas=(1.0, 1.5)):
    """Um anel de gelo e rocha em volta de um lugar; as estradas abrem os vãos depois. `vao` = (a0, a1) em graus: o arco sem parede; `alturas` = (baixa, alta)."""
    for a in range(0, 360):
        if vao and vao[0] <= a <= vao[1]:
            continue
        r = r0 + var * suave(a, 0, sal, 6)
        for e in range(espessura):
            parede(round(cx + (r + e) * math.cos(math.radians(a))), round(cy + (r + e) * math.sin(math.radians(a))), tex_alta if e else tex_baixa, alturas[e])


def pico():
    """Aurora Peak: a clareira do pico (o marco), com a agulha de gelo, cristais e blocos de cobertura. Entradas: sudeste e leste (a estrada), norte e oeste (as trilhas)."""
    cx, cy = 26, 26
    disco(cx, cy, 11.5, lambda x, y: (limpa(x, y), poe(x, y, piso='neve-pisada' if ruido(x, y, 3) < 0.8 else 'neve'), reservado[y].__setitem__(x, True)))
    muralha(cx, cy, 12.5, 1.8, 21, 'gelo-glacial', 'rocha-nevada')
    obj(21, 20, 'pico-de-gelo')
    # o pico é um sprite de 7 x 11 numa célula só: o anel de rocha baixa a ~3 células impede o jogador de entrar na montanha
    disco(21, 20, 3.4, lambda x, y: math.hypot(x - 21, y - 20) >= 2.5 and parede(x, y, 'rocha-nevada', 1.0))
    objs([(16, 25), (20, 31), (33, 20), (33, 31), (22, 34), (30, 17), (17, 21)], 'cristal-ciano')
    objs([(15, 30), (28, 35), (35, 25), (19, 17)], 'cristal-violeta')
    objs([(24, 23), (30, 23), (24, 29), (21, 26), (33, 27), (28, 33)], 'bloco-de-gelo')
    for mx, my, rx, ry in [(31, 32, 2.5, 1.5), (17, 27, 1.8, 2.6), (22, 33, 2.2, 1.2), (31, 19, 2.6, 1.3), (35, 25, 1.5, 2.2), (20, 15, 2.2, 1.2)]:
        monte(mx, my, rx, ry)
    novo_lugar('Aurora Peak', cx, cy, 13)


def farol():
    """North Beacon: a torre do farol (sprite de 2 x 6 células, o marco do lugar) numa ponta de rocha, com um anel de meio-muro em volta, e a casa do faroleiro ao lado.
    Entradas: oeste e leste (a estrada), sul (do lago) e norte (a trilha de fora)."""
    cx, cy = 66, 17
    disco(cx, cy, 9.5, lambda x, y: (limpa(x, y), poe(x, y, piso='neve-pisada'), reservado[y].__setitem__(x, True)))
    muralha(cx, cy, 10.5, 1.5, 22, 'gelo-glacial', 'rocha-nevada', vao=(55, 125))  # o arco sul aberto: a torre se vê de quem chega do lago
    obj(cx, cy, 'farol-gelo')
    disco(cx, cy, 3.4, lambda x, y: math.hypot(x - cx, y - cy) >= 2.5 and parede(x, y, 'rocha-nevada', 0.5))  # um meio-muro: impede de encostar e deixa a torre aparecer inteira, o marco do lugar
    # a casa do faroleiro: sala de estar, cama, fogão e o gerador do farol
    moldura(70, 9, 77, 14, 'cabana'); protege(70, 9, 77, 14)
    piso(71, 10, 76, 13, 'tabua', 'forro-madeira')
    porta(72, 14, 'porta-interna', 'tabua', 'forro-madeira')
    janela(74, 9); janela(77, 11); janela(74, 14)
    objs([(71, 10), (72, 10)], 'cama'); obj(75, 10, 'fogao'); obj(76, 10, 'geladeira'); obj(76, 12, 'mesa'); obj(75, 12, 'cadeira'); obj(76, 13, 'barril')
    obj(71, 12, 'estante'); obj(71, 13, 'maquina-lab')
    objs([(58, 21), (59, 21), (58, 22), (60, 11), (61, 11)], 'caixa')
    objs([(60, 13), (72, 19), (61, 23), (62, 11)], 'barril')
    objs([(60, 17), (72, 16), (70, 24), (62, 21)], 'poste')
    novo_lugar('North Beacon', cx, cy, 12)


def estacao():
    """Polar Station: prédio de pesquisa com laboratório, dormitório, refeitório e gerador. Portas: oeste (estrada), sul (do lago) e leste (trilha de fora)."""
    x0, y0, x1, y1 = 90, 12, 115, 37
    moldura(x0, y0, x1, y1, 'estacao'); protege(x0, y0, x1, y1)
    # os cômodos (o interior é de x0+1 a x1-1)
    piso(x0 + 1, y0 + 1, x1 - 1, y1 - 1, 'lab-piso', 'forro-luz')
    piso(91, 25, 114, 27, 'lab-piso', 'forro-luz')                 # o corredor
    piso(91, 13, 98, 23, 'lab-piso', 'forro-luz')                  # laboratório
    piso(100, 13, 104, 23, 'escritorio-piso', 'forro-gesso')       # sala do rádio
    piso(106, 13, 114, 23, 'carpete', 'forro-madeira')             # dormitório
    piso(91, 29, 98, 36, 'laje-posto', 'forro-gesso')              # gerador e depósito
    piso(100, 29, 104, 36, 'escritorio-piso', 'forro-gesso')       # recepção
    piso(106, 29, 114, 36, 'ceramica', 'forro-gesso')              # refeitório e cozinha
    for x in range(x0 + 1, x1):
        parede(x, 24, 'interna-bege'); parede(x, 28, 'interna-bege')
    for y in list(range(13, 24)) + list(range(29, 37)):
        parede(99, y, 'interna-bege'); parede(105, y, 'interna-bege')
    for x, y in [(94, 24), (102, 24), (110, 24), (94, 28), (102, 28), (110, 28)]:
        porta(x, y, 'porta-interna', 'lab-piso', 'forro-luz')
    porta(99, 18, 'porta-interna', 'lab-piso', 'forro-luz'); porta(105, 18, 'porta-interna', 'carpete', 'forro-luz')
    porta(99, 33, 'porta-interna', 'laje-posto', 'forro-gesso'); porta(105, 33, 'porta-interna', 'ceramica', 'forro-gesso')
    # as portas de fora
    porta(x0, 26, 'porta-vidro', 'lab-piso', 'forro-luz'); porta(x1, 26, 'porta-vidro', 'lab-piso', 'forro-luz')
    porta(102, y1, 'porta-vidro', 'escritorio-piso', 'forro-gesso'); porta(103, y1, 'porta-vidro', 'escritorio-piso', 'forro-gesso')
    for x, y in [(93, y0), (95, y0), (97, y0), (108, y0), (110, y0), (112, y0), (x0, 16), (x0, 20), (x0, 31), (x0, 34), (x1, 16), (x1, 20), (x1, 31), (x1, 34),
                 (93, y1), (96, y1), (108, y1), (111, y1), (101, y0), (103, y0)]:
        janela(x, y)
    # laboratório
    for x in (92, 93, 94, 95): obj(x, 17, 'balcao-cozinha')
    for x in (92, 93, 94, 95): obj(x, 20, 'balcao-cozinha')
    objs([(96, 14), (97, 14), (92, 14), (93, 14)], 'maquina-lab')
    objs([(92, 22), (97, 18), (97, 21)], 'maquina-lab')
    objs([(96, 22), (97, 22)], 'geladeira')
    objs([(94, 13), (95, 13)], 'lousa-esq'); obj(91, 13, 'estante')
    objs([(93, 18), (94, 21), (96, 17)], 'cadeira')
    # sala do rádio
    objs([(101, 14), (102, 14), (103, 14)], 'escrivaninha')
    objs([(101, 15), (103, 15)], 'cadeira')
    objs([(101, 22), (102, 22), (103, 22)], 'estante')
    obj(104, 20, 'maquina-lab'); obj(100, 20, 'planta')
    # dormitório: seis camas
    for x, y in [(107, 14), (110, 14), (113, 14), (107, 21), (110, 21), (113, 21)]:
        obj(x, y, 'cama'); obj(x + 1, y, 'criado-mudo')
    objs([(106, 17), (114, 17), (106, 18), (114, 18)], 'estante')
    obj(110, 18, 'cadeira'); obj(109, 17, 'planta')
    # gerador e depósito
    objs([(92, 30), (93, 30), (94, 30)], 'barril')
    objs([(91, 33), (91, 34), (92, 34), (97, 30), (97, 31)], 'caixa')
    objs([(95, 33), (96, 33)], 'maquina-lab')
    objs([(92, 36), (93, 36), (94, 36)], 'prateleira')
    # recepção
    objs([(101, 31), (102, 31)], 'balcao-caixa'); obj(104, 30, 'planta'); obj(100, 35, 'sofa'); obj(101, 35, 'sofa')
    # refeitório
    objs([(107, 30), (108, 30), (109, 30), (110, 30)], 'balcao-cozinha'); obj(111, 30, 'fogao'); obj(112, 30, 'geladeira'); obj(113, 30, 'geladeira')
    for x, y in [(108, 33), (111, 33), (108, 35), (111, 35)]:
        obj(x, y, 'mesa'); obj(x - 1, y, 'cadeira'); obj(x + 1, y, 'cadeira')
    obj(114, 35, 'lixeira')
    # o pátio: antena, tanques, trenós
    objs([(119, 16), (86, 33), (121, 30)], 'antena')
    objs([(88, 17), (88, 18), (89, 17), (118, 38), (119, 38), (96, 40), (97, 40)], 'barril')
    objs([(86, 14), (87, 14), (112, 40), (113, 40)], 'caixa')
    objs([(92, 40), (106, 40), (88, 29), (118, 22)], 'poste')
    obj(86, 20, 'treno'); obj(120, 36, 'treno')
    for mx, my, rx, ry in [(84, 24, 2, 3), (121, 22, 2, 3), (97, 43, 3, 1.5), (112, 44, 3, 1.5), (86, 40, 2.5, 2), (121, 40, 2, 2.5), (100, 8, 3, 1.2), (108, 7, 2.5, 1.2), (85, 12, 2, 1.5), (80, 36, 2, 1.4), (91, 45, 3, 1.2), (104, 45, 3, 1.4), (119, 43, 2, 1.4), (123, 20, 1.5, 3)]:
        monte(mx, my, rx, ry)
    novo_lugar('Polar Station', 102, 25, 17)


def vila():
    """Hearth Village: três cúpulas de iglu (sprite gigante sobre uma base baixa, que se leem de fora), um iglu de parede com a fogueira dentro e a casa do chefe, em volta da fogueira, atrás de um quebra-vento baixo de blocos."""
    cx, cy = 108, 88
    disco(cx, cy, 13, lambda x, y: (limpa(x, y), poe(x, y, piso='neve-pisada'), reservado[y].__setitem__(x, True)))
    muralha(cx, cy, 14.5, 1.2, 23, 'gelo-glacial', 'iglu', alturas=(0.5, 0.5))  # baixo: as cúpulas aparecem por cima dele

    def iglu(ix, iy, r, portal, interior):
        """Um iglu redondo de raio r centrado em (ix, iy), com um túnel de entrada de 2 células para `portal` ('n', 's', 'l', 'o')."""
        ux, uy = {'n': (0, -1), 's': (0, 1), 'l': (1, 0), 'o': (-1, 0)}[portal]
        ext = int(r) + 1
        protege(ix - ext, iy - ext, ix + ext, iy + ext)
        fx, fy = ix + ux * (int(r) + 3), iy + uy * (int(r) + 3)  # o fim do túnel
        protege(min(ix, fx) - 1, min(iy, fy) - 1, max(ix, fx) + 1, max(iy, fy) + 1)
        piso(ix - int(r) - 1, iy - int(r) - 1, ix + int(r) + 1, iy + int(r) + 1, 'neve-pisada')
        disco(ix + 0.5, iy + 0.5, r, lambda x, y: parede(x, y, 'iglu', 1.5) if math.hypot(x - ix, y - iy) > r - 1.5 else (limpa(x, y), poe(x, y, piso='neve-pisada', teto='teto-gelo')))
        for s_ in range(int(r - 1), int(r) + 3):  # o túnel: chão e teto entre duas paredes
            tx, ty = ix + ux * s_, iy + uy * s_
            limpa(tx, ty); poe(tx, ty, piso='neve-pisada', teto='teto-gelo'); reservado[ty][tx] = True
            if s_ > r - 1:
                parede(tx - uy, ty + ux, 'iglu', 1.5); parede(tx + uy, ty - ux, 'iglu', 1.5)
        tx, ty = ix + ux * (int(r) + 3), iy + uy * (int(r) + 3)
        limpa(tx, ty); poe(tx, ty, piso='neve-pisada'); reservado[ty][tx] = True
        obj(ix, iy, 'fogueira-gelo')
        for ox, oy, o in interior:
            obj(ix + ox, iy + oy, o)
    def cupula(ix, iy, r):
        """Uma cúpula de raio r: um sprite gigante no centro (a vista de qualquer lado é a mesma) sobre uma base de 1,5 que impede de entrar nela e barra a vista e o tiro."""
        protege(ix - r - 1, iy - r - 1, ix + r + 1, iy + r + 1)
        piso(ix - r - 1, iy - r - 1, ix + r + 1, iy + r + 1, 'neve-pisada')
        disco(ix + 0.5, iy + 0.5, r, lambda x, y: (x, y) != (ix, iy) and parede(x, y, 'iglu', 1.5))
        obj(ix, iy, 'iglu-cupula')
    # a mobília cabe no miolo livre: hypot(ox, oy) < r - 1,5
    iglu(119, 88, 3, 'o', [(0, -1, 'cama'), (1, -1, 'prateleira'), (1, 1, 'caixa')])
    for ix, iy in [(102, 82), (116, 95), (102, 94)]:
        cupula(ix, iy, 4)
    # a casa do chefe da vila: dois cômodos, com a estrada passando pelo meio (portas ao norte e ao sul)
    moldura(103, 96, 113, 104, 'iglu'); protege(103, 96, 113, 104)
    piso(104, 97, 112, 103, 'neve-pisada', 'teto-gelo')
    for x in range(104, 113):
        parede(x, 100, 'iglu')
    abertura(107, 100, 'neve-pisada', 'teto-gelo'); abertura(108, 100, 'neve-pisada', 'teto-gelo'); abertura(109, 100, 'neve-pisada', 'teto-gelo')
    abertura(108, 96, 'neve-pisada', 'teto-gelo'); abertura(108, 104, 'neve-pisada', 'teto-gelo'); abertura(103, 99, 'neve-pisada', 'teto-gelo')
    objs([(104, 97), (105, 97), (111, 97), (112, 97)], 'caixa'); obj(112, 99, 'cama'); obj(111, 99, 'cama'); obj(105, 99, 'mesa'); obj(106, 98, 'cadeira'); obj(104, 99, 'cadeira')
    objs([(105, 103), (106, 103), (111, 103), (112, 103)], 'barril'); obj(110, 102, 'cama'); obj(104, 101, 'prateleira')
    obj(cx + 2, cy, 'fogueira-gelo')
    for dx_, dy_ in [(-3, 1), (5, -4), (4, 5)]:  # as despensas: uma cúpula pequena num anel baixo, que o jogador não atravessa nem encosta
        disco(cx + dx_, cy + dy_, 1.5, lambda x, y: (x, y) != (cx + dx_, cy + dy_) and parede(x, y, 'iglu', 0.5))
        obj(cx + dx_, cy + dy_, 'iglu-pequeno')
    objs([(cx - 8, cy - 1), (cx + 5, cy + 3), (cx - 5, cy + 2)], 'treno')
    objs([(cx + 2, cy - 2), (cx + 8, cy - 5), (cx + 1, cy + 4), (cx + 3, cy - 3), (cx + 6, cy - 2)], 'bloco-de-gelo')
    objs([(cx + 5, cy - 1), (cx + 4, cy - 8), (cx + 6, cy + 4)], 'barril')
    objs([(cx + 2, cy - 4), (cx - 1, cy + 4), (cx + 5, cy - 6), (cx + 4, cy + 1)], 'poste')
    for mx, my, rx, ry in [(112, 83, 1.8, 1.2), (104, 85, 1.5, 1), (114, 93, 1.5, 1.1)]:
        monte(mx, my, rx, ry)
    novo_lugar('Hearth Village', cx, cy, 16)


def caverna():
    """Crystal Hollow: a gruta de cristais encostada no penhasco do sul. Bocas: norte (do lago), oeste e leste (estrada). Um segredo atrás da parede rachada."""
    x0, y0, x1, y1 = 46, 98, 86, 122
    protege(x0, y0, x1, y1)
    # a casca: tudo parede de gelo, depois a gruta é escavada
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            parede(x, y, 'gelo-glacial')
    def sala(xa, ya, xb, yb, p='rocha-gelada'):
        for y in range(ya, yb + 1):
            for x in range(xa, xb + 1):
                limpa(x, y); poe(x, y, piso=p, teto='teto-gruta'); reservado[y][x] = True
    # antecâmara ao norte e a boca
    sala(59, 99, 73, 105)
    abertura(65, 98, 'neve-pisada'); abertura(66, 98, 'neve-pisada'); abertura(67, 98, 'neve-pisada')
    for x in (65, 66, 67):
        poe(x, 99, teto=None)
    # o salão central, em forma de coração largo
    sala(52, 106, 80, 119)
    for y in range(106, 109):
        for x in list(range(52, 56)) + list(range(77, 81)):
            parede(x, y, 'cristal')
    # túneis oeste e leste
    sala(46, 111, 52, 113); sala(80, 111, 86, 113)
    abertura(46, 112, 'neve-pisada'); abertura(86, 112, 'neve-pisada')
    for x in (46, 86):
        poe(x, 111, parede=None); poe(x, 113, parede=None)
    # ligação entre a antecâmara e o salão
    sala(62, 106, 70, 107)
    # pilares de cristal e as piscinas de gelo
    for px, py in [(58, 108), (58, 116), (74, 108), (74, 116), (66, 109), (62, 115), (70, 115), (66, 118)]:
        for dx in (0, 1):
            for dy in (0, 1):
                parede(px + dx, py + dy, 'cristal')
    for px, py, r in [(66, 114, 2.6), (55, 117, 2.0), (77, 117, 2.0)]:
        disco(px, py, r, lambda x, y: c(x, y)['parede'] is None and poe(x, y, piso='gelo-escuro', flags=frozenset(['escorrega'])))
    objs([(54, 109), (78, 109), (54, 118), (78, 118), (64, 100), (70, 100), (60, 104), (72, 104), (60, 108), (72, 108)], 'cristal-ciano')
    objs([(56, 107), (76, 107), (53, 115), (79, 115), (68, 104), (63, 117), (69, 117)], 'cristal-violeta')
    objs([(57, 113), (75, 113), (66, 108), (60, 119), (72, 119), (55, 111), (77, 111)], 'estalagmite')
    objs([(61, 101), (71, 101)], 'caixa')
    # o segredo: uma câmara de 3 x 3 atrás da parede rachada, no canto leste da antecâmara
    for y in range(99, 106):
        for x in range(74, 79):
            parede(x, y, 'gelo-glacial')
    sala(75, 100, 77, 102)
    obj(75, 101, 'altar-extra')
    parede(74, 101, 'rachada-gelo', flags=['quebravel']); poe(74, 101, teto=None)
    novo_lugar('Crystal Hollow', 66, 110, 21)


def navio():
    """Icebound Ship: o casco preso no gelo, com convés, castelo de popa e a cabine do capitão. Dá para entrar pela proa (leste), pelas brechas do norte e do sul e pela porta da popa (oeste)."""
    cy = 100
    proa, popa = 38, 12
    protege(popa - 1, cy - 8, proa + 1, cy + 8)

    def meia_largura(x):
        t = (x - popa) / (proa - popa)  # 0 na popa, 1 na proa
        return 6.6 * (1 - max(0.0, t - 0.5) / 0.5 * 0.9) if t >= 0 else 0
    for x in range(popa, proa + 1):
        w = meia_largura(x)
        for y in range(round(cy - w), round(cy + w) + 1):
            limpa(x, y); poe(x, y, piso='conves'); reservado[y][x] = True
    for x in range(popa - 1, proa + 2):
        w = meia_largura(x)
        for y in (round(cy - w) - 1, round(cy + w) + 1):
            parede(x, y, 'navio-casco', 1.0)
    for y in range(cy - 7, cy + 8):
        parede(popa - 1, y, 'navio-casco', 1.0)
    # o gelo em volta: placas que escorregam
    disco(25, cy, 17, lambda x, y: c(x, y)['piso'] == 'neve' and c(x, y)['parede'] is None and not reservado[y][x] and ruido(x, y, 8) < 0.55 and poe(x, y, piso='gelo-branco', flags=frozenset(['escorrega'])))
    # as aberturas: brechas ao norte e ao sul, a proa e a porta da popa
    for x in (25, 26, 27): limpa(x, cy - 7); poe(x, cy - 7, piso='conves'); reservado[cy - 7][x] = True
    for x in (28, 29): limpa(x, cy + 7); poe(x, cy + 7, piso='conves'); reservado[cy + 7][x] = True
    for yy in (cy - 1, cy, cy + 1): limpa(proa + 1, yy); poe(proa + 1, yy, piso='conves'); reservado[yy][proa + 1] = True
    porta(popa - 1, cy, 'porta', 'conves')
    # castelo da popa: a cabine do capitão (teto, janelas, mobília)
    moldura(popa + 1, cy - 5, popa + 10, cy + 5, 'navio-cabine')
    piso(popa + 2, cy - 4, popa + 9, cy + 4, 'taco', 'forro-madeira')
    porta(popa + 10, cy, 'porta-interna', 'taco', 'forro-madeira')
    porta(popa + 1, cy, 'porta-interna', 'taco', 'forro-madeira')
    for yy in range(cy - 4, cy + 5):
        if yy != cy: parede(popa + 5, yy, 'interna-bege')
    porta(popa + 5, cy - 2, 'porta-interna', 'taco', 'forro-madeira'); porta(popa + 5, cy + 2, 'porta-interna', 'taco', 'forro-madeira')
    for x, y in [(popa + 3, cy - 5), (popa + 7, cy - 5), (popa + 3, cy + 5), (popa + 7, cy + 5), (popa + 1, cy - 3), (popa + 1, cy + 3)]:
        janela(x, y)
    objs([(popa + 2, cy - 4), (popa + 2, cy - 3)], 'cama'); objs([(popa + 3, cy + 3), (popa + 2, cy + 3)], 'cama')
    obj(popa + 2, cy - 1, 'estante'); obj(popa + 4, cy + 4, 'escrivaninha'); obj(popa + 3, cy + 4, 'cadeira'); objs([(popa + 6, cy - 4), (popa + 7, cy - 4), (popa + 6, cy - 3)], 'caixa')
    objs([(popa + 8, cy + 4), (popa + 9, cy + 4)], 'prateleira'); obj(popa + 8, cy + 1, 'mesa'); objs([(popa + 7, cy + 1), (popa + 9, cy + 1)], 'cadeira'); obj(popa + 9, cy - 3, 'fogao')
    # convés: mastros, caixas e barris; a proa fica aberta
    obj(popa + 12, cy + 2, 'mastro'); obj(popa + 18, cy - 2, 'mastro')
    objs([(popa + 13, cy - 4), (popa + 15, cy - 4), (popa + 16, cy + 4), (popa + 19, cy + 3), (popa + 20, cy + 3)], 'caixa')
    objs([(popa + 12, cy - 2), (popa + 15, cy + 2), (popa + 21, cy + 1), (popa + 21, cy - 1), (popa + 17, cy - 3)], 'barril')
    objs([(popa + 24, cy - 2), (popa + 13, cy + 5)], 'bloco-de-gelo')
    # os blocos de gelo ao redor
    objs([(8, 90), (14, 91), (32, 90), (38, 92), (32, 109), (40, 106), (9, 96)], 'bloco-de-gelo')
    novo_lugar('Icebound Ship', 25, cy, 19)


# ------------------------------------------------------------------------------------------------ rotas
CIRCUITO = [
    (28, 29), (36, 22), (46, 18), (57, 17), (60, 22), (66, 24), (72, 22), (75, 17), (85, 19), (89, 26), (95, 26), (102, 26), (110, 26), (116, 26), (119, 32),
    (119, 56), (113, 72), (108, 82), (108, 88), (108, 94), (108, 104), (108, 107), (96, 110), (87, 112), (76, 112), (66, 112), (56, 112), (47, 112), (42, 106), (40, 100),
    (26, 100), (26, 93), (28, 84), (40, 78), (52, 72), (64, 66), (56, 54), (46, 46), (36, 38),
]


def rotas():
    # a estrada principal: o circuito inteiro (o trecho do lago é só gelo aberto)
    pts = CIRCUITO + [CIRCUITO[0]]
    for a, b in zip(pts, pts[1:]):
        if forma_do_lago(*a) and forma_do_lago(*b):
            continue
        estrada([a, b], 3)
    # a segunda rota: do lago para cada lugar (gelo aberto e estradinhas) e a terceira: a trilha de fora, estreita, entre pinheiros
    for p in [[(64, 49), (64, 36), (66, 26)], [(88, 56), (98, 44), (102, 40)], [(89, 70), (98, 80), (100, 88)], [(64, 83), (64, 97)], [(40, 70), (34, 80), (30, 94)], [(42, 56), (34, 44), (30, 34)]]:
        estrada(p, 2)
    estrada([(8, 28), (16, 26)], 2); estrada([(26, 8), (26, 16)], 2)                      # as trilhas de fora do pico
    estrada([(8, 28), (10, 60), (10, 84), (9, 100), (12, 100)], 2)                         # a trilha do oeste, até a popa do navio
    estrada([(26, 8), (48, 8), (62, 8), (66, 11)], 2)                                      # a do norte, até o farol
    estrada([(66, 8), (88, 8), (122, 10), (124, 40), (124, 70), (118, 82)], 2)             # a do leste
    estrada([(118, 82), (124, 100), (122, 118), (100, 120)], 2)
    estrada([(116, 26), (122, 26)], 2)                                                    # a porta leste da estação dá na trilha
    estrada([(100, 120), (88, 118)], 2)


def garantir_circuito():
    """Limpa qualquer coisa que feche o caminho do circuito (as retas entre os pontos têm de ser livres)."""
    pts = CIRCUITO + [CIRCUITO[0]]
    for (ax, ay), (bx, by) in zip(pts, pts[1:]):
        n = int(max(abs(bx - ax), abs(by - ay))) * 4 + 1
        for i in range(n + 1):
            x, y = int(ax + 0.5 + (bx - ax) * i / n), int(ay + 0.5 + (by - ay) * i / n)
            cel = c(x, y)
            if protegido(x, y):
                if cel['parede'] is None and cel['objeto'] is not None:
                    print(f'aviso: o circuito tirou {cel["objeto"]} de ({x}, {y})', file=sys.stderr)
                    cel['objeto'] = None
                continue
            if cel['parede'] is not None or cel['objeto'] is not None:
                print(f'aviso: o circuito limpou {cel["parede"] or cel["objeto"]} em ({x}, {y})', file=sys.stderr)
                limpa(x, y)


# ------------------------------------------------------------------------------------------------ terreno solto
def terreno_solto():
    global solto
    solto = True
    # reserva uma folga em volta do que está feito, para o terreno não fechar estrada nem porta
    folga = [[False] * W for _ in range(H)]
    for y in range(H):
        for x in range(W):
            if reservado[y][x]:
                for dy in range(-2, 3):
                    for dx in range(-2, 3):
                        if dentro(x + dx, y + dy):
                            folga[y + dy][x + dx] = True
    livre = lambda x, y: dentro(x, y) and not folga[y][x] and c(x, y)['parede'] is None and c(x, y)['objeto'] is None and c(x, y)['piso'] == 'neve'
    # maciços de gelo
    macicos = [(50, 30, 9, 3, 30), (62, 38, 6, 3, -20), (78, 36, 10, 3, 15), (84, 48, 3, 8, 10), (100, 52, 4, 9, 20), (112, 62, 3, 7, -15), (12, 66, 4, 12, 5), (30, 56, 3, 7, -30),
               (24, 74, 5, 3, 40), (44, 90, 8, 3, -10), (56, 92, 4, 3, 20), (84, 96, 3, 8, 60), (96, 70, 5, 3, -40), (118, 100, 3, 8, 0), (100, 122, 10, 3, 0), (14, 118, 8, 3, 0),
               (36, 88, 3, 5, 20), (40, 48, 4, 4, 0), (74, 24, 3, 3, 0), (20, 44, 3, 6, 0), (46, 12, 6, 2, 0), (84, 12, 5, 2, 0), (90, 62, 3, 3, 0), (70, 100, 3, 2, 0)]
    for mx, my, rx, ry, ang in macicos:
        co, si = math.cos(math.radians(ang)), math.sin(math.radians(ang))
        for y in range(my - rx - 3, my + rx + 4):
            for x in range(mx - rx - 3, mx + rx + 4):
                a, b = x - mx, y - my
                u, v = (a * co + b * si) / rx, (-a * si + b * co) / ry
                if livre(x, y) and math.hypot(u, v) * (1 + 0.4 * (suave(x, y, 31, 4) - 0.5)) < 1:
                    parede(x, y, 'rocha-nevada' if ruido(mx, my, 77) < 0.5 else 'gelo-glacial', 1.5 if math.hypot(u, v) < 0.62 else 1.0)
    # bosques de pinheiros e neve funda (onde o Espreita some)
    for gx, gy, rx, ry, dens in [(42, 38, 9, 6, 0.55), (74, 32, 10, 6, 0.5), (112, 46, 5, 10, 0.5), (118, 110, 5, 8, 0.5), (20, 56, 5, 8, 0.5), (24, 84, 5, 4, 0.5), (46, 90, 6, 5, 0.5),
                                  (90, 98, 7, 6, 0.5), (86, 56, 5, 6, 0.55), (28, 49, 4, 5, 0.55), (44, 46, 4, 4, 0.55), (41, 58, 4, 4, 0.55), (47, 53, 3, 3, 0.5), (96, 45, 6, 3, 0.5), (112, 44, 5, 3, 0.5), (80, 42, 5, 4, 0.5), (36, 66, 4, 5, 0.5), (92, 84, 4, 4, 0.5), (50, 22, 8, 4, 0.5), (84, 12, 6, 3, 0.5), (14, 24, 4, 8, 0.5), (30, 108, 5, 5, 0.45)]:
        for y in range(gy - ry, gy + ry + 1):
            for x in range(gx - rx, gx + rx + 1):
                u, v = (x - gx) / rx, (y - gy) / ry
                if u * u + v * v < 1 and livre(x, y) and ruido(x, y, 40) < dens * 1.6 * (1.15 - math.hypot(u, v)) and not any(c(x + dx, y + dy)['objeto'] for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                    obj(x, y, 'pinheiro-neve' if ruido(x, y, 41) < 0.65 else 'pinheiro-jovem')
                    reservado[y][x] = False
    for dx0, dy0, r in [(40, 44, 3.5), (33, 55, 2.5), (45, 50, 2.5), (58, 30, 3), (70, 36, 3.5), (92, 52, 3), (108, 56, 3), (112, 70, 3), (26, 62, 3), (34, 76, 3), (46, 84, 3.5), (70, 92, 3), (92, 90, 3), (100, 66, 3),
                        (14, 46, 3), (20, 92, 3), (84, 28, 3), (50, 14, 3), (80, 20, 3), (16, 30, 3), (78, 104, 3), (112, 114, 3.5)]:
        disco(dx0, dy0, r, lambda x, y: livre(x, y) and ruido(x, y, 50) < 0.85 and poe(x, y, piso='neve-funda', flags=frozenset(['esconde'])))
    # placas de gelo na terra: o chão escorrega em manchas (mais uma rota rápida e arriscada)
    for px, py, r in [(48, 48, 3), (84, 62, 3), (30, 72, 2.5), (100, 30, 0), (72, 98, 3), (116, 66, 2.5), (60, 40, 3), (88, 84, 2.5), (46, 74, 2), (96, 108, 2.5), (20, 112, 3), (74, 20, 0)]:
        disco(px, py, r, lambda x, y: livre(x, y) and poe(x, y, piso='gelo-branco', flags=frozenset(['escorrega'])))
    # blocos de gelo soltos, cristais e barris pelo mapa (cobertura e loot), longe das estradas
    for _ in range(260):
        x, y = sorteio.randrange(6, W - 6), sorteio.randrange(6, H - 6)
        if livre(x, y) and ruido(x, y, 60) < 0.7:
            obj(x, y, sorteio.choice(['bloco-de-gelo'] * 5 + ['cristal-ciano', 'cristal-violeta', 'barril', 'caixa']))
    # a lagoa: blocos e cristais, longe da rota do circuito
    for _ in range(60):
        x, y = sorteio.randrange(40, 90), sorteio.randrange(50, 84)
        perto = any(math.hypot(x - px, y - py) < 2.2 for (ax, ay), (bx, by) in zip(CIRCUITO, CIRCUITO[1:]) if (ax, ay) in ((40, 76), (54, 70), (66, 68), (56, 54), (42, 44), (28, 82), (22, 93))
                    for px, py in [(ax + (bx - ax) * t / 20, ay + (by - ay) * t / 20) for t in range(21)])
        if not perto and forma_do_lago(x, y, -0.05) and c(x, y)['objeto'] is None and c(x, y)['parede'] is None:
            if ruido(x, y, 61) < 0.18:
                for k in range(3 + int(ruido(x, y, 62) * 3)):
                    ax, ay = (x + k, y) if ruido(x, y, 63) < 0.5 else (x, y + k)
                    if forma_do_lago(ax, ay, -0.05) and c(ax, ay)['objeto'] is None:
                        poe(ax, ay, parede='gelo-glacial', altura=1.0, flags=frozenset())
            else:
                obj(x, y, sorteio.choice(['bloco-de-gelo'] * 4 + ['cristal-ciano']))


# ------------------------------------------------------------------------------------------------ alcance
def limpar_inalcancavel(nascer):
    """Tira objeto (e deixa só parede) onde ninguém chega; devolve o campo de alcance."""
    barra = {'pinheiro-neve', 'pinheiro-jovem', 'bloco-de-gelo', 'iglu-pequeno', 'iglu-cupula', 'cristal-ciano', 'cristal-violeta', 'estalagmite', 'caixa', 'barril', 'pico-de-gelo', 'farol-gelo', 'mastro', 'antena',
             'maquina-lab', 'fogueira-gelo', 'treno', 'cama', 'mesa', 'balcao-cozinha', 'balcao-caixa', 'prateleira', 'estante', 'geladeira', 'fogao', 'sofa', 'escrivaninha', 'poste'}

    def andavel(x, y):
        cel = c(x, y)
        return dentro(x, y) and (cel['parede'] is None or 'porta' in cel['flags']) and cel['objeto'] not in barra

    visto = {nascer}
    fila = [nascer]
    while fila:
        x, y = fila.pop()
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            if (x + dx, y + dy) not in visto and andavel(x + dx, y + dy):
                visto.add((x + dx, y + dy)); fila.append((x + dx, y + dy))
    return visto


def monta():
    limite()
    ilhas = lago()
    pico(); farol(); estacao(); vila(); caverna(); navio()
    rotas()
    novo_lugar('Mirror Lake', 64, 66, 17)
    for ix, iy, r in ilhas:
        obj(ix, iy, 'pinheiro-neve')
    terreno_solto()
    garantir_circuito()
    # o acampamento do nascer, no portão sudeste do pico, de frente para ele
    for ox, oy, o in [(37, 38, 'fogueira-gelo'), (38, 36, 'caixa'), (33, 39, 'barril'), (32, 42, 'treno')]:
        limpa(ox, oy); obj(ox, oy, o)
    for mx, my, rx, ry in [(39, 40, 2, 1.3), (32, 37, 1.4, 1.2), (36, 41, 2.2, 1.1), (41, 36, 1.6, 2)]:
        monte(mx, my, rx, ry, na_reserva=False)
    return (35, 37)


def main(destino):
    nascer = monta()
    campo = limpar_inalcancavel(nascer)
    # tira o que ficou preso atrás de parede
    for y in range(H):
        for x in range(W):
            cel = c(x, y)
            if cel['objeto'] and not any((x + dx, y + dy) in campo for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))) and cel['objeto'] not in ('altar-extra', 'farol-gelo', 'pico-de-gelo', 'iglu-cupula'):
                cel['objeto'] = None
    faltam = [p for p in CIRCUITO if p not in campo]
    assert not faltam, f'o circuito passa por lugar fechado: {faltam}'
    for x, y, r, nome in lugares:
        assert (x, y) in campo or any((x + dx, y + dy) in campo for dx in range(-3, 4) for dy in range(-3, 4)), nome

    def chave(cel):
        return (cel['piso'], cel['parede'], cel['altura'] if cel['parede'] else None, cel['flags'], cel['objeto'], cel['teto'], cel['telhado'])
    pool = list("abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789!@$%&*+~<>?/;,-_^|(){}[]\"'") + [chr(i) for i in range(0xC0, 0x250) if chr(i).isalpha()] + [chr(i) for i in range(0x391, 0x3CA) if chr(i).isalpha()]
    fixos = {chave(novo()): '.', chave(dict(novo(), parede='gelo-glacial')): '#'}
    leg, usados = {}, {}

    def letra(k):
        if k not in usados:
            usados[k] = fixos.get(k) or pool.pop(0)
            leg[usados[k]] = k
        return usados[k]
    linhas = [''.join(letra(chave(cel)) for cel in row) for row in g]

    def attrs(k):
        p, par, alt, flags, o, teto, telhado = k
        a = [f'piso={p}']
        if par:
            a += [f'parede={par}', f'altura={alt:g}']
        a += sorted(flags)
        if o: a.append(f'objeto={o}')
        if teto: a.append(f'teto={teto}')
        if telhado: a.append(f'telhado={telhado}')
        return ' '.join(a)
    cab = ['id: geleira', 'nome: Glacier', 'tema: geleira', f'nascer: {nascer[0]} {nascer[1]}', f'olhar: {math.degrees(math.atan2(20.5 - nascer[1] - 0.5, 21.5 - nascer[0] - 0.5)):.1f}', 'marco: 31 30',
           'circuito: ' + ' '.join(f'{x},{y}' for x, y in CIRCUITO)]
    cab += [f'lugar: {x} {y} {r} {nome}' for x, y, r, nome in lugares]
    cab += ['legenda:']
    ordem = sorted(leg.items(), key=lambda kv: (kv[0] not in '.#', list(usados.values()).index(kv[0])))
    sai = cab + [f'{ch}: {attrs(k)}' for ch, k in ordem] + ['grade:'] + linhas
    open(destino, 'w').write('\n'.join(sai) + '\n')
    print(len(leg), 'peças na legenda', file=sys.stderr)


if __name__ == '__main__':
    main(sys.argv[1])
