"""Gera o mapa de teste do equilíbrio (jogo/src/test/resources/mapas/grande.txt, fora do índice): 128 x 128, anel de ruas, rio de lava com ponte,
lago de lava, casa, mercado atravessável, escola, posto, parque, vila de prédios pequenos, estacionamento com carros e seis lugares com nome.
As peças dos prédios vêm da vitrine (o mapa de catálogo): o script lê a vitrine e copia retângulos dela.
Uso: python3 jogo/ferramentas/gera_grande.py jogo/src/test/resources/mapas/vitrine.txt jogo/src/test/resources/mapas/grande.txt"""
import sys

W = H = 128
def nova(piso='grama', **kv):
    return dict(piso=piso, **kv)

# ---- a vitrine: legenda -> célula
vit = open(sys.argv[1]).read().split('\n')
iL, iG = vit.index('legenda:'), vit.index('grade:')
legenda = {}
for linha in vit[iL + 1:iG]:
    if not linha.strip(): continue
    ch, resto = linha[0], linha[3:]
    kv = {}
    for t in resto.split():
        k, _, v = t.partition('=')
        kv[k] = v if _ else True
    legenda[ch] = kv
vgrade = [l for l in vit[iG + 1:] if l]
def vcel(x, y): return dict(legenda[vgrade[y][x]])

g = [[nova() for _ in range(W)] for _ in range(H)]
def retangulo(x0, y0, x1, y1, **kv):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            c = nova(**kv); g[y][x] = c
def piso(x0, y0, x1, y1, p):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1): g[y][x] = nova(p)
def blit(vx0, vy0, vx1, vy1, bx, by):
    for y in range(vy0, vy1 + 1):
        for x in range(vx0, vx1 + 1): g[by + y - vy0][bx + x - vx0] = vcel(x, y)
def cerca(x0, y0, x1, y1):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1): g[y][x] = nova(g[y][x]['piso'], parede='cerca', altura='0.5')
def obj(x, y, o):
    assert 'parede' not in g[y][x] and 'objeto' not in g[y][x], (x, y, o, g[y][x])
    g[y][x]['objeto'] = o

# ---- ruas: o anel (x e y de 10 a 13 e de 114 a 117) com calçada, e a avenida y 37..40
piso(8, 8, 119, 119, 'passeio')
piso(10, 10, 117, 117, 'rua')
piso(14, 14, 113, 113, 'grama')
for x in range(10, 118): g[12][x] = nova('rua-faixa-h'); g[115][x] = nova('rua-faixa-h')
piso(14, 37, 113, 40, 'rua')
for x in range(14, 114): g[38][x] = nova('rua-faixa-h')
piso(14, 36, 113, 36, 'passeio'); piso(14, 41, 113, 41, 'passeio')
# ---- rio de lava (x 88..95) do norte até o lago, com a ponte do anel e a da avenida
def lava(x0, y0, x1, y1): retangulo(x0, y0, x1, y1, piso='lava', dano='12')
lava(88, 2, 95, 9); lava(88, 14, 95, 36); lava(88, 41, 95, 46)
piso(88, 10, 95, 13, 'caminho'); piso(88, 37, 95, 40, 'caminho')
# trilho só no lado sul da ponte do norte: o lado norte fica aberto, para testar o perigo
for x in range(88, 96): g[14][x] = nova('caminho', parede='cerca', altura='0.5')
# lago de lava com uma ilha
lava(88, 44, 112, 64)
piso(97, 52, 103, 57, 'terra')
obj(100, 54, 'barril'); obj(99, 55, 'barril')
piso(96, 54, 97, 55, 'caminho')  # ponte curta até a ilha
# ---- prédios (retângulos da vitrine)
blit(2, 3, 19, 17, 18, 20)        # casa de 4 cômodos
blit(21, 3, 32, 17, 42, 20)       # mercado
blit(34, 3, 45, 17, 60, 20)       # escola
blit(2, 25, 20, 38, 18, 46)       # posto
blit(26, 25, 45, 45, 44, 44)      # parque com galpão
blit(1, 40, 25, 59, 18, 70)       # vila de prédios pequenos (uma fileira de cada lado de um pátio)
# o mercado vira passagem: abrimos a parede do norte e o corredor das geladeiras
for dx in (47, 48):
    g[20][dx] = nova('mercado-piso', parede='porta-vidro', altura='1.5', porta=True, teto='forro-luz')
    g[21][dx] = dict(vcel(26 + dx - 47, 5)); g[21][dx].pop('objeto', None)
for dx in (47, 48): g[21][dx].setdefault('teto', 'forro-luz')
# caminhos de terra dos prédios até a avenida e o anel
for x0, x1 in [(22, 23), (47, 48), (65, 66)]: piso(x0, 35, x1, 36, 'caminho')
piso(18, 60, 19, 62, 'caminho')
# ---- estacionamento com quatro carros e postes, e um galpão de barris
piso(50, 70, 84, 92, 'asfalto')
for x in range(50, 85, 6): g[81][x] = nova('faixa')
for x, y in [(56, 76), (66, 76), (76, 86), (60, 86)]: obj(x, y, 'carro')
for x, y in [(52, 72), (82, 72), (52, 90), (82, 90)]: obj(x, y, 'poste')
for y in range(70, 93):
    g[y][49] = nova('grama', parede='cerca', altura='0.5'); g[y][85] = nova('grama', parede='cerca', altura='0.5')
for y in (70, 92):
    for x in range(49, 86): g[y][x] = nova('grama', parede='cerca', altura='0.5')
for y in (70, 92): g[y][49] = nova('asfalto'); g[y][50] = nova('asfalto')
g[81][49] = nova('asfalto'); g[81][85] = nova('asfalto'); g[92][70] = nova('asfalto')
for x, y in [(100, 90), (101, 90), (102, 91), (103, 92), (101, 93), (100, 94), (104, 94)]: obj(x, y, 'barril')
for x, y in [(96, 98), (97, 98), (98, 98)]: obj(x, y, 'caixa')
# árvores ao longo do anel
for x in range(20, 86, 8):
    for y in (15, 112): obj(x, y, 'arvore-praca')
for y in range(22, 110, 12): obj(15, y, 'arvore-praca')
# areia que prende (para o piloto desviar)
for y in range(96, 108):
    for x in range(30, 44): g[y][x] = nova('terra', prende=True)
# borda
for i in range(W):
    g[0][i] = g[H - 1][i] = g[i][0] = g[i][W - 1] = nova('grama', parede='pedra', altura='1.5')
# ---- escrita
def chave(c): return tuple(sorted((k, str(v)) for k, v in c.items()))
pool = list("abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789!@$%&*+~<>?/;,-_^|(){}[]\"'") + list("ÀÁÂÃÄÅÆÇÈÉÊËÌÍÎÏÐÑÒÓÔÕÖØÙÚÛÜÝÞßàáâãäåæçèéêëìíîïðñòóôõöøùúûüýþÿ")
fixos = {chave(nova()): '.', chave(nova(parede='pedra', altura='1.5')): '#'}
usados = {}
def letra(k):
    if k not in usados: usados[k] = fixos.get(k) or pool.pop(0)
    return usados[k]
linhas = [''.join(letra(chave(c)) for c in row) for row in g]
def attrs(k):
    d = dict(k)
    ordem = ['piso', 'parede', 'altura']
    a = [f'{o}={d.pop(o)}' for o in ordem if o in d]
    a += [f'{x}={y}' if y != 'True' else x for x, y in sorted(d.items())]
    return ' '.join(a)
sai = ['id: grande', 'nome: Bairro de teste', 'tema: fornalha', 'nascer: 12 12', 'marco: 70 38',
       'circuito: 12,12 47,12 47,38 115,38 115,115 12,115',
       'lugar: 30 12 6 Tree Row', 'lugar: 47 27 7 Corner Market', 'lugar: 91 12 7 Lava Bridge', 'lugar: 115 76 7 East Yard', 'lugar: 70 115 8 Parking Lot', 'lugar: 12 70 7 West Gate',
       'legenda:']
sai += [f'{ch}: {attrs(k)}' for k, ch in sorted(usados.items(), key=lambda kv: (kv[1] not in '.#', list(usados.values()).index(kv[1])))]
sai += ['grade:'] + linhas
open(sys.argv[2], 'w').write('\n'.join(sai) + '\n')
print(len(usados), 'peças na legenda', file=sys.stderr)
