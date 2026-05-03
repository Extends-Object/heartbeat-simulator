package com.heartsimulator.concurrency;

import com.heartsimulator.model.HeartState;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;

@Component
public class Pacemaker implements Runnable {

    private final HeartState heartState;
    private int bpm = 60; // Frecuencia cardíaca inicial
    private boolean running = true;

    public Pacemaker(HeartState heartState) {
        this.heartState = heartState;
    }

    @PostConstruct
    public void start() {
        Thread pacemakerThread = new Thread(this, "SA-Node-Thread");
        pacemakerThread.start();
    }

    public void setBpm(int bpm) {
        if (bpm > 0) {
            this.bpm = bpm;
        }
    }

    public int getBpm() {
        return bpm;
    }

    @Override
    public void run() {
        while (running) {
            try {
                // Calcular el tiempo de un ciclo cardíaco completo en ms
                int cycleDurationMs = (60 * 1000) / bpm;
                
                // Manejo de patologías en el Marcapasos
                HeartState.Patologia pat = heartState.getPatologia();

                if (pat == HeartState.Patologia.ASISTOLIA) {
                    // En asistolia, el corazón no late, solo mantenemos la diástole base
                    heartState.incrementCycle();
                    heartState.diastole();
                    heartState.awaitPacing(1000); // Dormir
                    continue; // Saltar el ciclo de latido
                }

                if (pat == HeartState.Patologia.FIB_AURICULAR) {
                    cycleDurationMs = 250 + (int)(Math.random() * 1000);
                }
                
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
