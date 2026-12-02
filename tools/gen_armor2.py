#!/usr/bin/env python3
"""Yeni 9 tema icin giyilen zirh dokulari: esya resimlerinden (yedilibox/assets/png) turetilir."""
from PIL import Image
import numpy as np, random, os
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PNG = os.path.join(ROOT, 'yedilibox/assets/png'); OUT = os.path.join(ROOT, 'yedilibox/assets/armor')
THEMES = ['amethyst', 'zombie', 'orumcek', 'enderman', 'cadi', 'warden', 'shulker', 'ejderha', 'creeper']
def icon(t, k):
    return Image.open(f'{PNG}/{t}_{k}.png').convert('RGBA')
def bbox_crop(im):
    b = im.getbbox(); return im.crop(b) if b else im
def base_color(t):
    a = np.array(icon(t, 'chestplate')).astype(float)
    m = (a[..., 3] > 0) & (a[..., :3].sum(-1) > 110)
    return a[m][:, :3].mean(0) if m.any() else np.array([90, 90, 90.])
def shade(c, f): return tuple(int(max(0, min(255, v * f))) for v in c) + (255,)
class Tex:
    def __init__(s, t, seed):
        s.t = t; s.im = Image.new('RGBA', (64, 32), (0, 0, 0, 0)); s.r = random.Random(seed)
        s.b = base_color(t)
    def fill(s, x, y, w, h, f=0.75, noise=0.12):
        p = s.im.load()
        for j in range(y, y + h):
            for i in range(x, x + w):
                p[i, j] = shade(s.b, f * (1 + s.r.uniform(-noise, noise)))
    def rect(s, x, y, w, h, f):
        p = s.im.load()
        for j in range(y, y + h):
            for i in range(x, x + w): p[i, j] = shade(s.b, f)
    def art(s, im, x, y, w, h, crop=None, flip=False):
        im = bbox_crop(im)
        if crop: im = im.crop(crop(im.size))
        im = im.resize((w, h), Image.BOX)
        if flip: im = im.transpose(Image.FLIP_LEFT_RIGHT)
        a = np.array(im); a[..., 3] = np.where(a[..., 3] >= 128, 255, 0)
        s.im.alpha_composite(Image.fromarray(a, 'RGBA'), (x, y))
def layer1(t):
    x = Tex(t, 1)
    x.fill(0, 0, 32, 16, .7)                                     # kafa
    x.rect(8, 0, 8, 8, .95); x.rect(16, 0, 8, 8, .45)            # ust / alt
    x.art(icon(t, 'helmet'), 8, 8, 8, 8)                         # on yuz = miğfer resmi
    x.fill(24, 8, 8, 8, .5)                                      # arka
    x.fill(16, 16, 24, 16, .7)                                   # govde
    x.art(icon(t, 'chestplate'), 20, 20, 8, 12)                  # on = gogusluk resmi
    x.fill(32, 20, 8, 12, .5)                                    # sirt
    x.fill(40, 16, 16, 16, .65)                                  # kollar
    x.rect(44, 20, 4, 2, .95); x.rect(40, 20, 4, 2, .95); x.rect(48, 20, 4, 2, .95); x.rect(52, 20, 4, 2, .95)  # omuz
    x.fill(0, 16, 16, 16, .6)                                    # bacaklar (bot)
    x.art(icon(t, 'boots'), 4, 26, 4, 6, crop=lambda s: (0, s[1] // 3, s[0] // 2, s[1]))
    x.rect(0, 31, 16, 1, .25); x.rect(0, 26, 16, 1, .95)
    return x.im
def layer2(t):
    x = Tex(t, 2)
    x.fill(16, 16, 24, 16, .6)
    x.rect(16, 20, 24, 2, .3); x.rect(22, 20, 4, 2, .95)         # kemer
    x.fill(0, 16, 16, 16, .6)
    x.art(icon(t, 'leggings'), 4, 20, 4, 12, crop=lambda s: (0, s[1] // 5, s[0] // 2, s[1]))
    x.rect(0, 20, 16, 2, .3)
    return x.im
def wings(t):
    x = Tex(t, 3)
    x.fill(0, 0, 64, 32, .6, .1)
    x.fill(22, 0, 24, 22, .6)
    e = icon(t, 'elytra')
    x.art(e, 24, 2, 10, 20, crop=lambda s: (0, 0, s[0] // 2, s[1]))
    x.art(e, 36, 2, 10, 20, crop=lambda s: (0, 0, s[0] // 2, s[1]), flip=True)
    return x.im
os.makedirs(OUT, exist_ok=True)
sheet = Image.new('RGBA', (3 * 200, len(THEMES) * 100), (60, 60, 66, 255))
for i, t in enumerate(THEMES):
    for j, (n, f) in enumerate((('1', layer1), ('2', layer2), ('wings', wings))):
        im = f(t); im.save(f'{OUT}/{t}_{n}.png'); sheet.alpha_composite(im.resize((192, 96), Image.NEAREST), (j * 200, i * 100))
sheet.save('/home/claude/armor2_preview.png'); print('ok')
