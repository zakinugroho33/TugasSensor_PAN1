package com.example.tugassensor;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.provider.MediaStore;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class MainActivity extends AppCompatActivity implements SensorEventListener {

    private ImageView ivPreview;
    private TextView tvLocation, tvLightValue;
    
    private SensorManager sensorManager;
    private Sensor lightSensor;
    private LocationManager locationManager;
    
    private final ActivityResultLauncher<Intent> cameraLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Bundle extras = result.getData().getExtras();
                    if (extras != null) {
                        Bitmap imageBitmap = (Bitmap) extras.get("data");
                        if (imageBitmap != null) {
                            ivPreview.setImageBitmap(imageBitmap);
                        }
                    }
                }
            }
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        // Initialize UI
        Button btnCapture = findViewById(R.id.btn_capture);
        ivPreview = findViewById(R.id.iv_preview);
        tvLocation = findViewById(R.id.tv_location);
        tvLightValue = findViewById(R.id.tv_light_value);

        // 1. Camera
        btnCapture.setOnClickListener(v -> {
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, 100);
            } else {
                openCamera();
            }
        });

        // 2. GPS
        locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        requestLocation();

        // 3. Sensor Cahaya
        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        lightSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT);
        
        if (lightSensor == null) {
            tvLightValue.setText("Sensor cahaya tidak tersedia di perangkat ini.");
        }
    }

    private void openCamera() {
        Intent takePictureIntent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        if (takePictureIntent.resolveActivity(getPackageManager()) != null) {
            cameraLauncher.launch(takePictureIntent);
        }
    }

    private void requestLocation() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, 101);
            return;
        }

        // Coba ambil lokasi terakhir yang diketahui agar tidak menunggu lama
        Location lastKnownGps = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
        Location lastKnownNetwork = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
        
        if (lastKnownGps != null) {
            updateLocationUI(lastKnownGps);
        } else if (lastKnownNetwork != null) {
            updateLocationUI(lastKnownNetwork);
        }

        LocationListener locationListener = new LocationListener() {
            @Override
            public void onLocationChanged(@NonNull Location location) {
                updateLocationUI(location);
            }
            @Override
            public void onStatusChanged(String provider, int status, Bundle extras) {}
            @Override
            public void onProviderEnabled(@NonNull String provider) {}
            @Override
            public void onProviderDisabled(@NonNull String provider) {}
        };

        // Request update dari GPS (Akurat tapi lambat)
        locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 5000, 5, locationListener);
        // Request update dari Network (Cepat tapi kurang akurat dibanding GPS)
        locationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 5000, 5, locationListener);
    }

    private void updateLocationUI(Location location) {
        String locInfo = "Latitude: " + location.getLatitude() + "\n" +
                         "Longitude: " + location.getLongitude() + "\n" +
                         "Akurasi: " + location.getAccuracy() + " meter\n" +
                         "Provider: " + location.getProvider();
        tvLocation.setText(locInfo);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (lightSensor != null) {
            sensorManager.registerListener(this, lightSensor, SensorManager.SENSOR_DELAY_NORMAL);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        sensorManager.unregisterListener(this);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() == Sensor.TYPE_LIGHT) {
            float lightValue = event.values[0];
            String status;
            int color;

            if (lightValue <= 10) {
                status = "Sangat Gelap";
                color = 0xFF444444; // Abu-abu tua
            } else if (lightValue <= 50) {
                status = "Gelap";
                color = 0xFF777777;
            } else if (lightValue <= 200) {
                status = "Cukup Cahaya (Ruangan)";
                color = 0xFF2196F3; // Biru
            } else if (lightValue <= 1000) {
                status = "Terang";
                color = 0xFFFF9800; // Oranye
            } else {
                status = "Sangat Terang (Sinar Matahari)";
                color = 0xFFFFEB3B; // Kuning
            }

            tvLightValue.setText("Nilai Cahaya: " + lightValue + " lux\nStatus: " + status);
            tvLightValue.setTextColor(color);
            
            // Opsional: Mengatur kecerahan layar berdasarkan sensor
            adjustScreenBrightness(lightValue);
        }
    }

    private void adjustScreenBrightness(float lightValue) {
        android.view.WindowManager.LayoutParams layoutParams = getWindow().getAttributes();
        // Normalisasi lux ke 0.1 - 1.0 (sangat kasar)
        float brightness = lightValue / 1000f;
        if (brightness < 0.1f) brightness = 0.1f;
        if (brightness > 1.0f) brightness = 1.0f;
        layoutParams.screenBrightness = brightness;
        getWindow().setAttributes(layoutParams);
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 100) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                openCamera();
            } else {
                Toast.makeText(this, "Izin kamera ditolak", Toast.LENGTH_SHORT).show();
            }
        } else if (requestCode == 101) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                requestLocation();
            } else {
                Toast.makeText(this, "Izin lokasi ditolak", Toast.LENGTH_SHORT).show();
            }
        }
    }
}
