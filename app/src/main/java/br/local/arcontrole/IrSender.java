package br.local.arcontrole;

import android.content.Context;
import android.hardware.ConsumerIrManager;
import android.util.Log;

import br.local.arcontrole.ir.AcProtocol;
import br.local.arcontrole.ir.AcState;
import br.local.arcontrole.ir.IrPattern;

/** Envia comandos pelo emissor infravermelho do celular. */
public final class IrSender {
    private static final String TAG = "ArControle";

    private IrSender() { }

    public static boolean hasEmitter(Context c) {
        ConsumerIrManager ir = (ConsumerIrManager) c.getSystemService(Context.CONSUMER_IR_SERVICE);
        return ir != null && ir.hasIrEmitter();
    }

    /** Envia o estado com o protocolo escolhido. Retorna null se deu certo, ou a mensagem de erro. */
    public static synchronized String send(Context c, AcProtocol protocol, AcState state) {
        ConsumerIrManager ir = (ConsumerIrManager) c.getSystemService(Context.CONSUMER_IR_SERVICE);
        if (ir == null || !ir.hasIrEmitter()) return "Este celular não tem emissor infravermelho.";
        IrPattern p = protocol.encode(state);
        try {
            ir.transmit(p.frequency, p.toArray());
            return null;
        } catch (RuntimeException e) {
            Log.e(TAG, "Falha ao transmitir", e);
            return "Falha ao transmitir: " + e.getMessage();
        }
    }

    /** Envia "times" vezes com intervalo, para agendamentos (o comando é idempotente). */
    public static String sendRepeated(Context c, AcProtocol protocol, AcState state, int times) {
        String err = null;
        for (int i = 0; i < times; i++) {
            err = send(c, protocol, state);
            if (err != null) return err;
            if (i < times - 1) {
                try { Thread.sleep(800); } catch (InterruptedException ignored) { }
            }
        }
        return err;
    }
}
