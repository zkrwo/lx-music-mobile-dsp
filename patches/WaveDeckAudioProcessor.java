package com.guichaguri.trackplayer.service.player;

import android.util.Log;
import androidx.media3.common.C;
import androidx.media3.common.audio.AudioProcessor;
import androidx.media3.common.audio.BaseAudioProcessor;
import androidx.media3.common.util.UnstableApi;

import java.nio.ByteBuffer;
import java.util.Arrays;

/**
 * WaveDeck 移动端完整音频处理器（5 大核心引擎 1:1 移植自 WaveDeck DspProcessor.cs）：
 * 1) 实时音调升降（变调不变速 · 双读头 Hann 窗平滑延迟线移调器）
 * 2) 10 段乐感 Biquad 参量均衡器 (31Hz ~ 16kHz)
 * 3) 立体声环境混响引擎（Freeverb 8 梳状 + 4 全通 + 复古电话带通场景）
 * 4) 3D 立体环绕引擎（需佩戴耳机 · 双耳 ITD/ILD + 头部阴影滤波）
 * 5) LoudMax 级透明前瞻响度最大化器（1.5ms 单调队列 + 4x ISP + 双级自适应释放 + -78 dBFS 智能托底）
 */
@UnstableApi
public final class WaveDeckAudioProcessor extends BaseAudioProcessor {

    private static final double[] BAND_FREQS = {
        31.0, 62.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0
    };

    private static final WaveDeckAudioProcessor INSTANCE = new WaveDeckAudioProcessor();

    public static WaveDeckAudioProcessor getInstance() {
        return INSTANCE;
    }

    // ==================== 公共 Biquad 滤波器 ====================
    private static final class StereoBiquad {
        double b0 = 1.0, b1 = 0.0, b2 = 0.0, a1 = 0.0, a2 = 0.0;
        double z1L = 0.0, z2L = 0.0;
        double z1R = 0.0, z2R = 0.0;

        void setUnity() {
            b0 = 1.0; b1 = 0.0; b2 = 0.0; a1 = 0.0; a2 = 0.0;
        }

        void setPeakingEq(double sampleRate, double freqHz, double gainDb, double q) {
            if (Math.abs(gainDb) < 0.02 || freqHz >= sampleRate * 0.48) {
                setUnity();
                return;
            }
            double a = Math.pow(10.0, gainDb / 40.0);
            double w0 = 2.0 * Math.PI * freqHz / sampleRate;
            double cosW0 = Math.cos(w0);
            double sinW0 = Math.sin(w0);
            double alpha = sinW0 / (2.0 * q);

            double nb0 = 1.0 + alpha * a;
            double nb1 = -2.0 * cosW0;
            double nb2 = 1.0 - alpha * a;
            double na0 = 1.0 + alpha / a;
            double na1 = -2.0 * cosW0;
            double na2 = 1.0 - alpha / a;

            double invA0 = 1.0 / na0;
            b0 = nb0 * invA0; b1 = nb1 * invA0; b2 = nb2 * invA0;
            a1 = na1 * invA0; a2 = na2 * invA0;
        }

        void setLowShelf(double sampleRate, double freqHz, double gainDb, double slope) {
            if (Math.abs(gainDb) < 0.02 || freqHz >= sampleRate * 0.45) {
                setUnity();
                return;
            }
            double a = Math.pow(10.0, gainDb / 40.0);
            double w0 = 2.0 * Math.PI * freqHz / sampleRate;
            double cosW0 = Math.cos(w0);
            double sinW0 = Math.sin(w0);
            double alpha = sinW0 / 2.0 * Math.sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0);
            double twoSqrtAAlpha = 2.0 * Math.sqrt(a) * alpha;

            double nb0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha);
            double nb1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0);
            double nb2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha);
            double na0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha;
            double na1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0);
            double na2 = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha;

            double invA0 = 1.0 / na0;
            b0 = nb0 * invA0; b1 = nb1 * invA0; b2 = nb2 * invA0;
            a1 = na1 * invA0; a2 = na2 * invA0;
        }

        void setHighShelf(double sampleRate, double freqHz, double gainDb, double slope) {
            if (Math.abs(gainDb) < 0.02 || freqHz >= sampleRate * 0.45) {
                setUnity();
                return;
            }
            double a = Math.pow(10.0, gainDb / 40.0);
            double w0 = 2.0 * Math.PI * freqHz / sampleRate;
            double cosW0 = Math.cos(w0);
            double sinW0 = Math.sin(w0);
            double alpha = sinW0 / 2.0 * Math.sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0);
            double twoSqrtAAlpha = 2.0 * Math.sqrt(a) * alpha;

            double nb0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha);
            double nb1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0);
            double nb2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha);
            double na0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha;
            double na1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0);
            double na2 = (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha;

            double invA0 = 1.0 / na0;
            b0 = nb0 * invA0; b1 = nb1 * invA0; b2 = nb2 * invA0;
            a1 = na1 * invA0; a2 = na2 * invA0;
        }

        void setBandPass(double sampleRate, double freqHz, double q) {
            double w0 = 2.0 * Math.PI * freqHz / sampleRate;
            double cosW0 = Math.cos(w0);
            double sinW0 = Math.sin(w0);
            double alpha = sinW0 / (2.0 * q);
            double a0 = 1.0 + alpha;
            double invA0 = 1.0 / a0;
            b0 = alpha * invA0;
            b1 = 0.0;
            b2 = -alpha * invA0;
            a1 = -2.0 * cosW0 * invA0;
            a2 = (1.0 - alpha) * invA0;
        }

        void resetState() {
            z1L = z2L = z1R = z2R = 0.0;
        }
    }

    // ==================== 1. 立体声环境混响引擎（Freeverb + 复古电话带通） ====================
    private static final class FreeverbReverb {
        private static final class Comb {
            final double[] buf;
            int idx = 0;
            double filterStore = 0.0;

            Comb(int size) {
                this.buf = new double[Math.max(16, size)];
            }

            double process(double input, double feedback, double damp1, double damp2) {
                double output = buf[idx];
                filterStore = output * damp2 + filterStore * damp1;
                buf[idx] = input + filterStore * feedback;
                if (++idx >= buf.length) idx = 0;
                return output;
            }

            void clear() {
                Arrays.fill(buf, 0.0);
                idx = 0;
                filterStore = 0.0;
            }
        }

        private static final class Allpass {
            final double[] buf;
            int idx = 0;

            Allpass(int size) {
                this.buf = new double[Math.max(16, size)];
            }

            double process(double input) {
                double bufOut = buf[idx];
                double output = -input + bufOut;
                buf[idx] = input + bufOut * 0.5;
                if (++idx >= buf.length) idx = 0;
                return output;
            }

            void clear() {
                Arrays.fill(buf, 0.0);
                idx = 0;
            }
        }

        private static final int[] COMB_TUNINGS = { 1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617 };
        private static final int[] ALLPASS_TUNINGS = { 556, 441, 341, 225 };
        private static final int STEREO_SPREAD = 23;

        private final Comb[] combsL = new Comb[8];
        private final Comb[] combsR = new Comb[8];
        private final Allpass[] allpassL = new Allpass[4];
        private final Allpass[] allpassR = new Allpass[4];
        private final StereoBiquad phoneBand = new StereoBiquad();

        boolean enabled = false;
        String preset = "off";
        double dryGain = 1.0;
        double wetGain = 0.35;
        double feedback = 0.80;
        double damp1 = 0.35;
        double damp2 = 0.65;
        double width = 1.0;

        FreeverbReverb(int sampleRate) {
            initForSampleRate(sampleRate);
        }

        void initForSampleRate(int sampleRate) {
            double scale = Math.max(8000, sampleRate) / 44100.0;
            for (int i = 0; i < 8; i++) {
                combsL[i] = new Comb((int) Math.round(COMB_TUNINGS[i] * scale));
                combsR[i] = new Comb((int) Math.round((COMB_TUNINGS[i] + STEREO_SPREAD) * scale));
            }
            for (int i = 0; i < 4; i++) {
                allpassL[i] = new Allpass((int) Math.round(ALLPASS_TUNINGS[i] * scale));
                allpassR[i] = new Allpass((int) Math.round((ALLPASS_TUNINGS[i] + STEREO_SPREAD) * scale));
            }
            phoneBand.setBandPass(Math.max(8000, sampleRate), 1350.0, 1.15);
        }

        void configure(boolean enable, String presetName, double wet, double roomSize) {
            if (!enable || presetName == null || presetName.isEmpty() || "off".equalsIgnoreCase(presetName)) {
                if (this.enabled) clear();
                this.enabled = false;
                this.preset = "off";
                return;
            }
            this.enabled = true;
            this.preset = presetName.trim().toLowerCase();
            this.wetGain = Math.max(0.0, Math.min(1.0, wet));
            this.dryGain = Math.max(0.65, 1.0 - this.wetGain * 0.25);
            double room = Math.max(0.2, Math.min(1.0, roomSize));

            double damp = 0.35;
            this.width = 1.0;
            if ("spreader50_65ms".equals(this.preset) || "room".equals(this.preset)) { damp = 0.50; this.width = 0.78; }
            else if ("living_bedroom_leveled".equals(this.preset) || "bathroom".equals(this.preset)) { damp = 0.12; this.width = 0.88; }
            else if ("bright_hall".equals(this.preset) || "hall".equals(this.preset)) { damp = 0.18; this.width = 1.00; }
            else if ("cinema_diningroom".equals(this.preset) || "cinema".equals(this.preset)) { damp = 0.46; this.width = 0.95; }
            else if ("s2_r4_bd".equals(this.preset) || "church".equals(this.preset)) { damp = 0.16; this.width = 1.00; }
            else if ("s3_r1_bd".equals(this.preset) || "stereo".equals(this.preset)) { damp = 0.30; this.width = 1.00; }
            else if ("cardiod_35_10_spread".equals(this.preset)) { damp = 0.32; this.width = 1.00; }
            else if ("dining_living_true_stereo".equals(this.preset)) { damp = 0.42; this.width = 0.92; }
            else if ("feedback_spring".equals(this.preset)) { damp = 0.10; this.width = 0.80; }
            else if ("matrix_1".equals(this.preset)) { damp = 0.26; this.width = 0.96; }
            else if ("matrix_2".equals(this.preset)) { damp = 0.22; this.width = 1.00; }
            else if ("tim_omni_35_10_magnetic".equals(this.preset)) { damp = 0.48; this.width = 0.96; }
            else if ("telephone".equals(this.preset)) { damp = 0.60; this.width = 0.20; }

            this.feedback = 0.62 + room * 0.31;
            this.damp1 = damp;
            this.damp2 = 1.0 - damp;
        }

        void clear() {
            for (int i = 0; i < 8; i++) {
                combsL[i].clear();
                combsR[i].clear();
            }
            for (int i = 0; i < 4; i++) {
                allpassL[i].clear();
                allpassR[i].clear();
            }
            phoneBand.resetState();
        }
    }

    // ==================== 2. 实时变调不变速引擎（双读头 Hann 窗延迟线） ====================
    private static final class StereoPitchShifter {
        private static final int BUF_SIZE = 4096;
        private static final int BUF_MASK = BUF_SIZE - 1;
        final double[] bufL = new double[BUF_SIZE];
        final double[] bufR = new double[BUF_SIZE];
        int writeIdx = 0;

        double windowSamples;
        double phase = 0.0;
        double semitones = 0.0;
        double phasorInc = 0.0;
        boolean enabled = false;

        StereoPitchShifter(int sampleRate) {
            this.windowSamples = Math.max(8000, sampleRate) * 0.044;
        }

        void setSampleRate(int sampleRate) {
            this.windowSamples = Math.max(8000, sampleRate) * 0.044;
            if (enabled) {
                double ratio = Math.pow(2.0, semitones / 12.0);
                phasorInc = (1.0 - ratio) / windowSamples;
            }
        }

        void configure(boolean enable, double semi) {
            if (!enable || Math.abs(semi) < 0.05) {
                enabled = false;
                semitones = 0.0;
                phasorInc = 0.0;
                return;
            }
            enabled = true;
            semitones = Math.max(-12.0, Math.min(12.0, semi));
            double ratio = Math.pow(2.0, semitones / 12.0);
            phasorInc = (1.0 - ratio) / windowSamples;
        }

        void clear() {
            Arrays.fill(bufL, 0.0);
            Arrays.fill(bufR, 0.0);
            writeIdx = 0;
            phase = 0.0;
        }

        double readLinear(double[] buf, double delaySamples) {
            double readPos = writeIdx - delaySamples;
            while (readPos < 0.0) readPos += BUF_SIZE;
            int i0 = ((int) readPos) & BUF_MASK;
            int i1 = (i0 + 1) & BUF_MASK;
            double frac = readPos - Math.floor(readPos);
            return buf[i0] + (buf[i1] - buf[i0]) * frac;
        }
    }

    // ==================== 3. 3D 立体环绕引擎（需佩戴耳机 · 双耳 ITD/ILD + 头部阴影滤波） ====================
    private static final class BinauralSurround3D {
        private static final int DELAY_SIZE = 256;
        private static final int DELAY_MASK = DELAY_SIZE - 1;
        final double[] delayL = new double[DELAY_SIZE];
        final double[] delayR = new double[DELAY_SIZE];
        int writeIdx = 0;

        int sampleRate = 48000;
        boolean enabled = false;
        boolean isOrbit = true;
        double distance = 5.0;
        double speed = 20.0;
        double angleRad = 0.0;
        double lpL = 0.0;
        double lpR = 0.0;

        BinauralSurround3D(int sampleRate) {
            this.sampleRate = Math.max(8000, sampleRate);
        }

        void setSampleRate(int sampleRate) {
            this.sampleRate = Math.max(8000, sampleRate);
        }

        void configure(boolean enable, String mode, double dist, double spd) {
            if (!enable) {
                enabled = false;
                return;
            }
            enabled = true;
            isOrbit = !"wide".equalsIgnoreCase(mode);
            distance = Math.max(1.0, Math.min(10.0, dist));
            speed = Math.max(1.0, Math.min(50.0, spd));
        }

        void clear() {
            Arrays.fill(delayL, 0.0);
            Arrays.fill(delayR, 0.0);
            writeIdx = 0;
            angleRad = 0.0;
            lpL = 0.0;
            lpR = 0.0;
        }

        double readFrac(double[] buf, double delay) {
            double pos = writeIdx - delay;
            while (pos < 0.0) pos += DELAY_SIZE;
            int i0 = ((int) pos) & DELAY_MASK;
            int i1 = (i0 + 1) & DELAY_MASK;
            double frac = pos - Math.floor(pos);
            return buf[i0] + (buf[i1] - buf[i0]) * frac;
        }
    }

    private final Object lock = new Object();

    // 用户配置状态
    private volatile boolean loudnessEnabled = true;
    private volatile String loudnessMode = "standard"; // gentle | standard | strong
    private volatile boolean eqEnabled = false;
    private final double[] eqBands = new double[10];

    private volatile boolean pitchEnabled = false;
    private volatile double pitchSemitones = 0.0;

    private volatile boolean reverbEnabled = false;
    private volatile String reverbPreset = "hall";
    private volatile double reverbWet = 0.35;
    private volatile double reverbRoomSize = 0.65;

    private volatile boolean surroundEnabled = false;
    private volatile String surroundMode = "orbit";
    private volatile double surroundDistance = 5.0;
    private volatile double surroundSpeed = 20.0;

    // 当前音频流格式
    private int currentSampleRate = 48000;
    private boolean paramsDirty = true;

    // 音频处理组件实例
    private final StereoBiquad[] eqFilters = new StereoBiquad[10];
    private final StereoPitchShifter pitchShifter = new StereoPitchShifter(48000);
    private final FreeverbReverb reverb = new FreeverbReverb(48000);
    private final BinauralSurround3D surround = new BinauralSurround3D(48000);

    // ==================== LoudMax 级前瞻响度最大化器状态 ====================
    private int lookaheadSamples = 72; // 1.5 ms @ 48kHz
    private double[] laBufL = new double[72];
    private double[] laBufR = new double[72];
    private int laPos = 0;

    private int[] minDequeSample = new int[76];
    private double[] minDequeVal = new double[76];
    private int dqHead = 0;
    private int dqTail = 0;
    private int sampleCounter = 0;

    private double[] smoothBuf = new double[72];
    private int smoothPos = 0;
    private double smoothSum = 72.0;

    private double ispL0 = 0.0, ispL1 = 0.0, ispL2 = 0.0;
    private double ispR0 = 0.0, ispR1 = 0.0, ispR2 = 0.0;

    private double fastRelCoef;
    private double slowAttCoef;
    private double slowRelCoef;
    private double rmsRiseCoef;
    private double rmsFallCoef;
    private double bodyUpCoef;
    private double bodyDownCoef;
    private double assistUpCoef;
    private double assistDownCoef;
    private double silenceFadeCoef;

    private double baseMakeupDb = 24.0;
    private double ceilingLin = 0.5012;
    private double floorTargetDb = -12.9;
    private double maxAssistDb = 14.0;

    private double fastEnv = 1.0;
    private double slowEnv = 1.0;
    private double rmsSq = 0.0;
    private double bodyRmsDb = -30.0;
    private boolean bodyInit = false;
    private double assistDb = 0.0;
    private double noiseGateLin = 1.0;
    private int silenceSamples = 0;

    private WaveDeckAudioProcessor() {
        for (int i = 0; i < 10; i++) {
            eqFilters[i] = new StereoBiquad();
        }
        recalcSampleRateCoefs(48000);
        applyAllParamsLocked();
        resetDspState();
    }

    public boolean isAnyEffectActive() {
        return loudnessEnabled
                || eqEnabled
                || (pitchEnabled && Math.abs(pitchSemitones) >= 0.05)
                || (reverbEnabled && !"off".equalsIgnoreCase(reverbPreset))
                || surroundEnabled;
    }

    public void updateConfig(
            boolean loudnessEnabled,
            String loudnessMode,
            boolean eqEnabled,
            double[] bands,
            boolean pitchEnabled,
            double pitchSemitones,
            boolean reverbEnabled,
            String reverbPreset,
            double reverbWet,
            double reverbRoomSize,
            boolean surroundEnabled,
            String surroundMode,
            double surroundDistance,
            double surroundSpeed
    ) {
        synchronized (lock) {
            boolean wasLoudness = this.loudnessEnabled;
            this.loudnessEnabled = loudnessEnabled;
            this.loudnessMode = (loudnessMode != null && !loudnessMode.isEmpty()) ? loudnessMode : "standard";
            this.eqEnabled = eqEnabled;
            if (bands != null) {
                int len = Math.min(10, bands.length);
                for (int i = 0; i < len; i++) {
                    this.eqBands[i] = Math.max(-12.0, Math.min(12.0, bands[i]));
                }
            }
            this.pitchEnabled = pitchEnabled;
            this.pitchSemitones = Math.max(-12.0, Math.min(12.0, pitchSemitones));

            this.reverbEnabled = reverbEnabled;
            this.reverbPreset = (reverbPreset != null && !reverbPreset.isEmpty()) ? reverbPreset : "hall";
            this.reverbWet = Math.max(0.0, Math.min(1.0, reverbWet));
            this.reverbRoomSize = Math.max(0.2, Math.min(1.0, reverbRoomSize));

            this.surroundEnabled = surroundEnabled;
            this.surroundMode = (surroundMode != null && !surroundMode.isEmpty()) ? surroundMode : "orbit";
            this.surroundDistance = Math.max(1.0, Math.min(10.0, surroundDistance));
            this.surroundSpeed = Math.max(1.0, Math.min(50.0, surroundSpeed));

            if (loudnessEnabled != wasLoudness) {
                resetLevelerState();
            }
            this.paramsDirty = true;
            Log.i("WaveDeckDSP", "updateConfig: loud=" + loudnessEnabled + "(" + this.loudnessMode
                    + ") eq=" + eqEnabled + " pitch=" + pitchEnabled + "(" + this.pitchSemitones
                    + ") reverb=" + reverbEnabled + "(" + this.reverbPreset + ",wet=" + this.reverbWet + ",room=" + this.reverbRoomSize
                    + ") surround=" + surroundEnabled + "(" + this.surroundMode + ")");
        }
    }

    private void recalcSampleRateCoefs(int sampleRate) {
        int sr = Math.max(8000, sampleRate);
        currentSampleRate = sr;

        pitchShifter.setSampleRate(sr);
        reverb.initForSampleRate(sr);
        surround.setSampleRate(sr);

        int newLaLen = Math.max(16, (int) Math.round(sr * 0.0015)); // 精准 1.5ms 前瞻
        if (newLaLen != lookaheadSamples) {
            lookaheadSamples = newLaLen;
            laBufL = new double[lookaheadSamples];
            laBufR = new double[lookaheadSamples];
            minDequeSample = new int[lookaheadSamples + 4];
            minDequeVal = new double[lookaheadSamples + 4];
            smoothBuf = new double[lookaheadSamples];
        }

        fastRelCoef = Math.exp(-1.0 / (sr * 0.028));
        slowAttCoef = Math.exp(-1.0 / (sr * 0.110));
        slowRelCoef = Math.exp(-1.0 / (sr * 0.320));

        rmsRiseCoef = Math.exp(-1.0 / (sr * 0.120));
        rmsFallCoef = Math.exp(-1.0 / (sr * 0.360));
        bodyUpCoef = Math.exp(-1.0 / (sr * 0.250));
        bodyDownCoef = Math.exp(-1.0 / (sr * 3.800));
        assistUpCoef = Math.exp(-1.0 / (sr * 0.550));
        assistDownCoef = Math.exp(-1.0 / (sr * 0.120));
        silenceFadeCoef = Math.exp(-1.0 / (sr * 0.350));

        paramsDirty = true;
    }

    private void applyAllParamsLocked() {
        for (int i = 0; i < 10; i++) {
            double db = eqEnabled ? eqBands[i] : 0.0;
            if (i == 0) {
                eqFilters[i].setLowShelf(currentSampleRate, 48.0, db, 0.85);
            } else if (i == 9) {
                eqFilters[i].setHighShelf(currentSampleRate, 12000.0, db, 0.85);
            } else {
                eqFilters[i].setPeakingEq(currentSampleRate, BAND_FREQS[i], db, 1.0);
            }
        }

        pitchShifter.configure(pitchEnabled, pitchSemitones);
        reverb.configure(reverbEnabled, reverbPreset, reverbWet, reverbRoomSize);
        surround.configure(surroundEnabled, surroundMode, surroundDistance, surroundSpeed);

        double preGainDb;
        double threshDb;
        double outputDb;
        if ("gentle".equals(loudnessMode)) {
            preGainDb = 3.0;
            threshDb = -15.0;
            outputDb = -3.0;
        } else if ("strong".equals(loudnessMode)) {
            preGainDb = 9.0;
            threshDb = -27.0;
            outputDb = -9.0;
        } else {
            preGainDb = 6.0;
            threshDb = -24.0;
            outputDb = -6.0;
        }

        ceilingLin = Math.pow(10.0, outputDb / 20.0);
        baseMakeupDb = preGainDb + Math.max(0.0, outputDb - threshDb);

        double depth01 = Math.max(0.0, Math.min(1.0, -threshDb / 30.0));
        floorTargetDb = outputDb - (10.5 - depth01 * 4.5);
        maxAssistDb = 6.0 + depth01 * 10.0;

        paramsDirty = false;
    }

    private void resetLevelerState() {
        Arrays.fill(laBufL, 0.0);
        Arrays.fill(laBufR, 0.0);
        laPos = 0;
        dqHead = 0;
        dqTail = 0;
        sampleCounter = 0;
        Arrays.fill(smoothBuf, 1.0);
        smoothPos = 0;
        smoothSum = lookaheadSamples;
        ispL0 = ispL1 = ispL2 = 0.0;
        ispR0 = ispR1 = ispR2 = 0.0;
        fastEnv = 1.0;
        slowEnv = 1.0;
        rmsSq = 0.0;
        bodyRmsDb = -30.0;
        bodyInit = false;
        assistDb = 0.0;
        noiseGateLin = 1.0;
        silenceSamples = 0;
    }

    private void resetDspState() {
        for (int i = 0; i < 10; i++) {
            eqFilters[i].resetState();
        }
        pitchShifter.clear();
        reverb.clear();
        surround.clear();
        resetLevelerState();
    }

    private static double estimateTruePeak4x(double x0, double x1, double x2, double x3) {
        double pk = Math.abs(x2);
        double a0 = -0.5 * x0 + 1.5 * x1 - 1.5 * x2 + 0.5 * x3;
        double a1 = x0 - 2.5 * x1 + 2.0 * x2 - 0.5 * x3;
        double a2 = -0.5 * x0 + 0.5 * x2;
        double a3 = x1;

        double p25 = Math.abs(((a0 * 0.25 + a1) * 0.25 + a2) * 0.25 + a3);
        double p50 = Math.abs(((a0 * 0.50 + a1) * 0.50 + a2) * 0.50 + a3);
        double p75 = Math.abs(((a0 * 0.75 + a1) * 0.75 + a2) * 0.75 + a3);

        if (p25 > pk) pk = p25;
        if (p50 > pk) pk = p50;
        if (p75 > pk) pk = p75;
        return pk;
    }

    private final double[] samplePair = new double[2];

    private void processStereoSampleLocked(
            double inL,
            double inR,
            boolean doPitch,
            boolean doEq,
            boolean doReverb,
            boolean doSurround,
            boolean doLoudness,
            int silenceHoldSamples,
            int dqCap,
            int laLen
    ) {
        double l = inL;
        double r = inR;

        // 1. 实时音调升降（变调不变速）
        if (doPitch) {
            pitchShifter.bufL[pitchShifter.writeIdx] = l;
            pitchShifter.bufR[pitchShifter.writeIdx] = r;

            double p1 = pitchShifter.phase;
            double p2 = p1 + 0.5;
            if (p2 >= 1.0) p2 -= 1.0;

            double s1 = Math.sin(Math.PI * p1);
            double s2 = Math.sin(Math.PI * p2);
            double w1 = s1 * s1;
            double w2 = s2 * s2;

            double d1 = 8.0 + p1 * pitchShifter.windowSamples;
            double d2 = 8.0 + p2 * pitchShifter.windowSamples;

            double outL = pitchShifter.readLinear(pitchShifter.bufL, d1) * w1
                    + pitchShifter.readLinear(pitchShifter.bufL, d2) * w2;
            double outR = pitchShifter.readLinear(pitchShifter.bufR, d1) * w1
                    + pitchShifter.readLinear(pitchShifter.bufR, d2) * w2;

            pitchShifter.phase += pitchShifter.phasorInc;
            if (pitchShifter.phase >= 1.0) pitchShifter.phase -= 1.0;
            else if (pitchShifter.phase < 0.0) pitchShifter.phase += 1.0;

            pitchShifter.writeIdx = (pitchShifter.writeIdx + 1) & StereoPitchShifter.BUF_MASK;
            l = outL;
            r = outR;
        }

        // 2. 10 段乐感 Biquad 均衡器
        if (doEq) {
            for (int b = 0; b < 10; b++) {
                StereoBiquad f = eqFilters[b];
                double oL = f.b0 * l + f.z1L;
                f.z1L = f.b1 * l - f.a1 * oL + f.z2L;
                f.z2L = f.b2 * l - f.a2 * oL;
                l = oL;

                double oR = f.b0 * r + f.z1R;
                f.z1R = f.b1 * r - f.a1 * oR + f.z2R;
                f.z2R = f.b2 * r - f.a2 * oR;
                r = oR;
            }
        }

        // 3. 立体声环境混响 / 复古电话空间滤镜
        if (doReverb) {
            if ("telephone".equals(reverb.preset)) {
                double mono = 0.5 * (l + r);
                StereoBiquad pb = reverb.phoneBand;
                double pl = pb.b0 * mono + pb.z1L;
                pb.z1L = pb.b1 * mono - pb.a1 * pl + pb.z2L;
                pb.z2L = pb.b2 * mono - pb.a2 * pl;
                double shaped = Math.tanh(pl * 2.4) * 0.82;
                double mix = Math.max(0.25, reverb.wetGain);
                l = l * reverb.dryGain * (1.0 - mix * 0.85) + shaped * mix * 1.15;
                r = r * reverb.dryGain * (1.0 - mix * 0.85) + shaped * mix * 1.15;
            } else {
                double input = (l + r) * 0.015;
                double outL = 0.0, outR = 0.0;
                for (int i = 0; i < 8; i++) {
                    outL += reverb.combsL[i].process(input, reverb.feedback, reverb.damp1, reverb.damp2);
                    outR += reverb.combsR[i].process(input, reverb.feedback, reverb.damp1, reverb.damp2);
                }
                for (int i = 0; i < 4; i++) {
                    outL = reverb.allpassL[i].process(outL);
                    outR = reverb.allpassR[i].process(outR);
                }
                double wet1 = reverb.wetGain * (reverb.width * 0.5 + 0.5) * 2.0;
                double wet2 = reverb.wetGain * ((1.0 - reverb.width) * 0.5) * 2.0;
                l = l * reverb.dryGain + outL * wet1 + outR * wet2;
                r = r * reverb.dryGain + outR * wet1 + outL * wet2;
            }
        }

        // 4. 3D 立体环绕（需使用耳机）
        if (doSurround) {
            surround.delayL[surround.writeIdx] = l;
            surround.delayR[surround.writeIdx] = r;

            if (!surround.isOrbit) {
                double width = 1.15 + (surround.distance / 10.0) * 0.75;
                double mid = 0.5 * (l + r);
                double side = 0.5 * (l - r) * width;
                double haasSamples = (0.00035 + (surround.distance / 10.0) * 0.00045) * surround.sampleRate;
                double delayedR = surround.readFrac(surround.delayR, haasSamples);
                l = (mid + side) * 0.92;
                r = (mid - side) * 0.78 + delayedR * 0.16;
            } else {
                double hz = 0.04 + (surround.speed / 50.0) * 0.52;
                surround.angleRad += (2.0 * Math.PI * hz) / surround.sampleRate;
                if (surround.angleRad >= 2.0 * Math.PI) surround.angleRad -= 2.0 * Math.PI;

                double pan = Math.sin(surround.angleRad);
                double front = Math.cos(surround.angleRad);
                double depth = 0.35 + (surround.distance / 10.0) * 0.65;

                double maxItd = 0.00068 * surround.sampleRate * depth;
                double delayL = 2.0 + Math.max(0.0, pan) * maxItd;
                double delayR = 2.0 + Math.max(0.0, -pan) * maxItd;

                double rawL = surround.readFrac(surround.delayL, delayL);
                double rawR = surround.readFrac(surround.delayR, delayR);

                double monoMix = 0.5 * (rawL + rawR);
                double srcL = rawL * 0.65 + monoMix * 0.35;
                double srcR = rawR * 0.65 + monoMix * 0.35;

                double gainL = 1.0 - Math.max(0.0, pan) * 0.56 * depth;
                double gainR = 1.0 - Math.max(0.0, -pan) * 0.56 * depth;
                double rearAtten = 1.0 - Math.max(0.0, -front) * 0.14 * depth;

                double shadowL = Math.max(0.0, pan) * 0.62 * depth + Math.max(0.0, -front) * 0.25 * depth;
                double shadowR = Math.max(0.0, -pan) * 0.62 * depth + Math.max(0.0, -front) * 0.25 * depth;
                double alphaL = Math.max(0.18, 1.0 - shadowL * 0.72);
                double alphaR = Math.max(0.18, 1.0 - shadowR * 0.72);

                surround.lpL += alphaL * (srcL - surround.lpL);
                surround.lpR += alphaR * (srcR - surround.lpR);

                l = surround.lpL * gainL * rearAtten;
                r = surround.lpR * gainR * rearAtten;
            }
            surround.writeIdx = (surround.writeIdx + 1) & BinauralSurround3D.DELAY_MASK;
        }

        // 5. LoudMax 级透明前瞻响度最大化器
        if (doLoudness) {
            double rawSq = 0.5 * (l * l + r * r);
            if (rawSq > rmsSq) {
                rmsSq = rmsRiseCoef * rmsSq + (1.0 - rmsRiseCoef) * rawSq;
            } else {
                rmsSq = rmsFallCoef * rmsSq + (1.0 - rmsFallCoef) * rawSq;
            }

            double rawRmsDb = 20.0 * Math.log10(Math.sqrt(Math.max(1e-16, rmsSq)));
            if (rawRmsDb < -78.0) {
                silenceSamples++;
                if (silenceSamples >= silenceHoldSamples) {
                    noiseGateLin = silenceFadeCoef * noiseGateLin;
                    assistDb *= silenceFadeCoef;
                    bodyInit = false;
                }
            } else {
                silenceSamples = 0;
                noiseGateLin = 0.992 * noiseGateLin + 0.008;

                double postBaseDb = rawRmsDb + baseMakeupDb;
                if (!bodyInit) {
                    bodyRmsDb = postBaseDb;
                    bodyInit = true;
                } else if (postBaseDb >= bodyRmsDb - 9.0) {
                    double bc = postBaseDb > bodyRmsDb ? bodyUpCoef : bodyDownCoef;
                    bodyRmsDb = bc * bodyRmsDb + (1.0 - bc) * postBaseDb;
                }

                double targetAssist = floorTargetDb - bodyRmsDb;
                if (targetAssist < 0.0) targetAssist = 0.0;
                else if (targetAssist > maxAssistDb) targetAssist = maxAssistDb;

                double ac = targetAssist > assistDb ? assistUpCoef : assistDownCoef;
                assistDb = ac * assistDb + (1.0 - ac) * targetAssist;
            }

            double effectiveMakeupDb = (baseMakeupDb + assistDb) * noiseGateLin;
            double preLin = Math.pow(10.0, effectiveMakeupDb / 20.0);
            double al = l * preLin;
            double ar = r * preLin;

            double ispL = estimateTruePeak4x(ispL0, ispL1, ispL2, al);
            double ispR = estimateTruePeak4x(ispR0, ispR1, ispR2, ar);
            ispL0 = ispL1; ispL1 = ispL2; ispL2 = al;
            ispR0 = ispR1; ispR1 = ispR2; ispR2 = ar;
            double ctrlPeak = Math.max(Math.max(ispL, ispR), Math.max(Math.abs(al), Math.abs(ar)));

            double rawLimGain = ctrlPeak > ceilingLin ? (ceilingLin / ctrlPeak) : 1.0;

            int curIdx = ++sampleCounter;
            while (dqHead != dqTail) {
                int back = (dqTail - 1 + dqCap) % dqCap;
                if (minDequeVal[back] >= rawLimGain) dqTail = back;
                else break;
            }
            minDequeSample[dqTail] = curIdx;
            minDequeVal[dqTail] = rawLimGain;
            dqTail = (dqTail + 1) % dqCap;

            int expireBefore = curIdx - laLen + 1;
            while (dqHead != dqTail && minDequeSample[dqHead] < expireBefore) {
                dqHead = (dqHead + 1) % dqCap;
            }
            double windowMinGain = minDequeVal[dqHead];

            if (windowMinGain < fastEnv) fastEnv = windowMinGain;
            else fastEnv = fastRelCoef * fastEnv + (1.0 - fastRelCoef) * windowMinGain;

            if (windowMinGain < slowEnv) slowEnv = slowAttCoef * slowEnv + (1.0 - slowAttCoef) * windowMinGain;
            else slowEnv = slowRelCoef * slowEnv + (1.0 - slowRelCoef) * windowMinGain;

            double heldGain = Math.min(fastEnv, slowEnv);

            smoothSum -= smoothBuf[smoothPos];
            smoothBuf[smoothPos] = heldGain;
            smoothSum += heldGain;
            if (++smoothPos >= laLen) {
                smoothPos = 0;
                double exact = 0.0;
                for (int k = 0; k < laLen; k++) exact += smoothBuf[k];
                smoothSum = exact;
            }
            double smoothGain = smoothSum / laLen;
            if (smoothGain > 1.0) smoothGain = 1.0;

            double delayedL = laBufL[laPos];
            double delayedR = laBufR[laPos];
            laBufL[laPos] = al;
            laBufR[laPos] = ar;
            if (++laPos >= laLen) laPos = 0;

            double outL = delayedL * smoothGain;
            double outR = delayedR * smoothGain;

            double hardPeak = Math.max(Math.abs(outL), Math.abs(outR));
            if (hardPeak > ceilingLin && hardPeak > 1e-6) {
                double clampGain = ceilingLin / hardPeak;
                outL *= clampGain;
                outR *= clampGain;
            }

            l = outL;
            r = outR;
        }

        // 6. 软削波保护
        samplePair[0] = softClip(l);
        samplePair[1] = softClip(r);
    }

    private boolean loggedQueueOnce = false;

    @Override
    protected AudioFormat onConfigure(AudioFormat inputAudioFormat) throws UnhandledAudioFormatException {
        Log.i("WaveDeckDSP", "onConfigure: sr=" + inputAudioFormat.sampleRate
                + " ch=" + inputAudioFormat.channelCount + " enc=" + inputAudioFormat.encoding);
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT
                && inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) {
            return AudioFormat.NOT_SET;
        }
        if (inputAudioFormat.channelCount < 1 || inputAudioFormat.channelCount > 2) {
            return AudioFormat.NOT_SET;
        }
        synchronized (lock) {
            if (inputAudioFormat.sampleRate != currentSampleRate) {
                recalcSampleRateCoefs(inputAudioFormat.sampleRate);
            }
            resetDspState();
            loggedQueueOnce = false;
        }
        return inputAudioFormat;
    }

    @Override
    protected void onFlush() {
        synchronized (lock) {
            resetDspState();
        }
    }

    @Override
    protected void onReset() {
        synchronized (lock) {
            resetDspState();
        }
    }

    @Override
    public void queueInput(ByteBuffer inputBuffer) {
        int remaining = inputBuffer.remaining();
        if (remaining == 0) {
            return;
        }

        ByteBuffer outBuffer = replaceOutputBuffer(remaining);

        // 全部音效关闭时零开销直通
        if (!isAnyEffectActive()) {
            outBuffer.put(inputBuffer);
            outBuffer.flip();
            return;
        }

        if (!loggedQueueOnce) {
            loggedQueueOnce = true;
            Log.i("WaveDeckDSP", "queueInput active! bytes=" + remaining + " active=" + isAnyEffectActive());
        }

        int channels = inputAudioFormat.channelCount;
        int encoding = inputAudioFormat.encoding;

        synchronized (lock) {
            if (paramsDirty) {
                applyAllParamsLocked();
            }

            boolean doPitch = pitchShifter.enabled;
            boolean doEq = this.eqEnabled;
            boolean doReverb = reverb.enabled;
            boolean doSurround = surround.enabled;
            boolean doLoudness = this.loudnessEnabled;
            int silenceHoldSamples = (int) (currentSampleRate * 0.65);
            int dqCap = minDequeSample.length;
            int laLen = lookaheadSamples;

            if (encoding == C.ENCODING_PCM_16BIT) {
                int frameBytes = channels * 2;
                int frames = remaining / frameBytes;
                for (int i = 0; i < frames; i++) {
                    double l = inputBuffer.getShort() / 32768.0;
                    double r = (channels == 2) ? (inputBuffer.getShort() / 32768.0) : l;

                    processStereoSampleLocked(l, r, doPitch, doEq, doReverb, doSurround, doLoudness, silenceHoldSamples, dqCap, laLen);

                    short sL = (short) Math.max(-32768, Math.min(32767, (int) Math.round(samplePair[0] * 32767.0)));
                    outBuffer.putShort(sL);
                    if (channels == 2) {
                        short sR = (short) Math.max(-32768, Math.min(32767, (int) Math.round(samplePair[1] * 32767.0)));
                        outBuffer.putShort(sR);
                    }
                }
            } else {
                int frameBytes = channels * 4;
                int frames = remaining / frameBytes;
                for (int i = 0; i < frames; i++) {
                    double l = inputBuffer.getFloat();
                    double r = (channels == 2) ? inputBuffer.getFloat() : l;

                    processStereoSampleLocked(l, r, doPitch, doEq, doReverb, doSurround, doLoudness, silenceHoldSamples, dqCap, laLen);

                    outBuffer.putFloat((float) samplePair[0]);
                    if (channels == 2) {
                        outBuffer.putFloat((float) samplePair[1]);
                    }
                }
            }
        }

        outBuffer.flip();
    }

    private static double softClip(double x) {
        if (Double.isNaN(x) || Double.isInfinite(x)) return 0.0;
        if (x > 0.995) {
            return 0.995 + 0.005 * Math.tanh((x - 0.995) * 40.0);
        }
        if (x < -0.995) {
            return -0.995 + 0.005 * Math.tanh((x + 0.995) * 40.0);
        }
        return x;
    }
}
