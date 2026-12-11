package br.local.arcontrole.ir;

/**
 * Protocolos infravermelhos suportados. Portados da biblioteca IRremoteESP8266
 * (https://github.com/crankyoldgit/IRremoteESP8266, licença LGPL-2.1),
 * seguindo a mesma ordem de ajustes da classe IRac dela.
 */
public enum AcProtocol {
    TCL112("TCL112 (Agratto Eco / TCL / Elgin Eco)", 16, 31, true),
    GREE("Gree", 16, 30, true),
    MIDEA("Midea / Springer", 17, 30, false);

    public final String label;
    public final int minTemp;
    public final int maxTemp;
    public final boolean supportsSwing;

    AcProtocol(String label, int minTemp, int maxTemp, boolean supportsSwing) {
        this.label = label;
        this.minTemp = minTemp;
        this.maxTemp = maxTemp;
        this.supportsSwing = supportsSwing;
    }

    public IrPattern encode(AcState s) {
        switch (this) {
            case GREE: return Gree.encode(s);
            case MIDEA: return Midea.encode(s);
            case TCL112:
            default: return Tcl112.encode(s);
        }
    }

    public static AcProtocol fromName(String name) {
        try { return valueOf(name); } catch (Exception e) { return TCL112; }
    }
}
