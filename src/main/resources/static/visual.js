/* Presentation only. History is supplied by the authenticated dashboard request. */
(() => {
  'use strict';
  function historico(rows, tipo) {
    const chart = document.getElementById('graficoEvolucao');
    const status = document.getElementById('graficoStatus');
    if (!chart || !status) return;
    chart.replaceChildren(); chart.hidden = true;
    const validos = rows.filter(r => r.concluido && (r.tipo || 'ETEC') === tipo && Number.isFinite(r.acertos) && r.acertos >= 0 && r.acertos <= 40).slice(0, 8).reverse();
    if (!validos.length) { status.textContent = 'Conclua seu primeiro simulado para acompanhar sua evolução neste objetivo.'; return; }
    status.textContent = 'Acertos nos últimos ' + validos.length + ' simulados concluídos de ' + tipo + '. Meta de estudo: 70%.';
    chart.hidden = false;
    for (const [i, row] of validos.entries()) {
      const percent = row.acertos / 40 * 100;
      const column = document.createElement('div'); column.className = 'chart-column';
      const label = document.createElement('strong'); label.textContent = percent.toLocaleString('pt-BR', { maximumFractionDigits: 1 }) + '%';
      const track = document.createElement('div'); track.className = 'chart-track'; track.setAttribute('aria-hidden', 'true');
      const bar = document.createElement('i'); bar.style.height = percent + '%'; track.append(bar);
      const text = document.createElement('span'); const d = /^\d{4}-(\d{2})-(\d{2})$/.exec(row.data || ''); text.textContent = d ? d[2] + '/' + d[1] : 'Simulado ' + (i + 1); text.title = 'Simulado ' + (i + 1);
      column.append(label, track, text); chart.append(column);
    }
  }
  function erroHistorico() {
    const chart = document.getElementById('graficoEvolucao');
    const status = document.getElementById('graficoStatus');
    if (chart) { chart.replaceChildren(); chart.hidden = true; }
    if (status) status.textContent = 'Não foi possível carregar sua evolução. Atualize a página para tentar novamente.';
  }
  window.EvoluaVisual = { historico, erroHistorico };
})();
