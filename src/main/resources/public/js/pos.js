// Punto de venta: carga por código de barras, cliente y pagos.

const PosManager = {
    app: null,
    items: [],
    ultimaVenta: null,
    step: 1,
    codigoTimer: null,

    init() {
        const app = document.getElementById('posApp');
        if (!app) {
            this.app = null;
            return;
        }
        if (app.dataset.posInit === '1') return;
        app.dataset.posInit = '1';

        this.app = app;
        this.items = [];
        this.ultimaVenta = null;
        this.step = 1;
        this.codigoTimer = null;
        this.cacheElements();
        this.bindEvents();
        if (typeof PagoPanel !== 'undefined') PagoPanel.initAll();
        this.renderItems();
        this.setStep(1);
    },

    cacheElements() {
        this.codigoInput = document.getElementById('posCodigo');
        this.cantidadInput = document.getElementById('posCantidad');
        this.itemsBody = document.getElementById('posItemsBody');
        this.itemsWrap = document.getElementById('posItemsWrap');
        this.sinItems = document.getElementById('posSinItems');
        this.clienteSelect = document.getElementById('posCliente');
        this.modalManual = document.getElementById('posModalManual');
        this.modalCliente = document.getElementById('posModalCliente');
        this.formCliente = document.getElementById('posFormCliente');
        this.clienteError = document.getElementById('posClienteError');
        this.selectProducto = document.getElementById('posSelectProducto');
        this.cantidadManual = document.getElementById('posCantidadManual');
        this.totalLabels = [
            document.getElementById('posTotal'),
            document.getElementById('posTotal2')
        ].filter(Boolean);
    },

    bindEvents() {
        this.codigoInput.addEventListener('keydown', (event) => {
            if (event.key === 'Enter') {
                event.preventDefault();
                this.procesarCodigo();
            }
        });
        this.codigoInput.addEventListener('input', () => this.programarCodigo());

        document.getElementById('posCargaManualBtn')
            .addEventListener('click', () => this.abrirManual());
        document.getElementById('posCerrarManualBtn')
            .addEventListener('click', () => this.cerrarManual());
        document.getElementById('posCancelarManualBtn')
            .addEventListener('click', () => this.cerrarManual());
        document.getElementById('posAgregarManualBtn')
            .addEventListener('click', () => this.agregarManual());

        this.modalManual.addEventListener('click', (event) => {
            if (event.target === this.modalManual) this.cerrarManual();
        });
        this.modalManual.addEventListener('keydown', (event) => {
            if (event.key === 'Escape') this.cerrarManual();
        });

        document.getElementById('posNuevoClienteBtn')
            .addEventListener('click', () => this.abrirCliente());
        document.getElementById('posCerrarClienteBtn')
            .addEventListener('click', () => this.cerrarCliente());
        document.getElementById('posCancelarClienteBtn')
            .addEventListener('click', () => this.cerrarCliente());
        this.formCliente.addEventListener('submit', (event) => {
            event.preventDefault();
            this.guardarCliente();
        });
        this.modalCliente.addEventListener('click', (event) => {
            if (event.target === this.modalCliente) this.cerrarCliente();
        });
        this.modalCliente.addEventListener('keydown', (event) => {
            if (event.key === 'Escape') this.cerrarCliente();
        });

        document.getElementById('posContinuarBtn')
            .addEventListener('click', () => this.irACliente());
        document.getElementById('posVolver1Btn')
            .addEventListener('click', () => this.setStep(1));
        document.getElementById('posConfirmarBtn')
            .addEventListener('click', () => this.confirmarVenta());
        document.getElementById('posCancelarBtn')
            .addEventListener('click', () => this.cancelar());
        document.getElementById('posNuevaVentaBtn')
            .addEventListener('click', () => this.nuevaVenta());
        document.getElementById('posVerDetalleBtn')
            .addEventListener('click', () => this.verDetalle());
        document.getElementById('posImprimirBtn')
            .addEventListener('click', () => this.imprimir());
    },

    programarCodigo() {
        if (this.codigoTimer) {
            window.clearTimeout(this.codigoTimer);
            this.codigoTimer = null;
        }
        const codigo = (this.codigoInput.value || '').trim();
        if (codigo.length < 4) return;
        this.codigoTimer = window.setTimeout(() => {
            this.codigoTimer = null;
            this.procesarCodigo(true);
        }, 350);
    },

    procesarCodigo(auto = false) {
        if (this.codigoTimer) {
            window.clearTimeout(this.codigoTimer);
            this.codigoTimer = null;
        }
        const codigo = (this.codigoInput.value || '').trim();
        if (!codigo) {
            this.codigoInput.focus();
            return;
        }
        const cantidad = this.leerCantidad(this.cantidadInput.value);
        if (!cantidad) {
            this.showToast('Ingresá una cantidad válida.', 'warning');
            return;
        }

        fetch('/api/productos/por-codigo?codigo=' + encodeURIComponent(codigo))
            .then(response => {
                if (response.status === 404) {
                    if (auto) return null;
                    throw new Error('No se encontró un producto activo con ese código de barras.');
                }
                if (!response.ok) {
                    throw new Error('No se pudo buscar el producto.');
                }
                return response.json();
            })
            .then(producto => {
                if (!producto) return;
                if ((this.codigoInput.value || '').trim() !== codigo) return;
                if (this.agregarProducto({
                    id: producto.id,
                    nombre: producto.nombre,
                    precio: producto.precioVenta,
                    stock: producto.stock,
                    stockMinimo: producto.stockMinimo
                }, cantidad)) {
                    this.codigoInput.value = '';
                    this.cantidadInput.value = '1';
                }
                this.codigoInput.focus();
            })
            .catch(error => {
                if (auto) return;
                this.showToast(error.message, 'error');
                this.codigoInput.select();
                this.codigoInput.focus();
            });
    },

    agregarProducto(producto, cantidad) {
        if (!producto || !producto.id) {
            this.showToast('Producto inválido.', 'error');
            return false;
        }
        const stock = Number(producto.stock) || 0;
        if (stock <= 0) {
            this.showToast(`"${producto.nombre}" no tiene stock disponible.`, 'error');
            return false;
        }

        const existente = this.items.find(item => item.id === Number(producto.id));
        const cantidadActual = existente ? existente.cantidad : 0;
        if (cantidadActual + cantidad > stock) {
            this.showToast(`Stock insuficiente para "${producto.nombre}". Disponible: ${stock}.`, 'error');
            return false;
        }

        if (existente) {
            existente.cantidad += cantidad;
            existente.subtotal = existente.cantidad * existente.precio;
        } else {
            const precio = Number(producto.precio) || 0;
            this.items.push({
                id: Number(producto.id),
                nombre: producto.nombre,
                precio: precio,
                stock: stock,
                stockMinimo: Number(producto.stockMinimo) || 0,
                cantidad: cantidad,
                subtotal: cantidad * precio
            });
        }
        this.renderItems();
        return true;
    },

    cambiarCantidad(id, valor) {
        const item = this.items.find(i => i.id === Number(id));
        if (!item) return;
        const cantidad = this.leerCantidad(valor);
        if (!cantidad) {
            this.showToast('Ingresá una cantidad válida.', 'warning');
            this.renderItems();
            return;
        }
        if (cantidad > item.stock) {
            this.showToast(`Stock insuficiente. Disponible: ${item.stock}.`, 'error');
            this.renderItems();
            return;
        }
        item.cantidad = cantidad;
        item.subtotal = item.cantidad * item.precio;
        this.renderItems();
    },

    eliminarItem(id) {
        this.items = this.items.filter(item => item.id !== Number(id));
        this.renderItems();
    },

    leerCantidad(valor) {
        const cantidad = Number(valor);
        if (!Number.isInteger(cantidad) || cantidad <= 0) return null;
        return cantidad;
    },

    renderItems() {
        if (!this.itemsBody) return;
        if (this.items.length === 0) {
            this.itemsBody.innerHTML = '';
            this.itemsWrap.style.display = 'none';
            this.sinItems.style.display = '';
            this.actualizarTotal();
            return;
        }

        this.itemsWrap.style.display = '';
        this.sinItems.style.display = 'none';
        this.itemsBody.innerHTML = this.items.map(item => {
            const restante = item.stock - item.cantidad;
            const stockClass = restante <= 0
                ? 'pos-stock pos-stock--out'
                : (restante <= item.stockMinimo ? 'pos-stock pos-stock--low' : 'pos-stock');
            return `
                <tr class="pos-item-row">
                    <td><strong>${escapeHtml(item.nombre)}</strong></td>
                    <td style="text-align: center;">
                        <input type="number" class="form-control pos-qty-input"
                               value="${item.cantidad}" min="1" step="1"
                               data-pos-item="${item.id}"
                               onchange="PosManager.cambiarCantidad(${item.id}, this.value)">
                    </td>
                    <td style="text-align: right;">${this.formatearMiles(item.precio)}</td>
                    <td style="text-align: right;"><strong>${this.formatearMiles(item.subtotal)}</strong></td>
                    <td style="text-align: center;">
                        <span class="${stockClass}">Quedan ${restante}</span>
                    </td>
                    <td>
                        <button type="button" class="row-action-btn"
                                onclick="PosManager.eliminarItem(${item.id})"
                                title="Quitar producto">
                            <i class="fas fa-trash-alt" style="color: #F43F5E;"></i>
                        </button>
                    </td>
                </tr>`;
        }).join('');
        this.actualizarTotal();
    },

    total() {
        return this.items.reduce((suma, item) => suma + item.subtotal, 0);
    },

    actualizarTotal() {
        const total = this.total();
        this.totalLabels.forEach(label => {
            label.textContent = this.formatearGs(total);
        });
        if (typeof PagoPanel !== 'undefined') {
            PagoPanel.setTotal('pagoPanelPos', total);
        }
    },

    formatearMiles(valor) {
        return Math.round(Number(valor) || 0).toLocaleString('es-PY');
    },

    formatearGs(valor) {
        return this.formatearMiles(valor);
    },

    setStep(step) {
        this.step = step;
        const secciones = ['posStep1', 'posStep2', 'posSuccess'];
        secciones.forEach((id, index) => {
            const seccion = document.getElementById(id);
            if (seccion) seccion.style.display = (index + 1 === step || id === 'posSuccess' && step === 3) ? '' : 'none';
        });

        document.querySelectorAll('#posSteps .pos-step-item').forEach(item => {
            const numero = Number(item.dataset.posStep);
            item.classList.toggle('active', numero === step);
            item.classList.toggle('done', numero < step);
        });

        if (step === 1 && this.codigoInput) {
            window.setTimeout(() => this.codigoInput.focus(), 0);
        }
        if (step === 2) {
            const panel = typeof PagoPanel !== 'undefined' ? PagoPanel.get('pagoPanelPos') : null;
            if (panel) {
                const monto = panel.root.querySelector(
                    'input[name="pagoMontoRecibido"]:not([type="hidden"]), input[name="pagoMonto"]:not([type="hidden"])');
                if (monto) window.setTimeout(() => monto.focus(), 0);
            }
        }
    },

    irACliente() {
        if (this.items.length === 0) {
            this.showToast('Agregá al menos un producto antes de continuar.', 'warning');
            return;
        }
        if (typeof PagoPanel === 'undefined') {
            this.showToast('No se pudo cargar el panel de pagos.', 'error');
            return;
        }
        PagoPanel.reiniciar('pagoPanelPos', this.total());
        PagoPanel.agregarFila('pagoPanelPos');
        this.setStep(2);
    },

    confirmarVenta() {
        if (!this.clienteSelect.value) {
            this.showToast('Seleccioná un cliente.', 'warning');
            return;
        }
        if (this.items.length === 0) {
            this.showToast('Agregá al menos un producto.', 'warning');
            return;
        }
        const validacion = PagoPanel.validar('pagoPanelPos');
        if (!validacion.ok) {
            this.showToast(validacion.message, 'warning');
            return;
        }

        const boton = document.getElementById('posConfirmarBtn');
        boton.disabled = true;
        const payload = {
            clienteId: Number(this.clienteSelect.value),
            condicion: 'Contado',
            detalles: this.items.map(item => ({
                productoId: item.id,
                cantidad: item.cantidad,
                precioUnitario: item.precio
            })),
            pagos: PagoPanel.getPagos('pagoPanelPos')
        };

        fetch('/api/ventas', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(payload)
        })
            .then(async response => {
                const data = await response.json().catch(() => ({}));
                if (!response.ok) {
                    throw new Error(data.message || 'No se pudo registrar la venta.');
                }
                return data;
            })
            .then(venta => {
                this.ultimaVenta = venta;
                document.getElementById('posFacturaNumero').textContent = venta.numeroFactura || '-';
                document.getElementById('posSuccessTotal').textContent = this.formatearGs(venta.montoTotal);
                this.setStep(3);
            })
            .catch(error => {
                this.showToast(error.message || 'No se pudo registrar la venta.', 'error');
            })
            .finally(() => {
                boton.disabled = false;
            });
    },

    cancelar() {
        if (this.items.length > 0 && !window.confirm('¿Descartar la venta actual?')) return;
        this.nuevaVenta();
        this.showToast('Venta descartada.', 'warning');
    },

    nuevaVenta() {
        this.items = [];
        this.ultimaVenta = null;
        if (this.codigoTimer) {
            window.clearTimeout(this.codigoTimer);
            this.codigoTimer = null;
        }
        this.codigoInput.value = '';
        this.cantidadInput.value = '1';
        this.renderItems();
        if (typeof resetVanillaSelect === 'function') resetVanillaSelect('posCliente');
        if (this.clienteSelect) this.clienteSelect.value = '';
        if (typeof PagoPanel !== 'undefined') {
            PagoPanel.limpiar('pagoPanelPos');
            PagoPanel.setTotal('pagoPanelPos', 0);
        }
        this.setStep(1);
    },

    verDetalle() {
        if (!this.ultimaVenta) return;
        if (typeof htmx !== 'undefined') {
            htmx.ajax('GET', '/ui/ventas/detalle?id=' + this.ultimaVenta.id, {
                target: '#id-main',
                swap: 'innerHTML'
            });
        }
    },

    imprimir() {
        if (!this.ultimaVenta) return;
        window.open('/ui/ventas/reporte/' + this.ultimaVenta.id, '_blank');
    },

    abrirManual() {
        this.modalManual.classList.add('active');
        window.setTimeout(() => this.selectProducto.focus(), 0);
    },

    cerrarManual() {
        if (this.modalManual) this.modalManual.classList.remove('active');
        if (this.cantidadManual) this.cantidadManual.value = '1';
        if (typeof resetVanillaSelect === 'function') resetVanillaSelect('posSelectProducto');
        if (this.codigoInput) this.codigoInput.focus();
    },

    agregarManual() {
        const opcion = this.selectProducto.options[this.selectProducto.selectedIndex];
        if (!opcion || !opcion.value) {
            this.showToast('Seleccioná un producto.', 'warning');
            return;
        }
        const cantidad = this.leerCantidad(this.cantidadManual.value);
        if (!cantidad) {
            this.showToast('Ingresá una cantidad válida.', 'warning');
            return;
        }
        const agregado = this.agregarProducto({
            id: Number(opcion.value),
            nombre: opcion.dataset.nombre,
            precio: Number(opcion.dataset.precio),
            stock: Number(opcion.dataset.stock),
            stockMinimo: Number(opcion.dataset.stockMinimo)
        }, cantidad);
        if (agregado) {
            this.cerrarManual();
        }
    },

    abrirCliente() {
        this.formCliente.reset();
        this.clienteError.textContent = '';
        this.modalCliente.classList.add('active');
        window.setTimeout(() => document.getElementById('posClienteNombre').focus(), 0);
    },

    cerrarCliente() {
        if (this.modalCliente) this.modalCliente.classList.remove('active');
        if (this.clienteError) this.clienteError.textContent = '';
    },

    guardarCliente() {
        this.clienteError.textContent = '';
        const payload = {
            nombre: document.getElementById('posClienteNombre').value.trim(),
            rucDocumento: document.getElementById('posClienteRuc').value.trim(),
            telefono: document.getElementById('posClienteTelefono').value.trim(),
            email: document.getElementById('posClienteEmail').value.trim(),
            direccion: document.getElementById('posClienteDireccion').value.trim()
        };
        const boton = document.getElementById('posGuardarClienteBtn');
        boton.disabled = true;

        fetch('/api/clientes', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(payload)
        })
            .then(async response => {
                const data = await response.json().catch(() => ({}));
                if (!response.ok) {
                    throw new Error(data.message || 'No se pudo guardar el cliente.');
                }
                return data;
            })
            .then(cliente => {
                const opcion = document.createElement('option');
                opcion.value = cliente.id;
                opcion.textContent = cliente.nombre + (cliente.rucDocumento ? ' - ' + cliente.rucDocumento : '');
                this.clienteSelect.appendChild(opcion);
                this.clienteSelect.value = String(cliente.id);
                refrescarVanillaSelect(this.clienteSelect);
                this.cerrarCliente();
                this.showToast('Cliente agregado correctamente.', 'success');
            })
            .catch(error => {
                this.clienteError.textContent = error.message || 'No se pudo guardar el cliente.';
                this.showToast(error.message || 'No se pudo guardar el cliente.', 'error');
            })
            .finally(() => {
                boton.disabled = false;
            });
    },

    showToast(message, type = 'error') {
        if (typeof window.showToast === 'function') {
            window.showToast(message, type);
        } else {
            alert(message);
        }
    }
};

function refrescarVanillaSelect(select) {
    if (!select) return;
    const wrapper = select.closest('.vanilla-select-wrapper');
    if (wrapper && wrapper.parentNode) {
        wrapper.parentNode.insertBefore(select, wrapper);
        wrapper.remove();
    }
    delete select.dataset.vanillaInit;
    delete select._vanillaSelect;
    if (typeof initVanillaSelects === 'function') {
        initVanillaSelects();
    }
}
