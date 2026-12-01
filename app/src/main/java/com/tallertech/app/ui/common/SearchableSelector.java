package com.tallertech.app.ui.common;

import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AutoCompleteTextView;
import android.widget.BaseAdapter;
import android.widget.Filter;
import android.widget.Filterable;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Selector con búsqueda sobre una lista ya cargada desde Room: filtra mientras se escribe
 * (sin distinguir mayúsculas ni tildes) por los campos indicados. El texto escrito solo sirve
 * para buscar; el valor válido es el registro elegido de la lista, con su ID.
 */
public final class SearchableSelector<T> {

    public interface Label<T> { String of(T item); }
    public interface SearchFields<T> { String[] of(T item); }
    public interface OnChange<T> { void onChange(@Nullable T item); }

    private final AutoCompleteTextView field;
    private final Label<T> label;
    private final SearchFields<T> searchFields;
    private final Adapter adapter = new Adapter();
    private OnChange<T> onChange;
    private T selected;

    public SearchableSelector(@NonNull AutoCompleteTextView field, @NonNull Label<T> label,
                              @NonNull SearchFields<T> searchFields) {
        this.field = field;
        this.label = label;
        this.searchFields = searchFields;
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setThreshold(1);
        field.setAdapter(adapter);
        field.setOnItemClickListener((parent, view, position, id) -> select(adapter.getItem(position)));
        field.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) {
                // Editar el texto invalida la selección anterior.
                if (selected != null && !s.toString().equals(label.of(selected))) setSelected(null);
                if (s.length() == 0) adapter.getFilter().filter("");
            }
        });
    }

    public void setOnChange(@Nullable OnChange<T> onChange) { this.onChange = onChange; }

    /** Reemplaza las opciones; la selección actual se limpia. */
    public void setItems(@NonNull List<T> items) {
        List<Entry<T>> entries = new ArrayList<>();
        for (T item : items) entries.add(new Entry<>(item, label.of(item), searchText(item)));
        adapter.all = Collections.unmodifiableList(entries);
        clear();
        adapter.getFilter().filter("");
    }

    /** Selecciona un registro (de la lista o precargado, p. ej. al editar). */
    public void select(@Nullable T item) {
        field.setText(item == null ? "" : label.of(item), false);
        setSelected(item);
        field.dismissDropDown();
        adapter.getFilter().filter("");
    }

    public void clear() { select(null); }

    /** Registro elegido, solo si el texto visible todavía corresponde a él. */
    @Nullable public T getSelected() {
        return selected != null && field.getText().toString().equals(label.of(selected)) ? selected : null;
    }

    private void setSelected(@Nullable T item) {
        if (item == selected) return;
        selected = item;
        if (onChange != null) onChange.onChange(item);
    }

    private String searchText(T item) {
        StringBuilder text = new StringBuilder();
        for (String value : searchFields.of(item)) {
            if (value == null || value.isEmpty()) continue;
            text.append(normalize(value)).append('\n').append(value.replaceAll("\\D", "")).append('\n');
        }
        return text.toString();
    }

    private static String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim();
    }

    /** Coincide si cada palabra buscada aparece en algún campo; los teléfonos ignoran guiones y espacios. */
    private static boolean matches(String haystack, String[] words) {
        for (String word : words) {
            String digits = word.replaceAll("[\\s\\-().+]", "");
            boolean phone = !digits.isEmpty() && digits.matches("\\d+");
            if (!haystack.contains(word) && !(phone && haystack.contains(digits))) return false;
        }
        return true;
    }

    private static final class Entry<T> {
        final T item;
        final String label, searchText;
        Entry(T item, String label, String searchText) {
            this.item = item; this.label = label; this.searchText = searchText;
        }
    }

    private final class Adapter extends BaseAdapter implements Filterable {
        volatile List<Entry<T>> all = Collections.emptyList();
        private List<Entry<T>> shown = Collections.emptyList();

        @Override public int getCount() { return shown.size(); }
        @Override public T getItem(int position) { return shown.get(position).item; }
        @Override public long getItemId(int position) { return position; }

        @Override public View getView(int position, View convertView, ViewGroup parent) {
            TextView view = (TextView) (convertView != null ? convertView : LayoutInflater.from(parent.getContext())
                    .inflate(android.R.layout.simple_dropdown_item_1line, parent, false));
            view.setText(shown.get(position).label);
            return view;
        }

        // Una sola instancia: el campo y los reinicios comparten la misma cola de búsqueda.
        private final Filter filter = new Filter() {
            @Override protected FilterResults performFiltering(CharSequence constraint) {
                List<Entry<T>> source = all;
                String query = constraint == null ? "" : normalize(constraint.toString());
                List<Entry<T>> result = new ArrayList<>();
                if (query.isEmpty()) {
                    result.addAll(source);
                } else {
                    String[] words = query.split("\\s+");
                    for (Entry<T> entry : source) if (matches(entry.searchText, words)) result.add(entry);
                }
                FilterResults results = new FilterResults();
                results.values = result;
                results.count = result.size();
                return results;
            }

            @SuppressWarnings("unchecked")
            @Override protected void publishResults(CharSequence constraint, FilterResults results) {
                shown = (List<Entry<T>>) results.values;
                notifyDataSetChanged();
            }

            @SuppressWarnings("unchecked")
            @Override public CharSequence convertResultToString(Object resultValue) {
                return label.of((T) resultValue);
            }
        };

        @Override public Filter getFilter() { return filter; }
    }
}
