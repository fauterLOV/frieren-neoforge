"""Validate the integrated Spell Engine JAR, optionally comparing the supplied update."""
import argparse
from collections import Counter
from contextlib import ExitStack
from json import loads
from pathlib import PurePosixPath
from struct import unpack
from zipfile import ZipFile


def check(condition, reason):
    if not condition:
        raise ValueError(reason)


def audit(jar, original=None):
    catalog = jar.read('frieren_magic_catalog.tsv').decode().splitlines()
    if original:
        check(catalog == original.read('frieren_catalog.tsv').decode().splitlines(), 'Changed catalog')
    rows = [line.split('\t') for line in catalog if line]
    ids = {r[1] for r in rows}
    motifs = {r[6] for r in rows}
    check(len(ids) == len(rows) == 149 and len(motifs) == 33, 'Incomplete repertoire')
    base = 'assets/frieren_magic/'
    spells = 'data/frieren_magic/spell/'
    names = set(jar.namelist())
    actual = {PurePosixPath(n).stem for n in names if n.startswith(spells) and n.endswith('.json')}
    check(ids == actual, 'Spell IDs differ from catalog')
    check('data/frieren/spell_assignments/staff.json' in names, 'Missing frieren:staff binding')
    extras = [p for p in names if (p.startswith(base) and 'staff' in p) or 'StaffPose' in p]
    check(not extras, 'Unexpected staff assets ' + str(extras))
    check(not any(p.startswith('assets/frieren/') for p in names), 'Old asset namespace')
    languages = [loads(jar.read(base + 'lang/' + key + '.json')) for key in ('ru_ru', 'en_us')]
    sounds = loads(jar.read(base + 'sounds.json'))
    for event, sound in sounds.items():
        for clip in sound['sounds']:
            path = clip if isinstance(clip, str) else clip['name']
            if path.startswith('frieren_magic:'):
                file = base + 'sounds/' + path.split(':', 1)[1] + '.ogg'
                check(jar.read(file).startswith(b'OggS'), f'{event} has no valid Ogg header')
    for file, size in [('effect/spellcraft', (512, 512)), ('entity/mimic', (64, 64)), ('effect/statue', None)]:
        png = jar.read(base + 'textures/' + file + '.png')
        check(png[:8] == b'\x89PNG\r\n\x1a\n' and (not size or unpack('>II', png[16:24]) == size), file)
    counters = Counter()
    impacts = set()
    for name in sorted(ids):
        data = loads(jar.read(spells + name + '.json'))
        if original:
            reference = original.read('data/frieren/spell/' + name + '.json').decode()
            check(loads(reference.replace('frieren:', 'frieren_magic:')) == data, f'Changed definition: {name}')
        check(jar.read(base + 'textures/spell/' + name + '.png').startswith(b'\x89PNG'), name)
        for lang in languages:
            for suffix in ('name', 'description'):
                check(lang.get(f'spell.frieren_magic.{name}.{suffix}'), f'Missing {name}.{suffix}')
        for phase in (data['active']['cast'].get('start_sound'), data['release'].get('sound')):
            if phase and phase['id'].startswith('frieren_magic:'):
                check(phase['id'].split(':')[1] in sounds, 'Unknown sound ' + phase['id'])
        delivery = data['deliver']
        counters[delivery['type']] += 1
        if delivery['type'] == 'PROJECTILE':
            model_data = delivery['projectile']['projectile']['client_data']['composite_model']
            for model in model_data['models']:
                key = model['fx']['model_id']
                check(key.startswith('frieren_magic:'), 'Unexpected model ' + key)
                mesh = loads(jar.read(base + 'models/' + key.split(':')[1] + '.json'))
                for texture in mesh['textures'].values():
                    if texture.startswith('frieren_magic:'):
                        check(base + 'textures/' + texture.split(':')[1] + '.png' in names, texture)
            if any(impact['action'].get('custom', {}).get('handler') == 'frieren_magic:contact'
                   for impact in data['impacts']):
                impacts.add(name)
        else:
            check(delivery['custom']['handler'] == 'frieren_magic:weave', name)
    check(counters == {'CUSTOM': 142, 'PROJECTILE': 7}, str(counters))
    check(impacts == {'zoltraak', 'volley', 'nephtear', 'spears', 'catastravia', 'doragatte'}, str(impacts))
    print(f'MAGIC_ASSETS_PASS spells={len(ids)} motifs={len(motifs)} icons={len(ids)} sounds={len(sounds)} '
          f'delivery={dict(counters)} custom_contacts={len(impacts)} compared={len(ids) if original else 0}')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('jar', help='Integrated frieren_magic JAR')
    parser.add_argument('--original', help='Supplied update in the original frieren namespace')
    args = parser.parse_args()
    with ExitStack() as stack:
        integrated = stack.enter_context(ZipFile(args.jar))
        reference = stack.enter_context(ZipFile(args.original)) if args.original else None
        audit(integrated, reference)
