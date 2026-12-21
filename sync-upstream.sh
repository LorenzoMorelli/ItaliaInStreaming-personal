#!/usr/bin/env bash
# Aggiorna il fork con il master di DieGon7771 tenendo le nostre modifiche.
#   upstream/master -> branch "diegon" (copia esatta del master di DieGon)
#   master          -> le nostre modifiche, ribasate sopra "diegon"
# Il push su master fa partire il build (GitHub Actions).
set -euo pipefail
cd "$(dirname "$0")"

if [ -n "$(git status --porcelain)" ]; then
    echo "Ci sono modifiche non committate: committale o mettile da parte prima." >&2
    exit 1
fi

git fetch upstream
git fetch origin

# Copia del master di DieGon, solo avanti veloce
git push origin upstream/master:refs/heads/diegon
git branch -f diegon upstream/master

git switch master
if ! git rebase upstream/master; then
    echo
    echo "Conflitto durante il rebase. Risolvi i file indicati, poi:"
    echo "  git add <file> && git rebase --continue"
    echo "  git push --force-with-lease origin master"
    echo "Per annullare: git rebase --abort"
    exit 1
fi

git push --force-with-lease origin master
echo "Fatto: master ribasato su $(git rev-parse --short upstream/master) e pubblicato."
