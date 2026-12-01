package com.tallertech.app.ui.profile;

import android.content.res.Configuration;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.GoogleMapOptions;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.CameraPosition;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.MapColorScheme;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.tallertech.app.BuildConfig;
import com.tallertech.app.R;
import com.tallertech.app.ui.common.WorkshopLocation;

/**
 * Mapa de la ubicación de referencia del taller (Perfil › Ubicación del taller).
 * Un solo marcador con su ventana de información abierta; sin permisos de ubicación.
 * Se abre dentro de MainActivity, así que conserva la barra inferior y el regreso con Atrás.
 */
public class WorkshopMapFragment extends Fragment {
    private static final String MAP_TAG = "workshopMap";

    public WorkshopMapFragment() { super(R.layout.fragment_workshop_map); }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        view.findViewById(R.id.btnBackWorkshopMap).setOnClickListener(v -> getParentFragmentManager().popBackStack());

        // Sin MAPS_API_KEY el SDK solo mostraría un mapa vacío: se informa en su lugar.
        if (!BuildConfig.MAPS_KEY_CONFIGURED) {
            view.findViewById(R.id.workshopMapContainer).setVisibility(View.GONE);
            view.findViewById(R.id.workshopMapUnavailable).setVisibility(View.VISIBLE);
            return;
        }

        SupportMapFragment map = (SupportMapFragment) getChildFragmentManager().findFragmentByTag(MAP_TAG);
        if (map == null) {
            LatLng position = new LatLng(WorkshopLocation.LATITUDE, WorkshopLocation.LONGITUDE);
            GoogleMapOptions options = new GoogleMapOptions()
                    .camera(CameraPosition.fromLatLngZoom(position, WorkshopLocation.ZOOM))
                    .zoomControlsEnabled(true)
                    .mapColorScheme(colorScheme());
            map = SupportMapFragment.newInstance(options);
            getChildFragmentManager().beginTransaction().replace(R.id.workshopMapContainer, map, MAP_TAG).commit();
        }
        map.getMapAsync(this::showWorkshop);
    }

    private void showWorkshop(GoogleMap googleMap) {
        googleMap.setMapColorScheme(colorScheme());
        googleMap.getUiSettings().setZoomControlsEnabled(true);
        LatLng position = new LatLng(WorkshopLocation.LATITUDE, WorkshopLocation.LONGITUDE);
        googleMap.clear();
        Marker marker = googleMap.addMarker(new MarkerOptions().position(position)
                .title(WorkshopLocation.TITLE).snippet(WorkshopLocation.DESCRIPTION));
        if (marker != null) marker.showInfoWindow();
    }

    // Sigue el tema elegido en TallerTech (claro/oscuro/sistema), que AppCompat aplica a la configuración.
    private int colorScheme() {
        int night = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return night == Configuration.UI_MODE_NIGHT_YES ? MapColorScheme.DARK : MapColorScheme.LIGHT;
    }
}
