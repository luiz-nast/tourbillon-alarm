"""Gera mapas/vitrine.txt: retângulos de piso e parede e móveis viram a grade e a legenda (uma linha por tipo de célula).
Uso: python3 jogo/ferramentas/gera_vitrine.py jogo/src/test/resources/mapas/vitrine.txt
Para um mapa de prédios novo, copie e troque os retângulos e móveis."""
import sys
W, H = 48, 61
# célula: dict(piso, parede, altura, flags(set), objeto, teto)
def novo(piso='grama'): return dict(piso=piso, parede=None, altura=1.5, flags=frozenset(), objeto=None, teto=None)
g = [[novo() for _ in range(W)] for _ in range(H)]
def c(x, y): return g[y][x]
def piso(x0, y0, x1, y1, p, teto=None):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            g[y][x]['piso'] = p
            if teto: g[y][x]['teto'] = teto
def parede(x, y, tex, altura=1.5, flags=()):
    g[y][x].update(parede=tex, altura=altura, flags=frozenset(flags))
def moldura(x0, y0, x1, y1, tex, altura=1.5):
    for x in range(x0, x1 + 1): parede(x, y0, tex, altura); parede(x, y1, tex, altura)
    for y in range(y0, y1 + 1): parede(x0, y, tex, altura); parede(x1, y, tex, altura)
def porta(x, y, tex, p): g[y][x].update(parede=tex, altura=1.5, flags=frozenset(['porta']), piso=p)
def janela(x, y): g[y][x]['flags'] = frozenset(['janela'])
def obj(x, y, o): assert g[y][x]['parede'] is None and g[y][x]['objeto'] is None, (x, y, o); g[y][x]['objeto'] = o

# borda
moldura(0, 0, W - 1, H - 1, 'pedra')
# ruas e calçadas
piso(1, 18, 46, 19, 'passeio'); piso(1, 23, 46, 24, 'passeio')
piso(1, 20, 46, 20, 'rua'); piso(1, 21, 46, 21, 'rua-faixa-h'); piso(1, 22, 46, 22, 'rua')
piso(26, 20, 27, 22, 'faixa-pedestre')
for x in (7, 15, 23, 31, 39): obj(x, 18, 'poste')
for x in (11, 19, 35, 43): obj(x, 24, 'poste')
obj(25, 18, 'placa'); obj(28, 24, 'placa'); obj(13, 18, 'hidrante'); obj(41, 24, 'hidrante')
for x, y, o in [(10, 20, 'carro-parado'), (14, 22, 'carro-parado-azul'), (22, 20, 'carro-parado-amarelo'), (31, 22, 'carro-parado'), (38, 20, 'carro-parado-azul'), (42, 22, 'carro-parado-amarelo')]: obj(x, y, o)

# CASA (4 cômodos): x 2..19, y 3..16
moldura(2, 3, 19, 16, 'casa-tijolo')
piso(3, 4, 9, 8, 'carpete', 'forro-gesso'); piso(11, 4, 18, 8, 'taco', 'forro-madeira')
piso(3, 10, 9, 15, 'taco', 'forro-gesso'); piso(11, 10, 18, 15, 'ceramica', 'forro-gesso')
piso(3, 9, 18, 9, 'taco', 'forro-gesso'); piso(10, 4, 10, 15, 'taco', 'forro-gesso')
piso(4, 12, 8, 14, 'tapete', 'forro-gesso')
for y in range(4, 16): parede(10, y, 'interna-azulejo' if y >= 10 else 'interna-bege')
for x in range(3, 19): parede(x, 9, 'interna-azulejo' if x >= 11 else 'interna-bege')
parede(10, 9, 'interna-bege')
porta(10, 6, 'porta-interna', 'taco'); porta(6, 9, 'porta-interna', 'taco'); porta(17, 9, 'porta-interna', 'ceramica'); porta(10, 12, 'porta-interna', 'taco')
porta(6, 16, 'porta-casa', 'taco')
for x, y in [(4, 16), (8, 16), (13, 16), (16, 16), (19, 7), (19, 12), (5, 3), (8, 3), (14, 3), (16, 3), (2, 6), (2, 12)]: janela(x, y)
for x in list(range(2, 6)) + list(range(7, 20)):
    g[17][x]['parede'] = 'sebe'; g[17][x]['altura'] = 0.5
piso(6, 17, 6, 17, 'caminho'); g[17][6]['parede'] = None
# quarto
piso(4, 7, 7, 8, 'tapete', 'forro-gesso')
for x, y, o in [(4, 5, 'cama'), (5, 5, 'cama'), (3, 5, 'criado-mudo'), (6, 5, 'criado-mudo'), (7, 4, 'estante'), (8, 4, 'estante'), (9, 4, 'estante'), (9, 5, 'estante'),
                (9, 7, 'escrivaninha'), (8, 7, 'cadeira'), (3, 8, 'planta'), (3, 4, 'planta')]: obj(x, y, o)
# estudo
piso(15, 5, 17, 7, 'tapete', 'forro-madeira')
for x, y, o in [(11, 4, 'estante'), (12, 4, 'estante'), (13, 4, 'estante'), (15, 4, 'estante'), (16, 4, 'estante'), (17, 4, 'estante'),
                (16, 6, 'escrivaninha'), (16, 7, 'cadeira'), (12, 8, 'sofa'), (13, 8, 'sofa'), (11, 8, 'planta'), (18, 4, 'planta'), (18, 8, 'lixeira')]: obj(x, y, o)
# sala
for x, y, o in [(4, 10, 'sofa'), (5, 10, 'sofa'), (6, 13, 'criado-mudo'), (9, 10, 'estante'), (9, 11, 'estante'), (3, 10, 'planta'), (3, 15, 'lixeira'), (8, 14, 'cadeira')]: obj(x, y, o)
# cozinha
for x, y, o in [(11, 10, 'fogao'), (12, 10, 'balcao-cozinha'), (13, 10, 'balcao-cozinha'), (14, 10, 'balcao-cozinha'), (15, 10, 'balcao-cozinha'), (16, 10, 'geladeira'), (18, 10, 'lixeira'),
                (16, 13, 'mesa'), (15, 13, 'cadeira'), (17, 13, 'cadeira'), (16, 14, 'cadeira'), (18, 15, 'caixa')]: obj(x, y, o)

# MERCADO: x 21..32, y 3..16
moldura(21, 3, 32, 16, 'mercado')
piso(22, 4, 31, 15, 'mercado-piso', 'forro-luz'); piso(21, 17, 32, 17, 'passeio')
porta(26, 16, 'porta-vidro', 'mercado-piso'); porta(27, 16, 'porta-vidro', 'mercado-piso')
for x in (23, 24, 29, 30): janela(x, 16)
# depósito
piso(29, 4, 31, 6, 'laje-posto', 'forro-gesso')
for y in range(4, 8): parede(28, y, 'interna-bege')
for x in range(29, 32): parede(x, 7, 'interna-bege')
porta(29, 7, 'porta-interna', 'laje-posto')
for x, y in [(30, 4), (31, 4), (31, 5), (30, 5)]: obj(x, y, 'caixa')
obj(31, 6, 'barril')
for y in (9, 11, 13):
    for x in (23, 24, 25, 28, 29, 30): obj(x, y, 'prateleira')
for x in range(22, 28): obj(x, 4, 'geladeira')
for x in (28, 29, 30): obj(x, 15, 'balcao-caixa')
obj(22, 14, 'caixa'); obj(22, 15, 'caixa'); obj(31, 8, 'lixeira'); obj(22, 8, 'planta')

# ESCOLA: x 34..45, y 3..16
moldura(34, 3, 45, 16, 'escola')
piso(35, 4, 44, 15, 'escola-piso', 'forro-gesso'); piso(35, 11, 44, 15, 'escola-piso', 'forro-luz'); piso(34, 17, 45, 17, 'passeio')
for y in range(4, 11): parede(40, y, 'interna-verde')
for x in range(35, 45): parede(x, 10, 'interna-verde')
parede(40, 10, 'interna-verde')
porta(37, 10, 'porta-interna', 'escola-piso'); porta(42, 10, 'porta-interna', 'escola-piso')
porta(39, 16, 'porta-vidro', 'escola-piso'); porta(40, 16, 'porta-vidro', 'escola-piso')
for x, y in [(35, 3), (36, 3), (41, 3), (44, 3), (36, 16), (37, 16), (42, 16), (43, 16), (45, 7), (45, 13)]: janela(x, y)
for x, o in [(37, 'lousa-esq'), (38, 'lousa-meio'), (39, 'lousa-dir'), (42, 'lousa-esq'), (43, 'lousa-dir')]: obj(x, 4, o)
obj(38, 6, 'mesa-professora'); obj(38, 5, 'cadeira'); obj(43, 6, 'mesa-professora'); obj(43, 5, 'cadeira')
for y in (7, 8):
    for x in (35, 36, 38, 39, 41, 43, 44): obj(x, y, 'carteira')
for x, y, o in [(44, 11, 'lixeira'), (35, 11, 'planta'), (44, 15, 'hidrante'), (35, 15, 'banco'), (36, 15, 'banco'),
                 (38, 11, 'estante'), (39, 11, 'estante'), (40, 11, 'estante'), (41, 11, 'estante'), (42, 15, 'estante'), (43, 15, 'estante')]: obj(x, y, o)

# POSTO: forecourt x 2..20, y 25..38
piso(2, 25, 20, 38, 'laje-posto')
moldura(3, 26, 10, 31, 'posto')
piso(4, 27, 9, 30, 'mercado-piso', 'forro-luz')
porta(6, 31, 'porta-vidro', 'mercado-piso'); porta(7, 31, 'porta-vidro', 'mercado-piso'); janela(4, 31); janela(9, 31); janela(10, 28)
for x, y, o in [(5, 28, 'balcao-caixa'), (6, 28, 'balcao-caixa'), (7, 28, 'balcao-caixa'), (4, 27, 'geladeira'), (9, 29, 'prateleira'), (9, 30, 'prateleira'), (4, 30, 'caixa')]: obj(x, y, o)
for x, y in [(13, 30), (13, 33), (17, 30), (17, 33)]: obj(x, y, 'bomba')
obj(9, 35, 'carro-parado'); obj(5, 33, 'carro-parado-azul'); obj(18, 28, 'carro-parado-amarelo')
for x, y in [(4, 36), (5, 36), (4, 37)] + [(x, 38) for x in range(14, 20)]: obj(x, y, 'barril')
for x, y in [(11, 26), (20, 26), (11, 37)]: obj(x, y, 'poste')
obj(20, 33, 'placa'); obj(12, 37, 'lixeira'); obj(2, 26, 'hidrante')
for y in range(26, 39): g[y][1]['parede'] = 'cerca'; g[y][1]['altura'] = 0.5
for x in range(1, 22): g[39][x]['parede'] = 'cerca'; g[39][x]['altura'] = 0.5
g[39][12]['parede'] = None; g[39][11]['parede'] = None

# AMOSTRAS de fachada: duas fileiras de prédios pequenos, uma de costas para a outra, com um pátio de 7 linhas no meio para ver as fachadas
def mini(x0, y0, tex, p, teto, o_list, pt='porta-interna', sul=False, rachada=None):  # pt=None: abertura sem porta; rachada: parede quebrável do lado leste
    moldura(x0, y0, x0 + 4, y0 + 4, tex)
    piso(x0 + 1, y0 + 1, x0 + 3, y0 + 3, p, teto)
    yp = y0 + 4 if sul else y0
    if pt: porta(x0 + 2, yp, pt, p)
    else: g[yp][x0 + 2].update(parede=None, piso=p)
    if rachada: parede(x0 + 4, y0 + 2, rachada, flags=['quebravel'])
    for x, y, o in o_list: obj(x0 + x, y0 + y, o)
piso(1, 40, 25, 41, 'caminho'); piso(1, 47, 46, 53, 'caminho')
# fileira do norte (portas para o sul): y 42..46
mini(2, 42, 'escritorio', 'escritorio-piso', 'forro-luz', [(1, 2, 'escrivaninha'), (2, 3, 'cadeira'), (3, 1, 'planta'), (1, 1, 'lousa')], 'porta-vidro', sul=True)
mini(8, 42, 'cabana', 'tabua', 'forro-madeira', [(1, 2, 'cama'), (3, 2, 'caixa'), (3, 1, 'lixeira')], sul=True)
mini(14, 42, 'iglu', 'neve-batida', 'forro-gesso', [(1, 2, 'caixa'), (3, 2, 'barril')], None, sul=True)
mini(20, 42, 'templo', 'laje-templo', 'forro-gesso', [(1, 2, 'bloco'), (3, 2, 'bloco')], sul=True)
# fileira do sul (portas para o norte): y 54..58; a casa de madeira e os segredos (parede rachada na lateral, com o altar extra de um deles)
mini(2, 54, 'casa-madeira', 'tabua', 'forro-madeira', [(1, 2, 'sofa'), (3, 2, 'planta'), (3, 1, 'cadeira')])
mini(8, 54, 'casa-tijolo', 'taco', 'forro-gesso', [(1, 2, 'caixa'), (3, 2, 'caixa')], rachada='rachada-tijolo')
mini(14, 54, 'templo', 'laje-templo', 'forro-gesso', [(1, 2, 'bloco'), (3, 2, 'altar-extra')], rachada='rachada-templo')
mini(20, 54, 'iglu', 'neve-batida', 'forro-gesso', [(1, 2, 'caixa'), (3, 2, 'barril')], None, rachada='rachada-gelo')

# PARQUE: x 26..45, y 25..45
for x in range(26, 46): g[25][x]['parede'] = 'sebe'; g[25][x]['altura'] = 0.5; g[45][x]['parede'] = 'sebe'; g[45][x]['altura'] = 0.5
for y in range(25, 46): g[y][26]['parede'] = 'sebe'; g[y][26]['altura'] = 0.5; g[y][45]['parede'] = 'sebe'; g[y][45]['altura'] = 0.5
piso(34, 25, 35, 44, 'caminho'); piso(26, 33, 44, 34, 'caminho')
for x, y in [(34, 25), (35, 25), (26, 33), (26, 34)]: g[y][x]['parede'] = None
obj(34, 33, 'fonte')
for x, y in [(32, 32), (37, 32), (32, 35), (37, 35), (33, 28), (36, 28), (33, 40), (36, 40)]: obj(x, y, 'banco')
for x, y in [(33, 31), (36, 31), (33, 36), (36, 36), (30, 26), (40, 26)]: obj(x, y, 'poste')
for x, y in [(30, 32), (39, 35), (31, 28)]: obj(x, y, 'lixeira')
obj(28, 26, 'hidrante'); obj(44, 26, 'placa')
for x, y in [(28, 28), (29, 30), (28, 36), (31, 38), (29, 42), (32, 43), (38, 28), (41, 29), (43, 31), (38, 38), (36, 43), (43, 38), (41, 33)]: obj(x, y, 'arvore-praca')
# galpão com o segredo
moldura(40, 40, 44, 44, 'pedra')
piso(41, 41, 43, 43, 'laje-posto', 'forro-gesso')
parede(40, 42, 'rachada-pedra', flags=['quebravel'])
obj(41, 42, 'altar-extra'); obj(43, 41, 'caixa'); obj(43, 43, 'bloco')

# ---- legenda
def chave(cel):
    return (cel['piso'], cel['parede'], cel['altura'] if cel['parede'] else None, cel['flags'], cel['objeto'], cel['teto'])
pool = list("abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789!@$%&*+~<>?/;,-_^|(){}[]\"'") + list("ÀÁÂÃÄÅÆÇÈÉÊËÌÍÎÏÐÑÒÓÔÕÖØÙÚÛÜÝÞßàáâãäåæçèéêëìíîïðñòóôõöøùúûüýþÿ")
fixos = {chave(novo()): '.', chave(dict(novo(), parede='pedra')): '#'}
leg = {}
usados = {}
def letra(k):
    if k not in usados:
        usados[k] = fixos.get(k) or pool.pop(0)
        leg[usados[k]] = k
    return usados[k]
linhas = [''.join(letra(chave(c)) for c in row) for row in g]
def attrs(k):
    piso, par, alt, flags, o, teto = k
    a = [f'piso={piso}']
    if par:
        a.append(f'parede={par}'); a.append(f'altura={alt:g}')
    a += sorted(flags)
    if o: a.append(f'objeto={o}')
    if teto: a.append(f'teto={teto}')
    return ' '.join(a)
sai = ['id: vitrine', 'nome: Vitrine', 'tema: fornalha', 'nascer: 24 19', 'marco: 36 34',
       'circuito: 3,19 45,19 45,23 3,23', 'legenda:']
sai += [f'{ch}: {attrs(k)}' for ch, k in sorted(leg.items(), key=lambda kv: (kv[0] not in '.#', list(usados.values()).index(kv[0])))]
sai += ['grade:'] + linhas
open(sys.argv[1], 'w').write('\n'.join(sai) + '\n')
print(len(leg), 'peças na legenda', file=sys.stderr)
