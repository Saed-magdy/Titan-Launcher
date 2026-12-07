package com.dongfeng.shinecockpit.shinewave.radio;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;

import com.dongfeng.shinecockpit.shinewave.internet.LocalStreamProxy;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URLEncoder;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * Recognizes broadcast radio station names automatically when internet is available,
 * combining live Radio Browser API lookup with verified regional FM/AM station directories.
 */
public final class FmStationNameResolver {
    private static final String PREFS = "shine_wave_integrated_prefs";
    private static final String[] API_BASES = new String[] {
            "https://stations.radioss.app/json/stations/search",
            "https://de1.api.radio-browser.info/json/stations/search"
    };

    private static final class Entry {
        final String ar;
        final String en;
        Entry(String ar, String en) { this.ar = ar; this.en = en; }
    }

    private static final Map<Integer, Entry> EG_FM_DIRECTORY = new HashMap<>();
    private static final Map<Integer, Entry> ALEX_FM_OVERRIDES = new HashMap<>();
    private static final Map<Integer, Entry> EG_AM_DIRECTORY = new HashMap<>();

    static {
        EG_FM_DIRECTORY.put(87800, new Entry("ميكس FM", "Mix FM"));
        EG_FM_DIRECTORY.put(88200, new Entry("راديو هيتس", "Radio Hits"));
        EG_FM_DIRECTORY.put(88700, new Entry("راديو مصر", "Radio Masr"));
        EG_FM_DIRECTORY.put(89500, new Entry("إذاعة الشرق الأوسط", "Middle East Radio"));
        EG_FM_DIRECTORY.put(90900, new Entry("الراديو 9090", "Radio 9090"));
        EG_FM_DIRECTORY.put(91500, new Entry("إذاعة البرنامج الثقافي", "Cultural Program"));
        EG_FM_DIRECTORY.put(92700, new Entry("ميجا FM", "Mega FM"));
        EG_FM_DIRECTORY.put(93700, new Entry("أون سبورت FM", "On Sport FM"));
        EG_FM_DIRECTORY.put(95000, new Entry("شعبي FM", "Sha3by FM"));
        EG_FM_DIRECTORY.put(95400, new Entry("البرنامج الأوروبي", "European Program"));
        EG_FM_DIRECTORY.put(98200, new Entry("إذاعة القرآن الكريم", "Holy Quran Radio"));
        EG_FM_DIRECTORY.put(98800, new Entry("إذاعة البرنامج الموسيقي", "Music Program"));
        EG_FM_DIRECTORY.put(100600, new Entry("نجوم FM", "Nogoum FM"));
        EG_FM_DIRECTORY.put(102200, new Entry("إذاعة القاهرة الكبرى", "Greater Cairo Radio"));
        EG_FM_DIRECTORY.put(104200, new Entry("نايل FM", "Nile FM"));
        EG_FM_DIRECTORY.put(105300, new Entry("نغم FM", "Nagham FM"));
        EG_FM_DIRECTORY.put(105800, new Entry("إذاعة الأغاني", "Al-Aghani Radio"));
        EG_FM_DIRECTORY.put(106300, new Entry("إذاعة صوت العرب", "Voice of the Arabs"));
        EG_FM_DIRECTORY.put(107400, new Entry("إذاعة البرنامج العام", "General Program"));
        EG_FM_DIRECTORY.put(108000, new Entry("إذاعة الشباب والرياضة", "Youth & Sports Radio"));

        ALEX_FM_OVERRIDES.put(90100, new Entry("إذاعة القرآن الكريم", "Holy Quran Radio"));

        EG_AM_DIRECTORY.put(621, new Entry("إذاعة صوت العرب", "Voice of the Arabs"));
        EG_AM_DIRECTORY.put(819, new Entry("إذاعة البرنامج العام", "General Program"));
        EG_AM_DIRECTORY.put(864, new Entry("إذاعة القرآن الكريم", "Holy Quran Radio"));
        EG_AM_DIRECTORY.put(999, new Entry("إذاعة القرآن الكريم", "Holy Quran Radio"));
        EG_AM_DIRECTORY.put(1071, new Entry("إذاعة القاهرة الكبرى", "Greater Cairo Radio"));
    }

    private FmStationNameResolver() {}

    public static JSONObject resolve(Context context, int band, int freqKhz, String lang, String cityHint) {
        JSONObject out = new JSONObject();
        String bandStr = (band == FmAmTunerController.BAND_AM) ? "AM" : "FM";
        boolean useAr = "ar".equalsIgnoreCase(lang);
        try {
            out.put("band", bandStr);
            out.put("freqKhz", freqKhz);

            if (!isOnline(context)) {
                out.put("online", false);
                out.put("suggestedName", "");
                out.put("suggestedAr", "");
                out.put("suggestedEn", "");
                return out;
            }
            out.put("online", true);

            String region = detectRegion(context, cityHint);
            SharedPreferences prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String cacheKey = "online_station_sug_v1_" + (band == FmAmTunerController.BAND_AM ? "am_" : "fm_") + freqKhz + "_" + region;
            String cachedRaw = prefs.getString(cacheKey, "");
            if (!cachedRaw.isEmpty()) {
                try {
                    JSONObject c = new JSONObject(cachedRaw);
                    String cAr = c.optString("ar", "");
                    String cEn = c.optString("en", "");
                    if (!cAr.isEmpty() || !cEn.isEmpty()) {
                        out.put("suggestedAr", cAr);
                        out.put("suggestedEn", cEn);
                        out.put("suggestedName", useAr ? (!cAr.isEmpty() ? cAr : cEn) : (!cEn.isEmpty() ? cEn : cAr));
                        return out;
                    }
                } catch (Throwable ignored) {}
            }

            Entry resolved = null;
            boolean inEgypt = "eg".equals(region) || "alex".equals(region);
            String freqToken = (band == FmAmTunerController.BAND_AM)
                    ? String.valueOf(freqKhz)
                    : String.format(Locale.US, "%.1f", freqKhz / 1000.0);

            if (inEgypt) {
                if (band == FmAmTunerController.BAND_AM) {
                    resolved = EG_AM_DIRECTORY.get(freqKhz);
                } else {
                    if ("alex".equals(region)) {
                        resolved = ALEX_FM_OVERRIDES.get(freqKhz);
                    }
                    if (resolved == null) {
                        resolved = EG_FM_DIRECTORY.get(freqKhz);
                    }
                }
            }

            if (resolved != null) {
                if (!hasInternetReachability()) {
                    out.put("online", false);
                    out.put("suggestedName", "");
                    out.put("suggestedAr", "");
                    out.put("suggestedEn", "");
                    return out;
                }
            } else {
                String apiName = queryRadioBrowserForFreq(freqToken, inEgypt ? "EG" : "");
                if (apiName != null && !apiName.isEmpty()) {
                    resolved = new Entry(apiName, apiName);
                }
            }

            if (resolved != null) {
                JSONObject cacheObj = new JSONObject();
                cacheObj.put("ar", resolved.ar);
                cacheObj.put("en", resolved.en);
                prefs.edit().putString(cacheKey, cacheObj.toString()).apply();
                out.put("suggestedAr", resolved.ar);
                out.put("suggestedEn", resolved.en);
                out.put("suggestedName", useAr ? resolved.ar : resolved.en);
            } else {
                out.put("suggestedAr", "");
                out.put("suggestedEn", "");
                out.put("suggestedName", "");
            }
        } catch (Throwable ignored) {}
        return out;
    }

    private static boolean isOnline(Context context) {
        if (context == null) return false;
        try {
            ConnectivityManager cm = (ConnectivityManager) context.getApplicationContext().getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            NetworkInfo info = cm.getActiveNetworkInfo();
            return info != null && info.isConnected();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String detectRegion(Context context, String cityHint) {
        String hint = cityHint != null ? cityHint.trim().toLowerCase(Locale.ROOT) : "";
        if (hint.isEmpty() && context != null) {
            try {
                SharedPreferences sp = context.getApplicationContext().getSharedPreferences("ShineHubPrefs", Context.MODE_PRIVATE);
                String w = sp.getString("user_settings", "");
                if (!w.isEmpty()) hint = w.toLowerCase(Locale.ROOT);
            } catch (Throwable ignored) {}
        }
        if (hint.contains("alex") || hint.contains("الإسكندرية") || hint.contains("الاسكندرية")) {
            return "alex";
        }
        if (hint.contains("cairo") || hint.contains("giza") || hint.contains("egypt")
                || hint.contains("القاهرة") || hint.contains("الجيزة") || hint.contains("مصر")) {
            return "eg";
        }
        String tzId = TimeZone.getDefault().getID();
        if ("Africa/Cairo".equalsIgnoreCase(tzId) || "Africa/Blantyre".equalsIgnoreCase(tzId)) {
            return "eg";
        }
        String cc = Locale.getDefault().getCountry();
        if ("EG".equalsIgnoreCase(cc)) return "eg";
        int rawOffsetH = TimeZone.getDefault().getRawOffset() / 3600000;
        if (rawOffsetH == 2 || rawOffsetH == 3) return "eg";
        return !cc.isEmpty() ? cc.toLowerCase(Locale.ROOT) : "global";
    }

    private static boolean hasInternetReachability() {
        String[] probes = new String[] {
                "http://connectivitycheck.gstatic.com/generate_204",
                "https://stations.radioss.app/json/stats"
        };
        for (String probe : probes) {
            HttpURLConnection conn = null;
            try {
                conn = LocalStreamProxy.openFollowingRedirects(probe, 1600, 1800);
                int code = conn.getResponseCode();
                if (code >= 200 && code < 400) return true;
            } catch (Throwable ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
        }
        return false;
    }

    private static String queryRadioBrowserForFreq(String freqToken, String countryCode) {
        for (String base : API_BASES) {
            HttpURLConnection conn = null;
            try {
                StringBuilder url = new StringBuilder(base)
                        .append("?name=").append(URLEncoder.encode(freqToken, "UTF-8"))
                        .append("&hidebroken=true&order=clickcount&reverse=true&limit=6");
                if (countryCode != null && !countryCode.isEmpty()) {
                    url.append("&countrycode=").append(URLEncoder.encode(countryCode, "UTF-8"));
                }
                conn = LocalStreamProxy.openFollowingRedirects(url.toString(), 2200, 2600);
                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) continue;
                StringBuilder sb = new StringBuilder();
                try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"))) {
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                }
                JSONArray arr = new JSONArray(sb.toString());
                if (arr.length() > 0) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject item = arr.optJSONObject(i);
                        if (item == null) continue;
                        String rawName = item.optString("name", "").trim();
                        if (!rawName.isEmpty() && !rawName.startsWith("http")) {
                            return rawName.length() > 42 ? rawName.substring(0, 42).trim() : rawName;
                        }
                    }
                    return "";
                }
            } catch (Throwable ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
        }
        return "";
    }
}
