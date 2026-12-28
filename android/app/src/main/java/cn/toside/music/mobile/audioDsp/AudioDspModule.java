package cn.toside.music.mobile.audioDsp;

import androidx.annotation.NonNull;
import androidx.media3.common.util.UnstableApi;

import com.facebook.react.bridge.ReactApplicationContext;
import com.facebook.react.bridge.ReactContextBaseJavaModule;
import com.facebook.react.bridge.ReactMethod;
import com.facebook.react.bridge.ReadableArray;
import com.facebook.react.bridge.ReadableMap;
import com.guichaguri.trackplayer.service.player.WaveDeckAudioProcessor;

@UnstableApi
public class AudioDspModule extends ReactContextBaseJavaModule {

  public AudioDspModule(ReactApplicationContext reactContext) {
    super(reactContext);
  }

  @NonNull
  @Override
  public String getName() {
    return "AudioDspModule";
  }

  @ReactMethod
  public void updateFullConfig(ReadableMap cfg) {
    if (cfg == null) return;
    boolean loudnessEnable = cfg.hasKey("loudnessEnable") && cfg.getBoolean("loudnessEnable");
    String loudnessMode = cfg.hasKey("loudnessMode") ? cfg.getString("loudnessMode") : "standard";
    boolean eqEnable = cfg.hasKey("eqEnable") && cfg.getBoolean("eqEnable");

    double[] bands = new double[10];
    if (cfg.hasKey("eqBands")) {
      ReadableArray arr = cfg.getArray("eqBands");
      if (arr != null) {
        int len = Math.min(10, arr.size());
        for (int i = 0; i < len; i++) {
          bands[i] = arr.getDouble(i);
        }
      }
    }

    boolean pitchEnable = cfg.hasKey("pitchEnable") && cfg.getBoolean("pitchEnable");
    double pitchSemitones = cfg.hasKey("pitchSemitones") ? cfg.getDouble("pitchSemitones") : 0.0;

    boolean reverbEnable = cfg.hasKey("reverbEnable") && cfg.getBoolean("reverbEnable");
    String reverbPreset = cfg.hasKey("reverbPreset") ? cfg.getString("reverbPreset") : "hall";
    double reverbWet = cfg.hasKey("reverbWet") ? cfg.getDouble("reverbWet") : 0.35;
    double reverbRoomSize = cfg.hasKey("reverbRoomSize") ? cfg.getDouble("reverbRoomSize") : 0.65;

    boolean surroundEnable = cfg.hasKey("surroundEnable") && cfg.getBoolean("surroundEnable");
    String surroundMode = cfg.hasKey("surroundMode") ? cfg.getString("surroundMode") : "orbit";
    double surroundDistance = cfg.hasKey("surroundDistance") ? cfg.getDouble("surroundDistance") : 5.0;
    double surroundSpeed = cfg.hasKey("surroundSpeed") ? cfg.getDouble("surroundSpeed") : 20.0;

    WaveDeckAudioProcessor.getInstance().updateConfig(
        loudnessEnable,
        loudnessMode,
        eqEnable,
        bands,
        pitchEnable,
        pitchSemitones,
        reverbEnable,
        reverbPreset,
        reverbWet,
        reverbRoomSize,
        surroundEnable,
        surroundMode,
        surroundDistance,
        surroundSpeed
    );
  }
}
