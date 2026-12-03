#!/usr/bin/env python3
"""Giyilen zirh dokulari (64x32): layer1 (miğfer/göğüslük/bot), layer2 (pantolon), wings (elytra)."""
from PIL import Image
import random, os
OUT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'yedilibox/assets/armor')
RAMP = {
 'venom': [(5,5,9),(16,16,24),(36,32,52),(64,54,94),(118,98,168),(205,175,255)],
 'buzul': [(22,64,132),(55,122,196),(105,186,232),(176,228,252),(238,252,255),(255,255,255)],
 'alev':  [(34,10,7),(104,22,9),(196,56,14),(248,126,28),(255,198,58),(255,244,168)]}
ACC = {'venom': (160,95,240), 'buzul': (150,236,255), 'alev': (255,205,64)}
def ramp(k, t):
    r = RAMP[k]; t = max(0, min(.999, t)) * (len(r)-1); i = int(t); f = t - i
    return tuple(int(r[i][j] + (r[i+1][j]-r[i][j])*f) for j in range(3)) + (255,)
class Tex:
    def __init__(s, k, seed):
        s.k = k; s.im = Image.new('RGBA', (64, 32), (0,0,0,0)); s.p = s.im.load(); s.r = random.Random(seed)
    def fill(s, x, y, w, h, t=0.45, noise=0.05):
        for j in range(y, y+h):
            for i in range(x, x+w):
                v = t + s.r.uniform(-noise, noise)
                if s.k == 'venom' and s.r.random() < 0.04: v = 0.95
                if s.k == 'buzul' and (i*2+j) % 7 == 0: v += 0.15
                if s.k == 'alev' and (i*3+j*5) % 13 == 0 and s.r.random() < .6: v = 0.97
                s.p[i, j] = ramp(s.k, v)
    def px(s, x, y, c):
        s.p[x, y] = c
    def rect(s, x, y, w, h, c):
        for j in range(y, y+h):
            for i in range(x, x+w): s.p[i, j] = c
    def edge(s, x, y, w, h):  # kenar vurgu/golge
        for i in range(x, x+w):
            s.p[i, y] = ramp(s.k, .68); s.p[i, y+h-1] = ramp(s.k, .18)
def layer1(k):
    t = Tex(k, 1); a = ACC[k]; dk = ramp(k, .12)
    t.fill(0, 0, 32, 16); t.edge(8, 0, 8, 8); t.edge(8, 8, 8, 8); t.edge(0, 8, 8, 8); t.edge(16, 8, 8, 8); t.edge(24, 8, 8, 8)
    t.rect(8, 11, 8, 3, dk); t.px(10, 12, a); t.px(13, 12, a); t.px(11, 12, a); t.px(12, 12, a)   # vizor + gozler
    t.rect(11, 0, 2, 8, a)                                                                      # tepe
    t.fill(16, 16, 24, 16); t.edge(20, 20, 8, 12); t.edge(32, 20, 8, 12)
    for d in range(-3, 4):                                                                      # gogus amblemi
        w = 4 - abs(d)
        t.rect(24 - w + 1 - 1, 25 + d, w*2 - 1 if w > 0 else 0, 1, a)
    t.rect(20, 29, 8, 2, dk); t.rect(35, 21, 2, 9, a)
    t.fill(40, 16, 16, 16); t.rect(40, 20, 16, 3, dk); t.rect(40, 29, 16, 3, dk)
    t.rect(40, 23, 16, 1, a)
    t.fill(0, 27, 16, 5); t.rect(0, 27, 16, 1, a); t.rect(0, 31, 16, 1, dk)                      # botlar
    return t.im
def layer2(k):
    t = Tex(k, 2); a = ACC[k]; dk = ramp(k, .12)
    t.fill(16, 16, 24, 7); t.rect(16, 20, 24, 1, dk); t.rect(22, 20, 4, 1, a)
    t.fill(0, 16, 16, 16); t.rect(0, 20, 16, 2, dk); t.rect(4, 25, 4, 3, a); t.rect(8, 25, 4, 3, dk)
    t.rect(0, 30, 16, 2, dk)
    return t.im
def wings(k):
    t = Tex(k, 3); a = ACC[k]; dk = ramp(k, .15)
    t.fill(0, 0, 64, 32, .42, .06)
    for x in range(0, 64, 4): t.rect(x, 0, 1, 32, dk)
    for y in range(0, 32, 6): t.rect(0, y, 64, 1, ramp(k, .3))
    t.rect(22, 0, 2, 32, a); t.rect(0, 0, 64, 1, a)
    return t.im
os.makedirs(OUT, exist_ok=True)
for k in RAMP:
    layer1(k).save(f'{OUT}/{k}_1.png'); layer2(k).save(f'{OUT}/{k}_2.png'); wings(k).save(f'{OUT}/{k}_wings.png')
sheet = Image.new('RGBA', (64*3*4, 32*3*3), (60,60,66,255))
for i, k in enumerate(RAMP):
    for j, n in enumerate(('1','2','wings')):
        sheet.alpha_composite(Image.open(f'{OUT}/{k}_{n}.png').resize((192,96), Image.NEAREST), (j*200, i*100))
sheet.save('/home/claude/armor_preview.png'); print('ok')
