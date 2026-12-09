# Global_Odontologia — Base de Conocimiento

Base de conocimiento del proyecto **Global_Odontologia** (sistema de gestión odontológica para consultorios de Argentina), generada en 3 lotes desde `docs/discovery/informe-discovery.md` y la entrevista de fundación.

- **Fecha de generación**: 2026-12-03 (lotes 1–3; decisiones de fundación fechadas 2026-12-02).
- **Estado del proyecto**: **fase cero, sin código** — esta KB es la documentación fundacional previa al desarrollo.
- **Idioma**: español formal. Los contenido inferido sin confirmación se marca con **Suposición:**; nunca se inventan hechos verificados.

## Índice de archivos

| Archivo | Contenido |
|---|---|
| [01_vision_y_objetivos.md](01_vision_y_objetivos.md) | Propósito del sistema, objetivos por actor, alcance MVP v1.0, fuera de alcance, prioridad de calidad y métricas de éxito. |
| [02_descripcion_general.md](02_descripcion_general.md) | Stack tecnológico obligatorio, arquitectura general de dos capas, integraciones externas previstas, resumen de API REST y estado actual del proyecto. |
| [03_actores_y_roles.md](03_actores_y_roles.md) | Actores (odontólogo/administrador, asistente, paciente — sin recepcionista), matriz RBAC, reglas transversales y rutas públicas. |
| [04_modelo_de_datos.md](04_modelo_de_datos.md) | Dominios, ERD, entidades con atributos/relaciones/constraints, máquina de estados del turno, nota multi-tenant (PQ-08 resuelta) y seed data. |
| [05_reglas_de_negocio.md](05_reglas_de_negocio.md) | Reglas codificadas RN-01…RN-37 por dominio (agenda, turnos, automatización, clínica, caja, seguridad, datos) con su origen (decidida vs. Suposición). |
| [06_funcionalidades.md](06_funcionalidades.md) | Historias de usuario US-001…US-022 en 7 épicas, organizadas por fases internas 1a/1b y futuro; marcadores de estado (diferenciador, condicionado, fuera del MVP). |
| [07_flujos_principales.md](07_flujos_principales.md) | 5 flujos extremo a extremo con diagramas de secuencia y casos de error: autenticación, reserva pública + recordatorio, agenda, atención + caja, exportación/auditoría. |
| [08_arquitectura_propuesta.md](08_arquitectura_propuesta.md) | Patrones aplicados, estructura de directorios propuesta (backend en capas + frontend TS vanilla), seguridad, idempotencia/auditoría, variables de entorno, testing mínimo y despliegue Docker/local. |
| [09_decisiones_y_supuestos.md](09_decisiones_y_supuestos.md) | Decisiones documentadas DD-01…DD-10 con contexto y trade-offs (sin decisiones pendientes: PQ-11 resuelta) y supuestos SU-01…SU-26 agrupados por dominio con impacto y forma de validación. |
| [10_preguntas_abiertas.md](10_preguntas_abiertas.md) | Inconsistencias detectadas (IN-01, IN-02) y preguntas priorizadas PQ-01…PQ-11 con estado (PQ-01, PQ-02, PQ-03, PQ-04, PQ-08, PQ-11 resueltas). |
| [11_integraciones_externas.md](11_integraciones_externas.md) | Integración por integración (email, WhatsApp, Mercado Pago, ARCA, obras sociales, captación, APIs, IA): estado, requisitos, riesgos y costo («No evidenciado» sin dato verificable). |
| [README.md](README.md) | Este índice: archivos, fecha de generación, estado y reglas de mantenimiento. |

## Quick Start para desarrolladores

1. Entender el dominio y la propuesta → [01](01_vision_y_objetivos.md), [02](02_descripcion_general.md)
2. Entender quién hace qué → [03](03_actores_y_roles.md)
3. Entender los datos → [04](04_modelo_de_datos.md)
4. Entender las reglas → [05](05_reglas_de_negocio.md)
5. Entender qué construir y en qué orden → [06](06_funcionalidades.md), [07](07_flujos_principales.md)
6. Entender cómo se construye → [08](08_arquitectura_propuesta.md)
7. Antes de codificar: decisiones vigentes y supuestos → [09](09_decisiones_y_supuestos.md) · dudas abiertas → [10](10_preguntas_abiertas.md) · integraciones → [11](11_integraciones_externas.md)

## Reglas de mantenimiento

1. **Cada decisión nueva del usuario** se registra en `09_decisiones_y_supuestos.md` (con fecha) y se refleja en todos los archivos afectados en el mismo cambio.
2. **Cada supuesto confirmado** se mueve de la tabla de supuestos a la de decisiones; si se desmiente, se corrige el archivo donde estaba marcado con **Suposición:**.
3. **Cada pregunta resuelta** se tacha en `10_preguntas_abiertas.md` conservando el texto previo (historial) y se actualiza su detalle con la respuesta.
4. **No inventar hechos**: sin fuente verificable → **Suposición:** o «No evidenciado» (precios, plazos, métricas).
5. **Los códigos RN-XX y US-NNN son estables**: no se renumeran; se agregan nuevos al final.
6. **Actualizar este índice** cuando se agregue o renombre un archivo de la KB.

## Resumen ejecutivo

Aplicación web para consultorios odontológicos argentinos: reserva de turnos online 24/7 sin login, recordatorios y confirmaciones (email en Fase 1a; WhatsApp y facturación ARCA quedan fuera del MVP), ficha clínica básica con odontograma FDI y, en Fase 1b, caja y presupuestos. Stack fijo: HTML/CSS/TypeScript vanilla + Java 17 Spring Boot + PostgreSQL 16, con RBAC simple de 3 actores, auditoría append-only e idempotencia desde el MVP por Ley 25.326, y prioridad de velocidad de entrega con un solo dev sin piloto.
