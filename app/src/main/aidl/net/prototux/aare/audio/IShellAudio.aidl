package net.prototux.aare.audio;

import net.prototux.aare.audio.IShellMicListener;

/** The audio capture helper Shizuku runs with adb-level rights (ShellAudioService). */
interface IShellAudio {
    /**
     * Starts capturing everything the phone plays (which then stops playing on the phone).
     * Returns the read end of a pipe of 16-bit little-endian PCM, or null if capture failed.
     */
    ParcelFileDescriptor start(int sampleRate, int channels) = 1;

    void stop() = 2;

    /**
     * Android Auto's way, as the shell (which holds MODIFY_AUDIO_ROUTING): an audio policy that
     * takes only [usages] off the phone's speaker. One stream per [key], so music and navigation
     * voice can go to their own car channels. Returns a PCM pipe like start(), or null.
     */
    ParcelFileDescriptor startPolicy(int key, int sampleRate, int channels, in int[] usages) = 3;

    void stopPolicy(int key) = 4;

    /**
     * Feeds the car's microphone to voice recordings of other phone apps through an audio policy.
     * Only selected voice-recognition sources are redirected; calls and Mereview's own recording
     * are excluded. False means the system refused the policy and apps keep using the phone mic.
     */
    boolean startMicInjection(in ParcelFileDescriptor pcm, int sampleRate, int channels, IShellMicListener listener) = 5;

    /** Toggle injection while a qualifying phone app is recording. */
    void setMicInjecting(boolean on) = 6;

    void stopMicInjection() = 7;


    /** Shizuku's user-service teardown call. */
    void destroy() = 16777114;
}
