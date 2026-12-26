"""Check the offline website, local links and both downloads before deployment."""

import base64
import hashlib
import json
import posixpath
import re
import tomllib
from html.parser import HTMLParser
from urllib.parse import unquote, urlsplit
from zipfile import ZipFile

from site_catalog import DOCS, RESOURCES, ROOT, catalog, check_catalog


class Page(HTMLParser):
    def __init__(self, path):
        super().__init__()
        self.ids = set()
        self.links = set()
        self.downloads = set()
        self.html = path.read_text(encoding='utf-8')
        self.feed(self.html)
        self.close()

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if 'id' in attrs:
            if attrs['id'] in self.ids:
                raise ValueError(f"Duplicate page ID: {attrs['id']}")
            self.ids.add(attrs['id'])
        self.links.update(attrs[k] for k in ('href', 'src', 'poster', 'data-src') if attrs.get(k))
        if attrs.get('property') == 'og:image':
            self.links.add(attrs['content'])
        if 'download' in attrs and tag == 'a':
            self.downloads.add(attrs['href'])


def check_links(page, files, spell_codes=()):
    anchors = page.ids.union(spell_codes)
    for url in page.links:
        link = urlsplit(url)
        if link.scheme in ('https', 'http', 'data', 'mailto'):
            continue
        name = unquote(link.path)
        if not name and link.fragment in anchors:
            continue
        # String membership catches wrong filename case even on Windows.
        if link.scheme or link.netloc or name not in files:
            raise ValueError(f'Invalid relative link: {url}')
        if name.endswith('.css'):
            css = DOCS / name
            for item in re.findall(r'url\(([^)]+)\)', css.read_text(encoding='utf-8')):
                src = item.strip(' "\'')
                asset = posixpath.normpath(posixpath.join(posixpath.dirname(name), urlsplit(src).path))
                if not urlsplit(src).scheme and asset not in files:
                    raise ValueError(f'Missing asset {src} in {name}')


def check_downloads(page):
    props = (ROOT / 'gradle.properties').read_text(encoding='utf-8').splitlines()
    versions = dict(line.split('=', 1) for line in props if '=' in line and not line.startswith('#'))
    manifest = []
    for name, version in [('frieren', versions['mod_version']), ('frieren_magic', versions['magic_version'])]:
        link = f'downloads/{name}-{version}.jar'
        if link not in page.downloads:
            raise ValueError(f'Site must link to {link}')
        jar_path = DOCS / link
        manifest.append(f'{hashlib.sha256(jar_path.read_bytes()).hexdigest()}  {jar_path.name}')
        with ZipFile(jar_path) as jar:
            meta = tomllib.loads(jar.read('META-INF/neoforge.mods.toml').decode('utf-8'))['mods'][0]
            if jar.testzip() or (meta['modId'], meta['version']) != (name, version):
                raise ValueError(f'Invalid build or version: {link}')
            if jar.read('META-INF/THIRD_PARTY_NOTICES.md') != (ROOT / 'THIRD_PARTY_NOTICES.md').read_bytes():
                raise ValueError('Outdated third-party credits')
            if name == 'frieren':
                image = jar.read('assets/frieren/textures/entity/staff.png')
                if image != (DOCS / 'models/Staff.png').read_bytes():
                    raise ValueError('Website staff texture differs from the JAR')
                if jar.read('assets/frieren/staff/staff.json') != (ROOT / 'src/main/resources/assets/frieren/staff/staff.json').read_bytes():
                    raise ValueError('Outdated staff mesh')
                source = json.loads((DOCS / 'models/Staff.bbmodel').read_text(encoding='utf-8'))
                if base64.b64decode(source['textures'][0]['source'].split(',')[1]) != image:
                    raise ValueError('Blockbench uses another texture')
            if name == 'frieren_magic':
                for path in ('frieren_magic_catalog.tsv', 'data/frieren/spell_assignments/staff.json',
                             'assets/frieren_magic/lang/ru_ru.json'):
                    if jar.read(path).splitlines() != (RESOURCES / path).read_bytes().splitlines():
                        raise ValueError(f'The downloadable grimoire has an outdated {path}')


    if (DOCS / 'downloads/SHA256SUMS.txt').read_text(encoding='utf8').splitlines() != manifest:
        raise ValueError('The website checksum file is outdated')


def main():
    data = catalog()
    check_catalog(data)
    files = {p.relative_to(DOCS).as_posix() for p in DOCS.rglob('*') if p.is_file()}
    home = Page(DOCS / 'index.html')
    home.links.update(spell['preview'] for spell in data['spells'])
    check_links(home, files, {spell['code'] for spell in data['spells']})
    check_links(Page(DOCS / 'archive.html'), files)
    check_downloads(home)
    viewer = (DOCS / 'models/Frieren-3D.html').read_text(encoding='utf-8')
    model = base64.b64encode((DOCS / 'models/Frieren-with-staff.glb').read_bytes()).decode('ascii')
    staff = base64.b64encode((DOCS / 'models/Staff.glb').read_bytes()).decode('ascii')
    if model not in viewer or staff not in viewer:
        raise ValueError('The offline 3D preview does not contain the downloadable GLB')
    if any('effect' in spell for spell in data['spells']):
        raise ValueError('The website catalog still includes generated spell art')
    if {path.name for path in (DOCS / 'assets/journey').glob('*.png')} != {'banner-dawn.png', 'banner-night.png'}:
        raise ValueError('The website must contain both banners and no other journey PNGs')
    if any((DOCS / 'assets/journey').glob('*.jpg')):
        raise ValueError('The website must not contain Nano-generated journey JPGs')
    print('OK: 149 spell renders, two banners, local links, fonts, 3D preview and both mod downloads')


if __name__ == '__main__':
    main()
