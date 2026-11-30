package com.example.gpsandroid;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.preference.PreferenceManager;
import android.view.MotionEvent;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.tilesource.XYTileSource;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;

import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private TextView tekstInfo;
    private MapView mapa;
    private Button przyciskCentruj;
    private Button przyciskWyczysc;
    private SwipeRefreshLayout odswiezanie;

    private LocationManager menedzerLokalizacji;
    private LocationListener sluchaczLokalizacji;
    private Location ostatniaLokalizacja;
    private Marker znacznikPozycji;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Context kontekst = getApplicationContext();
        Configuration.getInstance().load(kontekst, PreferenceManager.getDefaultSharedPreferences(kontekst));
        setContentView(R.layout.activity_main);

        tekstInfo = findViewById(R.id.tekstInfo);
        mapa = findViewById(R.id.mapa);
        przyciskCentruj = findViewById(R.id.przyciskCentruj);
        przyciskWyczysc = findViewById(R.id.przyciskWyczysc);
        odswiezanie = findViewById(R.id.odswiezanie);

        XYTileSource cyclOSM = new XYTileSource(
                "CyclOSM",
                0, 20, 256, ".png",
                new String[]{
                        "https://a.tile-cyclosm.openstreetmap.fr/cyclosm/",
                        "https://b.tile-cyclosm.openstreetmap.fr/cyclosm/",
                        "https://c.tile-cyclosm.openstreetmap.fr/cyclosm/"
                },
                "© OpenStreetMap contributors, CyclOSM"
        );
        mapa.setTileSource(cyclOSM);
        mapa.setMultiTouchControls(true);

        mapa.getController().setZoom(15.0);
        GeoPoint punktStartowy = new GeoPoint(53.0138, 18.5984);
        mapa.getController().setCenter(punktStartowy);

        mapa.setOnTouchListener((v, event) -> {
            int dzialanie = event.getAction();
            if (dzialanie == MotionEvent.ACTION_DOWN) {
                odswiezanie.setEnabled(false);
            } else if (dzialanie == MotionEvent.ACTION_UP || dzialanie == MotionEvent.ACTION_CANCEL) {
                odswiezanie.setEnabled(true);
            }
            return false;
        });

        przyciskCentruj.setOnClickListener(v -> {
            if (ostatniaLokalizacja != null) {
                GeoPoint punkt = new GeoPoint(ostatniaLokalizacja.getLatitude(), ostatniaLokalizacja.getLongitude());
                mapa.getController().animateTo(punkt);
            } else {
                Toast.makeText(MainActivity.this, "Brak dostepnej pozycji", Toast.LENGTH_SHORT).show();
            }
        });

        przyciskWyczysc.setOnClickListener(v -> {
            mapa.getOverlays().clear();
            znacznikPozycji = null;
            mapa.invalidate();
        });

        odswiezanie.setOnRefreshListener(() -> {
            uruchomLokalizacje();
            odswiezanie.setRefreshing(false);
        });

        sprawdzUprawnienia();
    }

    // Obsluga lokalizacji GPS, odswiezania i markera
    private void sprawdzUprawnienia() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            }, 1);
        } else {
            uruchomLokalizacje();
        }
    }

    private void uruchomLokalizacje() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        menedzerLokalizacji = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        if (menedzerLokalizacji == null) {
            tekstInfo.setText("Brak menedzera lokalizacji");
            return;
        }

        boolean gpsWlaczony = menedzerLokalizacji.isProviderEnabled(LocationManager.GPS_PROVIDER);
        boolean siecWlaczona = menedzerLokalizacji.isProviderEnabled(LocationManager.NETWORK_PROVIDER);

        if (!gpsWlaczony && !siecWlaczona) {
            tekstInfo.setText("Lokalizacja w urzadzeniu jest wylaczona");
            Toast.makeText(this, "Wlacz lokalizacje w telefonie", Toast.LENGTH_SHORT).show();
            return;
        }

        sluchaczLokalizacji = new LocationListener() {
            @Override
            public void onLocationChanged(@NonNull Location location) {
                aktualizujPozycje(location);
            }

            @Override
            public void onProviderEnabled(@NonNull String provider) {}

            @Override
            public void onProviderDisabled(@NonNull String provider) {
                tekstInfo.setText("Lokalizacja zostala wylaczona");
            }
        };

        if (gpsWlaczony) {
            menedzerLokalizacji.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000, 1, sluchaczLokalizacji);
            Location pobrana = menedzerLokalizacji.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (pobrana != null) {
                aktualizujPozycje(pobrana);
            }
        }

        if (siecWlaczona && ostatniaLokalizacja == null) {
            menedzerLokalizacji.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 2000, 1, sluchaczLokalizacji);
            Location pobrana = menedzerLokalizacji.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
            if (pobrana != null) {
                aktualizujPozycje(pobrana);
            }
        }

        if (ostatniaLokalizacja == null) {
            tekstInfo.setText("Brak dostepnej lokalizacji (szukam...)");
        }
    }

    private void zatrzymajLokalizacje() {
        if (menedzerLokalizacji != null && sluchaczLokalizacji != null) {
            menedzerLokalizacji.removeUpdates(sluchaczLokalizacji);
        }
    }

    private void aktualizujPozycje(Location lokalizacja) {
        if (lokalizacja == null) {
            tekstInfo.setText("Brak dostepnej lokalizacji");
            return;
        }
        ostatniaLokalizacja = lokalizacja;
        double szerokosc = lokalizacja.getLatitude();
        double dlugosc = lokalizacja.getLongitude();
        String dostawca = lokalizacja.getProvider();

        tekstInfo.setText(String.format(Locale.getDefault(), "Lat: %.5f, Lon: %.5f, Dostawca: %s", szerokosc, dlugosc, dostawca));

        GeoPoint punktUzytkownika = new GeoPoint(szerokosc, dlugosc);
        mapa.getController().setCenter(punktUzytkownika);

        if (znacznikPozycji == null) {
            znacznikPozycji = new Marker(mapa);
            znacznikPozycji.setTitle("Moja pozycja");
            znacznikPozycji.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);

            Drawable ikonka = ContextCompat.getDrawable(this, org.osmdroid.library.R.drawable.marker_default);
            if (ikonka != null) {
                Drawable ikonkaCzerwona = DrawableCompat.wrap(ikonka).mutate();
                DrawableCompat.setTint(ikonkaCzerwona, Color.RED);
                znacznikPozycji.setIcon(ikonkaCzerwona);
            }

            mapa.getOverlays().add(znacznikPozycji);
        }

        znacznikPozycji.setPosition(punktUzytkownika);
        mapa.invalidate();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 1) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                uruchomLokalizacje();
            } else {
                Toast.makeText(this, "Brak zgody na GPS", Toast.LENGTH_SHORT).show();
                tekstInfo.setText("Brak zgody na lokalizacje");
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        mapa.onResume();
        uruchomLokalizacje();
    }

    @Override
    protected void onPause() {
        super.onPause();
        mapa.onPause();
        zatrzymajLokalizacje();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        mapa.onDetach();
    }
}
