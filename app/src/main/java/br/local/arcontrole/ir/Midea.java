package br.local.arcontrole.ir;

/** Protocolo Midea 48 bits (Midea, Springer Midea, Comfee, Pioneer...). Porte de ir_Midea.cpp. */
final class Midea {
    private Midea() { }

    static final int TICK = 80;
    static final int BIT_MARK = 7 * TICK, ONE_SPACE = 21 * TICK, ZERO_SPACE = 7 * TICK,
            HDR_MARK = 56 * TICK, HDR_SPACE = 56 * TICK, MIN_GAP = (56 + 7 + 7) * TICK,
            MSG_GAP = 100000;

    static final int MODE_COOL = 0, MODE_DRY = 1, MODE_AUTO = 2, MODE_HEAT = 3, MODE_FAN = 4;

    /** Estado de 48 bits (byte 0 = checksum ... byte 5 = cabeçalho), como IRac::midea(). */
    static long buildState(AcState s) {
        int[] b = new int[6];
        // Comando normal, em Celsius: byte1 (sensor desativado) e byte2 (sem timer) = 0xFF
        b[1] = 0xFF;
        b[2] = 0xFF;
        int c = Math.max(17, Math.min(30, s.temp));
        // bits 0-4 = temperatura, bit 5 = Fahrenheit (0), bits 6-7 vêm do estado padrão (0b01)
        b[3] = 0x40 | ((c - 17) & 0x1F);
        int mode = convertMode(s.mode);
        b[4] = (mode & 0x7) | ((convertFan(s.fan) & 0x3) << 3) | (s.power ? 0x80 : 0);
        b[5] = 0xA1; // cabeçalho 0b10100, tipo comando (1)
        // checksum
        int sum = 0;
        for (int i = 1; i < 6; i++) sum += reverse8(b[i]);
        sum = (256 - sum) & 0xFF;
        b[0] = reverse8(sum);
        long v = 0;
        for (int i = 5; i >= 0; i--) v = (v << 8) | (b[i] & 0xFF);
        return v;
    }

    static IrPattern encode(AcState s) {
        long data = buildState(s);
        IrPattern p = new IrPattern(38000);
        for (int pass = 0; pass < 2; pass++) {
            p.mark(HDR_MARK);
            p.space(HDR_SPACE);
            for (int i = 8; i <= 48; i += 8) {
                int seg = (int) ((data >>> (48 - i)) & 0xFF);
                p.data(BIT_MARK, ONE_SPACE, BIT_MARK, ZERO_SPACE, seg, 8, true);
            }
            p.mark(BIT_MARK);
            p.space(MIN_GAP);
            data = ~data; // segunda metade: payload invertido
        }
        p.space(MSG_GAP);
        return p;
    }

    private static int reverse8(int x) {
        return Integer.reverse(x & 0xFF) >>> 24;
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
            case LOW: return 1;
            case MED: return 2;
            case HIGH: return 3;
            default: return 0;
        }
    }
}
