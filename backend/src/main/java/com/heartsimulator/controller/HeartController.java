package com.heartsimulator.controller;

import com.heartsimulator.concurrency.Pacemaker;
import com.heartsimulator.model.HeartState;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

@RestController
@RequestMapping("/api/heart")
@CrossOrigin(origins = "*") // Permitir requests desde React (Vite: localhost:5173)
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

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamHeartState() {
        SseEmitter emitter = new SseEmitter(Long.MAX_VALUE); // Timeout infinito
        emitters.add(emitter);

        try {
            // Enviar un snapshot inicial inmediatamente para evitar que el frontend espere si está pausado
            HeartState.HeartStateSnapshot snapshot = heartState.getSnapshot();
            emitter.send(SseEmitter.event().name("heartbeat").data(snapshot));
        } catch (IOException e) {
            emitters.remove(emitter);
        }

        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> emitters.remove(emitter));
        emitter.onError((e) -> emitters.remove(emitter));

        return emitter;
    }

    @PostMapping("/bpm")
    public void setBpm(@RequestParam int bpm) {
        pacemaker.setBpm(bpm);
    }

    @GetMapping("/bpm")
    public int getBpm() {
        return pacemaker.getBpm();
    }

    @PostMapping("/patologia")
    public void setPatologia(@RequestParam String tipo) {
        try {
            HeartState.Patologia pat = HeartState.Patologia.valueOf(tipo.toUpperCase());
            heartState.setPatologia(pat);
            
            // Forzamos BPM según la patología
            if (pat == HeartState.Patologia.FIB_VENTRICULAR) {
                pacemaker.setBpm(200); // Fibrilación rápida
            } else if (pat == HeartState.Patologia.FIB_AURICULAR) {
                pacemaker.setBpm(120); // Taquicardia irregular
            } else if (pat == HeartState.Patologia.NORMAL) {
                pacemaker.setBpm(60); // Volver a un ritmo normal por defecto
            }
        } catch (IllegalArgumentException e) {
            // Ignorar tipo inválido
        }
    }

    @PostMapping("/command")
    public void executeCommand(@RequestParam String action, @RequestParam(required = false) String mode) {
        switch (action.toUpperCase()) {
            case "PLAY":
                heartState.play();
                break;
            case "PAUSE":
                heartState.pause();
                break;
            case "STOP":
                heartState.stopSim();
                break;
            case "STEP":
                heartState.nextStep();
                break;
            case "SET_MODE":
                if (mode != null) {
                    heartState.setMode(HeartState.SimMode.valueOf(mode.toUpperCase()));
                }
                break;
            case "SHOCK":
                heartState.shock();
                pacemaker.setBpm(60);
                break;
        }
    }

    private void broadcastState(HeartState.HeartStateSnapshot snapshot) {
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().name("heartbeat").data(snapshot));
            } catch (IOException e) {
                emitters.remove(emitter);
            }
        }
    }
}
