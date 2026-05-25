import React, { useState, useEffect, useRef, useCallback } from 'react';
import HeartVisualizer from './components/HeartVisualizer';
import MetricsPanel from './components/MetricsPanel';
import LogViewer from './components/LogViewer';
import ChartsPanel from './components/ChartsPanel';
import ControlPanel from './components/ControlPanel';

function App() {
  const [heartState, setHeartState] = useState(null);
  const [logs, setLogs] = useState([]);
  const [bpm, setBpm] = useState(60);
  const [isExited, setIsExited] = useState(false);
  
  const [isMuted, setIsMuted] = useState(false);
  const isMutedRef = useRef(false);

  const audioCtx = useRef(null);
  const lastPhase = useRef("");
  const flatlineOsc = useRef(null);

  // Buffer de logs: los eventos SSE se acumulan aquí sin disparar re-renders.
  // Un intervalo independiente vuelca el buffer al estado de React a ~10fps,
  // reduciendo de ~18 re-renders/segundo a máximo 10 para ChartsPanel y LogViewer.
  const logsBufferRef = useRef([]);
  // Rastrea la patología anterior para detectar transiciones automáticas (ej: TdP → NORMAL)
  const lastPatologiaRef = useRef(null);

  const toggleMute = () => {
    const newMuted = !isMutedRef.current;
    isMutedRef.current = newMuted;
    setIsMuted(newMuted);
    // Si hay flatline activo, silenciarlo/activarlo sin detenerlo
    if (flatlineOsc.current && audioCtx.current) {
      flatlineOsc.current.gain.gain.setValueAtTime(
        newMuted ? 0 : 0.1,
        audioCtx.current.currentTime
      );
    }
  };

  // Función para inicializar/reanudar el audio tras interacción
  const resumeAudio = () => {
    if (!audioCtx.current) {
      audioCtx.current = new (window.AudioContext || window.webkitAudioContext)();
    }
    if (audioCtx.current.state === 'suspended') {
      audioCtx.current.resume();
    }
  };

  const playBeep = (freq, duration, volume = 0.3) => {
    try {
      if (isMutedRef.current) return;
      const context = audioCtx.current;
      if (!context || context.state === 'suspended') return;

      const osc = context.createOscillator();
      const gain = context.createGain();

      osc.type = 'sine';
      osc.frequency.setValueAtTime(freq, context.currentTime);
      
      gain.gain.setValueAtTime(volume, context.currentTime);
      gain.gain.exponentialRampToValueAtTime(0.001, context.currentTime + duration);

      osc.connect(gain);
      gain.connect(context.destination);

      osc.start();
      osc.stop(context.currentTime + duration);
    } catch (e) {
      // Ignorar errores de audio silenciosamente
    }
  };

  const playShockSound = () => {
    try {
      if (isMutedRef.current) return;
      const context = audioCtx.current;
      if (!context || context.state === 'suspended') return;
      
      const bufferSize = context.sampleRate * 0.3;
      const buffer = context.createBuffer(1, bufferSize, context.sampleRate);
      const data = buffer.getChannelData(0);
      for (let i = 0; i < bufferSize; i++) data[i] = Math.random() * 2 - 1;
      
      const noise = context.createBufferSource();
      noise.buffer = buffer;
      const gain = context.createGain();
      gain.gain.setValueAtTime(0.4, context.currentTime);
      gain.gain.exponentialRampToValueAtTime(0.001, context.currentTime + 0.3);
      
      noise.connect(gain);
      gain.connect(context.destination);
      noise.start();
    } catch (e) {}
  };

  useEffect(() => {
    const eventSource = new EventSource('http://localhost:8080/api/heart/stream');

    eventSource.addEventListener('heartbeat', (event) => {
      const data = JSON.parse(event.data);

      // Actualizar el estado del corazón: necesario a alta frecuencia para
      // que HeartVisualizer y MetricsPanel reflejen la animación en tiempo real.
      setHeartState(data);

      // Sonidos de eventos especiales (Shock)
      if (data.action && data.action.includes("DESCarga")) {
        playShockSound();
      }

      // Sonido de monitor clínico sincronizado
      if (data.status === 'PLAY' && data.phase !== lastPhase.current) {
        if (data.phase === "Contracción Isovolumétrica") playBeep(950, 0.1, 0.2);
        if (data.phase === "Relajación Isovolumétrica") playBeep(1100, 0.08, 0.15);
        lastPhase.current = data.phase;
      }

      // Detectar transiciones automáticas de patología (ej: TdP → NORMAL vía PurkinjeTask,
      // o TdP → FV por degeneración) y sincronizar el BPM del slider con el backend.
      const prevPatologia = lastPatologiaRef.current;
      if (prevPatologia !== data.patologia) {
        if (data.patologia === 'NORMAL') {
          setBpm(60);
        } else if (data.patologia === 'FIB_VENTRICULAR' && prevPatologia === 'TORSADES_DE_POINTES') {
          setBpm(200);
        }
        lastPatologiaRef.current = data.patologia;
      }

      // Acumular en buffer sin disparar re-render.
      // El intervalo de throttle vuelca esto al estado cada 100ms (~10fps).
      const buf = logsBufferRef.current;
      buf.push(data);
      if (buf.length > 100) buf.splice(0, buf.length - 100);
    });

    eventSource.onerror = (error) => {
      console.error("SSE Error:", error);
    };

    return () => eventSource.close();
  }, []);

  // Throttle de logs: vuelca el buffer al estado de React a ~10fps.
  // ChartsPanel y LogViewer solo re-renderizan cuando este intervalo dispara,
  // no en cada evento SSE. Reduce re-renders de ~18/s a máximo 10/s.
  useEffect(() => {
    const interval = setInterval(() => {
      if (logsBufferRef.current.length > 0) {
        setLogs([...logsBufferRef.current]);
      }
    }, 100);
    return () => clearInterval(interval);
  }, []);

  // Sonido de Asistolia (Flatline)
  useEffect(() => {
    const isFlatline = heartState && heartState.patologia === 'ASISTOLIA' && heartState.status === 'PLAY';
    const context = audioCtx.current;

    if (isFlatline && context && context.state !== 'suspended') {
      if (!flatlineOsc.current) {
        const osc = context.createOscillator();
        const gain = context.createGain();
        
        osc.type = 'sine';
        osc.frequency.setValueAtTime(1000, context.currentTime);
        gain.gain.setValueAtTime(isMutedRef.current ? 0 : 0.1, context.currentTime);

        osc.connect(gain);
        gain.connect(context.destination);
        osc.start();

        flatlineOsc.current = { osc, gain };
      }
    } else {
      if (flatlineOsc.current) {
        try {
          flatlineOsc.current.osc.stop();
        } catch(e) {}
        flatlineOsc.current = null;
      }
    }

    return () => {
      if (flatlineOsc.current) {
        try {
          flatlineOsc.current.osc.stop();
        } catch(e) {}
        flatlineOsc.current = null;
      }
    };
  }, [heartState?.patologia, heartState?.status]);

  // Alarma para FV
  useEffect(() => {
    let alarmInterval;
    if (heartState && heartState.patologia === 'FIB_VENTRICULAR' && heartState.status === 'PLAY') {
      alarmInterval = setInterval(() => {
        playBeep(880, 0.1, 0.1);
      }, 800);
    }
    return () => clearInterval(alarmInterval);
  }, [heartState?.patologia, heartState?.status]);

  const handleBpmChange = useCallback((e) => {
    const newBpm = e.target.value;
    setBpm(newBpm);
    fetch(`http://localhost:8080/api/heart/bpm?bpm=${newBpm}`, { method: 'POST' });
  }, []);

  const handleCommand = useCallback((action, mode) => {
    resumeAudio();
    let url = `http://localhost:8080/api/heart/command?action=${action}`;
    if (mode) url += `&mode=${mode}`;
    fetch(url, { method: 'POST' })
      .then(() => {
        if (action === 'SHOCK') setBpm(60);
      })
      .catch(console.error);
  }, []);

  const handleExit = useCallback(() => {
    handleCommand('STOP');
    setIsExited(true);
  }, [handleCommand]);

  const handleRestart = useCallback(() => {
    logsBufferRef.current = [];
    setLogs([]);
    handleCommand('STOP');
    setTimeout(() => handleCommand('PLAY'), 200);
  }, [handleCommand]);

  const handlePatologia = useCallback((tipo) => {
    fetch(`http://localhost:8080/api/heart/patologia?tipo=${tipo}`, { method: 'POST' })
      .then(() => {
        if (tipo === 'FIB_VENTRICULAR') setBpm(200);
        else if (tipo === 'FIB_AURICULAR') setBpm(120);
        else if (tipo === 'TORSADES_DE_POINTES') setBpm(220);
        else if (tipo === 'NORMAL') setBpm(60);
      })
      .catch(console.error);
  }, []);

  const isCritical = heartState && (heartState.patologia === 'FIB_VENTRICULAR' || heartState.patologia === 'ASISTOLIA');
  const isTdP = heartState && heartState.patologia === 'TORSADES_DE_POINTES';

  if (isExited) {
    return (
      <div className="exit-screen">
        <h1>Simulación Finalizada</h1>
        <p>El sistema concurrente se ha detenido de manera segura.</p>
        <button className="btn btn-play" onClick={() => { setIsExited(false); handleCommand('PLAY'); }}>
          Reiniciar Simulación
        </button>
      </div>
    );
  }

  return (
    <div className={`app-container expanded ${isCritical ? 'critical-alert' : ''}`}>
      <div className="header" style={{ position: 'relative' }}>
        <h1>Simulador de Ciclo Cardíaco</h1>
        <p>Modelo Concurrente Sincronizado</p>
        <button
          onClick={toggleMute}
          title={isMuted ? 'Activar sonido' : 'Silenciar'}
          style={{
            position: 'absolute',
            top: '12px',
            right: '16px',
            background: 'rgba(255,255,255,0.12)',
            border: '1px solid rgba(255,255,255,0.25)',
            borderRadius: '8px',
            cursor: 'pointer',
            padding: '6px 8px',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            transition: 'background 0.2s',
          }}
          onMouseEnter={e => e.currentTarget.style.background = 'rgba(255,255,255,0.22)'}
          onMouseLeave={e => e.currentTarget.style.background = 'rgba(255,255,255,0.12)'}
        >
          {isMuted ? (
            // Ícono volumen silenciado
            <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="rgba(255,100,100,0.95)" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
              <polygon points="11 5 6 9 2 9 2 15 6 15 11 19 11 5" fill="rgba(255,100,100,0.2)"/>
              <line x1="23" y1="9" x2="17" y2="15"/>
              <line x1="17" y1="9" x2="23" y2="15"/>
            </svg>
          ) : (
            // Ícono volumen activo
            <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="rgba(255,255,255,0.9)" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
              <polygon points="11 5 6 9 2 9 2 15 6 15 11 19 11 5" fill="rgba(255,255,255,0.15)"/>
              <path d="M15.54 8.46a5 5 0 0 1 0 7.07"/>
              <path d="M19.07 4.93a10 10 0 0 1 0 14.14"/>
            </svg>
          )}
        </button>
      </div>

      {heartState && (
        <div className="controls-container">
          <ControlPanel 
            status={heartState.status} 
            mode={heartState.mode} 
            manualPause={heartState.manualPause}
            onCommand={handleCommand} 
            onExit={handleExit} 
            onRestart={handleRestart}
            onPatologia={handlePatologia}
            patologiaActual={heartState.patologia}
          />
        </div>
      )}

      {isTdP && (
        <div className="tdp-banner">
          ⚠️ TORSADES DE POINTES — Fibras de Purkinje desincronizadas &nbsp;|&nbsp;
          Taquicardia ventricular polimórfica ~220 lpm &nbsp;|&nbsp;
          Riesgo de degeneración a FV &nbsp;·&nbsp; Aplicar ⚡ CARDIOVERSIÓN para interrumpir
        </div>
      )}

      <div className="visualizer-column">
        {heartState ? (
          <HeartVisualizer state={heartState} bpm={bpm} />
        ) : (
          <div className="glass-panel" style={{ height: '300px', display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
            <h2>Esperando conexión con el Backend...</h2>
          </div>
        )}
        
        <div className="controls glass-panel" style={{marginTop: '10px'}}>
          <label style={{ fontWeight: 'bold' }}>
            Frecuencia (BPM): {heartState?.patologia === 'ASISTOLIA' ? 0 : bpm}
          </label>
          <input
            type="range"
            min="30" max="250"
            value={bpm}
            onChange={handleBpmChange}
            disabled={heartState && (heartState.mode !== 'CONTINUOUS' || heartState.patologia === 'ASISTOLIA')}
          />
        </div>
      </div>

      <div className="metrics-column">
        <MetricsPanel state={heartState} />
      </div>

      <div className="charts-column">
        {logs.length > 0 && <ChartsPanel data={logs} />}
      </div>

      <div className="logs-container">
        <LogViewer logs={logs} />
      </div>
    </div>
  );
}

export default App;
