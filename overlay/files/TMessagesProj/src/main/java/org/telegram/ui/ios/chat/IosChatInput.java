package org.telegram.ui.ios.chat;

/**
 * Раскладка панели ввода в стиле iOS (ChatTextInputPanelNode, Telegram iOS 13.2).
 *
 * iOS: [8][＋ 40][6][поле-капсула, r = h/2][6][микрофон 40][8].
 * В поле справа кнопка стикеров/эмодзи; когда есть текст, микрофон уезжает,
 * поле растягивается до правого края, и кнопка отправки встаёт внутрь поля.
 *
 * На Android сохраняем высоту строки 44 dp (DEFAULT_HEIGHT), чтобы не ломать
 * анимации и расчёты высоты, а пропорции переносим из iOS.
 */
public final class IosChatInput {

    public static final boolean ENABLED = IosChatMetrics.ENABLED;

    /** Диаметр круглой кнопки ＋ и микрофона. iOS — 40 pt, на Android — 44 dp (высота строки). */
    public static final int BUTTON = 44;
    /** Зазор между кругом и полем. iOS — 6 pt. */
    public static final int GAP = 6;
    /** Внутренний отступ текста от левого края поля. iOS — textInputViewInternalInsets.left = 12. */
    public static final int TEXT_INSET = 12;
    /** Левый отступ текста от края панели при видимой ＋. */
    public static final int TEXT_LEFT = BUTTON + GAP + TEXT_INSET;
    /** Сдвиг кнопки стикеров влево, пока микрофон стоит отдельным кругом. */
    public static final int EMOJI_SHIFT = GAP;

    /** Панель ответа/редактирования (ChatInputMessageAccessoryPanel): линия 2 pt на x = 12. */
    public static final int REPLY_LINE_X = 12;
    /** Левый край заголовка и текста панели: линия + 8. */
    public static final int REPLY_TEXT_LEFT = REPLY_LINE_X + 2 + 8;
    /** То же, когда есть превью 35 pt (+ 7 до превью, + 8 после). */
    public static final int REPLY_TEXT_LEFT_IMAGE = REPLY_LINE_X + 2 + 7 + 34 + 8;

    /** Скорость сглаживания (1/с) переходов круг ↔ поле. */
    public static final float SMOOTH_SPEED = 14f;

    private IosChatInput() {
    }

    /** Экспоненциальное сглаживание к цели; возвращает новое значение. */
    public static float approach(float current, float target, long dtMs) {
        if (Math.abs(target - current) < 0.005f) {
            return target;
        }
        final float k = Math.min(1f, Math.max(0f, dtMs) / 1000f * SMOOTH_SPEED);
        return current + (target - current) * k;
    }
}
