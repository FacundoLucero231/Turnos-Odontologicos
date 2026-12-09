# agenda-ui Specification

## Purpose

Comportamiento visible de la sección de agenda autenticada del frontend: consulta diaria/semanal de turnos por profesional, alta de turno con duración derivada de la prestación, manejo del 409 de solapamiento con el turno en conflicto, alta idempotente ante doble envío, bloqueos de franja, transiciones/reprogramación de estado y sobreturno restringido al ADMIN, todo consumiendo un contrato de datos de agenda intercambiable (adaptador mock mientras no exista la API real de C-10).

## Requirements

### Requirement: Vista de agenda diaria y semanal con turnos posicionados
La sección de agenda SHALL mostrar la agenda en vista diaria (fecha seleccionada, por defecto hoy) y semanal (7 días desde esa fecha), posicionando cada turno según su hora de inicio y duración, e SHALL incluir control para cambiar de día/semana y de vista; la grilla SHALL ser responsiva mobile-first sin scroll horizontal en pantallas angostas (US-001).

#### Scenario: Vista diaria
- **WHEN** se abre la agenda en vista diaria sobre una fecha con tres turnos del día
- **THEN** se muestran exactamente esos tres turnos en su franja horaria y no hay turnos de otros días

#### Scenario: Vista semanal
- **WHEN** se cambia a la vista semanal sobre una fecha
- **THEN** se muestran los turnos de los 7 días desde esa fecha, agrupados por día

#### Scenario: Pantalla móvil
- **WHEN** se abre la agenda en un viewport angosto (móvil)
- **THEN** la grilla y los controles siguen siendo usables sin scroll horizontal

### Requirement: Filtro por profesional y distinción visual por estado
La vista SHALL permitir filtrar la agenda por profesional (incluida la opción «todos») y SHALL distinguir cada turno por su estado (`RESERVADO | CONFIRMADO | ATENDIDO | AUSENTE | CANCELADO`) mediante color y/o etiqueta visibles, sin que dos estados compartan la misma apariencia (US-001, RN-08).

#### Scenario: Filtro por profesional
- **WHEN** se selecciona un profesional en el filtro
- **THEN** solo se muestran los turnos de ese profesional y los demás desaparecen de la vista

#### Scenario: Turnos con estados distintos
- **WHEN** la agenda contiene turnos en estados distintos (p. ej. RESERVADO y CANCELADO)
- **THEN** cada turno se pinta con la apariencia que lo identifica y su estado es legible en la tarjeta

### Requirement: Alta de turno con duración derivada de la prestación
El formulario de creación de turno SHALL recoger paciente, prestación, profesional y fecha/hora de inicio; al enviar, el turno creado SHALL ocupar desde el inicio hasta `inicio + Prestacion.duracion_min` (RN-02) y SHALL aparecer en la agenda en `RESERVADO` con origen `ADMIN` (US-002).

#### Scenario: Creación con prestación de 30 minutos
- **GIVEN** una prestación de 30 minutos y un inicio 2026-12-10T10:00:00-03:00
- **WHEN** se envía el alta con datos válidos
- **THEN** la agenda muestra el nuevo turno de 10:00 a 10:30 en estado RESERVADO

#### Scenario: Cambio de prestación cambia la duración
- **WHEN** en el formulario se cambia la prestación elegida por otra de distinta duración
- **THEN** el horario de fin informado se recalcula según la duración de la nueva prestación

### Requirement: Selección de paciente existente en el alta
El formulario de alta SHALL permitir elegir un paciente existente mediante búsqueda en una lista de pacientes (por nombre y/o documento) y MUST NO permitir enviar el alta sin un paciente seleccionado (US-002).

#### Scenario: Búsqueda de paciente
- **WHEN** se escribe un nombre en el buscador de pacientes
- **THEN** la lista muestra solo los pacientes que coinciden y el alta toma el paciente elegido

#### Scenario: Sin paciente seleccionado
- **WHEN** se intenta enviar el alta sin haber elegido paciente
- **THEN** el envío se impide con un mensaje de validación y no se crea ningún turno

### Requirement: Rechazo visible de solapamiento con el turno en conflicto
Ante un `409` con `codigo = TURNO_SOLAPADO` de la fuente de datos, la vista SHALL mostrar el error y el turno en conflicto (fecha/hora, paciente y profesional) y MUST NO crear el turno ni alterar la agenda; la vista MUST NO decidir por cuenta propia si dos rangos se superpongan — la autoridad de esa decisión es la fuente de datos (RN-01, regla dura 12, Flujo 3).

#### Scenario: Alta solapada rechazada
- **GIVEN** un turno activo del profesional de 10:00 a 10:30
- **WHEN** se envía un alta del mismo profesional de 10:15 a 10:45 y la fuente responde 409 TURNO_SOLAPADO
- **THEN** la vista muestra el conflicto con los datos del turno que pisa y la agenda queda sin cambios

#### Scenario: La vista no bloquea creaciones válidas por cuenta propia
- **WHEN** la fuente de datos acepta un alta cuyo rango la vista podría considerar ocupado (p. ej. porque el turno que lo ocupaba está CANCELADO)
- **THEN** la vista muestra el turno creado en lugar de rechazarlo con una validación propia

### Requirement: Alta idempotente ante doble envío
El envío del alta SHALL reutilizar la misma `clave_externa` mientras la operación siga pendiente; cuando la fuente devuelva el turno ya existente con `duplicado = true`, la vista SHALL informar que el turno ya fue creado y MUST NO mostrar ni registrar un turno duplicado; una nueva operación posterior SHALL usar una `clave_externa` nueva (RN-13, regla dura 4).

#### Scenario: Doble click en «Crear turno»
- **WHEN** el usuario hace doble click en el botón de envío del alta
- **THEN** se crea un único turno y la agenda lo muestra una sola vez

#### Scenario: Reintento tras fallo de red
- **GIVEN** un alta que falló por red antes de confirmar
- **WHEN** el usuario reintenta el mismo alta
- **THEN** se reenvía la misma `clave_externa` y, si el primer envío había llegado, se informa «turno ya creado» sin duplicado

### Requirement: Bloqueo de franja con motivo
La agenda SHALL permitir crear un bloqueo (fecha + rango horario + motivo) que se visualice en la vista, excluya esos horcos de la disponibilidad y NO altere los turnos ya existentes; el control de bloqueo SHALL ser operable solo para el rol ADMIN (US-003, RN-03, RN-04).

#### Scenario: ADMIN crea un bloqueo
- **WHEN** un ADMIN crea un bloqueo de 09:00 a 13:00 con motivo en una fecha
- **THEN** la franja aparece marcada como bloqueada en la agenda y las altas posteriores en esa franja son rechazadas, manteniendo intactos los turnos existentes

#### Scenario: ASISTENTE no opera el bloqueo
- **WHEN** un usuario con rol ASISTENTE intenta usar el control de bloqueo
- **THEN** el control no es operable para su rol y, si la operación llegara a la fuente de datos, el 403 se muestra sin crear el bloqueo

### Requirement: Transiciones de estado según la máquina de estados
La vista SHALL ofrecer sobre cada turno las transiciones válidas según la máquina de estados (`RESERVADO → CONFIRMADO | CANCELADO | AUSENTE`, `CONFIRMADO → ATENDIDO | CANCELADO | AUSENTE | RESERVADO`, `AUSENTE → RESERVADO`, terminales `ATENDIDO`/`CANCELADO`) y, si la fuente responde `409 TRANSICION_INVALIDA`, SHALL mostrar el error dejando el turno en su estado original (US-004, RN-08).

#### Scenario: Confirmar un turno RESERVADO
- **WHEN** se confirma un turno en estado RESERVADO
- **THEN** el turno queda en CONFIRMADO en la agenda con su apariencia actualizada

#### Scenario: Transición inválida rechazada
- **WHEN** se solicita una transición desde un estado terminal (p. ej. ATENDIDO → RESERVADO) y la fuente responde 409 TRANSICION_INVALIDA
- **THEN** la vista muestra el error y el turno conserva su estado original

### Requirement: Reprogramación con aviso de trazabilidad al original
La acción de reprogramar SHALL avisar antes de confirmar que cancela el turno original y crea uno nuevo vinculado a él; tras el éxito, la agenda SHALL mostrar el original en `CANCELADO` y el turno nuevo con la trazabilidad al original (US-004, RN-11).

#### Scenario: Reprogramación confirmada
- **WHEN** el usuario confirma la reprogramación de un turno a otra fecha/hora
- **THEN** el turno original aparece cancelado y el nuevo aparece creado con referencia al original

#### Scenario: Reintento de reprogramación
- **WHEN** la misma reprogramación se reintenta con la misma `clave_externa`
- **THEN** se devuelve el turno nuevo ya creado (sin segundo turno) y la vista lo informa como duplicado

### Requirement: Sobreturno exclusivo del ADMIN
El control de sobreturno SHALL ser operable únicamente para el rol ADMIN: para ASISTENTE no habilita el alta como sobreturno y, si la fuente responde `403 ACCESO_DENEGADO`, la vista lo muestra sin crear el turno; un turno creado como sobreturno SHALL identificarse visualmente en la agenda (US-005, RN-04, regla 5).

#### Scenario: ADMIN sobreturna fuera del horario
- **WHEN** un ADMIN crea un turno marcado como sobreturno fuera del horario regular
- **THEN** el turno se crea y se muestra marcado como sobreturno en la agenda

#### Scenario: ASISTENTE intenta sobreturnar
- **WHEN** un usuario con rol ASISTENTE envía un alta con sobreturno
- **THEN** se muestra el 403 ACCESO_DENEGADO de la fuente de datos y no se crea el turno

### Requirement: Fuente de datos de agenda intercambiable
La sección de agenda SHALL obtener sus datos (turnos, disponibilidad, prestaciones, pacientes, profesionales y bloqueos) y ejecutar sus operaciones de escritura a través de una única fuente de agenda seleccionable por configuración, de modo que cambiar de fuente no requiera modificar las vistas.

#### Scenario: Cambio de fuente sin tocar las vistas
- **WHEN** se cambia la configuración para apuntar a la API real de agenda
- **THEN** la misma vista consume el nuevo origen a través de la misma fuente, sin cambios en el código de las vistas

### Requirement: Modo mock reproduce el contrato de errores de C-10
Con la fuente mock seleccionada, la agenda y el alta de turnos SHALL funcionar sin llamar a la API de agenda (la sesión del shell sigue siendo la del backend) y SHALL reproducir el contrato de errores de la API futura de C-10: `ProblemDetail` con `codigo`, 409 de solapamiento con turno en conflicto, `clave_externa` con `duplicado = true` y 403 de sobreturno/bloqueo para ASISTENTE (US-002, US-005).

#### Scenario: Funcionamiento sin la API de agenda
- **WHEN** la aplicación se ejecuta con la fuente mock seleccionada
- **THEN** la agenda, el alta con 409 de solapamiento, la idempotencia y las transiciones operan completas usando solo datos en el navegador, sin ninguna llamada a la API de agenda

#### Scenario: Errores con la misma forma que los del backend
- **WHEN** la fuente mock rechaza una operación (solapamiento, transición inválida o sobreturno de ASISTENTE)
- **THEN** la vista recibe un error con `status` y `codigo` idénticos a los que devolvería la API real y lo muestra con el mismo manejo
