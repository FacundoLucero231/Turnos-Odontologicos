/**
 * Cambio de estado de un turno (`PATCH /api/turnos/{id}/estado`, C-10 design D6).
 *
 * El servidor es la autoridad de la máquina de estados (RN-08): esta capa solo
 * envía el estado pedido y propaga el `ErrorApi` (409 `TRANSICION_INVALIDA`,
 * 404, 403). Repetir el estado vigente es idempotente en el servidor (200).
 */
import { enviar } from '../api-client/cliente-api';
import type { EstadoTurno } from '../shared/tipos';

/** Estados que el personal puede pedir desde la agenda. */
export type EstadoDestino = Exclude<EstadoTurno, 'RESERVADO'>;

/** Transiciones válidas por estado de origen (copia de UX de design D6; el servidor revalida). */
export const DESTINOS_POR_ESTADO: Readonly<Record<EstadoTurno, readonly EstadoDestino[]>> = {
  RESERVADO: ['CONFIRMADO', 'AUSENTE', 'CANCELADO'],
  CONFIRMADO: ['ATENDIDO', 'AUSENTE', 'CANCELADO'],
  ATENDIDO: [],
  AUSENTE: [],
  CANCELADO: [],
};

export async function cambiarEstadoTurno(id: number, estado: EstadoDestino): Promise<void> {
  await enviar<unknown>('PATCH', `/api/turnos/${String(id)}/estado`, { estado });
}
