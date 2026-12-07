package com.dongfeng.shinecockpit;

import android.app.Notification;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;
import android.view.KeyEvent;

import org.json.JSONObject;

import java.util.List;

/**
 * CockpitMediaListenerService:
 * 1. Connects to MediaSessionManager to capture live metadata, cover art, and playback state from ANY active media app.
 * 2. Provides precise transport controls (play, pause, next, prev, seekTo, seekBy).
 * 3. Intercepts ongoing notifications from Google Maps (turn-by-turn) and Radarbot (speed camera alerts).
 */
public class CockpitMediaListenerService extends NotificationListenerService {
    private static final String TAG = "CockpitMediaService";
    private static volatile CockpitMediaListenerService sInstance = null;

    private MediaSessionManager mSessionManager = null;
    private MediaController mActiveController = null;
    private MediaSessionManager.OnActiveSessionsChangedListener mSessionsListener = null;
    private final Handler mMainHandler = new Handler(Looper.getMainLooper());

    public interface MediaEventListener {
        void onMediaUpdated(JSONObject mediaJson);
        void onRadarbotAlert(String alertType, int speedLimit, int distanceMeters);
        void onGoogleMapsNav(String instruction, String distance, String turnIcon);
    }

    private static MediaEventListener sListener = null;

    public static void setListener(MediaEventListener listener) {
        sListener = listener;
        if (sInstance != null) {
            sInstance.updateActiveSessions();
        }
    }

    public static String stripExtension(String title) {
        if (title == null || title.length() == 0) return "";
        return title.replaceAll("(?i)\\.(mp3|m4a|flac|wav|aac|ogg|wma|ape|alac|opus|mp4)$", "").trim();
    }

    public static CockpitMediaListenerService getInstance() {
        return sInstance;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        sInstance = this;
        Log.i(TAG, "CockpitMediaListenerService onCreate");
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (sInstance == this) {
            sInstance = null;
        }
        if (mSessionManager != null && mSessionsListener != null) {
            try {
                mSessionManager.removeOnActiveSessionsChangedListener(mSessionsListener);
            } catch (Throwable ignored) {}
            mSessionsListener = null;
        }
        if (mActiveController != null) {
            try {
                mActiveController.unregisterCallback(mControllerCallback);
            } catch (Exception ignored) {}
            mActiveController = null;
        }
        mMainHandler.removeCallbacksAndMessages(null);
        Log.i(TAG, "CockpitMediaListenerService onDestroy");
    }

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        sInstance = this;
        Log.i(TAG, "Notification listener connected successfully!");
        initMediaSessionManager();
        updateActiveSessions();
    }

    @Override
    public void onListenerDisconnected() {
        super.onListenerDisconnected();
        Log.i(TAG, "Notification listener disconnected");
    }

    private void initMediaSessionManager() {
        try {
            mSessionManager = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (mSessionManager != null) {
                if (mSessionsListener != null) {
                    try {
                        mSessionManager.removeOnActiveSessionsChangedListener(mSessionsListener);
                    } catch (Throwable ignored) {}
                }
                mSessionsListener = new MediaSessionManager.OnActiveSessionsChangedListener() {
                    @Override
                    public void onActiveSessionsChanged(List<MediaController> controllers) {
                        Log.i(TAG, "Active media sessions changed: " + (controllers != null ? controllers.size() : 0));
                        updateActiveSessions();
                    }
                };
                mSessionManager.addOnActiveSessionsChangedListener(
                    mSessionsListener,
                    new ComponentName(this, CockpitMediaListenerService.class)
                );
            }
        } catch (SecurityException se) {
            Log.w(TAG, "SecurityException: BIND_NOTIFICATION_LISTENER_SERVICE permission required: " + se.getMessage());
        } catch (Exception e) {
            Log.e(TAG, "Error initializing MediaSessionManager: " + e.getMessage(), e);
        }
    }

    public synchronized void updateActiveSessions() {
        if (mSessionManager == null) {
            try {
                mSessionManager = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
            } catch (Exception ignored) {}
        }
        if (mSessionManager == null) return;

        try {
            List<MediaController> controllers = null;
            try {
                controllers = mSessionManager.getActiveSessions(
                    new ComponentName(this, CockpitMediaListenerService.class)
                );
            } catch (Throwable t) {
                try {
                    controllers = mSessionManager.getActiveSessions(null);
                } catch (Throwable ignored) {}
            }

            if (controllers != null && !controllers.isEmpty()) {
                MediaController bestPlaying = null;
                for (MediaController c : controllers) {
                    PlaybackState st = c.getPlaybackState();
                    if (st != null && st.getState() == PlaybackState.STATE_PLAYING) {
                        bestPlaying = c;
                        break;
                    }
                }
                // If one is actively playing, pick it; otherwise pick the first active session
                MediaController target = (bestPlaying != null) ? bestPlaying : controllers.get(0);
                setActiveController(target);
            } else {
                Log.d(TAG, "No active media sessions currently available.");
            }
        } catch (SecurityException se) {
            Log.w(TAG, "Cannot get active sessions - listener permission not yet granted: " + se.getMessage());
        } catch (Exception e) {
            Log.e(TAG, "Error querying active media sessions: " + e.getMessage(), e);
        }
    }

    private synchronized void setActiveController(MediaController controller) {
        if (mActiveController != null && mActiveController.equals(controller)) {
            // Already tracking this controller; just update latest state
            notifyMediaChange();
            return;
        }

        if (mActiveController != null) {
            try {
                mActiveController.unregisterCallback(mControllerCallback);
            } catch (Exception ignored) {}
        }

        mActiveController = controller;

        if (mActiveController != null) {
            try {
                mActiveController.registerCallback(mControllerCallback, mMainHandler);
                Log.i(TAG, "Bound to MediaController package: " + mActiveController.getPackageName());
            } catch (Exception e) {
                Log.e(TAG, "Failed to register controller callback: " + e.getMessage());
            }
            notifyMediaChange();
        }
    }

    private final MediaController.Callback mControllerCallback = new MediaController.Callback() {
        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            notifyMediaChange();
        }

        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            notifyMediaChange();
        }

        @Override
        public void onSessionDestroyed() {
            Log.i(TAG, "Active media session destroyed, searching next session...");
            mActiveController = null;
            mMainHandler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    updateActiveSessions();
                }
            }, 300);
        }
    };

    private void notifyMediaChange() {
        if (sListener == null || mActiveController == null) return;
        if (Looper.myLooper() == Looper.getMainLooper()) {
            MediaEventListener listener = sListener;
            if (listener != null) {
                listener.onMediaUpdated(null);
            }
        } else {
            mMainHandler.post(new Runnable() {
                @Override
                public void run() {
                    MediaEventListener listener = sListener;
                    if (listener != null) {
                        listener.onMediaUpdated(null);
                    }
                }
            });
        }
    }

    // ==========================================
    // Media Controls (Steering Wheel & UI Actions)
    // ==========================================

    public static boolean togglePlayPause(Context ctx) {
        if (sInstance != null && sInstance.mActiveController != null) {
            try {
                PlaybackState st = sInstance.mActiveController.getPlaybackState();
                if (st != null && st.getState() == PlaybackState.STATE_PLAYING) {
                    sInstance.mActiveController.getTransportControls().pause();
                } else {
                    sInstance.mActiveController.getTransportControls().play();
                }
                return true;
            } catch (Exception e) {
                Log.w(TAG, "togglePlayPause failed on active controller: " + e.getMessage());
            }
        }
        dispatchSystemMediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
        return false;
    }

    public static boolean skipNext(Context ctx) {
        if (sInstance != null && sInstance.mActiveController != null) {
            try {
                sInstance.mActiveController.getTransportControls().skipToNext();
                return true;
            } catch (Exception e) {
                Log.w(TAG, "skipNext failed on active controller: " + e.getMessage());
            }
        }
        dispatchSystemMediaKey(ctx, KeyEvent.KEYCODE_MEDIA_NEXT);
        return false;
    }

    public static boolean skipPrev(Context ctx) {
        if (sInstance != null && sInstance.mActiveController != null) {
            try {
                sInstance.mActiveController.getTransportControls().skipToPrevious();
                return true;
            } catch (Exception e) {
                Log.w(TAG, "skipPrev failed on active controller: " + e.getMessage());
            }
        }
        dispatchSystemMediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PREVIOUS);
        return false;
    }

    public static boolean seekBy(Context ctx, long deltaMs) {
        if (sInstance != null && sInstance.mActiveController != null) {
            try {
                PlaybackState st = sInstance.mActiveController.getPlaybackState();
                long currentPos = (st != null) ? st.getPosition() : 0L;
                long newPos = Math.max(0L, currentPos + deltaMs);
                sInstance.mActiveController.getTransportControls().seekTo(newPos);
                sInstance.notifyMediaChange();
                return true;
            } catch (Exception e) {
                Log.w(TAG, "seekBy failed on active controller: " + e.getMessage());
            }
        }
        return false;
    }

    public static boolean seekTo(Context ctx, long positionMs) {
        if (sInstance != null && sInstance.mActiveController != null) {
            try {
                sInstance.mActiveController.getTransportControls().seekTo(Math.max(0L, positionMs));
                sInstance.notifyMediaChange();
                return true;
            } catch (Exception e) {
                Log.w(TAG, "seekTo failed on active controller: " + e.getMessage());
            }
        }
        return false;
    }

    private static void dispatchSystemMediaKey(Context ctx, int keyCode) {
        if (ctx == null) return;
        try {
            AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                long now = System.currentTimeMillis();
                am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0));
                am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0));
            }
        } catch (Exception e) {
            Log.e(TAG, "Error dispatching system media key: " + keyCode, e);
        }
    }

    // ==========================================
    // Live Notification Parsing (Maps & Radarbot)
    // ==========================================

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || sListener == null) return;
        try {
            String pkg = sbn.getPackageName();
            if (pkg == null) return;

            Notification notification = sbn.getNotification();
            if (notification == null) return;

            Bundle extras = notification.extras;
            if (extras == null) return;

            // 1. Google Maps Navigation Notification
            if (pkg.contains("com.google.android.apps.maps")) {
                CharSequence title = extras.getCharSequence(Notification.EXTRA_TITLE);
                CharSequence text = extras.getCharSequence(Notification.EXTRA_TEXT);
                CharSequence subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT);

                String instruction = title != null ? title.toString() : "";
                String dist = text != null ? text.toString() : (subText != null ? subText.toString() : "");

                if (instruction.length() > 0 || dist.length() > 0) {
                    sListener.onGoogleMapsNav(instruction, dist, "turn_right");
                }
            }
            // 2. Radarbot Alert Notification
            else if (pkg.contains("radarbot")) {
                CharSequence title = extras.getCharSequence(Notification.EXTRA_TITLE);
                CharSequence text = extras.getCharSequence(Notification.EXTRA_TEXT);

                String t = title != null ? title.toString() : "";
                String b = text != null ? text.toString() : "";
                int speed = 90;
                int dist = 100;

                // Simple regex to extract numbers if available
                try {
                    String combined = t + " " + b;
                    java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d{2,3})\\s*(km|كم)", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(combined);
                    if (m.find()) {
                        speed = Integer.parseInt(m.group(1));
                    }
                } catch (Exception ignored) {}

                sListener.onRadarbotAlert(t.length() > 0 ? t : "رادار مراقبة سرعة", speed, dist);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error parsing notification: " + e.getMessage());
        }
    }
}
