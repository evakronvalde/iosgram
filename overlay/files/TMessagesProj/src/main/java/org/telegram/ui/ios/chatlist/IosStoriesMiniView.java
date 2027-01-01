package org.telegram.ui.ios.chatlist;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.View;

import org.telegram.messenger.DialogObject;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.MessagesController;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;

import java.util.ArrayList;
import org.telegram.tlgen.*;

/**
 * #83 X7: iOS ChatListNavigationBar — when the stories row has collapsed under the header, up to three small story
 * avatars (with the unseen gradient ring) sit to the left of the centred «Чаты»; a tap expands the row again.
 */
public class IosStoriesMiniView extends View {

    public static final int MAX = 3;
    /** avatar 20 + ring gap 1.5 + ring 1.5 on each side = 26 */
    private static final float AVATAR = 20f, RING = 1.5f, GAP = 1.5f, STEP = 14f;

    private final ImageReceiver[] images = new ImageReceiver[MAX];
    private final AvatarDrawable[] avatars = new AvatarDrawable[MAX];
    private final boolean[] unread = new boolean[MAX];
    private int count;
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cutPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private LinearGradient gradient;
    private int gradientSize;
    private boolean attached;

    public IosStoriesMiniView(Context context) {
        super(context);
        for (int i = 0; i < MAX; i++) {
            images[i] = new ImageReceiver(this);
            images[i].setRoundRadius(dp(AVATAR) / 2);
            avatars[i] = new AvatarDrawable();
        }
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(dpf2(RING));
        cutPaint.setStyle(Paint.Style.FILL);
        cutPaint.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR));
    }

    public static int itemSize() {
        return dp(AVATAR + (GAP + RING) * 2);
    }

    /** Width of the stack for n avatars. */
    public static int widthFor(int n) {
        return n <= 0 ? 0 : itemSize() + dp(STEP) * (n - 1);
    }

    public int getCount() {
        return count;
    }

    public int getContentWidth() {
        return widthFor(count);
    }

    /** @param ids story peers in the row order (self excluded by the caller), unread flags for the rings */
    public void setPeers(int account, ArrayList<Long> ids, ArrayList<Boolean> unreadFlags) {
        final int n = Math.min(MAX, ids == null ? 0 : ids.size());
        boolean changed = n != count;
        count = n;
        final MessagesController mc = MessagesController.getInstance(account);
        for (int i = 0; i < n; i++) {
            final long did = ids.get(i);
            final boolean u = unreadFlags != null && i < unreadFlags.size() && unreadFlags.get(i);
            if (unread[i] != u) changed = true;
            unread[i] = u;
            if (DialogObject.isUserDialog(did)) {
                final TLGen_User user = mc.getUser(did);
                avatars[i].setInfo(account, user);
                images[i].setForUserOrChat(user, avatars[i]);
            } else {
                final TLGen_Chat chat = mc.getChat(-did);
                avatars[i].setInfo(account, chat);
                images[i].setForUserOrChat(chat, avatars[i]);
            }
        }
        if (changed) requestLayout();
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(Math.max(1, getContentWidth()), itemSize());
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        for (ImageReceiver r : images) r.onAttachedToWindow();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        attached = false;
        for (ImageReceiver r : images) r.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (count == 0) return;
        final int size = itemSize();
        if (gradient == null || gradientSize != size) {
            gradientSize = size;
            // iOS story ring: green → blue
            gradient = new LinearGradient(0, size, size, 0, 0xFF34C76F, 0xFF3DA1FD, Shader.TileMode.CLAMP);
        }
        final boolean dark = Theme.isCurrentThemeDark();
        final int layer = count > 1 ? canvas.saveLayer(0, 0, getWidth(), getHeight(), null) : -1;
        final float r = size / 2f;
        final float cy = getHeight() / 2f;
        // the first avatar is on top: draw from the last one
        for (int i = count - 1; i >= 0; i--) {
            final float cx = r + dp(STEP) * i;
            canvas.save();
            canvas.translate(cx - r, cy - r);
            if (i < count - 1) {
                canvas.drawCircle(r, r, r + dpf2(1), cutPaint);
            }
            if (unread[i]) {
                ringPaint.setShader(gradient);
            } else {
                ringPaint.setShader(null);
                ringPaint.setColor(dark ? 0xFF48484A : 0xFFC7C7CC);
            }
            canvas.drawCircle(r, r, r - dpf2(RING) / 2f, ringPaint);
            final float inset = dpf2(RING + GAP);
            images[i].setImageCoords(inset, inset, size - inset * 2, size - inset * 2);
            images[i].draw(canvas);
            canvas.restore();
        }
        if (layer != -1) canvas.restoreToCount(layer);
    }
}
