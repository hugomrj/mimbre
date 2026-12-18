// app.js - Punto de entrada de Mimbre
// Este archivo NO define lógica, solo orquesta el arranque.

document.addEventListener('DOMContentLoaded', () => {
    // 1. Preferencias del usuario (tema + paleta)
    const savedTheme = localStorage.getItem('mimbre-theme') || 'dark';
    let savedPalette = localStorage.getItem('mimbre-palette') || 'cyan';
    // Restaura Cyan una sola vez tras retirar Sunset y deshacer la migración a Bordó.
    if (!localStorage.getItem('mimbre-paleta-restaurada-cyan')) {
        if (savedPalette === 'bordo' || savedPalette === 'sunset') {
            savedPalette = 'cyan';
            localStorage.setItem('mimbre-palette', 'cyan');
        }
        localStorage.setItem('mimbre-paleta-restaurada-cyan', '1');
    }
    applyTheme(savedTheme, false);
    applyPalette(savedPalette, false);

    // 2. Sincronizar el menú lateral con la URL actual
    syncActiveMenuWithUrl();

    // 3. Conectar los eventos globales de HTMX
    setupHtmxListeners();

    // 4. Conectar los modales y teclas globales
    setupGlobalListeners();

    if (typeof PagoPanel !== 'undefined') PagoPanel.initAll();
    if (typeof PosManager !== 'undefined') PosManager.init();
    if (typeof Asistente !== 'undefined') Asistente.init();

    console.log('✅ Mimbre inicializado');
});

function setupHtmxListeners() {
    document.body.addEventListener('htmx:afterSettle', function(evt) {
        if (typeof PagoPanel !== 'undefined') PagoPanel.initAll();
        if (typeof PosManager !== 'undefined') PosManager.init();
        if (typeof Asistente !== 'undefined') Asistente.init();
        if (evt.target.querySelector('#formVenta') && typeof VentaManager !== 'undefined') VentaManager.reset();
        if (evt.target.querySelector('#formCompra') && typeof CompraManager !== 'undefined') CompraManager.reset();
        syncActiveMenuWithUrl();

        const buscador = document.getElementById('globalSearch');
        if (buscador && document.activeElement !== buscador) {
            buscador.value = new URLSearchParams(window.location.search).get('q') || '';
            if (typeof actualizarBotonLimpiarBuscador === 'function') actualizarBotonLimpiarBuscador();
        }
    });

    document.body.addEventListener('htmx:afterRequest', function(evt) {
        if (evt.detail.elt && evt.detail.elt.id === 'btnConfirmarEliminar') {
            cerrarModalEliminacion();
        }
    });
}

function setupGlobalListeners() {
    // Errores de UI: el backend envía HX-Trigger: showToast
    document.addEventListener('showToast', function (evt) {
        const detalle = evt.detail || {};
        if (typeof showToast === 'function') {
            showToast(detalle.message || 'Ocurrió un error', detalle.type || 'error');
        }
    });

    // Cerrar modales al hacer clic afuera
    document.addEventListener('click', function(e) {
        const modalElim = document.getElementById('modalConfirmarEliminacion');
        if (modalElim && e.target === modalElim) cerrarModalEliminacion();
        const modalConfig = document.getElementById('modalConfiguracion');
        if (modalConfig && e.target === modalConfig) closeSettingsModal();
    });

    // ESC para cerrar todo
    document.addEventListener('keydown', function(e) {
        if (e.key === 'Escape') {
            cerrarModalEliminacion();
            closeSettingsModal();
            if (typeof closePageSizeDropdown === 'function') closePageSizeDropdown();
        }
    });
}
