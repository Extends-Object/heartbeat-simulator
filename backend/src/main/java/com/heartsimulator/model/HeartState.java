package com.heartsimulator.model;

import com.heartsimulator.utils.EvaluateRules;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;

public class HeartState {

    // Thread-safe lock
    private final ReentrantLock lock = new ReentrantLock();

    // Conditions for causal ordering
    private final Condition atriaCondition = lock.newCondition();               // Condición aurículas
    private final Condition ventricleCondition = lock.newCondition();           // Condición ventrículos
    
    // Condition for playback control
    private final Condition paceCondition = lock.newCondition();                // Condición simulación (pausa / en marcha)

    /**
     * ESTADO INICIAL
     */
    // Simulation Control
    private SimMode mode = SimMode.CONTINUOUS;
    private SimStatus status = SimStatus.PLAY;
    private Patologia patologia = Patologia.NORMAL;
    private boolean manualPause = false;                             // Pausado manual de la simulación

    /**
     * Se establecen las presiones iniciales
     */
    // Pressures (mmHg)
    private double atrialPressure = 4.0;
    private double ventricularPressure = 2.0;
    private double arterialPressure = 80.0;

    /**
     * Establece el volúmen inicial y el inicio del ECG
     */
    // Volumes & ECG
    private double ventricularVolume = 120.0;           // Volumen Telediastólico (EDV)
    private double ecgSignal = 0.0;                     // mV

    /**
     * Estados iniciales
     * Inicialmente aurículas y ventrículos están en reposo
     */
    // States
    private boolean atriaContracted = false;
    private boolean ventriclesContracted = false;

    /**
     * Estado inicial de las válvulas
     * Inicialmente las válvulas aurículo-ventriculares están abiertas
     * Válvulas semilunares están cerradas
     * Gracias a este estado inicial se puede dar el llenado pasivo de los ventrículos
     */
    // Computed states (Valves and Flow)
    private boolean avValvesOpen = true;
    private boolean slValvesOpen = false;
    private String flow = "pasivo";                             // Flujo inicial es pasivo

    /**
     * Etapa inicial - Inicio en Diástole
     * Aurículas y ventrículos relajados
     */
    // Cycle info
    private int cycleCount = 0;
    private String currentPhase = "Diástole";

    // Torsades de Pointes: ángulo de rotación del eje del QRS (radianes)
    // PurkinjeTask lo actualiza en cada ciclo; los cases de TdP lo usan para
    // calcular la amplitud sinusoidal del ECG que da la firma característica de TdP
    private double tdpRotationAngle = 0.0;


    /**
     * Para emitir cambios de estado del corazón
     * Se construye HeartStateSnapshot con la foto actual de todo el estado y se entrega al consumer
     * Quien lo quería recibe esa foto y hace lo que necesite (como mandarla al frontend para refrescar UI en tiempo real)
     */
    // Callback to notify listeners (SSE)
    private Consumer<HeartStateSnapshot> onStateChange;

    private EvaluateRules rules;

    public HeartState() {
//        this.rules.evaluateRules(this.avValvesOpen, this.slValvesOpen, this.atrialPressure, this.ventricularPressure, this.arterialPressure, this.flow);
        this.evaluateRules();
    }

    /**
     * Se registra el listener
     * @param listener
     */
    public void setOnStateChange(Consumer<HeartStateSnapshot> listener) {
        this.onStateChange = listener;
    }


    /**
     * Cambia el modo de la simulación y ajusta el status
     * Esto despierta a los hilos para que reaccionen al nuevo modo
     * Adquiere lock porque toca campos compartidos
     * Guarda el nuevo modo (CONTINUOUS, PHASE o STEP)
     * Si es PHASE o STEP = status PAUSE. Los hilos quedan congelados esperando el siguiente click
     * Si es CONTINUOUS y estaba en pausa = status PLAY. Reanuda marcha automática
     * signalAll() --> Despierta todos los hilos dormidos
     * Por último, libera el lock
     * @param newMode
     */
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


    /**
     * Setea la patología que es seleccionada desde el frontend y viene desde el controller
     * Necesita el lock --> Patología y ecgSignal los leen y modifican otros hilos simultáneamente
     * Garantiza que los hilos lean estados anteriores o actual completos, no mezclados
     * Bloque try --> Cambia la patología. Cuando los hilos entren en sus Switch (patología)
     * aplicarán el comportamiento de la nueva patología
     *
     * Para la fibrilación ventricular el ECG queda con valores caóticos
     * Problema --> El cambio entre el momento en que se invoca setPatologia(NORMAL) y que se ejecuta
     * la siguiente fase (sobreescribir los valores ECG con los normales) puede tardar
     * Esto podría mostrar un snapshot que se envíe al frontend durante esos instantes que
     * muestre valores no correspondientes con el estado NORMAL
     * Se fuerza el ECG signal a 0.0 ya mismo para que los snapshots intermedios muestren
     * la línea base y no el residuo caótico de la patología anterior
     *
     * Se hace solo para NORMAL ya que es el único estado estable que se ve perjudicado
     * al arrastrar basura de los estados caóticos previos
     * @param nuevaPatologia
     */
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


    /**
     * Retorna la patología actual
     * @return
     */
    public Patologia getPatologia() {
        return patologia;
    }

    /**
     * Getter/Setter del ángulo de rotación del QRS para Torsades de Pointes
     * PurkinjeTask lo actualiza; HeartState lo usa para calcular el ECG en los cases de TdP
     */
    public double getTdpRotationAngle() {
        lock.lock();
        try { return tdpRotationAngle; }
        finally { lock.unlock(); }
    }

    public void setTdpRotationAngle(double angle) {
        lock.lock();
        try { this.tdpRotationAngle = angle; }
        finally { lock.unlock(); }
    }


    /**
     * Simula la desfibrilación, comportamiento que depende del estado del corazón
     * Si la patología es la fibrilación ventricular, funciona
     * Cambia a patología NORMAL y reestablece los valores
     */
    public void shock() {
        lock.lock();
        try {
            if (this.patologia == Patologia.FIB_VENTRICULAR) {
                this.patologia = Patologia.NORMAL;
                this.arterialPressure = 80.0;
                this.ventricularPressure = 10.0;
                notifyStateChange("⚡ DESCarga Electrica (Desfibrilacion Exitosa)");
            } else if (this.patologia == Patologia.TORSADES_DE_POINTES) {
                // La cardioversión eléctrica sincronizada interrumpe la TdP
                this.patologia = Patologia.NORMAL;
                this.arterialPressure = 80.0;
                this.ventricularPressure = 10.0;
                this.tdpRotationAngle = 0.0;
                notifyStateChange("⚡ Cardioversión Sincronizada (TdP interrumpida)");
            } else {
                notifyStateChange("⚡ DESCarga Electrica (Innecesaria)");
            }
        } finally {
            lock.unlock();
        }
    }


    /**
     * Pausa manual = pulsación de botón PAUSE en frontend
     * Pausa automática = la causa el sistema al estar en modo STEP o PHASE
     * Despierta todos los hilos dormidos y reanuda la simulación
     */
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

    /**
     * Puede haber hilos que estén dormidos cumpliendo un timeout. Estos hilos no están escuchando
     * si deben dormirse, están dormidos hasta que termine su timeout.
     * signalAll() --> Los despierta, pero como el modo actual es PAUSE, los vuelve a dormir
     * Cuando cambia el modo y se despiertan, el timeout que tenían se preserva, no se pierde ni
     * se reinicia. El hilo continúa esperando el tiempo que le quedaba pendiente.
     * El tiempo de PAUSA no se descuenta del TIMEOUT.
     */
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

    /**
     * Detiene la simulación --> Avisa a todos los hilos que aborten
     * Se resetean todos los parámetros al modo DEFAULT
     * Se pone en modo PAUSA para que el siguiente snapshot se capture al colocar PLAY
     */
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

    /**
     * Cada hilo al despertar mira el estado actual y decidde qué hacer
     * Si está en PAUSE --> Vuelve a dormir en await()
     * Si está en STOP --> Finaliza
     * Si está en PLAY --> Continúa (si hay timeout pendiente, lo retoma)
     * Las variables locales del hilo se mantienen
     * El hilo no salta a un sitio nuevo, sino que continúa desde donde estaba pausado y
     * vuelve a comprobar las condiciones del bucle. Si las condiciones cambiaron,
     * irá por una rama distinta; si no, sigue como iba.
     */
    public void nextStep() {
        lock.lock();
        try {
            this.status = SimStatus.PLAY;
            paceCondition.signalAll();      // No cambia el estado de los hilos, solo los despierta
        } finally {
            lock.unlock();
        }
    }

    /**
     * Simula el "ritmo" del corazón
     * Cuando un hilo termina una fase y necesita esperar X milisegundos antes de la siguiente
     * Es un sleep interrumpible y controlable que respeta los comandos PLAY/ PAUSE/ STOP
     * Adquiere el lock porque accede al status
     * Si el estado es STOP --> Frena todo
     * La simulación trabaja con nanosegundos
     *
     * Chequeos múltiples de STOP --> Esto es porque entre cada operación que libera y readquiere
     * el lock [await, awaitNanos] otro hilo pudo haber ejecutado el STOP
     * Esto garantiza respuesta inmediata al STOP y evita que el hilo continúe como si nada
     * hasta completar el DELAY
     *
     * Este método conecta los comandos del usuario con el ritmo de los hilos del corazón
     *
     * @param delayMs
     * @throws InterruptedException
     */
    public void awaitPacing(long delayMs) throws InterruptedException {
        lock.lock();
        try {

            //Chequeo inicial de STOP --> Si ya está detenida antes de empezar a esperar, no tiene
            // sentido entrar en el bucle, sale por excepción
            if (status == SimStatus.STOP) throw new InterruptedException("Simulación Detenida");

            long nanos = TimeUnit.MILLISECONDS.toNanos(delayMs);
            while (nanos > 0) {

                // Re-chequea el STOP
                if (status == SimStatus.STOP) throw new InterruptedException("Simulación Detenida");

                // El hilo duerme indefinidamente
                while (status == SimStatus.PAUSE) {
                    paceCondition.await();
                }

                // Re-chequea el STOP
                if (status == SimStatus.STOP) throw new InterruptedException("Simulación Detenida");

                // Duerme el hilo el tiempo que falta y descuenta lo que durmió
                long startWait = System.nanoTime();             // Marca cuando empieza a dormir
                long waited = paceCondition.awaitNanos(nanos);  // Se duerme esos nanos (puede despertar antes)
                long elapsed = System.nanoTime() - startWait;   // Calcula cuánto durmió
                nanos -= elapsed;                               // Resta ese tiempo del total pendiente
            }

            // Re-chequea el STOP
            if (status == SimStatus.STOP) throw new InterruptedException("Simulación Detenida");
        } finally {
            lock.unlock();
        }
    }


    /**
     * AURÍCULAS
     * Toma el estado de la patología seteada en estado SISTOLE AURICULAR
     */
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
                    this.ecgSignal = 0.25; // Onda P prominente: sobrecarga auricular izquierda (LVH)
                    break;
                case ASISTOLIA:
                    this.atrialPressure = Math.random() * 5.0;
                    this.ventricularPressure = 0.0;
                    this.arterialPressure = 0.0;
                    this.ecgSignal = 0.0;
                    break;

                case TORSADES_DE_POINTES:
                    // En TdP la actividad auricular es aplastada por la taquicardia ventricular.
                    this.atriaContracted = false;
                    this.atrialPressure = 4.0 + (Math.random() * 2.0);
                    this.ventricularPressure = 5.0 + Math.random() * 15.0;  // caótica, baja
                    this.arterialPressure = 33.0 + Math.random() * 12.0;   // colapso inmediato ~35 mmHg
                    this.ventricularVolume = 89.0 + Math.random() * 7.0;   // jitter tight, sin llenado real
                    // Línea isoeléctrica limpia entre complejos QRS
                    this.ecgSignal = (Math.random() * 0.04) - 0.02;
                    break;
            }

            evaluateRules();
            notifyStateChange("Despolarización auricular (Sístole Auricular)");

            if (patologia != Patologia.FIB_VENTRICULAR && patologia != Patologia.FIB_AURICULAR
                    && patologia != Patologia.TORSADES_DE_POINTES) {
                this.ecgSignal = 0.0;
            }
        } finally {
            lock.unlock();
        }
    }

    /**
     * Método opuesto a contractAtria()
     * Setea la presión y recalcula el estado de las válvulas con evaluateRules()
     */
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

    /**
     * VENTRÍCULOS
     * Toma el estado de la patología seteada en estado CONTRACCIÓN ISOVOLUMÉTRICA
     */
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
                    this.ecgSignal = 2.0; // Onda R tall: criterio de LVH (voltaje aumentado)
                    break;
                case ASISTOLIA:
                    this.atrialPressure = 0.0;
                    this.ventricularPressure = 0.0;
                    this.arterialPressure = 0.0;
                    this.ecgSignal = 0.0;
                    break;

                case TORSADES_DE_POINTES:
                    // QRS polimorfo: amplitud sinusoidal (torsión del eje) + ruido aleatorio
                    // → ni la dirección ni la altura son constantes latido a latido.
                    double tdpSin  = Math.sin(this.tdpRotationAngle);
                    double tdpNoise = (Math.random() * 0.5) - 0.25; // ±0.25 componente irregular
                    double tdpPeak = tdpSin + tdpNoise;
                    // Clamp a [-2, 2] para no salir del eje Y del gráfico
                    tdpPeak = Math.max(-1.0, Math.min(1.0, tdpPeak));
                    this.atrialPressure = 4.0 + Math.random() * 3.0;
                    this.ventricularPressure = 15.0 + Math.random() * 30.0; // caótica, 15-45 mmHg
                    this.arterialPressure = 33.0 + Math.random() * 12.0;   // colapso inmediato
                    this.ventricularVolume = 88.0 + Math.random() * 8.0;   // mínima variación
                    this.ecgSignal = tdpPeak * 2.0; // rota entre -2 y +2 mV con irregularidad
                    break;
            }

            evaluateRules();
            notifyStateChange("Contracción isovolumétrica ventricular");

            if (patologia != Patologia.FIB_VENTRICULAR && patologia != Patologia.FIB_AURICULAR
                    && patologia != Patologia.TORSADES_DE_POINTES && patologia != Patologia.ESTENOSIS) {
                this.ecgSignal = -0.3;
            } else if (patologia == Patologia.ESTENOSIS) {
                // Onda S profunda post-QRS: transición abrupta hacia ST deprimido (strain LVH)
                this.ecgSignal = -0.8;
            }
        } finally {
            lock.unlock();
        }
    }

    /**
     * VENTRÍCULOS
     * Toma el estado de la patología seteada en estado EYECCIÓN VENTRICULAR
     */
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
                    this.ecgSignal = -1.0; // Depresión ST pronunciada: strain pattern severo de LVH
                    break;
                case ASISTOLIA:
                    this.atrialPressure = 0.0;
                    this.ventricularPressure = 0.0;
                    this.arterialPressure = 0.0;
                    break;

                case TORSADES_DE_POINTES:
                    // Eyección ineficiente: contracción desincronizada, sin gasto cardíaco efectivo.
                    this.atrialPressure = 4.0 + Math.random() * 2.0;
                    this.ventricularPressure = 10.0 + Math.random() * 30.0; // caótica, sin picos
                    this.arterialPressure = 33.0 + Math.random() * 12.0;   // plana, colapsada
                    this.ventricularVolume = 87.0 + Math.random() * 9.0;   // mínima eyección (jitter)
                    // Retorno inmediato a isoeléctrica (sin T wave a 220 BPM)
                    this.ecgSignal = (Math.random() * 0.06) - 0.03;
                    break;
            }

            evaluateRules();
            notifyStateChange("Eyección ventricular");

            if (patologia != Patologia.FIB_VENTRICULAR && patologia != Patologia.FIB_AURICULAR
                    && patologia != Patologia.TORSADES_DE_POINTES) {
                this.ecgSignal = 0.0; 
            }
        } finally {
            lock.unlock();
        }
    }

    /**
     * VENTRÍCULOS
     * Toma el estado de la patología seteada en estado RELAJACIÓN ISOVOLUMÉTRICA
     */
    public void isovolumetricRelaxation() {
        lock.lock();
        try {
            this.ventriclesContracted = false;
            this.currentPhase = "Relajación Isovolumétrica";
            
            switch (patologia) {
                case NORMAL:
                    this.atrialPressure = 5.0;
                    this.ventricularPressure = 10.0;
                    this.arterialPressure = 80.0;
                    this.ecgSignal = (Math.random() * 0.2) - 0.1; // Onda T positiva normal
                    break;
                case ESTENOSIS:
                    this.atrialPressure = 5.0;
                    this.ventricularPressure = 10.0;
                    this.arterialPressure = 80.0;
                    this.ecgSignal = -0.6; // Onda T claramente invertida: strain pattern de LVH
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

                case TORSADES_DE_POINTES:
                    // Relajación mínima a 220 BPM: no hay tiempo real para relajarse.
                    this.atrialPressure = 4.0;
                    this.ventricularPressure = 5.0 + Math.random() * 10.0;  // muy baja, caótica
                    this.arterialPressure = 34.0 + Math.random() * 10.0;    // plana, colapsada
                    this.ventricularVolume = 90.0 + Math.random() * 6.0;    // jitter tight
                    this.ecgSignal = (Math.random() * 0.06) - 0.03;         // isoeléctrica
                    break;
            }

            evaluateRules();
            notifyStateChange("Relajación isovolumétrica");

            if (patologia != Patologia.FIB_VENTRICULAR && patologia != Patologia.FIB_AURICULAR
                    && patologia != Patologia.TORSADES_DE_POINTES) {
                this.ecgSignal = 0.0;
            }
        } finally {
            lock.unlock();
        }
    }

    /**
     * Setea los valores del estado de la patología seteada en DIASTOLE
     */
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

                case TORSADES_DE_POINTES:
                    // Diástole casi inexistente a 220 BPM: no hay tiempo de llenado real.
                    // El volumen prácticamente no varía entre sístole y diástole → jitter plano.
                    this.atrialPressure = 4.0 + Math.random() * 2.0;
                    this.ventricularPressure = 3.0 + Math.random() * 8.0;  // caótica, baja
                    this.arterialPressure = 34.0 + Math.random() * 10.0;   // plana, colapsada
                    this.ventricularVolume = 89.0 + Math.random() * 8.0;   // jitter tight, sin llenado
                    this.ecgSignal = (Math.random() * 0.04) - 0.02;        // isoeléctrica limpia
                    break;
            }

            evaluateRules();
            notifyStateChange("Reinicio del ciclo (Diástole)");
        } finally {
            lock.unlock();
        }
    }

    /**
     * Los métodos definidos en esa sección son los que definen el ciclo natural del corazón
     * Un latido debe respetar una secuencia obligatoria
     *      1. Nodo SA (pacemake) dispara --> Manda señal a aurículas
     *      2. Aurículas se contraen --> Manda señal a nodo AV
     *      3. Ventrículos se contraen
     *      4. Todos vuelven al inicio
     *
     * Conditions --> Una por evento
     *      a) Momento de contraer aurículas (atriaCondition)
     *      b) Momento de contraer ventrículos (ventricleCondition)
     *
     *  Si compartieran la condición --> Al hacer signalAll(), se despiertan los dos a la vez
     *
     * @throws InterruptedException
     */
    // --- Signals & Conditions ---
    public void waitForAtriaSignal() throws InterruptedException {
        lock.lock();
        try {
            atriaCondition.await();     // Duerme a la aurícula hasta que el pacemaker le diga
        } finally {
            lock.unlock();
        }
    }

    public void signalAtria() {
        lock.lock();
        try {
            atriaCondition.signalAll();     // El pacemaker la llama cuando le toca
        } finally {
            lock.unlock();
        }
    }

    public void waitForVentricleSignal() throws InterruptedException {
        lock.lock();
        try {
            ventricleCondition.await();     // Duerme al ventrículo hasta que la aurícula lo despierte
        } finally {
            lock.unlock();
        }
    }

    public void signalVentricle() {
        lock.lock();
        try {
            ventricleCondition.signalAll();     // El hilo de aurícula lo despierta al terminar su sístole
        } finally {
            lock.unlock();
        }
    }


    /**
     * Lleva la cuenta de los latidos completos
     * Necesita el lock porque "++" no es atómico --> Lee, suma, escribe
     * Un hilo puede perder un incremente si lo hacen dos a la vez
     */
    public void incrementCycle() {
        lock.lock();
        try {
            this.cycleCount++;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Retorna el contador de ciclos actual (usado por Pacemaker para modelar
     * el patrón corto-largo-corto de inicio de Torsades de Pointes)
     */
    public int getCycleCount() {
        lock.lock();
        try {
            return this.cycleCount;
        } finally {
            lock.unlock();
        }
    }


    /**
     * A partir de las presiones actuales, deduce automáticamente el estado de las válvulas,
     * el tipo de flujo sanguíneo, y detecta los ruidos cardíacos ("lub-dub").
     * Se llama después de cada cambio de presión en todas las fases
     * Las válvulas son pasivas, se abren o cierran solas según la diferencia de presiones a ambos lados
     *
     * Válvulas AV (mitral y tricúspide, entre aurículas y ventrículos): abiertas si la presión auricular es mayor → la
     * sangre fluye de aurículas a ventrículos.
     * Válvulas semilunares (aórtica y pulmonar, entre ventrículos y arterias): abiertas si la presión ventricular
     * es mayor → la sangre sale del corazón.
     */
    // --- Reglas de Negocio (Business Rules) ---
    private void evaluateRules() {
        boolean oldAv = this.avValvesOpen;          // Guarda el estado anterior de las válvulas
        boolean oldSl = this.slValvesOpen;

        this.avValvesOpen = this.atrialPressure > this.ventricularPressure;     // Calcula el nuevo estado según las presiones
        this.slValvesOpen = this.ventricularPressure > this.arterialPressure;

        if (this.slValvesOpen) {                                             // Verifica la acción según el nuevo estado
            this.flow = "eyección";  // Vaciado de ventrículos               // Deterina el nuevo flujo
        } else if (this.avValvesOpen) {
            this.flow = "pasivo";    // Llenado pasivo de ventrícuos (AV abiertas)
        } else {
            this.flow = "sin flujo"; // Fase isovolumétrica (todas las válvulas cerradas)
        }

        // oldAv = estado anterior de la válvula,true si estaba abierta
        // avValvesOpen = estado actual negado, false si ahora está cerrada
        if (oldAv && !this.avValvesOpen) { // true && !false == true && true == las válvulas se cierran
            System.out.println(">>> S1: 'lub' (Valvulas AV se cierran)");     // primer sonido cardíaco
        }
        if (oldSl && !this.slValvesOpen) {       // true && !false == true && true == las válvulas se cierran
            System.out.println(">>> S2: 'dub' (Valvulas Semilunares se cierran)"); // segundo sonido cardíaco
        }
    }

    /**
     * Anuncia que algo cambió en el estado del corazón
     *
     * @param action
     */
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

        // Saca el snapshot
        if (this.onStateChange != null) {
            HeartStateSnapshot snapshot = new HeartStateSnapshot(
                cycleCount, action, atrialPressure, ventricularPressure, arterialPressure,
                ventricularVolume, patologia == Patologia.ASISTOLIA ? 0.0 : ecgSignal,
                atriaContracted, ventriclesContracted, avValvesOpen, slValvesOpen, flow, currentPhase,
                status.name(), mode.name(), patologia.name(), manualPause, tdpRotationAngle
            );
            this.onStateChange.accept(snapshot);        // Se lo manda al consumer
        }
        
        // En modo Paso a Paso, pausamos la simulación EXACTAMENTE DESPUÉS de emitir un evento
        // Esto garantiza orden cronológico perfecto sin condiciones de carrera.
        if (mode == SimMode.STEP || mode == SimMode.PHASE) {
            this.status = SimStatus.PAUSE;
            paceCondition.signalAll(); // Despierta a los demás hilos para que detengan su tiempo
        }
    }

    /**
     * Envía el snapshot con todo el estado actual al momento del envío
     * Lock --> Garantiza que el snapshot sea consistente, que todos los campos pertenezcan al mismo instante
     * Sin Lock --> Se comenzaría a leer un valor del estado y al momento de leer los demás, estos
     * ya cambiaron, leyendo datos de distintos estados como si fueran del mismo estado
     * El lock asegura que mientras se leen los campos ningún otro hilo los modifique
     * En snapshot queda atómico: se ve todo el estado antes del cambio o después pero no a medias
     */
    public HeartStateSnapshot getSnapshot() {
        lock.lock();
        try {
            return new HeartStateSnapshot(
                cycleCount,
                    "Snapshot inicial",
                    atrialPressure,
                    ventricularPressure,
                    arterialPressure,
                    ventricularVolume,
                    patologia == Patologia.ASISTOLIA ? 0.0 : ecgSignal,
                    atriaContracted,
                    ventriclesContracted,
                    avValvesOpen,
                    slValvesOpen,
                    flow,
                    currentPhase,
                    status.name(),
                    mode.name(),
                    patologia.name(),
                    manualPause,
                    tdpRotationAngle
            );
        } finally {
            lock.unlock();
        }
    }
}
