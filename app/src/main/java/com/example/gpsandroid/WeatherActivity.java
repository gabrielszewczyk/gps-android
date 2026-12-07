package com.example.gpsandroid;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class WeatherActivity extends AppCompatActivity {

    private TextView tekstMiejscowosc;
    private TextView tekstOstatniaAktualizacja;
    private TextView tekstOpisWarunkow;
    private TextView tekstTemperatura;
    private TextView tekstTempMinMax;
    private TextView tekstWschod;
    private TextView tekstZachod;
    private TextView tekstWiatr;
    private TextView tekstCisnienie;
    private TextView tekstWilgotnosc;
    private TextView tekstAqi;

    private ProgressBar pasekLadowania;

    private double szerokosc = 53.0138;
    private double dlugosc = 18.5984;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_weather);

        szerokosc = getIntent().getDoubleExtra("szerokosc", 53.0138);
        dlugosc = getIntent().getDoubleExtra("dlugosc", 18.5984);

        tekstMiejscowosc = findViewById(R.id.tekstMiejscowosc);
        tekstOstatniaAktualizacja = findViewById(R.id.tekstOstatniaAktualizacja);
        tekstOpisWarunkow = findViewById(R.id.tekstOpisWarunkow);
        tekstTemperatura = findViewById(R.id.tekstTemperatura);
        tekstTempMinMax = findViewById(R.id.tekstTempMinMax);
        tekstWschod = findViewById(R.id.tekstWschod);
        tekstZachod = findViewById(R.id.tekstZachod);
        tekstWiatr = findViewById(R.id.tekstWiatr);
        tekstCisnienie = findViewById(R.id.tekstCisnienie);
        tekstWilgotnosc = findViewById(R.id.tekstWilgotnosc);
        tekstAqi = findViewById(R.id.tekstAqi);

        pasekLadowania = findViewById(R.id.pasekLadowania);
        ImageButton przyciskWstecz = findViewById(R.id.przyciskWstecz);
        ImageButton przyciskOdswiezPogode = findViewById(R.id.przyciskOdswiezPogode);

        przyciskWstecz.setOnClickListener(v -> finish());
        przyciskOdswiezPogode.setOnClickListener(v -> pobierzDanePogodowe());

        pobierzDanePogodowe();
    }

    private boolean czyJestInternet() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm != null) {
            NetworkInfo info = cm.getActiveNetworkInfo();
            return info != null && info.isConnected();
        }
        return false;
    }

    private void pobierzDanePogodowe() {
        if (!czyJestInternet()) {
            Toast.makeText(this, "Brak polaczenia z internetem", Toast.LENGTH_SHORT).show();
            tekstOpisWarunkow.setText("BRAK INTERNETU");
            return;
        }

        String apiKey = getString(R.string.open_weather_api_key).trim();
        if (apiKey.isEmpty()) {
            Toast.makeText(this, "Skonfiguruj OpenWeather API KEY w local.properties", Toast.LENGTH_LONG).show();
            tekstOpisWarunkow.setText("BRAK KLUCZA API");
            return;
        }

        pasekLadowania.setVisibility(View.VISIBLE);

        new Thread(() -> {
            try {
                String urlWeather = String.format(Locale.US,
                        "https://api.openweathermap.org/data/2.5/weather?lat=%.5f&lon=%.5f&appid=%s&units=metric&lang=en",
                        szerokosc, dlugosc, apiKey);

                URL url = new URL(urlWeather);
                HttpURLConnection polaczenie = (HttpURLConnection) url.openConnection();
                polaczenie.setRequestMethod("GET");
                polaczenie.setConnectTimeout(6000);
                polaczenie.setReadTimeout(6000);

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
                    String nazwaMiasta = json.optString("name", "Gdańsk");
                    JSONObject sysObj = json.has("sys") ? json.getJSONObject("sys") : new JSONObject();
                    String kraj = sysObj.optString("country", "PL");
                    String pelnaLokalizacja = nazwaMiasta + ", " + kraj;

                    JSONObject mainObj = json.getJSONObject("main");
                    double temp = mainObj.getDouble("temp");
                    double tempMin = mainObj.getDouble("temp_min");
                    double tempMax = mainObj.getDouble("temp_max");
                    int wilgotnosc = mainObj.getInt("humidity");
                    int cisnienie = mainObj.getInt("pressure");

                    JSONObject windObj = json.getJSONObject("wind");
                    double wiatrPredkosc = windObj.getDouble("speed");

                    long wschodUnix = sysObj.optLong("sunrise", 0);
                    long zachodUnix = sysObj.optLong("sunset", 0);

                    SimpleDateFormat sdfGodzina = new SimpleDateFormat("hh:mm a", Locale.ENGLISH);
                    String czasWschodu = wschodUnix > 0 ? sdfGodzina.format(new Date(wschodUnix * 1000L)) : "--:--";
                    String czasZachodu = zachodUnix > 0 ? sdfGodzina.format(new Date(zachodUnix * 1000L)) : "--:--";

                    JSONArray weatherArray = json.getJSONArray("weather");
                    String opisPogody = "CLEAR SKY";
                    if (weatherArray.length() > 0) {
                        opisPogody = weatherArray.getJSONObject(0).getString("description").toUpperCase(Locale.ENGLISH);
                    }

                    // Fetch AQI from Air Pollution API
                    String wartoscAqiTekst = pobierzAqi(szerokosc, dlugosc, apiKey);

                    final String finalLokalizacja = pelnaLokalizacja;
                    final String finalOpis = opisPogody;
                    final String finalWschod = czasWschodu;
                    final String finalZachod = czasZachodu;
                    final String finalAqi = wartoscAqiTekst;

                    runOnUiThread(() -> {
                        tekstMiejscowosc.setText(finalLokalizacja);
                        tekstTemperatura.setText(String.format(Locale.US, "%.1f°C", temp));
                        tekstTempMinMax.setText(String.format(Locale.US, "Min Temp: %.2f°C  |  Max Temp: %.2f°C", tempMin, tempMax));
                        tekstOpisWarunkow.setText(finalOpis);

                        tekstWschod.setText(finalWschod);
                        tekstZachod.setText(finalZachod);
                        tekstWiatr.setText(String.format(Locale.US, "%.1f m/s", wiatrPredkosc));
                        tekstCisnienie.setText(String.format(Locale.US, "%d hPa", cisnienie));
                        tekstWilgotnosc.setText(String.format(Locale.US, "%d %%", wilgotnosc));
                        tekstAqi.setText(finalAqi);

                        SimpleDateFormat sdfDaty = new SimpleDateFormat("MMM dd, yyyy - hh:mm a", Locale.ENGLISH);
                        tekstOstatniaAktualizacja.setText(sdfDaty.format(new Date()));

                        pasekLadowania.setVisibility(View.GONE);
                    });

                } else if (odpowiedzKod == 401) {
                    runOnUiThread(() -> {
                        tekstOpisWarunkow.setText("KLUCZ AKTYWUJE SIĘ (401)");
                        Toast.makeText(WeatherActivity.this, "Klucz OpenWeather aktywuje się do 2h od utworzenia konta", Toast.LENGTH_LONG).show();
                        pasekLadowania.setVisibility(View.GONE);
                    });
                } else {
                    runOnUiThread(() -> {
                        tekstOpisWarunkow.setText("SERVER ERROR: " + odpowiedzKod);
                        pasekLadowania.setVisibility(View.GONE);
                    });
                }
                polaczenie.disconnect();

            } catch (Exception e) {
                runOnUiThread(() -> {
                    tekstOpisWarunkow.setText("BŁĄD POBIERANIA DANYCH");
                    pasekLadowania.setVisibility(View.GONE);
                });
            }
        }).start();
    }

    private String pobierzAqi(double lat, double lon, String apiKey) {
        try {
            String urlAqi = String.format(Locale.US,
                    "https://api.openweathermap.org/data/2.5/air_pollution?lat=%.5f&lon=%.5f&appid=%s",
                    lat, lon, apiKey);
            URL url = new URL(urlAqi);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(4000);
            conn.setReadTimeout(4000);

            if (conn.getResponseCode() == 200) {
                BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line);
                }
                reader.close();

                JSONObject json = new JSONObject(sb.toString());
                JSONArray list = json.getJSONArray("list");
                if (list.length() > 0) {
                    int aqiVal = list.getJSONObject(0).getJSONObject("main").getInt("aqi");
                    switch (aqiVal) {
                        case 1: return "1 (Good)";
                        case 2: return "2 (Fair)";
                        case 3: return "3 (Moderate)";
                        case 4: return "4 (Poor)";
                        case 5: return "5 (Very Poor)";
                        default: return String.valueOf(aqiVal);
                    }
                }
            }
            conn.disconnect();
        } catch (Exception ignored) {}
        return "N/A";
    }
}
