/**
 * Idempotencia client-side con `clave_externa` (design D5; RN-13 / RN-25 / DD-07).
 *
 * Regla del scope: un UUID **por operación de escritura**, generado una sola vez
 * y reutilizado si se reintenta la misma acción (doble click, red caída), hasta
 * que la operación concluya con éxito o el backend la rechace definitivamente.
 */

/** Claves pendientes por acción lógica (p. ej. `'turno-crear'`). */
const clavesPendientes = new Map<string, string>();

/** UUID v4 de respaldo para contextos sin `crypto.randomUUID` (no criptográfico: solo idempotencia). */
function uuidAlternativo(): string {
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (caracter) => {
    const azar = (Math.random() * 16) | 0;
    const valor = caracter === 'x' ? azar : (azar & 0x3) | 0x8;
    return valor.toString(16);
  });
}

function generarUuid(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  return uuidAlternativo();
}

/**
 * Devuelve la `clave_externa` de la acción: la genera en la primera llamada y
 * la reutiliza mientras siga pendiente — así el reintento envía la MISMA clave.
 */
export function obtenerClave(accion: string): string {
  const existente = clavesPendientes.get(accion);
  if (existente !== undefined) {
    return existente;
  }
  const clave = generarUuid();
  clavesPendientes.set(accion, clave);
  return clave;
}

/**
 * Libera la clave de la acción: se llama cuando la operación ya no puede
 * duplicarse (2xx del servidor, o rechazo 4xx definitivo). Si algo quedó
 * incierto (5xx / red), la clave SE MANTIENE para que el siguiente reintento
 * siga apuntando al mismo registro.
 */
export function liberarClave(accion: string): void {
  clavesPendientes.delete(accion);
}

/** ¿La acción tiene una clave pendiente? (utilidad para tests/depuración). */
export function hayClavePendiente(accion: string): boolean {
  return clavesPendientes.has(accion);
}
