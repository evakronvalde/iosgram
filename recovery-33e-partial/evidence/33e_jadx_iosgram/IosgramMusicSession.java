package org.telegram.ui.iosgram;

import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import java.util.ArrayList;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramMusicSession {
    private static final Runnable SLEEP_RUNNABLE = null;
    private static boolean pauseAtEndOfTrack;
    private static long sleepDeadlineMs;

    static {
        SLEEP_RUNNABLE = new IosgramMusicSession$$ExternalSyntheticLambda1();
    }

    static /* synthetic */ void lambda$static$0() {
        sleepDeadlineMs = 0;
        pauseAtEndOfTrack = false;
        MediaController r0 = MediaController.getInstance();     // Catch: Throwable -> L11
        MessageObject r1 = r0.getPlayingMessageObject();     // Catch: Throwable -> L11
        if (r1 != null) goto L6;
        return;
    L6:
        if (r1.isMusic() == true) goto L8;
        return;
    L8:
        if (r0.isMessagePaused() == true) goto L16;
        r0.iosgramFadeOutAndPause(r1, 2500);     // Catch: Throwable -> L11
        return;
    L16:
        return;
    }

    private IosgramMusicSession() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("iosgram_music", 0);
    }

    public static boolean isSleepTimerActive() {
        if (pauseAtEndOfTrack == false) goto L5;
        return true;
    L5:
        if (sleepDeadlineMs > System.currentTimeMillis()) goto L10;
        return false;
    L10:
        return true;
    }

    public static String sleepTimerLabel() {
        if (pauseAtEndOfTrack == true) goto L5;
        long r0 = sleepDeadlineMs - System.currentTimeMillis();
        if (r0 > 0) goto L11;
        return IosgramConfig.t("Таймер сна", "Sleep Timer");
    L11:
        return IosgramConfig.t("Таймер сна: ", "Sleep Timer: ") + Math.max(1, (int) Math.ceil(r0 / 60000.0d)) + " " + IosgramConfig.t("мин", "min");
    L5:
        return IosgramConfig.t("Таймер сна: до конца песни", "Sleep Timer: End of Song");
    }

    public static void setSleepTimerMinutes(int r5) {
        Runnable r0 = SLEEP_RUNNABLE;
        AndroidUtilities.cancelRunOnUIThread(r0);
        pauseAtEndOfTrack = false;
        if (r5 > 0) goto L6;
        sleepDeadlineMs = 0;
        return;
    L6:
        long r1 = ((long) r5) * 60000;
        sleepDeadlineMs = System.currentTimeMillis() + r1;
        AndroidUtilities.runOnUIThread(r0, r1);
    }

    public static void setPauseAtEndOfTrack(boolean r2) {
        AndroidUtilities.cancelRunOnUIThread(SLEEP_RUNNABLE);
        sleepDeadlineMs = 0;
        pauseAtEndOfTrack = r2;
    }

    public static void onTrackChanged() {
        if (pauseAtEndOfTrack == false) goto L6;
        pauseAtEndOfTrack = false;
        AndroidUtilities.runOnUIThread(SLEEP_RUNNABLE, 120);
        return;
    }

    public static void showSleepTimerDialog(Context r5, final Runnable r6) {
        if (r5 != null) goto L4;
        return;
    L4:
        new AlertDialog.Builder(r5).setTitle(sleepTimerLabel()).setItems(new CharSequence[]{IosgramConfig.t("Выключить", "Off"), "15 " + IosgramConfig.t("минут", "minutes"), "30 " + IosgramConfig.t("минут", "minutes"), "45 " + IosgramConfig.t("минут", "minutes"), "60 " + IosgramConfig.t("минут", "minutes"), IosgramConfig.t("До конца текущей песни", "End of Current Song")}, new IosgramMusicSession$$ExternalSyntheticLambda2(r6)).show();
    }

    static /* synthetic */ void lambda$showSleepTimerDialog$1(Runnable r1, DialogInterface r2, int r3) {
        if (r3 != 0) goto L4;
        setSleepTimerMinutes(0);
    L19:
        if (r1 == null) goto L22;
        r1.run();
        return;
    L22:
        return;
    L4:
        if (r3 != 1) goto L6;
        setSleepTimerMinutes(15);
        goto L19
    L6:
        if (r3 != 2) goto L8;
        setSleepTimerMinutes(30);
        goto L19
    L8:
        if (r3 != 3) goto L10;
        setSleepTimerMinutes(45);
        goto L19
    L10:
        if (r3 != 4) goto L12;
        setSleepTimerMinutes(60);
        goto L19
    L12:
        if (r3 != 5) goto L19;
        setPauseAtEndOfTrack(true);
        goto L19
    }

    public static void saveProgress(MessageObject r5) {
        if (r5 != null) goto L4;
        return;
    L4:
        if (r5.isMusic() == false) goto L12;
        TLRPC.Document r0 = r5.getDocument();
        if (r0 != null) goto L8;
        return;
    L8:
        if (r0.id == 0) goto L14;
        prefs().edit().putInt("last_acc", r5.currentAccount).putLong("last_doc_" + r5.currentAccount, r0.id).putFloat("last_prog_" + r5.currentAccount, r5.audioProgress).apply();
        return;
    L14:
        return;
    }

    public static IosgramMusicLibrary.Track getSavedTrack(int r4) {
        long r0 = prefs().getLong("last_doc_" + r4, 0);
        if (r0 != 0) goto L7;
        return null;
    L7:
        return IosgramMusicLibrary.get(r4).track(r0);
    }

    public static float getSavedProgress(int r3) {
        return Math.max(0.0f, Math.min(0.99f, prefs().getFloat("last_prog_" + r3, 0.0f)));
    }

    public static boolean resumeSavedTrack(int r4) {
        IosgramMusicLibrary.Track r0 = getSavedTrack(r4);
        if (r0 == null) goto L5;
        final MessageObject r1 = r0.mo();
    L7:
        if (r0 == null) goto L19;
        if (r1 == null) goto L19;
        final float r2 = getSavedProgress(r4);
        ArrayList<MessageObject> r5 = IosgramMusicLibrary.messages(IosgramMusicLibrary.get(r4).songs());
        if (r5.isEmpty() == false) goto L12;
        r5.add(r1);
    L12:
        r1.audioProgress = r2;
        if (MediaController.getInstance().iosgramSetPlaylist(r5, r1) == false) goto L19;
        if (r2 <= 0.01f) goto L20;
        AndroidUtilities.runOnUIThread(new IosgramMusicSession$$ExternalSyntheticLambda0(r1, r2), 250);
        return true;
    L20:
        return true;
    L19:
        return false;
    L5:
        r1 = null;
        goto L7
    }

    static /* synthetic */ void lambda$resumeSavedTrack$2(MessageObject r1, float r2) {
        MediaController.getInstance().seekToProgress(r1, r2);
    }
}
