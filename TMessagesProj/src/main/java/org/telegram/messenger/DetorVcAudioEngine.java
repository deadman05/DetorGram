package org.telegram.messenger;

import java.nio.ByteBuffer;

public class DetorVcAudioEngine {

    // Voice Presets (7 Hindi-Tuned Voices)
    public static final int VOICE_OFF = 0;
    public static final int VOICE_GIRL = 1;
    public static final int VOICE_DEEP_MALE = 2;
    public static final int VOICE_KID = 3;
    public static final int VOICE_MONSTER = 4;
    public static final int VOICE_ROBOT = 5;
    public static final int VOICE_RADIO = 6;
    public static final int VOICE_STAGE = 7;

    public static final String[] VOICE_NAMES = {
            "Normal",
            "Girl (Hindi)",
            "Deep Male",
            "Kid / Cute",
            "Monster",
            "Robot / Cyber",
            "Radio / Walkie",
            "Stage / Hall"
    };

    // Glitch Modes
    public static final int GLITCH_OFF = 0;
    public static final int GLITCH_LAG = 1;
    public static final int GLITCH_CHOPPER = 2;
    public static final int GLITCH_FREEZE = 3;

    public static final String[] GLITCH_NAMES = {
            "Off",
            "Network Lag",
            "Chopper Cut",
            "Robot Freeze"
    };

    // Cached volatile settings (zero SharedPreferences I/O on real-time audio thread)
    private static volatile boolean initialized = false;
    private static volatile float micGain = 1.0f;
    private static volatile float speakerGain = 1.0f;
    private static volatile int glitchMode = 0;
    private static volatile int glitchIntensity = 55;
    private static volatile int voicePreset = 0;
    private static volatile boolean useDeviceAudio = false;
    private static volatile boolean deviceAudioOnly = false;
    private static volatile float deviceAudioGain = 1.5f;
    private static volatile boolean bassBoost = false;
    private static volatile boolean echoEnabled = false;

    // Real-time DSP state (allocation-free)
    private static final int PITCH_BUF_SIZE = 4096;
    private static final int PITCH_BUF_MASK = PITCH_BUF_SIZE - 1;
    private static final float[] pitchRing = new float[PITCH_BUF_SIZE];
    private static int pitchWriteIdx = 0;
    private static double pitchPhase = 0.0;

    private static final int ECHO_BUF_SIZE = 16384;
    private static final int ECHO_BUF_MASK = ECHO_BUF_SIZE - 1;
    private static final float[] echoRing = new float[ECHO_BUF_SIZE];
    private static int echoWriteIdx = 0;

    private static final int FREEZE_BUF_SIZE = 1024;
    private static final float[] freezeBuf = new float[FREEZE_BUF_SIZE];
    private static int freezeIdx = 0;
    private static boolean freezeCapturing = true;

    // Filter states
    private static float lpState = 0f;
    private static float hpStateIn = 0f;
    private static float hpStateOut = 0f;
    private static float radioLp = 0f;
    private static float radioHpIn = 0f;
    private static float radioHpOut = 0f;
    private static double modPhase = 0.0;

    // Glitch state machine
    private static int glitchCounter = 0;
    private static int glitchNextSwitch = 2400;
    private static boolean glitchDropped = false;
    private static float glitchEnv = 1.0f;
    private static int rngSeed = 0x5A3C91E7;

    public static void syncConfig() {
        try {
            micGain = DetorConfig.getCallMicBoost() / 100.0f;
            speakerGain = DetorConfig.getCallSpeakerBoost() / 100.0f;
            glitchMode = DetorConfig.getCallGlitchMode();
            glitchIntensity = DetorConfig.getCallGlitchIntensity();
            voicePreset = DetorConfig.getCallVoicePreset();
            useDeviceAudio = DetorConfig.isCallUseDeviceAudio();
            deviceAudioOnly = DetorConfig.isCallDeviceAudioOnly();
            deviceAudioGain = DetorConfig.getCallDeviceAudioGain() / 100.0f;
            bassBoost = DetorConfig.isCallBassBoost();
            echoEnabled = DetorConfig.isCallEcho();
            try { org.telegram.messenger.voip.NativeInstance.setDetorMicBlinkOff(DetorConfig.isCallMicBlinkOff()); } catch (Throwable ignored) {}
            initialized = true;
        } catch (Throwable ignored) {
        }
    }

    private static void ensureInit() {
        if (!initialized) syncConfig();
    }

    // ==================== 1. DEVICE AUDIO MIXER ====================
    public static void mixDeviceAudio(ByteBuffer micBuf, ByteBuffer devBuf, int bytesRead) {
        ensureInit();
        if (micBuf == null || devBuf == null || bytesRead <= 1) return;

        int samples = bytesRead / 2;
        if (!useDeviceAudio) {
            // Default Telegram behavior (10% device audio during screen share)
            for (int i = 0; i < samples; i++) {
                int off = i * 2;
                int m = readSampleLE(micBuf, off);
                int d = readSampleLE(devBuf, off);
                int mixed = clamp16(m + (d / 10));
                writeSampleLE(micBuf, off, mixed);
            }
            return;
        }

        float dGain = deviceAudioGain;
        boolean devOnly = deviceAudioOnly;
        for (int i = 0; i < samples; i++) {
            int off = i * 2;
            float d = readSampleLE(devBuf, off) / 32768.0f * dGain;
            float out;
            if (devOnly) {
                out = softLimit(d);
            } else {
                float m = readSampleLE(micBuf, off) / 32768.0f;
                out = softLimit(m + d);
            }
            writeSampleLE(micBuf, off, (int) (out * 32767.0f));
        }
    }

    // ==================== 2. OUTGOING MIC DSP (7 VOICES + GLITCH + 500% BOOST) ====================
    public static void processOutgoingPcm(ByteBuffer buf, int bytesRead, int sampleRate, int channels) {
        ensureInit();
        if (buf == null || bytesRead <= 1) return;

        int preset = voicePreset;
        int gMode = glitchMode;
        float gain = micGain;
        boolean bass = bassBoost;
        boolean echo = echoEnabled;

        // Fast bypass when everything is default
        if (preset == VOICE_OFF && gMode == GLITCH_OFF && gain <= 1.02f && !bass && !echo) {
            return;
        }

        int sr = sampleRate > 8000 ? sampleRate : 48000;
        int samples = bytesRead / 2;
        int ch = channels > 0 ? channels : 1;

        for (int i = 0; i < samples; i++) {
            int off = i * 2;
            float x = readSampleLE(buf, off) / 32768.0f;

            // Step A: 7 Hindi-Tuned Voice Changers
            if (preset != VOICE_OFF) {
                x = applyVoicePreset(x, preset, sr);
            }

            // Step B: Live Bass Boost (~180Hz low-shelf)
            if (bass) {
                float lpAlpha = 0.025f * (48000f / sr);
                lpState += lpAlpha * (x - lpState);
                x = x + lpState * 0.65f;
            }

            // Step C: Live Echo / Hall
            if (echo && preset != VOICE_STAGE && preset != VOICE_MONSTER) {
                int d1 = Math.min(ECHO_BUF_SIZE - 2, (int) (sr * 0.11f));
                float delayed = echoRing[(echoWriteIdx - d1) & ECHO_BUF_MASK];
                echoRing[echoWriteIdx] = x + delayed * 0.32f;
                echoWriteIdx = (echoWriteIdx + 1) & ECHO_BUF_MASK;
                x = x * 0.82f + delayed * 0.35f;
            }

            // Step D: Real Glitch Voice (Ruk-Ruk Kar)
            if (gMode != GLITCH_OFF && (i % ch == 0)) {
                x = applyGlitch(x, gMode, sr);
            }

            // Step E: Real Outgoing Volume Boost (100% - 500%) with soft limiter
            if (gain > 1.02f) {
                x = softLimit(x * gain);
            } else {
                x = softLimit(x);
            }

            writeSampleLE(buf, off, (int) (x * 32767.0f));
        }
    }

    // ==================== 3. INCOMING SPEAKER BOOST (100% - 500%) ====================
    public static void processIncomingPcm(ByteBuffer buf, int sizeInBytes) {
        ensureInit();
        float gain = speakerGain;
        if (buf == null || sizeInBytes <= 1 || gain <= 1.02f) return;

        int samples = sizeInBytes / 2;
        for (int i = 0; i < samples; i++) {
            int off = i * 2;
            float x = readSampleLE(buf, off) / 32768.0f;
            float out = softLimit(x * gain);
            writeSampleLE(buf, off, (int) (out * 32767.0f));
        }
    }

    // ==================== HINDI-TUNED VOICE CHANGER DSP ====================
    private static float applyVoicePreset(float x, int preset, int sr) {
        // High-pass consonant clarity tap (~2.5kHz+) for Hindi aspirated consonants
        float hp = 0.85f * (hpStateOut + x - hpStateIn);
        hpStateIn = x;
        hpStateOut = hp;

        switch (preset) {
            case VOICE_GIRL: {
                // +4.8 semitones smooth pitch shift + gentle sibilance control
                float shifted = pitchShiftSample(x, 1.32f, sr);
                // Light warmth + crisp Hindi consonant presence
                return shifted * 0.92f + hp * 0.12f;
            }
            case VOICE_DEEP_MALE: {
                // -4.2 semitones + warm chest bass + consonant clarity
                float shifted = pitchShiftSample(x, 0.785f, sr);
                lpState += (0.028f * (48000f / sr)) * (shifted - lpState);
                return shifted * 0.88f + lpState * 0.55f + hp * 0.18f;
            }
            case VOICE_KID: {
                // +7.2 semitones bright & clean
                float shifted = pitchShiftSample(x, 1.515f, sr);
                return shifted * 0.94f + hp * 0.15f;
            }
            case VOICE_MONSTER: {
                // -7.5 semitones + subtle 35Hz growl + dark cave echo
                float shifted = pitchShiftSample(x, 0.65f, sr);
                modPhase += (2.0 * Math.PI * 35.0) / sr;
                if (modPhase > 6.2831853) modPhase -= 6.2831853;
                float growl = shifted * (0.82f + 0.18f * (float) Math.sin(modPhase));
                int d = Math.min(ECHO_BUF_SIZE - 2, (int) (sr * 0.09f));
                float rev = echoRing[(echoWriteIdx - d) & ECHO_BUF_MASK];
                echoRing[echoWriteIdx] = growl + rev * 0.35f;
                echoWriteIdx = (echoWriteIdx + 1) & ECHO_BUF_MASK;
                return growl * 0.85f + rev * 0.38f;
            }
            case VOICE_ROBOT: {
                // 65Hz ring modulation + 8ms metallic comb resonator
                modPhase += (2.0 * Math.PI * 65.0) / sr;
                if (modPhase > 6.2831853) modPhase -= 6.2831853;
                float ring = x * (0.45f + 0.55f * (float) Math.sin(modPhase));
                int combDelay = Math.max(32, (int) (sr * 0.008f));
                float comb = echoRing[(echoWriteIdx - combDelay) & ECHO_BUF_MASK];
                echoRing[echoWriteIdx] = ring + comb * 0.52f;
                echoWriteIdx = (echoWriteIdx + 1) & ECHO_BUF_MASK;
                return ring * 0.7f + comb * 0.45f;
            }
            case VOICE_RADIO: {
                // 350Hz - 3200Hz walkie-talkie bandpass + warm overdrive + speech-gated static
                float rHp = 0.94f * (radioHpOut + x - radioHpIn);
                radioHpIn = x;
                radioHpOut = rHp;
                float lpCoeff = Math.min(0.6f, 0.28f * (48000f / sr));
                radioLp += lpCoeff * (rHp - radioLp);
                float driven = softLimit(radioLp * 2.4f);
                float noise = (Math.abs(x) > 0.02f) ? (fastRandFloat() * 0.018f) : 0f;
                return driven + noise;
            }
            case VOICE_STAGE: {
                // Natural Hindi voice + 3-tap warm concert hall reverb
                int d1 = Math.min(ECHO_BUF_SIZE - 2, (int) (sr * 0.065f));
                int d2 = Math.min(ECHO_BUF_SIZE - 2, (int) (sr * 0.135f));
                int d3 = Math.min(ECHO_BUF_SIZE - 2, (int) (sr * 0.210f));
                float r1 = echoRing[(echoWriteIdx - d1) & ECHO_BUF_MASK];
                float r2 = echoRing[(echoWriteIdx - d2) & ECHO_BUF_MASK];
                float r3 = echoRing[(echoWriteIdx - d3) & ECHO_BUF_MASK];
                float wet = r1 * 0.34f + r2 * 0.22f + r3 * 0.14f;
                echoRing[echoWriteIdx] = x + wet * 0.28f;
                echoWriteIdx = (echoWriteIdx + 1) & ECHO_BUF_MASK;
                return x * 0.80f + wet * 0.55f;
            }
            default:
                return x;
        }
    }

    // Dual-tap Hann-windowed pitch shifter (45ms grain — tuned for smooth Hindi speech)
    private static float pitchShiftSample(float in, float ratio, int sr) {
        pitchRing[pitchWriteIdx] = in;
        int window = Math.max(512, Math.min(2048, sr / 22));

        double step = (1.0 - ratio) / window;
        pitchPhase += step;
        while (pitchPhase < 0.0) pitchPhase += 1.0;
        while (pitchPhase >= 1.0) pitchPhase -= 1.0;

        double p1 = pitchPhase;
        double p2 = pitchPhase + 0.5;
        if (p2 >= 1.0) p2 -= 1.0;

        float s1 = readPitchInterp(p1 * window);
        float s2 = readPitchInterp(p2 * window);

        // Hann crossfade weights (sum = 1.0, zero amplitude ripple)
        float w1 = (float) (0.5 - 0.5 * Math.cos(2.0 * Math.PI * p1));
        float w2 = 1.0f - w1;

        pitchWriteIdx = (pitchWriteIdx + 1) & PITCH_BUF_MASK;
        return s1 * w1 + s2 * w2;
    }

    private static float readPitchInterp(double delaySamples) {
        double readPos = pitchWriteIdx - delaySamples;
        while (readPos < 0) readPos += PITCH_BUF_SIZE;
        int i0 = ((int) readPos) & PITCH_BUF_MASK;
        int i1 = (i0 + 1) & PITCH_BUF_MASK;
        float frac = (float) (readPos - Math.floor(readPos));
        return pitchRing[i0] * (1.0f - frac) + pitchRing[i1] * frac;
    }

    // ==================== REAL GLITCH ENGINE ====================
    private static float applyGlitch(float x, int mode, int sr) {
        int intensity = glitchIntensity; // 20..95
        glitchCounter++;

        if (mode == GLITCH_LAG) {
            if (glitchCounter >= glitchNextSwitch) {
                glitchCounter = 0;
                glitchDropped = !glitchDropped;
                int rand = fastRandInt();
                if (glitchDropped) {
                    // Drop duration: 40ms to 220ms scaled by intensity
                    int minMs = 35 + (intensity / 2);
                    int spanMs = 80 + intensity;
                    glitchNextSwitch = (sr / 1000) * (minMs + (rand % Math.max(20, spanMs)));
                } else {
                    // Talk duration: 60ms to 280ms (shorter at higher intensity)
                    int maxMs = Math.max(80, 320 - intensity * 2);
                    glitchNextSwitch = (sr / 1000) * (55 + (rand % maxMs));
                }
            }
            // Smooth 2.5ms anti-click envelope
            float target = glitchDropped ? 0.0f : 1.0f;
            glitchEnv += (target - glitchEnv) * 0.045f;
            return x * glitchEnv;

        } else if (mode == GLITCH_CHOPPER) {
            // Fast rhythmic stutter cut
            int halfPeriod = Math.max(sr / 40, (sr / 1000) * (110 - intensity));
            if (glitchCounter >= halfPeriod) {
                glitchCounter = 0;
                glitchDropped = !glitchDropped;
            }
            float target = glitchDropped ? 0.0f : 1.0f;
            glitchEnv += (target - glitchEnv) * 0.12f;
            return x * glitchEnv;

        } else if (mode == GLITCH_FREEZE) {
            // Captures short 20ms grain and freezes/repeats it like a lagging codec
            int grainLen = Math.min(FREEZE_BUF_SIZE, Math.max(256, sr / 45));
            if (glitchCounter >= glitchNextSwitch) {
                glitchCounter = 0;
                glitchDropped = !glitchDropped;
                freezeCapturing = !glitchDropped;
                freezeIdx = 0;
                int rand = fastRandInt();
                if (glitchDropped) {
                    glitchNextSwitch = (sr / 1000) * (90 + (rand % (70 + intensity)));
                } else {
                    glitchNextSwitch = (sr / 1000) * (70 + (rand % Math.max(60, 260 - intensity * 2)));
                }
            }
            if (freezeCapturing) {
                freezeBuf[freezeIdx % grainLen] = x;
                freezeIdx++;
                return x;
            } else {
                float out = freezeBuf[freezeIdx % grainLen];
                freezeIdx++;
                return out;
            }
        }
        return x;
    }

    // ==================== LOW-LEVEL FAST MATH ====================
    private static float softLimit(float x) {
        if (x > 0.72f) {
            float over = x - 0.72f;
            return 0.72f + 0.27f * (over / (1.0f + over * 2.2f));
        } else if (x < -0.72f) {
            float over = -x - 0.72f;
            return -(0.72f + 0.27f * (over / (1.0f + over * 2.2f)));
        }
        return x;
    }

    private static int clamp16(int v) {
        if (v > 32767) return 32767;
        if (v < -32768) return -32768;
        return v;
    }

    private static int readSampleLE(ByteBuffer buf, int offset) {
        int lo = buf.get(offset) & 0xFF;
        int hi = buf.get(offset + 1);
        return (short) ((hi << 8) | lo);
    }

    private static void writeSampleLE(ByteBuffer buf, int offset, int sample) {
        buf.put(offset, (byte) (sample & 0xFF));
        buf.put(offset + 1, (byte) ((sample >> 8) & 0xFF));
    }

    private static int fastRandInt() {
        int x = rngSeed;
        x ^= (x << 13);
        x ^= (x >>> 17);
        x ^= (x << 5);
        rngSeed = x;
        return x & 0x7FFFFFFF;
    }

    private static float fastRandFloat() {
        return ((fastRandInt() & 0xFFFF) / 32768.0f) - 1.0f;
    }
}
