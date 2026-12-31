"""Check that every reaction in the Java source has a name in both languages.

Run:  python scripts/check_reactions.py
Without a name the notebook and the recipe viewers print the reaction's id. No unit test looks at the language
files; that a reaction conserves atoms is the unit tests' business (ReactionBalanceTest and the *RulesTest classes).
Exits non-zero when a name is missing.
"""
import json
import re
import sys
from pathlib import Path

REPO = Path(__file__).resolve().parents[1]
LANG = REPO / 'src/main/resources/assets/trtr/lang'


def reaction_ids():
    ids = set()
    for path in (REPO / 'src/main/java').rglob('*.java'):
        source = path.read_text(encoding='utf-8')
        ids.update(re.findall(r'\bReaction\.of\("([a-z0-9_]+)"', source))
        if 'Reaction.Builder of(String' in source:  # FluidReactions wraps Reaction.of in its own of(id)
            ids.update(re.findall(r'(?<![.\w])of\("([a-z0-9_]+)"\)', source))
    return ids


def main():
    ids = sorted(reaction_ids())
    errors = []
    for language in ('zh_cn', 'en_us'):
        words = json.loads((LANG / f'{language}.json').read_text(encoding='utf-8'))
        errors += [f'{name}: no reaction.trtr.{name} in {language}' for name in ids if f'reaction.trtr.{name}' not in words]
    for error in errors:
        print('FAIL', error)
    print(f'{len(ids)} reactions, {len(errors)} problems')
    return 1 if errors or not ids else 0


if __name__ == '__main__':
    sys.exit(main())
