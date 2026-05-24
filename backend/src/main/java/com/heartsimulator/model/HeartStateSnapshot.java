package com.heartsimulator.model;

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
        boolean manualPause,
        double tdpRotationAngle
) {}