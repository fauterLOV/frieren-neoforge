"""UV rectangles in texture pixels for the staff model and its material atlas."""

import json
from pathlib import Path
import subprocess
import sys


SIZE = 360  # size of the supplied UV panel, no resolution inferred from the render
UV = {
    'shaft': (172,69,157,74), 'shaft_side': (40,152,22,157), 'shaft_end': (48,3,89,44),
    'shaft_base': (40,145,50,150), 'shaft_tip': (84,55,94,60), 'shaft_top': (15,48,5,56),
    'gold': (213,91,221,133), 'gold_back': (190,96,220,125), 'arc': (3,263,23,295),
    'gold_end': (227,3,267,43), 'collar': (234,69,242,77), 'foot': (213,90,221,118),
    'upper': (257,125,228,133), 'base': (207,83,199,98), 'setting': (224,51,232,93),
    'gem': (181,180,224,224), 'gem_side': (225,200,232,213),
    'ruby_high': (185,182,222,187), 'ruby_left': (221,183,224,220), 'ruby_right': (192,203,206,216), 'ruby_low': (47,6,52,43),
    'setting_side': (233,233,260,261), 'tip_side': (226,6,265,43), 'ring_inside': (18,264,23,291),
    'upper_tip': (233,233,261,249), 'lower_tip': (234,246,259,261),
    'ring_shadow': (214,96,221,110), 'setting_edge': (193,75,209,114), 'gem_top': (48,3,89,44),
    'spoke': (181,233,187,260), 'wrap': (278,189,306,223), 'wrap_dark': (319,189,350,223),
    'wrap_end': (49,5,87,39), 'ribbon': (281,226,291,307), 'ribbon_dark': (281,227,288,275),
    'ribbon_tip': (285,315,290,335), 'ribbon_edge': (325,226,331,307),
}


if __name__ == '__main__':
    subprocess.run(['node', str(Path(__file__).with_suffix('.js')), *sys.argv[1:]],
                   input=json.dumps(UV), text=True, check=True)

