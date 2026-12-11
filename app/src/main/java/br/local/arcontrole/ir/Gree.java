package br.local.arcontrole.ir;

import static br.local.arcontrole.ir.Tcl112.setBits;

/** Protocolo Gree (modelo YAW1F). Porte de ir_Gree.cpp. */
final class Gree {
    private Gree() { }

    static final int HDR_MARK = 9000, HDR_SPACE = 4500, BIT_MARK = 620,
            ONE_SPACE = 1600, ZERO_SPACE = 540, MSG_SPACE = 19980;

    static final int MODE_AUTO = 0, MODE_COOL = 1, MODE_DRY = 2, MODE_FAN = 3, MODE_HEAT = 4;

    static int[] buildState(AcState s) {
        int[] st = new int[8];
        // stateReset: Temp=9, Light=1, unknown1=5, unknown2=4
        st[1] = setBits(st[1], 0, 4, 9);
        st[2] = setBits(st[2], 5, 1, 1);
        st[3] = setBits(st[3], 4, 4, 5);
        st[5] = setBits(st[5], 3, 3, 4);
        // setPower (byte 0 bit 3) + ModelA (byte 2 bit 6) no modelo YAW1F
        st[0] = setBits(st[0], 3, 1, s.power ? 1 : 0);
        st[2] = setBits(st[2], 6, 1, s.power ? 1 : 0);
        // setMode
        int mode = convertMode(s.mode);
        if (mode == MODE_AUTO) st = setTemp(st, 25);
        if (mode == MODE_DRY) st[0] = setBits(st[0], 4, 2, 1);
        st[0] = setBits(st[0], 0, 3, mode);
        // setTemp (modo automático trava em 25 °C)
        st = setTemp(st, s.temp);
        // setFan (modo desumidificar trava ventilador em 1)
        int fan = convertFan(s.fan);
        if ((st[0] & 0x7) == MODE_DRY) fan = 1;
        st[0] = setBits(st[0], 4, 2, fan);
        // setSwingVertical(auto, posição)
        st[0] = setBits(st[0], 6, 1, s.swing ? 1 : 0);
        st[4] = setBits(st[4], 0, 4, s.swing ? 1 : 0);
        // SwingH off, IFeel off, Light on, Turbo off, Econo off, XFan off, Sleep off
        st[4] = setBits(st[4], 4, 3, 0);
        st[5] = setBits(st[5], 2, 1, 0);
        st[2] = setBits(st[2], 5, 1, 1);
        st[2] = setBits(st[2], 4, 1, 0);
        st[7] = setBits(st[7], 2, 1, 0);
        st[2] = setBits(st[2], 7, 1, 0);
        st[0] = setBits(st[0], 7, 1, 0);
        // checksum (mesmo algoritmo de bloco do Kelvinator)
        int sum = 10;
        for (int i = 0; i < 4; i++) sum += st[i] & 0xF;
        for (int i = 4; i < 7; i++) sum += st[i] >> 4;
        st[7] = setBits(st[7], 4, 4, sum & 0xF);
        return st;
    }

    private static int[] setTemp(int[] st, int celsius) {
        int c = Math.max(16, Math.min(30, celsius));
        st[3] = setBits(st[3], 3, 1, 0); // Celsius
        if ((st[0] & 0x7) == MODE_AUTO) c = 25;
        st[1] = setBits(st[1], 0, 4, c - 16);
        st[3] = setBits(st[3], 2, 1, (c * 2) & 1);
        return st;
    }

    static IrPattern encode(AcState s) {
        int[] st = buildState(s);
        IrPattern p = new IrPattern(38000);
        // Bloco 1
        p.mark(HDR_MARK);
        p.space(HDR_SPACE);
        for (int i = 0; i < 4; i++) p.data(BIT_MARK, ONE_SPACE, BIT_MARK, ZERO_SPACE, st[i], 8, false);
        // Rodapé do bloco 1: 0b010 (3 bits)
        p.data(BIT_MARK, ONE_SPACE, BIT_MARK, ZERO_SPACE, 0b010, 3, false);
        p.mark(BIT_MARK);
        p.space(MSG_SPACE);
        // Bloco 2
        for (int i = 4; i < 8; i++) p.data(BIT_MARK, ONE_SPACE, BIT_MARK, ZERO_SPACE, st[i], 8, false);
        p.mark(BIT_MARK);
        p.space(MSG_SPACE);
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
            case LOW:
            case MED: return 2;
            case HIGH: return 3;
            default: return 0;
        }
    }
}
