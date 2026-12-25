# Documentación del backend

Estos documentos describen el dominio y la implementación del servidor. Si una decisión cambia, actualiza el documento correspondiente en el mismo cambio de código.

- [Contexto y propósito de Hila](CONTEXTO_PROYECTO.md)
- [Requisitos del producto y alcance](REQUISITOS.md)
- [Privacidad, PQR y controles de lanzamiento](PENDIENTES_PRIVACIDAD.md)
- [Flujos y estados](FLUJOS.md)
- [Primer flujo vertical: registro y perfil voluntario](PRIMER_FLUJO_VERTICAL.md)
- [Contrato HTTP completo del MVP y guía de integración](API_CONTRACT.md) · [OpenAPI versionado](../openapi/hila-v1.json)
- [Arquitectura y reglas del backend](ARQUITECTURA_Y_REGLAS.md)
- [Modelo relacional, normalización y roles](MODELO_DATOS.md)

La identidad visual y las reglas de interfaz pertenecen a [hila-frontend](https://github.com/soul-labs-art/hila-frontend/tree/main/docs) y su [sistema visual](https://github.com/soul-labs-art/hila-frontend/blob/main/design-system/MASTER.md).


La entrega actual cubre las 113 operaciones del MVP. El modelo llega a Flyway V12, con preferencias de afinidad independientes de la publicación del perfil. Incluye el catálogo inicial de capacidades, reportes privados y el registro de recordatorios. Consulta la [guía de integración para frontend](ENTREGA_FRONTEND.md).
