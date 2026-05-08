package com.heartsimulator.concurrency;

import com.heartsimulator.model.HeartState;
import com.heartsimulator.model.Patologia;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;

@Component
public class AtriaTask implements Runnable {

    private final HeartState heartState;
    private final Pacemaker pacemaker;

    public AtriaTask(HeartState heartState, Pacemaker pacemaker) {
        this.heartState = heartState;
        this.pacemaker = pacemaker;
    }

    /**
     * Inicia el hilo
     */
    @PostConstruct
    public void start() {
        Thread thread = new Thread(this, "Atria-Thread");
        thread.start();
    }

    @Override
    public void run() {
        while (true) {
            try {
                // 1. Esperar la señal del Pacemaker (Nodo SA)
                heartState.waitForAtriaSignal();

                // 2. Sístole Auricular (Contracción)
                heartState.contractAtria();
                
                // Duración de la contracción auricular (~100ms a 60 bpm)
                long cycleDuration = (60 * 1000) / pacemaker.getBpm();
                heartState.awaitPacing((long)(cycleDuration * 0.12)); 

                // 3. Señal al Nodo AV (Ventrículos) antes de relajarse
                if (heartState.getPatologia() == Patologia.FIB_AURICULAR) {
                    double rand = Math.random();
                    if (rand < 0.4) {
                        // NO señala (latido bloqueado por Nodo AV)
                    } else if (rand < 0.7) {
                        // Señal rápida
                        heartState.signalVentricle();
                    } else {
                        // Señal con ligero retraso
                        heartState.awaitPacing((long)(cycleDuration * 0.15));
                        heartState.signalVentricle();
                    }
                } else {
                    heartState.signalVentricle();
                }

                // 4. Relajación Auricular
                heartState.relaxAtria();

            } catch (InterruptedException e) {
                // Loop continues, waiting for next cycle
            }
        }
    }
}
