import React, { memo } from 'react';

// memo: MetricsPanel solo re-renderiza cuando alguna métrica cambia de valor real,
// no en cada re-render del padre causado por otros eventos.
const MetricsPanel = memo(({ state }) => {
  if (!state) return null;

  return (
    <div className="metrics-panel glass-panel">
      <div className="phase-display">
        <div style={{color: 'var(--text-main)', fontSize: '0.9rem', marginBottom: '8px', textTransform: 'uppercase'}}>Fase Actual</div>
        <h2>{state.phase}</h2>
      </div>

      <div className="metric-box">
        <span className="metric-title">Presión Auricular</span>
        <span className="metric-value">{state.atrialPressure.toFixed(1)} mmHg</span>
      </div>

      <div className="metric-box">
        <span className="metric-title">Presión Ventricular</span>
        <span className="metric-value">{state.ventricularPressure.toFixed(1)} mmHg</span>
      </div>

      <div className="metric-box">
        <span className="metric-title">Presión Arterial</span>
        <span className="metric-value">{state.arterialPressure.toFixed(1)} mmHg</span>
      </div>

      <div className="metric-box" style={{ borderLeftColor: state.flow !== 'sin flujo' ? 'var(--valve-open)' : 'var(--valve-closed)' }}>
        <span className="metric-title">Estado del Flujo</span>
        <span className="metric-value" style={{ textTransform: 'capitalize' }}>{state.flow}</span>
      </div>
    </div>
  );
});

export default MetricsPanel;
