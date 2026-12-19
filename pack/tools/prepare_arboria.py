"""Prepare an isolated Arboria candidate, never opening/copying player worlds."""
import argparse
import importlib.util
import json
from pathlib import Path
import shutil
import zipfile

PACK = Path(__file__).resolve().parents[1]
SPEC = importlib.util.spec_from_file_location('installer', PACK / 'install.py')
I = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(I)
EXCLUDED = {'dynamictrees', 'dynamictreesplus', 'dynamic-trees-biomes-o-plenty',
             'dynamic-trees-ru', 'dynamic-trees-terralith', 'distanthorizons'}
TREE_HASHES = {
    'arboria_saplings_v1.1.3.zip': '56535d9d1d9d6b51d330cecae32ff4f1a00c7523562f76f99ff7d2917f2fa76a891ff60b19ad4fff15286be065076c2e2d0054a6d6d257174d19d137a68953ee',
    'arboria_v1.1.5.zip': 'f49f4897a1b8a0f318ffc985ed24ec499162bf684ca28f4106f85c9d7d722e3327cacee84ab1a422515b34060110b63946f397b7dda84be2a518328f85cdeb4a',
}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--source', default=I.default_mc_dir(), help='existing .minecraft, read only')
    parser.add_argument('--dest', required=True, help='NEW empty candidate .minecraft path')
    parser.add_argument('--with-distant-horizons', action='store_true',
                        help='experimental: include DH despite reproduced LOD/worldgen problems')
    args = parser.parse_args()
    if not args.source:
        parser.error('Specify --source')
    src, dst = Path(args.source), Path(args.dest)
    if dst.exists():
        parser.error('Destination must not exist; no files will be overwritten')
    manifest = json.loads((PACK / 'mods.json').read_text(encoding='utf-8'))
    excluded = EXCLUDED - ({'distanthorizons'} if args.with_distant_horizons else set())
    selected = [m for m in manifest['mods'] if m['id'] not in excluded]
    for m in selected:
        f = src / 'mods' / m['file']
        if not f.is_file() or I.sha512(f) not in {m['sha512'], m.get('patched_sha512')}:
            parser.error('Missing or unexpected source artifact: ' + m['file'])
    for name, digest in TREE_HASHES.items():
        f = PACK / 'optional/arboria' / name
        if I.sha512(f) != digest:
            parser.error('Arboria hash mismatch: ' + name)
        with zipfile.ZipFile(f) as archive:
            if archive.testzip():
                parser.error('Corrupt ZIP: ' + name)
            for entry in archive.namelist():
                if entry.endswith('.json') or entry == 'pack.mcmeta':
                    json.loads(archive.read(entry))
    (dst / 'mods').mkdir(parents=True)
    for m in selected:
        shutil.copy2(src / 'mods' / m['file'], dst / 'mods' / m['file'])
    shutil.copytree(PACK / 'config', dst / 'config')
    shutil.copytree(PACK / 'resourcepacks', dst / 'resourcepacks')
    data = dst / 'config/paxi/datapacks'
    data.mkdir(parents=True, exist_ok=True)
    for name in TREE_HASHES:
        shutil.copy2(PACK / 'optional/arboria' / name, data / name)
    extras = json.loads((PACK / 'extras.json').read_text(encoding='utf-8'))['items']
    enabled = ['vanilla', 'file/frieren_pack_art']
    for item in extras:
        sub = 'resourcepacks' if item['type'] == 'resourcepack' else 'shaderpacks'
        f = src / sub / item['file']
        if f.is_file() and I.sha512(f) == item['sha512']:
            (dst / sub).mkdir(exist_ok=True)
            shutil.copy2(f, dst / sub / item['file'])
            # JICKLUS 198 has malformed tall_grass blockstate JSON. Retain the
            # original verified ZIP, but do not enable it in the safe candidate.
            if item['type'] == 'resourcepack' and item.get('enabled') and item['file'].lower() != 'jicklus.zip':
                enabled.append('file/' + item['file'])
    (dst / 'options.txt').write_text(I.update_options('lang:ru_ru\nrenderDistance:10\nsimulationDistance:6\n', enabled), encoding='utf-8')
    manifest['mods'] = selected
    manifest['count'] = len(selected)
    manifest['excluded_from_base'] = sorted(excluded)
    manifest['pack'] += ' — Arboria candidate (not runtime verified)'
    (dst / 'candidate-mods.json').write_text(json.dumps(manifest, ensure_ascii=False, indent=1), encoding='utf-8')
    print('Candidate:', dst, '| mods:', len(selected), '| Arboria datapacks:', len(TREE_HASHES))
    print('Jicklus retained but disabled pending a valid resourcepack build.')
    print('No saves, AI credentials, launcher accounts, or live settings copied. Runtime verification still required.')


if __name__ == '__main__':
    main()
