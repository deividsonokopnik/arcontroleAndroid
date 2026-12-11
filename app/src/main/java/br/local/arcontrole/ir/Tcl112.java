package br.local.arcontrole.ir;

/** Protocolo TCL 112 bits (Agratto Eco, TCL TAC-xx, Elgin Eco...). Porte de ir_Tcl.cpp. */
final class Tcl112 {
    private Tcl112() { }

    static final int HDR_MARK = 3000, HDR_SPACE = 1650, BIT_MARK = 500,
            ONE_SPACE = 1050, ZERO_SPACE = 325, GAP = 100000;

    static final int MODE_HEAT = 1, MODE_DRY = 2, MODE_COOL = 3, MODE_FAN = 7, MODE_AUTO = 8;
    static final int FAN_AUTO = 0, FAN_LOW = 2, FAN_MED = 3, FAN_HIGH = 5;
    static final int SWINGV_OFF = 0, SWINGV_ON = 7;

    /** Monta os 14 bytes do estado, como IRac::tcl112() com modelo TAC09CHSD. */
    static int[] buildState(AcState s) {
        int[] st = {0x23, 0xCB, 0x26, 0x01, 0x00, 0x24, 0x03, 0x07, 0x40, 0x00, 0x00, 0x00, 0x00, 0x03};
        // setModel(TAC09CHSD): isTcl = 1 (byte 12, bit 7)
        st[12] |= 0x80;
        // setPower (byte 5, bit 2)
        st[5] = setBits(st[5], 2, 1, s.power ? 1 : 0);
        // setMode (byte 6, bits 0-3). Modo ventilar força ventilador alto (depois sobrescrito).
        int mode = convertMode(s.mode);
        if (mode == MODE_FAN) st[8] = setBits(st[8], 0, 3, FAN_HIGH);
        st[6] = setBits(st[6], 0, 4, mode);
        // setTemp: resolução de 0,5 °C
        int c = Math.max(16, Math.min(31, s.temp));
        int halfDegrees = c * 2;
        st[12] = setBits(st[12], 5, 1, halfDegrees & 1);
        st[7] = setBits(st[7], 0, 4, 31 - halfDegrees / 2);
        // setFan (byte 8, bits 0-2)
        st[8] = setBits(st[8], 0, 3, convertFan(s.fan));
        // setSwingVertical (byte 8, bits 3-5)
        st[8] = setBits(st[8], 3, 3, s.swing ? SWINGV_ON : SWINGV_OFF);
        // setSwingHorizontal(false) (byte 12, bit 3)
        st[12] = setBits(st[12], 3, 1, 0);
        // setQuiet(false): mensagem normal, nada muda. setTurbo(false) (byte 6, bit 5)
        st[6] = setBits(st[6], 5, 1, 0);
        // setLight(true): bit limpo quando ligado (byte 5, bit 6)
        st[5] = setBits(st[5], 6, 1, 0);
        // setEcono(false) (byte 5, bit 7); setHealth(false) (byte 6, bit 4)
        st[5] = setBits(st[5], 7, 1, 0);
        st[6] = setBits(st[6], 4, 1, 0);
        // checksum: soma dos 13 primeiros bytes
        int sum = 0;
        for (int i = 0; i < 13; i++) sum += st[i];
        if (st[3] == 0x02) sum += 0xF;
        st[13] = sum & 0xFF;
        return st;
    }

    static IrPattern encode(AcState s) {
        int[] st = buildState(s);
        IrPattern p = new IrPattern(38000);
        p.mark(HDR_MARK);
        p.space(HDR_SPACE);
        for (int b : st) p.data(BIT_MARK, ONE_SPACE, BIT_MARK, ZERO_SPACE, b, 8, false);
        p.mark(BIT_MARK);
        p.space(GAP);
        return p;
    }

    private static int convertMode(AcState.Mode m) {
        switch (m) {
            case COOL: return MODE_COOL;
            case HEAT: return MODE_HEAT;
            case DRY: return MODE_DRY;
            case FAN: return MODE_FAN;
            default: return MODE_AUTO;
        }
    }

    private static int convertFan(AcState.Fan f) {
        switch (f) {
            case LOW: return FAN_LOW;
            case MED: return FAN_MED;
            case HIGH: return FAN_HIGH;
            default: return FAN_AUTO;
        }
    }

    static int setBits(int value, int offset, int nbits, int data) {
        int mask = ((1 << nbits) - 1) << offset;
        return ((value & ~mask) | ((data << offset) & mask)) & 0xFF;
    }
}
