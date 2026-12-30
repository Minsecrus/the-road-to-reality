"""Check that every reaction in docs/016-substances-and-reactions.md is balanced.

Run:  python scripts/check_reactions.py
Reads table rows of the form  | `id` | `A + 2B -> C` | ...  and exits non-zero on any
unbalanced equation, unknown element, duplicate id, or formula missing from the
substance tables.
"""
import json
import re
import sys
from collections import Counter
from pathlib import Path

REPO = Path(__file__).resolve().parents[1]
DOC = REPO / 'docs' / '016-substances-and-reactions.md'
ELEMENTS = set('H Li B C N O F Na Mg Al Si P S Cl K Ca Ti V Cr Mn Fe Co Ni Cu Zn As Se Br Mo Ag Sn Sb I Ba W '
               'Pt Au Hg Pb Bi U'.split())
TOKEN = re.compile(r'([A-Z][a-z]?)|(\d+)|([()])')


def atoms(formula):
    stack = [Counter()]
    pos = 0
    pending = None  # the group or element a following number multiplies
    while pos < len(formula):
        match = TOKEN.match(formula, pos)
        if not match:
            raise ValueError(f'bad character in {formula!r} at {pos}')
        pos = match.end()
        element, number, paren = match.groups()
        if element:
            if element not in ELEMENTS:
                raise ValueError(f'unknown element {element} in {formula!r}')
            pending = Counter({element: 1})
            stack[-1].update(pending)
        elif number:
            if pending is None:
                raise ValueError(f'dangling number in {formula!r}')
            for key, count in pending.items():
                stack[-1][key] += count * (int(number) - 1)
            pending = None
        elif paren == '(':
            stack.append(Counter())
            pending = None
        else:
            group = stack.pop()
            stack[-1].update(group)
            pending = group
    if len(stack) != 1:
        raise ValueError(f'unbalanced parentheses in {formula!r}')
    return stack[0]


def side(text):
    total = Counter()
    species = []
    for term in text.split(' + '):
        match = re.fullmatch(r'(\d*)(\S+)', term.strip())
        coefficient = int(match.group(1) or 1)
        species.append(match.group(2))
        for element, count in atoms(match.group(2)).items():
            total[element] += coefficient * count
    return total, species


def main():
    text = DOC.read_text(encoding='utf-8')
    known = set(re.findall(r'^\| [a-z_0-9]+ \| (\S+) \|', text, re.MULTILINE))
    rows = re.findall(r'^\| `([a-z_0-9]+)` \| `([^`]+)` \|', text, re.MULTILINE)
    errors = []
    seen = set()
    for name, equation in rows:
        if name in seen:
            errors.append(f'{name}: duplicate id')
        seen.add(name)
        try:
            left_text, right_text = equation.split(' -> ')
            left, left_species = side(left_text)
            right, right_species = side(right_text)
        except (ValueError, AttributeError) as error:
            errors.append(f'{name}: {error}')
            continue
        if left != right:
            diff = {e: right[e] - left[e] for e in set(left) | set(right) if left[e] != right[e]}
            errors.append(f'{name}: unbalanced {equation}  (right - left = {diff})')
        for formula in left_species + right_species:
            if formula not in known:
                errors.append(f'{name}: {formula} is not in the substance tables')
    # Every reaction in the code has a name to show; without one the notebook prints its id.
    code = {name for path in (REPO / 'src/main/java').rglob('*.java')
            for name in re.findall(r'Reaction\.of\("([a-z0-9_]+)"', path.read_text(encoding='utf-8'))}
    for language in ('zh_cn', 'en_us'):
        words = json.loads((REPO / f'src/main/resources/assets/trtr/lang/{language}.json').read_text(encoding='utf-8'))
        errors += [f'{name}: no reaction.trtr.{name} in {language}' for name in sorted(code) if f'reaction.trtr.{name}' not in words]
    for error in errors:
        print('FAIL', error)
    print(f'{len(rows)} reactions, {len(known)} substances, {len(errors)} problems')
    return 1 if errors or not rows else 0


if __name__ == '__main__':
    sys.exit(main())
