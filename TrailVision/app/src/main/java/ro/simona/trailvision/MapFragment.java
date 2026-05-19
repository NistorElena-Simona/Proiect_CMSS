package ro.simona.trailvision;

import android.os.Bundle;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.geoapify.mapapi.MapView;
import com.geoapify.mapapi.MapViewOptions;
import com.geoapify.mapapi.MapViewListener;
import com.geoapify.mapapi.geometry.LatLng;
import com.geoapify.mapapi.overlay.Marker;
import com.geoapify.mapapi.overlay.Polygon;
import java.util.ArrayList;
import java.util.List;

public class MapFragment extends Fragment {

    private MapView mapView;
    private List<LatLng> visitedLocations = new ArrayList<>();
    private Marker userMarker;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_map, container, false);
        mapView = view.findViewById(R.id.mapView);
        initializeMap();
        return view;
    }

    private void initializeMap() {
        MapViewOptions options = new MapViewOptions();
        mapView.setOptions(options);
        mapView.setListener(new MapViewListener() {
            @Override
            public void onMapReady() {
                // Map is ready to use
            }
        });
        userMarker = new Marker(new LatLng(0, 0)); // Default position
        mapView.addOverlay(userMarker);
    }

    public void updateUserLocation(LatLng newLocation) {
        userMarker.setPosition(newLocation);
        if (!visitedLocations.contains(newLocation)) {
            visitedLocations.add(newLocation);
            drawVisitedRoute();
        }
    }

    private void drawVisitedRoute() {
        if (visitedLocations.size() > 1) {
            Polygon routePolygon = new Polygon(visitedLocations);
            mapView.addOverlay(routePolygon);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mapView.onDestroy();
    }
}