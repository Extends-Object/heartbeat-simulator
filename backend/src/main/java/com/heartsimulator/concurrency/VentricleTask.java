package com.heartsimulator.concurrency;

import com.heartsimulator.model.HeartState;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;

@Component
public class VentricleTask implements Runnable {

    private final HeartState heartState;
    private final Pacemaker pacemaker;

    public VentricleTask(HeartState heartState, Pacemaker pacemaker) {
        this.heartState = heartState;
        this.pacemaker = pacemaker;
    }

    /**
     * Inicia el hilo
     */
    @PostConstruct
    public void start() {
        Thread thread = new Thread(this, "Ventricle-Thread");
        thread.start();
    }

    @Override
    public void run() {
        while (true) {
            try {
                // 1. Esperar la señal del Nodo AV (proveniente de las aurículas)
                heartState.waitForVentricleSignal();

                // Simulamos el retraso del Nodo AV (~100ms a 60bpm)
                long cycleDuration = (60 * 1000) / pacemaker.getBpm();
                heartState.awaitPacing((long)(cycleDuration * 0.10));

                // 2. Contracción Isovolumétrica
                heartState.isovolumetricContraction();
                heartState.awaitPacing((long)(cycleDuration * 0.05)); // Muy breve

                // 3. Eyección Ventricular
                heartState.ventricularEjection();
                heartState.awaitPacing((long)(cycleDuration * 0.25)); // Fase de eyección

                // 4. Relajación Isovolumétrica
                heartState.isovolumetricRelaxation();

            } catch (InterruptedException e) {
                // Loop continues
            }
        }
    }
}
