# Documentos de Calidad — RememberMe (Ítem 8 de la Lista de Chequeo SENA)

> Este documento reúne los 5 entregables de calidad exigidos por el instrumento de evaluación:
> (1) documento comparativo, (2) matriz de métricas, (3) plan de gestión de calidad,
> (4) informe de verificación y validación, y (5) propuesta de mejora bajo el ciclo PDCA.
> Está redactado sobre el estado real del proyecto a la fecha de esta revisión, incluyendo los
> defectos que se encontraron y corrigieron durante la misma, para que sirva como evidencia
> honesta de un proceso de aseguramiento de calidad real y no de una plantilla genérica.

---

## 1. Documento comparativo de tecnologías

| Decisión | Opción elegida | Alternativas consideradas | Justificación |
|---|---|---|---|
| Framework backend | Spring Boot 3.4 (Java 21) | Node.js + Express, Django (Python) | Ecosistema maduro para aplicaciones con reglas de negocio clínicas estrictas; tipado fuerte en tiempo de compilación, que reduce errores en lógica sensible (dosis, verificación de tomas); integración nativa con Spring Security y Spring Data JPA. |
| Persistencia | Spring Data JPA + Hibernate | JDBC puro, MyBatis | El dominio tiene relaciones fuertes y muchas (Usuario–Paciente–CuidadorPaciente–Medicamento–RegistroToma); JPA reduce código repetitivo de mapeo y permite expresar reglas de integridad (`@UniqueConstraint`, claves compuestas con `@EmbeddedId`) directamente en las entidades. |
| Motor de base de datos | MariaDB | PostgreSQL, MongoDB | Los datos clínicos son inherentemente relacionales y requieren integridad referencial estricta (un registro de toma siempre pertenece a un medicamento, que siempre pertenece a un paciente); un motor de documentos (MongoDB) complicaría innecesariamente las validaciones de unicidad y las consultas de reportes multicriterio. |
| Renderizado de vistas | Thymeleaf (renderizado en servidor) | SPA con React/Vue + API REST separada | Para el alcance de este proyecto (un monolito con roles bien definidos), un SPA habría duplicado esfuerzo (autenticación en dos capas, estado de sesión replicado) sin un beneficio claro; Thymeleaf permite usar directamente el modelo de seguridad de Spring Security en las vistas (`sec:authorize`) y protección CSRF automática en formularios. |
| Autenticación | Sesión de formulario (Spring Security `formLogin`) | JWT / OAuth2 | El sistema no expone una API pública para clientes de terceros ni aplicación móvil nativa en este momento; una sesión de servidor es más simple de razonar y de asegurar (CSRF, invalidación de sesión en logout) para una aplicación web monolítica como esta. |
| Documentación de API | Springdoc OpenAPI / Swagger UI | Documentación manual en Markdown | Se generan automáticamente a partir de las anotaciones del código, por lo que no puede desactualizarse respecto a los controladores reales. |
| Fuente de advertencias de interacción de medicamentos | openFDA (API pública de la FDA) | API de interacciones de la NLM/RxNav (discontinuada en 2024), DrugBank Clinical API (de pago, requiere licencia comercial), DDInter 2.0 (dataset académico abierto, requiere auto-hospedarlo) | openFDA es gratuita, no requiere llave de API para uso bajo y es un servicio gubernamental estable; se aceptó como limitación consciente que solo expone el texto de advertencias por principio activo individual (no un cruce estructurado "fármaco A + fármaco B"), y que la coincidencia con nombres en español es aproximada. |

---

## 2. Matriz de métricas de calidad (basada en ISO/IEC 25010)

| Característica | Sub-característica | Métrica | Cómo se mide en este proyecto | Estado actual |
|---|---|---|---|---|
| Funcionalidad | Exactitud funcional | % de reglas de negocio del dominio clínico con prueba automatizada o verificación manual | Reglas cubiertas: Protocolo de los 5 Correctos, motivo obligatorio al omitir, validación multi-tenant (ver `RegistroTomaServiceTest`, `AuthAndMultiTenantTest`) | Cubierto para el módulo de tomas; pendiente para `PacienteService` y `MedicamentoService` (ver sección 4) |
| Fiabilidad | Tolerancia a fallos | Manejo centralizado de errores | `GlobalExceptionHandler` captura `ResourceNotFoundException`, `ForbiddenException`, `BusinessRuleException` y devuelve una respuesta controlada en vez de un stack trace | Implementado |
| Seguridad | Control de acceso | Capas de autorización independientes | (1) Reglas por URL en `SecurityConfig`, (2) `@PreAuthorize` por método, (3) validación multi-tenant en la capa de servicio (evita IDOR) | Implementado en los 3 niveles |
| Seguridad | Confidencialidad | Protección CSRF en formularios que cambian estado | Spring Security CSRF activo por defecto; Thymeleaf inyecta el token automáticamente en formularios con `th:action` | Verificado en todos los formularios POST del proyecto |
| Mantenibilidad | Modularidad | Separación en capas | `controller` → `service` (+ `service.impl`) → `repository` → `entity`, con DTOs de entrada validados con Bean Validation | Implementado de forma consistente en todos los módulos |
| Mantenibilidad | Capacidad de ser analizado | Documentación interna (Javadoc) en clases críticas | `RegistroTomaServiceImpl`, `SecurityConfig`, `PacienteServiceImpl` documentadas con el razonamiento de las decisiones de seguridad y negocio | Completado en esta revisión |
| Usabilidad | Accesibilidad operativa | Retroalimentación visible de éxito/error | Mensajes flash (`exito` / `error`) tras cada acción en todas las vistas principales | Implementado |
| Portabilidad | Capacidad de instalación | Reproducibilidad del entorno de desarrollo | `README.md` con pasos de instalación, creación de esquema y credenciales de prueba sembradas por `DataSeeder` | Corregido y completado en esta revisión (ver sección 4) |

---

## 3. Plan de gestión de calidad

**Objetivo de calidad del proyecto:** entregar un sistema de recordatorio y verificación de medicamentos en el que ningún error de software pueda traducirse en un error de administración de un medicamento a un paciente real.

**Roles y responsabilidades:** proyecto de autoría individual (aprendiz SENA); el propio desarrollador asume los roles de análisis, desarrollo, pruebas y revisión de calidad. Esta auto-revisión se complementó con una revisión de código dirigida (la que generó este documento) cruzando el código fuente contra el instrumento de evaluación oficial del SENA.

**Estándares seguidos:**
- Convenciones de nombres en español para el dominio de negocio (entidades, campos de base de datos) y en inglés para la infraestructura técnica (paquetes, anotaciones), de forma consistente en todo el proyecto.
- Arquitectura en capas estricta: un controlador nunca accede a un repositorio directamente, siempre pasa por un servicio.
- Borrado lógico (`activo = false`) en vez de eliminación física para todas las entidades clínicas (`Paciente`, `Medicamento`), preservando el historial.

**Actividades de aseguramiento de calidad realizadas:**
1. Revisión de la configuración de arranque (`pom.xml`, `application.yml`, `schema.sql`).
2. Revisión de la configuración de seguridad y los flujos de autenticación.
3. Revisión de entidades y relaciones JPA (claves compuestas, cascadas, restricciones de unicidad).
4. Revisión de las reglas de negocio críticas (Protocolo de los 5 Correctos, validaciones multi-tenant).
5. Revisión de controladores y DTOs (validación de entrada con Bean Validation).
6. Revisión de las pruebas automatizadas existentes.
7. Corrección de los defectos encontrados (detallados en la sección 4).

**Gestión de no conformidades:** cada defecto encontrado durante la revisión se registró, se corrigió y quedó documentado en el historial de cambios del repositorio, en vez de ser señalado sin corregir.

---

## 4. Informe de verificación y validación

### 4.1 Verificación (¿se construyó el producto correctamente?)

Se verificó, leyendo el código fuente completo, que:
- Las tres capas de autorización (URL, método, multi-tenant en servicio) están presentes y se refuerzan entre sí.
- El Protocolo de los 5 Correctos y la obligatoriedad del motivo de omisión se aplican en `RegistroTomaServiceImpl` antes de persistir cualquier cambio de estado de una toma.
- La protección CSRF está activa y correctamente aplicada (de forma automática vía `th:action`, o manual vía `_csrf` oculto en los formularios que envían su acción por JavaScript).

### 4.2 Defectos encontrados y corregidos durante esta revisión

| # | Defecto | Severidad | Corrección aplicada |
|---|---|---|---|
| 1 | `application.yml` tenía una llave `}` sobrante en el nivel de logging y el bloque `fcm` mal indentado fuera de `app`, lo que impedía que la aplicación arrancara | Crítica (bloqueante) | YAML corregido y re-indentado |
| 2 | El `README.md` no indicaba ejecutar `schema.sql`; con `ddl-auto: validate`, Hibernate nunca crea las tablas por sí solo | Crítica (bloqueante para un evaluador que siga el README) | Se añadió el paso de creación de esquema y una tabla con las credenciales de prueba sembradas por `DataSeeder` |
| 3 | El archivo `.gitignore` estaba en una codificación que git no interpretaba correctamente, por lo que `target/` (111 archivos compilados) terminó versionado | Media (repositorio sucio, no afecta la ejecución) | `.gitignore` reescrito en codificación estándar y `target/` desvinculado del control de versiones |
| 4 | El CRUD de Pacientes y Medicamentos estaba incompleto: `PacienteService.actualizarPacienteParaCuidador` existía pero ningún controlador ni vista lo invocaba (código muerto); no existía edición de medicamentos | Alta (ítem explícito del instrumento de evaluación) | Se agregaron los endpoints `POST /cuidador/pacientes/editar` y `POST /cuidador/medicamentos/editar`, con sus modales y validaciones correspondientes |
| 5 | No existía ninguna funcionalidad de reportes con filtros, pese a ser un ítem explícito del instrumento de evaluación | Alta | Se implementó `GET /admin/reporte`, con filtro por paciente, estado de la toma y rango de fechas, más un resumen de adherencia agregado |

### 4.3 Validación (¿se construyó el producto correcto, el que el usuario necesita?)

Pruebas automatizadas existentes y su alcance:
- `RegistroTomaServiceTest`: valida el registro y la verificación de tomas (5 pruebas).
- `BienestarServiceTest`: valida la detección de alertas de desgaste en cuidadores (2 pruebas).
- `AuthAndMultiTenantTest`: valida que un cuidador no pueda operar sobre pacientes que no le pertenecen (3 pruebas).

**Deuda de pruebas identificada (pendiente, no bloqueante para la sustentación):** `PacienteServiceTest.java` y `RememberMeApplicationTests.java` existen como archivos pero están vacíos. Se deja documentado como trabajo futuro inmediato (ver sección 5) en vez de ocultarlo.

> **Nota importante:** en el entorno donde se realizó esta revisión no fue posible compilar ni ejecutar `mvn test` (el acceso a Maven Central estaba bloqueado por política de red). Todos los cambios de este documento fueron verificados manualmente, línea por línea, contra el resto del código del proyecto, pero **se recomienda ejecutar `./mvnw clean test` y `./mvnw spring-boot:run` de forma local antes de la sustentación** para confirmar que todo compila y arranca correctamente.

---

## 5. Propuesta de mejora continua (ciclo PDCA)

**Plan (planificar):** las siguientes brechas quedaron identificadas y priorizadas tras esta revisión:
1. Completar `PacienteServiceTest` y `RememberMeApplicationTests` (actualmente vacíos).
2. Exportar el reporte de adherencia a PDF/Excel, además de la vista HTML actual.
3. Paginar los listados que pueden crecer sin límite (directorio de usuarios, tabla de tomas del reporte).
4. Activar y probar la integración con Firebase Cloud Messaging (actualmente deshabilitada por configuración, `app.fcm.enabled=false`).
5. Evolucionar la consulta de advertencias de interacción (actualmente contra openFDA, por principio activo individual) hacia un verdadero cruce estructurado par-a-par entre los medicamentos activos de un mismo paciente, evaluando una fuente como DDInter 2.0 (gratuita, auto-hospedada) o un proveedor comercial (DrugBank Clinical API) si el presupuesto del proyecto lo permite a futuro.

**Do (hacer):** priorizar el punto 1 (pruebas) en el siguiente ciclo de desarrollo, por ser el de menor esfuerzo y mayor valor para la confianza del sistema.

**Check (verificar):** cada nueva prueba debe ejecutarse en CI (o al menos localmente con `./mvnw test`) antes de integrarse; el reporte de adherencia nuevo debe validarse manualmente contra datos sembrados por `DataSeeder` para confirmar que los filtros devuelven los totales esperados.

**Act (actuar):** una vez validada, cada mejora se documenta en este mismo archivo (`docs/CALIDAD.md`), manteniendo vivo el ciclo de mejora continua en vez de tratarlo como un documento de entrega única.
