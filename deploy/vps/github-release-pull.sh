#!/usr/bin/env bash
set -Eeuo pipefail
umask 077

slug=tinhocquanglong-glitch/website_trac_nghiem
repository=https://github.com/$slug
branch=refs/heads/codex/vps-release-2026-12-24
allowed_actor=${WEBTN_RELEASE_ACTOR:?Set the authorized GitHub account for production pushes}
gh=/usr/local/lib/webtn-github-release/gh
app_root=/var/www/webthitracnghiem
state_dir=/var/lib/webtn-github-release
app=webthitracnghiem.service
converter=webthitracnghiem-document-converter.service

install -d -m 0700 "$state_dir"
exec 9>/run/lock/webthitracnghiem-release.lock
flock -n 9 || exit 0
export GIT_TERMINAL_PROMPT=0

remote_ref() {
    timeout 45 git -c credential.helper= ls-remote --refs --exit-code "$repository.git" "$1"
}

read -r commit remote_branch <<< "$(remote_ref "$branch")"
[[ "$remote_branch" == "$branch" && "$commit" =~ ^[a-f0-9]{40}$ ]]
for marker in deployed rejected; do
    if [[ -f "$state_dir/$marker" && "$(cat "$state_dir/$marker")" == "$commit" ]]; then
        exit 0
    fi
done

stage=$(mktemp -d "$state_dir/stage.XXXXXXXX")
switched=0

health_check() {
    local attempt
    for attempt in {1..45}; do
        if systemctl is-active --quiet "$app" && systemctl is-active --quiet "$converter" &&
            [[ "$(curl -s --max-time 3 -o /dev/null -w '%{http_code}' http://127.0.0.1:8095/login)" == 200 ]]; then
            return 0
        fi
        sleep 2
    done
    return 1
}

finish() {
    local code=$?
    trap - EXIT
    if (( code != 0 && switched )); then
        printf 'Deploy failed for %s. Restoring previous JAR.\n' "$commit" >&2
        if install -m 0755 "$state_dir/backup/app.jar" "$app_root/app.jar.restore" &&
            mv -f "$app_root/app.jar.restore" "$app_root/app.jar" &&
            systemctl restart "$app" && health_check; then
            echo 'Previous JAR restored.'
        else
            echo 'Rollback needs attention. The backup remains in the state directory.' >&2
        fi
        printf '%s\n' "$commit" > "$state_dir/rejected"
    fi
    rm -rf -- "$stage"
    exit "$code"
}
trap finish EXIT
trap 'exit 143' TERM

tag="vps-$commit"
url="$repository/releases/download/$tag"
fetch=(curl --silent --show-error --location --proto '=https' --proto-redir '=https' --connect-timeout 10)
code=$("${fetch[@]}" --max-time 30 --max-filesize 65536 --output "$stage/app.jar.sha256" --write-out '%{http_code}' "$url/app.jar.sha256")
if [[ "$code" == 404 ]]; then exit 0; fi
[[ "$code" == 200 ]]
api="https://api.github.com/repos/$slug/actions/workflows/vps-release.yml/runs?event=push&head_sha=$commit&per_page=10"
"${fetch[@]}" --fail --max-time 30 --max-filesize 524288 -o "$stage/runs.json" "$api"
if ! python3 - "$stage/runs.json" "${branch#refs/heads/}" "$commit" "$allowed_actor" <<'PY'
import json
import sys

path, branch, commit, actor = sys.argv[1:]
with open(path, encoding='utf-8') as source:
    runs = json.load(source)['workflow_runs']
sys.exit(not any(run['event'] == 'push' and run['head_branch'] == branch and run['head_sha'] == commit
                 and run['conclusion'] == 'success' and run['actor']['login'].casefold() == actor.casefold()
                 and run['triggering_actor']['login'].casefold() == actor.casefold() for run in runs))
PY
then
    exit 0
fi
read -r tag_commit remote_tag <<< "$(remote_ref "refs/tags/$tag")"
[[ "$tag_commit" == "$commit" && "$remote_tag" == "refs/tags/$tag" ]]
read -r digest asset extra < "$stage/app.jar.sha256"
[[ "$digest" =~ ^[a-f0-9]{64}$ && "$asset" == app.jar && -z "$extra" ]]
"${fetch[@]}" --fail --max-time 300 --max-filesize 314572800 --output "$stage/app.jar" "$url/app.jar"
[[ "$(sha256sum "$stage/app.jar" | cut -d' ' -f1)" == "$digest" ]]
"${fetch[@]}" --fail --max-time 30 --max-filesize 1048576 --output "$stage/app.jar.attestation.jsonl" "$url/app.jar.attestation.jsonl"
GH_PROMPT_DISABLED=1 "$gh" attestation verify "$stage/app.jar" --bundle "$stage/app.jar.attestation.jsonl" \
    --repo "$slug" --signer-workflow "$slug/.github/workflows/vps-release.yml" \
    --source-ref "$branch" --source-digest "$commit" --deny-self-hosted-runners
python3 -m zipfile -t "$stage/app.jar" >/dev/null

systemctl is-active --quiet "$app"
systemctl is-active --quiet "$converter"
test "$(systemctl show -p PrivateNetwork --value "$converter")" = yes
health_check
install -d -m 0700 "$stage/backup"
cp -p "$app_root/app.jar" "$stage/backup/app.jar"
mysqldump --single-transaction --skip-lock-tables --no-tablespaces --set-gtid-purged=OFF \
    --routines --events --triggers web_tn_v1 | gzip -1 > "$stage/backup/web_tn_v1.sql.gz"
gzip -t "$stage/backup/web_tn_v1.sql.gz"
test -s "$stage/backup/web_tn_v1.sql.gz"

# Recheck the branch after staging so an older build cannot overtake a newer push.
read -r current_commit _ <<< "$(remote_ref "$branch")"
if [[ "$current_commit" != "$commit" ]]; then exit 0; fi
if [[ -e "$state_dir/backup" ]]; then mv "$state_dir/backup" "$stage/old-backup"; fi
mv "$stage/backup" "$state_dir/backup"
install -m 0755 "$stage/app.jar" "$app_root/app.jar.github-next"
switched=1
mv -f "$app_root/app.jar.github-next" "$app_root/app.jar"
systemctl restart "$app"
health_check
response=$(curl -sS --max-time 12 --resolve schoolmanagement.edu.vn:443:127.0.0.1 \
    -o /dev/null -w '%{http_code}' https://schoolmanagement.edu.vn/login)
[[ "$response" == 200 ]]
printf '%s\n' "$commit" > "$stage/deployed"
mv -f "$stage/deployed" "$state_dir/deployed"
switched=0
printf 'Deployed %s (%s).\n' "$commit" "$digest"
