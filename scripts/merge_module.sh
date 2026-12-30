#!/bin/sh
# Merge a module branch into the current branch. Generated files (lang, shared tags) are
# taken from the incoming side on conflict and then rebuilt by running every generator.
branch="$1"
git merge --no-ff --no-commit "$branch" >/dev/null 2>&1
python scripts/merge_eol.py   # files that differ only by line endings are no conflict
conflicts=$(git diff --name-only --diff-filter=U)
for f in $conflicts; do
  case "$f" in
    src/main/resources/assets/trtr/lang/*|src/main/resources/data/*/tags/*) git checkout --theirs -- "$f" && git add -- "$f" ;;
    *) echo "MANUAL CONFLICT: $f" ;;
  esac
done
(cd scripts && PYTHONIOENCODING=utf-8 python generate_all.py >/dev/null)
git add -A src/main/resources
git diff --name-only --diff-filter=U
