# Turnos Odontológicos

Sistema de gestión para consultorios odontológicos de Argentina: agenda y turnos (sin solapamientos), pacientes con datos personales cifrados (Ley 25.326), roles (Odontólogo/Administrador, Asistente) y auditoría append-only.

Proyecto desarrollado con el flujo **OPSX** (openspec): fundación → discovery → changes con propuesta, diseño, tareas y specs.

---

## Requisitos

| Herramienta                                       | Versión                                       | Para qué                     |
| ------------------------------------------------- | --------------------------------------------- | ---------------------------- |
| **JDK**                                           | 17 o superior (se compila con `--release 17`) | Backend Spring Boot          |
| **Docker Desktop** (o Docker Engine + Compose v2) | cualquiera reciente                           | Base PostgreSQL 16           |
| **Node.js + npm**                                 | Node 20+                                      | Frontend (Vite + TypeScript) |
| **Git**                                           | —                                             | Clonar el repo               |

No hace falta instalar Gradle: el repo incluye el wrapper (`backend/gradlew`, `backend/gradlew.bat`).

---

## 1. Clonar y configurar el entorno

```bash
git clone <URL-del-repo>
cd <carpeta-del-repo>
```

Copiar la plantilla de variables de entorno (el `.env` real **nunca** se versiona):

```powershell
# Windows (PowerShell)
Copy-Item .env.example .env
```

```bash
# Linux / macOS
cp .env.example .env
```

Completar en `.env` estas variables (la app **no arranca** si falta alguna — no tienen valores por defecto):

| Variable              | Qué poner                                             |
| --------------------- | ----------------------------------------------------- |
| `DB_URL`              | `jdbc:postgresql://localhost:5432/global_odonto`      |
| `DB_USER`             | Usuario de la base (ej. `odonto_app`)                 |
| `DB_PASSWORD`         | Una contraseña inventada para la base local           |
| `APP_PORT`            | Puerto del backend (por defecto `8080`)               |
| `DATA_ENCRYPTION_KEY` | Clave AES: **32 bytes aleatorios en Base64**          |
| `DATA_HMAC_KEY`       | Clave HMAC: **32 bytes (o más) aleatorios en Base64** |

Opcionales (para poder iniciar sesión en la aplicación; **no hacen falta para correr los tests**):

| Variable                     | Qué poner                                                                      |
| ---------------------------- | ------------------------------------------------------------------------------ |
| `ADMIN_INITIAL_PASSWORD`     | Contraseña inicial del usuario `admin@consultorio.local` (mínimo 8 caracteres) |
| `ASISTENTE_INITIAL_PASSWORD` | Contraseña inicial de `asistente@consultorio.local` (si queda vacía, no entra) |

`DB_URL`, `DB_USER` y `APP_PORT` ya vienen completos en la plantilla; alcanza con completar `DB_PASSWORD`, las dos claves `DATA_` y, si vas a usar la aplicación, `ADMIN_INITIAL_PASSWORD`. El resto de las variables de `.env.example` (`AUTH_SECRET`, `FRONTEND_BASE_URL`, `SMTP_*`, `MAIL_FROM`, `BACKUP_DIR`) están reservadas para changes futuros (recordatorios por email, respaldos): **hoy la aplicación no las usa** y pueden quedar como están.

Para generar cada clave:

```bash
# Linux / macOS / Git Bash
openssl rand -base64 32
```

```powershell
# Windows PowerShell
$b = New-Object byte[] 32; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)
```

> ⚠️ Guardá las claves de cifrado en un lugar seguro: si se pierden, los datos de pacientes cifrados con ellas no se pueden recuperar.

---

## 2. Levantar PostgreSQL

Desde la raíz del repo:

```bash
docker compose --env-file .env -f docker/docker-compose.yml up -d
```

Esto levanta PostgreSQL 16 en `localhost:5432` con la base `global_odonto`. Las tablas y los datos iniciales los crea **Flyway** automáticamente la primera vez que arranca el backend o los tests (migraciones `V001`…`V006` en `backend/src/main/resources/db/migration/`).

Comprobar que está sano:

```bash
docker compose --env-file .env -f docker/docker-compose.yml ps
```

---

## 3. Correr los tests

Los tests del backend son **JUnit 5** (unitarios + integración con Spring Boot y MockMvc). Los de integración usan la base PostgreSQL del paso 2, así que **Docker tiene que estar corriendo**. Cada test de integración corre en una transacción que se deshace al final: no deja datos.

> La suite completa (~374 tests) tarda **entre 6 y 14 minutos** según la máquina.

**Windows** (el script carga el `.env` y evita que dos builds se pisen):

```powershell
powershell -NoProfile -File scripts\gradle-locked.ps1 test --console=plain
```

**Linux / macOS** (cargar el `.env` en el entorno y correr el wrapper):

```bash
set -a; . ./.env; set +a
cd backend && ./gradlew test
```

El reporte HTML queda en `backend/build/reports/tests/test/index.html`.

Chequeo de formato del código (Spotless):

```powershell
powershell -NoProfile -File scripts\gradle-locked.ps1 spotlessCheck --console=plain
```

**Frontend**: no tiene tests automáticos; se valida con tipado estricto + lint + build:

```bash
cd frontend
npm ci
npm run build          # tsc --noEmit + eslint + vite build
npm run format:check   # Prettier
```

### Problema conocido (Windows)

Si Gradle falla al iniciar con un error de _unix domain socket_ / ruta temporal, definí una carpeta temporal corta antes de correrlo:

```powershell
$env:JAVA_TOOL_OPTIONS = "-Djdk.net.unixdomain.tmpdir=C:/tmpj"; New-Item -ItemType Directory -Force C:\tmpj | Out-Null
```

---

## 4. Ejecutar la aplicación

**Backend** (puerto `APP_PORT`, por defecto 8080):

```powershell
# Windows
powershell -NoProfile -File scripts\gradle-locked.ps1 bootRun --console=plain
```

```bash
# Linux / macOS
set -a; . ./.env; set +a
cd backend && ./gradlew bootRun
```

Health check: `http://localhost:8080/api/health` debe responder `200`.

**Frontend** (en otra terminal):

```bash
cd frontend
npm ci
npm run dev        # http://localhost:5173 — /api se redirige al backend
npm run dev:demo   # agenda con datos de demostración, sin backend
```

**Primer ingreso**: las migraciones de seed crean el usuario administrador (`admin@consultorio.local`) y el asistente (`asistente@consultorio.local`) **sin ninguna contraseña usable** — el repositorio no contiene credenciales. Al arrancar, el backend les asigna la contraseña inicial que definiste en `ADMIN_INITIAL_PASSWORD` / `ASISTENTE_INITIAL_PASSWORD` (solo si todavía no la cambiaron; nunca pisa una contraseña ya cambiada). Entrás con ese email y esa contraseña, y la pantalla de ingreso te muestra un formulario para elegir tu nueva contraseña (mínimo 8 caracteres) antes de entrar a la agenda.

---

## Estructura del repositorio

```
.
├── AGENTS.md                 # Reglas duras del proyecto e instrucciones para agentes
├── CHANGES.md                # Roadmap: changes C-01…C-26, dependencias y fases
├── knowledge-base/           # Base de conocimiento (10 archivos canónicos)
├── .atl/skill-registry.md    # Registro de skills usado por los agentes (fundación)
├── .active-orchestrator-state.json  # Estado de las fases de fundación
├── docs/discovery/           # Informe de discovery (.md y .pdf): 18 sistemas, 27 fuentes
├── openspec/
│   ├── specs/                # Specs vigentes (13 capacidades)
│   └── changes/
│       ├── archive/          # Changes terminados: proposal, design, tasks y specs
│       └── c-26-profesionales/   # Change en curso (solo artefactos)
├── backend/                  # Java 17 + Spring Boot 3.5 + Gradle
│   ├── src/main/             # Implementación  (equivale a src/)
│   └── src/test/             # Tests           (equivale a tests/)
├── frontend/                 # HTML + CSS + TypeScript vanilla + Vite
│   └── src/                  # Vistas, servicios y estilos
├── docker/docker-compose.yml # PostgreSQL 16
└── scripts/gradle-locked.ps1 # Wrapper de Gradle (carga .env + lock de build)
```

### Arquitectura del backend

Monolito en capas bajo `backend/src/main/java/com/globalodontologia/`:

- `api/` — controllers REST y errores en formato ProblemDetail
- `application/` — casos de uso y reglas de negocio
- `domain/` — modelo (turnos, pacientes, bloqueos, consentimiento…), excepciones de dominio y máquina de estados
- `infrastructure/` — acceso a datos JDBC, seguridad, cifrado

---

## Proceso OPSX

1. **Fundación** — `knowledge-base/` (dominio, modelo de datos, reglas RN-01…RN-37), `CHANGES.md` (roadmap) y `AGENTS.md` (18 reglas duras).
2. **Discovery** — investigación de 18 sistemas existentes (`docs/discovery/informe-discovery.md` y su versión PDF).
3. **Changes** — cada uno pasa por `propose` → `apply` → `archive`:
   - `proposal.md`: qué y por qué
   - `design.md`: cómo (decisiones D1, D2…)
   - `tasks.md`: checklist implementado con TDD
   - `specs/`: escenarios que se sincronizan a `openspec/specs/` al archivar

Changes terminados (en `openspec/changes/archive/`):

| Change                     | Contenido                                                              |
| -------------------------- | ---------------------------------------------------------------------- |
| C-01 foundation-setup      | Scaffolding backend + frontend + Docker + Flyway + health check        |
| C-02 core-models-1a        | Esquema de datos y seed inicial                                        |
| C-03 auth-rbac             | Login con sesión, CSRF, rate limit y permisos por rol                  |
| C-04 audit-log-append-only | Auditoría sin UPDATE/DELETE a nivel PostgreSQL                         |
| C-05 pacientes-api         | Pacientes con datos cifrados e idempotencia                            |
| C-06 agenda-config         | Horarios y configuración de agenda (API)                               |
| C-07 frontend-shell        | Layout, login y navegación                                             |
| C-08 pacientes-ui          | Pantalla de pacientes                                                  |
| C-10 agenda-turnos-api     | Turnos sin solapamiento, estados, bloqueos, sobreturno, reprogramación |
| C-11 agenda-ui             | Agenda diaria/semanal y gestión de turnos                              |

Con el CLI de openspec instalado: `openspec list` y `openspec status --change <nombre>`.

---

## Seguridad

- El repositorio **no contiene secretos**: todas las credenciales y claves llegan por variables de entorno desde `.env` (ignorado por git).
- Los usuarios iniciales del seed no tienen contraseña usable en el repo: cada instalación define la suya con `ADMIN_INITIAL_PASSWORD` / `ASISTENTE_INITIAL_PASSWORD`, y el primer login obliga a cambiarla.
- Las claves que aparecen en `backend/src/test/resources/config/application.yml` son **fixtures ficticios solo para tests**; la configuración principal no tiene valores por defecto y no arranca sin `.env`.
