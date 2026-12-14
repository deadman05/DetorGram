package org.telegram.messenger;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaRecorder;
import android.os.Environment;
import android.text.TextUtils;

import java.io.File;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class DetorVcAudioEngine {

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
    private static volatile float soundboardGain = 1.3f;
    private static volatile boolean soundboardMuteMic = false;

    // v4.5 Detor-Gram Mic System Live Amp + EQ controls
    private static volatile boolean ampMasterOn = true;
    private static volatile int ampGainSlider = 50;      // 0..100 (50 = 1.0x neutral)
    private static volatile int ampVolumeSlider = 50;    // 0..100 (50 = 1.0x neutral)
    private static volatile int ampBassSlider = 50;      // 0..100 (50 = 0 dB neutral)
    private static volatile int ampTrebleSlider = 50;    // 0..100 (50 = 0 dB neutral)
    private static volatile int ampEchoSlider = 0;       // 0..100 (0 = off)
    private static volatile int ampMidsDb = 0;           // -12..+12 dB @ 1 kHz

    // 1 kHz Peaking Biquad EQ coefficients & state
    private static volatile float midB0 = 1f, midB1 = 0f, midB2 = 0f, midA1 = 0f, midA2 = 0f;
    private static volatile int midLastSr = 0;
    private static volatile int midLastDb = 999;
    private static float midZ1 = 0f, midZ2 = 0f;
    private static float eqBassLp = 0f;
    private static float eqTrebleLp = 0f;

    // Soundboard playback buffer (48kHz mono PCM16)
    private static volatile short[] sbSamples = null;
    private static volatile int sbPos = 0;
    private static volatile int sbActiveSlot = -1;

    // Secret Local VC Recorder state
    private static final Object recLock = new Object();
    private static volatile boolean recordingVc = false;
    private static RandomAccessFile recFile = null;
    private static String recFilePath = null;
    private static long recBytesWritten = 0;
    private static final short[] recInBuf = new short[4096];
    private static volatile int recInLen = 0;

    // Self-Monitor Voice Test state
    private static volatile boolean selfTestRunning = false;

    // Real-time DSP state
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

    private static float lpState = 0f;
    private static float hpStateIn = 0f;
    private static float hpStateOut = 0f;
    private static float radioLp = 0f;
    private static float radioHpIn = 0f;
    private static float radioHpOut = 0f;
    private static double modPhase = 0.0;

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
            soundboardGain = DetorConfig.getSoundboardGain() / 100.0f;
            soundboardMuteMic = DetorConfig.isSoundboardMuteMic();

            ampMasterOn = DetorConfig.isMicAmpMasterOn();
            ampGainSlider = DetorConfig.getMicAmpGain();
            ampVolumeSlider = DetorConfig.getMicAmpVolume();
            ampBassSlider = DetorConfig.getMicAmpBass();
            ampTrebleSlider = DetorConfig.getMicAmpTreble();
            ampEchoSlider = DetorConfig.getMicAmpEcho();
            ampMidsDb = DetorConfig.getMicAmpMidsDb();
            recomputeMidsBiquad(midLastSr > 8000 ? midLastSr : 48000, ampMidsDb);

            try { org.telegram.messenger.voip.NativeInstance.setDetorMicBlinkOff(DetorConfig.isCallMicBlinkOff()); } catch (Throwable ignored) {}
            try { org.telegram.messenger.voip.NativeInstance.setDetorGhostSpeak(DetorConfig.isCallGhostSpeak()); } catch (Throwable ignored) {}
            initialized = true;
        } catch (Throwable ignored) {}
    }

    private static void recomputeMidsBiquad(int sr, int dbGain) {
        midLastSr = sr;
        midLastDb = dbGain;
        if (dbGain == 0) {
            midB0 = 1f; midB1 = 0f; midB2 = 0f; midA1 = 0f; midA2 = 0f;
            return;
        }
        double A = Math.pow(10.0, dbGain / 40.0);
        double w0 = 2.0 * Math.PI * 1000.0 / Math.max(8000, sr);
        double cosW0 = Math.cos(w0);
        double sinW0 = Math.sin(w0);
        double alpha = sinW0 / (2.0 * 1.15); // Q = 1.15 musical vocal mid band

        double b0 = 1.0 + alpha * A;
        double b1 = -2.0 * cosW0;
        double b2 = 1.0 - alpha * A;
        double a0 = 1.0 + alpha / A;
        double a1 = -2.0 * cosW0;
        double a2 = 1.0 - alpha / A;

        midB0 = (float) (b0 / a0);
        midB1 = (float) (b1 / a0);
        midB2 = (float) (b2 / a0);
        midA1 = (float) (a1 / a0);
        midA2 = (float) (a2 / a0);
    }

    private static void ensureInit() {
        if (!initialized) syncConfig();
    }

    // ==================== SOUNDBOARD ENGINE ====================
    public static boolean isSoundboardPlaying() {
        short[] s = sbSamples;
        return s != null && sbPos < s.length;
    }

    public static int getActiveSoundboardSlot() {
        return isSoundboardPlaying() ? sbActiveSlot : -1;
    }

    public static void stopSoundboard() {
        sbSamples = null;
        sbPos = 0;
        sbActiveSlot = -1;
    }

    public static void playSoundboardSlot(final int slot, final Runnable onStatusChanged) {
        final String path = DetorConfig.getSoundboardPath(slot);
        if (TextUtils.isEmpty(path)) return;
        if (isSoundboardPlaying() && sbActiveSlot == slot) {
            stopSoundboard();
            if (onStatusChanged != null) AndroidUtilities.runOnUIThread(onStatusChanged);
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            short[] pcm = decodeAudioToMono48k(path, 25);
            if (pcm != null && pcm.length > 0) {
                sbSamples = pcm;
                sbPos = 0;
                sbActiveSlot = slot;
                if (onStatusChanged != null) AndroidUtilities.runOnUIThread(onStatusChanged);
            }
        });
    }

    private static short[] decodeAudioToMono48k(String path, int maxSeconds) {
        MediaExtractor extractor = null;
        MediaCodec codec = null;
        try {
            extractor = new MediaExtractor();
            extractor.setDataSource(path);
            int trackIdx = -1;
            MediaFormat format = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat f = extractor.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    trackIdx = i;
                    format = f;
                    break;
                }
            }
            if (trackIdx < 0 || format == null) return null;
            extractor.selectTrack(trackIdx);

            int srcRate = format.containsKey(MediaFormat.KEY_SAMPLE_RATE) ? format.getInteger(MediaFormat.KEY_SAMPLE_RATE) : 48000;
            int srcCh = format.containsKey(MediaFormat.KEY_CHANNEL_COUNT) ? format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 1;
            String mime = format.getString(MediaFormat.KEY_MIME);

            codec = MediaCodec.createDecoderByType(mime);
            codec.configure(format, null, null, 0);
            codec.start();

            int maxOut = 48000 * maxSeconds;
            short[] tmp = new short[48000 * Math.min(maxSeconds, 10)];
            int outLen = 0;

            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inputDone = false;
            boolean outputDone = false;
            double resampleRatio = (double) srcRate / 48000.0;
            double srcFrac = 0.0;

            while (!outputDone && outLen < maxOut) {
                if (!inputDone) {
                    int inIdx = codec.dequeueInputBuffer(5000);
                    if (inIdx >= 0) {
                        ByteBuffer inBuf = codec.getInputBuffer(inIdx);
                        int sampleSize = extractor.readSampleData(inBuf, 0);
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.getSampleTime(), 0);
                            extractor.advance();
                        }
                    }
                }
                int outIdx = codec.dequeueOutputBuffer(info, 5000);
                if (outIdx >= 0) {
                    ByteBuffer outBuf = codec.getOutputBuffer(outIdx);
                    if (outBuf != null && info.size > 0) {
                        outBuf.position(info.offset);
                        outBuf.limit(info.offset + info.size);
                        outBuf.order(ByteOrder.LITTLE_ENDIAN);
                        int frames = info.size / (2 * Math.max(1, srcCh));
                        short[] mono = new short[frames];
                        for (int i = 0; i < frames; i++) {
                            if (srcCh == 1) {
                                mono[i] = outBuf.getShort();
                            } else {
                                int sum = 0;
                                for (int c = 0; c < srcCh; c++) sum += outBuf.getShort();
                                mono[i] = (short) (sum / srcCh);
                            }
                        }
                        while (srcFrac < frames && outLen < maxOut) {
                            int idx = (int) srcFrac;
                            if (outLen >= tmp.length) {
                                short[] grown = new short[Math.min(maxOut, tmp.length * 2)];
                                System.arraycopy(tmp, 0, grown, 0, outLen);
                                tmp = grown;
                            }
                            tmp[outLen++] = mono[idx];
                            srcFrac += resampleRatio;
                        }
                        srcFrac -= frames;
                    }
                    codec.releaseOutputBuffer(outIdx, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true;
                    }
                }
            }
            short[] result = new short[outLen];
            System.arraycopy(tmp, 0, result, 0, outLen);
            return result;
        } catch (Throwable ignored) {
            return null;
        } finally {
            try { if (codec != null) { codec.stop(); codec.release(); } } catch (Throwable ignored) {}
            try { if (extractor != null) extractor.release(); } catch (Throwable ignored) {}
        }
    }

    // ==================== SECRET LOCAL VC RECORDER ====================
    public static boolean isRecordingVc() {
        return recordingVc;
    }

    public static String startVcRecording(Context ctx) {
        synchronized (recLock) {
            if (recordingVc) return recFilePath;
            try {
                File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "DetorGram_Calls");
                if (!dir.exists() && !dir.mkdirs()) {
                    dir = new File(ctx.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "DetorGram_Calls");
                    dir.mkdirs();
                }
                String name = "DetorVC_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".wav";
                File out = new File(dir, name);
                recFile = new RandomAccessFile(out, "rw");
                recFile.write(new byte[44]);
                recFilePath = out.getAbsolutePath();
                recBytesWritten = 0;
                recInLen = 0;
                recordingVc = true;
                return recFilePath;
            } catch (Throwable t) {
                recFile = null;
                recordingVc = false;
                return null;
            }
        }
    }

    public static String stopVcRecording() {
        synchronized (recLock) {
            if (!recordingVc) return null;
            recordingVc = false;
            String saved = recFilePath;
            try {
                if (recFile != null) {
                    writeWavHeader(recFile, recBytesWritten, 48000, 1, 16);
                    recFile.close();
                }
            } catch (Throwable ignored) {}
            recFile = null;
            recBytesWritten = 0;
            return saved;
        }
    }

    private static void writeWavHeader(RandomAccessFile raf, long dataLen, int sr, int ch, int bits) throws Exception {
        long totalLen = dataLen + 36;
        long byteRate = (long) sr * ch * bits / 8;
        byte[] h = new byte[44];
        h[0]='R'; h[1]='I'; h[2]='F'; h[3]='F';
        h[4]=(byte)(totalLen & 0xff); h[5]=(byte)((totalLen >> 8) & 0xff); h[6]=(byte)((totalLen >> 16) & 0xff); h[7]=(byte)((totalLen >> 24) & 0xff);
        h[8]='W'; h[9]='A'; h[10]='V'; h[11]='E';
        h[12]='f'; h[13]='m'; h[14]='t'; h[15]=' ';
        h[16]=16; h[17]=0; h[18]=0; h[19]=0;
        h[20]=1; h[21]=0;
        h[22]=(byte)ch; h[23]=0;
        h[24]=(byte)(sr & 0xff); h[25]=(byte)((sr >> 8) & 0xff); h[26]=(byte)((sr >> 16) & 0xff); h[27]=(byte)((sr >> 24) & 0xff);
        h[28]=(byte)(byteRate & 0xff); h[29]=(byte)((byteRate >> 8) & 0xff); h[30]=(byte)((byteRate >> 16) & 0xff); h[31]=(byte)((byteRate >> 24) & 0xff);
        h[32]=(byte)(ch * bits / 8); h[33]=0;
        h[34]=(byte)bits; h[35]=0;
        h[36]='d'; h[37]='a'; h[38]='t'; h[39]='a';
        h[40]=(byte)(dataLen & 0xff); h[41]=(byte)((dataLen >> 8) & 0xff); h[42]=(byte)((dataLen >> 16) & 0xff); h[43]=(byte)((dataLen >> 24) & 0xff);
        raf.seek(0);
        raf.write(h);
    }

    private static void captureIncomingForRec(ByteBuffer buf, int sizeInBytes) {
        if (!recordingVc) return;
        int samples = Math.min(recInBuf.length, sizeInBytes / 2);
        for (int i = 0; i < samples; i++) {
            recInBuf[i] = (short) readSampleLE(buf, i * 2);
        }
        recInLen = samples;
    }

    private static void writeMixedRecChunk(ByteBuffer outBuf, int bytesRead) {
        if (!recordingVc) return;
        synchronized (recLock) {
            if (!recordingVc || recFile == null) return;
            try {
                int samples = bytesRead / 2;
                byte[] chunk = new byte[samples * 2];
                int inAvail = recInLen;
                for (int i = 0; i < samples; i++) {
                    int m = readSampleLE(outBuf, i * 2);
                    int r = (i < inAvail) ? recInBuf[i] : 0;
                    int mix = clamp16(m + r);
                    chunk[i * 2] = (byte) (mix & 0xFF);
                    chunk[i * 2 + 1] = (byte) ((mix >> 8) & 0xFF);
                }
                recFile.write(chunk);
                recBytesWritten += chunk.length;
            } catch (Throwable ignored) {}
        }
    }

    // ==================== 5-SECOND VOICE SELF-MONITOR TEST ====================
    public static boolean isSelfTestRunning() {
        return selfTestRunning;
    }

    public static void stopSelfTest() {
        selfTestRunning = false;
    }

    public static void startVoiceSelfTest(final Runnable onFinish) {
        if (selfTestRunning) {
            selfTestRunning = false;
            return;
        }
        syncConfig();
        selfTestRunning = true;
        new Thread(() -> {
            AudioRecord ar = null;
            AudioTrack at = null;
            try {
                int sr = 48000;
                int minIn = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
                int minOut = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
                int frameBytes = 960 * 2;
                ar = new AudioRecord(MediaRecorder.AudioSource.MIC, sr, AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT, Math.max(minIn * 2, frameBytes * 2));
                at = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build())
                        .setAudioFormat(new AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(sr)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build())
                        .setBufferSizeInBytes(Math.max(minOut, frameBytes * 2))
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .build();

                ByteBuffer buf = ByteBuffer.allocateDirect(frameBytes);
                buf.order(ByteOrder.LITTLE_ENDIAN);
                byte[] arr = new byte[frameBytes];

                ar.startRecording();
                at.play();

                long endTime = System.currentTimeMillis() + 5000L;
                while (selfTestRunning && System.currentTimeMillis() < endTime) {
                    int n = ar.read(arr, 0, frameBytes);
                    if (n > 0) {
                        buf.clear();
                        buf.put(arr, 0, n);
                        processOutgoingPcm(buf, n, sr, 1);
                        buf.position(0);
                        buf.get(arr, 0, n);
                        at.write(arr, 0, n);
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                selfTestRunning = false;
                try { if (ar != null) { ar.stop(); ar.release(); } } catch (Throwable ignored) {}
                try { if (at != null) { at.stop(); at.release(); } } catch (Throwable ignored) {}
                if (onFinish != null) AndroidUtilities.runOnUIThread(onFinish);
            }
        }, "DetorVoiceSelfTest").start();
    }

    // ==================== 1. DEVICE AUDIO MIXER ====================
    public static void mixDeviceAudio(ByteBuffer micBuf, ByteBuffer devBuf, int bytesRead) {
        ensureInit();
        if (micBuf == null || devBuf == null || bytesRead <= 1) return;

        int samples = bytesRead / 2;
        if (!useDeviceAudio) {
            for (int i = 0; i < samples; i++) {
                int off = i * 2;
                int m = readSampleLE(micBuf, off);
                int d = readSampleLE(devBuf, off);
                writeSampleLE(micBuf, off, clamp16(m + (d / 10)));
            }
            return;
        }

        float dGain = deviceAudioGain;
        boolean devOnly = deviceAudioOnly;
        for (int i = 0; i < samples; i++) {
            int off = i * 2;
            float d = readSampleLE(devBuf, off) / 32768.0f * dGain;
            float out = devOnly ? softLimit(d) : softLimit((readSampleLE(micBuf, off) / 32768.0f) + d);
            writeSampleLE(micBuf, off, (int) (out * 32767.0f));
        }
    }

    // ==================== 2. OUTGOING MIC DSP (VOICES + AMP/EQ + 1KHZ MIDS + GLITCH + SOUNDBOARD + REC) ====================
    public static void processOutgoingPcm(ByteBuffer buf, int bytesRead, int sampleRate, int channels) {
        ensureInit();
        if (buf == null || bytesRead <= 1) return;

        int preset = voicePreset;
        int gMode = glitchMode;
        float gain = micGain;
        boolean bass = bassBoost;
        boolean echo = echoEnabled;
        short[] sb = sbSamples;
        boolean playingSb = (sb != null && sbPos < sb.length);

        boolean ampOn = ampMasterOn;
        int aGain = ampOn ? ampGainSlider : 50;
        int aVol = ampOn ? ampVolumeSlider : 50;
        int aBass = ampOn ? ampBassSlider : 50;
        int aTreble = ampOn ? ampTrebleSlider : 50;
        int aEcho = ampOn ? ampEchoSlider : 0;
        int aMids = ampOn ? ampMidsDb : 0;

        boolean hasAmpDsp = ampOn && (aGain != 50 || aVol != 50 || aBass != 50 || aTreble != 50 || aEcho > 0 || aMids != 0);
        boolean needDsp = (preset != VOICE_OFF || gMode != GLITCH_OFF || Math.abs(gain - 1.0f) > 0.02f || bass || echo || playingSb || hasAmpDsp);
        if (!needDsp) {
            if (recordingVc) writeMixedRecChunk(buf, bytesRead);
            return;
        }

        int sr = sampleRate > 8000 ? sampleRate : 48000;
        if (aMids != 0 && (midLastSr != sr || midLastDb != aMids)) {
            recomputeMidsBiquad(sr, aMids);
        }

        // Precompute continuous amp/EQ factors
        // Gain slider: 0 -> 0.25x, 50 -> 1.0x, 100 -> 2.4x
        float preAmpGain = (aGain <= 50)
                ? (0.25f + (aGain / 50.0f) * 0.75f)
                : (1.0f + ((aGain - 50) / 50.0f) * 1.4f);
        // Volume slider: 0 -> 0.0x, 50 -> 1.0x, 100 -> 2.0x
        float outVolMult = (aVol / 50.0f);
        float totalGain = gain * preAmpGain * outVolMult;

        float bassAmt = (aBass - 50) / 50.0f;     // -1.0 .. +1.0
        float trebleAmt = (aTreble - 50) / 50.0f; // -1.0 .. +1.0
        float bassAlpha = Math.min(0.45f, 0.026f * (48000f / sr));
        float trebAlpha = Math.min(0.85f, 0.36f * (48000f / sr));
        float echoWet = (aEcho > 0) ? (0.08f + (aEcho / 100.0f) * 0.48f) : (echo ? 0.35f : 0f);
        float echoFb = (aEcho > 0) ? (0.14f + (aEcho / 100.0f) * 0.38f) : 0.32f;
        boolean doEcho = (echoWet > 0.001f) && preset != VOICE_STAGE && preset != VOICE_MONSTER;

        float mb0 = midB0, mb1 = midB1, mb2 = midB2, ma1 = midA1, ma2 = midA2;
        boolean doMids = (aMids != 0);

        int samples = bytesRead / 2;
        int ch = channels > 0 ? channels : 1;

        for (int i = 0; i < samples; i++) {
            int off = i * 2;
            float x = readSampleLE(buf, off) / 32768.0f;

            if (preset != VOICE_OFF) {
                x = applyVoicePreset(x, preset, sr);
            }

            // Continuous Bass EQ + Legacy Bass Boost switch
            if (bass || Math.abs(bassAmt) > 0.02f) {
                eqBassLp += bassAlpha * (x - eqBassLp);
                float bScale = (bass ? 0.65f : 0f) + (bassAmt > 0 ? bassAmt * 0.95f : bassAmt * 0.55f);
                x = x + eqBassLp * bScale;
            }

            // 1 kHz Mids Peaking Biquad EQ (-12 dB .. +12 dB)
            if (doMids) {
                float y = mb0 * x + midZ1;
                midZ1 = mb1 * x - ma1 * y + midZ2;
                midZ2 = mb2 * x - ma2 * y;
                x = y;
            }

            // Continuous Treble EQ
            if (Math.abs(trebleAmt) > 0.02f) {
                eqTrebleLp += trebAlpha * (x - eqTrebleLp);
                float highBand = x - eqTrebleLp;
                float tScale = (trebleAmt > 0) ? (trebleAmt * 1.15f) : (trebleAmt * 0.65f);
                x = x + highBand * tScale;
            }

            // Adjustable Echo
            if (doEcho) {
                int d1 = Math.min(ECHO_BUF_SIZE - 2, (int) (sr * 0.115f));
                float delayed = echoRing[(echoWriteIdx - d1) & ECHO_BUF_MASK];
                echoRing[echoWriteIdx] = softLimit(x + delayed * echoFb);
                echoWriteIdx = (echoWriteIdx + 1) & ECHO_BUF_MASK;
                x = x * (1.0f - echoWet * 0.35f) + delayed * echoWet;
            }

            if (gMode != GLITCH_OFF && (i % ch == 0)) {
                x = applyGlitch(x, gMode, sr);
            }

            if (Math.abs(totalGain - 1.0f) > 0.02f) {
                x = x * totalGain;
            }

            // Inject Soundboard clip
            if (playingSb && sbPos < sb.length) {
                float padSample = (sb[sbPos] / 32768.0f) * soundboardGain;
                if (i % ch == 0) sbPos++;
                x = soundboardMuteMic ? padSample : (x + padSample);
                if (sbPos >= sb.length) {
                    playingSb = false;
                    sbActiveSlot = -1;
                }
            }

            x = softLimit(x);
            writeSampleLE(buf, off, (int) (x * 32767.0f));
        }

        if (recordingVc) {
            writeMixedRecChunk(buf, bytesRead);
        }
    }

    // ==================== 3. INCOMING SPEAKER BOOST + RECORDER CAPTURE ====================
    public static void processIncomingPcm(ByteBuffer buf, int sizeInBytes) {
        ensureInit();
        if (buf == null || sizeInBytes <= 1) return;
        float gain = speakerGain;
        if (gain > 1.02f) {
            int samples = sizeInBytes / 2;
            for (int i = 0; i < samples; i++) {
                int off = i * 2;
                float x = readSampleLE(buf, off) / 32768.0f;
                writeSampleLE(buf, off, (int) (softLimit(x * gain) * 32767.0f));
            }
        }
        if (recordingVc) {
            captureIncomingForRec(buf, sizeInBytes);
        }
    }

    private static float applyVoicePreset(float x, int preset, int sr) {
        float hp = 0.85f * (hpStateOut + x - hpStateIn);
        hpStateIn = x;
        hpStateOut = hp;

        switch (preset) {
            case VOICE_GIRL: {
                float shifted = pitchShiftSample(x, 1.32f, sr);
                return shifted * 0.92f + hp * 0.12f;
            }
            case VOICE_DEEP_MALE: {
                float shifted = pitchShiftSample(x, 0.785f, sr);
                lpState += (0.028f * (48000f / sr)) * (shifted - lpState);
                return shifted * 0.88f + lpState * 0.55f + hp * 0.18f;
            }
            case VOICE_KID: {
                float shifted = pitchShiftSample(x, 1.515f, sr);
                return shifted * 0.94f + hp * 0.15f;
            }
            case VOICE_MONSTER: {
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
        float w1 = (float) (0.5 - 0.5 * Math.cos(2.0 * Math.PI * p1));
        pitchWriteIdx = (pitchWriteIdx + 1) & PITCH_BUF_MASK;
        return s1 * w1 + s2 * (1.0f - w1);
    }

    private static float readPitchInterp(double delaySamples) {
        double readPos = pitchWriteIdx - delaySamples;
        while (readPos < 0) readPos += PITCH_BUF_SIZE;
        int i0 = ((int) readPos) & PITCH_BUF_MASK;
        int i1 = (i0 + 1) & PITCH_BUF_MASK;
        float frac = (float) (readPos - Math.floor(readPos));
        return pitchRing[i0] * (1.0f - frac) + pitchRing[i1] * frac;
    }

    private static float applyGlitch(float x, int mode, int sr) {
        int intensity = glitchIntensity;
        glitchCounter++;
        if (mode == GLITCH_LAG) {
            if (glitchCounter >= glitchNextSwitch) {
                glitchCounter = 0;
                glitchDropped = !glitchDropped;
                int rand = fastRandInt();
                if (glitchDropped) {
                    glitchNextSwitch = (sr / 1000) * (35 + (intensity / 2) + (rand % Math.max(20, 80 + intensity)));
                } else {
                    glitchNextSwitch = (sr / 1000) * (55 + (rand % Math.max(80, 320 - intensity * 2)));
                }
            }
            glitchEnv += ((glitchDropped ? 0.0f : 1.0f) - glitchEnv) * 0.045f;
            return x * glitchEnv;
        } else if (mode == GLITCH_CHOPPER) {
            int halfPeriod = Math.max(sr / 40, (sr / 1000) * (110 - intensity));
            if (glitchCounter >= halfPeriod) {
                glitchCounter = 0;
                glitchDropped = !glitchDropped;
            }
            glitchEnv += ((glitchDropped ? 0.0f : 1.0f) - glitchEnv) * 0.12f;
            return x * glitchEnv;
        } else if (mode == GLITCH_FREEZE) {
            int grainLen = Math.min(FREEZE_BUF_SIZE, Math.max(256, sr / 45));
            if (glitchCounter >= glitchNextSwitch) {
                glitchCounter = 0;
                glitchDropped = !glitchDropped;
                freezeCapturing = !glitchDropped;
                freezeIdx = 0;
                int rand = fastRandInt();
                glitchNextSwitch = glitchDropped
                        ? (sr / 1000) * (90 + (rand % (70 + intensity)))
                        : (sr / 1000) * (70 + (rand % Math.max(60, 260 - intensity * 2)));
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
        return (short) ((buf.get(offset + 1) << 8) | (buf.get(offset) & 0xFF));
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
