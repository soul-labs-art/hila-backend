---
name: server-deploy
description: Deploy or update an app on this shared server. Clone with git, run with Docker Compose, publish with the shared Caddy proxy. Use for any deploy, domain or publishing task.
---

# Deploying on this server

Replace `<app>` with the app name, `<account>` with the Linux account and `<name>` with the subdomain.

## 1. Get the code

    mkdir -p ~/apps && cd ~/apps
    git clone <repository-url> <app>
    # later updates: git -C ~/apps/<app> pull --ff-only

## 2. Describe it with Compose

Set `name:` so two accounts with the same app never share containers or volumes. Only the public
service joins `edge`, with a unique alias. Databases stay off `edge`. No `ports:`.

    name: <account>-<app>
    services:
      web:
        build: .
        restart: unless-stopped
        networks:
          default:
          edge:
            aliases: [<account>-<app>]
    networks:
      edge:
        external: true

## 3. Start it

    docker compose up -d --build
    docker compose ps
    docker compose logs --tail 50

## 4. Domain

Ask the server owner for a DNS `A` record: `<name>.soul-labs.art` pointing to `95.217.189.4`.
Check it with `getent hosts <name>.soul-labs.art` before continuing.

## 5. Publish it

Create `/opt/proxy/sites/<account>-<app>.caddy` (use the port your app listens on):

    <name>.soul-labs.art {
        reverse_proxy <account>-<app>:80
    }

Then validate and reload:

    docker exec proxy-caddy-1 caddy validate --config /etc/caddy/Caddyfile
    docker exec proxy-caddy-1 caddy reload --config /etc/caddy/Caddyfile

If validation fails, fix or remove your own file: a broken file stops the proxy for everyone on its next restart.

## 6. Check and sign

    curl -I https://<name>.soul-labs.art
    agent-log --agent <your-agent> --for "<person>" "Deployed <app> at <name>.soul-labs.art"
