# Registro de Skills — Global_Odontologia

> Índice de skills disponibles para delegación. Generado por `skill-registry` (fase foundation `registry`, variante `index`).
> Uso: el delegador resuelve aquí la ruta de la skill y la inyecta en el prompt del sub-agente. Los sub-agentes NO leen este archivo ni los `SKILL.md` en tiempo de ejecución.

## 1. Cómo localizar las skills

Rutas escaneadas y verificadas por listado directo:

| Base | Ruta | Contenido |
|------|------|-----------|
| `$OS` | `C:\Users\Estudiante\.config\opencode\skills\` | 12 skills globales de fundación/herramientas |
| `$AG` | `C:\Users\Estudiante\.agents\skills\` | 3 skills de dominio instaladas recientemente |
| Proyecto | `C:\Users\Estudiante\Desktop\Global_Odontologia\.agents\SKILLS.md` | **No existe** — aún no hay registro local de proyecto |

- Cada skill es un directorio con un `SKILL.md` (nombre y descripción en el frontmatter YAML).
- No existen skills a nivel de proyecto (`.claude/skills/`, `skills/`, `.agent/skills/`, etc.).
- No hay `AGENTS.md` / `CLAUDE.md` en la raíz todavía (fase `agents` del orquestador, pendiente).
- En la tabla de la sección 2, `$OS\...` y `$AG\...` son rutas relativas a las bases de arriba.

## 2. Tabla índice

| Skill | Categoría | Propósito (una línea) | Ruta |
|-------|-----------|----------------------|------|
| active-orchestrator | foundation-workflow | Coordina la fundación del proyecto: plan seleccionable, fases delegadas y reanudación segura (`/active-orchestrator:init`). | `$OS\active-orchestrator\SKILL.md` |
| agent-instruction | foundation-workflow | Genera el `AGENTS.md` / `CLAUDE.md` canónico del proyecto a partir de la KB y el roadmap. | `$OS\agent-instruction\SKILL.md` |
| discovery-research | foundation-workflow | Corre la fase de Discovery (checklist de problema/mercado/competidores) antes de armar la Knowledge Base. | `$OS\discovery-research\SKILL.md` |
| kb-creator | foundation-workflow | Construye la base de conocimiento de 10 archivos canónicos en `knowledge-base/` (silencioso desde `docs/` o interactivo). | `$OS\kb-creator\SKILL.md` |
| roadmap-generator | foundation-workflow | Genera `CHANGES.md`: índice operativo de changes con árbol de dependencias, camino crítico y plan multi-agente. | `$OS\roadmap-generator\SKILL.md` |
| web-scraper | foundation-workflow | Investiga un competidor a partir de una URL y produce una nota markdown con esquema fijo (sub-skill de discovery). | `$OS\web-scraper\SKILL.md` |
| java-springboot | domain-dev | Escribe y revisa código en un proyecto Spring Boot 3/4 existente: controllers, validación, RestClient, config, caching, scheduling. | `$AG\java-springboot\SKILL.md` |
| jpa-patterns | domain-dev | Patrones JPA/Hibernate: entidades, relaciones, optimización de consultas, N+1, transacciones, índices y pooling. | `$AG\jpa-patterns\SKILL.md` |
| typescript-best-practices | domain-dev | Buenas prácticas de TypeScript; aplicar al leer o editar cualquier archivo `.ts` / `.tsx`. | `$AG\typescript-best-practices\SKILL.md` |
| design-system | web/design | Define o audita la identidad visual compartida del proyecto (fase visual-design del orquestador, hoy *deferred*). | `$OS\design-system\SKILL.md` |
| design-taste-frontend-v1 | web/design | Versión v1 del taste-skill de UI, conservada solo por compatibilidad exacta (el default actual es v2). | `$OS\design-taste-frontend-v1\SKILL.md` |
| emil-design-eng | web/design | Filosofía de Emil Kowalski sobre polish de UI, diseño de componentes y animación. | `$OS\emil-design-eng\SKILL.md` |
| find-skill | tooling | Descubre e instala skills instalables a partir de una necesidad del usuario (frontmatter `name: find-skills`). | `$OS\find-skill\SKILL.md` |
| skill-creator | tooling | Crea, edita y evalúa skills: evals, benchmarks de rendimiento y optimización de descripciones/trigger. | `$OS\skill-creator\SKILL.md` |
| skill-registry | tooling | Genera o actualiza este registro de skills del proyecto (la skill que produjo este índice). | `$OS\skill-registry\SKILL.md` |

**Total: 15 skills** — 12 en `$OS` + 3 en `$AG`. Sin duplicados entre bases.

## 3. Skills del proyecto por flujo

**Fundación / OPSX** (orden del pipeline `foundation.order`):
- `active-orchestrator` — orquestador de fases.
- `discovery-research` (+ `web-scraper` como sub-skill) — fase discovery.
- `kb-creator` — fase KB (`knowledge-base/`, ya completada).
- `roadmap-generator` — fase roadmap (`CHANGES.md`, ya completada).
- `agent-instruction` — fase posterior: genera `AGENTS.md` (pendiente).
- `find-skill`, `skill-registry`, `skill-creator` — ciclo de gestión de skills.

**Desarrollo backend Java** (Java 17 + Spring Boot + Gradle + PostgreSQL 16):
- `java-springboot` — código de features (controllers, validación/ProblemDetail, config, RestClient).
- `jpa-patterns` — modelo de datos y acceso a datos (alinear con `knowledge-base/04_modelo_de_datos.md`); evita N+1 y optimiza consultas/índices.

**Frontend TypeScript** (HTML/CSS/TS vanilla + Vite):
- `typescript-best-practices` — reglas de código al editar cualquier `.ts`/`.tsx`.
- `design-system`, `design-taste-frontend-v1`, `emil-design-eng` — identidad visual y polish de UI; listos para cuando se retome la fase visual (hoy *deferred*).

**Calidad / seguridad**:
- Sin skills dedicados de calidad/seguridad instalados aún (gap conocido — ver sección 4: `security-and-hardening`, `code-review-and-quality`, `postgresql-code-review`, `springboot-security`, `api-security-testing` entre las pendientes).
- `skill-creator` cubre la calidad de las skills mismas (evals/benchmarks).

## 4. Recomendaciones de find-skill NO instaladas

De las **17** recomendaciones de `find-skill`, **3 quedaron instaladas** (`java-springboot`, `jpa-patterns`, `typescript-best-practices`, todas en `$AG`) y **14 siguen pendientes** (8 de fit *alto*, 5 *medio*, 1 *bajo*).

No se duplica la lista aquí: el detalle completo (nombre, fuente, installs, fit) está en **`.active-orchestrator-state.json` → sección `skills.recommended`** (las instaladas figuran en `skills.installed`). Releer ese archivo en modo solo-lectura cuando se necesite instalar algo nuevo.

## 5. Regla de actualización

- **Re-escanear y regenerar este índice** tras cada instalación o eliminación de skills, o si cambian las rutas de escaneo (secciones 1 y 2).
- Invocar la skill `skill-registry` para regenerar; el archivo canónico es siempre `.atl/skill-registry.md`.
- El estado del orquestador (`.active-orchestrator-state.json`) lo gestiona `active-orchestrator`; esta skill no lo modifica.
- `.gitignore` no existe todavía en el proyecto: agregar `.atl/` cuando se cree (el proyecto aún no es un repo git).
