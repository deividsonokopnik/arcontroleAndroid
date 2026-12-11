package br.local.arcontrole.ir;

import java.util.ArrayList;
import java.util.List;

/**
 * Sequência de pulsos infravermelhos (marca = LED aceso, espaço = apagado),
 * em microssegundos, no formato que o ConsumerIrManager do Android espera.
 * Marcas/espaços consecutivos são somados e durações zero são ignoradas.
 */
public final class IrPattern {
    public final int frequency;
    private final List<Integer> durations = new ArrayList<>();
    private boolean lastIsMark = false;

    public IrPattern(int frequency) {
        this.frequency = frequency;
    }

    public void mark(int us) { add(true, us); }

    public void space(int us) { add(false, us); }

    private void add(boolean isMark, int us) {
        if (us <= 0) return;
        if (durations.isEmpty()) {
            if (!isMark) return; // padrão sempre começa com marca
            durations.add(us);
            lastIsMark = true;
            return;
        }
        if (isMark == lastIsMark) {
            int i = durations.size() - 1;
            durations.set(i, durations.get(i) + us);
        } else {
            durations.add(us);
            lastIsMark = isMark;
        }
    }

    /** Envia bits de "data" (até 64), LSB primeiro ou MSB primeiro. */
    public void data(int oneMark, int oneSpace, int zeroMark, int zeroSpace,
                     long data, int nbits, boolean msbFirst) {
        if (msbFirst) {
            for (int b = nbits - 1; b >= 0; b--) bit((data >>> b) & 1L, oneMark, oneSpace, zeroMark, zeroSpace);
        } else {
            for (int b = 0; b < nbits; b++) bit((data >>> b) & 1L, oneMark, oneSpace, zeroMark, zeroSpace);
        }
    }

    private void bit(long v, int oneMark, int oneSpace, int zeroMark, int zeroSpace) {
        if (v != 0) { mark(oneMark); space(oneSpace); } else { mark(zeroMark); space(zeroSpace); }
    }

    /** Padrão final; remove o último espaço (pausa final não é necessária). */
    public int[] toArray() {
        int n = durations.size();
        if (n > 0 && !lastIsMark) n--;
        int[] out = new int[n];
        for (int i = 0; i < n; i++) out[i] = durations.get(i);
        return out;
    }

    /** Versão com o espaço final, usada só na comparação com a biblioteca original. */
    public int[] toArrayWithTrailingSpace() {
        int[] out = new int[durations.size()];
        for (int i = 0; i < out.length; i++) out[i] = durations.get(i);
        return out;
    }

    public long totalMicros() {
        long t = 0;
        for (int d : toArray()) t += d;
        return t;
    }
}
