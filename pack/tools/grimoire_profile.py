"""Changes applied only to the Spell Engine edition of the Dragons instance."""
from copy import deepcopy
import json
from pathlib import Path
import tomllib
import zipfile

if __package__:
    from . import gen_ftbquests as quests
else:
    import gen_ftbquests as quests

ROOT = Path(__file__).resolve().parents[1]
PROFILE = ROOT / 'fantasy' / 'grimoire'
NAME = 'Frieren - The Last Journey 1.21.1 - Dragons + Northern Grimoire (Test)'

# Curios and Simply Tooltips otherwise capture the grimoire/staff keys on a fresh install.
KEYS = {
    'key.frieren_magic.grimoire': 'g',
    'key.frieren.staff_teleport': 'h',
    'key.curios.open.desc': 'j',
    'key.simplytooltips.cycle_tab': 'semicolon',
    'key.simplytooltips.capture_gif': 'apostrophe',
    'key.ftbquests.gui.extended_info': 'unknown',
}


def read_json(path):
    return json.loads(path.read_text(encoding='utf-8'))


def mod_list(base):
    changes = read_json(PROFILE / 'lock.json')
    removed = set(changes['remove'])
    missing = removed - {row['id'] for row in base}
    if missing:
        raise ValueError('Unknown base mods: ' + ', '.join(sorted(missing)))
    result = [row for row in base if row['id'] not in removed] + changes['add']
    if len(result) != len({row['id'] for row in result}):
        raise ValueError('Duplicate mod ID in the Grimoire profile')
    return result


def validate_mod(path, mod_id):
    with zipfile.ZipFile(path) as jar:
        meta = tomllib.loads(jar.read('META-INF/neoforge.mods.toml').decode('utf-8-sig'))
        if [mod['modId'] for mod in meta['mods']] != [mod_id]:
            raise ValueError(f'{path.name}: expected mod ID {mod_id}')
        deps = {dep['modId'] for dep in meta['dependencies'][mod_id] if dep.get('type', 'required') == 'required'}
        needed = {'frieren_magic'} if mod_id == 'frieren' else {'spell_engine', 'spell_power'}
        if not deps.issuperset(needed) or deps & {'frierenvoid', 'irons_lib', 'irons_spellbooks'}:
            raise ValueError(f'{path.name}: incompatible spell dependencies {deps}')
        files = set(jar.namelist())
        if mod_id == 'frieren':
            required = {'data/frieren/recipe/staff.json', 'data/frieren/recipe/grimoire.json'}
            if not required <= files or 'data/frieren/recipe/flight_scroll.json' in files:
                raise ValueError('Use the Frieren build with the integrated survival staff recipe')
            if json.loads(jar.read('data/frieren/recipe/staff.json'))['result']['id'] != 'frieren:staff':
                raise ValueError('Incorrect staff recipe result')
        else:
            staff = json.loads(jar.read('data/frieren/spell_assignments/staff.json'))
            if len(staff['spell_ids']) != 6 or len(set(staff['spell_ids'])) != 6 or staff['max_spell_count'] != 6:
                raise ValueError('Expected six staff slots with distinct starting spells')
            required = {
                'data/frieren_magic/loot_table/entities/mimic.json',
                'data/frieren_magic/neoforge/biome_modifier/mimics.json',
                'data/frieren_magic/loot_table/folios/archives.json',
                'assets/frieren_magic/models/item/folio.json',
            }
            if not required <= files:
                raise ValueError('Use the grimoire update with lost pages and the cave mimic')
            if any(name.endswith(('ruby_staff.json', 'dawn_staff.json', 'sky_staff.json')) for name in files):
                raise ValueError('The grimoire still contains extra staff assets')
            if json.loads(jar.read('data/frieren_magic/recipe/grimoire.json'))['result']['id'] != 'frieren_magic:grimoire':
                raise ValueError('Incorrect grimoire recipe result')
            spells = {name for name in files if name.startswith('data/frieren_magic/spell/') and name.endswith('.json')}
            if len(spells) != 149:
                raise ValueError(f'Expected 149 grimoire spells, found {len(spells)}')


def chapters():
    edits = read_json(PROFILE / 'quests.json')
    data = deepcopy(quests.CHAPTERS)
    for chapter in data:
        if chapter['filename'] == '02_flower':
            chapter['icon'] = 'minecraft:cornflower'
        for quest in chapter['quests']:
            edit = edits.pop(quest['key'], None)
            if edit:
                quest['ru'], quest['en'] = edit['title']
                quest['desc_ru'], quest['desc_en'] = edit['ru'], edit['en']
                quest['icon'] = edit.get('icon', quest['icon'])
                quest['task'] = tuple(edit.get('task', quest['task']))
    if edits:
        raise ValueError('Unmatched quest edits: ' + ', '.join(edits))
    return data


def write_quests(target):
    # This FTB version reads lang/*.snbt. Do not include the legacy split translations.
    data = chapters()
    (target / 'lang').mkdir(parents=True, exist_ok=True)
    (target / 'chapters').mkdir(parents=True, exist_ok=True)
    for chapter in data:
        path = target / 'chapters' / (chapter['filename'] + '.snbt')
        path.write_text(quests.chapter_snbt(chapter), encoding='utf-8', newline='\n')
    for lang in ('ru_ru', 'en_us'):
        path = target / 'lang' / (lang + '.snbt')
        path.write_text(quests.locale_snbt(lang, data), encoding='utf-8', newline='\n')
    source = ROOT / 'config/ftbquests/quests'
    config = (source / 'data.snbt').read_text(encoding='utf-8').replace('frieren:flower_field', 'frieren_magic:grimoire')
    (target / 'data.snbt').write_text(config, encoding='utf-8', newline='\n')
    (target / 'chapter_groups.snbt').write_bytes((source / 'chapter_groups.snbt').read_bytes())


def exclude_legacy(directory):
    # Do not let Paxi override the staff recipe now supplied by frieren itself.
    folder = Path(directory).relative_to(ROOT / 'config').as_posix()
    if folder == 'ftbquests':
        return {'quests'}
    if folder == 'paxi/datapacks/frieren_pack_fixes/data':
        return {'frieren'}
    if folder == 'paxi/datapacks/frieren_pack_fixes':
        return {'README.txt'}
    return set()
