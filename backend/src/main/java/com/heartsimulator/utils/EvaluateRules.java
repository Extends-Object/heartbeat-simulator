package com.heartsimulator.utils;

public class EvaluateRules {

    public void evaluateRules(boolean avValvesOpen, boolean slValvesOpen, double atrialPressure, double ventricularPressure, double arterialPressure, String flow) {
        boolean oldAv = avValvesOpen;
        boolean oldSl = slValvesOpen;

        /**
         * Si la presión auricular es mayor que la ventricular = se abren las válvulas AV
         * Si la presión ventricular es mayor que la arterial = se abren las válvulas SL
         */
        avValvesOpen = atrialPressure > ventricularPressure;
        slValvesOpen = ventricularPressure > arterialPressure;


        /**
         * Estados del flujo según si las válvulas están abiertas o cerradas
         * Logs de consola
         */
        if (slValvesOpen) {
            flow = "eyección";
        } else if (avValvesOpen) {
            flow = "pasivo";
        } else {
            flow = "sin flujo";
        }

        if (oldAv && !avValvesOpen) {
            System.out.println(">>> S1: 'lub' (Válvulas AV se cierran)");
        }
        if (oldSl && !slValvesOpen) {
            System.out.println(">>> S2: 'dub' (Válvulas Semilunares se cierran)");
        }
    }

}
