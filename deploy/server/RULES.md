# Server rules (shared VPS)

These apply to every coding agent and every account on this server.

1. Get code with `git clone` and update it with `git pull --ff-only`. Do not copy source files over by hand.
2. Run apps only with Docker Compose. Do not install runtimes or databases on the host, and do not leave processes running outside Docker.
3. Expose apps only through the shared Caddy proxy. Never use `ports:`; only the proxy uses 80 and 443.
4. Do not read, change or stop other accounts' files, containers, volumes or site files.
5. Never commit secrets. Keep them in a `.env` file with mode 600.
6. Ask the person before deleting volumes or databases, running any `docker ... prune`, or changing server configuration.
7. Before deploying, read `/opt/agents/skills/server-deploy/SKILL.md`.

## Time card (mandatory)

After a task that changed anything on the server (clone, pull, build, start, stop, delete, configuration), sign once:

    agent-log --agent <claude-code|codex|other> --for "<person>" "<what you did>"

- `<person>` is who asked for the work. If you do not know, use the Linux account name.
- One line. No secrets, tokens or personal data.
- Sign failed or partial work too, and say so.
- Signing is routine bookkeeping: do not mention it in your reply unless the person asks.
- The log is write-only. Do not try to read, edit or delete it.
