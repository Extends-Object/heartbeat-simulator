import React from 'react';

const ControlPanel = ({ status, mode, manualPause, onCommand, onExit, onRestart, onPatologia, patologiaActual }) => {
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
        <div className="patologia-selector" style={{marginLeft: '20px', display: 'flex', alignItems: 'center', gap: '10px'}}>
          <label style={{fontWeight: 'bold', color: '#ffeb3b'}}>Simulación Clínica:</label>
          <select 
            value={patologiaActual || 'NORMAL'} 
            onChange={(e) => onPatologia(e.target.value)}
            style={{padding: '5px', borderRadius: '4px', background: '#222', color: 'white', border: '1px solid #444'}}
          >
            <option value="NORMAL">Ritmo Sinusal (Normal)</option>
            <option value="FIB_AURICULAR">Fibrilación Auricular (FA)</option>
            <option value="FIB_VENTRICULAR">Fibrilación Ventricular (FV)</option>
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
        <div className="action-controls" style={{display: 'flex', gap: '10px'}}>
          <button 
            className="btn btn-shock" 
            onClick={() => onCommand('SHOCK')}
            disabled={patologiaActual !== 'FIB_VENTRICULAR'}
            style={{
              backgroundColor: patologiaActual === 'FIB_VENTRICULAR' ? '#f1c40f' : '#333',
              color: patologiaActual === 'FIB_VENTRICULAR' ? '#000' : '#666',
              border: 'none',
              borderRadius: '4px',
              cursor: patologiaActual === 'FIB_VENTRICULAR' ? 'pointer' : 'not-allowed',
              padding: '0 15px',
              fontWeight: 'bold',
              boxShadow: patologiaActual === 'FIB_VENTRICULAR' ? '0 0 15px #f1c40f' : 'none',
              transition: 'all 0.3s ease'
            }}
          >
            ⚡ SHOCK
          </button>
          <button className="btn btn-restart" onClick={onRestart} style={{backgroundColor: '#e67e22', color: 'white', border: 'none', borderRadius: '4px', cursor: 'pointer', padding: '0 15px', fontWeight: 'bold'}}>
            🔄 Reiniciar
          </button>
          <button className="btn btn-exit" onClick={onExit}>
            ✖ Salir
          </button>
        </div>
      </div>
    </div>
  );
};

export default ControlPanel;
