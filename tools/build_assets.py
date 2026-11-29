#!/usr/bin/env python3
"""YediliBox: Java kaynak paketi + Bedrock paketi + Geyser eslemesi uretir."""
import json, os, zipfile, sys
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PNG = os.path.join(ROOT, 'yedilibox/assets/png')
OUT = os.path.join(ROOT, 'release-assets')
RES = os.path.join(ROOT, 'yedilibox/src/main/resources')
os.makedirs(OUT, exist_ok=True)
THEMES = {'venom': 'Venom', 'buzul': 'Buzul', 'alev': 'Alev'}
KINDS = {  # kind: (java base item, TrAd, handheld)
 'sword': ('netherite_sword', 'Kılıcı', True), 'pickaxe': ('netherite_pickaxe', 'Kazması', True),
 'axe': ('netherite_axe', 'Baltası', True), 'shovel': ('netherite_shovel', 'Küreği', True),
 'trident': ('trident', 'Üçlü Mızrağı', True), 'spear': ('netherite_spear', 'Mızrağı', True),
 'mace': ('mace', 'Gürzü', True), 'elytra': ('elytra', 'Kanatları', False),
 'helmet': ('netherite_helmet', 'Miğferi', False), 'chestplate': ('netherite_chestplate', 'Göğüslüğü', False),
 'leggings': ('netherite_leggings', 'Pantolonu', False), 'boots': ('netherite_boots', 'Botları', False)}
items = [(f'{t}_{k}', t, k) for t in THEMES for k in KINDS]
FIXED = (2026, 1, 1, 0, 0, 0)

def zput(z, name, data):
    zi = zipfile.ZipInfo(name, FIXED); zi.compress_type = zipfile.ZIP_DEFLATED; zi.external_attr = 0o644 << 16
    z.writestr(zi, data)

def jdump(o): return json.dumps(o, ensure_ascii=False, indent=2).encode('utf-8')

# ---- Java kaynak paketi
jp = os.path.join(RES, 'YediliBox-Pack.zip')
with zipfile.ZipFile(jp, 'w') as z:
    zput(z, 'pack.mcmeta', jdump({'pack': {'description': 'YediliNETWORK esyalari', 'pack_format': 84, 'min_format': 55, 'max_format': 9999}}))
    for id, t, k in items:
        zput(z, f'assets/yedili/items/{id}.json', jdump({'model': {'type': 'minecraft:model', 'model': f'yedili:item/{id}'}}))
        parent = 'minecraft:item/handheld' if KINDS[k][2] else 'minecraft:item/generated'
        zput(z, f'assets/yedili/models/item/{id}.json', jdump({'parent': parent, 'textures': {'layer0': f'yedili:item/{id}'}}))
        zput(z, f'assets/yedili/textures/item/{id}.png', open(f'{PNG}/{id}.png', 'rb').read())

# ---- Bedrock paketi (.mcpack)
bp = os.path.join(OUT, 'YediliBox-Bedrock.mcpack')
with zipfile.ZipFile(bp, 'w') as z:
    zput(z, 'manifest.json', jdump({
        'format_version': 2,
        'header': {'name': 'YediliNETWORK Esyalar', 'description': 'YediliBox ozel esya dokulari',
                   'uuid': '7c1d8f5a-3b2e-4a6d-9f10-2e5b8c4d7a11', 'version': [1, 0, 0], 'min_engine_version': [1, 21, 0]},
        'modules': [{'type': 'resources', 'uuid': 'b4e2a9c7-5d61-4f38-8a0b-91c3d6e7f202', 'version': [1, 0, 0]}]}))
    zput(z, 'textures/item_texture.json', jdump({
        'resource_pack_name': 'yedili', 'texture_name': 'atlas.items',
        'texture_data': {f'yedili:{id}': {'textures': f'textures/items/{id}'} for id, _, _ in items}}))
    for id, _, _ in items:
        zput(z, f'textures/items/{id}.png', open(f'{PNG}/{id}.png', 'rb').read())

# ---- Geyser eslemesi (v2)
mp = {'format_version': 2, 'items': {}}
for id, t, k in items:
    base, tr, hand = KINDS[k]
    opts = {'icon': f'yedili:{id}', 'display_handheld': hand}
    mp['items'].setdefault(f'minecraft:{base}', []).append({
        'type': 'definition', 'model': f'yedili:{id}', 'bedrock_identifier': f'yedili:{id}',
        'display_name': f'{THEMES[t]} {tr}', 'bedrock_options': opts,
        'components': {'minecraft:max_stack_size': 1}})
open(os.path.join(OUT, 'yedili_items.json'), 'wb').write(jdump(mp))
import shutil; shutil.copy(jp, os.path.join(OUT, 'YediliBox-Pack.zip'))
print('ok', len(items), 'esya')
