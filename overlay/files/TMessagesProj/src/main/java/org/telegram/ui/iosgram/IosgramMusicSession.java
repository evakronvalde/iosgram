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
import org.telegram.ui.Components.blur3.drawable.GlassRim;

public final class IosgramMusicSession {
    private static final Runnable SLEEP_RUNNABLE = new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicSession$$ExternalSyntheticLambda1
        @Override // java.lang.Runnable
        public final void run() {
            IosgramMusicSession.lambda_static_0();
        }
    };
    private static boolean pauseAtEndOfTrack;
    private static long sleepDeadlineMs;

    static void lambda_static_0() {
        sleepDeadlineMs = 0L;
        pauseAtEndOfTrack = false;
        try {
            MediaController mediaController = MediaController.getInstance();
            MessageObject playingMessageObject = mediaController.getPlayingMessageObject();
            if (playingMessageObject == null || !playingMessageObject.isMusic() || mediaController.isMessagePaused()) {
                return;
            }
            mediaController.iosgramFadeOutAndPause(playingMessageObject, 2500L);
        } catch (Throwable unused) {
        }
    }

    private IosgramMusicSession() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("iosgram_music", 0);
    }

    public static boolean isSleepTimerActive() {
        return pauseAtEndOfTrack || sleepDeadlineMs > System.currentTimeMillis();
    }

    public static String sleepTimerLabel() {
        if (pauseAtEndOfTrack) {
            return IosgramConfig.t("Таймер сна: до конца песни", "Sleep Timer: End of Song");
        }
        long jCurrentTimeMillis = sleepDeadlineMs - System.currentTimeMillis();
        if (jCurrentTimeMillis <= 0) {
            return IosgramConfig.t("Таймер сна", "Sleep Timer");
        }
        return IosgramConfig.t("Таймер сна: ", "Sleep Timer: ") + Math.max(1, (int) Math.ceil(jCurrentTimeMillis / 60000.0d)) + " " + IosgramConfig.t("мин", "min");
    }

    public static void setSleepTimerMinutes(int i) {
        Runnable runnable = SLEEP_RUNNABLE;
        AndroidUtilities.cancelRunOnUIThread(runnable);
        pauseAtEndOfTrack = false;
        if (i <= 0) {
            sleepDeadlineMs = 0L;
            return;
        }
        long j = ((long) i) * 60000;
        sleepDeadlineMs = System.currentTimeMillis() + j;
        AndroidUtilities.runOnUIThread(runnable, j);
    }

    public static void setPauseAtEndOfTrack(boolean z) {
        AndroidUtilities.cancelRunOnUIThread(SLEEP_RUNNABLE);
        sleepDeadlineMs = 0L;
        pauseAtEndOfTrack = z;
    }

    public static void onTrackChanged() {
        if (pauseAtEndOfTrack) {
            pauseAtEndOfTrack = false;
            AndroidUtilities.runOnUIThread(SLEEP_RUNNABLE, 120L);
        }
    }

    public static void showSleepTimerDialog(Context context, final Runnable runnable) {
        if (context == null) {
            return;
        }
        new AlertDialog.Builder(context).setTitle(sleepTimerLabel()).setItems(new CharSequence[]{IosgramConfig.t("Выключить", "Off"), "15 " + IosgramConfig.t("минут", "minutes"), "30 " + IosgramConfig.t("минут", "minutes"), "45 " + IosgramConfig.t("минут", "minutes"), "60 " + IosgramConfig.t("минут", "minutes"), IosgramConfig.t("До конца текущей песни", "End of Current Song")}, new DialogInterface.OnClickListener() { // from class: org.telegram.ui.iosgram.IosgramMusicSession$$ExternalSyntheticLambda2
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                IosgramMusicSession.lambda_showSleepTimerDialog_1(runnable, dialogInterface, i);
            }
        }).show();
    }

    static void lambda_showSleepTimerDialog_1(Runnable runnable, DialogInterface dialogInterface, int i) {
        if (i == 0) {
            setSleepTimerMinutes(0);
        } else if (i == 1) {
            setSleepTimerMinutes(15);
        } else if (i == 2) {
            setSleepTimerMinutes(30);
        } else if (i == 3) {
            setSleepTimerMinutes(45);
        } else if (i == 4) {
            setSleepTimerMinutes(60);
        } else if (i == 5) {
            setPauseAtEndOfTrack(true);
        }
        if (runnable != null) {
            runnable.run();
        }
    }

    public static void saveProgress(MessageObject messageObject) {
        TLRPC.Document document;
        if (messageObject == null || !messageObject.isMusic() || (document = messageObject.getDocument()) == null || document.id == 0) {
            return;
        }
        prefs().edit().putInt("last_acc", messageObject.currentAccount).putLong("last_doc_" + messageObject.currentAccount, document.id).putFloat("last_prog_" + messageObject.currentAccount, messageObject.audioProgress).apply();
    }

    public static IosgramMusicLibrary.Track getSavedTrack(int i) {
        long j = prefs().getLong("last_doc_" + i, 0L);
        if (j == 0) {
            return null;
        }
        return IosgramMusicLibrary.get(i).track(j);
    }

    public static float getSavedProgress(int i) {
        return Math.max(GlassRim.LIGHT_TOP, Math.min(0.99f, prefs().getFloat("last_prog_" + i, GlassRim.LIGHT_TOP)));
    }

    public static boolean resumeSavedTrack(int i) {
        IosgramMusicLibrary.Track savedTrack = getSavedTrack(i);
        final MessageObject messageObjectMo = savedTrack != null ? savedTrack.mo() : null;
        if (savedTrack != null && messageObjectMo != null) {
            final float savedProgress = getSavedProgress(i);
            ArrayList<MessageObject> arrayListMessages = IosgramMusicLibrary.messages(IosgramMusicLibrary.get(i).songs());
            if (arrayListMessages.isEmpty()) {
                arrayListMessages.add(messageObjectMo);
            }
            messageObjectMo.audioProgress = savedProgress;
            if (MediaController.getInstance().iosgramSetPlaylist(arrayListMessages, messageObjectMo)) {
                if (savedProgress <= 0.01f) {
                    return true;
                }
                AndroidUtilities.runOnUIThread(new Runnable() { // from class: org.telegram.ui.iosgram.IosgramMusicSession$$ExternalSyntheticLambda0
                    @Override // java.lang.Runnable
                    public final void run() {
                        MediaController.getInstance().seekToProgress(messageObjectMo, savedProgress);
                    }
                }, 250L);
                return true;
            }
        }
        return false;
    }
}
