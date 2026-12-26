"""Regenerate the static GLB and GitHub STL previews: Python 3 + numpy."""
from pathlib import Path
from base64 import b64encode
import json
import struct
from zipfile import ZipFile
from argparse import ArgumentParser
import numpy as np

HERE = Path(__file__).resolve().parent
ASSETS = HERE.parents[1] / 'src/main/resources/assets/frieren'
TEX = [ASSETS / 'textures/entity/frieren_travel.png', ASSETS / 'textures/entity/staff.png',
       ASSETS / 'textures/block/travel_case.png']
model = json.loads((HERE / 'Frieren.bbmodel').read_text(encoding='utf8'))
staff = json.loads((ASSETS / 'staff/staff.json').read_text(encoding='utf8'))
groups = {g['uuid']: g for g in model['groups']}
cubes = {c['uuid']: c for c in model['elements']}
scale = .78 / 16


def rotate(degrees):
    x, y, z = np.radians(degrees)
    a, b, c = np.cos([x, y, z])
    d, e, f = np.sin([x, y, z])
    return (np.array([[c, -f, 0], [f, c, 0], [0, 0, 1]]) @
            np.array([[b, 0, e], [0, 1, 0], [-e, 0, b]]) @
            np.array([[1, 0, 0], [0, a, -d], [0, d, a]]))


def arm(p):
    pivot = np.array([5, 21.5, 0])
    return (p - pivot) @ rotate([29, 0, 15]).T + pivot


def carrying(p):
    pivot = np.array([-5, 21.5, 0])
    return (p - pivot) @ rotate([4, 0, -10]).T + pivot


def suitcase(pack):
    # Bundles To Briefcases 0.5, Schmonda (CC BY 4.0). Use its actual handle and UVs.
    with ZipFile(pack) as z:
        elements = json.loads(z.read('assets/minecraft/models/item/briefcase.json'))['elements']
    sides = {'north': [6, 2, 0, 4], 'south': [3, 7, 5, 1],
             'east': [7, 6, 4, 5], 'west': [2, 3, 1, 0],
             'up': [2, 6, 7, 3], 'down': [1, 5, 4, 0]}
    grip = carrying([-5.5, 12.05, 0]) * scale
    for cube in elements:
        bits = np.array([[i >> 2, i >> 1 & 1, i & 1] for i in range(8)])
        corners = np.where(bits, cube['to'], cube['from'])
        corners = (corners - [8, 11.6, 8]) @ rotate([0, 78, 0]).T * (.9 * scale) + grip
        for side, face in cube['faces'].items():
            u, v, r, b = face['uv']
            if u == r or v == b or (cube['name'] == 'Handle' and side == 'south'):
                continue
            uv = np.array([[u, v], [r, v], [r, b], [u, b]]) / 16
            yield 'case_' + cube['name'], 2, corners[sides[side][::-1]], uv[::-1]


def character(branches, parents=()):
    for node in branches:
        if isinstance(node, dict):
            yield from character(node['children'], (groups[node['uuid']], *parents))
            continue
        cube = cubes[node]
        low = np.array(cube['from']) - cube['inflate']
        high = np.array(cube['to']) + cube['inflate']
        bits = np.array([[i >> 2, i >> 1 & 1, i & 1] for i in range(8)])
        corners = np.where(bits, high, low)
        for group in (cube, *parents):
            if group['name'] == 'right_arm':
                corners = arm(corners)
            elif group['name'] == 'left_arm':
                corners = carrying(corners)
            else:
                origin = group['origin']
                corners = (corners - origin) @ rotate(group['rotation']).T + origin
        faces = {'north': [6, 2, 0, 4], 'south': [3, 7, 5, 1],
                 'east': [7, 6, 4, 5], 'west': [2, 3, 1, 0],
                 'up': [2, 6, 7, 3], 'down': [1, 5, 4, 0]}
        for side, indices in faces.items():
            if cube['name'].endswith('_ear_flat') and side != 'north':
                continue  # doubleSided material: only one polygon per ear
            u, v, r, b = cube['faces'][side]['uv']
            if u == r or v == b:
                continue
            uv = np.array([[u, v], [r, v], [r, b], [u, b]]) / [128, 64]
            yield cube['name'], 0, corners[indices[::-1]] * scale, uv[::-1]


def rod(held, floor=0.):
    arrays = {k: np.array(staff[k], dtype=float).reshape(-1, 4, 5) for k in ('body', 'head', 'gem')}
    ys = np.concatenate([a[:, :, 1] for a in arrays.values()])
    factor = 2.56 * .85 / np.ptp(ys)
    arrays['body'][:, :, [0, 2]] *= staff.get('shaftScale', 1.) * .5
    if held:
        rotation = rotate([0, -5, -12])
        axis = rotation[:, 1]
        hand = arm([5.5, 13, 0]) * scale
        # Slide along the shaft, keeping the hand on its centreline.
        tip = arrays['body'][:, :, :3] * factor
        bottom = (tip @ rotation[1]).min() + hand[1]
        origin = hand + axis * ((floor - bottom) / axis[1])
    for part, quads in arrays.items():
        for q in quads:
            p = q[:, :3] * factor
            if held:
                p = p @ rotation.T + origin
            yield 'staff_' + part, 1, p, q[:, 3:] / staff['texture']


def export(name, quads):
    chunks, views, accessors, meshes, materials, images, triangles = bytearray(), [], [], [], [], [], []

    def view(data):
        views.append(dict(buffer=0, byteOffset=len(chunks), byteLength=len(data)))
        chunks.extend(data)
        chunks.extend(b'\0' * (-len(chunks) % 4))
        return len(views) - 1

    def attribute(values, bounds=False):
        arr = np.asarray(values, dtype='<f4')
        assert np.isfinite(arr).all()
        a = dict(bufferView=view(arr.tobytes()), componentType=5126, count=len(arr), type=f'VEC{arr.shape[1]}')
        if bounds:
            a.update(min=arr.min(axis=0).tolist(), max=arr.max(axis=0).tolist())
        accessors.append(a)
        return len(accessors) - 1

    parts = {}
    for label, tex, xyz, uv in quads:
        pos, normals, coords = parts.setdefault((label, tex), ([], [], []))
        xyz = xyz * [-1, 1, -1]  # Blockbench north faces the glTF viewer.
        for idx in ([0, 1, 2], [0, 2, 3]):
            tri = xyz[idx]
            n = np.cross(tri[1] - tri[0], tri[2] - tri[0])
            if np.linalg.norm(n) < 1e-12:
                continue
            n /= np.linalg.norm(n)
            pos.extend(tri)
            normals.extend([n] * 3)
            coords.extend(uv[idx])
            triangles.append((n, tri))
    used = sorted({tex for _, tex in parts})
    for tex in used:
        images.append(dict(bufferView=view(TEX[tex].read_bytes()), mimeType='image/png'))
        materials.append(dict(name=TEX[tex].stem, doubleSided=True, alphaMode='MASK',
            pbrMetallicRoughness=dict(baseColorTexture=dict(index=used.index(tex)), metallicFactor=0, roughnessFactor=.88)))
    for (label, tex), (pos, normals, coords) in parts.items():
        attrs = dict(POSITION=attribute(pos, True), NORMAL=attribute(normals), TEXCOORD_0=attribute(coords))
        meshes.append(dict(name=label, primitives=[dict(attributes=attrs, material=used.index(tex))]))
    scene = dict(asset=dict(version='2.0', generator='Frieren preview export'), scene=0,
                 scenes=[dict(nodes=list(range(len(meshes))))], meshes=meshes,
                 nodes=[dict(mesh=i, name=m['name']) for i, m in enumerate(meshes)],
                 samplers=[dict(magFilter=9728, minFilter=9728, wrapS=33071, wrapT=33071)],
                 textures=[dict(source=i, sampler=0) for i in range(len(used))], images=images,
                 materials=materials, accessors=accessors, bufferViews=views, buffers=[dict(byteLength=len(chunks))])
    text = json.dumps(scene, separators=(',', ':')).encode()
    text += b' ' * (-len(text) % 4)
    with (HERE / f'{name}.glb').open('wb') as f:
        f.write(struct.pack('<4sIII4s', b'glTF', 2, 28 + len(text) + len(chunks), len(text), b'JSON'))
        f.write(text + struct.pack('<I4s', len(chunks), b'BIN\0') + chunks)
    # GitHub's native viewer uses Z up and does not read textures.
    with (HERE / f'{name}.stl').open('wb') as f:
        f.write(struct.pack('<80sI', b'Frieren - preview only', len(triangles)))
        for n, tri in triangles:
            values = np.vstack([n, tri * 100])[:, [0, 2, 1]] * [1, -1, 1]
            f.write(struct.pack('<12fH', *values.flatten(), 0))
    print(name, len(triangles), 'triangles')


if __name__ == '__main__':
    parser = ArgumentParser()
    parser.add_argument('pack', type=Path, help='Original Briefcase_Bundle_backport.zip')
    args = parser.parse_args()
    figure = list(character(model['outliner']))
    floor = min(p[:, 1].min() for _, _, p, _ in figure)
    held = list(rod(True, floor))
    assert np.isclose(min(p[:, 1].min() for _, _, p, _ in held), floor)
    case = list(suitcase(args.pack))
    assert min(p[:, 1].min() for _, _, p, _ in case) > floor, 'Case must clear the ground'
    export('Frieren-with-staff', figure + held + case)
    export('Staff', rod(False))
    template = (HERE / 'viewer.html').read_text(encoding='utf8')
    data = b64encode((HERE / 'Frieren-with-staff.glb').read_bytes()).decode('ascii')
    standalone = b64encode((HERE / 'Staff.glb').read_bytes()).decode('ascii')
    (HERE / 'Frieren-3D.html').write_text(template.replace('__GLB__', data).replace('__STAFF_GLB__', standalone), encoding='utf8')
