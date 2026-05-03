import React, { useEffect, useRef } from 'react';

const LogViewer = ({ logs }) => {
  const scrollContainerRef = useRef(null);

  useEffect(() => {
    // Autoscroll solo del contenedor interno
    if (scrollContainerRef.current) {
      scrollContainerRef.current.scrollTop = scrollContainerRef.current.scrollHeight;
    }
  }, [logs]);

  return (
    <div className="log-viewer glass-panel" style={{ padding: '12px', marginTop: '16px' }}>
      <div style={{color: 'var(--accent-teal)', marginBottom: '8px', borderBottom: '1px solid #333', paddingBottom: '4px'}}>
        &gt; TERMINAL LOGS
      </div>
      <div ref={scrollContainerRef} style={{ flex: 1, overflowY: 'auto', display: 'flex', flexDirection: 'column' }}>
        {logs.slice(-18).map((log, index) => {
          let isHighlight = log.action.includes('S1') || log.action.includes('S2');
          return (
            <div key={index} className="log-entry">
              <span className="time">[T{log.cycleCount}]</span>{' '}
              <span className={isHighlight ? 'highlight' : 'action'}>{log.action}</span>
              {' | '}
              <span style={{color: '#66fcf1'}}>{log.flow}</span>
            </div>
          );
        })}
      </div>
    </div>
  );
};

export default LogViewer;
