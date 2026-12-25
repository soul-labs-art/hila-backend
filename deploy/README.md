# Despliegue en la VPS

Hila corre en <https://hila.soul-labs.art>. Cada push a `main`, en este repositorio o en `hila-frontend`, despliega solo:

1. GitHub Actions ejecuta las verificaciones. Si fallan, no se despliega.
2. El job `deploy` entra por SSH y pide desplegar ese commit.
3. La VPS actualiza el repositorio, construye las imágenes, reinicia lo que cambió y comprueba que Hila responda.

Si la construcción falla, sigue en línea la versión anterior. Si Hila no responde después de reiniciar, el job queda en rojo y hay que corregirlo: no hay reversión automática, porque las migraciones de base de datos no se deshacen solas.

## Trabajo diario

- Las ramas `feat/...`, `fix/...` y `docs/...` se integran por pull request a `dev`. No despliega nada.
- Para publicar, se abre un pull request de `dev` a `main`. Cuando sus verificaciones pasen, se adelanta `main` hasta `dev`:

  ```bash
  git fetch origin
  git push origin origin/dev:main
  ```

  GitHub marca el pull request como integrado. No uses los botones de squash o rebase para este paso: crean commits nuevos y las dos ramas se separan.
- Si un cambio toca ambos repositorios, se publica primero el backend.

## Qué no se actualiza solo

- `deploy/.env` de la VPS: se edita a mano. Las variables están en `env.prod.example`.
- `proxy/` y `server/`: se aplican como root con `server/install.sh`. `server/hila-deploy` se aplica con `server/install-deploy.sh`.

## Acceso de GitHub

Cada repositorio tiene su propia llave SSH, del usuario `hila-deploy`. Esa llave solo puede ejecutar `hila-deploy` con un commit que ya esté en `main`; no abre una terminal.

En el entorno `production` de cada repositorio, limitado a la rama `main`:

| Nombre | Tipo | Contenido |
|---|---|---|
| `DEPLOY_SSH_KEY` | secreto | llave privada de ese repositorio |
| `DEPLOY_HOST` | variable | dirección de la VPS |
| `DEPLOY_KNOWN_HOSTS` | variable | línea `known_hosts` de la VPS |
