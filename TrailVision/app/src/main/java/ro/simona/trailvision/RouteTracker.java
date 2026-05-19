package ro.simona.trailvision;

import java.util.ArrayList;
import java.util.List;

public class RouteTracker {
    private List<LocationPoint> routePoints;

    public RouteTracker() {
        routePoints = new ArrayList<>();
    }

    public void addLocation(double latitude, double longitude) {
        routePoints.add(new LocationPoint(latitude, longitude));
    }

    public List<LocationPoint> getRoutePoints() {
        return routePoints;
    }

    public void clearRoute() {
        routePoints.clear();
    }

    public void highlightVisitedAreas(MapFragment mapFragment) {
        // Logic to highlight visited areas on the map using the routePoints
        for (LocationPoint point : routePoints) {
            mapFragment.addMarker(point.getLatitude(), point.getLongitude());
        }
    }

    private static class LocationPoint {
        private double latitude;
        private double longitude;

        public LocationPoint(double latitude, double longitude) {
            this.latitude = latitude;
            this.longitude = longitude;
        }

        public double getLatitude() {
            return latitude;
        }

        public double getLongitude() {
            return longitude;
        }
    }
}