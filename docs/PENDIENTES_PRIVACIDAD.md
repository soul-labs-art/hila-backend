# Privacidad, PQR y controles de lanzamiento

Soul Labs es el nombre del equipo que desarrolla Hila, un proyecto colectivo de origen académico. Opera inicialmente como intermediario gratuito para organizaciones y voluntarios. No hay constancia de una entidad constituida. Sigue pendiente identificar a las personas que deciden los fines y medios del tratamiento, su domicilio, dirección, teléfono y encargados de atención. La denominación del proyecto no resuelve esa identificación.

## Registro

- El entorno local usa textos de interfaz y la versión interna `dev-2` para pruebas con datos ficticios. Los textos de esta configuración no tienen fecha de publicación. No promoverlos como política aprobada.
- En producción configurar el perfil `prod`, el origen público, una base separada, SMTP, la clave de salida, almacenamiento privado y las cuatro variables de política descritas en el README. Nunca versionar secretos. El control de arranque valida configuración técnica, no suficiencia jurídica.
- Acordar antes de abrir el registro real los datos del responsable, los procedimientos de derechos, la conservación por categoría, proveedores y flujos internacionales. Verificar el canal contact+hila@soul-labs.art, la política de tratamiento y los avisos por separado. El registro y las PQR requieren autorización afirmativa. No se activan los avisos de oportunidades con el alta.
- Cada publicación de producción queda archivada en `policy_publications`. Si cambian el contenido, los avisos o la fecha, usar otra versión. Evaluar la renovación de autorizaciones para usuarios previos. No reutilizar datos de prueba.
- Si Hila publica o agrupa convocatorias excepcionales, identificar por actividad quién coordina y quién recibe las postulaciones antes de habilitarlas. No extender una autorización a todas las organizaciones.

## PRIV-01 · Cierre de cuentas y organizaciones

El cierre comprueba la contraseña actual, la sesión y la confirmación. Bloquea las filas de las organizaciones, vuelve a comprobar integrantes y exige que los identificadores consentidos coincidan con los de la vista previa. Si falla una comprobación, se revierte toda la operación.

- Una organización con un único integrante activo que sea responsable se puede eliminar desde su perfil, o junto con la cuenta mediante una confirmación adicional. Se cancela lo abierto, se retira el perfil y se conserva el historial. Los compromisos confirmados deben resolverse primero.
- Con más integrantes, debe quedar un responsable activo. El último administrador de la plataforma tampoco puede darse de baja sin relevo. Para casos que requieran asistencia se mantiene el canal de PQR.
- Se invalidan sesiones y tokens, se retiran postulaciones sin confirmar y se revocan los avisos. Se limpian perfil, capacidades y datos de acceso. El alias interno aleatorio permite conservar referencias históricas sin reservar el correo original. Las imágenes se marcan para eliminación con reintentos por el proceso de almacenamiento.
- Se conservan identificadores internos, horas, asistencias, auditoría, autorizaciones revocadas, evidencias compartidas y trámites de soporte. El cierre no garantiza anonimización irreversible de registros vinculados ni purga de copias. Definir y probar los plazos de supresión, la revisión de archivos y la exclusión tras restauraciones.

## PRIV-02 · Peticiones, quejas y reclamos

La ruta web `/pqr` funciona sin sesión. El radicado se muestra en pantalla. La API guarda el trámite y encola dos mensajes en la misma transacción, uno al solicitante y otro a `SUPPORT_INBOX` (por defecto contact+hila@soul-labs.art). En local los intercepta Mailpit. El equipo accede con rol ADMIN a `/admin/pqr`. No incluir datos del caso en los correos.

El enlace privado viaja en el fragmento del correo. La web lo quita de la barra de direcciones y lo presenta en el cuerpo de la consulta. Se guarda un hash y se renueva el enlace al cambiar el trámite. Solo el último sirve, durante 30 días. Si se pierde, el canal alterno es soporte. El radicado por sí solo no da acceso.

Las fechas se asignan manualmente. Cada ampliación exige motivo y genera aviso. El administrador que gestiona el trámite queda registrado. Para cerrar se exige respuesta. Antes de entregar o modificar información personal, verificar identidad por un medio apropiado. El acceso al correo por sí solo no demuestra la legitimación. Revisar periódicamente los envíos fallidos y la bandeja. Asignar responsables de atención, revisar permisos y probar el procedimiento de incidentes.

## Referencias

- [Ley 1581 de 2012, artículos 3, 8, 9, 12 a 18 y 26](https://normograma.mintic.gov.co/mintic/compilacion/docs/ley_1581_2012.htm)
- [Decreto 1074 de 2015, capítulo 25](https://normograma.mintic.gov.co/mintic/compilacion/docs/decreto_1074_2015.htm)
- [SIC, contenido de la política de tratamiento, página 12](https://sedeelectronica.sic.gov.co/sites/default/files/publicaciones/Concepto%2025-167843.pdf#page=12)
