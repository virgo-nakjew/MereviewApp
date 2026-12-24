package net.prototux.aare.launch;

import android.view.MotionEvent;
import android.view.Surface;

/** Privileged display host. Surface and complete MotionEvents cross the Binder boundary. */
interface ILaunchHost {
    int start(in Surface surface, int width, int height, int dpi, String packageName) = 1;
    boolean resize(in Surface surface, int width, int height, int dpi) = 2;
    void touch(long downTime, long eventTime, int action, float x, float y, int pointerId) = 3;
    void key(long eventTime, int action, int keyCode) = 4;
    void stop() = 5;
    oneway void motion(in MotionEvent event) = 6;
    boolean view(String uri, String packageName) = 7;
    boolean launch(String packageName) = 8;
    boolean isDisplayAlive() = 9;
    String getLastStartError() = 10;
    boolean setPhoneScreenPower(boolean screenOn) = 11;

    // Multi-session API: each split-screen slot owns an independent VirtualDisplay.
    int startSession(String sessionId, in Surface surface, int width, int height, int dpi, String packageName) = 12;
    boolean resizeSession(String sessionId, in Surface surface, int width, int height, int dpi) = 13;
    oneway void motionSession(String sessionId, in MotionEvent event) = 14;
    boolean launchSession(String sessionId, String packageName) = 15;
    boolean isSessionAlive(String sessionId) = 16;
    void stopSession(String sessionId) = 17;
    oneway void typeTextSession(String sessionId, String text) = 18;
    boolean setPackageAudioMuted(String packageName, boolean muted) = 19;
    int getImeTargetDisplayId() = 20;
    void destroy() = 16777114;
}
