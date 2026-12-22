package org.telegram.ui.iosgram;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import org.telegram.messenger.ApplicationLoader;

/**
 * Принимает команды диагностики только от adb (в манифесте требуется android.permission.DUMP).
 * Запускает {@link IosgramDiag#run(String, int, String)} в фоновом потоке без goAsync(),
 * поскольку длинные прогоны (tspu/byedpi/proxy/warp) длятся дольше ~10-секундного лимита ANR;
 * во время замера держите приложение открытым на экране.
 */
public class IosgramDiagReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        final String cmd = intent.getStringExtra("cmd");
        final String run = intent.getStringExtra("run");
        final int seconds = intent.getIntExtra("seconds", 120);
        if (cmd == null || run == null) return;
        ApplicationLoader.postInitApplication();
        new Thread(() -> IosgramDiag.run(cmd, seconds, run), "iosgram_diag").start();
    }
}
