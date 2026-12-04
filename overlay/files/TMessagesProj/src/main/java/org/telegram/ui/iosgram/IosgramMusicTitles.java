package org.telegram.ui.iosgram;

import android.text.TextUtils;

import org.telegram.tgnet.TLRPC;

/** 33h5: one track name for every screen (lists of «Моя музыка», player, mini player, shared media, profile). */
public final class IosgramMusicTitles {

    private IosgramMusicTitles() {
    }

    /**
     * The track name as its tag says — always, even when it is only digits («-5326364312» is a real song title).
     * 33h8: 33g–33h7 took digit-only / «audio_…» tags for garbage and replaced them with the file name or the caption, so the
     * player, the lists and the profile showed a different, «random» name. Now: the tag; only an EMPTY tag falls back to
     * the file name (without the extension), then the caption, then «Аудиозапись».
     */
    public static String extractTitle(TLRPC.Document document, TLRPC.Message message) {
        String title = null, fileName = null;
        if (document != null && document.attributes != null) {
            for (int i = 0; i < document.attributes.size(); i++) {
                final TLRPC.DocumentAttribute a = document.attributes.get(i);
                if (a instanceof TLRPC.TL_documentAttributeAudio && !TextUtils.isEmpty(a.title)) {
                    title = a.title.trim();
                } else if (a instanceof TLRPC.TL_documentAttributeFilename && !TextUtils.isEmpty(a.file_name)) {
                    fileName = a.file_name;
                    final int dot = fileName.lastIndexOf('.');
                    if (dot > 0) fileName = fileName.substring(0, dot);
                    fileName = fileName.trim();
                }
            }
        }
        if (!isMeaninglessTitle(title)) return title;
        if (!isMeaninglessTitle(fileName)) return fileName;
        if (message != null && !TextUtils.isEmpty(message.message)) {
            String caption = message.message.trim();
            final int nl = caption.indexOf('\n');
            if (nl > 0) caption = caption.substring(0, nl).trim();
            if (caption.length() > 80) caption = caption.substring(0, 80).trim() + "…";
            if (!isMeaninglessTitle(caption)) return caption;
        }
        return IosgramConfig.t("Аудиозапись", "Unknown Track");
    }

    /** 33h8: only a missing / blank name counts as «no name»; digits, «audio_1» etc. are names like any other. */
    public static boolean isMeaninglessTitle(String s) {
        return s == null || s.trim().isEmpty();
    }
}
