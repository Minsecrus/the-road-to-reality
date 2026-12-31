"""Check that every relative link in docs/ and README.md points to a file that exists.

Run:  python scripts/check_doc_links.py
"""
import re
import sys
from pathlib import Path

REPO = Path(__file__).resolve().parents[1]
LINK = re.compile(r'\]\(([^)#\s]+)(?:#[^)]*)?\)')

broken = []
for page in [REPO / 'README.md', *sorted((REPO / 'docs').rglob('*.md'))]:
    text = re.sub(r'```.*?```', '', page.read_text(encoding='utf-8'), flags=re.S)
    for target in LINK.findall(text):
        if '://' not in target and not (page.parent / target).exists():
            broken.append(f'{page.relative_to(REPO).as_posix()}: {target}')
for line in broken:
    print('BROKEN', line)
print(f'{len(broken)} broken links')
sys.exit(1 if broken else 0)
