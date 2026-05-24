package com.heartsimulator.controller;

import com.heartsimulator.concurrency.Pacemaker;
import com.heartsimulator.model.HeartState;
import com.heartsimulator.model.HeartStateSnapshot;
import com.heartsimulator.model.Patologia;
import com.heartsimulator.model.SimMode;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

@RestController
@RequestMapping("/api/heart")
@CrossOrigin(origins = "*")                 // Permitir requests desde React (Vite: localhost:5173)
public class HeartController {

    private final HeartState heartState;
    private final Pacemaker pacemaker;
    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();

    public HeartController(HeartState heartState, Pacemaker pacemaker) {
        this.heartState = heartState;
        this.pacemaker = pacemaker;

        // Configurar el listener en el HeartState
        this.heartState.setOnStateChange(this::broadcastState);
    }

    /**
     * Cuando el navegador hace GET /stream se crea el Emitter, se agrega a la lista
     * Porque puede haber varios clientes mirando a la vez
     * Se captura el primer snapshot y lo envía como evento al cliente
     * Se retorna el emitter (la conexión queda abierta, no se cierra)
     * @return
     */
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamHeartState() {
        SseEmitter emitter = new SseEmitter(Long.MAX_VALUE); // Timeout infinito
        emitters.add(emitter);

        try {
            // Enviar un snapshot inicial inmediatamente para evitar que el frontend espere si está pausado
            HeartStateSnapshot snapshot = heartState.getSnapshot();
            emitter.send(SseEmitter.event().name("heartbeat").data(snapshot));
        } catch (IOException e) {
            emitters.remove(emitter);
        }

        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> emitters.remove(emitter));
        emitter.onError((e) -> emitters.remove(emitter));

        return emitter;
    }


    /**
     * Al mover la barra de BPM en frontend, el componente dispara una petición HTTP
     * POST /api/heart/bpm?bpm= un valor
     * Spring recibe la petición y la enruta al método
     * Extrae del query string el parámetro: si no es entero o no lo encuentra retorna 400
     * No retorna nada/ es void: Spring responde 200 OK y cuerpo vacío
     * @param bpm latidos por minuto, típicamente 30–200
     */
    @PostMapping("/bpm")
    public void setBpm(@RequestParam int bpm) {
        if (bpm < 20 || bpm > 250) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "BPM fuera de rango");
        }
        pacemaker.setBpm(bpm);
    }


    /**
     * Obtiene el BPM actual guardado en el Pacemaker
     * @return
     */
    @GetMapping("/bpm")
    public int getBpm() {
        return pacemaker.getBpm();
    }


    /**
     * Hace un POST /api/heart/patologia y manda el tipo de patología seleccionada en frontend
     * Patología es un ENUM --> Convierte el string a clase
     * Establece la patología para que se cargue el nuevo estado
     * Dependiendo del tipo de patología --> Setea el BPM
     * @param tipo
     */
    @PostMapping("/patologia")
    public void setPatologia(@RequestParam String tipo) {
        try {
            Patologia pat = Patologia.valueOf(tipo.toUpperCase());
            heartState.setPatologia(pat);
            
            // Forzamos BPM según la patología
            if (pat == Patologia.FIB_VENTRICULAR) {
                pacemaker.setBpm(200);              // Fibrilación rápida
            } else if (pat == Patologia.FIB_AURICULAR) {
                pacemaker.setBpm(120);              // Taquicardia irregular
            } else if (pat == Patologia.NORMAL) {
                pacemaker.setBpm(60);               // Volver a un ritmo normal por defecto
            } else if (pat == Patologia.TORSADES_DE_POINTES) {
                pacemaker.setBpm(220);              // Taquicardia ventricular 200-250 lpm
            }
        } catch (IllegalArgumentException e) {
            // Ignorar tipo inválido
        }
    }


    /**
     * Toma la acción desde el frontend y ejecuta seggún lo definido en el modelo
     *
     * @param action
     * @param mode
     */
    @PostMapping("/command")
    public void executeCommand(@RequestParam String action, @RequestParam(required = false) String mode) {
        switch (action.toUpperCase()) {
            case "PLAY":
                heartState.play();      // Reanuda la simulación
                break;
            case "PAUSE":
                heartState.pause();     // Pausa la simulación
                break;
            case "STOP":
                heartState.stopSim();   // Detiene la simulación y resetea los valores por defecto
                break;
            case "STEP":
                heartState.nextStep();  // Avanza un paso en modo STEP
                break;
            case "SET_MODE":
                if (mode != null) {
                    heartState.setMode(SimMode.valueOf(mode.toUpperCase()));
                }
                break;
            case "SHOCK":
                heartState.shock();     // Desfibrila y resetea el BPM a 60
                pacemaker.setBpm(60);
                heartState.setTdpRotationAngle(0.0); // Resetear rotación de TdP si aplica
                break;
        }
    }

    /**
     * Lee la lista de emitters y les envía un snapshot
     * Este es el objeto que envía los snapshot como eventos, para quien lo necesite (el frontend)
     * Cada send() viaja por la conexión abierta y llega al navegador como un evento EventSource.
     * Luego, el frontend pinta los elementos en tiempo real
     * @param snapshot
     */
    private void broadcastState(HeartStateSnapshot snapshot) {
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().name("heartbeat").data(snapshot));
            } catch (IOException e) {
                emitters.remove(emitter);
            }
        }
    }

    /**
     * Uso de SSE
     * El servidor manda datos continuos al frontend, el frontend solo los pinta
     *
     * Fase 1: Arranque de la app - Todavía sin clientes - Ocurre la primera y única vez
     *         Spring crea los beans:
     *              Cuando crea el bean del controller, ejecuta el constructor
     *              En este momento la lista de emitters está vacía
     *              Cuando llama a setOnStateChange() en el constructor registra el listener
     *
     *              Como el listener ya está registrado, el corazón emite snapshots pero la lambda recorre
     *                  una lista vacía y no se envía nada a nadie
     *              Todavía no ocurre GET /stream
     *
     * Fase 2: El navegador hace GET /stream
     *         Spring entra a @GetMapping("/stream") y crea un nuevo emitter añadiéndolo a la lista
     *         Lo retorna y entonces Spring mantiene la conexión HTTP abierta
     *         Desde acá, el siguiente snapshot disparado encuentra el emitter en la lista y
     *         este hace send(snapshot)
     *         El navegador recibe el evento y pinta los datos
     *
     *
     */

}
