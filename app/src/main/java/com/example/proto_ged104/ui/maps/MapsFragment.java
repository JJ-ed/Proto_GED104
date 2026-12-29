package com.example.proto_ged104.ui.maps;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.proto_ged104.R;
import com.example.proto_ged104.databinding.FragmentMapsBinding;

import org.maplibre.android.MapLibre;
import org.maplibre.android.camera.CameraPosition;
import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.location.LocationComponent;
import org.maplibre.android.location.LocationComponentActivationOptions;
import org.maplibre.android.location.modes.CameraMode;
import org.maplibre.android.location.modes.RenderMode;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.Style;

/** Screen shown when the Maps pin on the bottom bar is selected. */
public class MapsFragment extends Fragment {

    /** Lighter OpenStreetMap style. No API key or billing account is needed. */
    private static final String MAP_STYLE_URL = "https://tiles.openfreemap.org/styles/positron";
    /** Geographic center of the Philippines. */
    private static final LatLng PHILIPPINES = new LatLng(12.8797d, 121.7740d);
    /** Zoom that shows the whole Philippine archipelago on a phone screen. */
    private static final double PHILIPPINES_ZOOM = 5.4d;
    /** Street-level zoom used after a device location is found. */
    private static final double LOCATION_ZOOM = 15d;
    /** Ignore location updates that arrive faster than this. */
    private static final long LOCATION_INTERVAL_MS = 1000L;

    private FragmentMapsBinding binding;
    private MapView mapView;
    private MapLibreMap mapLibreMap;
    private Style loadedStyle;
    private LocationManager locationManager;
    private Location lastLocation;
    private boolean locationEnabled;
    private boolean cameraMovedToLocation;
    /** True after MapView.onStart, so hide and show do not start it twice. */
    private boolean mapStarted;
    /** True after MapView.onResume, so hide and show do not resume it twice. */
    private boolean mapResumed;

    /** Asks for location so the map can detect the device position. */
    private final ActivityResultLauncher<String[]> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                boolean granted = Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_FINE_LOCATION))
                        || Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_COARSE_LOCATION));
                if (granted) {
                    enableDeviceLocation();
                    centerOnMyLocation();
                }
            });

    /** Receives GPS and network fixes and draws them on the map. */
    private final LocationListener locationListener = new LocationListener() {
        @Override
        public void onLocationChanged(@NonNull Location location) {
            onDeviceLocation(location);
        }

        @Override
        public void onProviderEnabled(@NonNull String provider) {
            // A provider turning back on can produce a fresh last-known fix.
            publishLastKnownLocation();
        }

        @Override
        public void onProviderDisabled(@NonNull String provider) {
            // Keep listening to the remaining providers.
        }

        @Override
        @SuppressWarnings("deprecation")
        public void onStatusChanged(String provider, int status, Bundle extras) {
            // Required on older Android versions.
        }
    };

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // MapLibre must be started before the MapView is inflated.
        MapLibre.getInstance(requireContext());
        locationManager = (LocationManager) requireContext().getSystemService(android.content.Context.LOCATION_SERVICE);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             ViewGroup container, Bundle savedInstanceState) {
        binding = FragmentMapsBinding.inflate(inflater, container, false);
        mapView = binding.mapView;
        mapView.onCreate(savedInstanceState);
        mapView.getMapAsync(this::onMapReady);
        binding.buttonZoomIn.setOnClickListener(v -> zoomBy(true));
        binding.buttonZoomOut.setOnClickListener(v -> zoomBy(false));
        binding.buttonMyLocation.setOnClickListener(v -> centerOnMyLocation());
        return binding.getRoot();
    }

    /** Loads the free map style and opens the camera on the Philippines. */
    private void onMapReady(@NonNull MapLibreMap map) {
        mapLibreMap = map;
        showPhilippines(map);
        // Keep the logo and attribution above the bubble bar now that the map fills the screen.
        int bottom = getResources().getDimensionPixelSize(R.dimen.map_control_bottom);
        map.getUiSettings().setLogoMargins(dp(12), 0, 0, bottom);
        map.getUiSettings().setAttributionMargins(0, 0, dp(12), bottom);
        map.setStyle(MAP_STYLE_URL, style -> {
            loadedStyle = style;
            // Style load can reset the camera, so place the Philippines again.
            showPhilippines(map);
            if (hasLocationPermission()) {
                enableDeviceLocation();
            } else {
                locationPermissionLauncher.launch(new String[]{
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                });
            }
        });
    }

    /** Zooms the map in or out by one step. */
    private void zoomBy(boolean zoomIn) {
        if (mapLibreMap == null) {
            return;
        }
        mapLibreMap.animateCamera(zoomIn ? CameraUpdateFactory.zoomIn() : CameraUpdateFactory.zoomOut());
    }

    /** Recenters the camera on the device, asking for permission first when needed. */
    private void centerOnMyLocation() {
        if (!hasLocationPermission()) {
            locationPermissionLauncher.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            });
            return;
        }
        enableDeviceLocation();
        if (lastLocation != null && mapLibreMap != null) {
            mapLibreMap.animateCamera(CameraUpdateFactory.newLatLngZoom(
                    new LatLng(lastLocation.getLatitude(), lastLocation.getLongitude()), LOCATION_ZOOM));
        }
    }

    /** Converts dp to pixels for map ornament margins. */
    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    /** Centers the map on the Philippines. */
    private void showPhilippines(@NonNull MapLibreMap map) {
        map.setCameraPosition(new CameraPosition.Builder()
                .target(PHILIPPINES)
                .zoom(PHILIPPINES_ZOOM)
                .build());
    }

    /** True when the user already allowed coarse or fine location. */
    private boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Turns on the location marker and starts listening for device fixes.
     * MapLibre's default engine is skipped because it can miss emulator updates.
     */
    @SuppressLint("MissingPermission")
    private void enableDeviceLocation() {
        if (mapLibreMap == null || loadedStyle == null || !hasLocationPermission()) {
            return;
        }
        if (!locationEnabled) {
            LocationComponent locationComponent = mapLibreMap.getLocationComponent();
            LocationComponentActivationOptions options =
                    LocationComponentActivationOptions.builder(requireContext(), loadedStyle)
                            .useDefaultLocationEngine(false)
                            .build();
            locationComponent.activateLocationComponent(options);
            locationComponent.setLocationComponentEnabled(true);
            locationComponent.setRenderMode(RenderMode.COMPASS);
            locationComponent.setCameraMode(CameraMode.NONE);
            locationEnabled = true;
        }
        startLocationUpdates();
        publishLastKnownLocation();
    }

    /** Starts GPS and network updates while the Maps tab is visible. */
    @SuppressLint("MissingPermission")
    private void startLocationUpdates() {
        if (locationManager == null || !hasLocationPermission()) {
            return;
        }
        stopLocationUpdates();
        requestProviderUpdates(LocationManager.GPS_PROVIDER);
        requestProviderUpdates(LocationManager.NETWORK_PROVIDER);
        requestProviderUpdates(LocationManager.PASSIVE_PROVIDER);
    }

    /** Requests updates from one provider when that provider exists. */
    @SuppressLint("MissingPermission")
    private void requestProviderUpdates(String provider) {
        try {
            if (locationManager.getProvider(provider) != null) {
                locationManager.requestLocationUpdates(
                        provider, LOCATION_INTERVAL_MS, 0f, locationListener, Looper.getMainLooper());
            }
        } catch (IllegalArgumentException ignored) {
            // Some devices omit a provider even when getProvider is non-null.
        }
    }

    /** Uses the best last-known fix so the marker can appear before a fresh update. */
    @SuppressLint("MissingPermission")
    private void publishLastKnownLocation() {
        if (locationManager == null || !hasLocationPermission()) {
            return;
        }
        Location best = lastLocation;
        best = betterLocation(best, lastKnown(LocationManager.GPS_PROVIDER));
        best = betterLocation(best, lastKnown(LocationManager.NETWORK_PROVIDER));
        best = betterLocation(best, lastKnown(LocationManager.PASSIVE_PROVIDER));
        if (best != null) {
            onDeviceLocation(best);
        }
    }

    /** Reads one provider's last-known location when permission allows it. */
    @SuppressLint("MissingPermission")
    @Nullable
    private Location lastKnown(String provider) {
        try {
            return locationManager.getLastKnownLocation(provider);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    /** Prefers a newer or more accurate fix. */
    @Nullable
    private Location betterLocation(@Nullable Location current, @Nullable Location candidate) {
        if (candidate == null) {
            return current;
        }
        if (current == null) {
            return candidate;
        }
        if (candidate.getTime() > current.getTime() + 5000L) {
            return candidate;
        }
        if (candidate.hasAccuracy() && current.hasAccuracy() && candidate.getAccuracy() < current.getAccuracy()) {
            return candidate;
        }
        return current;
    }

    /** Draws the device location and moves the camera there on the first fix. */
    @SuppressLint("MissingPermission")
    private void onDeviceLocation(@NonNull Location location) {
        lastLocation = location;
        if (!locationEnabled || mapLibreMap == null) {
            return;
        }
        LocationComponent locationComponent = mapLibreMap.getLocationComponent();
        if (!locationComponent.isLocationComponentActivated()) {
            return;
        }
        locationComponent.forceLocationUpdate(location);
        if (!cameraMovedToLocation) {
            cameraMovedToLocation = true;
            mapLibreMap.animateCamera(CameraUpdateFactory.newLatLngZoom(
                    new LatLng(location.getLatitude(), location.getLongitude()), LOCATION_ZOOM));
        }
    }

    /** Stops GPS listening so the Maps tab does not keep the radio active. */
    private void stopLocationUpdates() {
        if (locationManager != null) {
            locationManager.removeUpdates(locationListener);
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        if (!isHidden()) {
            startMap();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (!isHidden()) {
            resumeMap();
        }
    }

    @Override
    public void onPause() {
        pauseMap();
        super.onPause();
    }

    @Override
    public void onStop() {
        stopMap();
        super.onStop();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        // Hidden tabs stay resumed, so the map has to pause itself.
        if (hidden) {
            pauseMap();
            stopMap();
        } else if (isResumed()) {
            startMap();
            resumeMap();
        }
    }

    /** Starts the map renderer if it is not already running. */
    private void startMap() {
        if (mapView != null && !mapStarted) {
            mapView.onStart();
            mapStarted = true;
        }
    }

    /** Resumes drawing and location updates if the map is idle. */
    private void resumeMap() {
        if (mapView != null && !mapResumed) {
            mapView.onResume();
            mapResumed = true;
        }
        if (locationEnabled) {
            startLocationUpdates();
            publishLastKnownLocation();
        }
    }

    /** Pauses drawing and location updates while Maps is hidden or the app is in the background. */
    private void pauseMap() {
        stopLocationUpdates();
        if (mapView != null && mapResumed) {
            mapView.onPause();
            mapResumed = false;
        }
    }

    /** Stops the map renderer after it has been paused. */
    private void stopMap() {
        if (mapView != null && mapStarted) {
            mapView.onStop();
            mapStarted = false;
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (mapView != null) {
            mapView.onSaveInstanceState(outState);
        }
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (mapView != null) {
            mapView.onLowMemory();
        }
    }

    @Override
    public void onDestroyView() {
        pauseMap();
        stopMap();
        if (mapView != null) {
            mapView.onDestroy();
        }
        mapView = null;
        mapLibreMap = null;
        loadedStyle = null;
        locationEnabled = false;
        cameraMovedToLocation = false;
        mapStarted = false;
        mapResumed = false;
        binding = null;
        super.onDestroyView();
    }
}
