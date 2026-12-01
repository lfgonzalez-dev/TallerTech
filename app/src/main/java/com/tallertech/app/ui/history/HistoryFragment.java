package com.tallertech.app.ui.history;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.TextView;
import androidx.annotation.*;
import androidx.core.util.Pair;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.*;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.tallertech.app.R;
import com.tallertech.app.data.local.*;
import com.tallertech.app.data.repository.*;
import com.tallertech.app.ui.common.PagedListLoader;
import com.tallertech.app.ui.common.RecordAdapter;
import com.tallertech.app.ui.orders.*;
import java.text.DateFormat;
import java.util.*;

/**
 * Historial de órdenes desde Room, por bloques (PagedListLoader). Búsqueda, estados y fechas se
 * aplican en SQL a todas las órdenes locales; cualquier cambio vuelve al primer bloque y al inicio.
 */
public final class HistoryFragment extends Fragment {
    private static final String RANGE_PICKER = "historyDateRange";
    private RecordAdapter adapter;
    private HistoryRepository repository;
    private PagedListLoader<HistoryEntry> pager;
    // Se conserva al volver desde el detalle (mismo fragmento) y al rotar (onSaveInstanceState).
    private final HistoryFilter filter = new HistoryFilter();
    private BottomSheetDialog sheet;
    private boolean bindingSheet;
    private int countRequest;
    private int lastCount = -1;

    public HistoryFragment() { super(R.layout.fragment_records); }

    @Override public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        if (state != null) filter.restore(state);
    }

    @Override public void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        filter.save(out);
        out.putBoolean("historySheetOpen", sheet != null && sheet.isShowing());
    }

    @SuppressWarnings("unchecked")
    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        ((TextView) view.findViewById(R.id.recordsTitle)).setText("Historial");
        view.findViewById(R.id.btnRecordsAction).setVisibility(View.GONE);
        view.findViewById(R.id.recordsStatus).setVisibility(View.GONE);
        view.findViewById(R.id.historyControls).setVisibility(View.VISIBLE);
        view.findViewById(R.id.btnRecordsBack).setOnClickListener(v -> getParentFragmentManager().popBackStack());
        repository = new HistoryRepository(requireContext());
        adapter = new RecordAdapter();
        RecyclerView list = view.findViewById(R.id.recordsList);
        list.setLayoutManager(new LinearLayoutManager(requireContext())); list.setAdapter(adapter);

        pager = new PagedListLoader<>(entry -> entry.orderId, new PagedListLoader.Listener<HistoryEntry>() {
            @Override public void onReplaced(@NonNull List<HistoryEntry> items, boolean restarted) {
                if (getView() != view) return;
                adapter.submit(rows(items));
                if (restarted) list.scrollToPosition(0);
                updateCount();
            }
            @Override public void onAppended(@NonNull List<HistoryEntry> items) {
                if (getView() == view) adapter.append(rows(items));
            }
            @Override public void onLoadingMore(boolean loading) {}
            @Override public void onError(@NonNull Exception e) {
                if (getView() == view) ((TextView) view.findViewById(R.id.historyResults)).setText(R.string.history_load_error);
            }
        });
        pager.attach(list);

        TextView search = view.findViewById(R.id.etHistorySearch);
        search.setText(filter.query);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                // Al restaurar la vista se repone el mismo texto: no es una búsqueda nueva.
                if (s.toString().equals(filter.query)) return;
                filter.query = s.toString();
                applyFilters();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        search.setOnEditorActionListener((v, action, event) -> {
            androidx.core.content.ContextCompat.getSystemService(requireContext(), android.view.inputmethod.InputMethodManager.class)
                    .hideSoftInputFromWindow(v.getWindowToken(), 0);
            return true;
        });
        view.findViewById(R.id.btnHistoryFilters).setOnClickListener(v -> openSheet());
        view.findViewById(R.id.btnHistoryClear).setOnClickListener(v -> clearAll());

        // El selector de rango sobrevive a la rotación, pero sus listeners no: se vuelven a conectar.
        Fragment picker = getChildFragmentManager().findFragmentByTag(RANGE_PICKER);
        if (picker instanceof MaterialDatePicker) attachRangeListeners((MaterialDatePicker<Pair<Long, Long>>) picker);

        updateControls();
        ((TextView) view.findViewById(R.id.historyResults)).setText(R.string.history_loading);
        // La carga inicial y la de onStart (LocalDataObserver) se agrupan en una sola consulta.
        pager.restart(this::loadPage);
        LocalDataObserver.observe(this, () -> pager.refresh());
        if (state != null && state.getBoolean("historySheetOpen")) openSheet();
    }

    @Override public void onDestroyView() {
        if (sheet != null) { sheet.dismiss(); sheet = null; }
        super.onDestroyView();
    }

    // Cada bloque lee el filtro vigente; cambiarlo reinicia la lista, así todos los bloques usan la misma consulta.
    private void loadPage(int offset, int limit, ResultCallback<List<HistoryEntry>> callback) {
        Calendar now = Calendar.getInstance();
        repository.getPage(new ArrayList<>(filter.statuses), filter.from(now), filter.to(now), filter.query, offset, limit, callback);
    }

    private void applyFilters() {
        updateControls();
        pager.restart(this::loadPage);
    }

    private void clearAll() {
        filter.clear();
        View view = getView();
        if (view != null) ((TextView) view.findViewById(R.id.etHistorySearch)).setText("");
        bindSheet();
        applyFilters();
    }

    /** Total con la misma búsqueda y filtros; las respuestas de consultas anteriores se descartan. */
    private void updateCount() {
        View view = getView();
        int request = ++countRequest;
        Calendar now = Calendar.getInstance();
        repository.count(new ArrayList<>(filter.statuses), filter.from(now), filter.to(now), filter.query, new ResultCallback<Integer>() {
            @Override public void onResult(Integer total) {
                if (request != countRequest || getView() != view) return;
                lastCount = total;
                showCount();
            }
            @Override public void onError(Exception error) {
                if (request == countRequest && getView() == view)
                    ((TextView) view.findViewById(R.id.historyResults)).setText(R.string.history_load_error);
            }
        });
    }

    private void showCount() {
        View view = getView();
        if (view == null || lastCount < 0) return;
        TextView results = view.findViewById(R.id.historyResults);
        int active = filter.activeCount();
        if (lastCount == 0) {
            // Sin órdenes en Room se mantiene el estado vacío; con búsqueda o filtros, "sin coincidencias".
            results.setText(filter.isEmpty() ? R.string.history_empty : R.string.history_no_matches);
        } else {
            String text = getResources().getQuantityString(R.plurals.history_results, lastCount, lastCount);
            if (active > 0) text += " · " + getResources().getQuantityString(R.plurals.history_active_filters, active, active);
            results.setText(text);
        }
        bindSheet();
    }

    private void updateControls() {
        View view = getView();
        if (view == null) return;
        int active = filter.activeCount();
        TextView badge = view.findViewById(R.id.historyFilterBadge);
        badge.setVisibility(active > 0 ? View.VISIBLE : View.GONE);
        badge.setText(String.valueOf(active));
        view.findViewById(R.id.btnHistoryFilters).setContentDescription(active > 0
                ? getString(R.string.history_filters_description, active) : getString(R.string.history_filters_title));
        view.findViewById(R.id.btnHistoryClear).setVisibility(filter.isEmpty() ? View.GONE : View.VISIBLE);
        showCount();
    }

    private List<RecordAdapter.Row> rows(List<HistoryEntry> entries) {
        List<RecordAdapter.Row> rows = new ArrayList<>();
        for (HistoryEntry entry : entries) rows.add(RecordAdapter.Row.history(
                entry.code, entry.status, entry.equipmentName, entry.clientName,
                DateFormat.getDateInstance().format(new Date(entry.entryDate)), text(entry.technician),
                text(entry.diagnosis), text(entry.repair), () -> open(entry.orderId)));
        return rows;
    }

    private static String text(String value) { return value == null || value.isBlank() ? "Sin registrar" : value; }

    // ----- Panel inferior de filtros: los cambios se aplican al momento sobre la lista. -----

    private void openSheet() {
        if (sheet != null && sheet.isShowing()) return;
        View content = getLayoutInflater().inflate(R.layout.bottom_sheet_history_filters, null);
        ChipGroup statuses = content.findViewById(R.id.historySheetStatuses);
        // Estados reales de las órdenes (los mismos que valida el repositorio y el backend).
        for (String status : ServiceOrderRepository.STATUSES) {
            Chip chip = (Chip) getLayoutInflater().inflate(R.layout.item_history_status_chip, statuses, false);
            chip.setText(status);
            chip.setTag(status);
            chip.setOnCheckedChangeListener((button, checked) -> {
                if (bindingSheet) return;
                filter.statuses.remove(status);
                // Se conserva el orden de STATUSES en la consulta y al guardar el estado.
                if (checked) {
                    filter.statuses.add(status);
                    filter.statuses.sort(Comparator.comparingInt(ServiceOrderRepository.STATUSES::indexOf));
                }
                applyFilters();
            });
            statuses.addView(chip);
        }
        content.findViewById(R.id.chipHistoryDatesAll).setOnClickListener(v -> setDateMode(HistoryFilter.DATES_ALL));
        content.findViewById(R.id.chipHistoryDates7).setOnClickListener(v -> setDateMode(HistoryFilter.DATES_LAST_7));
        content.findViewById(R.id.chipHistoryDates30).setOnClickListener(v -> setDateMode(HistoryFilter.DATES_LAST_30));
        content.findViewById(R.id.chipHistoryDatesCustom).setOnClickListener(v -> openRangePicker());
        content.findViewById(R.id.btnHistorySheetClear).setOnClickListener(v -> clearAll());

        sheet = new BottomSheetDialog(requireContext());
        sheet.setContentView(content);
        content.findViewById(R.id.btnHistorySheetDone).setOnClickListener(v -> sheet.dismiss());
        // Abierto por completo: en pantallas pequeñas el contenido se desplaza dentro del panel.
        BottomSheetBehavior<?> behavior = sheet.getBehavior();
        behavior.setSkipCollapsed(true);
        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        bindSheet();
        sheet.show();
    }

    private void setDateMode(int mode) {
        if (filter.dateMode == mode) return;
        filter.dateMode = mode;
        applyFilters();
    }

    /** Refleja el filtro vigente en el panel (al abrirlo, al limpiar o al cancelar el rango). */
    private void bindSheet() {
        if (sheet == null) return;
        ChipGroup statuses = sheet.findViewById(R.id.historySheetStatuses);
        ChipGroup dates = sheet.findViewById(R.id.historySheetDates);
        if (statuses == null || dates == null) return;
        bindingSheet = true;
        for (int i = 0; i < statuses.getChildCount(); i++) {
            Chip chip = (Chip) statuses.getChildAt(i);
            chip.setChecked(filter.statuses.contains((String) chip.getTag()));
        }
        dates.check(filter.dateMode == HistoryFilter.DATES_LAST_7 ? R.id.chipHistoryDates7
                : filter.dateMode == HistoryFilter.DATES_LAST_30 ? R.id.chipHistoryDates30
                : filter.dateMode == HistoryFilter.DATES_CUSTOM ? R.id.chipHistoryDatesCustom : R.id.chipHistoryDatesAll);
        bindingSheet = false;
        TextView range = sheet.findViewById(R.id.historySheetRange);
        if (range != null) {
            boolean custom = filter.dateMode == HistoryFilter.DATES_CUSTOM;
            range.setVisibility(custom ? View.VISIBLE : View.GONE);
            if (custom) {
                DateFormat format = DateFormat.getDateInstance();
                range.setText(getString(R.string.history_dates_range,
                        format.format(new Date(filter.customFrom)), format.format(new Date(filter.customTo))));
            }
        }
        View clear = sheet.findViewById(R.id.btnHistorySheetClear);
        if (clear != null) clear.setEnabled(!filter.isEmpty());
        MaterialButton done = sheet.findViewById(R.id.btnHistorySheetDone);
        if (done != null) done.setText(lastCount < 0 ? getString(R.string.history_loading)
                : getResources().getQuantityString(R.plurals.history_show_results, lastCount, lastCount));
    }

    private void openRangePicker() {
        if (getChildFragmentManager().findFragmentByTag(RANGE_PICKER) != null) return;
        MaterialDatePicker.Builder<Pair<Long, Long>> builder = MaterialDatePicker.Builder.dateRangePicker()
                .setTitleText(R.string.history_dates_range_title);
        MaterialDatePicker<Pair<Long, Long>> picker = builder.build();
        attachRangeListeners(picker);
        picker.show(getChildFragmentManager(), RANGE_PICKER);
    }

    private void attachRangeListeners(MaterialDatePicker<Pair<Long, Long>> picker) {
        picker.addOnPositiveButtonClickListener(selection -> {
            if (selection == null || selection.first == null || selection.second == null) return;
            filter.setCustomRange(selection.first, selection.second, TimeZone.getDefault());
            applyFilters();
            bindSheet();
        });
        // Cancelar sin elegir rango devuelve la selección del panel al filtro vigente.
        picker.addOnDismissListener(dialog -> bindSheet());
    }

    private void open(String id) {
        Fragment detail = new OrderDetailFragment(); Bundle args = new Bundle(); args.putString("id", id); detail.setArguments(args);
        getParentFragmentManager().beginTransaction().replace(R.id.fragmentContainer, detail).addToBackStack(null).commit();
    }
}
