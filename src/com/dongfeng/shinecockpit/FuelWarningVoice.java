package com.dongfeng.shinecockpit;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Log;

import java.util.Locale;

/**
 * Speaks the low-fuel warning out loud, using the head unit's own text-to-speech voice.
 *
 * In plain words:
 * - The message is spoken once, in the launcher's language (Arabic, English or Russian).
 * - Music gets quieter while it speaks (like map directions), then comes back.
 * - If the head unit has no voice for that language, a short chime plays instead,
 *   so the driver still hears something. An English voice never reads Arabic text.
 * - The voice is prepared only the first time it is needed, so starting the launcher
 *   is not slowed down.
 */
final class FuelWarningVoice {

    private static final String TAG = "FuelWarningVoice";
    private static final String UTTERANCE_ID = "titan_low_fuel";

    /** Told whether the words were spoken or only the chime played (used by the "Try" button). */
    interface ResultListener {
        void onResult(boolean spoken);
    }

    private final Context mContext;
    private final AudioManager mAudio;
    private final Handler mMain = new Handler(Looper.getMainLooper());

    private TextToSpeech mTts;
    private boolean mTtsReady = false;
    private boolean mTtsFailed = false;
    private AudioFocusRequest mFocusRequest;
    private boolean mToneErrorLogged = false;

    // A message waiting for the voice engine to finish starting.
    private String mPendingText;
    private String mPendingLang;
    private ResultListener mPendingListener;

    private final Runnable mFocusTimeout = new Runnable() {
        @Override
        public void run() {
            releaseFocus();
        }
    };

    private final AudioManager.OnAudioFocusChangeListener mFocusListener =
            new AudioManager.OnAudioFocusChangeListener() {
                @Override
                public void onAudioFocusChange(int focusChange) { /* nothing to do */ }
            };

    FuelWarningVoice(Context context) {
        mContext = context.getApplicationContext();
        mAudio = (AudioManager) mContext.getSystemService(Context.AUDIO_SERVICE);
    }

    /** Speak the text in the given language ("ar", "en" or "ru"), or play a chime if there is no voice. */
    void speak(final String text, final String lang, final ResultListener listener) {
        mMain.post(new Runnable() {
            @Override
            public void run() {
                if (mTtsFailed) {
                    chime(listener);
                    return;
                }
                if (mTts == null || !mTtsReady) {
                    mPendingText = text;
                    mPendingLang = lang;
                    mPendingListener = listener;
                    if (mTts == null) startEngine();
                    return;
                }
                speakNow(text, lang, listener);
            }
        });
    }

    private void startEngine() {
        try {
            mTts = new TextToSpeech(mContext, new TextToSpeech.OnInitListener() {
                @Override
                public void onInit(final int status) {
                    mMain.post(new Runnable() {
                        @Override
                        public void run() {
                            if (status == TextToSpeech.SUCCESS) {
                                mTtsReady = true;
                                setupEngine();
                            } else {
                                Log.w(TAG, "No text-to-speech engine on this head unit (status " + status + ")");
                                mTtsFailed = true;
                            }
                            if (mPendingText != null) {
                                String t = mPendingText, l = mPendingLang;
                                ResultListener r = mPendingListener;
                                mPendingText = null;
                                mPendingLang = null;
                                mPendingListener = null;
                                if (mTtsReady) speakNow(t, l, r);
                                else chime(r);
                            }
                        }
                    });
                }
            });
        } catch (Exception e) {
            Log.w(TAG, "Could not start text-to-speech", e);
            mTtsFailed = true;
            ResultListener r = mPendingListener;
            mPendingText = null;
            mPendingListener = null;
            chime(r);
        }
    }

    private void setupEngine() {
        try {
            mTts.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build());
            mTts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) {}
                @Override public void onDone(String id) { releaseFocus(); }
                @Override @SuppressWarnings("deprecation") public void onError(String id) { releaseFocus(); }
                @Override public void onError(String id, int errorCode) { releaseFocus(); }
            });
        } catch (Exception e) {
            Log.w(TAG, "Text-to-speech setup problem", e);
        }
    }

    private void speakNow(String text, String lang, ResultListener listener) {
        Locale locale = "ar".equals(lang) ? new Locale("ar")
                : "ru".equals(lang) ? new Locale("ru") : Locale.US;
        int res;
        try {
            res = mTts.setLanguage(locale);
        } catch (Exception e) {
            res = TextToSpeech.LANG_NOT_SUPPORTED;
        }
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            Log.w(TAG, "No " + locale + " voice on this head unit; playing a chime instead");
            chime(listener);
            return;
        }
        requestFocus();
        mMain.removeCallbacks(mFocusTimeout);
        mMain.postDelayed(mFocusTimeout, 8000L);
        Bundle params = new Bundle();
        params.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f);
        int ok = mTts.speak(text, TextToSpeech.QUEUE_FLUSH, params, UTTERANCE_ID);
        if (ok != TextToSpeech.SUCCESS) {
            mMain.removeCallbacks(mFocusTimeout);
            releaseFocus();
            chime(listener);
            return;
        }
        if (listener != null) listener.onResult(true);
    }

    /** Short crisp beep for speed alert (does NOT duck music). */
    void playBeep() {
        mMain.post(new Runnable() {
            @Override
            public void run() {
                playToneBuffer(940, 180, 0, 0);
            }
        });
    }

    /** Just the two short beeps (used by the speed alert when its Voice switch is off). */
    void chimeOnly() {
        mMain.post(new Runnable() {
            @Override
            public void run() {
                chime(null);
            }
        });
    }

    /** Two short beeps, used when no voice is available. */
    private void chime(ResultListener listener) {
        try {
            requestFocus();
            playToneBuffer(720, 130, 990, 230);
            mMain.postDelayed(new Runnable() {
                @Override
                public void run() {
                    releaseFocus();
                }
            }, 900);
        } catch (Exception e) {
            if (!mToneErrorLogged) {
                mToneErrorLogged = true;
                Log.w(TAG, "Could not play the chime", e);
            }
            releaseFocus();
        }
        if (listener != null) listener.onResult(false);
    }

    /**
     * Plays launcher-generated tones (one or two sine bursts) through an
     * AudioTrack. This does not depend on ToneGenerator or any external
     * engine, which are silent on some head-unit firmware.
     */
    private void playToneBuffer(int freq1, int dur1Ms, int freq2, int dur2Ms) {
        try {
            final int sampleRate = 22050;
            final int gapMs = 80;
            int totalMs = dur1Ms + (freq2 > 0 ? gapMs + dur2Ms : 0);
            int samples = Math.max(1, sampleRate * totalMs / 1000);
            short[] buf = new short[samples];
            fillTone(buf, sampleRate, 0, dur1Ms, freq1);
            if (freq2 > 0) {
                fillTone(buf, sampleRate, dur1Ms + gapMs, dur2Ms, freq2);
            }
            AudioTrack track;
            if (Build.VERSION.SDK_INT >= 26) {
                track = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build())
                        .setAudioFormat(new AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(sampleRate)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build())
                        .setBufferSizeInBytes(buf.length * 2)
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .build();
            } else {
                track = new AudioTrack(AudioManager.STREAM_MUSIC, sampleRate,
                        AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
                        buf.length * 2, AudioTrack.MODE_STATIC);
            }
            track.write(buf, 0, buf.length);
            track.setVolume(1.0f);
            track.play();
            final AudioTrack playing = track;
            mMain.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try { playing.release(); } catch (Exception ignored) {}
                }
            }, totalMs + 200L);
        } catch (Exception e) {
            if (!mToneErrorLogged) {
                mToneErrorLogged = true;
                Log.w(TAG, "Could not play generated tone", e);
            }
        }
    }

    private static void fillTone(short[] buf, int sampleRate, int startMs, int durMs, int freq) {
        int start = sampleRate * startMs / 1000;
        int len = Math.max(1, sampleRate * durMs / 1000);
        int ramp = Math.max(1, sampleRate * 6 / 1000);
        for (int i = 0; i < len; i++) {
            int idx = start + i;
            if (idx < 0 || idx >= buf.length) break;
            double env = 1.0;
            if (i < ramp) env = i / (double) ramp;
            else if (i > len - ramp) env = Math.max(0.0, (len - i) / (double) ramp);
            double v = Math.sin(2.0 * Math.PI * freq * i / (double) sampleRate) * env;
            buf[idx] = (short) Math.max(-32767, Math.min(32767, (int) (v * 28000.0)));
        }
    }

    @SuppressWarnings("deprecation")
    private void requestFocus() {
        try {
            if (mAudio == null) return;
            if (Build.VERSION.SDK_INT >= 26) {
                if (mFocusRequest == null) {
                    AudioAttributes attrs = new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build();
                    mFocusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                            .setAudioAttributes(attrs)
                            .setWillPauseWhenDucked(false)
                            .setOnAudioFocusChangeListener(mFocusListener)
                            .build();
                }
                mAudio.requestAudioFocus(mFocusRequest);
            } else {
                mAudio.requestAudioFocus(mFocusListener, AudioManager.STREAM_MUSIC,
                        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK);
            }
        } catch (Exception ignored) {}
    }

    @SuppressWarnings("deprecation")
    private void releaseFocus() {
        mMain.removeCallbacks(mFocusTimeout);
        try {
            if (mAudio == null) return;
            if (Build.VERSION.SDK_INT >= 26 && mFocusRequest != null) {
                mAudio.abandonAudioFocusRequest(mFocusRequest);
            } else {
                mAudio.abandonAudioFocus(mFocusListener);
            }
        } catch (Exception ignored) {}
    }

    void shutdown() {
        try {
            if (mTts != null) {
                mTts.stop();
                mTts.shutdown();
            }
        } catch (Exception ignored) {}
        mTts = null;
        mTtsReady = false;
        releaseFocus();
    }
}
