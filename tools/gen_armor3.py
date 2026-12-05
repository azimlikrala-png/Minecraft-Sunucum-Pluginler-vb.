#!/usr/bin/env python3
"""16 yeni tema icin vanilla tarzi (64x32) giyilen zirh dokulari: ikondan renk paleti + kucuk amblem.
Fotograf yapistirma yok; kenar golgeleri, kemer, bot kaftisi gibi Minecraft zirh detaylari var."""
from PIL import Image
import colorsys, os, random
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ICON = f'{ROOT}/yedilibox/assets/png'; OUT = f'{ROOT}/yedilibox/assets/armor'
THEMES = ['amethyst','zombie','orumcek','enderman','cadi','warden','shulker','ejderha','creeper','devil','golem','ocean','wither','ghast','legendary','king','skeleton']

def opaque(t, k):
    p = f'{ICON}/{t}_{k}.png'
    if not os.path.exists(p): return None
    im = Image.open(p).convert('RGBA'); return im

def palette(t):
    px = []
    for k in ('chestplate', 'helmet', 'leggings', 'boots'):
        im = opaque(t, k)
        if im is None: continue
        for r, g, b, a in im.get_flattened_data() if hasattr(im,'get_flattened_data') else im.getdata():
            if a > 200 and .3*r + .59*g + .11*b > 28: px.append((r, g, b))
    lum = sorted(px, key=lambda c: .3*c[0] + .59*c[1] + .11*c[2])
    q = lambda f: lum[min(len(lum)-1, int(f*len(lum)))]
    ramp = [q(.02), q(.22), q(.45), q(.68), q(.88), q(.99)]
    best = max(px, key=lambda c: colorsys.rgb_to_hsv(*[v/255 for v in c])[1] * colorsys.rgb_to_hsv(*[v/255 for v in c])[2] * (.3*c[0]+.59*c[1]+.11*c[2] > 60))
    return ramp, best

def emblem(t, k, w, h):
    im = opaque(t, k)
    if im is None: return None
    bb = im.getbbox(); im = im.crop(bb)
    return im.resize((w, h), Image.BOX)

class Tex:
    def __init__(s, t, seed):
        s.ramp, s.acc = palette(t); s.t = t
        s.im = Image.new('RGBA', (64, 32), (0, 0, 0, 0)); s.p = s.im.load(); s.r = random.Random(seed)
    def c(s, v):
        v = max(0, min(.999, v)) * (len(s.ramp) - 1); i = int(v); f = v - i
        return tuple(int(s.ramp[i][j] + (s.ramp[i+1][j] - s.ramp[i][j]) * f) for j in range(3)) + (255,)
    def fill(s, x, y, w, h, v=.55, n=.07):
        for j in range(y, y + h):
            for i in range(x, x + w):
                s.p[i, j] = s.c(v + s.r.uniform(-n, n))
    def rect(s, x, y, w, h, c):
        for j in range(y, y + h):
            for i in range(x, x + w): s.p[i, j] = c
    def edge(s, x, y, w, h):
        for i in range(x, x + w): s.p[i, y] = s.c(.8); s.p[i, y + h - 1] = s.c(.12)
        for j in range(y, y + h): s.p[x, j] = s.c(.7); s.p[x + w - 1, j] = s.c(.2)
    def stamp(s, em, x, y):
        if em is None: return
        for j in range(em.height):
            for i in range(em.width):
                r, g, b, a = em.getpixel((i, j))
                if a > 120: s.p[x + i, y + j] = (r, g, b, 255)

def layer1(t):
    x = Tex(t, 1); a = x.acc + (255,); dk = x.c(.12)
    x.fill(0, 0, 32, 16)
    for (px, py) in ((8, 0), (8, 8), (0, 8), (16, 8), (24, 8)): x.edge(px, py, 8, 8)
    x.rect(8, 11, 8, 1, dk)                       # kask alin cizgisi
    x.stamp(emblem(t, 'helmet', 6, 6), 9, 9)      # yuz amblemi
    x.rect(11, 0, 2, 8, a)                        # tepe suru
    x.fill(16, 16, 24, 16); x.edge(20, 20, 8, 12); x.edge(32, 20, 8, 12)
    x.stamp(emblem(t, 'chestplate', 6, 6), 21, 21)  # gogus amblemi
    x.rect(20, 29, 8, 2, dk); x.rect(20, 28, 8, 1, a)  # kemer
    x.fill(40, 16, 16, 16); x.rect(40, 20, 16, 3, dk); x.rect(40, 23, 16, 1, a); x.rect(40, 29, 16, 3, dk)  # kollar: omuz kaftisi
    x.fill(16, 20, 4, 12, .4); x.fill(28, 20, 4, 12, .4)
    x.fill(0, 27, 16, 5); x.rect(0, 27, 16, 1, a); x.rect(0, 31, 16, 1, dk)    # botlar
    return x.im

def layer2(t):
    x = Tex(t, 2); a = x.acc + (255,); dk = x.c(.12)
    x.fill(16, 16, 24, 7); x.rect(16, 20, 24, 1, dk); x.rect(22, 20, 4, 1, a)   # kemer
    x.fill(0, 16, 16, 16); x.rect(0, 20, 16, 2, dk)
    x.stamp(emblem(t, 'leggings', 4, 4), 4, 24); x.stamp(emblem(t, 'leggings', 4, 4), 8, 24)
    x.rect(0, 30, 16, 2, dk)
    return x.im

if __name__ == '__main__':
    sheet = Image.new('RGBA', (8 * 68, 280), (60, 60, 66, 255))
    for i, t in enumerate(THEMES):
        a, b = layer1(t), layer2(t)
        a.save(f'{OUT}/{t}_1.png'); b.save(f'{OUT}/{t}_2.png')
        sheet.alpha_composite(a, ((i % 8) * 68, (i // 8) * 140)); sheet.alpha_composite(b, ((i % 8) * 68, (i // 8) * 140 + 34))
    sheet = sheet.resize((sheet.width * 3, sheet.height * 3), Image.NEAREST); sheet.save('/home/claude/armor3_preview.png'); print('ok')
