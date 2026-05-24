import React, { memo } from 'react';

// memo: ControlPanel solo re-renderiza cuando alguno de sus props cambia de valor.
// Como sus props son primitivos (strings, bools) y funciones estables (useCallback),
// no se re-renderiza en cada latido del corazón sino solo en eventos de usuario.
const ControlPanel = memo(({ status, mode, manualPause, onCommand, onExit, onRestart, onPatologia, patologiaActual }) => {
  return (
    <div className="control-panel glass-panel">
      <div className="control-row">

        {/* Modos */}
        <div className="mode-selector">
          <label className="radio-label">
            <input
              type="radio"
              name="mode"
              checked={mode === 'CONTINUOUS'}
              onChange={() => onCommand('SET_MODE', 'CONTINUOUS')}
            /> Continuo
          </label>
          <label className="radio-label">
            <input
              type="radio"
              name="mode"
              checked={mode === 'STEP'}
              onChange={() => onCommand('SET_MODE', 'STEP')}
            /> Paso a Paso
          </label>
        </div>

        {/* Patologías */}
        <div className="patologia-selector">
          <label className="patologia-label">Simulación Clínica:</label>
          <select
            value={patologiaActual || 'NORMAL'}
            onChange={(e) => onPatologia(e.target.value)}
            className="patologia-select"
          >
            <option value="NORMAL">Ritmo Sinusal (Normal)</option>
            <option value="FIB_AURICULAR">Fibrilación Auricular (FA)</option>
            <option value="FIB_VENTRICULAR">Fibrilación Ventricular (FV)</option>
            <option value="TORSADES_DE_POINTES">Torsades de Pointes (TdP)</option>
            <option value="ESTENOSIS">Estenosis Aórtica</option>
            <option value="ASISTOLIA">Asistolia (Paro Cardíaco)</option>
          </select>
        </div>

        {/* Botones de Reproducción */}
        <div className="playback-controls">
          <button
            className={`btn btn-play ${status === 'PLAY' ? 'active' : ''}`}
            onClick={() => onCommand('PLAY')}
          >
            ▶ Play
          </button>
          <button
            className={`btn btn-pause ${manualPause ? 'active' : ''}`}
            onClick={() => onCommand('PAUSE')}
          >
            ⏸ Pause
          </button>
          <button
            className={`btn btn-stop ${status === 'STOP' ? 'active' : ''}`}
            onClick={() => onCommand('STOP')}
          >
            ⏹ Stop
          </button>

          {mode === 'STEP' && (
            <button
              className="btn btn-step"
              onClick={() => onCommand('STEP')}
            >
              ⏭ Next Step
            </button>
          )}
        </div>

        {/* Acciones Generales */}
        <div className="action-controls">
          {(() => {
            const shockActive = patologiaActual === 'FIB_VENTRICULAR' || patologiaActual === 'TORSADES_DE_POINTES';
            const shockLabel = patologiaActual === 'TORSADES_DE_POINTES' ? '⚡ CARDIOVERSIÓN' : '⚡ SHOCK';
            return (
              <button
                className="btn btn-shock"
                onClick={() => onCommand('SHOCK')}
                disabled={!shockActive}
                style={{
                  backgroundColor: shockActive ? '#f1c40f' : '#333',
                  color: shockActive ? '#000' : '#666',
                  border: 'none',
                  borderRadius: '4px',
                  cursor: shockActive ? 'pointer' : 'not-allowed',
                  fontWeight: 'bold',
                  boxShadow: shockActive ? '0 0 15px #f1c40f' : 'none',
                  transition: 'all 0.3s ease'
                }}
              >
                {shockLabel}
              </button>
            );
          })()}
          <button
            className="btn btn-restart"
            onClick={onRestart}
            style={{ backgroundColor: '#e67e22', color: 'white', border: 'none', borderRadius: '4px', cursor: 'pointer', fontWeight: 'bold' }}
          >
            🔄 Reiniciar
          </button>
          <button className="btn btn-exit" onClick={onExit}>
            ✖ Salir
          </button>
        </div>

      </div>
    </div>
  );
});

export default ControlPanel;
