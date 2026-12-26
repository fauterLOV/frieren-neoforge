"""Create a separate, pinned Prism profile. Never scan or copy saves and personal config."""
import argparse
import hashlib
import json
from pathlib import Path
import shutil
import zipfile
import tomllib
import tempfile

if __package__:
    from . import grimoire_profile as grimoire
else:
    import grimoire_profile as grimoire

PACK = Path(__file__).resolve().parents[1]
PROFILE = PACK / 'fantasy'
NAME = 'Frieren - The Last Journey 1.21.1 - Dragons'


def digest(file):
    with file.open('rb') as f:
        return hashlib.file_digest(f, 'sha512').hexdigest()


def copy_pin(row, folder, sources, target, deps=None):
    name = row['file']
    if name != Path(name).name or not name.endswith('.jar' if folder == 'mods' else '.zip'):
        raise ValueError(name)
    directories = [source / folder for source in sources]
    if folder == 'mods' and deps:
        directories.append(deps)
    for directory in directories:
        f = directory / name
        if f.is_file() and digest(f) == row['sha512']:
            shutil.copyfile(f, target / folder / name)
            return
    raise ValueError('Missing or wrong SHA-512: ' + name)


def build(root, sources, jar, magic_jar=None, deps=None):
    lock = json.loads((PROFILE / 'lock.json').read_text(encoding='utf-8'))
    if not jar.is_file() or not jar.name.startswith('frieren-') or jar.suffix != '.jar':
        raise ValueError('Pass the built Frieren mod with --jar')
    with zipfile.ZipFile(jar) as mod:
        if 'assets/frieren/staff/staff.json' not in mod.namelist() or 'META-INF/neoforge.mods.toml' not in mod.namelist():
            raise ValueError('Invalid Frieren client JAR')
        has_staff_unlock = 'data/frieren/advancement/recipes/staff.json' in mod.namelist()
        meta = tomllib.loads(mod.read('META-INF/neoforge.mods.toml').decode('utf-8-sig'))
        if not magic_jar and any(row['modId'] == 'frieren_magic' for row in meta.get('dependencies', {}).get('frieren', [])):
            raise ValueError('This Frieren JAR requires --magic-jar')
    profile_name = NAME
    if magic_jar:
        if not magic_jar.is_file() or magic_jar.suffix != '.jar' or jar.name.casefold() == magic_jar.name.casefold():
            raise ValueError('Pass a separate grimoire JAR with --magic-jar')
        grimoire.validate_mod(jar, 'frieren')
        grimoire.validate_mod(magic_jar, 'frieren_magic')
        lock['mods'] = grimoire.mod_list(lock['mods'])
        profile_name = grimoire.NAME
    root.mkdir(parents=True, exist_ok=False)
    mc = root / '.minecraft'
    (mc / 'mods').mkdir(parents=True)

    def ignore_configs(directory, names):
        skipped = shutil.ignore_patterns('*.bak', '*.old', '*.log')(directory, names)
        if magic_jar:
            skipped.update(grimoire.exclude_legacy(directory))
        return skipped

    shutil.copytree(PACK / 'config', mc / 'config', ignore=ignore_configs)
    if magic_jar:
        grimoire.write_quests(mc / 'config/ftbquests/quests')
        shutil.copyfile(magic_jar, mc / 'mods' / magic_jar.name)
    shutil.copytree(PROFILE / 'config', mc / 'config', dirs_exist_ok=True)
    if magic_jar:
        datapacks = mc / 'config/paxi/datapacks'
        tag = datapacks / 'frieren_journey/data/frieren_journey/tags/entity_type/mimics.json'
        tag.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(grimoire.PROFILE / 'mimics.json', tag)
        if not has_staff_unlock:
            unlock = Path('frieren_pack_fixes/data/frieren/advancement/recipes/staff.json')
            (datapacks / unlock).parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(PACK / 'config/paxi/datapacks' / unlock, datapacks / unlock)
    shutil.copytree(PACK / 'resourcepacks', mc / 'resourcepacks')
    if magic_jar:
        page = mc / 'resourcepacks/frieren_pack_art/assets/frieren_pack/textures/quest/journal/02_flower.png'
        shutil.copyfile(grimoire.PROFILE / '02_flower.png', page)
    for name in ('arboria_v1.1.5.zip', 'arboria_saplings_v1.1.3.zip'):
        shutil.copyfile(PACK / 'optional' / 'arboria' / name, mc / 'config' / 'paxi' / 'datapacks' / name)
    for key, folder in [('mods','mods'), ('resources','resourcepacks')]:
        rows = lock[key]
        if len({r['file'].casefold() for r in rows}) != len(rows):
            raise ValueError('Duplicate files in ' + key)
        for row in rows:
            copy_pin(row, folder, sources, mc, deps)
    shutil.copyfile(jar, mc / 'mods' / jar.name)
    resources = ['vanilla', 'mod_resources'] + ['file/' + row['file'] for row in lock['resources']] + ['file/frieren_pack_art']
    opts = ['version:3955','lang:ru_ru','renderDistance:10','simulationDistance:6','maxFps:90',
            'pauseOnLostFocus:true','enableVsync:true','resourcePacks:'+json.dumps(resources,separators=(',',':'))]
    if magic_jar:
        opts.extend(f'key_{key}:key.keyboard.{value}' for key, value in grimoire.KEYS.items())
    (mc / 'options.txt').write_text('\n'.join(opts)+'\n', encoding='utf-8')
    (root / 'instance.cfg').write_text('[General]\nInstanceType=OneSix\nname='+profile_name+
            '\niconKey=grass\nOverrideMemory=true\nMinMemAlloc=1024\nMaxMemAlloc=6144\n', encoding='utf-8')
    shutil.copyfile(PROFILE / 'mmc-pack.json',root / 'mmc-pack.json')
    files = sorted(x for x in root.rglob('*') if x.is_file())
    index = {p.relative_to(root).as_posix():digest(p) for p in files}
    (root / 'checksums.json').write_text(json.dumps(index,indent=2)+'\n',encoding='utf-8')
    print('Assembled',len(list((mc / 'mods').glob('*.jar'))),'mods;',len(index),'files')


def export(root, archive):
    # Export the manifest only, never files added by a launcher or a test run.
    index = json.loads((root / 'checksums.json').read_text(encoding='utf-8'))
    with zipfile.ZipFile(archive, 'x', compression=zipfile.ZIP_DEFLATED, compresslevel=5) as out:
        for name, sha in index.items():
            f = root / name
            if digest(f) != sha: raise ValueError('Profile changed since staging: ' + name)
            store = f.suffix in ('.jar','.zip','.png')
            out.write(f, name, compress_type=zipfile.ZIP_STORED if store else zipfile.ZIP_DEFLATED)
        out.write(root / 'checksums.json', 'checksums.json')
    with zipfile.ZipFile(archive) as z:
        for name, sha in index.items():
            with z.open(name) as f:
                if hashlib.file_digest(f,'sha512').hexdigest()!=sha: raise ValueError('Export damaged: '+name)
    print('Verified Prism export',archive)


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--from-mc',action='append',type=Path,required=True,help='local .minecraft with pinned files, repeatable')
    parser.add_argument('--jar',type=Path,required=True)
    parser.add_argument('--magic-jar',type=Path,help='build a separate Spell Engine test profile using this frieren_magic JAR')
    parser.add_argument('--deps',type=Path,help='directory with pinned Spell Engine and Spell Power jars')
    parser.add_argument('--out',type=Path,required=True,help='new folder only')
    parser.add_argument('--zip',type=Path)
    args=parser.parse_args()
    if args.deps and not args.magic_jar: parser.error('--deps requires --magic-jar')
    if args.out.exists() or (args.zip and args.zip.exists()): parser.error('Destination already exists')
    args.out.parent.mkdir(parents=True,exist_ok=True)
    with tempfile.TemporaryDirectory(dir=args.out.parent) as temp:
        stage=Path(temp)/'profile'
        build(stage,args.from_mc,args.jar,args.magic_jar,args.deps)
        if args.zip: export(stage,args.zip)
        stage.rename(args.out)
    print(args.out)


if __name__=='__main__':
    main()
