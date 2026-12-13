"""Crop actual Minecraft walking frames; no interpolated movement."""
from pathlib import Path
import sys

from PIL import Image, ImageDraw, ImageFont


def capture(run):
    frames = []
    for index in range(1, 81):
        with Image.open(Path(run) / 'screenshots' / f'step-{index}.png') as frame:
            x, y = frame.width // 2, frame.height // 2
            frames.append(frame.crop((x-120, y-150, x+120, y+150)).convert('RGB'))
    return frames


def render(output, captures):
    font = ImageFont.truetype('segoeuib.ttf', 20)
    frames = []
    for pair in zip(*captures):
        canvas = Image.new('RGB', (968, 648), '#192132')
        draw = ImageDraw.Draw(canvas)
        for i, (name, frame) in enumerate(zip(['FA+Player  /  EMF', 'Fresh Player Port'], pair)):
            canvas.paste(frame.resize((480, 600), Image.Resampling.NEAREST), (i*488, 48))
            draw.text((i*488+240, 23), name, font=font, fill='#f3f5ff', anchor='mm')
        frames.append(canvas)
    # Use one palette across the whole shot to avoid colour flicker.
    sample = Image.new('RGB', (968, 648*10))
    for i, frame in enumerate(frames[::8]):
        sample.paste(frame, (0, 648*i))
    palette = sample.quantize(256)
    indexed = [frame.quantize(palette=palette, dither=Image.Dither.NONE) for frame in frames]
    indexed[0].save(output, save_all=True, append_images=indexed[1:], duration=50, loop=0, optimize=False)
    with Image.open(output) as gif:
        print(output, gif.n_frames, 'frames')
        if gif.n_frames < 40:
            raise ValueError('Insufficient movement in walking preview')


if __name__ == '__main__':
    _, emf, fresh, output = sys.argv
    render(output, [capture(emf), capture(fresh)])
