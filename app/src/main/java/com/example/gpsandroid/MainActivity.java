package com.example.gpsandroid;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.preference.PreferenceManager;
import android.view.MotionEvent;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.navigationrail.NavigationRailView;

import org.json.JSONObject;
import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.tilesource.XYTileSource;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private TextView tekstInfo;
    private TextView tekstStatusGps;
    private TextView tekstStatusInternet;
    private TextView tekstPogoda;
    private MapView mapa;
    private Button przyciskCentruj;
    private Button przyciskWyczysc;
    private SwipeRefreshLayout odswiezanie;
    private NavigationRailView menuNawigacji;

    private LocationManager menedzerLokalizacji;
    private LocationListener sluchaczLokalizacji;
    private Location ostatniaLokalizacja;
    private Marker znacznikPozycji;
    private File zapisanyPlikMapy;

    @SuppressLint("ClickableViewAccessibility")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Context kontekst = getApplicationContext();
        Configuration.getInstance().load(kontekst, PreferenceManager.getDefaultSharedPreferences(kontekst));
        setContentView(R.layout.activity_main);

        tekstInfo = findViewById(R.id.tekstInfo);
        tekstStatusGps = findViewById(R.id.tekstStatusGps);
        tekstStatusInternet = findViewById(R.id.tekstStatusInternet);
        tekstPogoda = findViewById(R.id.tekstPogoda);
        mapa = findViewById(R.id.mapa);
        przyciskCentruj = findViewById(R.id.przyciskCentruj);
        przyciskWyczysc = findViewById(R.id.przyciskWyczysc);
        odswiezanie = findViewById(R.id.odswiezanie);
        menuNawigacji = findViewById(R.id.menuNawigacji);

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
            odswiezStatusy();
            uruchomLokalizacje();
            if (ostatniaLokalizacja != null) {
                pobierzPogode(ostatniaLokalizacja.getLatitude(), ostatniaLokalizacja.getLongitude());
            }
            odswiezanie.setRefreshing(false);
        });

        menuNawigacji.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.menu_pozycja) {
                if (ostatniaLokalizacja != null) {
                    GeoPoint punkt = new GeoPoint(ostatniaLokalizacja.getLatitude(), ostatniaLokalizacja.getLongitude());
                    mapa.getController().animateTo(punkt);
                } else {
                    Toast.makeText(MainActivity.this, "Brak dostepnej pozycji", Toast.LENGTH_SHORT).show();
                }
                return true;
            } else if (id == R.id.menu_pogoda) {
                Intent intencjaPogoda = new Intent(MainActivity.this, WeatherActivity.class);
                if (ostatniaLokalizacja != null) {
                    intencjaPogoda.putExtra("szerokosc", ostatniaLokalizacja.getLatitude());
                    intencjaPogoda.putExtra("dlugosc", ostatniaLokalizacja.getLongitude());
                }
                startActivity(intencjaPogoda);
                return true;
            } else if (id == R.id.menu_sms) {
                wyslijSmsWspolrzedne();
                return true;
            } else if (id == R.id.menu_zapisz) {
                zapiszZdjecieMapy();
                return true;
            } else if (id == R.id.menu_udostepnij) {
                udostepnijWyniki();
                return true;
            }
            return false;
        });

        sprawdzUprawnienia();
        odswiezStatusy();
    }

    // Sprawdzanie stanu GPS oraz polaczenia z internetem
    private void odswiezStatusy() {
        LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        boolean gpsWlaczony = lm != null && (lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER));

        boolean internetWlaczony = czyJestInternet();

        if (gpsWlaczony) {
            tekstStatusGps.setText("GPS: OK");
            tekstStatusGps.setTextColor(Color.GREEN);
        } else {
            tekstStatusGps.setText("GPS: BRAK");
            tekstStatusGps.setTextColor(Color.RED);
        }

        if (internetWlaczony) {
            tekstStatusInternet.setText("NET: OK");
            tekstStatusInternet.setTextColor(Color.GREEN);
        } else {
            tekstStatusInternet.setText("NET: BRAK");
            tekstStatusInternet.setTextColor(Color.RED);
        }
    }

    private boolean czyJestInternet() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm != null) {
            NetworkInfo info = cm.getActiveNetworkInfo();
            return info != null && info.isConnected();
        }
        return false;
    }

    private void pobierzPogode(double szerokosc, double dlugosc) {
        if (!czyJestInternet()) {
            tekstPogoda.setText("Pogoda: brak polaczenia z internetem");
            return;
        }

        new Thread(() -> {
            try {
                String apiKey = getString(R.string.open_weather_api_key).trim();
                String urlString = String.format(Locale.US,
                        "https://api.openweathermap.org/data/2.5/weather?lat=%.5f&lon=%.5f&appid=%s&units=metric&lang=pl",
                        szerokosc, dlugosc, apiKey);
                URL url = new URL(urlString);
                HttpURLConnection polaczenie = (HttpURLConnection) url.openConnection();
                polaczenie.setRequestMethod("GET");
                polaczenie.setConnectTimeout(5000);
                polaczenie.setReadTimeout(5000);

                int odpowiedzKod = polaczenie.getResponseCode();
                if (odpowiedzKod == 200) {
                    BufferedReader czytnik = new BufferedReader(new InputStreamReader(polaczenie.getInputStream()));
                    StringBuilder odpowiedz = new StringBuilder();
                    String linia;
                    while ((linia = czytnik.readLine()) != null) {
                        odpowiedz.append(linia);
                    }
                    czytnik.close();

                    JSONObject json = new JSONObject(odpowiedz.toString());
                    JSONObject mainObj = json.getJSONObject("main");
                    double temp = mainObj.getDouble("temp");
                    JSONObject windObj = json.getJSONObject("wind");
                    double wiatr = windObj.getDouble("speed");

                    String wynikPogody = String.format(Locale.getDefault(),
                            "Pogoda: Temp: %.1f°C, Wiatr: %.1f m/s", temp, wiatr);

                    runOnUiThread(() -> tekstPogoda.setText(wynikPogody));
                } else if (odpowiedzKod == 401) {
                    runOnUiThread(() -> tekstPogoda.setText("Pogoda: Aktywacja klucza OpenWeather (401)"));
                } else {
                    runOnUiThread(() -> tekstPogoda.setText("Pogoda: blad serwera pogodowego"));
                }
                polaczenie.disconnect();
            } catch (Exception e) {
                runOnUiThread(() -> tekstPogoda.setText("Pogoda: blad pobierania danych"));
            }
        }).start();
    }

    private void wyslijSmsWspolrzedne() {
        if (ostatniaLokalizacja == null) {
            Toast.makeText(this, "Brak pozycji GPS do wyslania", Toast.LENGTH_SHORT).show();
            return;
        }
        String tresc = String.format(Locale.getDefault(),
                "Moja pozycja GPS: Lat: %.5f, Lon: %.5f",
                ostatniaLokalizacja.getLatitude(),
                ostatniaLokalizacja.getLongitude());

        Intent intencjaSms = new Intent(Intent.ACTION_VIEW);
        intencjaSms.setData(Uri.parse("sms:"));
        intencjaSms.putExtra("sms_body", tresc);
        startActivity(intencjaSms);
    }

    private void zapiszZdjecieMapy() {
        try {
            Bitmap bitmapa = Bitmap.createBitmap(mapa.getWidth(), mapa.getHeight(), Bitmap.Config.ARGB_8888);
            Canvas platno = new Canvas(bitmapa);
            mapa.draw(platno);

            File katalog = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
            zapisanyPlikMapy = new File(katalog, "mapa_gps_" + System.currentTimeMillis() + ".png");

            new Thread(() -> {
                try {
                    FileOutputStream strumien = new FileOutputStream(zapisanyPlikMapy);
                    bitmapa.compress(Bitmap.CompressFormat.PNG, 100, strumien);
                    strumien.flush();
                    strumien.close();
                    runOnUiThread(() -> Toast.makeText(MainActivity.this, "Zapisano mape: " + zapisanyPlikMapy.getName(), Toast.LENGTH_SHORT).show());
                } catch (Exception e) {
                    runOnUiThread(() -> Toast.makeText(MainActivity.this, "Blad zapisu mapy", Toast.LENGTH_SHORT).show());
                }
            }).start();
        } catch (Exception e) {
            Toast.makeText(this, "Blad zapisu mapy", Toast.LENGTH_SHORT).show();
        }
    }

    private void udostepnijWyniki() {
        String tekstUdostepnienia = "Brak znanej pozycji GPS";
        if (ostatniaLokalizacja != null) {
            tekstUdostepnienia = String.format(Locale.getDefault(),
                    "Moje wspolrzedne GPS:\nLat: %.5f\nLon: %.5f\nDostawca: %s",
                    ostatniaLokalizacja.getLatitude(),
                    ostatniaLokalizacja.getLongitude(),
                    ostatniaLokalizacja.getProvider());
        }

        Intent intencjaUdostepnij = new Intent(Intent.ACTION_SEND);
        intencjaUdostepnij.putExtra(Intent.EXTRA_TEXT, tekstUdostepnienia);

        if (zapisanyPlikMapy != null && zapisanyPlikMapy.exists()) {
            Uri uriObrazu = FileProvider.getUriForFile(
                    this,
                    getPackageName() + ".fileprovider",
                    zapisanyPlikMapy
            );
            intencjaUdostepnij.setType("image/png");
            intencjaUdostepnij.putExtra(Intent.EXTRA_STREAM, uriObrazu);
            intencjaUdostepnij.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } else {
            intencjaUdostepnij.setType("text/plain");
        }

        startActivity(Intent.createChooser(intencjaUdostepnij, "Udostepnij pozycje GPS"));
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
            public void onProviderEnabled(@NonNull String provider) {
                odswiezStatusy();
            }

            @Override
            public void onProviderDisabled(@NonNull String provider) {
                odswiezStatusy();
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
        boolean czyPierwszyRaz = (ostatniaLokalizacja == null);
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

        if (czyPierwszyRaz) {
            pobierzPogode(szerokosc, dlugosc);
        }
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
        odswiezStatusy();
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
