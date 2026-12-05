#!/usr/bin/env python3
"""YediliBox: Java kaynak paketi + Bedrock paketi + Geyser eslemesi uretir."""
import json, os, zipfile, sys
BUILD = int(os.environ.get('BUILD', '2'))  # Bedrock paket surumu her derlemede artar (onbellek icin)
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PNG = os.path.join(ROOT, 'yedilibox/assets/png')
OUT = os.path.join(ROOT, 'release-assets')
RES = os.path.join(ROOT, 'yedilibox/src/main/resources')
ARM = os.path.join(ROOT, 'yedilibox/assets/armor')
os.makedirs(OUT, exist_ok=True)
THEMES = {'venom': 'Venom', 'buzul': 'Buzul', 'alev': 'Alev', 'amethyst': 'Ametist', 'zombie': 'Zombi', 'orumcek': 'Örümcek',
          'enderman': 'Enderman', 'cadi': 'Cadı', 'warden': 'Warden', 'shulker': 'Shulker', 'ejderha': 'Ender Ejderhası', 'creeper': 'Creeper',
          'devil': 'Şeytan', 'golem': 'Demir Golem', 'ocean': 'Okyanus', 'wither': 'Wither', 'ghast': 'Ghast', 'legendary': 'Efsanevi', 'king': 'Kral', 'skeleton': 'İskelet'}
NO_EXTRA = {'shovel', 'trident', 'spear'}   # yeni temalarda yok (efsanevi/kral haric)
NO_MACE = {'amethyst', 'zombie', 'orumcek', 'ghast'}
FULL = {'legendary', 'king'}
def has(t, k):
    if k == 'silkpick': return t == 'amethyst'
    if t in ('venom', 'buzul', 'alev'): return True
    if k == 'shovel': return t == 'amethyst'
    if k in ('trident', 'spear'): return t in FULL
    return not (k == 'mace' and t in NO_MACE)
KINDS = {  # kind: (java base item, TrAd, handheld)
 'sword': ('netherite_sword', 'Kılıcı', True), 'pickaxe': ('netherite_pickaxe', 'Kazması', True),
 'silkpick': ('netherite_pickaxe', 'İpek Kazması', True), 'axe': ('netherite_axe', 'Baltası', True), 'shovel': ('netherite_shovel', 'Küreği', True),
 'trident': ('trident', 'Üçlü Mızrağı', True), 'spear': ('netherite_spear', 'Mızrağı', True),
 'mace': ('mace', 'Gürzü', True), 'elytra': ('elytra', 'Kanatları', False),
 'helmet': ('netherite_helmet', 'Miğferi', False), 'chestplate': ('netherite_chestplate', 'Göğüslüğü', False),
 'leggings': ('netherite_leggings', 'Pantolonu', False), 'boots': ('netherite_boots', 'Botları', False)}
items = [(f'{t}_{k}', t, k) for t in THEMES for k in KINDS if has(t, k)]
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
    for t in THEMES:
        zput(z, f'assets/yedili/equipment/{t}.json', jdump({'layers': {
            'humanoid': [{'texture': f'yedili:{t}'}], 'humanoid_leggings': [{'texture': f'yedili:{t}'}]}}))
        zput(z, f'assets/yedili/equipment/{t}_wings.json', jdump({'layers': {
            'wings': [{'texture': f'yedili:{t}', 'use_player_texture': False}]}}))
        zput(z, f'assets/yedili/textures/entity/equipment/humanoid/{t}.png', open(f'{ARM}/{t}_1.png', 'rb').read())
        zput(z, f'assets/yedili/textures/entity/equipment/humanoid_leggings/{t}.png', open(f'{ARM}/{t}_2.png', 'rb').read())
        zput(z, f'assets/yedili/textures/entity/equipment/wings/{t}.png', open(f'{ARM}/{t}_wings.png', 'rb').read())

# ---- Bedrock paketi (.mcpack)
bp = os.path.join(OUT, 'YediliBox-Bedrock.mcpack')
with zipfile.ZipFile(bp, 'w') as z:
    zput(z, 'manifest.json', jdump({
        'format_version': 2,
        'header': {'name': 'YediliNETWORK Esyalar', 'description': 'YediliBox ozel esya dokulari',
                   'uuid': '7c1d8f5a-3b2e-4a6d-9f10-2e5b8c4d7a11', 'version': [1, 1, BUILD], 'min_engine_version': [1, 21, 0]},
        'modules': [{'type': 'resources', 'uuid': 'b4e2a9c7-5d61-4f38-8a0b-91c3d6e7f202', 'version': [1, 1, BUILD]}]}))
    zput(z, 'textures/item_texture.json', jdump({
        'resource_pack_name': 'yedili', 'texture_name': 'atlas.items',
        'texture_data': {f'yedili:{id}': {'textures': f'textures/items/{id}'} for id, _, _ in items}}))
    for id, _, _ in items:
        zput(z, f'textures/items/{id}.png', open(f'{PNG}/{id}.png', 'rb').read())

# ---- Bedrock zirh giyilme gorunumu (attachable)
GEO = {'helmet': ('geometry.player.armor.helmet', 'variable.helmet_layer_visible = 0.0;', 1),
       'chestplate': ('geometry.player.armor.chestplate', 'variable.chest_layer_visible = 0.0;', 1),
       'leggings': ('geometry.player.armor.leggings', 'variable.leg_layer_visible = 0.0;', 2),
       'boots': ('geometry.player.armor.boots', 'variable.boot_layer_visible = 0.0;', 1)}
with zipfile.ZipFile(bp, 'a') as z:
    for t in THEMES:
        zput(z, f'textures/models/armor/{t}_1.png', open(f'{ARM}/{t}_1.png', 'rb').read())
        zput(z, f'textures/models/armor/{t}_2.png', open(f'{ARM}/{t}_2.png', 'rb').read())
        for k, (geo, setup, layer) in GEO.items():
            zput(z, f'attachables/{t}_{k}.attachable.json', jdump({
                'format_version': '1.10.0',
                'minecraft:attachable': {'description': {
                    'identifier': f'yedili:{t}_{k}',
                    'materials': {'default': 'armor', 'enchanted': 'armor_enchanted'},
                    'textures': {'default': f'textures/models/armor/{t}_{layer}', 'enchanted': 'textures/misc/enchanted_actor_glint'},
                    'geometry': {'default': geo},
                    'scripts': {'parent_setup': setup},
                    'render_controllers': ['controller.render.armor']}}}))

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
