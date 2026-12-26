#!/bin/sh
# Install the shared agent rules, the time card and the proxy files. Run as root; safe to re-run.
set -eu
[ "$(id -u)" -eq 0 ] || { echo "run as root" >&2; exit 1; }
src=$(cd "$(dirname "$0")" && pwd)

install -d -m 755 /opt/agents /opt/agents/skills /opt/agents/skills/server-deploy /etc/claude-code
install -m 644 "$src/RULES.md" /opt/agents/RULES.md
install -m 644 "$src/skills/server-deploy/SKILL.md" /opt/agents/skills/server-deploy/SKILL.md
install -m 755 "$src/agent-log" /usr/local/bin/agent-log

# Time card: anyone can append, only root can read, nobody can rewrite without removing +a.
install -d -m 755 /var/log/agents
log=/var/log/agents/activity.log
[ -e "$log" ] || install -m 622 /dev/null "$log"
chattr +a "$log"

install -d -m 755 /opt/proxy
# cp writes in place, so the running container sees changes to mounted files.
cp "$src/../proxy/compose.yaml" "$src/../proxy/Caddyfile" /opt/proxy/
chmod 644 /opt/proxy/compose.yaml /opt/proxy/Caddyfile
# Docker users add their own site. Sticky, without setgid: others cannot replace or edit it.
install -d -m 1775 -g docker /opt/proxy/sites
install -m 644 "$src/../proxy/sites/hila.caddy" /opt/proxy/sites/hila.caddy

# Resource cap of the Hila containers.
install -m 644 "$src/hila.slice" /etc/systemd/system/hila.slice
systemctl daemon-reload

# Links each agent's global location to the single source. Never replaces a real file.
links='
link() {
  mkdir -p "$(dirname "$2")"
  if [ -e "$2" ] || [ -L "$2" ]; then
    case $(readlink "$2" || true) in
      /opt/agents/*) ;;
      *) echo "kept existing $2" >&2; return 0 ;;
    esac
  fi
  ln -sfn "$1" "$2"
}
link /opt/agents/RULES.md "$1/.codex/AGENTS.md"
link /opt/agents/RULES.md "$1/.agents/AGENTS.md"
link /opt/agents/skills/server-deploy "$1/.agents/skills/server-deploy"
link /opt/agents/skills/server-deploy "$1/.claude/skills/server-deploy"
'

# Claude Code reads this one for every account.
sh -c "$links
link /opt/agents/RULES.md /etc/claude-code/CLAUDE.md" sh /etc/skel

# New accounts inherit the links from /etc/skel (done above).
sh -c "$links" sh /root
getent passwd | awk -F: '$3 >= 1000 && $3 < 65000 { print $1, $6 }' | while read -r user home; do
  [ -d "$home" ] || continue
  runuser -u "$user" -- sh -c "$links" sh "$home" || echo "could not link rules for $user" >&2
done
echo "installed"
