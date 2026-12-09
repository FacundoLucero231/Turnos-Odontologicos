/**
 * Utilidades DOM mínimas para las vistas sin framework. El texto siempre va por
 * `textContent` (nunca `innerHTML`): los datos del paciente no se interpretan como HTML.
 */

/** Elemento con clase y texto opcionales. */
export function crear<K extends keyof HTMLElementTagNameMap>(
  etiqueta: K,
  clase?: string,
  texto?: string,
): HTMLElementTagNameMap[K] {
  const elemento = document.createElement(etiqueta);
  if (clase !== undefined) {
    elemento.className = clase;
  }
  if (texto !== undefined) {
    elemento.textContent = texto;
  }
  return elemento;
}

/** Botón `type="button"` (no envía formularios por accidente). */
export function crearBoton(clase: string, texto: string): HTMLButtonElement {
  const boton = crear('button', clase, texto);
  boton.type = 'button';
  return boton;
}

/** Campo etiquetado: `<div class="campo"><label for=id>…</label>control</div>`. */
export function campo(etiqueta: string, control: HTMLElement, id: string): HTMLElement {
  const contenedor = crear('div', 'campo');
  const label = crear('label', 'campo__etiqueta', etiqueta);
  label.htmlFor = id;
  control.id = id;
  contenedor.append(label, control);
  return contenedor;
}
