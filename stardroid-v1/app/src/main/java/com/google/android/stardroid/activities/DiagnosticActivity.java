package com.google.android.stardroid.activities;

import static com.google.android.stardroid.math.CoordinateManipulationsKt.getDecOfUnitGeocentricVector;
import static com.google.android.stardroid.math.CoordinateManipulationsKt.getRaOfUnitGeocentricVector;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Color;
import com.google.android.stardroid.activities.util.NightModeHelper;
import android.hardware.Sensor;

import androidx.annotation.VisibleForTesting;
import androidx.core.app.ActivityCompat;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.LocationManager;
import android.location.LocationProvider;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.google.android.stardroid.BuildConfig;
import com.google.android.stardroid.R;
import com.google.android.stardroid.StardroidApplication;
import com.google.android.stardroid.control.LocationController;
import com.google.android.stardroid.control.LocationState;
import com.google.android.stardroid.activities.util.ActivityLightLevelChanger;
import com.google.android.stardroid.activities.util.ActivityLightLevelManager;
import com.google.android.stardroid.activities.util.EdgeToEdgeFixer;
import com.google.android.stardroid.activities.util.SensorAccuracyDecoder;
import com.google.android.stardroid.control.AstronomerModel;
import com.google.android.stardroid.math.LatLong;
import com.google.android.stardroid.math.Vector3;
import com.google.android.stardroid.util.Analytics;
import com.google.android.stardroid.util.MiscUtil;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;

import javax.annotation.Nullable;
import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;

@AndroidEntryPoint
public class DiagnosticActivity extends androidx.fragment.app.FragmentActivity
    implements SensorEventListener, ActivityLightLevelChanger.NightModeable {
  private static final String TAG = MiscUtil.getTag(DiagnosticActivity.class);
  private static final int UPDATE_PERIOD_MILLIS = 500;


  private boolean nightMode = false;

  @Inject Analytics analytics;
  @Inject StardroidApplication app;
  @Inject @Nullable SensorManager sensorManager;
  @Inject @Nullable ConnectivityManager connectivityManager;
  @Inject @Nullable LocationManager locationManager;
  @Inject LocationController locationController;
  @Inject AstronomerModel model;
  @Inject Handler handler;
  @Inject SensorAccuracyDecoder sensorAccuracyDecoder;

  @Inject
  ActivityLightLevelManager activityLightLevelManager;

  private Sensor accelSensor;
  private Sensor magSensor;
  private Sensor gyroSensor;
  private Sensor rotationVectorSensor;
  private Sensor lightSensor;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_diagnostic);
    EdgeToEdgeFixer.applyEdgeToEdgeFixForActionBarActivity(this);
  }

  @Override
  public void onStart() {
    super.onStart();

    // Apply edge-to-edge fix
    android.view.View rootView = findViewById(android.R.id.content);
    EdgeToEdgeFixer.applyTopPaddingForActionBar(this, rootView);

    setText(R.id.diagnose_phone_txt, getString(R.string.diagnostics_phone_format,
        Build.MODEL, Build.HARDWARE, Locale.getDefault().getLanguage()));
    String androidVersion = String.format(Build.VERSION.RELEASE + " (%d)", Build.VERSION.SDK_INT);
    setText(R.id.diagnose_android_version_txt, androidVersion);

    String skyMapVersion = getString(R.string.diagnostics_skymap_version_format,
        app.getVersionName(), app.getVersion(), getFlavorLabel());
    setText(R.id.diagnose_skymap_version_txt, skyMapVersion);
  }

  private String getFlavorLabel() {
    switch (BuildConfig.FLAVOR) {
      case "gms":
        return getString(R.string.diagnostics_flavor_gms);
      case "fdroid":
        return getString(R.string.diagnostics_flavor_fdroid);
      default:
        return BuildConfig.FLAVOR;
    }
  }

  private boolean continueUpdates;

  @Override
  public void onResume() {
    super.onResume();
    onResumeSensors();
    activityLightLevelManager.onResume();
    continueUpdates = true;
    updateLocationPermission();
    handler.post(new Runnable() {
      public void run() {
        updateLocation();
        updateModel();
        updateNetwork();
        if (continueUpdates) {
          handler.postDelayed(this, UPDATE_PERIOD_MILLIS);
        }
      }
    });
  }

  private void onResumeSensors() {
    accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
    int absentSensorColor = getColor(R.color.status_absent);
    if (accelSensor == null) {
      setColor(R.id.diagnose_accelerometer_values_txt, absentSensorColor);
    } else {
      sensorManager.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_NORMAL);
    }
    magSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
    if (magSensor == null) {
      setColor(R.id.diagnose_compass_values_txt, absentSensorColor);
    } else {
      sensorManager.registerListener(this, magSensor, SensorManager.SENSOR_DELAY_NORMAL);
    }
    gyroSensor = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
    if (gyroSensor == null) {
      setColor(R.id.diagnose_gyro_values_txt, absentSensorColor);
    } else {
      sensorManager.registerListener(this, gyroSensor, SensorManager.SENSOR_DELAY_NORMAL);
    }
    rotationVectorSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
    if (rotationVectorSensor == null) {
      setColor(R.id.diagnose_rotation_values_txt, absentSensorColor);
    } else {
      sensorManager.registerListener(this, rotationVectorSensor, SensorManager.SENSOR_DELAY_NORMAL);
    }
    lightSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT);
    if (lightSensor == null) {
      setColor(R.id.diagnose_light_values_txt, absentSensorColor);
    } else {
      sensorManager.registerListener(this, lightSensor, SensorManager.SENSOR_DELAY_UI);
    }
  }

  private void updateLocationPermission() {
    boolean granted = ActivityCompat.checkSelfPermission(this,
        Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    String text = granted
        ? getString(R.string.diagnostics_activity_location_permission_granted)
        : getString(R.string.diagnostics_activity_location_permission_denied);
    setText(R.id.diagnose_location_permission_txt, text);
    int colorResId;
    if (granted) {
      colorResId = nightMode ? R.color.night_status_good : R.color.status_good;
    } else {
      colorResId = nightMode ? R.color.night_status_bad : R.color.status_bad;
    }
    setColor(R.id.diagnose_location_permission_txt, getColor(colorResId));
  }

  private void updateLocation() {
    // TODO(johntaylor): add other things like number of satellites and status
    String gpsStatusMessage;
    try {
      LocationProvider gps = locationManager.getProvider(LocationManager.GPS_PROVIDER);
      boolean gpsStatus = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER);
      if (gps == null) {
        gpsStatusMessage = getString(R.string.no_gps);
      } else {
        gpsStatusMessage = gpsStatus ? getString(R.string.enabled) : getString(R.string.disabled);
      }
    } catch (SecurityException ex) {
      gpsStatusMessage = getString(R.string.permission_disabled);
    }
    setText(R.id.diagnose_gps_status_txt, gpsStatusMessage);
    LocationState locationState = locationController.currentState();
    String locationMessage;
    if (locationState instanceof LocationState.Confirmed confirmed) {
      locationMessage = getString(R.string.location_diagnostic_format,
          confirmed.getLocation().getLatitude(), confirmed.getLocation().getLongitude(),
          confirmed.getSource().name().toLowerCase());
    } else if (locationState instanceof LocationState.Unset) {
      locationMessage = getString(R.string.location_source_unset);
    } else if (locationState instanceof LocationState.Acquiring) {
      locationMessage = getString(R.string.location_source_acquiring);
    } else if (locationState instanceof LocationState.HardwareUnavailable) {
      locationMessage = getString(R.string.location_source_hardware_unavailable);
    } else if (locationState instanceof LocationState.PermissionDenied) {
      locationMessage = getString(R.string.diagnostics_activity_location_permission_denied);
    } else if (locationState instanceof LocationState.PermissionPermanentlyDenied) {
      locationMessage = getString(R.string.location_permanently_denied_message);
    } else if (locationState instanceof LocationState.AcquiringTimeout) {
      locationMessage = getString(R.string.location_acquiring_message);
    } else {
      locationMessage = locationState.getClass().getSimpleName();
    }
    setText(R.id.diagnose_location_txt, locationMessage);
  }

  private void updateModel() {
    float magCorrection = model.getMagneticCorrection();
    setText(R.id.diagnose_magnetic_correction_txt,
        Math.abs(magCorrection) + " " + (magCorrection > 0
            ? getString(R.string.east) : getString(R.string.west)) + " "
            + getString(R.string.degrees));
    AstronomerModel.Pointing pointing = model.getPointing();
    Vector3 lineOfSight = pointing.getLineOfSight();
    setText(R.id.diagnose_pointing_txt, getDegreeInHour(getRaOfUnitGeocentricVector(lineOfSight)) + ", " +
        getString(R.string.diagnostics_dec_format, getDecOfUnitGeocentricVector(lineOfSight)));
    Date nowTime = model.getTime();
    SimpleDateFormat dateFormatUtc = new SimpleDateFormat("yyyy-MMM-dd HH:mm:ss");
    dateFormatUtc.setTimeZone(TimeZone.getTimeZone("UTC"));
    SimpleDateFormat dateFormatLocal = new SimpleDateFormat("yyyy-MMM-dd HH:mm:ss");

    setText(R.id.diagnose_utc_datetime_txt, dateFormatUtc.format(nowTime));
    setText(R.id.diagnose_local_datetime_txt, dateFormatLocal.format(nowTime));
  }

  @Override
  public void onPause() {
    super.onPause();
    continueUpdates = false;
    sensorManager.unregisterListener(this);
    activityLightLevelManager.onPause();
  }

  public void onAccuracyChanged(Sensor sensor, int accuracy) {
    knownSensorAccuracies.add(sensor);
    Log.d(TAG, "set size" + knownSensorAccuracies.size());
    int sensorViewId;
    if (sensor == accelSensor) {
      sensorViewId = R.id.diagnose_accelerometer_values_txt;
    } else if (sensor == magSensor) {
      sensorViewId = R.id.diagnose_compass_values_txt;
    } else if (sensor == gyroSensor) {
      sensorViewId = R.id.diagnose_gyro_values_txt;
    } else if (sensor == rotationVectorSensor) {
      sensorViewId = R.id.diagnose_rotation_values_txt;
    } else if (sensor == lightSensor) {
      sensorViewId = R.id.diagnose_light_values_txt;
    } else {
      Log.e(TAG, "Receiving accuracy change for unknown sensor " + sensor);
      return;
    }
    int color = nightMode ? sensorAccuracyDecoder.getNightColorForAccuracy(accuracy)
                           : sensorAccuracyDecoder.getColorForAccuracy(accuracy);
    setColor(sensorViewId, color);
  }

  private Set<Sensor> knownSensorAccuracies = new HashSet<>();
  
  public void onSensorChanged(SensorEvent event) {
    Sensor sensor = event.sensor;
    if (!knownSensorAccuracies.contains(sensor)) {
      onAccuracyChanged(sensor, event.accuracy);
    }
    int valuesViewId;
    if (sensor == accelSensor) {
      valuesViewId = R.id.diagnose_accelerometer_values_txt;
    } else if (sensor == magSensor) {
      valuesViewId = R.id.diagnose_compass_values_txt;
    } else if (sensor == gyroSensor) {
      valuesViewId = R.id.diagnose_gyro_values_txt;
    } else if (sensor == rotationVectorSensor) {
      valuesViewId = R.id.diagnose_rotation_values_txt;
    } else if (sensor == lightSensor) {
      valuesViewId = R.id.diagnose_light_values_txt;
    } else {
      Log.e(TAG, "Receiving values for unknown sensor " + sensor);
      return;
    }
    float[] values = event.values;
    setArrayValuesInUi(valuesViewId, values);

    // Something special for rotation sensor - convert to a matrix.
    if (sensor == rotationVectorSensor && values != null && values.length >= 3) {
      float[] matrix = new float[9];
      SensorManager.getRotationMatrixFromVector(matrix, values);
      for (int row = 0; row < 3; ++row) {
        switch(row) {
          case 0:
            valuesViewId = R.id.diagnose_rotation_matrix_row1_txt;
            break;
          case 1:
            valuesViewId = R.id.diagnose_rotation_matrix_row2_txt;
            break;
          case 2:
          default:
            valuesViewId = R.id.diagnose_rotation_matrix_row3_txt;
        }
        float[] rowValues = new float[3];
        System.arraycopy(matrix, row * 3, rowValues, 0, 3);
        setArrayValuesInUi(valuesViewId, rowValues);
      }
    }
  }

  private void setArrayValuesInUi(int valuesViewId, @Nullable float[] values) {
    setText(valuesViewId, formatArrayValues(values));
  }

  @VisibleForTesting
  static String formatArrayValues(@Nullable float[] values) {
    if (values == null || values.length == 0) {
      return "";
    }
    StringBuilder valuesText = new StringBuilder();
    for (int i = 0; i < values.length; i++) {
      if (i > 0) {
        valuesText.append(',');
      }
      valuesText.append(String.format(Locale.ROOT, "%.2f", values[i]));
    }
    return valuesText.toString();
  }

  private void updateNetwork() {
    NetworkInfo activeNetwork = connectivityManager.getActiveNetworkInfo();
    boolean isConnected = activeNetwork != null &&
        activeNetwork.isConnectedOrConnecting();
    String message = isConnected ? getString(R.string.connected) : getString(R.string.disconnected);
    if (isConnected) {
      if (activeNetwork.getType() == ConnectivityManager.TYPE_WIFI) {
        message += getString(R.string.wifi);
      }
      if (activeNetwork.getType() == ConnectivityManager.TYPE_MOBILE) {
        message += getString(R.string.cell_network);
      }
    }
    setText(R.id.diagnose_network_status_txt, message);
  }

  @Override
  public void setNightMode(boolean nightMode) {
    this.nightMode = nightMode;
    applyNightMode();
  }

  private void applyNightMode() {
    NightModeHelper.applyActionBarNightMode(getActionBar(), this, nightMode);
    int textColor = nightMode ? getColor(R.color.night_text_color) : Color.WHITE;
    View contentView = findViewById(android.R.id.content);
    if (contentView instanceof ViewGroup) {
      NightModeHelper.tintTextViews((ViewGroup) contentView, textColor);
    }
  }

  private void setText(int viewId, String text) {
    ((TextView) findViewById(viewId)).setText(text);
  }

  private void setColor(int viewId, int color) {
    ((TextView) findViewById(viewId)).setTextColor(color);
  }
  
  private String getDegreeInHour(float deg) {
    int h = (int) deg / 15;
    int m = (int) ((deg / 15 - h) * 60);
    int s = (int) ((((deg / 15 - h) * 60) - m) * 60);
    return getString(R.string.diagnostics_ra_format, h, m, s);
  }
}
