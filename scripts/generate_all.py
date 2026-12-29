"""Run every generate_*_data.py in milestone order."""
import runpy
import sys
from pathlib import Path

here = Path(__file__).resolve().parent
sys.path.insert(0, str(here))
for script in sorted(here.glob('generate_m*_data.py')) + sorted(here.glob('generate_x_*_data.py')):
    runpy.run_path(str(script), run_name='__main__')
