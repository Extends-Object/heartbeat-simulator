package com.heartsimulator.concurrency;

import com.heartsimulator.model.HeartState;
import com.heartsimulator.model.Patologia;

import java.util.concurrent.Semaphore;

/**
 * PurkinjeFiber — representa una región del sistema de conducción ventricular.
 *
 * En condiciones normales las fibras de Purkinje se activan de forma coordinada,
 * produciendo un frente de onda eléctrico uniforme (QRS estrecho).
 *
 * En Torsades de Pointes, los períodos refractarios de cada fibra se vuelven
 * irregulares: algunas fibras se recuperan antes de tiempo (postdespolarizaciones
 * tempranas) y disparan desde focos distintos.  Eso rota el eje del QRS con cada
 * latido, generando la firma sinusoidal característica de TdP.
 *
 * Mecánica del semáforo:
 *   - depolarizationToken (Semaphore(1)) es compartido por las 3 fibras.
 *   - Solo la fibra que obtiene el permiso "lidera" el frente de onda ese ciclo.
 *   - Tras liderar, la fibra espera su período refractario antes de liberar.
 *   - En TdP el período refractario es aleatorio e individual → distintas fibras
 *     lideran en distintos ciclos → rotación del eje del QRS.
 */
public class PurkinjeFiber implements Runnable {

    private final String name;
    private final HeartState heartState;
    private final Semaphore depolarizationToken;

    /**
     * Período refractario base de esta fibra (ms).
     * Cada fibra tiene un valor distinto para que, incluso en condiciones normales,
     * haya una ligera variabilidad interindividual.
     */
    private final long baseRefractoryPeriodMs;

    private volatile boolean running = true;

    /**
     * @param name                 Nombre identificador del hilo (ej. "Purkinje-Fiber-1")
     * @param heartState           Estado compartido del corazón
     * @param depolarizationToken  Semáforo binario compartido entre las 3 fibras
     * @param baseRefractoryPeriodMs Período refractario base de esta fibra en ms
     */
    public PurkinjeFiber(String name,
                         HeartState heartState,
                         Semaphore depolarizationToken,
                         long baseRefractoryPeriodMs) {
        this.name = name;
        this.heartState = heartState;
        this.depolarizationToken = depolarizationToken;
        this.baseRefractoryPeriodMs = baseRefractoryPeriodMs;
    }

    public void stop() {
        running = false;
    }

    @Override
    public void run() {
        while (running) {
            try {
                Patologia pat = heartState.getPatologia();

                // Esta fibra solo actúa cuando hay TdP activa.
                // Cuando la patología cambia, el hilo queda en espera pasiva.
                if (pat != Patologia.TORSADES_DE_POINTES) {
                    Thread.sleep(200);
                    continue;
                }

                // ── ADQUIRIR el token de despolarización ──────────────────────────────
                // Solo una fibra puede liderar el frente de onda a la vez.
                // Las otras dos quedan bloqueadas aquí hasta que se libere el semáforo.
                depolarizationToken.acquire();

                // Verificar que TdP siga activa después de la espera
                if (heartState.getPatologia() != Patologia.TORSADES_DE_POINTES) {
                    depolarizationToken.release();
                    continue;
                }

                // ── PERÍODO REFRACTARIO ───────────────────────────────────────────────
                // En TdP, el período refractario varía aleatoriamente entre fibras.
                // Esto modela las postdespolarizaciones tempranas (EADs):
                // algunas fibras se "escapan" antes de completar su recuperación.
                long refractoryPeriod = computeRefractoryPeriod();
                Thread.sleep(refractoryPeriod);

                // ── LIBERAR el token ──────────────────────────────────────────────────
                // La fibra cede el control; la siguiente que estaba bloqueada en acquire()
                // puede ahora tomar el liderazgo.
                depolarizationToken.release();

                // Pequeña pausa antes del próximo intento de adquisición
                // (evita que la misma fibra gane siempre el semáforo consecutivamente)
                Thread.sleep(30 + (long)(Math.random() * 50));

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /**
     * Calcula el período refractario de esta fibra para el ciclo actual.
     *
     * En TdP: varía entre 60 % y 140 % del período base, de forma aleatoria.
     * Esto modela la heterogeneidad de recuperación entre regiones ventriculares
     * que es la causa mecanística de la rotación del eje del QRS.
     *
     * @return período refractario en ms
     */
    private long computeRefractoryPeriod() {
        double variabilityFactor = 0.6 + Math.random() * 0.8; // [0.6, 1.4]
        return (long)(baseRefractoryPeriodMs * variabilityFactor);
    }

    public String getFiberName() {
        return name;
    }
}
