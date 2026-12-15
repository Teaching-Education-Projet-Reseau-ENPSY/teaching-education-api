#!/usr/bin/env bash
# Ouvre une pull request vers main pour les branches de membre (m1/…, m2/…, m10/…).
#
#   ouvrir-pr.sh <branche>   cette branche seulement (push d'un membre)
#   ouvrir-pr.sh             toutes les branches de membre (rattrapage)
#
# Une branche est ignorée si :
#   - elle a déjà une PR ouverte (GitHub y ajoute seul les nouveaux commits) ;
#   - son dernier commit a déjà été proposé dans une PR fusionnée ou fermée ;
#   - elle n'apporte aucun changement par rapport à main.
#
# Variables : GH_TOKEN, GITHUB_REPOSITORY.
set -euo pipefail

DEPOT="${GITHUB_REPOSITORY:?}"
PROPRIETAIRE="${DEPOT%%/*}"
MOTIF='^m[0-9]+/.+'
echecs=0

encoder() { jq -rn --arg v "$1" '$v|@uri'; }

traiter() {
  local branche="$1" sha prs comparaison membre titre corps url
  if [[ ! "$branche" =~ $MOTIF ]]; then
    echo "$branche : pas une branche de membre, ignorée."
    return 0
  fi

  sha=$(gh api "repos/$DEPOT/commits/$(encoder "$branche")" --jq .sha) || return 1
  prs=$(gh api "repos/$DEPOT/pulls?state=all&per_page=100&head=$(encoder "$PROPRIETAIRE:$branche")") || return 1
  if jq -e 'any(.[]; .state == "open" and .base.ref == "main")' <<<"$prs" >/dev/null; then
    echo "$branche : une PR est déjà ouverte."
    return 0
  fi
  if jq -e --arg sha "$sha" 'any(.[]; .head.sha == $sha)' <<<"$prs" >/dev/null; then
    echo "$branche : ce commit a déjà été proposé (PR fusionnée ou fermée)."
    return 0
  fi

  comparaison=$(gh api "repos/$DEPOT/compare/main...$(encoder "$branche")") || return 1
  if jq -e '(.files | length) == 0' <<<"$comparaison" >/dev/null; then
    echo "$branche : aucun changement par rapport à main."
    return 0
  fi

  # Un seul commit : son titre. Plusieurs : « M6 : nom de la branche ».
  membre=$(cut -d/ -f1 <<<"$branche" | tr '[:lower:]' '[:upper:]')
  titre=$(jq -r '[.commits[] | select((.parents | length) < 2) | .commit.message | split("\n")[0]]
                 | if length == 1 then .[0] else "" end' <<<"$comparaison")
  [[ -n "$titre" ]] || titre="$membre : $(cut -d/ -f2- <<<"$branche" | sed 's/[_-]/ /g; s/^ *//; s/ *$//')"
  corps=$(jq -r --arg b "$branche" '
    "PR ouverte automatiquement après un push sur `\($b)`.\n\n" +
    "Commits (\(.ahead_by)) :\n\n" +
    ([.commits[-30:][] | "    \(.sha[0:7]) \(.commit.author.name) : \(.commit.message | split("\n")[0])"] | join("\n")) +
    "\n\n" +
    (if .behind_by > 0 then "La branche a \(.behind_by) commit(s) de retard sur `main`.\n\n" else "" end) +
    "Relecture et approbation : M1."' <<<"$comparaison")

  url=$(gh pr create --repo "$DEPOT" --base main --head "$branche" --title "$titre" --body-file - <<<"$corps") || {
    echo "::error::$branche : PR non créée. Vérifiez le réglage « Allow GitHub Actions to create and approve pull requests » (organisation puis dépôt, Settings > Actions > General)."
    return 1
  }
  echo "$branche : PR ouverte, $url"

  # Une PR ouverte par GitHub Actions ne démarre pas la CI toute seule : on la lance ici.
  # Les push suivants du membre la déclenchent normalement.
  if ! gh workflow run ci.yml --repo "$DEPOT" --ref "$branche"; then
    echo "::warning::$branche : CI non lancée (branche en retard sur main). Dans la PR, cliquez sur « Approve workflows to run »."
  fi
}

if [[ $# -ge 1 ]]; then
  branches=("$1")
else
  liste=$(gh api --paginate "repos/$DEPOT/branches?per_page=100" --jq '.[].name')
  mapfile -t branches < <(grep -E "$MOTIF" <<<"$liste" || true)
fi

for b in "${branches[@]}"; do
  traiter "$b" || { echo "::error::$b : échec."; echecs=$((echecs + 1)); }
done
exit $((echecs > 0))
