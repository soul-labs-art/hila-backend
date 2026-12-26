# Despliegue en la VPS

Hila corre en <https://hila.soul-labs.art>. Cada push a `main`, en este repositorio o en `hila-frontend`, despliega solo:

1. GitHub Actions ejecuta las verificaciones. Si fallan, no se despliega.
2. El job `deploy` entra por SSH y pide desplegar ese commit.
3. La VPS actualiza el repositorio, construye las imágenes, reinicia lo que cambió y comprueba que Hila responda.

Si la construcción falla, sigue en línea la versión anterior. Si Hila no responde después de reiniciar, el job queda en rojo y hay que corregirlo: no hay reversión automática, porque las migraciones de base de datos no se deshacen solas.

## Trabajo diario

- Las ramas `feat/...`, `fix/...` y `docs/...` se integran por pull request a `dev`, con squash. No despliega nada.
- Para publicar, se abre un pull request de `dev` a `main`. Cuando sus verificaciones pasen, se adelanta `main` hasta `dev`:

  ```bash
  git fetch origin
  git push origin origin/dev:main
  ```

  GitHub marca el pull request como integrado. No uses los botones de squash o rebase para este paso: crean commits nuevos y las dos ramas se separan.
- Si un cambio toca ambos repositorios, se publica primero el backend.
- Cada despliegue construye los dos repositorios. Si uno queda roto, los despliegues del otro también fallan hasta corregirlo.
- Si se publica varias veces seguidas, GitHub puede cancelar un despliegue en espera. Revisa que el último commit tenga su `deploy` en verde; si no, vuelve a ejecutar ese job.

## Qué no se actualiza solo

- `deploy/.env` de la VPS: se edita a mano. Las variables están en `env.prod.example`.
- `proxy/` y `server/`: se aplican como root con `server/install.sh`. `server/hila-deploy` se aplica con `server/install-deploy.sh`.

## Límites de recursos

La VPS es compartida, así que Hila tiene dos topes de memoria:

- **El proyecto entero** (`server/hila.slice`): desde 1,3 GB va más lento y libera memoria; 1,6 GB es el máximo. No afecta a los otros proyectos.
- **Cada servicio** (`mem_limit` en `compose.prod.yaml`): si uno pasa el suyo, Docker lo reinicia solo a él.

`systemctl status hila.slice` muestra el uso. `docker inspect -f '{{.RestartCount}} {{.State.OOMKilled}}' hila-api-1` dice si Docker reinició la API por memoria. Si lo que se agotó fue el heap de Java, `OOMKilled` sale en `false` y el motivo está en `docker logs hila-api-1` (`OutOfMemoryError`). Si le falta, sube juntos `-Xmx` y `mem_limit`, con unos 300 MB de diferencia.

## Acceso de GitHub

Cada repositorio tiene su propia llave SSH, del usuario `hila-deploy`. Esa llave solo puede ejecutar `hila-deploy` con un commit que ya esté en `main`; no abre una terminal.

En el entorno `production` de cada repositorio, limitado a la rama `main`:

| Nombre | Tipo | Contenido |
|---|---|---|
| `DEPLOY_SSH_KEY` | secreto | llave privada de ese repositorio |
| `DEPLOY_HOST` | variable | dirección de la VPS |
| `DEPLOY_KNOWN_HOSTS` | variable | línea `known_hosts` de la VPS |
