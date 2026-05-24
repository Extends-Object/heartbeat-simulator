import React from 'react';

const HeartVisualizer = ({ state }) => {
  // Mapeamos el volumen ventricular (50 a 120 ml) a un porcentaje de llenado (0 a 100)
  const volumePercent = Math.max(0, Math.min(100, ((state.ventricularVolume - 50) / (120 - 50)) * 100));

  // Calculamos la posición Y del nivel de llenado. (100% lleno = Y más bajo en SVG)
  // Los ventrículos están aproximadamente entre Y=180 y Y=350 (altura = 170).
  const liquidY = 350 - (volumePercent / 100) * 170;

  // Torsades de Pointes: el ángulo de rotación del QRS viene en el snapshot.
  // Lo usamos para variar visualmente el color de los ventrículos (rotación de tono)
  // y aplicar una animación de sacudida que refleja la desincronización de las fibras.
  const isTdP = state.patologia === 'TORSADES_DE_POINTES';
  const tdpAngle = state.tdpRotationAngle || 0;
  // Opacidad del fill ventricular oscila con el eje del QRS: [0.5, 1.0]
  const tdpOpacity = isTdP ? 0.5 + Math.abs(Math.sin(tdpAngle)) * 0.5 : 1.0;
  // Color del ventrículo izquierdo vira hacia naranja cuando las fibras se desincroniza
  const leftVentricleColor = isTdP
    ? `rgba(255, ${Math.round(75 + Math.abs(Math.sin(tdpAngle)) * 80)}, 42, ${tdpOpacity})`
    : '#ff2a2a';

  return (
    <div
      className="heart-container glass-panel"
      style={{
        height: 'auto',
        padding: '20px',
        // Borde pulsante ambar cuando TdP está activa como alerta visual
        boxShadow: isTdP ? '0 0 20px 4px rgba(241, 196, 15, 0.6)' : undefined,
        transition: 'box-shadow 0.4s ease'
      }}
    >
      <svg viewBox="0 0 400 400" className="anatomical-heart" style={{width: '100%', height: '350px'}}>
        <defs>
          <clipPath id="ventricleClip">
            {/* El rect baja para mostrar el llenado */}
            <rect x="0" y={liquidY} width="400" height={400 - liquidY} style={{transition: 'y 0.3s ease'}} />
          </clipPath>
          
          <filter id="glow-red">
            <feGaussianBlur stdDeviation="5" result="coloredBlur"/>
            <feMerge>
              <feMergeNode in="coloredBlur"/>
              <feMergeNode in="SourceGraphic"/>
            </feMerge>
          </filter>
        </defs>

        {/* Vasos Sanguíneos (Entradas/Salidas) */}
        {/* Vena Cava Superior */}
        <path d="M120 20 L120 100" stroke="#1d4e89" strokeWidth="25" fill="none" />
        <text x="70" y="40" fill="#1d4e89" fontSize="12" fontWeight="bold">Vena Cava</text>
        
        {/* Arteria Pulmonar */}
        <path d="M140 20 C 140 80, 180 80, 180 160" stroke="#1d4e89" strokeWidth="20" fill="none" />
        <text x="145" y="55" fill="#1d4e89" fontSize="12" fontWeight="bold">Art. Pulmonar</text>

        {/* Aorta */}
        <path d="M260 20 C 260 80, 220 80, 220 160" stroke="#ff4b4b" strokeWidth="22" fill="none" />
        <text x="270" y="40" fill="#ff4b4b" fontSize="12" fontWeight="bold">Aorta</text>

        {/* Venas Pulmonares */}
        <path d="M380 70 L300 110" stroke="#ff4b4b" strokeWidth="15" fill="none" />
        <text x="310" y="70" fill="#ff4b4b" fontSize="12" fontWeight="bold">Venas Pulmonares</text>

        {/* Septum (Tabique central) */}
        <path d="M200 160 L200 360" stroke="#333" strokeWidth="10" strokeLinecap="round" />

        {/* --- Aurículas (Cámaras superiores) --- */}
        {/* Aurícula Derecha (Fondo) */}
        <path d="M70 100 C 40 100, 40 160, 100 160 C 150 160, 180 160, 190 160 L 190 100 Z" fill="#151a2a" stroke="#444" strokeWidth="2" />
        {/* Aurícula Izquierda (Fondo) */}
        <path d="M330 100 C 360 100, 360 160, 300 160 C 250 160, 220 160, 210 160 L 210 100 Z" fill="#2a1515" stroke="#444" strokeWidth="2" />

        {/* Contracción dinámica de Aurículas */}
        <g className={`anatomical-chamber ${state.atriaContracted ? 'contracted' : ''}`}>
          <path d="M70 100 C 40 100, 40 160, 100 160 C 150 160, 180 160, 190 160 L 190 100 Z" fill={state.atriaContracted ? "#3a5a9a" : "transparent"} style={{transformOrigin: '130px 130px'}} />
          <path d="M330 100 C 360 100, 360 160, 300 160 C 250 160, 220 160, 210 160 L 210 100 Z" fill={state.atriaContracted ? "#ff4b4b" : "transparent"} style={{transformOrigin: '270px 130px'}} />
        </g>

        {/* --- Ventrículos (Cámaras inferiores) --- */}
        {/* Ventrículo Derecho (Fondo vacío) */}
        <path d="M70 180 C 30 250, 120 360, 190 360 L 190 180 Z" fill="#0b0c10" stroke="#444" strokeWidth="2" />
        {/* Ventrículo Izquierdo (Fondo vacío) */}
        <path d="M330 180 C 370 250, 280 360, 210 360 L 210 180 Z" fill="#0b0c10" stroke="#444" strokeWidth="2" />

        {/* Llenado dinámico (ClipPath del Volumen) */}
        <g clipPath="url(#ventricleClip)" className={`anatomical-chamber ${state.ventriclesContracted ? 'contracted-ventricle' : ''} ${isTdP ? 'tdp-shake' : ''}`}>
          <path d="M70 180 C 30 250, 120 360, 190 360 L 190 180 Z" fill="#3a5a9a" style={{transformOrigin: '140px 250px', opacity: tdpOpacity}} />
          <path d="M330 180 C 370 250, 280 360, 210 360 L 210 180 Z" fill={leftVentricleColor} style={{transformOrigin: '260px 250px'}} />
        </g>

        {/* --- Válvulas --- */}
        {/* Válvulas Auriculoventriculares (Tricúspide y Mitral) */}
        <g className={`valve-group ${state.avValvesOpen ? 'open' : 'closed'}`}>
          {/* Derecha (Tricúspide) */}
          <line x1="80" y1="170" x2="170" y2="170" stroke="#fff" strokeWidth="4" className="anatomical-valve" />
          {/* Izquierda (Mitral) */}
          <line x1="230" y1="170" x2="320" y2="170" stroke="#fff" strokeWidth="4" className="anatomical-valve" />
          <text x="180" y="175" fill="#fff" fontSize="10">AV</text>
        </g>

        {/* Válvulas Semilunares (Pulmonar y Aórtica) */}
        <g className={`valve-group ${state.slValvesOpen ? 'open' : 'closed'}`}>
          <line x1="160" y1="140" x2="190" y2="140" stroke="#fff" strokeWidth="4" className="anatomical-valve" />
          <line x1="210" y1="140" x2="240" y2="140" stroke="#fff" strokeWidth="4" className="anatomical-valve" />
          <text x="180" y="145" fill="#fff" fontSize="10">SL</text>
        </g>

        {/* --- Animaciones de Flujo Sanguíneo --- */}
        {/* Flujo Pasivo (Aurículas a Ventrículos) */}
        <g className={`flow-layer ${state.flow === 'pasivo' ? 'visible' : 'hidden'}`}>
          <path d="M130 110 L130 240" className="blood-flow-path flow-blue" />
          <path d="M270 110 L270 240" className="blood-flow-path flow-red" />
        </g>

        {/* Flujo de Eyección (Ventrículos a Arterias) */}
        <g className={`flow-layer ${state.flow === 'eyección' ? 'visible' : 'hidden'}`}>
          <path d="M150 280 C 150 180, 160 140, 160 40" className="blood-flow-path flow-blue" />
          <path d="M250 280 C 250 180, 240 140, 240 40" className="blood-flow-path flow-red" />
        </g>
      </svg>
    </div>
  );
};

export default HeartVisualizer;
