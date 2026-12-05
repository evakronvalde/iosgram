package org.telegram.ui.iosgram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.iosgram.IosgramConfig.t;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;

/**
 * #72 M3: edit the user's own copy of a track (name, artist, album, cover) or of an album (name, album artist, cover,
 * which songs belong to it). Stored by {@link IosgramMusicEdits}; the original file and message stay untouched.
 */
public class IosgramMusicEditSheet extends IosgramSheet implements NotificationCenter.NotificationCenterDelegate {

    private static final int REQ_COVER = 7702;

    private final IosgramMyMusicActivity fragment;
    private final IosgramMusicLibrary.Track track;
    private final IosgramMusicLibrary.Album album;
    private final BackupImageView coverImage;
    private String newCover;
    private boolean coverCleared;
    private EditTextBoldCursor titleField, artistField, albumField;
    private final ArrayList<IosgramMusicLibrary.Track> albumTracks = new ArrayList<>();
    private final HashSet<Long> removedTracks = new HashSet<>();
    private LinearLayout tracksCard;

    public static void editTrack(IosgramMyMusicActivity fragment, IosgramMusicLibrary.Track t) {
        if (fragment == null || t == null || fragment.getParentActivity() == null) return;
        new IosgramMusicEditSheet(fragment, t, null).show();
    }

    public static void editAlbum(IosgramMyMusicActivity fragment, IosgramMusicLibrary.Album al) {
        if (fragment == null || al == null || al.tracks.isEmpty() || fragment.getParentActivity() == null) return;
        new IosgramMusicEditSheet(fragment, null, al).show();
    }

    private IosgramMusicEditSheet(IosgramMyMusicActivity fragment, IosgramMusicLibrary.Track track, IosgramMusicLibrary.Album album) {
        super(fragment.getParentActivity(), album != null ? t("Изменить альбом", "Edit Album") : t("Изменить песню", "Edit Song"));
        this.fragment = fragment;
        this.track = track;
        this.album = album;
        final Context context = getContext();
        if (album != null) albumTracks.addAll(album.tracks);

        final MaxHeightScroll scroll = new MaxHeightScroll(context);
        final LinearLayout body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body);
        content.addView(scroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // cover
        final FrameLayout coverWrap = new FrameLayout(context);
        coverWrap.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(16));
            }
        });
        coverWrap.setClipToOutline(true);
        final GradientDrawable ph = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, dark() ? new int[]{0xFF3A3A3C, 0xFF2C2C2E} : new int[]{0xFFE5E5EA, 0xFFD1D1D6});
        coverWrap.setBackground(ph);
        final ImageView note = new ImageView(context);
        note.setScaleType(ImageView.ScaleType.CENTER);
        note.setImageDrawable(new IosgramMusicGlyph(IosgramMusicGlyph.SONGS, 44, dark() ? 0xFF8E8E93 : 0xFFAEAEB2));
        coverWrap.addView(note, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        coverImage = new BackupImageView(context);
        coverImage.getImageReceiver().setCrossfadeDuration(220);
        coverWrap.addView(coverImage, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        coverWrap.setOnClickListener(v -> pickCover());
        body.addView(coverWrap, LayoutHelper.createLinear(132, 132, Gravity.CENTER_HORIZONTAL, 0, 4, 0, 0));
        final TextView coverButton = new TextView(context);
        coverButton.setTypeface(IosFonts.regular());
        coverButton.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        coverButton.setTextColor(IosColors.accent());
        coverButton.setGravity(Gravity.CENTER);
        coverButton.setText(t("Изменить обложку", "Change Cover"));
        coverButton.setPadding(dp(12), dp(10), dp(12), dp(10));
        coverButton.setOnClickListener(v -> pickCover());
        body.addView(coverButton, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 2, 0, 10));
        bindCover();

        // fields
        final LinearLayout card = card(context);
        if (track != null) {
            final IosgramMusicEdits.Edit e = IosgramMusicEdits.get(track.docId);
            titleField = field(context, card, t("Название", "Title"), track.title, true);
            artistField = field(context, card, t("Исполнитель", "Artist"), track.artist, true);
            albumField = field(context, card, t("Альбом", "Album"), track.album, false);
            body.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 0));
            addTrackTags(context, body, track);
            if (e != null) addReset(context, body);
        } else {
            titleField = field(context, card, t("Название альбома", "Album Title"), album.title, true);
            artistField = field(context, card, t("Исполнитель альбома", "Album Artist"), album.artist, false);
            body.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 0));
            body.addView(sectionTitle(context, t("Песни альбома", "Album Songs")), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 22, 16, 0));
            tracksCard = card(context);
            body.addView(tracksCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 0));
            rebuildTracks();
        }

        final ButtonWithCounterView save = new ButtonWithCounterView(context, null);
        save.setText(t("Сохранить", "Save"), false);
        save.setRoundRadius(14);
        save.setOnClickListener(v -> save());
        content.addView(save, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 50, 16, 14, 16, 16));
    }

    private static LinearLayout card(Context context) {
        final LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        final GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(cardColor());
        card.setBackground(bg);
        return card;
    }

    private EditTextBoldCursor field(Context context, LinearLayout card, String label, String value, boolean divider) {
        final FrameLayout row = new FrameLayout(context) {
            private final Paint p = new Paint();

            {
                setWillNotDraw(!divider);
                p.setColor(dark() ? 0x33FFFFFF : 0x1F000000);
            }

            @Override
            protected void onDraw(Canvas canvas) {
                canvas.drawRect(dp(16), getHeight() - Math.max(1, dp(0.5f)), getWidth(), getHeight(), p);
            }
        };
        final TextView l = new TextView(context);
        l.setTypeface(IosFonts.regular());
        l.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        l.setTextColor(secondaryText());
        l.setText(label);
        row.addView(l, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT, 16, 8, 16, 0));
        final EditTextBoldCursor e = new EditTextBoldCursor(context);
        e.setTypeface(IosFonts.regular());
        e.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        e.setTextColor(textColor());
        e.setHintTextColor(secondaryText());
        e.setHint(label);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        e.setBackground(null);
        e.setPadding(0, 0, 0, 0);
        e.setCursorColor(IosColors.accent());
        e.setCursorSize(dp(19));
        e.setCursorWidth(1.5f);
        if (value != null) e.setText(value);
        row.addView(e, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 28, Gravity.TOP | Gravity.LEFT, 16, 26, 16, 8));
        card.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 62));
        return e;
    }

    private void addTrackTags(Context context, LinearLayout body, IosgramMusicLibrary.Track track) {
        final StringBuilder values = new StringBuilder();
        appendTag(values, t("Альбомный исполнитель", "Album Artist"), track.albumArtist);
        appendTag(values, t("Год", "Year"), track.year);
        appendTag(values, t("Жанр", "Genre"), track.genre);
        appendTag(values, t("Композитор", "Composer"), track.composer);
        appendTag(values, t("Автор", "Writer"), track.writer);
        appendTag(values, t("Сборник", "Compilation"), track.compilation);
        if (track.trackNum > 0) {
            String trackNumber = String.valueOf(track.trackNum);
            if (track.numTracks > 0) trackNumber += " / " + track.numTracks;
            appendTag(values, t("Трек", "Track"), trackNumber);
        }
        if (track.discNum > 0) appendTag(values, t("Диск", "Disc"), String.valueOf(track.discNum));

        body.addView(sectionTitle(context, t("Теги аудиофайла", "Audio Tags")),
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 18, 16, 0));
        final TextView details = new TextView(context);
        details.setTypeface(IosFonts.regular());
        details.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        details.setTextColor(secondaryText());
        details.setLineSpacing(dp(2), 1f);
        details.setPadding(dp(16), dp(10), dp(16), dp(10));
        details.setText(values.length() == 0
            ? t("Теги будут прочитаны после загрузки аудиофайла.", "Tags are read after the audio file is downloaded.")
            : values.toString());
        body.addView(details, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 0));
    }

    private static void appendTag(StringBuilder out, String label, String value) {
        if (TextUtils.isEmpty(value)) return;
        if (out.length() > 0) out.append('\n');
        out.append(label).append(": ").append(value);
    }

    private void addReset(Context context, LinearLayout body) {
        final TextView reset = new TextView(context);
        reset.setTypeface(IosFonts.regular());
        reset.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        reset.setTextColor(0xFFFF3B30);
        reset.setGravity(Gravity.CENTER);
        reset.setText(t("Вернуть исходные данные", "Restore Original"));
        reset.setPadding(dp(12), dp(12), dp(12), dp(4));
        reset.setOnClickListener(v -> {
            IosgramMusicEdits.reset(track.docId);
            dismiss();
            fragment.onEdited(null);
        });
        body.addView(reset, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    // ---- album songs ---------------------------------------------------------------------------------------------

    private void rebuildTracks() {
        tracksCard.removeAllViews();
        final Context context = getContext();
        for (int i = 0; i < albumTracks.size(); i++) {
            final IosgramMusicLibrary.Track tr = albumTracks.get(i);
            final boolean removed = removedTracks.contains(tr.docId);
            final LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            final View minus = new View(context) {
                private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

                @Override
                protected void onDraw(Canvas canvas) {
                    final float cx = getWidth() / 2f, cy = getHeight() / 2f;
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(removed ? 0xFF34C759 : 0xFFFF3B30);
                    canvas.drawCircle(cx, cy, dp(11), p);
                    p.setColor(0xFFFFFFFF);
                    canvas.drawRoundRect(cx - dp(6), cy - dp(1.2f), cx + dp(6), cy + dp(1.2f), dp(1.2f), dp(1.2f), p);
                    if (removed) canvas.drawRoundRect(cx - dp(1.2f), cy - dp(6), cx + dp(1.2f), cy + dp(6), dp(1.2f), dp(1.2f), p);
                }
            };
            row.addView(minus, LayoutHelper.createLinear(44, 44, Gravity.CENTER_VERTICAL, 6, 0, 0, 0));
            final TextView name = new TextView(context);
            name.setTypeface(IosFonts.regular());
            name.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            name.setTextColor(removed ? secondaryText() : textColor());
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setText((i + 1) + ".  " + tr.title);
            if (removed) name.setPaintFlags(name.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
            row.addView(name, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL, 4, 0, 16, 0));
            row.setOnClickListener(v -> {
                if (!removedTracks.remove(tr.docId)) removedTracks.add(tr.docId);
                rebuildTracks();
            });
            tracksCard.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48));
        }
        final TextView add = new TextView(context);
        add.setTypeface(IosFonts.regular());
        add.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        add.setTextColor(IosColors.accent());
        add.setGravity(Gravity.CENTER_VERTICAL);
        add.setText(t("Добавить песни…", "Add Songs…"));
        add.setPadding(dp(16), 0, dp(16), 0);
        add.setOnClickListener(v -> showSongPicker());
        tracksCard.addView(add, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48));
    }

    private void showSongPicker() {
        final Context context = getContext();
        final IosgramSheet picker = new IosgramSheet(context, t("Добавить песни", "Add Songs"));
        final HashSet<Long> inAlbum = new HashSet<>();
        for (IosgramMusicLibrary.Track tr : albumTracks) inAlbum.add(tr.docId);
        final ArrayList<IosgramMusicLibrary.Track> all = IosgramMusicLibrary.get(fragment.getCurrentAccount()).songs();
        final HashSet<Long> chosen = new HashSet<>();
        final MaxHeightScroll scroll = new MaxHeightScroll(context);
        final LinearLayout list = card(context);
        scroll.addView(list);
        for (IosgramMusicLibrary.Track tr : all) {
            if (inAlbum.contains(tr.docId)) continue;
            final LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(16), dp(7), dp(48), dp(7));
            final TextView n = new TextView(context);
            n.setTypeface(IosFonts.regular());
            n.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            n.setTextColor(textColor());
            n.setSingleLine(true);
            n.setEllipsize(TextUtils.TruncateAt.END);
            n.setText(tr.title);
            row.addView(n);
            final TextView a = new TextView(context);
            a.setTypeface(IosFonts.regular());
            a.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            a.setTextColor(secondaryText());
            a.setSingleLine(true);
            a.setEllipsize(TextUtils.TruncateAt.END);
            a.setText(tr.artistOrUnknown() + (TextUtils.isEmpty(tr.album) ? "" : " · " + tr.album));
            row.addView(a);
            final FrameLayout wrap = new FrameLayout(context);
            wrap.addView(row, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            final ImageView check = new ImageView(context);
            check.setScaleType(ImageView.ScaleType.CENTER);
            check.setImageDrawable(new IosgramMusicGlyph(IosgramMusicGlyph.CHECK, 20, IosColors.accent()).setStrokeUnits(2.4f));
            check.setVisibility(View.INVISIBLE);
            wrap.addView(check, LayoutHelper.createFrame(28, 28, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 14, 0));
            wrap.setOnClickListener(v -> {
                if (!chosen.remove(tr.docId)) chosen.add(tr.docId);
                check.setVisibility(chosen.contains(tr.docId) ? View.VISIBLE : View.INVISIBLE);
            });
            list.addView(wrap, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }
        picker.content.addView(scroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 0));
        final ButtonWithCounterView done = new ButtonWithCounterView(context, null);
        done.setText(t("Добавить", "Add"), false);
        done.setRoundRadius(14);
        done.setOnClickListener(v -> {
            for (IosgramMusicLibrary.Track tr : all) if (chosen.contains(tr.docId)) albumTracks.add(tr);
            picker.dismiss();
            rebuildTracks();
        });
        picker.content.addView(done, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 50, 16, 14, 16, 16));
        picker.show();
    }

    // ---- cover ---------------------------------------------------------------------------------------------------

    private MessageObject coverMessage() {
        if (track != null) return track.mo();
        for (IosgramMusicLibrary.Track tr : albumTracks) if (!removedTracks.contains(tr.docId)) return tr.mo();
        return albumTracks.isEmpty() ? null : albumTracks.get(0).mo();
    }

    private void bindCover() {
        final MessageObject mo = coverMessage();
        if (newCover != null) {
            coverImage.setImage(ImageLocation.getForPath(newCover), "264_264", null, null, null, 0, 1, mo);
            return;
        }
        if (mo == null || mo.getDocument() == null) {
            coverImage.clearImage();
            return;
        }
        final String own = coverCleared ? null : IosgramMusicEdits.cover(mo.getDocument().id);
        if (own != null) {
            coverImage.setImage(ImageLocation.getForPath(own), "264_264", null, null, null, 0, 1, mo);
            return;
        }
        final TLRPC.Document doc = mo.getDocument();
        final TLRPC.PhotoSize thumb = FileLoader.getClosestPhotoSizeWithSize(doc.thumbs, 360);
        if (thumb instanceof TLRPC.TL_photoSize || thumb instanceof TLRPC.TL_photoSizeProgressive) {
            coverImage.setImage(ImageLocation.getForDocument(thumb, doc), "264_264", null, null, null, 0, 1, mo);
        } else {
            final String art = mo.getArtworkUrl(false);
            if (!TextUtils.isEmpty(art)) coverImage.setImage(ImageLocation.getForPath(art), "264_264", null, null, null, 0, 1, mo);
            else coverImage.clearImage();
        }
    }

    private void pickCover() {
        final Activity activity = fragment.getParentActivity();
        if (activity == null) return;
        try {
            final Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.setType("image/*");
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.onActivityResultReceived);
            activity.startActivityForResult(Intent.createChooser(intent, t("Обложка", "Cover")), REQ_COVER);
        } catch (Throwable e) {
            NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.onActivityResultReceived);
        }
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id != NotificationCenter.onActivityResultReceived || args.length < 3) return;
        if (!(args[0] instanceof Integer) || (Integer) args[0] != REQ_COVER) return;
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.onActivityResultReceived);
        if (!(args[1] instanceof Integer) || (Integer) args[1] != Activity.RESULT_OK || !(args[2] instanceof Intent)) return;
        final Uri uri = ((Intent) args[2]).getData();
        if (uri == null) return;
        Utilities.globalQueue.postRunnable(() -> {
            final String path = IosgramMusicEdits.importCover(uri);
            AndroidUtilities.runOnUIThread(() -> {
                if (path == null) return;
                newCover = path;
                coverCleared = false;
                bindCover();
            });
        });
    }

    @Override
    public void dismiss() {
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.onActivityResultReceived);
        AndroidUtilities.hideKeyboard(titleField);
        super.dismiss();
    }

    // ---- save ----------------------------------------------------------------------------------------------------

    private static String text(EditTextBoldCursor e) {
        return e == null || e.getText() == null ? "" : e.getText().toString().trim();
    }

    private static String originalTitle(IosgramMusicLibrary.Track t) {
        final IosgramMusicEdits.Edit saved = IosgramMusicEdits.get(t.docId);
        IosgramMusicEdits.reset(t.docId);
        final MessageObject m = t.mo();
        final String s = m != null ? m.getMusicTitle() : t.title;
        if (saved != null) IosgramMusicEdits.update(t.docId, e -> copy(saved, e));
        return s;
    }

    private static String originalArtist(IosgramMusicLibrary.Track t) {
        final IosgramMusicEdits.Edit saved = IosgramMusicEdits.get(t.docId);
        IosgramMusicEdits.reset(t.docId);
        final MessageObject m = t.mo();
        final String s = m != null ? m.getMusicAuthor(false) : t.artist;
        if (saved != null) IosgramMusicEdits.update(t.docId, e -> copy(saved, e));
        return s;
    }

    private static void copy(IosgramMusicEdits.Edit from, IosgramMusicEdits.Edit to) {
        to.title = from.title;
        to.artist = from.artist;
        to.album = from.album;
        to.albumArtist = from.albumArtist;
        to.cover = from.cover;
        to.ungroup = from.ungroup;
    }

    private void save() {
        final String title = text(titleField);
        if (title.isEmpty()) {
            AndroidUtilities.shakeViewSpring(titleField, -4);
            return;
        }
        String newKey = null;
        if (track != null) {
            final String artist = text(artistField);
            final String al = text(albumField);
            final String origTitle = originalTitle(track);
            final String origArtist = originalArtist(track);
            IosgramMusicEdits.update(track.docId, e -> {
                e.title = title.equals(origTitle) ? null : title;
                e.artist = artist.equals(origArtist == null ? "" : origArtist) ? null : artist;
                e.album = TextUtils.equals(al, track.album == null ? "" : track.album) && e.album == null ? null : al;
                if (newCover != null) e.cover = newCover;
                else if (coverCleared) e.cover = null;
            });
        } else {
            final String artist = text(artistField);
            for (IosgramMusicLibrary.Track tr : albumTracks) {
                if (removedTracks.contains(tr.docId)) {
                    IosgramMusicEdits.update(tr.docId, e -> {
                        e.album = "";
                        e.albumArtist = null;
                        e.ungroup = true;
                    });
                } else {
                    IosgramMusicEdits.update(tr.docId, e -> {
                        e.album = title;
                        e.ungroup = false;
                        e.albumArtist = artist.isEmpty() || artist.equalsIgnoreCase(tr.artistOrUnknown()) ? null : artist;
                        if (newCover != null) e.cover = newCover;
                        else if (coverCleared) e.cover = null;
                    });
                }
            }
            String keyArtist = artist;
            if (keyArtist.isEmpty()) {
                for (IosgramMusicLibrary.Track tr : albumTracks) {
                    if (!removedTracks.contains(tr.docId)) {
                        keyArtist = tr.artistOrUnknown();
                        break;
                    }
                }
            }
            newKey = IosgramMusicLibrary.makeAlbumKey(title, keyArtist);
        }
        dismiss();
        fragment.onEdited(newKey);
    }

    /** A ScrollView that grows with its content up to 62 % of the screen. */
    private static class MaxHeightScroll extends ScrollView {
        MaxHeightScroll(Context context) {
            super(context);
            setVerticalScrollBarEnabled(false);
            setOverScrollMode(OVER_SCROLL_NEVER);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int max = (int) (AndroidUtilities.displaySize.y * 0.62f);
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST));
        }
    }
}
