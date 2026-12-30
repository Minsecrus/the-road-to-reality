"""The three textures of the cast-iron pot set down as a pan (generate_x_fluids_data.py), taken from the cast iron of
the cast-iron pipe so that both castings look alike: outside, darker inside, worn rim."""
from pathlib import Path

from PIL import Image, ImageEnhance

BLOCK = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/trtr/textures/block'
iron = Image.open(BLOCK / 'fire/cast_iron.png').convert('RGBA')
for name, light in (('side', 1.0), ('inner', 0.72), ('top', 1.3)):
    rgb, alpha = iron.convert('RGB'), iron.getchannel('A')
    out = ImageEnhance.Brightness(rgb).enhance(light).convert('RGBA')
    out.putalpha(alpha)
    out.save(BLOCK / f'cast_iron_pot_{name}.png')
print('Cast-iron pot painted.')
