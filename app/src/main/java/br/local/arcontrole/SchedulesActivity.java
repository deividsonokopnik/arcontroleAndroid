package br.local.arcontrole;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.NumberPicker;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.TimePicker;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import br.local.arcontrole.ir.AcProtocol;

public class SchedulesActivity extends Activity {
    private final List<Schedule> items = new ArrayList<>();
    private Adapter adapter;
    private TextView txtEmpty;
    private ListView list;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_schedules);
        setTitle("Agendamentos");
        list = findViewById(R.id.list);
        txtEmpty = findViewById(R.id.txtEmpty);
        adapter = new Adapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> showEditor(items.get(pos)));
        list.setOnItemLongClickListener((p, v, pos, id) -> {
            final Schedule s = items.get(pos);
            new AlertDialog.Builder(this)
                    .setTitle("Apagar agendamento?")
                    .setMessage(s.timeText() + " · " + s.daysText() + "\n" + s.actionText())
                    .setPositiveButton("Apagar", (d, w) -> {
                        Scheduler.cancelSchedule(this, s.id);
                        Prefs.delete(this, s.id);
                        reload();
                    })
                    .setNegativeButton("Cancelar", null)
                    .show();
            return true;
        });
        findViewById(R.id.btnAdd).setOnClickListener(v -> {
            Schedule s = new Schedule();
            s.state = Prefs.state(this).copy();
            s.state.power = true;
            showEditor(s);
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
    }

    private void reload() {
        items.clear();
        items.addAll(Prefs.schedules(this));
        Collections.sort(items, (a, b) -> (a.hour * 60 + a.minute) - (b.hour * 60 + b.minute));
        adapter.notifyDataSetChanged();
        boolean empty = items.isEmpty();
        txtEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        list.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    private void save(Schedule s) {
        Prefs.upsert(this, s);
        Scheduler.rescheduleAll(this);
        reload();
        if (s.enabled) {
            long next = s.nextTrigger(System.currentTimeMillis());
            if (next > 0) {
                SimpleDateFormat f = new SimpleDateFormat("EEEE, HH:mm", new Locale("pt", "BR"));
                Toast.makeText(this, "Próximo disparo: " + f.format(new Date(next)), Toast.LENGTH_LONG).show();
            }
        }
    }

    private void showEditor(final Schedule original) {
        final View view = LayoutInflater.from(this).inflate(R.layout.dialog_schedule, null);
        final TimePicker tp = view.findViewById(R.id.timePicker);
        final LinearLayout daysRow = view.findViewById(R.id.daysRow);
        final RadioGroup rg = view.findViewById(R.id.rgAction);
        final RadioButton rbOn = view.findViewById(R.id.rbOn);
        final RadioButton rbOff = view.findViewById(R.id.rbOff);
        final View onOptions = view.findViewById(R.id.onOptions);
        final Spinner spMode = view.findViewById(R.id.spMode);
        final Spinner spFan = view.findViewById(R.id.spFan);
        final NumberPicker npTemp = view.findViewById(R.id.npTemp);

        tp.setIs24HourView(true);
        tp.setHour(original.hour);
        tp.setMinute(original.minute);

        // Dias: Seg..Dom (valores do Calendar)
        final int[] order = {Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY,
                Calendar.FRIDAY, Calendar.SATURDAY, Calendar.SUNDAY};
        final String[] names = {"S", "T", "Q", "Q", "S", "S", "D"};
        final CheckBox[] boxes = new CheckBox[7];
        for (int i = 0; i < 7; i++) {
            CheckBox cb = new CheckBox(this);
            cb.setText(names[i]);
            cb.setChecked(Schedule.hasDay(original.days, order[i]));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            daysRow.addView(cb, lp);
            boxes[i] = cb;
        }

        spMode.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, Labels.modeNames()));
        spMode.setSelection(Labels.indexOf(original.state.mode));
        spFan.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, Labels.fanNames()));
        spFan.setSelection(Labels.indexOf(original.state.fan));

        AcProtocol protocol = Prefs.protocol(this);
        npTemp.setMinValue(protocol.minTemp);
        npTemp.setMaxValue(protocol.maxTemp);
        npTemp.setValue(Math.max(protocol.minTemp, Math.min(protocol.maxTemp, original.state.temp)));
        npTemp.setWrapSelectorWheel(false);

        if (original.turnOn) rbOn.setChecked(true); else rbOff.setChecked(true);
        onOptions.setVisibility(original.turnOn ? View.VISIBLE : View.GONE);
        rg.setOnCheckedChangeListener((group, checkedId) ->
                onOptions.setVisibility(checkedId == R.id.rbOn ? View.VISIBLE : View.GONE));

        new AlertDialog.Builder(this)
                .setTitle(original.id == 0 ? "Novo agendamento" : "Editar agendamento")
                .setView(view)
                .setPositiveButton("Salvar", (d, w) -> {
                    Schedule s = new Schedule();
                    s.id = original.id;
                    s.enabled = true;
                    s.hour = tp.getHour();
                    s.minute = tp.getMinute();
                    int days = 0;
                    for (int i = 0; i < 7; i++) if (boxes[i].isChecked()) days |= 1 << (order[i] - 1);
                    s.days = days;
                    s.turnOn = rbOn.isChecked();
                    s.state = original.state.copy();
                    s.state.power = true;
                    s.state.mode = Labels.MODES[spMode.getSelectedItemPosition()];
                    s.state.fan = Labels.FANS[spFan.getSelectedItemPosition()];
                    s.state.temp = npTemp.getValue();
                    save(s);
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private class Adapter extends BaseAdapter {
        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int position) { return items.get(position); }
        @Override public long getItemId(int position) { return items.get(position).id; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View v = convertView != null ? convertView
                    : LayoutInflater.from(SchedulesActivity.this).inflate(R.layout.item_schedule, parent, false);
            final Schedule s = items.get(position);
            ((TextView) v.findViewById(R.id.txtTime)).setText(s.timeText());
            ((TextView) v.findViewById(R.id.txtDays)).setText(s.daysText());
            ((TextView) v.findViewById(R.id.txtAction)).setText(s.actionText());
            Switch sw = v.findViewById(R.id.swEnabled);
            sw.setOnCheckedChangeListener(null);
            sw.setChecked(s.enabled);
            final View row = v;
            sw.setOnCheckedChangeListener((b, checked) -> {
                s.enabled = checked;
                row.setAlpha(checked ? 1f : 0.5f);
                Prefs.upsert(SchedulesActivity.this, s);
                Scheduler.rescheduleAll(SchedulesActivity.this);
            });
            v.setAlpha(s.enabled ? 1f : 0.5f);
            return v;
        }
    }
}
