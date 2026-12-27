(function () {
    'use strict';

    function descargarConDialogo(enlace, nombre) {
        return Promise.resolve().then(function () {
            return window.showSaveFilePicker({
                suggestedName: nombre,
                types: [{
                    description: 'Backup de Mimbre',
                    accept: {
                        'application/zip': ['.zip'],
                        'application/octet-stream': ['.mv.db']
                    }
                }]
            });
        }).then(function (destino) {
            return fetch(enlace.href, { credentials: 'same-origin' })
                .then(function (respuesta) {
                    if (!respuesta.ok) throw new Error('No se pudo descargar el backup.');
                    return respuesta.blob();
                })
                .then(function (blob) {
                    return destino.createWritable().then(function (escritura) {
                        return escritura.write(blob)
                            .then(function () { return escritura.close(); });
                    });
                });
        }).catch(function (error) {
            if (error && error.name === 'AbortError') return;
            // Si el navegador no pudo usar el selector, dejamos la descarga normal.
            window.location.href = enlace.href;
        });
    }

    document.addEventListener('click', function (evento) {
        if (evento.defaultPrevented || evento.button !== 0
                || evento.metaKey || evento.ctrlKey || evento.shiftKey || evento.altKey) {
            return;
        }
        var enlace = evento.target.closest('[data-download-backup]');
        if (!enlace) return;
        if (typeof window.showSaveFilePicker !== 'function') return;

        evento.preventDefault();
        descargarConDialogo(enlace, enlace.getAttribute('data-download-backup'));
    });
})();
