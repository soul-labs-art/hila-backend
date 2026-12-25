# Modelo de datos de Hila

PostgreSQL es la fuente de verdad. Las claves primarias son UUID; fechas y horas se guardan como `timestamptz`, y las actividades usan la zona `America/Bogota`. Flyway es el único dueño de los cambios de esquema; Hibernate queda en `validate`.

## Inventario actual: 32 tablas

La primera versión tenía 27 tablas de dominio y el conteo de 28 incluía `flyway_schema_history`, tabla técnica de migraciones. La revisión agregó `roles` y `user_roles`, y retiró dos tablas 1:1 cuyo único registro dependía de otra entidad: `assignments` se integró a `applications` y el cierre único de una necesidad pasó a `needs`. Hasta V2 el modelo tenía **27 tablas de aplicación más 1 técnica de Flyway: 28 en total**. V3 incorpora `profile_images` e `identity_rate_limits`, además de las dos tablas técnicas de Spring Session JDBC: el modelo actual tiene **29 tablas de aplicación y 3 técnicas: 32 en total**.

| Grupo | Tablas | Cantidad |
|---|---|---:|
| Identidad y acceso | `users`, `roles`, `user_roles`, `consents`, `account_tokens`, `identity_rate_limits` | 6 |
| Capacidades y territorio | `volunteer_profiles`, `skills`, `volunteer_skills`, `volunteer_availability`, `territories`, `volunteer_service_areas`, `resources`, `volunteer_resources` | 8 |
| Organizaciones | `organizations`, `organization_memberships`, `organization_verifications` | 3 |
| Causas y necesidades | `causes`, `needs`, `need_skills`, `need_resources` | 4 |
| Participación y cierre | `applications`, `participation_records`, `evidence_files`, `feedback` | 4 |
| Operación | `notifications`, `email_outbox`, `audit_events`, `profile_images` | 4 |
| **Total de aplicación** |  | **29** |
| Técnicas | `spring_session`, `spring_session_attributes`, `flyway_schema_history` | 3 |
| **Total de tablas** |  | **32** |

Las tablas de cruce evitan repetir datos cuando una persona tiene varias habilidades o territorios, y una necesidad admite varias habilidades o recursos. `causes` agrupa varias necesidades; `organization_verifications` conserva el historial de revisión; consentimiento, tokens y auditoría guardan información con ciclos de vida distintos. No se creó un catálogo para cada estado: los estados del flujo usan códigos acotados con restricciones `CHECK`.

Para simplificar el MVP, la postulación también lleva el estado del compromiso. El resultado único de cierre queda en `needs`, porque depende de esa necesidad y no tiene un ciclo independiente. `participation_records` se mantiene aparte porque registra horas y verificación por persona. Las notificaciones por correo quedan en `email_outbox` para reintentar entregas fallidas.

## Roles administrados en la base

`roles` guarda código, nombre, ámbito y estado activo. La migración siembra `USER` y `ADMIN` en ámbito `PLATFORM`, y `ORG_OWNER` y `ORG_COORDINATOR` en ámbito `ORGANIZATION`.

- `user_roles` asigna uno o más roles de plataforma a una cuenta. Cada cuenta recibe `USER`; el rol `ADMIN` se concede de forma controlada.
- `organization_memberships` vincula una cuenta con una organización y referencia un rol del ámbito `ORGANIZATION`.
- Las claves foráneas compuestas incluyen el ámbito, así la base no permite poner un rol global en una membresía organizacional.
- Los códigos y asignaciones viven en PostgreSQL. El módulo de identidad asigna `USER` al crear cuentas y Spring Security carga sus roles durante la autenticación. El backend comprueba además el alcance de cada organización y recurso. La matriz detallada de permisos permanece en código hasta que haya una necesidad real de administrarla desde una interfaz.

## Entidades y relaciones

```mermaid
erDiagram
  USERS ||--o{ USER_ROLES : recibe
  ROLES ||--o{ USER_ROLES : asigna
  USERS ||--o| VOLUNTEER_PROFILES : tiene
  USERS ||--o{ CONSENTS : acepta
  USERS ||--o{ ACCOUNT_TOKENS : recibe
  USERS ||--o{ ORGANIZATION_MEMBERSHIPS : pertenece
  ORGANIZATIONS ||--o{ ORGANIZATION_MEMBERSHIPS : incluye
  ROLES ||--o{ ORGANIZATION_MEMBERSHIPS : autoriza
  ORGANIZATIONS ||--o{ ORGANIZATION_VERIFICATIONS : revisiones
  USERS ||--o{ ORGANIZATION_VERIFICATIONS : revisa
  TERRITORIES ||--o{ TERRITORIES : contiene
  TERRITORIES ||--o{ VOLUNTEER_SERVICE_AREAS : cubre
  VOLUNTEER_PROFILES ||--o{ VOLUNTEER_SKILLS : declara
  SKILLS ||--o{ VOLUNTEER_SKILLS : clasifica
  VOLUNTEER_PROFILES ||--o{ VOLUNTEER_AVAILABILITY : dispone
  VOLUNTEER_PROFILES ||--o{ VOLUNTEER_RESOURCES : aporta
  RESOURCES ||--o{ VOLUNTEER_RESOURCES : clasifica
  ORGANIZATIONS ||--o{ CAUSES : promueve
  CAUSES ||--o{ NEEDS : concreta
  NEEDS ||--o{ NEED_SKILLS : requiere
  SKILLS ||--o{ NEED_SKILLS : clasifica
  NEEDS ||--o{ NEED_RESOURCES : necesita
  RESOURCES ||--o{ NEED_RESOURCES : clasifica
  VOLUNTEER_PROFILES ||--o{ APPLICATIONS : presenta
  NEEDS ||--o{ APPLICATIONS : recibe
  APPLICATIONS ||--o| PARTICIPATION_RECORDS : registra
  NEEDS ||--o{ EVIDENCE_FILES : respalda
  PARTICIPATION_RECORDS ||--o{ EVIDENCE_FILES : respalda
  APPLICATIONS ||--o{ FEEDBACK : recibe
  USERS ||--o{ FEEDBACK : escribe
  USERS ||--o{ NOTIFICATIONS : recibe
  USERS ||--o{ AUDIT_EVENTS : actua
```

## Responsabilidad de cada grupo

| Grupo | Datos que conserva |
|---|---|
| Identidad | `users` conserva cuenta y contraseña cifrada con hash; `consents` versiona aceptaciones; `account_tokens` almacena hashes de tokens temporales. Los roles y asignaciones se describen arriba. |
| Capacidades | `volunteer_profiles` guarda presentación y preferencias. Los catálogos `skills`, `resources` y `territories` se enlazan con habilidades, disponibilidad semanal, equipo y zonas mediante tablas específicas. |
| Organizaciones | `organizations` admite `FORMAL` y `COLLECTIVE`; un colectivo no necesita NIT. `organization_memberships` registra equipo y rol; `organization_verifications` conserva decisiones y motivos. |
| Oportunidades | `causes` agrupa trabajo de una organización. `needs` contiene actividad, horarios, modalidad, territorio, requisitos, cupos, publicación y su único resultado de cierre verificado. Las tablas `need_skills` y `need_resources` marcan requisitos obligatorios o deseables. |
| Participación | `applications` registra postulación, decisión y compromiso. `participation_records` registra horas y verificación por persona. `feedback` conserva evaluaciones privadas. |
| Operación | `evidence_files` guarda metadatos y clave privada del objeto; `notifications` mantiene avisos dentro de Hila; `email_outbox` permite reintentos de correo; `audit_events` conserva acciones sensibles. |

## Restricciones e índices principales

- Correo único sin distinguir mayúsculas; perfil voluntario único por cuenta; membresía única por `(organization_id, user_id)`; postulación única por `(need_id, volunteer_id)`; registro de participación único por postulación.
- La base limita los roles por ámbito y restringe estados, calificación de 1 a 5, cupos positivos, rangos de fecha y horarios semanales válidos.
- Solo una organización aprobada puede publicar. La confirmación comprueba y actualiza cupos dentro de una transacción para evitar sobreasignación concurrente.
- `evidence_files` referencia exactamente una necesidad cerrada o un registro de participación; el servicio valida tipo y tamaño antes de guardar en almacenamiento privado de objetos.
- Índices cubren el catálogo por estado/fecha, postulaciones por necesidad/persona, membresías, roles y avisos no leídos.
- El matching no persiste una puntuación opaca: calcula coincidencias y faltantes a partir de datos actuales.

## Migraciones

`V1__initial_schema.sql` crea las entidades base. `V2__database_roles_and_application_lifecycle.sql` introduce roles relacionales y fusiona el estado de asignación dentro de la postulación, preservando datos existentes. Las migraciones ya compartidas no se editan; cada cambio futuro se agrega en una migración nueva.


## V3: sesiones, publicación e imágenes

La migración `V3__identity_profiles_and_media.sql` añade las sesiones JDBC en `spring_session` y sus atributos, con índices de expiración y principal que permiten revocar sesiones. Flyway es dueño de esas tablas; Spring Session no inicializa ni modifica el esquema.

`volunteer_profiles` incorpora `preferred_modality` (`IN_PERSON | REMOTE | HYBRID`, nullable) y `visibility` (`PRIVATE | PUBLIC`, predeterminado `PRIVATE`). `organizations` incorpora la misma visibilidad. La organización debe estar aprobada para publicar; los DTO públicos excluyen los datos privados aunque estén guardados en la misma fila.

`profile_images` conserva dueño (perfil voluntario u organización, exactamente uno), posición (`avatar | cover`), clave privada del objeto, tipo, dimensiones y estado (`PENDING | ACTIVE | DELETE_PENDING`). Los índices únicos parciales impiden dos imágenes activas para el mismo dueño/posición. Los archivos viven en disco local o R2; reemplazos y limpieza se coordinan con el estado persistente.

`identity_rate_limits` almacena una clave de propósito y hash del identificador, contador y vencimiento de ventana. No almacena direcciones ni tokens en texto claro. `email_outbox` mantiene el token entregable cifrado durante el envío y elimina su carga sensible al enviarlo; `account_tokens` solo conserva hashes.

La validación de actualización desde V2 conserva cuentas, perfiles, organizaciones, roles y membresías existentes y asigna visibilidad privada a los perfiles previos.


## Migración V4

`users.session_version` comienza en cero y se incrementa al revocar sesiones por recuperación de contraseña o suspensión. Las sesiones existentes de cuentas activas sin versión explícita se interpretan como versión cero.

`participation_records.attendance` distingue asistencia e inasistencia y se completa a partir del compromiso de la postulación en los datos previos. `needs.cancellation_reason` conserva el motivo registrado al cancelar una necesidad. Los índices de fecha cubren la bandeja de notificaciones y la consulta de auditoría.

## Perfil ampliado V8 y V9

V8 amplía volunteer_profiles con intereses, compromiso semanal, frecuencia, tipos y pausa temporal. volunteer_skills guarda caracterización y voluntad de compartir cada habilidad. volunteer_resources guarda los usos de transporte. El nivel EXPERT se incorpora a habilidades declaradas y requisitos de convocatorias. V9 agrega causa social, tipo y frecuencia de participación a needs.

V10 permite requisitos de idioma A1–C2 en need_skills. La comparación usa language_level para estos requisitos y proficiency para niveles generales.

## Privacidad y atención

Flyway V11 incorpora `users.deleted_at`, las solicitudes de soporte con revisión, vencimiento y enlace privado, y el archivo de políticas publicadas. V12 incorpora `organizations.deleted_at`. Los cierres preservan claves históricas. Consultar [retención y límites](PENDIENTES_PRIVACIDAD.md).

## Árbol de aportes

V15 agrega `users.tree_color` opcional (`YELLOW` o `PINK`). Se borra con la cuenta. El total se calcula al consultar, contando necesidades distintas por `applications.volunteer_id` con `participation_records.attendance = COMPLETED` y estado `VERIFIED`. No se persisten contadores ni etapas.
