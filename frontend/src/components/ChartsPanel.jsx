import React from 'react';
import { LineChart, Line, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer } from 'recharts';

const LegendItem = ({ color, label }) => (
  <div style={{ display: 'flex', alignItems: 'center', marginRight: '15px', fontSize: '0.7rem' }}>
    <div style={{ width: '8px', height: '8px', borderRadius: '50%', background: color, marginRight: '5px' }}></div>
    <span style={{ color: '#aaa' }}>{label}</span>
  </div>
);

const ChartsPanel = ({ data }) => {
  return (
    <div className="charts-panel glass-panel">
      <h3 className="chart-title" style={{marginBottom: '15px'}}>Señales Fisiológicas</h3>
      
      {/* Gráfico ECG */}
      <div className="chart-wrapper">
        <div style={{fontSize: '0.8rem', color: 'var(--text-main)', marginBottom: '5px'}}>Electrocardiograma (ECG)</div>
        <ResponsiveContainer width="100%" height={100}>
          <LineChart data={data} margin={{ top: 5, right: 5, left: -20, bottom: 5 }}>
            <CartesianGrid strokeDasharray="3 3" stroke="#333" />
            <XAxis stroke="#888" tick={false} />
            <YAxis stroke="#888" domain={[-1, 2]} />
            <Tooltip contentStyle={{ backgroundColor: '#111', border: '1px solid #333' }} />
            <Line type="monotone" dataKey="ecgSignal" stroke="#39ff14" dot={false} strokeWidth={2} isAnimationActive={false} />
          </LineChart>
        </ResponsiveContainer>
        <div style={{ display: 'flex', marginTop: '5px' }}>
          <LegendItem color="#39ff14" label="Actividad Eléctrica (mV)" />
        </div>
      </div>

      {/* Gráfico de Presiones */}
      <div className="chart-wrapper" style={{marginTop: '15px'}}>
        <div style={{fontSize: '0.8rem', color: 'var(--text-main)', marginBottom: '5px'}}>Presiones (mmHg)</div>
        <ResponsiveContainer width="100%" height={120}>
          <LineChart data={data} margin={{ top: 5, right: 5, left: -20, bottom: 5 }}>
            <CartesianGrid strokeDasharray="3 3" stroke="#333" />
            <XAxis stroke="#888" tick={false} />
            <YAxis stroke="#888" domain={[0, 210]} />
            <Tooltip contentStyle={{ backgroundColor: '#111', border: '1px solid #333' }} />
            <Line type="monotone" dataKey="atrialPressure" stroke="#ff4b4b" dot={false} strokeWidth={2} isAnimationActive={false} name="Auricular" />
            <Line type="monotone" dataKey="ventricularPressure" stroke="#66fcf1" dot={false} strokeWidth={2} isAnimationActive={false} name="Ventricular" />
            <Line type="monotone" dataKey="arterialPressure" stroke="#ffeb3b" dot={false} strokeWidth={2} isAnimationActive={false} name="Arterial" />
          </LineChart>
        </ResponsiveContainer>
        <div style={{ display: 'flex', marginTop: '5px', flexWrap: 'wrap' }}>
          <LegendItem color="#ff4b4b" label="Presión Auricular" />
          <LegendItem color="#66fcf1" label="Presión Ventricular" />
          <LegendItem color="#ffeb3b" label="Presión Arterial" />
        </div>
      </div>

      {/* Gráfico de Volumen */}
      <div className="chart-wrapper" style={{marginTop: '15px'}}>
        <div style={{fontSize: '0.8rem', color: 'var(--text-main)', marginBottom: '5px'}}>Volumen Ventricular (ml)</div>
        <ResponsiveContainer width="100%" height={100}>
          <LineChart data={data} margin={{ top: 5, right: 5, left: -20, bottom: 5 }}>
            <CartesianGrid strokeDasharray="3 3" stroke="#333" />
            <XAxis stroke="#888" tick={false} />
            <YAxis stroke="#888" domain={[30, 150]} />
            <Tooltip contentStyle={{ backgroundColor: '#111', border: '1px solid #333' }} />
            <Line type="monotone" dataKey="ventricularVolume" stroke="#ff7676" dot={false} strokeWidth={2} isAnimationActive={false} name="Volumen" />
          </LineChart>
        </ResponsiveContainer>
        <div style={{ display: 'flex', marginTop: '5px' }}>
          <LegendItem color="#ff7676" label="Volumen Ventricular" />
        </div>
      </div>
    </div>
  );
};

export default ChartsPanel;
