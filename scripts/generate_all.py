"""Run every generate_*_data.py in milestone order."""
import runpy
import sys
from pathlib import Path

here = Path(__file__).resolve().parent
sys.path.insert(0, str(here))
# The gallery lists the appearances it finds in everybody's block states, so it comes after the zz scripts that rewrite some.
late = here / 'generate_x_showcase_data.py'
for script in [*sorted(here.glob('generate_m*_data.py')), *(s for s in sorted(here.glob('generate_x_*_data.py')) if s != late), late]:
    runpy.run_path(str(script), run_name='__main__')
