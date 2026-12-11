package br.local.arcontrole;

import br.local.arcontrole.ir.AcState;

/** Nomes em português para modos e velocidades. */
public final class Labels {
    private Labels() { }

    public static final AcState.Mode[] MODES = {
            AcState.Mode.COOL, AcState.Mode.HEAT, AcState.Mode.DRY, AcState.Mode.FAN, AcState.Mode.AUTO};
    public static final AcState.Fan[] FANS = {
            AcState.Fan.AUTO, AcState.Fan.LOW, AcState.Fan.MED, AcState.Fan.HIGH};

    public static String mode(AcState.Mode m) {
        switch (m) {
            case COOL: return "Frio";
            case HEAT: return "Quente";
            case DRY: return "Desumidificar";
            case FAN: return "Ventilar";
            default: return "Automático";
        }
    }

    public static String fan(AcState.Fan f) {
        switch (f) {
            case LOW: return "Baixo";
            case MED: return "Médio";
            case HIGH: return "Alto";
            default: return "Auto";
        }
    }

    public static String[] modeNames() {
        String[] out = new String[MODES.length];
        for (int i = 0; i < MODES.length; i++) out[i] = mode(MODES[i]);
        return out;
    }

    public static String[] fanNames() {
        String[] out = new String[FANS.length];
        for (int i = 0; i < FANS.length; i++) out[i] = fan(FANS[i]);
        return out;
    }

    public static int indexOf(AcState.Mode m) {
        for (int i = 0; i < MODES.length; i++) if (MODES[i] == m) return i;
        return 0;
    }

    public static int indexOf(AcState.Fan f) {
        for (int i = 0; i < FANS.length; i++) if (FANS[i] == f) return i;
        return 0;
    }
}
