import importlib.util
from pathlib import Path
import unittest
import math
import json

SPEC = importlib.util.spec_from_file_location('quests', Path(__file__).with_name('gen_ftbquests.py'))
G = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(G)


class QuestTests(unittest.TestCase):
    def setUp(self):
        self.quests = {q['key']: q for c in G.CHAPTERS for q in c['quests']}

    def test_unique_stable_ids(self):
        all_quests = [q for c in G.CHAPTERS for q in c['quests']]
        self.assertEqual(len(all_quests), len(self.quests))
        self.assertEqual(len({G.qid('quest:' + k) for k in self.quests}), len(self.quests))
        self.assertEqual(len(self.quests), 36)

    def test_all_ids_fit_signed_java_long_and_remain_unique(self):
        keys = (['group:' + g[0] for g in G.GROUPS] + ['chapter:' + c['filename'] for c in G.CHAPTERS] +
                ['image:' + c['filename'] for c in G.CHAPTERS] +
                [kind + ':' + q['key'] for q in self.quests.values() for kind in ('quest', 'task', 'reward')])
        ids = [G.qid(k) for k in keys]
        self.assertEqual(len(ids), len(set(ids)))
        for key in keys:
            value = int(G.qid(key), 16)
            self.assertTrue(1 < value <= 0x7FFFFFFFFFFFFFFF)
            if int(G.legacy_qid(key), 16) <= 0x7FFFFFFFFFFFFFFF:
                self.assertEqual(G.qid(key), G.legacy_qid(key))

    def test_graph_has_no_missing_dependencies_or_cycles(self):
        done, active = set(), set()
        def visit(key):
            self.assertIn(key, self.quests)
            self.assertNotIn(key, active)
            if key in done:
                return
            active.add(key)
            for dep in self.quests[key]['deps']:
                visit(dep)
            active.remove(key)
            done.add(key)
        for key in self.quests:
            visit(key)

    def test_no_incentive_to_kill_pet_dragon(self):
        self.assertEqual(self.quests['dragon']['task'], ('check',))
        self.assertNotIn('dragon', self.quests['ride']['deps'])
        self.assertNotIn('mimic', self.quests['frieren']['deps'])

    def test_manual_checks_are_labelled_in_both_languages(self):
        for lang, label in [('ru_ru', 'Ручная отметка'), ('en_us', 'Manual checkmark')]:
            _, _, files = G.lang_files(lang)
            text = '\n'.join(files.values())
            self.assertEqual(text.count(label), sum(q['task'][0] == 'check' for q in self.quests.values()))

    def test_editorial_content_covers_every_quest_and_chapter(self):
        self.assertEqual(set(G.CONTENT['quests']), set(self.quests))
        self.assertEqual(set(G.CONTENT['chapters']), {c['filename'] for c in G.CHAPTERS})
        for chapter in G.CHAPTERS:
            for q in chapter['quests']:
                for lang in ('ru_ru', 'en_us'):
                    paragraphs = G.description(chapter, q, lang)
                    self.assertGreaterEqual(len(q['desc_ru' if lang == 'ru_ru' else 'desc_en']), 3)
                    self.assertIn(str(q['xp']), paragraphs[-1])
                    self.assertTrue(all(isinstance(p, str) for p in paragraphs))

    def test_handbook_contains_stable_ids_and_all_chapters(self):
        book = G.handbook()
        for q in self.quests.values():
            self.assertIn(G.qid('quest:' + q['key']), book)
        for chapter in G.CHAPTERS:
            self.assertIn('(#' + chapter['filename'] + ')', book)
            self.assertIn(chapter['intro']['ru'], book)

    def test_flat_locale_tables_have_all_translations(self):
        for lang in ('ru_ru', 'en_us'):
            text = G.locale_snbt(lang)
            self.assertEqual(text.count('.quest_desc:'), 36)
            self.assertEqual(text.count('.title:'), 36 + 5 + 3)
            self.assertIn('quest.' + G.qid('quest:wake') + '.title:', text)
            self.assertTrue(text.startswith('{\n') and text.endswith('\n}\n'))

    def test_level_tasks_enable_component_matching(self):
        # FTB 2101.1.41 defaults to NONE even when the icon carries a level component.
        for key in ('f2', 'f3'):
            q = self.quests[key]
            task = G.task_snbt(q['task'], key, '')
            self.assertIn('match_components: "fuzzy"', task)
            self.assertIn('"frieren:flower_field_level": ' + str(q['task'][2]), task)

    def test_pack_supplies_survival_staff_recipe(self):
        pack = Path(__file__).parents[1]
        data = pack / 'config/paxi/datapacks/frieren_pack_fixes/data/frieren'
        recipe = json.loads((data / 'recipe/staff.json').read_text(encoding='utf-8'))
        self.assertEqual(recipe['result'], {'id': 'frieren:staff', 'count': 1})
        self.assertEqual({s for row in recipe['pattern'] for s in row} - {' '}, set(recipe['key']))
        self.assertTrue((data / 'advancement/recipes/staff.json').is_file())

    def test_arboria_default_excludes_conflicting_trees_and_unstable_dh(self):
        spec = importlib.util.spec_from_file_location('arboria', Path(__file__).with_name('prepare_arboria.py'))
        module = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(module)
        self.assertIn('distanthorizons', module.EXCLUDED)
        self.assertIn('dynamictrees', module.EXCLUDED)
        self.assertNotIn('dynamic-fps', module.EXCLUDED)

    def test_layout_nodes_fit_and_are_separated(self):
        x0, y0, x1, y1 = G.PAGE_BOUNDS
        for chapter in G.CHAPTERS:
            self.assertEqual(set(G.VISUALS[chapter['filename']]['positions']), {q['key'] for q in chapter['quests']})
            for i, q in enumerate(chapter['quests']):
                self.assertTrue(x0 + .7 * G.LAYOUT_SCALE < q['x'] < x1 - .7 * G.LAYOUT_SCALE, q['key'])
                self.assertTrue(y0 + 2.8 * G.LAYOUT_SCALE < q['y'] < y1 - G.LAYOUT_SCALE, q['key'])
                for other in chapter['quests'][i + 1:]:
                    self.assertGreaterEqual(math.hypot(q['x'] - other['x'], q['y'] - other['y']), 2 * G.LAYOUT_SCALE - 1e-9, (q['key'], other['key']))

    def test_dependency_lines_do_not_pass_through_unrelated_nodes(self):
        for chapter in G.CHAPTERS:
            nodes = {q['key']: q for q in chapter['quests']}
            for q in nodes.values():
                for dependency in q['deps']:
                    if dependency not in nodes:
                        continue
                    start = nodes[dependency]
                    dx, dy = q['x'] - start['x'], q['y'] - start['y']
                    length_sq = dx * dx + dy * dy
                    for other in nodes.values():
                        if other['key'] in {dependency, q['key']}:
                            continue
                        t = max(0, min(1, ((other['x'] - start['x']) * dx + (other['y'] - start['y']) * dy) / length_sq))
                        distance = math.hypot(other['x'] - start['x'] - t * dx, other['y'] - start['y'] - t * dy)
                        self.assertGreater(distance, other['size'] * .5 + .1, (dependency, q['key'], other['key']))

    def test_chapter_art_exists_and_is_behind_interactive_nodes(self):
        pack = Path(__file__).parents[1]
        for chapter in G.CHAPTERS:
            text = G.chapter_snbt(chapter)
            self.assertIn('order: -100', text)
            self.assertIn('position_locked: true', text)
            self.assertTrue((pack / 'resourcepacks/frieren_pack_art/assets/frieren_pack/textures/quest/journal' / (chapter['filename'] + '.png')).is_file())

    def test_page_is_autofocused_using_its_stable_image_id(self):
        for chapter in G.CHAPTERS:
            text = G.chapter_snbt(chapter)
            image_id = G.qid('image:' + chapter['filename'])
            self.assertIn('autofocus_id: "' + image_id + '"', text)
            self.assertIn('id: "' + image_id + '"', text)
            self.assertIn('width: %.3fd' % (14 * G.LAYOUT_SCALE), text)
            self.assertIn('height: %.3fd' % (10 * G.LAYOUT_SCALE), text)

    def test_all_icons_use_native_items_no_drawn_emblems(self):
        for q in self.quests.values():
            self.assertNotIn('ftbquests:custom_icon', G.quest_snbt(q))
            self.assertNotIn('/icons/', G.quest_snbt(q))
            self.assertIn('id: "' + q['icon'] + '"', G.quest_snbt(q))

    def test_companion_and_basic_magic_are_not_gated_by_summon_book(self):
        self.assertEqual(self.quests['frieren']['deps'], [])
        self.assertIn('сама появляется', ' '.join(self.quests['frieren']['desc_ru']))
        for key in ('staff', 'fly'):
            self.assertNotIn('grim', self.quests[key]['deps'])
        self.assertNotIn('boss', self.quests['twilight']['deps'])

    def test_native_description_images_and_recipe_widgets(self):
        for lang in ('ru_ru', 'en_us'):
            for chapter in G.CHAPTERS:
                blocks = [json.loads(p) for p in G.media_lines(chapter, chapter['quests'][0], lang) if p.startswith('{')]
                self.assertTrue(any(b.get('ftb:custom') == 'image' for b in blocks))
                for quest in chapter['quests']:
                    if quest['task'][0] in ('item', 'item_lvl'):
                        item = next(json.loads(p) for p in G.media_lines(chapter, quest, lang) if p.startswith('{'))
                        if item['ftb:custom'] == 'image':
                            item = [json.loads(p) for p in G.media_lines(chapter, quest, lang) if p.startswith('{')][-1]
                        self.assertEqual(item['stack']['id'], quest['task'][1])

    def test_coordinate_output_does_not_round_away_layout_precision(self):
        for q in self.quests.values():
            text = G.quest_snbt(q)
            for axis in ('x', 'y'):
                self.assertIn('%s: %.3fd' % (axis, q[axis]), text)

    def test_ftb_teams_is_a_single_pinned_dependency(self):
        manifest = json.loads(Path(__file__).parents[1].joinpath('mods.json').read_text(encoding='utf-8'))
        teams = [m for m in manifest['mods'] if m['id'] == 'ftb-teams']
        self.assertEqual(len(teams), 1)
        self.assertEqual(teams[0]['version'], '2101.1.12')
        self.assertTrue(teams[0]['sha512'])
        for lang in ('ru_ru', 'en_us'):
            self.assertIn('FTB Teams', '\n'.join(G.description(G.CHAPTERS[0], self.quests['wake'], lang)))

    def test_short_fantasy_prose_and_separate_detection(self):
        for chapter in G.CHAPTERS:
            for q in chapter['quests']:
                for lang in ('ru', 'en'):
                    prose = q['desc_' + lang]
                    self.assertEqual(len(prose), 3)
                    self.assertLess(sum(map(len, prose)), 850, q['key'])
                    self.assertNotIn('/frieren', ' '.join(prose))
                    self.assertNotIn('компонент', ' '.join(prose))


if __name__ == '__main__':
    unittest.main()
