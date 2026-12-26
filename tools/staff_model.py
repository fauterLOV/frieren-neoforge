"""Build the Blockbench source and the equivalent flat quads for the staff renderer."""

import argparse
from base64 import b64encode
import json
from math import cos, radians, sin
from pathlib import Path
from uuid import NAMESPACE_URL, uuid5

from staff_texture import UV, SIZE


ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/frieren'
TEXTURE = ASSETS / 'textures/entity/staff.png'
ORIGIN = (0, 0, 0)
SIDES = {'north': (6, 2, 0, 4), 'south': (3, 7, 5, 1), 'east': (7, 6, 4, 5),
         'west': (2, 3, 1, 0), 'up': (2, 6, 7, 3), 'down': (1, 5, 4, 0)}


def identifier(label):
    return str(uuid5(NAMESPACE_URL, 'frieren:staff/' + label))


def rounded(values):
    return [round(value, 6) or 0 for value in values]


def rotate(point, pivot, rotation):
    horizontal, vertical, depth = (coord - base for coord, base in zip(point, pivot))
    pitch, yaw, roll = map(radians, rotation)
    vertical, depth = vertical * cos(pitch) - depth * sin(pitch), depth * cos(pitch) + vertical * sin(pitch)
    horizontal, depth = horizontal * cos(yaw) + depth * sin(yaw), depth * cos(yaw) - horizontal * sin(yaw)
    horizontal, vertical = horizontal * cos(roll) - vertical * sin(roll), horizontal * sin(roll) + vertical * cos(roll)
    return rounded((pivot[0] + horizontal, pivot[1] + vertical, pivot[2] + depth))


def quads(cube):
    low = [coord - cube['inflate'] for coord in cube['from']]
    high = [coord + cube['inflate'] for coord in cube['to']]
    corners = []
    for index in range(8):
        point = [high[axis] if index & (4 >> axis) else low[axis] for axis in range(3)]
        corners.append(rotate(point, cube['origin'], cube['rotation']))
    for side, face in cube['faces'].items():
        if face['texture'] is None or (low[0] == high[0] and side == 'west'):
            continue
        left, top, right, bottom = face['uv']
        pixels = [(left, top), (right, top), (right, bottom), (left, bottom)]
        for index, pixel in reversed(list(zip(SIDES[side], pixels))):
            yield from corners[index]
            yield from pixel


class Staff:
    def __init__(self):
        self.groups = []
        self.outliner = []
        self.elements = []
        self.mesh = dict(texture=SIZE, shaftScale=2.0, body=[], head=[], gem=[])

    def group(self, name, pivot):
        group = dict(name=name, uuid=identifier(name), origin=rounded(pivot), rotation=ORIGIN,
                     export=True, visibility=True, isOpen=True, children=[])
        self.groups.append(group)
        self.outliner.append(dict(uuid=group['uuid'], isOpen=True, children=[]))

    def cube(self, name, center, size, material, end, *, part='head', pivot=None,
             roll=0, yaw=0, pitch=0, inflate=0, edge=None):
        faces = {}
        for side in SIDES:
            if size[0] == 0 and side not in ('east', 'west'):
                faces[side] = dict(uv=[0, 0, 0, 0], texture=None)
                continue
            key = end if side in ('up', 'down') else material
            if size[0] and side in ('east', 'west') and edge:
                key = edge
            if material == 'arc' and side in ('east', 'west'):
                key = 'tip_side' if side == 'east' else 'ring_inside'
                if abs(roll) > 120 and side == 'east':
                    key = 'setting_side'
            if name in ('upper_arc_5', 'lower_arc_5') and side in ('up', 'down'):
                key = 'upper_tip' if roll > 0 else 'lower_tip'
            if name == 'back_joint' and side == 'west':
                key = 'ring_shadow'
            if name in ('left_setting','right_setting') and side in ('west','east'):
                key = 'setting_edge'
            left, top, right, bottom = UV[key]
            if material == 'arc' and side in ('north','south'):
                # Outside of each gold segment catches the key light.
                if side == 'south':
                    left, right = right, left
            if side == 'west' and size[0] == 0:
                left, right = right, left
            faces[side] = dict(uv=[left, top, right, bottom], texture=0)
        cube = dict(name=name, type='cube', uuid=identifier(name), origin=rounded(pivot or center),
                    rotation=[pitch, yaw, roll], inflate=inflate, box_uv=False, autouv=0,
                    visibility=True, export=True, faces=faces)
        cube['from'] = rounded(coord - length / 2 for coord, length in zip(center, size))
        cube['to'] = rounded(coord + length / 2 for coord, length in zip(center, size))
        self.outliner[-1]['children'].append(cube['uuid'])
        self.elements.append(cube)
        self.mesh[part].extend(quads(cube))

    def source(self):
        image = TEXTURE.read_bytes()
        if image[16:24] != SIZE.to_bytes(4, 'big') * 2:
            raise ValueError('Unexpected staff atlas dimensions')
        texture = dict(id='0', uuid=identifier('texture'), name='staff.png', width=SIZE, height=SIZE,
                       uv_width=SIZE, uv_height=SIZE, internal=True,
                       source='data:image/png;base64,' + b64encode(image).decode('ascii'))
        return dict(meta=dict(model_format='free', format_version='5.0', box_uv=False), name='Staff',
                    resolution=dict(width=SIZE, height=SIZE), groups=self.groups, textures=[texture],
                    elements=self.elements, outliner=self.outliner)


# Reference front projection, in pixels. The grip origin and 2.56 block height
# stay fixed so that the pose solver works for both hands and both cameras.
S = 647 / 37.23

def point(x, y, z=0):
    return ((201 - x) / S, (686 - y) / S - 8, z / S)


def build():
    staff = Staff()
    def piece(name, x, y, width, height, depth, tex='gold', *, z=0, angle=0, part='head', edge=None, end='gold_end'):
        staff.cube(name, point(x,y,z), (width/S, height/S, depth/S), tex, end,
                   roll=angle, part=part, edge=edge)

    staff.group('shaft', ORIGIN)
    # The contact shadows are small bands of darker crimson on the same sheet.
    for name, top, bottom, material in [('top_shadow',270,280,'shaft_top'),
            ('crimson_shaft',280,624,'shaft'),('foot_shadow',624,632,'shaft_base'),
            ('foot_shadow_end',632,640,'shaft_tip')]:
        piece(name,201,(top+bottom)/2,16.7,bottom-top,16.7,material,part='body',end='shaft_end',
              edge='shaft_side' if material=='shaft' else material)
    for name, width, top, bottom in [('foot_flare',26,670,686), ('foot_step',21,662,670),
                                     ('foot_neck',16,647,662), ('foot_band',26,639,647)]:
        piece(name,201,(top+bottom)/2,width,bottom-top,width,{'foot_neck':'foot','foot_flare':'base'}.get(name, 'collar'),part='body')
    for name, width, top, bottom in [('lower_collar',26,264,272), ('neck',16.2,242,264),
                                     ('neck_step',25.2,234,242), ('upper_collar',39,225,234)]:
        piece(name,201,(top+bottom)/2,width,bottom-top,min(26,width),{'neck':'gold','upper_collar':'upper'}.get(name,'collar'))

    gem = point(201,140.5)
    staff.group('crescent_head', gem)
    # Different depths at lap joints keep all the exposed faces free of z-fighting.
    piece('back_joint',124.4,141.7,24.8,46.7,26.5,'arc',edge='gold_back')
    for sign, label in [(1,'upper'),(-1,'lower')]:
        for j,(x,y,w,h,d,roll) in enumerate([(133.8,102.5,24.7,44,26.2,26),
               (146.4,85.1,22,20.3,25.8,44),(164.4,74.5,23.5,38.4,26.6,66),
               (201,66,23,48,26.8,90),(238.4,74.3,23.7,36.4,26,113),
               (257.7,87,18.3,22,19.7,135)]):
            piece(f'{label}_arc_{j}',x,140.5+sign*(y-140.5),w,h,d,'arc',angle=sign*roll,edge='gold_back')
    piece('crown',201,51,25,8,21,'collar')
    piece('finial',201,43,15,8,15,'collar')
    staff.group('red_gem', gem)
    piece('ruby',201,140.5,41.8,38,28.4,'gem',edge='gem_side',end='gem_top',part='gem')
    for label,x,material in [('left',176.3,'ruby_left'), ('right',225.7,'ruby_right')]:
        piece('ruby_'+label,x,140.5,7.6,38,26.4,material,edge='ruby_right',end='gem_top',part='gem')
    piece('ruby_top',201,117.6,41.8,7.8,23,'ruby_high',edge='ruby_right',end='gem_top',part='gem')
    piece('ruby_bottom',201,163.4,41.8,7.8,23,'ruby_low',edge='ruby_right',end='gem_top',part='gem')
    for label,sy in [('upper',1),('lower',-1)]:
        piece(label+'_setting',201,140.5-sy*30.8,41,8.6,15.4,'upper')
        piece(label+'_spoke',201,140.5-sy*49,8.45,30,9,'spoke')
        for side,sx in [('left',-1),('right',1)]:
            piece(label+'_'+side+'_claw',201+sx*24.7,140.5-sy*22.8,8,8,15.6,'upper')
    for label,sx in [('left',-1),('right',1)]:
        piece(label+'_setting',201+sx*32.4,140.5,8,38,15,'setting',edge='setting_side')
    piece('left_spoke',150,140.5,30,8,9,'spoke')
    staff.group('ribbons', point(165,207))
    piece('knot',149.8,196.5,14,14,28.7,'wrap',angle=-44,end='wrap_end',edge='wrap_dark')
    piece('wrap_1',136.4,181.3,27.4,39.2,28.1,'wrap',angle=-27,end='wrap_end',edge='wrap_dark')
    piece('wrap_2',164.9,206.5,26.1,33.2,28.6,'wrap_dark',angle=-66,end='wrap_end',edge='wrap')
    # A thin front ribbon and a smaller return fold behind it, both visible edge on.
    for label,x,y,z,w,h,angle,tex in [
            ('long',145.1,249.7,-15.4,15.2,85.2,21,'ribbon'),
            ('notch',126.4,287.9,-24.1,7.2,10.3,21,'ribbon_tip'),
            ('tail',127.2,306,-26.6,6.8,22,21,'ribbon_tip'),
            ('short',157.4,241,-1.2,11.2,63.9,3,'ribbon_dark'),
            ('fold',151.6,280.5,-.2,5.6,25,3,'ribbon_tip')]:
        tilt = 12.4 if label in ('long', 'tail', 'notch') else -2
        # Offset in depth along the cloth, retaining the flat woven silhouette.
        staff.cube(label+'_ribbon',point(x,y,z),(w/S,h/S,(3.85 if label=='long' else (1.55 if label=='tail' else 2.4))/S),
                   tex,'wrap_end',roll=angle,pitch=tilt,edge='ribbon_edge')
    return staff

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true')
    options = parser.parse_args()
    staff = build()
    outputs = {ROOT / 'docs/models/Staff.bbmodel': staff.source(), ASSETS / 'staff/staff.json': staff.mesh}
    for path, data in outputs.items():
        content = json.dumps(data, separators=(',', ':')) + '\n'
        if options.check:
            if not path.is_file() or path.read_text(encoding='utf-8') != content:
                raise SystemExit(f'Outdated: {path}; run python tools/staff_model.py')
        else:
            path.write_bytes(content.encode('utf-8'))
    print(len(staff.elements), 'elements;', {name: len(staff.mesh[name]) // 20 for name in ('body', 'head', 'gem')})


if __name__ == '__main__':
    main()
