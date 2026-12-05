#!/usr/bin/env python3
"""Yeni temalar icin giyilen zirh/elytra dokulari (4x cozunurluk, 256x128).
Orijinal yuksek cozunurluklu resimlerden (yedilibox/assets/hires) turetilir."""
from PIL import Image
import numpy as np, random, os
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
HI = os.environ.get('HIRES_DIR', os.path.join(ROOT, 'yedilibox/assets/hires')); OUT = os.path.join(ROOT, 'yedilibox/assets/armor')
THEMES = ['amethyst', 'zombie', 'orumcek', 'enderman', 'cadi', 'warden', 'shulker', 'ejderha', 'creeper',
          'devil', 'golem', 'ocean', 'wither', 'ghast', 'legendary', 'king', 'skeleton']
K = 4
def art(t, k): return Image.open(f'{HI}/{t}_{k}.png').convert('RGBA')
def base_color(t):
    a = np.array(art(t, 'chestplate')).astype(float)
    m = (a[..., 3] > 0) & (a[..., :3].sum(-1) > 150)
    return a[m][:, :3].mean(0) if m.any() else np.array([90, 90, 90.])
class Tex:
    def __init__(s, t, seed):
        s.t = t; s.r = random.Random(seed); s.b = base_color(t)
        s.lo = Image.new('RGBA', (64, 32), (0, 0, 0, 0)); s.hi = None
    def sh(s, f): return tuple(int(max(0, min(255, v * f))) for v in s.b) + (255,)
    def fill(s, x, y, w, h, f, noise=0.12):
        p = s.lo.load()
        for j in range(y, y + h):
            for i in range(x, x + w): p[i, j] = s.sh(f * (1 + s.r.uniform(-noise, noise)))
    def rect(s, x, y, w, h, f):
        p = s.lo.load()
        for j in range(y, y + h):
            for i in range(x, x + w): p[i, j] = s.sh(f)
    def up(s):
        s.hi = s.lo.resize((64 * K, 32 * K), Image.NEAREST)
    def paste(s, im, x, y, w, h, crop=None, flip=False, dark=1.0):
        """im: yuksek cozunurluklu resim; (x,y,w,h) dusuk cozunurluk (64x32) koordinati."""
        b = im.getbbox()
        if b: im = im.crop(b)
        if crop:
            W, H = im.size; l, t_, r, bt = crop; im = im.crop((int(W * l), int(H * t_), int(W * r), int(H * bt)))
        im = im.resize((w * K, h * K), Image.LANCZOS)
        if flip: im = im.transpose(Image.FLIP_LEFT_RIGHT)
        a = np.array(im).astype(float)
        a[..., :3] *= dark
        a[..., 3] = np.where(a[..., 3] >= 140, 255, 0)
        s.hi.alpha_composite(Image.fromarray(a.astype('uint8'), 'RGBA'), (x * K, y * K))
def layer1(t):
    x = Tex(t, 1)
    x.fill(0, 0, 32, 16, .7); x.rect(8, 0, 8, 8, .95); x.rect(16, 0, 8, 8, .45); x.fill(24, 8, 8, 8, .5)
    x.fill(16, 16, 24, 16, .7); x.fill(32, 20, 8, 12, .5); x.fill(40, 16, 16, 16, .65); x.fill(0, 26, 16, 6, .6)
    x.rect(0, 31, 16, 1, .25); x.rect(0, 26, 16, 1, .95)
    x.up()
    h, c, b = art(t, 'helmet'), art(t, 'chestplate'), art(t, 'boots')
    x.paste(h, 8, 8, 8, 8)                                         # miğfer on
    x.paste(h, 24, 8, 8, 8, flip=True, dark=.55)                   # miğfer arka
    x.paste(h, 0, 8, 8, 8, crop=(0, 0, .5, 1), dark=.8); x.paste(h, 16, 8, 8, 8, crop=(.5, 0, 1, 1), dark=.8)
    x.paste(c, 20, 20, 8, 12)                                      # gogusluk on
    x.paste(c, 32, 20, 8, 12, flip=True, dark=.5)                  # sirt
    x.paste(c, 16, 20, 4, 12, crop=(0, 0, .22, 1), dark=.8); x.paste(c, 28, 20, 4, 12, crop=(.78, 0, 1, 1), dark=.8)
    for ax in (40, 44, 48, 52):                                     # kollar = omuz kismi
        x.paste(c, ax, 20, 4, 12, crop=(0, 0, .24, 1), dark=1.0 if ax == 44 else .75)
    x.paste(b, 4, 26, 4, 6, crop=(0, .25, .5, 1))                  # bot on
    x.paste(b, 0, 26, 4, 6, crop=(0, .25, .25, 1), dark=.7); x.paste(b, 8, 26, 4, 6, crop=(.25, .25, .5, 1), dark=.7)
    return x.hi
def layer2(t):
    x = Tex(t, 2)
    x.fill(16, 16, 24, 8, .6); x.fill(0, 16, 16, 16, .6)
    x.up()
    l = art(t, 'leggings')
    x.paste(l, 20, 20, 8, 4, crop=(0, 0, 1, .3))                   # sadece kemer on
    x.paste(l, 32, 20, 8, 4, crop=(0, 0, 1, .3), flip=True, dark=.55)
    x.paste(l, 4, 20, 4, 12, crop=(0, .12, .5, 1))                 # bacak on
    x.paste(l, 12, 20, 4, 12, crop=(.5, .12, 1, 1), dark=.7)       # bacak arka
    x.paste(l, 0, 20, 4, 12, crop=(0, .12, .12, 1), dark=.7); x.paste(l, 8, 20, 4, 12, crop=(.4, .12, .5, 1), dark=.7)
    return x.hi
def wings(t):
    x = Tex(t, 3)
    x.fill(0, 0, 64, 32, .55, .1); x.fill(22, 0, 24, 22, .6)
    x.up()
    e = art(t, 'elytra')
    x.paste(e, 24, 2, 10, 20, crop=(0, 0, .5, 1))
    x.paste(e, 36, 2, 10, 20, crop=(0, 0, .5, 1), flip=True, dark=.85)
    x.paste(e, 22, 2, 2, 20, crop=(0, 0, .06, 1), dark=.7); x.paste(e, 34, 2, 2, 20, crop=(.44, 0, .5, 1), dark=.7)
    return x.hi
if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    sheet = Image.new('RGBA', (3 * 260, len(THEMES) * 132), (60, 60, 66, 255))
    for i, t in enumerate(THEMES):
        for j, (n, f) in enumerate((('1', layer1), ('2', layer2), ('wings', wings))):
            im = f(t); im.save(f'{OUT}/{t}_{n}.png', optimize=True); sheet.alpha_composite(im, (j * 260, i * 132))
    sheet.save('/home/claude/armor2_preview.png'); print('ok')
