#!/usr/bin/env bash
# Proves that the Play version code only ever rises, whatever way a pull request is merged.
# Usage: tools/check_version_code.sh [base-ref]   (default origin/main; needs the base commit in the local history)
#
# It makes, without touching any branch, the three commits GitHub can make from this checkout's HEAD (squash, merge, and a
# rebase of its last commit), asks Gradle for each one's version code, and compares them with the code of HEAD and with the
# highest code already uploaded to Play. The working tree must be clean; the original HEAD is checked out again at the end.
set -euo pipefail
cd "$(dirname "$0")/.."

BASE_REF="${1:-origin/main}"
LAST_UPLOADED=636 # the bundles of 10 December 2026 (commit count of 7c55030c)

[ -z "$(git status --porcelain --untracked-files=no)" ] || { echo "The working tree is not clean." >&2; exit 2; }
git rev-parse --verify --quiet "$BASE_REF^{commit}" > /dev/null || { echo "No such base: $BASE_REF" >&2; exit 2; }

START="$(git symbolic-ref --quiet --short HEAD || git rev-parse HEAD)"
trap 'git checkout --quiet "$START"' EXIT
export GIT_AUTHOR_NAME=check GIT_AUTHOR_EMAIL=check@invalid GIT_COMMITTER_NAME=check GIT_COMMITTER_EMAIL=check@invalid

HEAD_SHA="$(git rev-parse HEAD)"
BASE_SHA="$(git rev-parse "$BASE_REF")"
TREE="$(git rev-parse 'HEAD^{tree}')"

identity() { # <commit> -> "applicationId versionCode"
  git checkout --quiet --detach "$1"
  ./gradlew --quiet --console=plain :app:printPlayIdentity | sed -n 's/^applicationId=//p; s/^versionCode=//p' | paste -sd' '
}

declare -A commits=(
  [head]="$HEAD_SHA"
  [squash]="$(git commit-tree "$TREE" -p "$BASE_SHA" -m squash)"
  [merge]="$(git commit-tree "$TREE" -p "$BASE_SHA" -p "$HEAD_SHA" -m merge)"
  [rebase]="$(git commit-tree "$TREE" -p "$BASE_SHA" -m rebase)"
)

fail=0
read -r head_id head_code <<< "$(identity "${commits[head]}")"
for kind in head squash merge rebase; do
  read -r id code <<< "$(identity "${commits[$kind]}")"
  echo "$kind: applicationId=$id versionCode=$code (commits in history: $(git rev-list --count "${commits[$kind]}"))"
  [ "$id" = "com.asoc.liftoff" ] || { echo "  wrong application ID"; fail=1; }
  [ "$code" -gt "$LAST_UPLOADED" ] || { echo "  not above the last uploaded code $LAST_UPLOADED"; fail=1; }
  [ "$code" -ge "$head_code" ] || { echo "  LOWER than the branch it was merged from ($head_code)"; fail=1; }
done
# A bundle with any other application ID must be refused.
git checkout --quiet --detach "$HEAD_SHA"
if ./gradlew --quiet --console=plain -Pliftoff.applicationId=com.example.wrong :app:checkPlayIdentity > /dev/null 2>&1; then
  echo "A bundle with the wrong application ID was NOT refused"; fail=1
else
  echo "wrong ID: refused"
fi
exit $fail
