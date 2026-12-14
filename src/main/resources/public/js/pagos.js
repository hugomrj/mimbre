// Panel reutilizable de pagos para ventas y POS.

function escapeHtml(valor) {
    return String(valor == null ? '' : valor)
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;')
        .replace(/'/g, '&#39;');
}

const PagoPanel = {
    instancias: {},

    initAll() {
        Object.keys(this.instancias).forEach(id => {
            if (!document.getElementById(id)) {
                delete this.instancias[id];
            }
        });
        document.querySelectorAll('[data-pago-panel]').forEach(root => {
            if (root.dataset.pagoPanelInit === '1') return;
            const id = root.id || ('pagoPanelAuto' + Object.keys(this.instancias).length);
            root.id = id;
            root.dataset.pagoPanelInit = '1';
            this.instancias[id] = new PagoPanelInstance(root, id);
        });
    },

    get(id) {
        return this.instancias[id] || null;
    },

    setTotal(id, total) {
        const panel = this.get(id);
        if (panel) panel.setTotal(total);
    },

    reiniciar(id, total) {
        const panel = this.get(id);
        if (panel) panel.reiniciar(total);
    },

    agregarFila(id) {
        const panel = this.get(id);
        if (panel) panel.agregarFila();
    },

    limpiar(id) {
        const panel = this.get(id);
        if (panel) panel.limpiar();
    },

    validar(id) {
        const panel = this.get(id);
        return panel ? panel.validar() : { ok: false, message: 'No se encontró el panel de pagos.' };
    },

    getPagos(id) {
        const panel = this.get(id);
        return panel ? panel.getPagos() : [];
    }
};

class PagoPanelInstance {
    constructor(root, id) {
        this.root = root;
        this.id = id;
        this.tbody = root.querySelector('[data-pago-rows]');
        this.total = 0;
        this.pagos = [];
        const plantilla = root.querySelector('template[data-pago-formas]');
        this.formasPago = plantilla
            ? Array.from(plantilla.content.querySelectorAll('option')).map(opcion => ({
                id: Number(opcion.value),
                nombre: opcion.dataset.nombre || opcion.textContent.trim(),
                esEfectivo: opcion.dataset.esEfectivo === 'true'
            }))
            : [];

        root.addEventListener('click', (event) => {
            const agregar = event.target.closest('[data-pago-agregar-fila]');
            if (agregar) {
                this.agregarFila();
                return;
            }
            const eliminar = event.target.closest('[data-pago-eliminar]');
            if (eliminar) {
                this.eliminar(Number(eliminar.dataset.pagoEliminar));
            }
        });

        if (this.tbody) {
            const actualizar = (event) => {
                const campo = event.target.closest('[data-pago-campo]');
                if (!campo) return;
                if (campo.tagName === 'SELECT' && event.type !== 'change') return;
                const indice = Number(campo.dataset.pagoRow);
                const fila = this.pagos[indice];
                if (!fila) return;

                if (campo.dataset.pagoCampo === 'formaPagoId') {
                    const aplicadoAnterior = this.montoAplicadoDeFila(indice);
                    const seleccion = campo.options[campo.selectedIndex];
                    fila.formaPagoId = Number(campo.value);
                    if (seleccion) {
                        fila.nombre = seleccion.dataset.nombre || seleccion.textContent.trim();
                        fila.esEfectivo = seleccion.dataset.esEfectivo === 'true';
                    }
                    if (fila.esEfectivo) {
                        fila.monto = '';
                        fila.montoRecibido = '';
                    } else {
                        fila.monto = aplicadoAnterior > 0 ? String(aplicadoAnterior) : '';
                        fila.montoRecibido = '';
                    }
                    this.render();
                    this.actualizarResumen();
                    return;
                }

                const nombreCampo = campo.dataset.pagoCampo;
                if (nombreCampo === 'monto' || nombreCampo === 'montoRecibido') {
                    if (event.type === 'change') {
                        const formateado = this.montoInput(campo.value);
                        fila[nombreCampo] = formateado;
                        campo.value = formateado;
                    } else {
                        fila[nombreCampo] = campo.value;
                    }
                } else {
                    fila[nombreCampo] = campo.value;
                }
                this.actualizarResumen();
            };
            this.tbody.addEventListener('input', actualizar);
            this.tbody.addEventListener('change', actualizar);
        }

        this.render();
        this.actualizarResumen();
    }

    agregarFila() {
        if (this.formasPago.length === 0) return;
        const yaHayEfectivo = this.pagos.some(pago => pago.esEfectivo);
        const porDefecto = (!yaHayEfectivo
                ? this.formasPago.find(forma => forma.esEfectivo)
                : null)
            || this.formasPago.find(forma => !forma.esEfectivo)
            || this.formasPago[0];
        const pendiente = Math.max(0, this.total - this.sumarMontos());
        const montoInicial = !porDefecto.esEfectivo && pendiente > 0 ? String(pendiente) : '';
        this.pagos.push({
            formaPagoId: porDefecto.id,
            nombre: porDefecto.nombre,
            esEfectivo: porDefecto.esEfectivo,
            monto: montoInicial,
            montoRecibido: '',
            referencia: ''
        });
        this.render();
        this.actualizarResumen();
    }

    reiniciar(total) {
        this.total = Number(total) || 0;
        this.pagos = [];
        this.render();
        this.actualizarResumen();
    }

    limpiar() {
        this.pagos = [];
        this.render();
        this.actualizarResumen();
    }

    setTotal(total) {
        this.total = Number(total) || 0;
        this.actualizarResumen();
    }

    eliminar(index) {
        if (index < 0 || index >= this.pagos.length) return;
        this.pagos.splice(index, 1);
        this.render();
        this.actualizarResumen();
    }

    render() {
        if (!this.tbody) return;
        if (this.pagos.length === 0) {
            this.tbody.innerHTML = '<tr class="pago-empty"><td colspan="5">Sin pagos registrados.</td></tr>';
            return;
        }

        this.tbody.innerHTML = this.pagos.map((pago, index) => {
            const monto = escapeHtml(this.montoInput(pago.monto));
            const recibido = escapeHtml(this.montoInput(pago.montoRecibido));
            const referencia = escapeHtml(pago.referencia);
            const aplicado = escapeHtml(this.montoInput(this.montoAplicadoDeFila(index)));
            const opciones = this.formasPago.map(forma => `
                <option value="${forma.id}"
                        data-nombre="${escapeHtml(forma.nombre)}"
                        data-es-efectivo="${forma.esEfectivo}"
                        ${Number(forma.id) === Number(pago.formaPagoId) ? 'selected' : ''}>
                    ${escapeHtml(forma.nombre)}
                </option>`).join('');
            const montoCelda = pago.esEfectivo
                ? `<span class="pago-monto-aplicado" data-pago-monto-aplicado="${index}">${aplicado}</span>
                   <input type="hidden" name="pagoMonto" data-pago-monto-hidden="${index}" value="${aplicado}">`
                : `<input type="text" class="form-control pago-input" name="pagoMonto"
                          data-pago-campo="monto" data-pago-row="${index}"
                          value="${monto}" inputmode="decimal">`;
            const recibidoInput = pago.esEfectivo
                ? `<input type="text" class="form-control pago-input" name="pagoMontoRecibido"
                          data-pago-campo="montoRecibido" data-pago-row="${index}"
                          value="${recibido}" placeholder="Recibido" inputmode="decimal">`
                : '<input type="hidden" name="pagoMontoRecibido" value=""><span class="pago-no-aplica">—</span>';

            return `
                <tr class="pago-row">
                    <td>
                        <select class="form-control vanilla-select pago-input"
                                name="pagoFormaPagoId"
                                data-pago-campo="formaPagoId"
                                data-pago-row="${index}">
                            ${opciones}
                        </select>
                    </td>
                    <td>${montoCelda}</td>
                    <td>
                        <input type="text" class="form-control pago-input" name="pagoReferencia"
                               data-pago-campo="referencia" data-pago-row="${index}"
                               value="${referencia}" maxlength="255">
                    </td>
                    <td>${recibidoInput}</td>
                    <td>
                        <button type="button" class="row-action-btn" data-pago-eliminar="${index}"
                                title="Quitar pago">
                            <i class="fas fa-trash-alt" style="color: #F43F5E;"></i>
                        </button>
                    </td>
                </tr>`;
        }).join('');
        if (typeof initVanillaSelects === 'function') {
            initVanillaSelects();
        }
    }

    sumarMontos() {
        return this.pagos.reduce((suma, pago, index) => suma + this.montoAplicadoDeFila(index), 0);
    }

    montosNoEfectivo() {
        return this.pagos.reduce((suma, pago) => {
            return pago.esEfectivo ? suma : suma + this.numero(pago.monto);
        }, 0);
    }

    montoAplicadoDeFila(index) {
        const pago = this.pagos[index];
        if (!pago) return 0;
        if (!pago.esEfectivo) {
            return this.numero(pago.monto);
        }
        const efectivos = this.pagos.filter(fila => fila.esEfectivo).length;
        if (efectivos > 1) {
            return 0;
        }
        return Math.max(0, this.total - this.montosNoEfectivo());
    }

    actualizarResumen() {
        const pagado = this.sumarMontos();
        const saldo = this.total - pagado;
        const vuelto = this.pagos.reduce((suma, pago, index) => {
            if (!pago.esEfectivo) return suma;
            return suma + Math.max(0, this.numero(pago.montoRecibido) - this.montoAplicadoDeFila(index));
        }, 0);

        if (this.tbody) {
            this.pagos.forEach((pago, index) => {
                if (!pago.esEfectivo) return;
                const aplicado = this.montoInput(this.montoAplicadoDeFila(index));
                const visible = this.tbody.querySelector(`[data-pago-monto-aplicado="${index}"]`);
                if (visible) visible.textContent = aplicado || '0';
                const oculto = this.tbody.querySelector(`[data-pago-monto-hidden="${index}"]`);
                if (oculto) oculto.value = aplicado || '0';
            });
        }

        this.escribirResumen('data-pago-total', this.total);
        this.escribirResumen('data-pago-pagado', pagado);
        this.escribirResumen('data-pago-saldo', saldo);
        this.escribirResumen('data-pago-vuelto', vuelto);
    }

    escribirResumen(selector, valor) {
        const elemento = this.root.querySelector(`[${selector}]`);
        if (elemento) {
            elemento.textContent = this.formatearMonto(valor);
        }
    }

    numero(valor) {
        if (valor === null || valor === undefined) return 0;
        if (typeof valor === 'number') {
            return Number.isFinite(valor) ? valor : 0;
        }
        let texto = String(valor).trim();
        if (!texto) return 0;
        texto = texto.replace(/\s/g, '');
        if (texto.includes(',')) {
            texto = texto.replace(/\./g, '').replace(',', '.');
        } else if (/^\d{1,3}(\.\d{3})+$/.test(texto)) {
            texto = texto.replace(/\./g, '');
        }
        const numero = Number(texto);
        return Number.isFinite(numero) ? numero : 0;
    }

    montoInput(valor) {
        const texto = valor === null || valor === undefined ? '' : String(valor).trim();
        if (!texto) return '';
        return this.formatearMonto(texto);
    }

    formatearMonto(valor) {
        return this.numero(valor).toLocaleString('es-PY', {
            maximumFractionDigits: 2,
            minimumFractionDigits: 0
        });
    }

    sincronizarMontos() {
        if (!this.tbody) return;
        this.tbody.querySelectorAll('[data-pago-campo="monto"], [data-pago-campo="montoRecibido"]')
            .forEach(campo => {
                const indice = Number(campo.dataset.pagoRow);
                const fila = this.pagos[indice];
                if (!fila) return;
                const formateado = this.montoInput(campo.value);
                fila[campo.dataset.pagoCampo] = formateado;
                campo.value = formateado;
            });
    }

    validar() {
        this.sincronizarMontos();
        if (this.pagos.length === 0) {
            return { ok: false, message: 'Agregá al menos un medio de pago.' };
        }

        const efectivos = this.pagos.filter(pago => pago.esEfectivo);
        if (efectivos.length > 1) {
            return { ok: false, message: 'Solo podés registrar un pago en efectivo por venta.' };
        }

        const noEfectivo = this.montosNoEfectivo();
        if (noEfectivo > this.total + 0.009) {
            return { ok: false, message: 'Los pagos superan el total de la venta.' };
        }

        for (const pago of this.pagos) {
            if (!pago.formaPagoId) {
                return { ok: false, message: 'Cada pago debe tener una forma de pago.' };
            }
            if (!pago.esEfectivo && this.numero(pago.monto) <= 0) {
                return { ok: false, message: 'El monto de cada pago debe ser mayor a cero.' };
            }
        }

        if (efectivos.length === 1) {
            const indice = this.pagos.indexOf(efectivos[0]);
            const aplicado = this.montoAplicadoDeFila(indice);
            if (aplicado <= 0) {
                return { ok: false, message: 'El pago en efectivo no tiene monto por aplicar.' };
            }
            const recibido = this.numero(efectivos[0].montoRecibido);
            if (recibido < aplicado) {
                return { ok: false, message: 'El efectivo recibido no puede ser menor al monto aplicado.' };
            }
        } else if (Math.abs(noEfectivo - this.total) > 0.009) {
            return { ok: false, message: 'Los pagos deben sumar el total de la venta.' };
        }
        return { ok: true };
    }

    getPagos() {
        this.sincronizarMontos();
        return this.pagos.map((pago, index) => ({
            formaPagoId: Number(pago.formaPagoId),
            monto: this.montoAplicadoDeFila(index),
            montoRecibido: pago.esEfectivo ? this.numero(pago.montoRecibido) : null,
            referencia: pago.referencia ? String(pago.referencia).trim() : null
        }));
    }
}

document.addEventListener('DOMContentLoaded', () => {
    PagoPanel.initAll();
    document.body.addEventListener('htmx:afterSwap', () => PagoPanel.initAll());
});
