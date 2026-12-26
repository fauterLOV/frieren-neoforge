"""Build the offline grimoire from the same resources as the server."""

import argparse
import base64
import csv
import json
from pathlib import Path
from struct import unpack


ROOT = Path(__file__).resolve().parents[1]
RESOURCES = ROOT / 'src/magic/resources'
ASSETS = RESOURCES / 'assets/frieren_magic'
DOCS = ROOT / 'docs'
OUTPUT = DOCS / 'assets/catalog.js'
def attach_previews(entries, directory=None):
    """Validate full-size, unique stills exported by the mod renderer."""
    folder = DOCS / 'assets/previews'
    if directory:
        folder.mkdir(parents=True, exist_ok=True)
    seen = set()
    for entry in entries.values():
        name = f"{entry['code']}_{entry['id']}.png"
        target = folder / name
        path = directory / name if directory else target
        data = path.read_bytes()
        if (not data.startswith(bytes.fromhex('89504e470d0a1a0a')) or
                unpack('>II', data[16:24]) != (1280, 720) or
                not data.endswith(bytes.fromhex('49454e44ae426082')) or data in seen):
            raise ValueError(f'Missing, truncated or duplicate spell preview: {path}')
        seen.add(data)
        if directory and (not target.exists() or target.read_bytes() != data):
            target.write_bytes(data)
        entry['preview'] = target.relative_to(DOCS).as_posix()


def verify_spell(key, cast, cooldown, reach, school):
    path = RESOURCES / 'data/frieren_magic/spell' / f'{key}.json'
    spell = json.loads(path.read_text(encoding='utf-8'))
    # Self-targeted spells display no range, while the engine needs at least 1.
    actual = (spell['active']['cast']['duration'], spell['cost']['cooldown']['duration'],
              spell['range'], spell['school'])
    if actual != (float(cast), float(cooldown), max(1, int(reach)), 'spell_power:' + school):
        raise ValueError(f'Spell settings disagree with the catalog: {path}')


def catalog(import_previews=None):
    language = json.loads((ASSETS / 'lang/ru_ru.json').read_text(encoding='utf-8'))
    english = json.loads((ASSETS / 'lang/en_us.json').read_text(encoding='utf-8'))
    assignment = json.loads((RESOURCES / 'data/frieren/spell_assignments/staff.json').read_text(encoding='utf-8'))
    entries = {}
    chapters = {}
    codes = set()
    with (RESOURCES / 'frieren_magic_catalog.tsv').open(encoding='utf-8-sig', newline='') as source:
        for code, key, mana, cast, cooldown, reach, motif, price, school in csv.reader(source, delimiter='\t'):
            if key in entries or code.upper() in codes:
                raise ValueError(f'Duplicate spell {code}: {key}')
            codes.add(code.upper())
            verify_spell(key, cast, cooldown, reach, school)
            chapters[code[0]] = language[f'frieren_magic.chapter.{code[0]}']
            icon = (ASSETS / 'textures/spell' / f'{key}.png').read_bytes()
            if not icon.startswith(b'\x89PNG\r\n\x1a\n') or unpack('>II', icon[16:24]) != (32, 32):
                raise ValueError(f'Expected a 32x32 PNG icon for {key}')
            entries[key] = dict(code=code, id=key, name=language[f'spell.frieren_magic.{key}.name'],
                                alias=language.get(f'frieren_magic.alias.{key}') or english[f'spell.frieren_magic.{key}.name'],
                                description=language[f'spell.frieren_magic.{key}.description'],
                                mana=int(mana), cast=float(cast), cooldown=float(cooldown), reach=int(reach),
                                price=int(price), icon='data:image/png;base64,' + base64.b64encode(icon).decode('ascii'))
    starter = [entries[key.removeprefix('frieren_magic:')]['code'] for key in assignment['spell_ids']]
    if not (len(set(starter)) == len(starter) == assignment['max_spell_count'] == 6
            and len(entries) == 149 and len(chapters) == 9):
        raise ValueError('Check staff size and spell count in the page layout')
    if {entry['code'] for entry in entries.values() if not entry['price']} != set(starter):
        raise ValueError('Starter spells and unlocked spells disagree')
    attach_previews(entries, import_previews)
    return dict(starter=starter, chapters=chapters, spells=list(entries.values()))


def serialize(data):
    return 'window.grimoire = ' + json.dumps(data, ensure_ascii=False, separators=(',', ':')) + ';\n'


def check_catalog(data):
    if not OUTPUT.exists() or OUTPUT.read_text(encoding='utf-8') != serialize(data):
        raise SystemExit('Outdated catalog. Run python tools/site_catalog.py')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument('--check', action='store_true', help='Verify the catalog without modifying files')
    parser.add_argument('--import-previews', type=Path, metavar='RENDER_DIR',
                        help='Import the stills created by tools/preview/SpellPreview.java')
    options = parser.parse_args()
    if options.check and options.import_previews:
        parser.error('Cannot import previews during --check')
    data = catalog(options.import_previews)
    if options.check:
        check_catalog(data)
    else:
        OUTPUT.write_bytes(serialize(data).encode('utf-8'))
    print(len(data['spells']), 'spells,', len(data['chapters']), 'chapters,', len(data['spells']), 'preparation renders,', ' '.join(data['starter']))


if __name__ == '__main__':
    main()
