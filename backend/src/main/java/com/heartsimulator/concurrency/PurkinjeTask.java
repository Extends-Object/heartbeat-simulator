package com.heartsimulator.concurrency;

import com.heartsimulator.model.HeartState;
import com.heartsimulator.model.Patologia;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.util.concurrent.Semaphore;
import com.heartsimulator.concurrency.Pacemaker;

/**
 * PurkinjeTask — coordinador del sistema de conducción ventricular para TdP.
 *
 * Responsabilidades:
 *   1. Crear el Semaphore(1) compartido (token de despolarización).
 *   2. Instanciar y arrancar las 3 PurkinjeFiber con períodos refractarios distintos.
 *   3. Monitorear el estado de la simulación cuando TdP está activa:
 *      - Avanzar el ángulo de rotación del QRS (tdpRotationAngle) en HeartState
 *        para que los cases del switch produzcan la amplitud sinusoidal característica.
 *      - Contar los ciclos de TdP (clínicamente: 5 a 20 latidos).
 *      - Decidir el desenlace: terminación espontánea → NORMAL,
 *        o degeneración → FIB_VENTRICULAR.
 *
 * El semáforo en este contexto:
 *   No protege datos compartidos (eso ya lo hace el ReentrantLock de HeartState).
 *   Modela la exclusividad del frente de onda eléctrico: en cada instante solo
 *   una fibra de Purkinje puede "liderar" la despolarización ventricular.
 *   Cuando los períodos refractarios son irregulares (TdP), distintas fibras
 *   ganan el token en distintos ciclos → el eje eléctrico rota → firma de TdP.
 */
@Component
public class PurkinjeTask implements Runnable {

    // ── Semáforo compartido ───────────────────────────────────────────────────
    // Semaphore(1): token binario de despolarización.
    // Solo una de las 3 fibras puede tenerlo a la vez.
    private final Semaphore depolarizationToken = new Semaphore(1);

    private final HeartState heartState;
    private final Pacemaker pacemaker;

    // Incremento de ángulo por ciclo (radianes).
    // 2π / ~8 ciclos = 0.785 rad → la amplitud completa un giro en ~8 latidos,
    // haciendo la "torsión del eje" claramente visible en el ECG.
    private static final double ANGLE_INCREMENT = Math.PI / 4.0;

    // Número de ciclos de TdP antes de resolver (sorteado al inicio de cada episodio)
    private int maxTdpCycles = 10;
    private int currentTdpCycle = 0;

    // Probabilidad de degeneración a FV (vs. terminación espontánea)
    private static final double FV_DEGENERATION_PROBABILITY = 0.45;

    public PurkinjeTask(HeartState heartState, Pacemaker pacemaker) {
        this.heartState = heartState;
        this.pacemaker = pacemaker;
    }

    @PostConstruct
    public void start() {
        // Arrancar las 3 fibras con períodos refractarios base distintos.
        // La diferencia entre ellas es la que provoca la heterogeneidad de
        // recuperación que desencadena TdP cuando el QT se prolonga.
        PurkinjeFiber fiber1 = new PurkinjeFiber("Purkinje-Fiber-1", heartState, depolarizationToken, 120);
        PurkinjeFiber fiber2 = new PurkinjeFiber("Purkinje-Fiber-2", heartState, depolarizationToken, 150);
        PurkinjeFiber fiber3 = new PurkinjeFiber("Purkinje-Fiber-3", heartState, depolarizationToken, 180);

        new Thread(fiber1, "Purkinje-Fiber-1").start();
        new Thread(fiber2, "Purkinje-Fiber-2").start();
        new Thread(fiber3, "Purkinje-Fiber-3").start();

        // Hilo coordinador
        Thread coordinator = new Thread(this, "Purkinje-Coordinator");
        coordinator.setDaemon(true);
        coordinator.start();

        System.out.println("[PurkinjeTask] Sistema de Purkinje iniciado con Semaphore(1) compartido entre 3 fibras.");
    }

    @Override
    public void run() {
        while (true) {
            try {
                Patologia pat = heartState.getPatologia();

                if (pat != Patologia.TORSADES_DE_POINTES) {
                    // Fuera de TdP: resetear estado y esperar
                    currentTdpCycle = 0;
                    heartState.setTdpRotationAngle(0.0);
                    Thread.sleep(300);
                    continue;
                }

                // ── TdP ACTIVA ────────────────────────────────────────────────────────

                // Primer ciclo del episodio: sortear duración (5-20 latidos)
                if (currentTdpCycle == 0) {
                    maxTdpCycles = 5 + (int)(Math.random() * 16); // [5, 20]
                    // Iniciar el ángulo en π/3 para que el primer QRS ya tenga
                    // amplitud visible (sin(π/3)≈0.87) en vez de comenzar plano en 0
                    heartState.setTdpRotationAngle(Math.PI / 3.0);
                    System.out.printf("[PurkinjeTask] Episodio de TdP iniciado. Duración sorteada: %d ciclos.%n", maxTdpCycles);
                }

                // Avanzar el ángulo de rotación del QRS
                // Esto modela visualmente la "torsión" del eje eléctrico
                double currentAngle = heartState.getTdpRotationAngle();
                heartState.setTdpRotationAngle(currentAngle + ANGLE_INCREMENT);

                currentTdpCycle++;

                System.out.printf("[PurkinjeTask] TdP ciclo %d/%d — ángulo QRS: %.2f rad%n",
                        currentTdpCycle, maxTdpCycles, heartState.getTdpRotationAngle());

                // ── RESOLUCIÓN ────────────────────────────────────────────────────────
                if (currentTdpCycle >= maxTdpCycles) {
                    resolveTdp();
                    currentTdpCycle = 0;
                }

                // Esperar aproximadamente un ciclo cardíaco a 220 lpm (~270 ms)
                // con jitter para simular los R-R irregulares de TdP
                long cycleWait = 220 + (long)(Math.random() * 100);
                Thread.sleep(cycleWait);

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /**
     * Decide el desenlace del episodio de TdP según probabilidad clínica:
     *   - ~55 %: terminación espontánea → vuelve a NORMAL
     *   - ~45 %: degeneración → FIB_VENTRICULAR (la implementación existente toma el relevo)
     */
    private void resolveTdp() {
        if (Math.random() < FV_DEGENERATION_PROBABILITY) {
            System.out.println("[PurkinjeTask] TdP degenera en Fibrilación Ventricular.");
            heartState.setPatologia(Patologia.FIB_VENTRICULAR);
            pacemaker.setBpm(200); // FV → taquicardia rápida
        } else {
            System.out.println("[PurkinjeTask] TdP termina espontáneamente → ritmo sinusal.");
            heartState.setPatologia(Patologia.NORMAL);
            heartState.setTdpRotationAngle(0.0);
            pacemaker.setBpm(60); // Restaurar frecuencia sinusal normal
        }
    }
}
