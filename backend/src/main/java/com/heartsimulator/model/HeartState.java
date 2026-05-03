package com.heartsimulator.model;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;

public class HeartState {

    public enum SimMode { CONTINUOUS, PHASE, STEP }
    public enum SimStatus { PLAY, PAUSE, STOP }
    public enum Patologia { NORMAL, ASISTOLIA, ESTENOSIS, FIB_AURICULAR, FIB_VENTRICULAR }

    // Thread-safe lock
    private final ReentrantLock lock = new ReentrantLock();

    // Conditions for causal ordering
    private final Condition atriaCondition = lock.newCondition();
    private final Condition ventricleCondition = lock.newCondition();
    
    // Condition for playback control
    private final Condition paceCondition = lock.newCondition();

    // Simulation Control
    private SimMode mode = SimMode.CONTINUOUS;
    private SimStatus status = SimStatus.PLAY;
    private Patologia patologia = Patologia.NORMAL;
    private boolean manualPause = false;
    


    // Pressures (mmHg)
    private double atrialPressure = 4.0;
    private double ventricularPressure = 2.0;
    private double arterialPressure = 80.0;

    // Volumes & ECG
    private double ventricularVolume = 120.0; // Volumen Telediastólico (EDV)
    private double ecgSignal = 0.0; // mV

    // States
    private boolean atriaContracted = false;
    private boolean ventriclesContracted = false;

    // Computed states (Valves and Flow)
    private boolean avValvesOpen = true;
    private boolean slValvesOpen = false;
    private String flow = "pasivo";
    
    // Cycle info
    private int cycleCount = 0;
    private String currentPhase = "Diástole";

    // Callback to notify listeners (SSE)
    private Consumer<HeartStateSnapshot> onStateChange;

    public HeartState() {
        evaluateRules();
    }

    public void setOnStateChange(Consumer<HeartStateSnapshot> listener) {
        this.onStateChange = listener;
    }

    // --- Control Commands ---
    public void setMode(SimMode newMode) {
        lock.lock();
        try {
            this.mode = newMode;
            // Si pasamos a paso a paso, pausamos para esperar el primer clic
            if (newMode == SimMode.STEP || newMode == SimMode.PHASE) {
                this.status = SimStatus.PAUSE;
            } else if (newMode == SimMode.CONTINUOUS && this.status == SimStatus.PAUSE) {
                // Si volvemos a continuo, solo reanudamos si estaba pausado (probablemente por el modo anterior)
                this.status = SimStatus.PLAY;
            }
            paceCondition.signalAll();
            notifyStateChange("Cambio de Modo: " + newMode);
        } finally {
            lock.unlock();
        }
    }

    public void setPatologia(Patologia nuevaPatologia) {
        lock.lock();
        try {
            this.patologia = nuevaPatologia;
            // Si es normal, reestablecemos algunos valores que pudieron quedar mal
            if (nuevaPatologia == Patologia.NORMAL) {
                this.ecgSignal = 0.0;
            }
        } finally {
            lock.unlock();
        }
    }

    public Patologia getPatologia() {
        return patologia;
    }



    public void shock() {
        lock.lock();
        try {
            if (this.patologia == Patologia.FIB_VENTRICULAR) {
                this.patologia = Patologia.NORMAL;
                this.arterialPressure = 80.0;
                this.ventricularPressure = 10.0;
                notifyStateChange("⚡ DESCarga Eléctrica (Desfibrilación Exitosa)");
            } else {
                notifyStateChange("⚡ DESCarga Eléctrica (Innecesaria)");
            }
        } finally {
            lock.unlock();
        }
    }

    public void play() {
        lock.lock();
        try {
            this.status = SimStatus.PLAY;
            this.manualPause = false;
            paceCondition.signalAll();
            notifyStateChange("Simulación Reanudada");
        } finally {
            lock.unlock();
        }
    }

    public void pause() {
        lock.lock();
        try {
            this.status = SimStatus.PAUSE;
            this.manualPause = true;
            paceCondition.signalAll();
            notifyStateChange("Simulación Pausada");
        } finally {
            lock.unlock();
        }
    }

    public void stopSim() {
        lock.lock();
        try {
            // Se pausa y se avisa a los hilos para que aborten su espera actual
            this.status = SimStatus.STOP;
            paceCondition.signalAll();
            
            // Reset to default
            this.atrialPressure = 4.0;
            this.ventricularPressure = 2.0;
            this.arterialPressure = 80.0;
            this.ventricularVolume = 120.0;
            this.ecgSignal = 0.0;
            this.cycleCount = 0;
            this.currentPhase = "Diástole";
            this.atriaContracted = false;
            this.ventriclesContracted = false;
            evaluateRules();
            notifyStateChange("Simulación Detenida");
            
            // Cambiamos a PAUSE para que la próxima vez que los hilos intenten esperar, se queden bloqueados
            this.status = SimStatus.PAUSE;
        } finally {
            lock.unlock();
        }
    }

    public void nextStep() {
        lock.lock();
        try {
            this.status = SimStatus.PLAY;
            paceCondition.signalAll();
        } finally {
            lock.unlock();
        }
    }

    public void awaitPacing(long delayMs) throws InterruptedException {
        lock.lock();
        try {
            if (status == SimStatus.STOP) throw new InterruptedException("Simulación Detenida");

            long nanos = TimeUnit.MILLISECONDS.toNanos(delayMs);
            while (nanos > 0) {
                if (status == SimStatus.STOP) throw new InterruptedException("Simulación Detenida");
                
                while (status == SimStatus.PAUSE) {
                    paceCondition.await();
                }
                
                if (status == SimStatus.STOP) throw new InterruptedException("Simulación Detenida");
                
                long startWait = System.nanoTime();
                long waited = paceCondition.awaitNanos(nanos);
                long elapsed = System.nanoTime() - startWait;
                nanos -= elapsed;
            }
            
            if (status == SimStatus.STOP) throw new InterruptedException("Simulación Detenida");
        } finally {
            lock.unlock();
        }
    }

    // --- Atria actions ---
    
    public void contractAtria() {
        lock.lock();
        try {
            this.atriaContracted = true;
            this.currentPhase = "Sístole Auricular";
            
            switch (patologia) {
                case NORMAL:
                    this.atrialPressure = 10.0;
                    this.ventricularPressure = 12.0;
                    this.arterialPressure = 80.0;
                    this.ventricularVolume += 10.0; 
                    this.ecgSignal = 0.2; 
                    break;

                case FIB_AURICULAR:
                    this.atriaContracted = false; // Sin sístole auricular efectiva
                    this.atrialPressure = 4.0 + (Math.random() * 2.0);
                    this.ventricularPressure = 10.0;
                    this.arterialPressure = 80.0;
                    this.ecgSignal = (Math.random() * 0.3) - 0.15;
                    break;

                case FIB_VENTRICULAR:
                    this.atrialPressure = 5.0 + (Math.random() * 5.0);
                    this.ventricularPressure = Math.random() * 50.0;
                    this.arterialPressure = Math.max(0, this.arterialPressure - 5.0);
                    this.ecgSignal = (Math.random() * 2.0) - 1.0;
                    break;
                case ESTENOSIS:
                    this.atrialPressure = 15.0; // Esfuerzo
                    this.ventricularPressure = 15.0;
                    this.arterialPressure = 80.0;
                    this.ventricularVolume += 10.0;
                    this.ecgSignal = 0.2;
                    break;
                case ASISTOLIA:
                    this.atrialPressure = Math.random() * 5.0;
                    this.ventricularPressure = 0.0;
                    this.arterialPressure = 0.0;
                    this.ecgSignal = 0.0;
                    break;
            }

            evaluateRules();
            notifyStateChange("Despolarización auricular (Sístole Auricular)");
            
            if (patologia != Patologia.FIB_VENTRICULAR && patologia != Patologia.FIB_AURICULAR) {
                this.ecgSignal = 0.0;
            }
        } finally {
            lock.unlock();
        }
    }

    public void relaxAtria() {
        lock.lock();
        try {
            this.atriaContracted = false;
            this.atrialPressure = 2.0;
            evaluateRules();
            notifyStateChange("Aurículas se relajan");
        } finally {
            lock.unlock();
        }
    }

    // --- Ventricle actions ---

    public void isovolumetricContraction() {
        lock.lock();
        try {
            this.ventriclesContracted = true;
            this.currentPhase = "Contracción Isovolumétrica";
            
            switch (patologia) {
                case NORMAL:
                    this.atrialPressure = 10.0;
                    this.ventricularPressure = 80.0;
                    this.arterialPressure = 80.0;
                    this.ecgSignal = 1.5;
                    break;

                case FIB_AURICULAR:
                    this.atrialPressure = 4.0 + (Math.random() * 2.0);
                    this.ventricularPressure = 90.0 + (Math.random() * 40.0);
                    this.arterialPressure = 80.0;
                    this.ecgSignal = 1.2; // pico R
                    break;

                case FIB_VENTRICULAR:
                    this.atrialPressure = 5.0 + Math.random() * 5.0;
                    this.ventricularPressure = Math.random() * 50.0;
                    this.arterialPressure = Math.max(0, this.arterialPressure - 5.0);
                    this.ecgSignal = (Math.random() * 2.0) - 1.0;
                    break;
                case ESTENOSIS:
                    this.atrialPressure = 15.0;
                    this.ventricularPressure = 170.0; // Pico alto
                    this.arterialPressure = 80.0;
                    this.ecgSignal = 1.5;
                    break;
                case ASISTOLIA:
                    this.atrialPressure = 0.0;
                    this.ventricularPressure = 0.0;
                    this.arterialPressure = 0.0;
                    this.ecgSignal = 0.0;
                    break;
            }
            
            evaluateRules();
            notifyStateChange("Contracción isovolumétrica ventricular");
            
            if (patologia != Patologia.FIB_VENTRICULAR && patologia != Patologia.FIB_AURICULAR) {
                this.ecgSignal = -0.3; 
            }
        } finally {
            lock.unlock();
        }
    }

    public void ventricularEjection() {
        lock.lock();
        try {
            this.currentPhase = "Eyección Ventricular";
            
            switch (patologia) {
                case NORMAL:
                    this.atrialPressure = 10.0;
                    this.ventricularPressure = 120.0;
                    this.arterialPressure = 120.0;
                    this.ventricularVolume = 50.0;
                    break;

                case FIB_AURICULAR:
                    this.atrialPressure = 4.0 + (Math.random() * 2.0);
                    this.ventricularPressure = 80.0 + (Math.random() * 60.0);
                    this.arterialPressure = this.ventricularPressure - 10.0;
                    this.ventricularVolume = 50.0 + (Math.random() * 50.0);
                    this.ecgSignal = (Math.random() * 0.3) - 0.15;
                    break;

                case FIB_VENTRICULAR:
                    this.atrialPressure = 5.0 + Math.random() * 5.0;
                    this.ventricularPressure = Math.random() * 50.0;
                    this.arterialPressure = Math.max(0, this.arterialPressure - 10.0);
                    break;
                case ESTENOSIS:
                    this.atrialPressure = 15.0;
                    this.ventricularPressure = 200.0; // Pico altísimo
                    this.arterialPressure = 90.0; // Limitado
                    this.ventricularVolume = 100.0; // Residual alto
                    break;
                case ASISTOLIA:
                    this.atrialPressure = 0.0;
                    this.ventricularPressure = 0.0;
                    this.arterialPressure = 0.0;
                    break;
            }
            
            evaluateRules();
            notifyStateChange("Eyección ventricular");
            
            if (patologia != Patologia.FIB_VENTRICULAR && patologia != Patologia.FIB_AURICULAR) {
                this.ecgSignal = 0.0; 
            }
        } finally {
            lock.unlock();
        }
    }

    public void isovolumetricRelaxation() {
        lock.lock();
        try {
            this.ventriclesContracted = false;
            this.currentPhase = "Relajación Isovolumétrica";
            
            switch (patologia) {
                case NORMAL:
                case ESTENOSIS:
                    this.atrialPressure = 5.0;
                    this.ventricularPressure = 10.0;
                    this.arterialPressure = 80.0;
                    this.ecgSignal = (Math.random() * 0.2) - 0.1;
                    break;
                case FIB_AURICULAR:
                    this.atrialPressure = 5.0;
                    this.ventricularPressure = 10.0;
                    this.arterialPressure = 80.0;
                    this.ecgSignal = (Math.random() * 0.3) - 0.15;
                    break;
                case FIB_VENTRICULAR:
                    this.atrialPressure = 5.0 + Math.random() * 5.0;
                    this.ventricularPressure = Math.random() * 10.0;
                    this.arterialPressure = Math.max(0, this.arterialPressure - 5.0);
                    this.ecgSignal = (Math.random() * 2.0) - 1.0;
                    break;
                case ASISTOLIA:
                    this.atrialPressure = 0.0;
                    this.ventricularPressure = 0.0;
                    this.arterialPressure = 0.0;
                    this.ecgSignal = 0.0;
                    break;
            }
            
            evaluateRules();
            notifyStateChange("Relajación isovolumétrica");
            
            if (patologia != Patologia.FIB_VENTRICULAR && patologia != Patologia.FIB_AURICULAR) {
                this.ecgSignal = 0.0;
            }
        } finally {
            lock.unlock();
        }
    }

    public void diastole() {
        lock.lock();
        try {
            this.currentPhase = "Diástole";
            
            switch (patologia) {
                case NORMAL:
                case ESTENOSIS:
                    this.atrialPressure = 4.0;
                    this.ventricularPressure = 2.0;
                    this.arterialPressure = 80.0;
                    this.ventricularVolume = 110.0;
                    break;
                case FIB_AURICULAR:
                    this.atrialPressure = 4.0 + (Math.random() * 2.0);
                    this.ventricularPressure = 2.0;
                    this.arterialPressure = 80.0;
                    this.ventricularVolume = 110.0;
                    this.ecgSignal = (Math.random() * 0.3) - 0.15;
                    break;

                case FIB_VENTRICULAR:
                    this.atrialPressure = 5.0 + Math.random() * 5.0;
                    this.ventricularPressure = Math.random() * 5.0;
                    this.arterialPressure = Math.max(0, this.arterialPressure - 5.0);
                    this.ecgSignal = (Math.random() * 2.0) - 1.0;
                    break;
                case ASISTOLIA:
                    this.atrialPressure = Math.random() * 5.0;
                    this.ventricularPressure = 0.0;
                    this.arterialPressure = 0.0;
                    this.ecgSignal = 0.0;
                    break;
            }
            
            evaluateRules();
            notifyStateChange("Reinicio del ciclo (Diástole)");
        } finally {
            lock.unlock();
        }
    }

    // --- Signals & Conditions ---

    public void waitForAtriaSignal() throws InterruptedException {
        lock.lock();
        try {
            atriaCondition.await();
        } finally {
            lock.unlock();
        }
    }

    public void signalAtria() {
        lock.lock();
        try {
            atriaCondition.signalAll();
        } finally {
            lock.unlock();
        }
    }

    public void waitForVentricleSignal() throws InterruptedException {
        lock.lock();
        try {
            ventricleCondition.await();
        } finally {
            lock.unlock();
        }
    }

    public void signalVentricle() {
        lock.lock();
        try {
            ventricleCondition.signalAll();
        } finally {
            lock.unlock();
        }
    }
    
    public void incrementCycle() {
        lock.lock();
        try {
            this.cycleCount++;
        } finally {
            lock.unlock();
        }
    }

    // --- Reglas de Negocio (Business Rules) ---

    private void evaluateRules() {
        boolean oldAv = this.avValvesOpen;
        boolean oldSl = this.slValvesOpen;

        this.avValvesOpen = this.atrialPressure > this.ventricularPressure;
        this.slValvesOpen = this.ventricularPressure > this.arterialPressure;

        if (this.slValvesOpen) {
            this.flow = "eyección";
        } else if (this.avValvesOpen) {
            this.flow = "pasivo";
        } else {
            this.flow = "sin flujo";
        }

        if (oldAv && !this.avValvesOpen) {
            System.out.println(">>> S1: 'lub' (Válvulas AV se cierran)");
        }
        if (oldSl && !this.slValvesOpen) {
            System.out.println(">>> S2: 'dub' (Válvulas Semilunares se cierran)");
        }
    }

    private void notifyStateChange(String action) {
        String log = String.format("[T%d - %s] Aurículas: %s | Ventrículos: %s | AV: %s | SL: %s | Flujo: %s",
                this.cycleCount,
                action,
                this.atriaContracted ? "contraídas" : "relajadas",
                this.ventriclesContracted ? "contraídos" : "relajados",
                this.avValvesOpen ? "abiertas" : "cerradas",
                this.slValvesOpen ? "abiertas" : "cerradas",
                this.flow);
        
        System.out.println(log);

        if (this.onStateChange != null) {
            HeartStateSnapshot snapshot = new HeartStateSnapshot(
                cycleCount, action, atrialPressure, ventricularPressure, arterialPressure,
                ventricularVolume, patologia == Patologia.ASISTOLIA ? 0.0 : ecgSignal,
                atriaContracted, ventriclesContracted, avValvesOpen, slValvesOpen, flow, currentPhase,
                status.name(), mode.name(), patologia.name(), manualPause
            );
            this.onStateChange.accept(snapshot);
        }
        
        // En modo Paso a Paso, pausamos la simulación EXACTAMENTE DESPUÉS de emitir un evento.
        // Esto garantiza orden cronológico perfecto sin condiciones de carrera.
        if (mode == SimMode.STEP || mode == SimMode.PHASE) {
            this.status = SimStatus.PAUSE;
            paceCondition.signalAll(); // Despierta a los demás hilos para que detengan su tiempo
        }
    }

    public HeartStateSnapshot getSnapshot() {
        lock.lock();
        try {
            return new HeartStateSnapshot(
                cycleCount, "Snapshot inicial", atrialPressure, ventricularPressure, arterialPressure,
                ventricularVolume, patologia == Patologia.ASISTOLIA ? 0.0 : ecgSignal,
                atriaContracted, ventriclesContracted, avValvesOpen, slValvesOpen, flow, currentPhase,
                status.name(), mode.name(), patologia.name(), manualPause
            );
        } finally {
            lock.unlock();
        }
    }

    public record HeartStateSnapshot(
        int cycleCount,
        String action,
        double atrialPressure,
        double ventricularPressure,
        double arterialPressure,
        double ventricularVolume,
        double ecgSignal,
        boolean atriaContracted,
        boolean ventriclesContracted,
        boolean avValvesOpen,
        boolean slValvesOpen,
        String flow,
        String phase,
        String status,
        String mode,
        String patologia,
        boolean manualPause
    ) {}
}
