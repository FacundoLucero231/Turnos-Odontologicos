# Design — C-26 profesionales

## Context

Ver `proposal.md` (Why). Estado actual relevante:

- V001 define `profesional(id, usuario_id BIGINT NOT NULL UNIQUE → usuario, matricula, especialidad, activo)`; `usuario` exige `email` y `password_hash`. La KB (`04_modelo_de_datos.md §Profesional`) modela `usuario_id` como FK obligatoria.
- La agenda (C-10) lista profesionales con `TurnoRepository.profesionalesActivos()` vía `JOIN usuario`, nombre = `COALESCE(u.nombre, u.email)`.
- C-06 ya expone `/api/horarios` (GET/POST/PUT, solo ADMIN vía `CONFIGURACION`, anti-solapamiento atómico, auditoría `CONFIG_*`), sin DELETE y con único `(profesional_id, dia_semana, hora_inicio)` independiente de la vigencia.
- La base de desarrollo tiene el profesional sembrado (ligado a `admin@consultorio.local`) y 4 profesionales de prueba (ids 592–595, usuarios `*@prueba.local` inactivos). La migración no borra ni altera datos salvo el backfill de `nombre`.

## Goals / Non-Goals

**Goals:** ABM de profesionales para el ADMIN, sin cuentas de usuario; horario semanal editable desde la misma pantalla; cero regresiones en agenda/horarios.

**Non-Goals:** login de profesionales; vincular/desvincular usuarios desde la UI; unicidad de matrícula; cancelar/reasignar turnos al dar de baja; DELETE físico; multi-sede.

## Decisiones (2026-12-08)

1. **D1 — Profesionales sin login (opción «a» de la responsable).** Son nombres en la agenda; ADMIN/ASISTENTE les reservan turnos. *Alternativa descartada:* crear un `usuario` ficticio por profesional (email/clave inventados, ruido en RBAC y auditoría).
2. **D2 — Migración V006 aditiva (desvío documentado de la KB §Profesional).** `ADD COLUMN nombre TEXT`, `ADD COLUMN clave_externa TEXT` + `CREATE UNIQUE INDEX uq_profesional_clave_externa`, `ALTER COLUMN usuario_id DROP NOT NULL` (el `UNIQUE uq_profesional_usuario` y la FK se conservan: PostgreSQL admite múltiples NULL), backfill `nombre = COALESCE(u.nombre, u.email)`. `nombre` queda **nullable** en la columna para no romper inserts existentes de tests/seed (`INSERT INTO profesional (usuario_id, matricula)`); la API lo exige. V001–V005 no se tocan. Sin `tenant_id` (PQ-08). La KB se actualiza con la nota del desvío.
3. **D3 — Nombre visible = `COALESCE(p.nombre, u.nombre, u.email)` con `LEFT JOIN usuario`.** Aplica a la agenda (`profesionalesActivos`) y a `/api/profesionales`. Tras el backfill, `p.nombre` manda; editar `usuario.nombre` ya no renombra al profesional (aceptado: el ADMIN lo edita en la pantalla nueva).
4. **D4 — RBAC: `/api/profesionales` → recurso `CONFIGURACION`** en `AutorizacionRbacFilter` (ADMIN CRUD; ASISTENTE sin acceso ⇒ 403 auditado por el filtro, denegación por defecto). Lectura también solo ADMIN: la agenda del ASISTENTE ya obtiene los profesionales activos por el recurso TURNO. No hace falta `AutorizacionService.requerirAdmin`.
5. **D5 — Alta idempotente con `clave_externa` obligatoria** (patrón C-05): sin clave ⇒ 400 `CLAVE_EXTERNA_REQUERIDA`; reintento ⇒ 200 con el registro existente. Implementación con `INSERT … ON CONFLICT (clave_externa) DO NOTHING RETURNING id` + lectura del existente: seguro ante concurrencia sin capturar excepciones en la transacción.
6. **D6 — Edición, baja y reactivación por `PUT /api/profesionales/{id}`** con `activo` opcional (mismo patrón que prestaciones en C-06): nunca DELETE físico. La baja no cancela turnos existentes (TurnoService ya rechaza turnos nuevos para inactivos); la UI lo advierte.
7. **D7 — Auditoría** vía `AuditService.auditarConfiguracion` con el nuevo recurso `profesional`: `CONFIG_ALTA {despues}`, `CONFIG_EDITA {antes, despues}` (datos profesionales, no sensibles del paciente). Append-only intacto.
8. **D8 — Horarios: reutilizar `/api/horarios` (C-06) sin backend nuevo.** La UI muestra las franjas vigentes (`vigente_hasta` nulo o ≥ hoy). «Quitar» = `PUT` cerrando la vigencia (`vigente_hasta = ayer`, ajustando `vigente_desde` si fuera posterior). «Agregar» = `POST`; si existe una franja cerrada con el mismo día y hora de inicio (único de C-06), se **reabre** con `PUT` (`vigente_desde = hoy`, `vigente_hasta = null`, nuevo fin) en lugar de chocar con el único.
9. **D9 — Validación:** `nombre` obligatorio (trim, ≤ 120), `matricula`/`especialidad` opcionales (trim, blanco ⇒ null, ≤ 120). Errores ⇒ 400 `CONFIGURACION_INVALIDA` (handler de C-06); inexistente ⇒ 404 `CONFIGURACION_NO_ENCONTRADA`.

### Endpoints

| Método | Ruta | Roles | Códigos |
|---|---|---|---|
| GET | `/api/profesionales?activo=` | ADMIN | 200, 401, 403 |
| GET | `/api/profesionales/{id}` | ADMIN | 200, 404, 401, 403 |
| POST | `/api/profesionales` | ADMIN | 201, 200 (reintento), 400 `CLAVE_EXTERNA_REQUERIDA`/`CONFIGURACION_INVALIDA`, 401, 403 |
| PUT | `/api/profesionales/{id}` | ADMIN | 200, 400, 404, 401, 403 |

Cuerpo JSON: `{clave_externa?, nombre, matricula?, especialidad?, activo?}`; respuesta `{id, nombre, matricula, especialidad, activo, usuario_id}`.

## Risks / Trade-offs

- [Los tests de integración aplican V006 a la base de desarrollo compartida al levantar el contexto] → la migración es aditiva y compatible con el jar en ejecución (sus consultas siguen funcionando); el coordinador reinicia con el jar nuevo.
- [Profesionales sin usuario invisibles para el jar viejo (JOIN interno)] → solo hasta el redeploy.
- [Baja de un profesional con turnos futuros] → no se cancelan automáticamente (fuera de alcance); la UI advierte.
- [Único de horarios por (día, inicio) sin vigencia] → D8 reabre la franja cerrada en lugar de duplicarla.

## Migration Plan

1. Rebuild del jar y reinicio del backend: Flyway aplica V006 (o ya la aplicaron los tests).
2. Rollback: la columna `nombre`/`clave_externa` es ignorada por el código previo; volver a `NOT NULL` en `usuario_id` solo si no hay profesionales sin usuario.
