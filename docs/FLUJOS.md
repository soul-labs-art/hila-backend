# Flujos del MVP

## Persona voluntaria

```mermaid
sequenceDiagram
  actor V as Voluntario adulto
  participant S as Hila
  participant O as Organización
  V->>S: Crea cuenta independiente
  S-->>V: Verifica correo y registra consentimiento
  V->>S: Completa perfil, horario, zonas y capacidades
  V->>S: Consulta catálogo público
  S-->>V: Muestra necesidades y compatibilidad explicable
  V->>S: Se postula a una necesidad
  S->>O: Notifica nueva postulación
  O->>S: Acepta o rechaza
  S-->>V: Notifica decisión
  V->>S: Confirma el compromiso aceptado
  S->>S: Comprueba cupos y confirma en una transacción
  O->>S: Registra participación, horas y resultado
  S-->>V: Notifica cierre y solicita feedback privado
```

Una cuenta voluntaria puede existir antes de que haya organizaciones o actividades. En un catálogo vacío se explica cómo completar el perfil y se ofrece activar avisos de nuevas oportunidades. No se crean causas de muestra que puedan confundirse con necesidades reales.

## Organización formal o colectivo

```mermaid
sequenceDiagram
  actor R as Representante
  participant S as Hila
  actor A as Administrador
  R->>S: Crea cuenta personal
  R->>S: Registra organización o colectivo y solicita revisión
  S->>A: Añade solicitud a la bandeja de revisión
  A->>S: Aprueba, rechaza o pide información
  S-->>R: Comunica la decisión y su motivo
  R->>S: Crea una causa y una necesidad estructurada
  S->>S: Valida requisitos, fecha, cupos y condiciones
  S-->>R: Publica la necesidad tras confirmación
```

La formalidad jurídica no es requisito universal del piloto: un colectivo comunitario sin NIT puede describir trayectoria, actividades y referencias de contexto para revisión manual. La organización controla qué publica y puede incorporar representantes a su equipo. La verificación acredita la idoneidad para publicar dentro del piloto, no constituye certificación legal del colectivo.

## Estados y excepciones

- Si no hay organizaciones aprobadas, voluntarios se registran y preparan perfil; no pueden postularse hasta existir una necesidad publicada.
- Si se agotan cupos mientras otra postulación está abierta, la confirmación vuelve a comprobar cupos en base de datos y actualiza la postulación dentro de una transacción.
- Rechazar o retirar antes de confirmar no crea actividad cumplida. Cancelar después de confirmar queda en historial con actor, fecha y motivo opcional.
- Una actividad con compromisos confirmados, asistencia o inasistencia registrada conserva su horario, modalidad y territorio.
- Una organización puede cerrar la necesidad como cumplida, parcial o no cumplida y asociar resumen y evidencia privada.
- La organización puede verificar horas/participación; una muestra podrá revisarla el equipo del piloto, pero el sistema deja claro quién hizo la verificación.
- El feedback es privado para el autor, coordinación autorizada y administración; no se publica como estrellas ni ranking.


## Perfil básico y publicación voluntaria

Después de verificar correo e iniciar sesión, la cuenta elige completar su perfil voluntario, registrar una organización o realizar ambas acciones. Los perfiles se guardan privados y admiten edición, avatar/logotipo y portada. La persona previsualiza qué información será pública y decide publicar u ocultar. La organización espera aprobación antes de publicar; ante `MORE_INFO` puede completar contexto y reenviar la solicitud. Las vistas públicas no muestran datos privados y las imágenes respetan el mismo control de visibilidad.

## Configuración modular del perfil

Después de guardar Sobre mí, la persona puede recorrer Mis causas, Mis habilidades, Mis recursos, Mi disponibilidad y Mis preferencias. Cada sección guarda por separado y permite volver directamente. Las horas exactas se despliegan desde la matriz semanal. El último paso ofrece abrir Para ti. La organización puede clasificar el borrador con causa social, tipo y frecuencia para mejorar las recomendaciones.

## Privacidad y atención

En Privacidad y avisos se revisan las organizaciones afectadas antes de confirmar con contraseña. La baja es transaccional. La PQR se radica desde la web, se gestiona en administración y se consulta por el último enlace del correo. Ver [casos y excepciones](PENDIENTES_PRIVACIDAD.md).

## Árbol de aportes

En Mi cuenta, la persona elige un guayacán amarillo o rosado. Tras la verificación de una asistencia completada, el siguiente acceso muestra el total actualizado. Desde Mi perfil o la participación verificada puede volver al árbol.
