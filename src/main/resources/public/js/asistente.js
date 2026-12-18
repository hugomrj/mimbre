// Asistente de consultas del negocio
const Asistente = {
    chart: null,
    ultimaRespuesta: null,
    sugerencias: [],
    page: null,

    init() {
        if (this.chart) {
            this.chart.destroy();
            this.chart = null;
        }
        this.ultimaRespuesta = null;

        this.page = document.getElementById('asistentePage');
        if (!this.page) {
            return;
        }

        this.input = document.getElementById('asistenteInput');
        this.form = document.getElementById('asistenteForm');
        this.autocomplete = document.getElementById('asistenteAutocomplete');
        this.loading = document.getElementById('asistenteLoading');
        this.respuesta = document.getElementById('asistenteRespuesta');
        this.titulo = document.getElementById('asistenteRespuestaTitulo');
        this.icono = document.getElementById('asistenteRespuestaIcono');
        this.monto = document.getElementById('asistenteRespuestaMonto');
        this.texto = document.getElementById('asistenteRespuestaTexto');
        this.detalle = document.getElementById('asistenteRespuestaDetalle');
        this.chartWrap = document.getElementById('asistenteChartWrap');
        this.items = document.getElementById('asistenteItems');
        this.enlace = document.getElementById('asistenteEnlace');
        this.enlaceTexto = document.getElementById('asistenteEnlaceTexto');
        this.botonEnviar = document.getElementById('asistenteEnviar');

        this.sugerencias = Array.from(this.page.querySelectorAll('.asistente-sugerencia'))
            .map(boton => boton.dataset.pregunta || '')
            .filter(Boolean);

        this.page.querySelectorAll('.asistente-sugerencia').forEach(boton => {
            boton.onclick = () => {
                const pregunta = boton.dataset.pregunta || '';
                this.input.value = pregunta;
                this.ocultarAutocompletado();
                this.preguntar(pregunta);
            };
        });

        this.form.onsubmit = evento => {
            evento.preventDefault();
            this.ocultarAutocompletado();
            this.preguntar(this.input.value);
        };

        this.input.oninput = () => this.mostrarAutocompletado(this.input.value);
        this.input.onfocus = () => this.mostrarAutocompletado(this.input.value);
        this.input.onkeydown = evento => {
            if (evento.key === 'Escape') {
                this.ocultarAutocompletado();
            }
        };

        document.getElementById('asistenteLimpiar').onclick = () => {
            this.ultimaRespuesta = null;
            this.respuesta.hidden = true;
            this.input.value = '';
            this.input.focus();
        };
    },

    async preguntar(texto) {
        const pregunta = String(texto || '').trim();
        if (!pregunta) {
            this.input.focus();
            return;
        }

        this.input.value = pregunta;
        this.ocultarAutocompletado();
        this.respuesta.hidden = true;
        this.loading.hidden = false;
        this.botonEnviar.disabled = true;

        try {
            const respuesta = await fetch('/api/asistente/consultar?q=' + encodeURIComponent(pregunta));
            if (!respuesta.ok) {
                throw new Error('No se pudo consultar');
            }
            const data = await respuesta.json();
            this.ultimaRespuesta = data;
            this.render(data);
        } catch (error) {
            this.renderError();
        } finally {
            this.loading.hidden = true;
            this.botonEnviar.disabled = false;
        }
    },

    render(data) {
        this.respuesta.hidden = false;
        this.titulo.textContent = data.titulo || 'Respuesta';
        this.icono.className = 'fas ' + (data.icono || 'fa-circle-info');
        this.monto.textContent = data.montoTexto || '';
        this.texto.textContent = data.texto || '';
        this.detalle.textContent = data.detalle || '';

        this.items.innerHTML = '';
        if (Array.isArray(data.items) && data.items.length) {
            data.items.forEach(item => {
                const li = document.createElement('li');
                li.textContent = item;
                this.items.appendChild(li);
            });
            this.items.hidden = false;
        } else {
            this.items.hidden = true;
        }

        if (data.enlace && data.enlaceTexto) {
            this.enlace.href = data.enlace;
            this.enlaceTexto.textContent = data.enlaceTexto;
            this.enlace.hidden = false;
        } else {
            this.enlace.hidden = true;
            this.enlace.removeAttribute('href');
        }

        this.chartWrap.hidden = true;
        if (this.chart) {
            this.chart.destroy();
            this.chart = null;
        }

        if (data.tipoGrafico && data.tipoGrafico !== 'ninguno'
                && Array.isArray(data.etiquetas) && data.etiquetas.length
                && Array.isArray(data.valores) && data.valores.length) {
            this.chartWrap.hidden = false;
            this.dibujarGrafico(data);
        }
    },

    renderError() {
        this.ultimaRespuesta = null;
        this.render({
            encontrada: false,
            titulo: 'No se pudo consultar',
            texto: 'Hubo un problema al buscar la respuesta. Probá de nuevo.',
            icono: 'fa-circle-info'
        });
    },

    dibujarGrafico(data) {
        const canvas = document.getElementById('asistenteChart');
        if (!canvas) return;

        if (this.chart) {
            this.chart.destroy();
            this.chart = null;
        }

        const primary = cssColor('--primary', '#0891B2');
        const textMain = cssColor('--text-main', '#F8FAFC');
        const textMuted = cssColor('--text-muted', '#94A3B8');
        const border = cssColor('--border-line', '#334155');
        const bgApp = cssColor('--bg-app', '#18181B');
        const palette = [
            cssColor('--chart-5', primary),
            cssColor('--chart-4', primary),
            cssColor('--chart-3', primary),
            cssColor('--chart-2', primary),
            cssColor('--chart-1', primary)
        ];
        const labels = data.etiquetas;
        const values = data.valores.map(Number);
        const formato = valor => Number(valor || 0).toLocaleString('es-PY', { maximumFractionDigits: 0 });

        const tooltip = {
            backgroundColor: bgApp,
            titleColor: textMain,
            bodyColor: textMain,
            borderColor: border,
            borderWidth: 1,
            padding: 10,
            callbacks: { label: ctx => formato(ctx.raw) }
        };

        const scales = {
            x: {
                grid: { display: false },
                ticks: { color: textMuted, font: { family: 'Inter', size: 10 }, maxRotation: 0, autoSkip: true }
            },
            y: {
                beginAtZero: true,
                grid: { color: alpha(border, 0.5) },
                ticks: { color: textMuted, font: { family: 'Inter', size: 10 }, callback: formato }
            }
        };

        const ctx = canvas.getContext('2d');
        if (data.tipoGrafico === 'linea') {
            this.chart = new Chart(ctx, {
                type: 'line',
                data: {
                    labels,
                    datasets: [{
                        data: values,
                        borderColor: primary,
                        backgroundColor: alpha(primary, 0.16),
                        fill: true,
                        tension: 0.35,
                        borderWidth: 2,
                        pointRadius: values.length === 1 ? 4 : 0,
                        pointHoverRadius: 5,
                        pointHoverBackgroundColor: primary
                    }]
                },
                options: {
                    responsive: true,
                    maintainAspectRatio: false,
                    plugins: { legend: { display: false }, tooltip },
                    scales
                }
            });
        } else if (data.tipoGrafico === 'barras') {
            this.chart = new Chart(ctx, {
                type: 'bar',
                data: {
                    labels,
                    datasets: [{
                        data: values,
                        backgroundColor: primary,
                        borderRadius: 4,
                        borderSkipped: false,
                        maxBarThickness: 32
                    }]
                },
                options: {
                    responsive: true,
                    maintainAspectRatio: false,
                    plugins: { legend: { display: false }, tooltip },
                    scales
                }
            });
        } else if (data.tipoGrafico === 'barras_horizontales') {
            this.chart = new Chart(ctx, {
                type: 'bar',
                data: {
                    labels,
                    datasets: [{
                        data: values,
                        backgroundColor: labels.map((_, i) => palette[i % palette.length]),
                        borderRadius: 4,
                        borderSkipped: false,
                        maxBarThickness: 24
                    }]
                },
                options: {
                    indexAxis: 'y',
                    responsive: true,
                    maintainAspectRatio: false,
                    plugins: { legend: { display: false }, tooltip },
                    scales: {
                        x: {
                            beginAtZero: true,
                            grid: { color: alpha(border, 0.4) },
                            ticks: { color: textMuted, font: { family: 'Inter', size: 10 }, callback: formato }
                        },
                        y: {
                            grid: { display: false },
                            ticks: { color: textMuted, font: { family: 'Inter', size: 10 } }
                        }
                    }
                }
            });
        } else if (data.tipoGrafico === 'dona') {
            this.chart = new Chart(ctx, {
                type: 'doughnut',
                data: {
                    labels,
                    datasets: [{
                        data: values,
                        backgroundColor: labels.map((_, i) => palette[i % palette.length]),
                        borderWidth: 0,
                        hoverOffset: 6,
                        spacing: 2
                    }]
                },
                options: {
                    responsive: true,
                    maintainAspectRatio: false,
                    cutout: '68%',
                    plugins: {
                        legend: {
                            position: 'bottom',
                            labels: {
                                color: textMuted,
                                font: { family: 'Inter', size: 10 },
                                boxWidth: 8,
                                padding: 8
                            }
                        },
                        tooltip
                    }
                }
            });
        }
    },

    recolorear() {
        if (!this.page || !document.body.contains(this.page) || !this.ultimaRespuesta) return;
        if (this.ultimaRespuesta.tipoGrafico && this.ultimaRespuesta.tipoGrafico !== 'ninguno') {
            this.dibujarGrafico(this.ultimaRespuesta);
        }
    },

    mostrarAutocompletado(valor) {
        const consulta = normalizarTexto(valor);
        const coincidencias = this.sugerencias.filter(pregunta =>
            normalizarTexto(pregunta).includes(consulta)
        );

        this.autocomplete.innerHTML = '';
        if (!coincidencias.length) {
            this.autocomplete.hidden = true;
            return;
        }

        coincidencias.forEach(pregunta => {
            const boton = document.createElement('button');
            boton.type = 'button';
            boton.className = 'asistente-autocomplete-item';
            const icono = document.createElement('i');
            icono.className = 'fas fa-arrow-up-right';
            const texto = document.createElement('span');
            texto.textContent = pregunta;
            boton.append(icono, texto);
            boton.onclick = () => {
                this.input.value = pregunta;
                this.ocultarAutocompletado();
                this.preguntar(pregunta);
            };
            this.autocomplete.appendChild(boton);
        });
        this.autocomplete.hidden = false;
    },

    ocultarAutocompletado() {
        if (this.autocomplete) {
            this.autocomplete.hidden = true;
        }
    }
};

window.Asistente = Asistente;

const normalizarTexto = texto => String(texto || '')
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase();

const normalizarColor = (valor, fallback) => {
    if (!valor) return fallback;
    const srgb = valor.match(/^color\(srgb\s+([\d.]+)\s+([\d.]+)\s+([\d.]+)(?:\s*\/\s*([\d.]+))?\)$/);
    if (srgb) {
        const r = Math.round(parseFloat(srgb[1]) * 255);
        const g = Math.round(parseFloat(srgb[2]) * 255);
        const b = Math.round(parseFloat(srgb[3]) * 255);
        const a = srgb[4] != null ? parseFloat(srgb[4]) : 1;
        return a < 1 ? `rgba(${r}, ${g}, ${b}, ${a})` : `rgb(${r}, ${g}, ${b})`;
    }
    if (valor.startsWith('#') || valor.startsWith('rgb') || valor.startsWith('hsl')) return valor;
    return fallback;
};

const cssColor = (name, fallback) => {
    const probador = document.createElement('span');
    probador.style.display = 'none';
    probador.style.color = `var(${name})`;
    document.body.appendChild(probador);
    const color = getComputedStyle(probador).color;
    probador.remove();
    return normalizarColor(color, fallback);
};

const alpha = (color, a) => {
    if (!color) return color;
    if (color.startsWith('#')) {
        const hex = color.replace('#', '');
        const full = hex.length === 3 ? hex.split('').map(c => c + c).join('') : hex;
        const r = parseInt(full.substring(0, 2), 16);
        const g = parseInt(full.substring(2, 4), 16);
        const b = parseInt(full.substring(4, 6), 16);
        return `rgba(${r}, ${g}, ${b}, ${a})`;
    }
    const rgb = color.match(/^rgba?\(([^)]+)\)$/);
    if (rgb) {
        const partes = rgb[1].split(',').map(p => parseFloat(p.trim()));
        return `rgba(${partes[0]}, ${partes[1]}, ${partes[2]}, ${a})`;
    }
    return color;
};

if (!window.__asistenteColorListener) {
    window.__asistenteColorListener = () => {
        if (window.Asistente) window.Asistente.recolorear();
    };
    document.addEventListener('mimbre:colores-cambiados', window.__asistenteColorListener);
}

if (!window.__asistenteOutsideListener) {
    window.__asistenteOutsideListener = true;
    document.addEventListener('click', evento => {
        const autocomplete = document.getElementById('asistenteAutocomplete');
        if (!autocomplete || autocomplete.hidden) return;
        if (!evento.target.closest || !evento.target.closest('.asistente-ask')) {
            autocomplete.hidden = true;
        }
    });
}
