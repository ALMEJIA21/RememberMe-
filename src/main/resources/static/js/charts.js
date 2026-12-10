// Gráficas ligeras en SVG, sin librerías externas ni llamadas a internet
// (coherente con fonts.css/tailwind.css locales del proyecto).
// Expone window.renderDonutChart y window.renderTrendBarChart.
(function () {

    const NS = 'http://www.w3.org/2000/svg';

    function crearSvg(viewBoxWidth, viewBoxHeight) {
        const svg = document.createElementNS(NS, 'svg');
        svg.setAttribute('viewBox', `0 0 ${viewBoxWidth} ${viewBoxHeight}`);
        svg.setAttribute('width', '100%');
        svg.setAttribute('height', '100%');
        svg.setAttribute('preserveAspectRatio', 'xMidYMid meet');
        return svg;
    }

    function esModoOscuro() {
        return document.documentElement.classList.contains('dark');
    }

    /**
     * Dona de distribución por categoría, con el porcentaje de la primera
     * categoría en el centro y una leyenda con valores absolutos.
     * data: [{label, value, color}]
     */
    window.renderDonutChart = function (containerId, data, opciones) {
        const contenedor = document.getElementById(containerId);
        if (!contenedor) return;
        contenedor.innerHTML = '';

        const total = data.reduce((acc, d) => acc + Number(d.value || 0), 0);
        const tamano = 160;
        const radio = 60;
        const grosor = 22;
        const centro = tamano / 2;
        const circunferencia = 2 * Math.PI * radio;

        const wrapper = document.createElement('div');
        wrapper.className = 'flex flex-col sm:flex-row items-center gap-6';

        const svg = crearSvg(tamano, tamano);
        svg.style.maxWidth = '180px';

        if (total === 0) {
            const circuloVacio = document.createElementNS(NS, 'circle');
            circuloVacio.setAttribute('cx', centro);
            circuloVacio.setAttribute('cy', centro);
            circuloVacio.setAttribute('r', radio);
            circuloVacio.setAttribute('fill', 'none');
            circuloVacio.setAttribute('stroke', esModoOscuro() ? '#334155' : '#e2e8f0');
            circuloVacio.setAttribute('stroke-width', grosor);
            svg.appendChild(circuloVacio);
        } else {
            let acumulado = 0;
            data.filter(d => Number(d.value || 0) > 0).forEach(d => {
                const valor = Number(d.value);
                const fraccion = valor / total;
                const largo = fraccion * circunferencia;

                const circulo = document.createElementNS(NS, 'circle');
                circulo.setAttribute('cx', centro);
                circulo.setAttribute('cy', centro);
                circulo.setAttribute('r', radio);
                circulo.setAttribute('fill', 'none');
                circulo.setAttribute('stroke', d.color || '#0f766e');
                circulo.setAttribute('stroke-width', grosor);
                circulo.setAttribute('stroke-dasharray', `${largo} ${circunferencia - largo}`);
                circulo.setAttribute('stroke-dashoffset', -acumulado);
                circulo.setAttribute('transform', `rotate(-90 ${centro} ${centro})`);
                const porcentaje = Math.round(fraccion * 100);
                const titulo = document.createElementNS(NS, 'title');
                titulo.textContent = `${d.label}: ${valor} (${porcentaje}%)`;
                circulo.appendChild(titulo);
                svg.appendChild(circulo);

                acumulado += largo;
            });
        }

        const svgBox = document.createElement('div');
        svgBox.className = 'relative shrink-0';
        svgBox.style.width = '160px';
        svgBox.style.height = '160px';
        svgBox.appendChild(svg);

        if (opciones && opciones.centroLabel) {
            const centroDiv = document.createElement('div');
            centroDiv.className = 'absolute inset-0 flex flex-col items-center justify-center';
            centroDiv.innerHTML = `
                <span class="font-mono-tabular text-xl font-bold">${opciones.centroLabel}</span>
                <span class="text-[10px] text-slate-500 dark:text-slate-400 text-center px-2">${opciones.centroSubLabel || ''}</span>
            `;
            svgBox.appendChild(centroDiv);
        }

        const leyenda = document.createElement('ul');
        leyenda.className = 'space-y-2 text-sm w-full';
        data.forEach(d => {
            const item = document.createElement('li');
            item.className = 'flex items-center justify-between gap-3';
            const porcentaje = total === 0 ? 0 : Math.round((Number(d.value) / total) * 100);
            item.innerHTML = `
                <span class="flex items-center gap-2 min-w-0">
                    <span class="w-2.5 h-2.5 rounded-full shrink-0" style="background:${d.color}"></span>
                    <span class="truncate text-slate-600 dark:text-slate-300">${d.label}</span>
                </span>
                <span class="font-mono-tabular text-xs text-slate-500 dark:text-slate-400 shrink-0">${d.value} · ${porcentaje}%</span>
            `;
            leyenda.appendChild(item);
        });

        wrapper.appendChild(svgBox);
        wrapper.appendChild(leyenda);
        contenedor.appendChild(wrapper);
    };

    /**
     * Barras apiladas por día: la parte de abajo (verde) son las tomas
     * administradas y la de arriba (gris) el resto, hasta el total del día.
     * data: [{fecha, administradas, total}]
     */
    window.renderTrendBarChart = function (containerId, data) {
        const contenedor = document.getElementById(containerId);
        if (!contenedor) return;
        contenedor.innerHTML = '';

        if (!data || data.length === 0) {
            contenedor.innerHTML = '<p class="text-sm text-slate-500 dark:text-slate-400 p-2">' +
                'No hay datos suficientes en el período para graficar una tendencia.</p>';
            return;
        }

        const alto = 180;
        const alturaBarras = 130;
        const anchoBarra = 24;
        const espacio = 14;
        const margenIzq = 8;
        const ancho = margenIzq + data.length * (anchoBarra + espacio);
        const maxTotal = Math.max(1, ...data.map(d => Number(d.total || 0)));

        const svg = crearSvg(ancho, alto);
        const colorResto = esModoOscuro() ? '#334155' : '#e2e8f0';
        const colorTextoEje = esModoOscuro() ? '#94a3b8' : '#64748b';

        // Líneas guía horizontales
        [0, 0.5, 1].forEach(frac => {
            const y = 10 + alturaBarras - (alturaBarras * frac);
            const linea = document.createElementNS(NS, 'line');
            linea.setAttribute('x1', 0);
            linea.setAttribute('x2', ancho);
            linea.setAttribute('y1', y);
            linea.setAttribute('y2', y);
            linea.setAttribute('stroke', colorResto);
            linea.setAttribute('stroke-width', 1);
            svg.appendChild(linea);
        });

        data.forEach((d, i) => {
            const total = Number(d.total || 0);
            const administradas = Number(d.administradas || 0);
            const x = margenIzq + i * (anchoBarra + espacio);
            const alturaTotal = (total / maxTotal) * alturaBarras;
            const alturaAdministradas = total === 0 ? 0 : (administradas / total) * alturaTotal;
            const yBase = 10 + alturaBarras;

            const tituloTexto = `${d.fecha}: ${administradas} / ${total} administradas`;

            if (alturaTotal > 0) {
                const barraResto = document.createElementNS(NS, 'rect');
                barraResto.setAttribute('x', x);
                barraResto.setAttribute('y', yBase - alturaTotal);
                barraResto.setAttribute('width', anchoBarra);
                barraResto.setAttribute('height', alturaTotal);
                barraResto.setAttribute('rx', 4);
                barraResto.setAttribute('fill', colorResto);
                const tituloResto = document.createElementNS(NS, 'title');
                tituloResto.textContent = tituloTexto;
                barraResto.appendChild(tituloResto);
                svg.appendChild(barraResto);
            }

            if (alturaAdministradas > 0) {
                const barraAdmin = document.createElementNS(NS, 'rect');
                barraAdmin.setAttribute('x', x);
                barraAdmin.setAttribute('y', yBase - alturaAdministradas);
                barraAdmin.setAttribute('width', anchoBarra);
                barraAdmin.setAttribute('height', alturaAdministradas);
                barraAdmin.setAttribute('rx', 4);
                barraAdmin.setAttribute('fill', '#059669');
                const tituloAdmin = document.createElementNS(NS, 'title');
                tituloAdmin.textContent = tituloTexto;
                barraAdmin.appendChild(tituloAdmin);
                svg.appendChild(barraAdmin);
            }

            const etiqueta = document.createElementNS(NS, 'text');
            etiqueta.setAttribute('x', x + anchoBarra / 2);
            etiqueta.setAttribute('y', alto - 2);
            etiqueta.setAttribute('text-anchor', 'middle');
            etiqueta.setAttribute('font-size', '9');
            etiqueta.setAttribute('fill', colorTextoEje);
            etiqueta.textContent = d.fecha;
            svg.appendChild(etiqueta);
        });

        const scrollBox = document.createElement('div');
        scrollBox.className = 'overflow-x-auto';
        const inner = document.createElement('div');
        inner.style.minWidth = Math.max(ancho, 320) + 'px';
        inner.style.height = alto + 'px';
        inner.appendChild(svg);
        scrollBox.appendChild(inner);
        contenedor.appendChild(scrollBox);
    };

})();
