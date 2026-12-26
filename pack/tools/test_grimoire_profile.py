"""Offline checks for the separate Dragons + Northern Grimoire profile."""
import json
from pathlib import Path
import re
import tempfile
import unittest
import zipfile

if __package__:
    from . import build_fantasy as builder
else:
    import build_fantasy as builder

G = builder.grimoire


class GrimoireProfileTests(unittest.TestCase):
    def test_lock_changes_are_isolated_and_pinned(self):
        base = G.read_json(builder.PROFILE / 'lock.json')['mods']
        old = {row['id']: row for row in base}
        new = {row['id']: row for row in G.mod_list(base)}
        self.assertEqual(old.keys() - new.keys(), {'frierenvoid', 'irons-lib', 'irons-spellbooks'})
        self.assertEqual(new.keys() - old.keys(), {'spell-engine', 'spell-power'})
        self.assertEqual(len(new) + 2, 165)
        self.assertEqual(len({row['file'].casefold() for row in new.values()}), len(new))
        for mod in ('cloth-config', 'curios', 'playeranimator', 'geckolib'):
            self.assertEqual(old[mod], new[mod])
        for row in new.values():
            self.assertRegex(row['sha512'], '^[a-f0-9]{128}$')

    def test_preserves_all_quest_ids_dependencies_and_rewards(self):
        def graph(chapters):
            return [(ch['filename'], q['key'], q['deps'], q['xp']) for ch in chapters for q in ch['quests']]
        old = graph(G.quests.CHAPTERS)
        data = G.chapters()
        self.assertEqual(graph(data), old)
        self.assertEqual(len(old), 36)
        for original, updated in zip(G.quests.CHAPTERS, data):
            ids = lambda c: re.findall(r'id: "([0-9A-F]{16})"', G.quests.chapter_snbt(c))
            self.assertEqual(ids(original), ids(updated))
        self.assertIn('frieren:flight_scroll', G.quests.chapter_snbt(G.quests.CHAPTERS[0]))

    def test_both_languages_and_journal_use_current_items(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            G.write_quests(root)
            files = sorted(root.rglob('*.snbt'))
            self.assertEqual(len(files), 9)
            for path in files:
                content = path.read_text(encoding='utf-8')
                self.assertNotRegex(content.lower(), r'flight_scroll|frieren:flower_field|irons_spellbooks|свит[ко]|scroll|/frieren staff|ruby_staff|sky_staff|dawn_staff')
            for lang in ('ru_ru', 'en_us'):
                text = (root / 'lang' / (lang + '.snbt')).read_text(encoding='utf-8')
                self.assertEqual(text.count('.quest_desc:'), 36)
                for item in ('frieren:grimoire', 'frieren_magic:grimoire', 'frieren:staff', 'minecraft:cornflower'):
                    self.assertIn(item, text)
            self.assertTrue((G.PROFILE / '02_flower.png').is_file())

    def test_mimic_hunt_accepts_both_mobs_without_requiring_drops(self):
        mob_tag = G.read_json(G.PROFILE / 'mimics.json')
        self.assertEqual(set(mob_tag['values']), {'frieren:coffer_mimic', 'frieren_magic:mimic'})
        task = next(q['task'] for c in G.chapters() for q in c['quests'] if q['key'] == 'mimic')
        self.assertEqual(task, ('kill', 'frieren:coffer_mimic', 1, 'frieren_journey:mimics'))
        output = G.quests.task_snbt(task, 'mimic', '')
        self.assertIn('entityTypeTag: "frieren_journey:mimics"', output)
        self.assertNotIn('folio', output)

    def test_bindings_do_not_compete_for_staff_or_grimoire(self):
        self.assertEqual(G.KEYS['key.frieren_magic.grimoire'], 'g')
        self.assertEqual(G.KEYS['key.frieren.staff_teleport'], 'h')
        for key in ('g', 'h'):
            self.assertEqual(list(G.KEYS.values()).count(key), 1)

    def test_old_jar_renamed_on_disk_still_rejected(self):
        with tempfile.TemporaryDirectory() as temp:
            fake = Path(temp) / 'frieren_magic.jar'
            with zipfile.ZipFile(fake, 'w') as jar:
                jar.writestr('META-INF/neoforge.mods.toml', '[[mods]]\nmodId="frieren"\n')
            with self.assertRaisesRegex(ValueError, 'expected mod ID frieren_magic'):
                G.validate_mod(fake, 'frieren_magic')

    def test_all_page_spells_exist_and_use_new_namespace(self):
        resources = G.ROOT.parent / 'src/magic/resources'
        spells = resources / 'data/frieren_magic/spell'
        self.assertEqual(len(list(spells.glob('*.json'))), 149)
        catalog = (resources / 'frieren_magic_catalog.tsv').read_text(encoding='utf-8').splitlines()
        paid = {row.split('\t')[1] for row in catalog if int(row.split('\t')[7]) > 0}
        self.assertEqual(len(paid), 143)
        folders = resources / 'data/frieren_magic/loot_table/folios'
        self.assertEqual(len(list(folders.glob('*.json'))), 8)
        for path in folders.glob('*.json'):
            entries = G.read_json(path)['pools'][0]['entries']
            ids = set()
            for entry in entries:
                self.assertEqual(entry['name'], 'frieren_magic:folio')
                custom = entry['functions'][0]['components']['minecraft:custom_data']
                ids.add(custom['frieren_magic_spell'])
            self.assertTrue(ids and ids <= paid)
            if path.stem == 'archives':
                self.assertEqual(ids, paid)

    def test_export_only_includes_staged_files(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp) / 'stage'
            root.mkdir()
            (root / 'instance.cfg').write_text(G.NAME, encoding='utf-8')
            checksums = {'instance.cfg': builder.digest(root / 'instance.cfg')}
            (root / 'checksums.json').write_text(json.dumps(checksums), encoding='utf-8')
            (root / 'accounts.json').write_text('{}')
            archive = root.parent / 'export.zip'
            builder.export(root, archive)
            with zipfile.ZipFile(archive) as export:
                self.assertEqual(set(export.namelist()), {'checksums.json', 'instance.cfg'})


if __name__ == '__main__':
    unittest.main()
