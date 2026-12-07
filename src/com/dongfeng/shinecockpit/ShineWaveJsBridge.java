/*
 * Titan Cockpit Launcher
 * Created by Dr. Saed
 */
package com.dongfeng.shinecockpit;

import android.webkit.JavascriptInterface;

import com.dongfeng.shinecockpit.shinewave.core.AudioSourceType;

import org.json.JSONObject;

import java.lang.ref.WeakReference;

/**
 * Media & ShineWave audio portion of the WebView JavaScript bridge.
 * Extended by {@link CockpitJsBridge} so window.AndroidBridge exposes all
 * 88 methods with exact JS compatibility and zero strong Activity retention.
 */
public class ShineWaveJsBridge {
    private static final String SILENT_CSV = "0.000,0.000,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0";
    private volatile WeakReference<MainActivity> mHostRef = new WeakReference<MainActivity>(null);

    public final void setHost(MainActivity act) {
        mHostRef = new WeakReference<MainActivity>(act);
    }

    protected final MainActivity host() {
        MainActivity act = MainActivity.getActiveInstance();
        return act != null ? act : mHostRef.get();
    }

    @JavascriptInterface
    public String getAudioVisualizerData() {
        MainActivity h = host();
        if (h == null || h.isAvmActive()) return SILENT_CSV;
        return h.mAudioAnalyzer.getSpectrumCsv(h.mIsForeground);
    }

    @JavascriptInterface
    public boolean sendShineWaveCommand(final String cmd) {
        MainActivity h = host();
        if (h == null || h.mShineWave == null || cmd == null) return false;
        h.mShineWave.handleCommand(cmd);
        return true;
    }

    @JavascriptInterface
    public void requestShineWaveState() {
        MainActivity h = host();
        if (h != null) h.pushShineWaveState();
    }

    @JavascriptInterface
    public void cycleShineWaveRepeat() {
        MainActivity h = host();
        if (h != null && h.mShineWave != null) h.mShineWave.handleCommand("repeat_cycle");
    }

    @JavascriptInterface
    public void toggleShineWaveShuffle() {
        MainActivity h = host();
        if (h != null && h.mShineWave != null) h.mShineWave.handleCommand("shuffle_toggle");
    }

    @JavascriptInterface
    public void browseShineWaveLocal(final String folderPath, final String query, final boolean forceRescan) {
        final MainActivity h = host();
        if (h == null || h.mShineWave == null) return;
        AppExecutors.get().ioExecutor().execute(new Runnable() {
            @Override
            public void run() {
                JSONObject data = h.mShineWave.browseLocalMusic(folderPath, query, forceRescan);
                h.evalSwJsCallback("onShineWaveLocalData", data.toString());
            }
        });
    }

    @JavascriptInterface
    public void playShineWaveLocalTrack(final String folderPath, final String query, final String trackId) {
        MainActivity h = host();
        if (h != null && h.mShineWave != null) h.mShineWave.playLocalTrack(folderPath, query, trackId);
    }

    @JavascriptInterface
    public void resumeShineWaveQueue(final String source) {
        MainActivity h = host();
        if (h != null && h.mShineWave != null) h.mShineWave.selectSource(AudioSourceType.fromKey(source), true);
    }

    @JavascriptInterface
    public void requestShineWaveQueue() {
        MainActivity h = host();
        if (h == null || h.mShineWave == null) return;
        h.evalSwJsCallback("onShineWaveQueueData", h.mShineWave.getActiveQueueJson().toString());
    }

    @JavascriptInterface
    public void playShineWaveQueueIndex(final int index) {
        MainActivity h = host();
        if (h == null || h.mShineWave == null) return;
        h.mShineWave.playQueueIndex(index);
    }

    @JavascriptInterface
    public void getShineWaveRadioState() {
        final MainActivity h = host();
        if (h == null || h.mShineWave == null) return;
        AppExecutors.get().ioExecutor().execute(new Runnable() {
            @Override
            public void run() {
                JSONObject data = h.mShineWave.buildRadioDataJson();
                h.evalSwJsCallback("onShineWaveRadioData", data.toString());
            }
        });
    }

    @JavascriptInterface
    public void tuneShineWaveRadio(final String band, final int freqKhz) {
        MainActivity h = host();
        if (h == null || h.mShineWave == null) return;
        h.mShineWave.tuneCarRadio(band, freqKhz);
    }

    @JavascriptInterface
    public void selectShineWaveRadioBand(final String band) {
        MainActivity h = host();
        if (h == null || h.mShineWave == null) return;
        h.mShineWave.selectCarRadioBand(band);
    }

    @JavascriptInterface
    public void stepShineWaveRadio(final int deltaKhz) {
        MainActivity h = host();
        if (h == null || h.mShineWave == null) return;
        h.mShineWave.stepCarRadio(deltaKhz);
    }

    @JavascriptInterface
    public void seekShineWaveRadio(final boolean up) {
        MainActivity h = host();
        if (h != null && h.mShineWave != null) h.mShineWave.seekCarRadio(up);
    }

    @JavascriptInterface
    public void startShineWaveRadioAutoScan() {
        MainActivity h = host();
        if (h != null && h.mShineWave != null) h.mShineWave.startRadioAutoScan();
    }

    @JavascriptInterface
    public void enhanceShineWaveRadio() {
        MainActivity h = host();
        if (h != null && h.mShineWave != null) h.mShineWave.enhanceCarRadio();
    }

    @JavascriptInterface
    public void suggestShineWaveRadioName(final int freqKhz, final String lang, final String cityHint) {
        final MainActivity h = host();
        if (h == null || h.mShineWave == null) return;
        AppExecutors.get().networkExecutor().execute(new Runnable() {
            @Override
            public void run() {
                JSONObject data = h.mShineWave.suggestCarRadioStationName(freqKhz, lang, cityHint);
                h.evalSwJsCallback("onShineWaveRadioSuggestion", data.toString());
            }
        });
    }

    @JavascriptInterface
    public void saveShineWaveRadioFavorite(final int freqKhz, final String name) {
        MainActivity h = host();
        if (h == null || h.mShineWave == null) return;
        h.mShineWave.saveCarRadioFavorite(freqKhz, name);
        getShineWaveRadioState();
    }

    @JavascriptInterface
    public void toggleShineWaveRadioFav(final int freqKhz, final String name) {
        MainActivity h = host();
        if (h == null || h.mShineWave == null) return;
        h.mShineWave.toggleCarRadioFavorite(freqKhz, name);
        getShineWaveRadioState();
    }

    @JavascriptInterface
    public void playShineWaveDab(final String mediaId) {
        MainActivity h = host();
        if (h != null && h.mShineWave != null) h.mShineWave.playDabItem(mediaId);
    }

    @JavascriptInterface
    public void searchShineWaveInternetRadio(final String tab, final String query) {
        final MainActivity h = host();
        if (h == null || h.mShineWave == null) return;
        AppExecutors.get().networkExecutor().execute(new Runnable() {
            @Override
            public void run() {
                JSONObject data = h.mShineWave.queryInternetRadio(tab, query);
                h.evalSwJsCallback("onShineWaveInternetData", data.toString());
            }
        });
    }

    @JavascriptInterface
    public void playShineWaveInternetStation(final String uuid, final String name, final String url, final String country) {
        MainActivity h = host();
        if (h != null && h.mShineWave != null) h.mShineWave.playInternetStation(uuid, name, url, country);
    }

    @JavascriptInterface
    public void toggleShineWaveInternetFav(final String uuid, final String name, final String url,
                                           final String country, final String tab, final String query) {
        MainActivity h = host();
        if (h == null || h.mShineWave == null) return;
        h.mShineWave.toggleInternetFavorite(uuid, name, url, country);
        searchShineWaveInternetRadio(tab, query);
    }

    @JavascriptInterface
    public void addShineWaveCustomStation(final String name, final String url) {
        MainActivity h = host();
        if (h == null || h.mShineWave == null) return;
        h.mShineWave.addCustomInternetStation(name, url);
        searchShineWaveInternetRadio("custom", "");
    }

    @JavascriptInterface
    public void getShineWaveExternalApps() {
        final MainActivity h = host();
        if (h == null || h.mShineWave == null) return;
        AppExecutors.get().ioExecutor().execute(new Runnable() {
            @Override
            public void run() {
                JSONObject data = h.mShineWave.getExternalMediaAppsJson();
                h.evalSwJsCallback("onShineWaveAppsData", data.toString());
            }
        });
    }

    @JavascriptInterface
    public void selectShineWaveExternalApp(final String pkg, final String label, final boolean launchNow) {
        MainActivity h = host();
        if (h == null || h.mShineWave == null) return;
        h.mShineWave.selectExternalMediaApp(pkg, label, launchNow);
        getShineWaveExternalApps();
    }

    @JavascriptInterface
    public void controlMedia(final String cmd) {
        MainActivity h = host();
        if (h != null && h.mShineWave != null) h.mShineWave.handleCommand(cmd);
    }

    @JavascriptInterface
    public void seekMediaTo(final long targetSec) {
        MainActivity h = host();
        if (h != null && h.mShineWave != null) h.mShineWave.seekToSec(targetSec);
    }

    @JavascriptInterface
    public void seekMediaBy(final long deltaSec) {
        MainActivity h = host();
        if (h != null && h.mShineWave != null) h.mShineWave.seekBySec(deltaSec);
    }
}
