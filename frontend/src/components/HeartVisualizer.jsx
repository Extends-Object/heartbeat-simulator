import React from 'react';

const HeartVisualizer = ({ state, bpm }) => {
  const volumePercent = Math.max(0, Math.min(100, ((state.ventricularVolume - 50) / (120 - 50)) * 100));
  const liquidY = 350 - (volumePercent / 100) * 170;

  const isTdP = state.patologia === 'TORSADES_DE_POINTES';
  const isFV  = state.patologia === 'FIB_VENTRICULAR';
  const isFA  = state.patologia === 'FIB_AURICULAR';
  const isAsistolia = state.patologia === 'ASISTOLIA';
  const isEstenosis = state.patologia === 'ESTENOSIS';

  const tdpAngle   = state.tdpRotationAngle || 0;
  const tdpOpacity = isTdP ? 0.5 + Math.abs(Math.sin(tdpAngle)) * 0.5 : 1.0;
  const leftVentricleColor = isTdP
    ? `rgba(255, ${Math.round(75 + Math.abs(Math.sin(tdpAngle)) * 80)}, 42, ${tdpOpacity})`
    : '#ff2a2a';

  // Texto de estado superpuesto sobre cada ventrículo
  const getRightVentricleLabel = () => {
    if (isFV || isTdP) return 'Caótico';
    if (isAsistolia)   return 'Sin actividad';
    if (isEstenosis)   return 'Sobrecarga';
    if (isFA)          return 'Irregular';
    return null;
  };

  const getLeftVentricleLabel = () => {
    if (isFV || isTdP) return 'Ineficiente';
    if (isAsistolia)   return 'Sin actividad';
    if (isEstenosis)   return 'Hipertrófico';
    if (isFA)          return 'Irregular';
    return null;
  };

  const rightLabel = getRightVentricleLabel();
  const leftLabel  = getLeftVentricleLabel();

  // Color del borde según patología
  const borderColor =
    isTdP          ? 'rgba(241, 196, 15, 0.7)' :
    isFV           ? 'rgba(231, 76, 60, 0.7)'  :
    isAsistolia    ? 'rgba(100, 100, 100, 0.5)' :
    undefined;

  // BPM display label
  const getBpmLabel = () => {
    if (isTdP || isFV) return `~${bpm || 220} bpm (Arritmia)`;
    if (isFA)          return `~${bpm || 120} bpm (Irregular)`;
    if (isAsistolia)   return '0 bpm (Paro)';
    return null;
  };
  const bpmLabel = getBpmLabel();

  return (
    <div
      className="heart-container glass-panel"
      style={{
        height: 'auto',
        padding: '20px',
        boxShadow: borderColor ? `0 0 20px 4px ${borderColor}` : undefined,
        transition: 'box-shadow 0.4s ease'
      }}
    >
      <svg viewBox="0 0 400 420" className="anatomical-heart" style={{width: '100%', height: '370px'}}>
        <defs>
          <clipPath id="ventricleClip">
            <rect x="0" y={liquidY} width="400" height={400 - liquidY} style={{transition: 'y 0.3s ease'}} />
          </clipPath>
        </defs>

        {/* ── Vasos sanguíneos ── */}
        {/* Vena Cava Superior */}
        <path d="M108 15 L108 100" stroke="#1d4e89" strokeWidth="22" fill="none" strokeLinecap="round"/>
        <text x="8" y="32" fill="#5b8fcf" fontSize="11" fontWeight="bold">Vena</text>
        <text x="8" y="45" fill="#5b8fcf" fontSize="11" fontWeight="bold">Cava</text>

        {/* Arteria Pulmonar */}
        <path d="M148 18 C 148 75, 182 78, 182 160" stroke="#1d4e89" strokeWidth="18" fill="none" strokeLinecap="round"/>
        <text x="152" y="50" fill="#5b8fcf" fontSize="10" fontWeight="bold">Art.</text>
        <text x="148" y="62" fill="#5b8fcf" fontSize="10" fontWeight="bold">Pulmonar</text>

        {/* Aorta */}
        <path d="M252 18 C 252 75, 218 78, 218 160" stroke="#c0392b" strokeWidth="20" fill="none" strokeLinecap="round"/>
        <text x="258" y="32" fill="#e74c3c" fontSize="11" fontWeight="bold">Aorta</text>

        {/* Venas Pulmonares */}
        <path d="M392 65 L305 108" stroke="#c0392b" strokeWidth="13" fill="none" strokeLinecap="round"/>
        <text x="318" y="60" fill="#e74c3c" fontSize="9" fontWeight="bold">Venas</text>
        <text x="316" y="72" fill="#e74c3c" fontSize="9" fontWeight="bold">Pulmonares</text>

        {/* Septum */}
        <path d="M200 162 L200 358" stroke="#2c2c3e" strokeWidth="9" strokeLinecap="round" />

        {/* ── Aurículas — fondo ── */}
        <path d="M68 100 C 38 100, 38 162, 98 162 C 148 162, 178 162, 190 162 L 190 100 Z"
              fill="#0e1220" stroke="#3a4a6a" strokeWidth="2" />
        <path d="M332 100 C 362 100, 362 162, 302 162 C 252 162, 222 162, 210 162 L 210 100 Z"
              fill="#1a0a0a" stroke="#6a2a2a" strokeWidth="2" />

        {/* Aurículas contracción */}
        <g className={`anatomical-chamber ${state.atriaContracted ? 'contracted' : ''}`}>
          <path d="M68 100 C 38 100, 38 162, 98 162 C 148 162, 178 162, 190 162 L 190 100 Z"
                fill={state.atriaContracted ? '#2a4a8a' : 'transparent'}
                style={{transformOrigin: '130px 130px'}} />
          <path d="M332 100 C 362 100, 362 162, 302 162 C 252 162, 222 162, 210 162 L 210 100 Z"
                fill={state.atriaContracted ? '#8a2a2a' : 'transparent'}
                style={{transformOrigin: '270px 130px'}} />
        </g>

        {/* Labels aurículas */}
        <text x="100" y="128" fill="#4a7acc" fontSize="10" textAnchor="middle" opacity="0.8">AD</text>
        <text x="300" y="128" fill="#cc4a4a" fontSize="10" textAnchor="middle" opacity="0.8">AI</text>

        {/* ── Ventrículos — fondo ── */}
        <path d="M68 180 C 28 252, 118 360, 190 360 L 190 180 Z"
              fill="#080a10" stroke="#3a4a6a" strokeWidth="2" />
        <path d="M332 180 C 372 252, 282 360, 210 360 L 210 180 Z"
              fill="#100808" stroke="#6a2a2a" strokeWidth="2" />

        {/* Llenado dinámico */}
        <g clipPath="url(#ventricleClip)"
           className={`anatomical-chamber ${state.ventriclesContracted ? 'contracted-ventricle' : ''} ${isTdP ? 'tdp-shake' : ''}`}>
          <path d="M68 180 C 28 252, 118 360, 190 360 L 190 180 Z"
                fill="#2a4a8a" style={{transformOrigin: '130px 265px', opacity: tdpOpacity}} />
          <path d="M332 180 C 372 252, 282 360, 210 360 L 210 180 Z"
                fill={leftVentricleColor} style={{transformOrigin: '270px 265px'}} />
        </g>

        {/* ── Etiquetas de estado sobre ventrículos ── */}
        {rightLabel && (
          <text x="118" y="268" fill="#e0e8ff" fontSize="11" fontWeight="bold"
                textAnchor="middle" opacity="0.92"
                style={{textShadow: '0 1px 3px #000'}}>
            {rightLabel}
          </text>
        )}
        {leftLabel && (
          <text x="282" y="268" fill="#ffe0e0" fontSize="11" fontWeight="bold"
                textAnchor="middle" opacity="0.92">
            {leftLabel}
          </text>
        )}

        {/* ── Válvulas AV con labels ── */}
        <g className={`valve-group ${state.avValvesOpen ? 'open' : 'closed'}`}>
          {/* Tricúspide (derecha) */}
          <line x1="78" y1="172" x2="168" y2="172" stroke="#ddd" strokeWidth="3.5" className="anatomical-valve" />
          {/* Línea indicadora + label */}
          <line x1="100" y1="172" x2="60" y2="195" stroke="#aaa" strokeWidth="1" opacity="0.6"/>
          <text x="26" y="204" fill="#ccc" fontSize="9.5" textAnchor="middle">Tricúspide</text>

          {/* Mitral (izquierda) */}
          <line x1="232" y1="172" x2="322" y2="172" stroke="#ddd" strokeWidth="3.5" className="anatomical-valve" />
          <line x1="300" y1="172" x2="340" y2="195" stroke="#aaa" strokeWidth="1" opacity="0.6"/>
          <text x="374" y="204" fill="#ccc" fontSize="9.5" textAnchor="middle">Mitral</text>
        </g>

        {/* ── Válvulas Semilunares con labels ── */}
        <g className={`valve-group ${state.slValvesOpen ? 'open' : 'closed'}`}>
          {/* Pulmonar */}
          <line x1="158" y1="142" x2="188" y2="142" stroke="#ddd" strokeWidth="3.5" className="anatomical-valve" />
          <line x1="165" y1="142" x2="140" y2="118" stroke="#aaa" strokeWidth="1" opacity="0.6"/>
          <text x="118" y="114" fill="#5b8fcf" fontSize="9" textAnchor="middle">Pulmonar</text>

          {/* Aórtica */}
          <line x1="212" y1="142" x2="242" y2="142" stroke="#ddd" strokeWidth="3.5" className="anatomical-valve" />
          <line x1="235" y1="142" x2="260" y2="118" stroke="#aaa" strokeWidth="1" opacity="0.6"/>
          <text x="282" y="114" fill="#e74c3c" fontSize="9" textAnchor="middle">Aórtica</text>
        </g>

        {/* ── Flujo sanguíneo ── */}
        <g className={`flow-layer ${state.flow === 'pasivo' ? 'visible' : 'hidden'}`}>
          <path d="M128 112 L128 242" className="blood-flow-path flow-blue" />
          <path d="M272 112 L272 242" className="blood-flow-path flow-red" />
        </g>
        <g className={`flow-layer ${state.flow === 'eyección' ? 'visible' : 'hidden'}`}>
          <path d="M148 282 C 148 182, 158 142, 158 38" className="blood-flow-path flow-blue" />
          <path d="M252 282 C 252 182, 242 142, 242 38" className="blood-flow-path flow-red" />
        </g>

        {/* ── Indicador de fase / BPM en la base del SVG ── */}
        <rect x="60" y="372" width="280" height="40" rx="6"
              fill={isAsistolia ? '#1a1a1a' : isTdP || isFV ? '#2a1a00' : '#0d1520'}
              stroke={borderColor || '#333'} strokeWidth="1" opacity="0.9"/>
        <text x="200" y="388" fill="#aaa" fontSize="9.5" textAnchor="middle" letterSpacing="1">
          FRECUENCIA
        </text>
        <text x="200" y="405"
              fill={isTdP || isFV ? '#f1c40f' : isAsistolia ? '#777' : '#66fcf1'}
              fontSize="13" fontWeight="bold" textAnchor="middle">
          {bpmLabel || `${bpm || 60} bpm`}
        </text>
      </svg>
    </div>
  );
};

export default HeartVisualizer;
