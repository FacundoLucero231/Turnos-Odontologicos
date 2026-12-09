# Arquitectura Propuesta

> Complementa `02_descripcion_general.md` (decisiones de alto nivel) con la propuesta concreta de estructura, seguridad y operación. **Fase cero: sin código** — todo lo siguiente es diseño previsto, no implementado.

## Patrones aplicados

| Patrón | Dónde se usa | Por qué |
|---|---|---|
| **MVC en capas** (Spring Boot) | Backend: `api` (controladores) → `application` (casos de uso) → `domain` (entidades y reglas RN) → `infrastructure` (repositorios, adaptadores) | Separa las reglas de negocio del HTTP y de la persistencia; permite testear las RN sin levantar la API. Coherente con el monolito de `02_descripcion_general.md`. |
| **API REST/JSON** | Todos los endpoints `/api/**` | El frontend estático sin framework consume JSON; contrato simple, auditable y testeable con curl. |
| **Frontend estático sin framework JS** | `frontend/` compilado con Vite a HTML/CSS/JS estático | Velocidad de entrega y superficie de ataque mínima; sin runtime de framework que mantener (stack obligatorio). |
| **DTO + validación en el borde** | Controladores reciben DTOs con validación (Jakarta Validation) | Nunca se acepta un objeto de dominio directamente desde el cliente; primera línea de validación de input. |
| **Adaptadores de integración** (puertos y adaptadores a nivel grueso) | Servicios externos (email, Mercado Pago, ARCA) detrás de interfaces en `infrastructure/integrations` | Permite cambiar de proveedor o desactivar una integración sin tocar la lógica de negocio — clave para el estatus «fuera del MVP» de WhatsApp/ARCA y para la decisión pendiente de Mercado Pago (PQ-11). |
| **Cola interna de recordatorios** | Job programado (p. ej. Spring `@Scheduled`) + tabla `Recordatorio` | No requiere broker externo en el MVP — **Suposición:** suficiente para un solo consultorio. |
| **Idempotencia por `clave_externa`** | Creación de turno (RN-13) y movimientos de caja (RN-25) | Reintentos sin duplicados; ver sección propia. |
| **Registro de auditoría append-only** | Tabla `AuditoriaLog` con UPDATE/DELETE revocados a nivel de base de datos | Requisito Ley 25.326 (RN-31); nadie, ni el admin, altera el log. |

## Estructura de directorios

```
Global_Odontologia/
├── backend/                        # Java 17 + Spring Boot + Gradle (wrapper incluido)
│   ├── build.gradle(.kts)          # Suposición: Gradle DSL sin definir (Groovy o Kotlin)
│   ├── settings.gradle(.kts)
│   └── src/
│       ├── main/java/…/
│       │   ├── api/                # Controladores REST, DTOs, mapeadores, errores HTTP
│       │   ├── application/        # Casos de uso / servicios (orquestación, transacciones)
│       │   ├── domain/             # Entidades, reglas de negocio (RN), excepciones de dominio
│       │   └── infrastructure/
│       │       ├── persistence/    # Repositorios (Spring Data), esquemas de auditoría
│       │       ├── integrations/   # Adaptadores: email, Mercado Pago (futuro), ARCA (futuro)
│       │       ├── security/       # Autenticación, RBAC, token de paciente
│       │       └── jobs/           # Programación de recordatorios y respaldos
│       ├── main/resources/         # application.yml, migraciones (Suposición: Flyway)
│       └── test/java/              # tests mínimos (ver «Estrategia de testing»)
├── frontend/                       # HTML + CSS + TypeScript vanilla (compilado con Vite)
│   ├── index.html / pages/         # vistas públicas (reserva) y privadas (login, agenda…)
│   ├── src/
│   │   ├── views/                  # una vista por pantalla (agenda, ficha, caja…)
│   │   ├── components/             # piezas reutilizables (tabla de turnos, calendario…)
│   │   ├── services/               # lógica de pantalla y estado
│   │   ├── api-client/             # wrapper de fetch: base URL, token, errores, reintentos idempotentes
│   │   └── shared/                 # estilos, utilidades, tipos TS compartidos
│   └── vite.config.ts
├── docker/                         # Dockerfiles y docker-compose.yml (app + PostgreSQL)
├── docs/discovery/                 # investigación de mercado (insumo, no código)
├── knowledge-base/                 # esta documentación
└── .active-orchestrator-state.json # estado del orquestador (no es parte del producto)
```

**Suposición:** los nombres de paquetes `domain/application/infrastructure/api` siguen el patrón por capas; si al implementar se elige una estructura hexagonal estricta (ports/adapters), el contenido es el mismo y cambian solo los nombres.

## Seguridad

- **Autenticación (personal)**: login con contraseña hasheada y sesión/token con expiración (RN-33). **Suposición:** la elección entre **JWT stateless** y **sesión server-side** (Spring Security + cookie `httpOnly`) se toma al iniciar la implementación, criterio: simplicidad para un solo dev, sin flujo de refresh tokens complejo. Ambas opciones son compatibles con la API REST descrita.
- **Autorización**: RBAC simple rol → permisos contra la matriz de `03_actores_y_roles.md`, **denegación por defecto** (RN-30). Caja exclusiva del Odontólogo/Administrador (RN-24).
- **Validación de input**: Jakarta Validation en DTOs + validación de reglas de negocio en el servidor (solapamiento, anticipación mínima, etc. — nunca solo en el cliente).
- **Token de paciente**: links de autogestión con tokens aleatorios de alta entropía (**Suposición:** ≥ 128 bits), de un solo turno, con expiración; sin identificadores incrementales adivinables (RN-32). El paciente **no** tiene credenciales (PQ-09 con supuesto actual: sin login).
- **Cifrado**: TLS en tránsito (**Suposición:** obligatorio en despliegue real; HTTP local aceptable en dev) y cifrado en reposo de datos sensibles según RN-29 (**Suposición:** cifrado de tablas/campos clínicos, p. ej. anamnesis y adjuntos — decisión técnica a confirmar al implementar).
- **Secrets management**: nunca en el repositorio; variables de entorno (tabla abajo). **Suposición:** archivo `.env` local ignorado por git + secrets de docker-compose; sin gestor de secrets en la nube (no hay cloud obligatoria).
- **Trazabilidad de acceso**: todo acceso a fichas clínicas y toda transición de Turno/MovimientoCaja genera registro en `AuditoriaLog` (RN-19, RN-31); el log es visible solo en lectura para el admin.
- **API pública de reserva**: rate limiting, validación de datos y **Suposición:** captcha opcional (RN-34); sin login porque la reserva 24/7 es imprescindible del MVP.

## Idempotencia y auditoría append-only

**Idempotencia** (mínimo obligatorio, exento de deuda técnica):

- `Turno.clave_externa` y `MovimientoCaja.clave_externa` con restricción **UNIQUE** en PostgreSQL.
- Comportamiento: una reintentada con la misma clave **devuelve el recurso existente** (respuesta HTTP 200 con indicador de duplicado), nunca crea un segundo registro.
- Cubre reintentos de red, doble click y — cuando existan — reenvíos de webhook (RN-13, RN-25).

**Auditoría append-only**:

- La aplicación solo tiene privilegio de **INSERT** sobre `AuditoriaLog`; UPDATE y DELETE están revocados a nivel de base de datos (RN-31).
- Registros con actor (`USUARIO | PACIENTE_TOKEN | SISTEMA`), acción, recurso, recurso_id y resumen antes/después (JSONB).
- Índices por `(recurso, recurso_id)`, `(fecha)` y `(usuario_id, fecha)` para las consultas de trazabilidad.

## Variables de entorno

| Variable | Descripción | Ejemplo | Sensible |
|---|---|---|---|
| `DB_URL` | JDBC URL de PostgreSQL | `jdbc:postgresql://localhost:5432/global_odonto` | N |
| `DB_USER` | Usuario de la base de datos | `odonto_app` | N |
| `DB_PASSWORD` | Contraseña de la base de datos | — | **Y** |
| `DATA_ENCRYPTION_KEY` | Clave AES-256-GCM de cifrado de datos personales (Base64 de 32 bytes, p. ej. `openssl rand -base64 32`); sin default, la app no arranca sin ella (C-05) | — | **Y** |
| `DATA_HMAC_KEY` | Clave HMAC-SHA256 del índice ciego del DNI (Base64 de ≥ 32 bytes); sin default (C-05) | — | **Y** |
| `APP_PORT` | Puerto del backend | `8080` | N |
| `AUTH_SECRET` | Secreto de firma de token/sesión (**Suposición:** solo si se elige JWT) | — | **Y** |
| `FRONTEND_BASE_URL` | Base del frontend para armar links de reserva/autogestión | `http://localhost:5173` | N |
| `SMTP_HOST` / `SMTP_PORT` | Servidor de correo para recordatorios (**Suposición:** proveedor SMTP) | `smtp.example.com` / `587` | N |
| `SMTP_USER` / `SMTP_PASSWORD` | Credenciales SMTP | — | **Y** |
| `MAIL_FROM` | Remitente visible de los emails | `agenda@consultorio.example` | N |
| `BACKUP_DIR` | Directorio de respaldos de BD (RN-35) | `/var/backups/global_odonto` | N |

## Estrategia de testing (mínimo, velocidad de entrega)

Prioridad confirmada: velocidad con deuda técnica deliberada, **excepto** seguridad, auditoría e idempotencia (`01_vision_y_objetivos.md`). En consecuencia:

- **Obligatorio**: unit tests de las RN críticas — solapamiento (RN-01), idempotencia (RN-13, RN-25), máquina de estados (RN-08), denegación por defecto del RBAC (RN-30) y restricción append-only del log (RN-31). Son las que cuestan caro romper.
- **Obligatorio**: una prueba de integración por flujo crítico (reserva pública, cobro) contra **PostgreSQL real en Docker** (**Suposición:** Testcontainers o compose de test).
- **Aceptado como deuda técnica**: sin suite E2E automatizada en el MVP; checklist manual de humo por release (**Suposición:** definida al iniciar el desarrollo).
- No se exige cobertura de porcentaje; se protege lo crítico.

## Despliegue (local / Docker)

- **Suposición:** `docker-compose` con **PostgreSQL + backend** (y frontend estático servido por el propio Spring Boot, para simplificar — alternativa: nginx estático).
- Migraciones de esquema ejecutadas al arrancar (**Suposición:** Flyway).
- Respaldo periódico de BD por job interno o script del contenedor (RN-35; **Suposición:** diario, retención 30 días).
- **Sin CI/CD obligatoria**: build y tests se corren localmente (**Suposición:** pipeline opcional como mejora posterior; coherente con prioridad de velocidad).
- No hay despliegue a cloud obligatorio; un despliegue real en servidor es decisión futura (**Suposición:** fuera del alcance inicial).
