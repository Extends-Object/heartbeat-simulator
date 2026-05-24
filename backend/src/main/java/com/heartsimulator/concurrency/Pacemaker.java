package com.heartsimulator.concurrency;

import com.heartsimulator.model.HeartState;
import com.heartsimulator.model.Patologia;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;

@Component
public class Pacemaker implements Runnable {

    /**
     * El Pacemaker (marcapasos) es el "director del ritmo" del corazón. En la fisiología real es
     * el nodo SA (sinoauricular), un grupo de células del corazón que se despolarizan automáticamente
     * cada cierto tiempo y disparan el latido. Es el iniciador de cada ciclo cardíaco.
     * Corre en su propio hilo, decide cuándo empieza cada latido y avisa a las aurículas para que se contraigan.
     */

    private final HeartState heartState;
    private int bpm = 60;                           // Frecuencia cardíaca inicial
    private boolean running = true;

    public Pacemaker(HeartState heartState) {
        this.heartState = heartState;
    }

    @PostConstruct
    public void start() {
        Thread pacemakerThread = new Thread(this, "SA-Node-Thread");
        pacemakerThread.start();
    }

    /**
     * Setea el BPM acorde al que se va seleccionando en el componente de frontend
     * @param bpm
     */
    public void setBpm(int bpm) {
        if (bpm > 0) {
            this.bpm = bpm;
        }
    }

    /**
     * Retorna el BPM que almacena
     * Cuando el frontend arranca, setea el valor que lee: inicialmente establecido en 60
     * @return
     */
    public int getBpm() {
        return bpm;
    }


    /**
     * Sobreescritura del método run de Runnable
     * Es un bucle infinito de ciclos cardíacos
     * Se calcula el tiempo de un ciclo cardíaco completo, luego lee la patología actual y aplica comportamientos especiales
     *
     *
     *
     */
    @Override
    public void run() {
        while (running) {
            try {
                // Calcular el tiempo de un ciclo cardíaco completo en ms
                int cycleDurationMs = (60 * 1000) / bpm;
                
                // Manejo de patologías en el Marcapasos
                Patologia pat = heartState.getPatologia();


                /**
                 * No emite señal a las aurículas (no las despierta), solo se queda en diástole y espera.
                 * El continue salta al inicio del while sin disparar el latido.
                 * Resultado: aurículas y ventrículos siguen dormidos esperando una señal que nunca llega → ECG plano, presiones a cero.
                 * Médicamente correcto: en asistolia el nodo SA está silente.
                 */

                if (pat == Patologia.ASISTOLIA) {
                    // En asistolia, el corazón no late, solo mantenemos la diástole base
                    heartState.incrementCycle();
                    heartState.diastole();
                    heartState.awaitPacing(1000);             // Dormir
                    continue;                                         // Saltar el ciclo de latido - vuelve al while
                }

                /**
                 * El ciclo es irregular
                 * En lugar del intervalo regular, sortea un valor entre 250ms y 1250ms.
                 * Eso provoca latidos a destiempo, irregulares — la firma clínica de la fibrilación auricular.
                 */
                if (pat == Patologia.FIB_AURICULAR) {
                    cycleDurationMs = 250 + (int)(Math.random() * 1000);
                }

                /**
                 * Torsades de Pointes — patrón corto-largo-corto de R-R
                 *
                 * La TdP clínicamente se inicia con:
                 *   1. Una extrasístole ventricular (R-R muy corto, ~180 ms)
                 *   2. Una pausa compensatoria (R-R largo, ~600 ms) que prolonga el QT
                 *   3. Otra extrasístole que "cae" sobre la onda T vulnerable → dispara la TdP
                 * Luego la taquicardia se sostiene a 200-250 lpm con R-R irregulares.
                 *
                 * cycleDurationMs base viene del BPM seteado en HeartController (~220 lpm → ~273 ms).
                 * Se añade jitter aleatorio de ±50 ms para modelar la irregularidad de R-R.
                 */
                if (pat == Patologia.TORSADES_DE_POINTES) {
                    int cyclesSoFar = heartState.getCycleCount();
                    if (cyclesSoFar % 20 == 1) {
                        // Extrasístole: ciclo muy corto
                        cycleDurationMs = 180;
                    } else if (cyclesSoFar % 20 == 2) {
                        // Pausa compensatoria: ciclo largo (prolonga QT)
                        cycleDurationMs = 600;
                    } else {
                        // Taquicardia sostenida con R-R irregular (~220 lpm ± jitter)
                        cycleDurationMs = cycleDurationMs + (int)(Math.random() * 100) - 50;
                        cycleDurationMs = Math.max(220, cycleDurationMs); // piso de seguridad
                    }
                }

                /**
                 * Si arranca un nuevo ciclo, incrementa el contador y setea la diástole
                 */
                // Empezamos un nuevo ciclo (Nodo SA se despolariza)
                heartState.incrementCycle();
                heartState.diastole();
                
                // El nodo SA emite la señal a las aurículas
                heartState.signalAtria();

                // Esperamos el tiempo del ciclo antes del próximo latido
                heartState.awaitPacing(cycleDurationMs);
            } catch (InterruptedException e) {
                // If stopped or interrupted, loop continues but might exit if running=false
            }
        }
    }
}
