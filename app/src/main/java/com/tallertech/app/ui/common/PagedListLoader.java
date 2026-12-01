package com.tallertech.app.ui.common;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.tallertech.app.data.repository.ResultCallback;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Carga progresiva de una lista desde Room en bloques de {@link #PAGE_SIZE}. La consulta (búsqueda,
 * filtros y orden estable) vive en el Repository; aquí solo se piden bloques al acercarse al final.
 */
public final class PagedListLoader<T> {

    public static final int PAGE_SIZE = 20;
    // Filas restantes antes del final a partir de las cuales se pide el siguiente bloque.
    private static final int PREFETCH = 5;

    public interface Source<T> { void load(int offset, int limit, ResultCallback<List<T>> callback); }
    public interface Key<T> { String of(T item); }

    public interface Listener<T> {
        /** La lista se reemplaza completa (primer bloque o recarga); {@code restarted} si cambió la consulta. */
        void onReplaced(@NonNull List<T> items, boolean restarted);
        void onAppended(@NonNull List<T> newItems);
        void onLoadingMore(boolean loading);
        void onError(@NonNull Exception e);
    }

    private final Key<T> key;
    private final Listener<T> listener;
    private final List<T> items = new ArrayList<>();
    private final Set<String> keys = new HashSet<>();
    private Source<T> source;
    private RecyclerView recyclerView;
    private int generation;
    private boolean loading;
    private boolean endReached;
    // Al abrir la pantalla, onViewCreated, la búsqueda restaurada y onStart piden carga en el mismo
    // ciclo del hilo principal: esas peticiones se agrupan en una sola consulta.
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean scheduled;
    private boolean pendingRestart;

    public PagedListLoader(@NonNull Key<T> key, @NonNull Listener<T> listener) {
        this.key = key;
        this.listener = listener;
    }

    /** Pide el siguiente bloque cuando el usuario se acerca al final de la lista. */
    public void attach(@NonNull RecyclerView list) {
        recyclerView = list;
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                if (dy > 0) loadMoreIfNearEnd();
            }
        });
    }

    /** Nueva búsqueda, filtro u orden: vuelve al primer bloque. */
    public void restart(@NonNull Source<T> newSource) {
        source = newSource;
        schedule(true);
    }

    /** Los datos locales cambiaron: recarga lo ya mostrado sin perder la posición. */
    public void refresh() {
        if (source != null) schedule(false);
    }

    private void schedule(boolean restart) {
        pendingRestart |= restart;
        // Invalida respuestas en curso y bloquea "cargar más" hasta la nueva carga.
        generation++;
        loading = true;
        if (scheduled) return;
        scheduled = true;
        main.post(() -> {
            scheduled = false;
            boolean restarted = pendingRestart;
            pendingRestart = false;
            load(restarted ? PAGE_SIZE : Math.max(PAGE_SIZE, items.size()), restarted);
        });
    }

    private void load(int limit, boolean restarted) {
        int request = ++generation;
        loading = true;
        listener.onLoadingMore(false);
        source.load(0, limit, new ResultCallback<List<T>>() {
            @Override public void onResult(List<T> result) {
                if (request != generation) return;
                loading = false;
                items.clear();
                keys.clear();
                addUnique(result, items);
                endReached = result.size() < limit;
                listener.onReplaced(new ArrayList<>(items), restarted);
                checkAfterLayout();
            }
            @Override public void onError(Exception e) {
                if (request != generation) return;
                loading = false;
                listener.onError(e);
            }
        });
    }

    private void loadMoreIfNearEnd() {
        if (loading || endReached || source == null || recyclerView == null) return;
        if (!(recyclerView.getLayoutManager() instanceof LinearLayoutManager)) return;
        int last = ((LinearLayoutManager) recyclerView.getLayoutManager()).findLastVisibleItemPosition();
        if (last == RecyclerView.NO_POSITION || last < items.size() - PREFETCH) return;

        int request = ++generation;
        loading = true;
        listener.onLoadingMore(true);
        source.load(items.size(), PAGE_SIZE, new ResultCallback<List<T>>() {
            @Override public void onResult(List<T> result) {
                if (request != generation) return;
                loading = false;
                listener.onLoadingMore(false);
                endReached = result.size() < PAGE_SIZE;
                List<T> added = new ArrayList<>();
                addUnique(result, added);
                items.addAll(added);
                if (!added.isEmpty()) listener.onAppended(added);
                checkAfterLayout();
            }
            @Override public void onError(Exception e) {
                if (request != generation) return;
                loading = false;
                listener.onLoadingMore(false);
                listener.onError(e);
            }
        });
    }

    // Evita duplicados si un registro cambió de posición entre bloques.
    private void addUnique(List<T> source, List<T> target) {
        for (T item : source) if (keys.add(key.of(item))) target.add(item);
    }

    // En pantallas altas el primer bloque puede no llenar la lista: se comprueba tras dibujarla.
    private void checkAfterLayout() {
        if (recyclerView != null) recyclerView.post(this::loadMoreIfNearEnd);
    }
}
