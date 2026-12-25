#!/bin/sh
# Allow GitHub Actions to deploy Hila, and nothing else. Run as root; safe to re-run.
# Usage: install-deploy.sh <backend-key.pub> <frontend-key.pub>
set -eu
[ "$(id -u)" -eq 0 ] || { echo "run as root" >&2; exit 1; }
[ "$#" -eq 2 ] || { echo "usage: install-deploy.sh <backend-key.pub> <frontend-key.pub>" >&2; exit 2; }
src=$(cd "$(dirname "$0")" && pwd)
user=hila-deploy
home=/var/lib/hila-deploy
ssh-keygen -l -f "$1" >/dev/null
ssh-keygen -l -f "$2" >/dev/null

install -m 755 "$src/hila-deploy" /usr/local/sbin/hila-deploy

# "*" means no password can ever match, so only the keys below work.
id "$user" >/dev/null 2>&1 || useradd --system --home-dir "$home" --shell /bin/sh --password '*' "$user"

# Root owns the key file, so the account cannot change its own limits.
install -d -m 755 "$home" "$home/.ssh"
keys=$(mktemp)
sudoers=$(mktemp)
trap 'rm -f "$keys" "$sudoers"' EXIT
entry() {
  printf 'restrict,command="sudo -n /usr/local/sbin/hila-deploy %s \\"$SSH_ORIGINAL_COMMAND\\"" %s\n' "$1" "$(head -n 1 "$2")"
}
{ entry backend "$1"; entry frontend "$2"; } >"$keys"
install -m 644 "$keys" "$home/.ssh/authorized_keys"

echo "$user ALL=(root) NOPASSWD: /usr/local/sbin/hila-deploy" >"$sudoers"
visudo -cqf "$sudoers"
install -m 440 "$sudoers" /etc/sudoers.d/hila-deploy
echo "installed"
