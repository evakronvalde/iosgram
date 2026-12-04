package org.telegram.ui.iosgram;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import j$.time.LocalDate;
import j$.time.LocalTime;
import j$.time.ZoneId;
import j$.time.ZonedDateTime;
import j$.time.format.DateTimeFormatter;
import j$.util.Map;
import j$.util.concurrent.ConcurrentHashMap;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R$drawable;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.utils.tlutils.AmountUtils$Amount$;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.ios.IosColors;
import org.telegram.ui.ios.IosFonts;

/* JADX INFO: loaded from: /home/user/workspace/r8_recovery_33e_dex/classes8.dex */
public final class IosgramInlineCalc {
    private static final HashMap<String, String> CURR_ALIASES = null;
    private static final HashMap<String, String> CURR_SYMBOLS = null;
    private static final Pattern FEET_INCHES_ANYWHERE = null;
    private static final Pattern FEET_INCHES_PATTERN = null;
    private static final String MAGNITUDE_GROUP = "(?:тыс(?:яч[аи]?)?\\.?|млн\\.?|миллион(?:а|ов)?|млрд\\.?|миллиард(?:а|ов)?|[kкmм](?![a-zа-яё]))";
    private static final Set<String> NON_FIAT_CODES = null;
    private static final Pattern PERCENT_OF_PATTERN = null;
    private static final Pattern PREFIX_CURR_ANYWHERE = null;
    private static final Pattern PREFIX_CURR_PATTERN = null;
    private static final String SYM_PREFIX_GROUP = "(?:HK\\$|NT\\$|NZ\\$|R\\$|C\\$|A\\$|S\\$|S/|E£|[€$£¥₽₸₴₺฿₾֏₼₹₩₫₱₪₦₵₡₲₭₮৳₨])";
    private static final Pattern TAIL_MATH_PATTERN = null;
    private static final String TOKEN_CHARS = "[a-zа-яё/²³.$€£¥₽₸₴₺฿₾֏₼₹₩₫₱₪₦₵₡₲₭₮৳₨★]{1,18}";
    private static final String TRAILING_NOISE = "(?:\\s*(?:это\\s+сколько|сколько\\s+будет|сколько|плиз|пожалуйста|\\?+))?";
    private static final Pattern TZ_ANYWHERE_PATTERN = null;
    private static final Pattern TZ_PATTERN = null;
    private static final HashMap<String, UnitDef> UNITS = null;
    private static final Pattern UNIT_OR_CURR_ANYWHERE = null;
    private static final Pattern UNIT_OR_CURR_PATTERN = null;
    private static final ConcurrentHashMap<String, Double> USD_RATES = null;
    private static final Pattern WORLD_CLOCK_PATTERN = null;
    private static final HashMap<String, String> ZONE_ALIASES = null;
    private static final HashMap<String, String> ZONE_LABELS = null;
    private static volatile long lastRatesFetchMs;

    public static final class EvalResult {
        public final String displayChip;
        public final boolean endsWithEquals;
        public final int exprStartIndex;
        public final String sourceSummary;
        public final String valueToInsert;

        EvalResult(String r1, String r2, String r3, boolean r4, int r5) {
            this.sourceSummary = r1;
            this.displayChip = r2;
            this.valueToInsert = r3;
            this.endsWithEquals = r4;
            this.exprStartIndex = r5;
        }
    }

    private static final class MathParser {
        private int ch;
        private int pos;
        private final String s;

        MathParser(String r2) {
            this.pos = -1;
            this.s = r2;
            nextChar();
        }

        private void nextChar() {
            int r0 = this.pos + 1;
            this.pos = r0;
            if (r0 >= this.s.length()) goto L5;
            int r1 = this.s.charAt(this.pos);
        L6:
            this.ch = r1;
            return;
        L5:
            r1 = -1;
            goto L6
        }

        private boolean eat(int r3) {
        L2:
            int r0 = this.ch;
            if (r0 != 32) goto L5;
            nextChar();
            goto L2
        L5:
            if (r0 != r3) goto L8;
            nextChar();
            return true;
        L8:
            return false;
        }

        double parse() {
            double r0 = parseExpression();
            if (this.pos < this.s.length()) goto L6;
            return r0;
        L6:
            throw new IllegalArgumentException("Unexpected: " + ((char) this.ch));
        }

        private double parseExpression() {
            double r0 = parseTerm();
        L4:
            if (eat(43) == true) goto L5;
            if (eat(45) == false) goto L15;
            double r6 = parseTerm();
            if (eat(37) == false) goto L14;
            r6 = (r6 / 100.0d) * r0;
        L14:
            r0 = r0 - r6;
            goto L4
        L15:
            return r0;
        L5:
            double r7 = parseTerm();
            if (eat(37) == false) goto L8;
            r7 = (r7 / 100.0d) * r0;
        L8:
            r0 = r0 + r7;
            goto L4
        }

        private double parseTerm() {
            double r0 = parseFactor();
        L4:
            if (eat(42) == true) goto L5;
            if (eat(47) == false) goto L16;
            double r2 = parseFactor();
            if (r2 == 0.0d) goto L15;
            r0 = r0 / r2;
            goto L4
        L15:
            throw new ArithmeticException("div0");
        L16:
            return r0;
        L5:
            double r3 = parseFactor();
            if (eat(37) == false) goto L8;
            r3 = r3 / 100.0d;
        L8:
            r0 = r0 * r3;
            goto L4
        }

        private double parseFactor() {
            if (eat(43) == false) goto L7;
            return parseFactor();
        L7:
            if (eat(45) == true) goto L9;
            int r0 = this.pos;
            if (eat(40) == false) goto L16;
            double r1 = parseExpression();
            if (eat(41) == true) goto L63;
            throw new IllegalArgumentException("Missing ')'");
        L63:
            if (eat(94) == true) goto L65;
            return r1;
        L65:
            return Math.pow(r1, parseFactor());
        L16:
            int r2 = this.ch;
            if (r2 < 48) goto L19;
            if (r2 > 57) goto L19;
        L20:
            int r3 = this.ch;
            if (r3 < 48) goto L23;
            if (r3 > 57) goto L23;
        L24:
            nextChar();
        L23:
            if (r3 == 46) goto L24;
            r1 = Double.parseDouble(this.s.substring(r0, this.pos));
        L19:
            if (r2 == 46) goto L20;
            if (r2 < 97) goto L29;
            if (r2 > 122) goto L29;
        L31:
            int r4 = this.ch;
            if (r4 < 97) goto L34;
            if (r4 > 122) goto L34;
        L36:
            nextChar();
        L34:
            if (r4 < 65) goto L37;
            if (r4 <= 90) goto L36;
        L37:
            String r5 = this.s.substring(r0, this.pos).toLowerCase(Locale.ROOT);
            if ("pi".equals(r5) == false) goto L40;
            r1 = 3.141592653589793d;
            goto L63
        L40:
            double r6 = parseFactor();
            r5.hashCode();
            byte r7 = -1;
            switch(r5.hashCode()) {
                case 98695: goto L53;
                case 113880: goto L50;
                case 114593: goto L47;
                case 3538208: goto L44;
                default: goto L55;
            };
        L55:
            switch(r7) {
                case 0: goto L61;
                case 1: goto L60;
                case 2: goto L59;
                case 3: goto L58;
                default: goto L57;
            };
        L58:
            r1 = Math.sqrt(r6);
            goto L63
        L59:
            r1 = Math.tan(Math.toRadians(r6));
            goto L63
        L60:
            r1 = Math.sin(Math.toRadians(r6));
            goto L63
        L61:
            r1 = Math.cos(Math.toRadians(r6));
            goto L63
        L57:
            throw new IllegalArgumentException("Unknown fn: " + r5);
        L44:
            if (r5.equals("sqrt") == false) goto L55;
            r7 = 3;
            goto L55
        L47:
            if (r5.equals("tan") == false) goto L55;
            r7 = 2;
            goto L55
        L50:
            if (r5.equals("sin") == false) goto L55;
            r7 = 1;
            goto L55
        L53:
            if (r5.equals("cos") == false) goto L55;
            r7 = 0;
        L29:
            if (r2 < 65) goto L67;
            if (r2 <= 90) goto L31;
        L67:
            throw new IllegalArgumentException("Unexpected");
        L9:
            return -parseFactor();
        }
    }

    public static final class PillController {
        private EvalResult currentResult;
        private final EditText editText;
        private final TextView pillView;

        public static /* synthetic */ boolean $r8$lambda$LsGQ3rw1QtzHwSOvJizrnHpR1Hg(PillController r0, View r1) {
            return r0.lambda$new$1(r1);
        }

        /* JADX INFO: renamed from: $r8$lambda$alFoQ3SLYN-zMCboqtp1B2Ou-P4, reason: not valid java name */
        public static /* synthetic */ void m3802$r8$lambda$alFoQ3SLYNzMCboqtp1B2OuP4(PillController r0, EditText r1, View r2) {
            r0.lambda$new$0(r1, r2);
        }

        public PillController(Context r5, FrameLayout r6, final EditText r7) {
            this.editText = r7;
            TextView r0 = new TextView(r5);
            this.pillView = r0;
            r0.setSingleLine(true);
            r0.setEllipsize(TextUtils.TruncateAt.END);
            IosFonts.textViewSetTypeface(r0, IosFonts.semibold());
            IosFonts.textViewSetTextSize(r0, 1, 13.5f);
            r0.setPadding(AndroidUtilities.dp(11.0f), AndroidUtilities.dp(5.0f), AndroidUtilities.dp(11.0f), AndroidUtilities.dp(5.0f));
            r0.setElevation(AndroidUtilities.dp(3.0f));
            r0.setVisibility(8);
            updateStyle();
            r0.setOnClickListener(new IosgramInlineCalc$PillController$$ExternalSyntheticLambda0(this, r7));
            r0.setOnLongClickListener(new IosgramInlineCalc$PillController$$ExternalSyntheticLambda1(this));
            FrameLayout.LayoutParams r4 = new FrameLayout.LayoutParams(-2, -2, 85);
            r4.rightMargin = AndroidUtilities.dp(56.0f);
            r4.bottomMargin = AndroidUtilities.dp(48.0f);
            r6.addView(r0, r4);
        }

        private /* synthetic */ void lambda$new$0(EditText r3, View r4) {
            if (this.currentResult == null) goto L21;
            if (r3 != null) goto L19;
            return;
        L19:
            r4.performHapticFeedback(3);     // Catch: Throwable -> L18
        L7:
            Editable r5 = r3.getText();
            if (r5 == null) goto L23;
            String r0 = r5.toString();
            if (this.currentResult.endsWithEquals == false) goto L15;
            String r1 = " ";
            if (r0.endsWith(" ") == false) goto L14;
            r1 = "";
        L14:
            r5.append(r1).append(this.currentResult.valueToInsert);
        L16:
            r3.setSelection(r5.length());
            hide();
            return;
        L15:
            r5.append(" = ").append(this.currentResult.valueToInsert);
            goto L16
        L23:
            return;
        }

        private /* synthetic */ boolean lambda$new$1(View r4) {
            EvalResult r0 = this.currentResult;
            if (r0 != null) goto L5;
            return false;
        L5:
            AndroidUtilities.addToClipboard(r0.valueToInsert);
            r4.performHapticFeedback(0);     // Catch: Throwable -> L9
        L7:
            this.pillView.setText(IosgramConfig.t("Скопировано: ", "Copied: ") + this.currentResult.valueToInsert);
            AndroidUtilities.runOnUIThread(new IosgramInlineCalc$PillController$$ExternalSyntheticLambda2(this), 900);
            return true;
        }

        public void updateStyle() {
            boolean r0 = Theme.isCurrentThemeDark();
            GradientDrawable r1 = new GradientDrawable();
            r1.setCornerRadius(AndroidUtilities.dp(18.0f));
            if (r0 == false) goto L5;
            int r2 = -299094994;
        L6:
            r1.setColor(r2);
            int r3 = AndroidUtilities.dp(0.66f);
            if (r0 == false) goto L9;
            int r4 = 872415231;
        L10:
            r1.setStroke(r3, r4);
            this.pillView.setBackground(r1);
            this.pillView.setTextColor(IosColors.accent());
            return;
        L9:
            r4 = 570425344;
            goto L10
        L5:
            r2 = -218103809;
            goto L6
        }

        public void onTextChanged(CharSequence r3) {
            EvalResult r4 = IosgramInlineCalc.evaluate(r3);
            if (r4 != null) goto L6;
            hide();
            return;
        L6:
            this.currentResult = r4;
            updateStyle();
            this.pillView.setText(r4.displayChip);
            if (this.pillView.getVisibility() == 0) goto L10;
            this.pillView.setVisibility(0);
            this.pillView.setAlpha(0.0f);
            this.pillView.setTranslationY(AndroidUtilities.dp(6.0f));
            this.pillView.animate().alpha(1.0f).translationY(0.0f).setDuration(150).start();
            return;
        }

        public void hide() {
            this.currentResult = null;
            if (this.pillView.getVisibility() != 0) goto L6;
            this.pillView.animate().cancel();
            this.pillView.setVisibility(8);
            return;
        }
    }

    private static final class UnitDef {
        final String canonicalUnit;
        final String category;
        final String imperialTargetKey;
        final String metricTargetKey;
        final double toBase;

        UnitDef(String r1, double r2, String r4, String r5, String r6) {
            this.category = r1;
            this.toBase = r2;
            this.canonicalUnit = r4;
            this.metricTargetKey = r5;
            this.imperialTargetKey = r6;
        }
    }

    private IosgramInlineCalc() {
    }

    static {
        PERCENT_OF_PATTERN = Pattern.compile("(?iu)(?:^|\\s)(-?\\d+(?:[.,]\\d+)?)\\s*%\\s*(?:от|of)\\s*(-?\\d+(?:[.,]\\d+)?)\\s*(=?)\\s*$");
        TZ_PATTERN = Pattern.compile("(?iu)(?:^|\\s)(\\d{1,2}):(\\d{2})\\s*(am|pm)?\\s+([a-zа-яё_+\\-/]{2,18})(?:\\s+(?:в|to|in|->|→)\\s+([a-zа-яё_+\\-/]{2,18}))?\\s*(=?)\\s*$");
        TZ_ANYWHERE_PATTERN = Pattern.compile("(?iu)(?:^|\\b)(\\d{1,2}):(\\d{2})\\s*(am|pm)?\\s+([a-zа-яё_+\\-/]{2,16})(?:\\s+(?:в|to|in|->|→)\\s+([a-zа-яё_+\\-/]{2,16}))?(?=\\b|\\s|$|[.,!?])");
        FEET_INCHES_PATTERN = Pattern.compile("(?iu)(?:^|[\\s:=-])(?:(?:мой\\s+|его\\s+|её\\s+|ее\\s+)?(?:рост|height|size|размер)\\s*[:=-]?\\s*)?(\\d{1,2})\\s*(?:['’′`]|ft\\.?|foot|feet|фут(?:а|ов)?|ф\\.?)\\s*(\\d{1,2}(?:[.,]\\d+)?)?\\s*(?:[\"”″]|in\\.?|inch(?:es)?|дюйм(?:а|ов)?|д\\.?)?(?:\\s+(?:в|to|in|->|→)\\s*(см|cm|м|m))?(?:\\s*(?:это\\s+сколько|сколько\\s+будет|сколько|плиз|пожалуйста|\\?+))?\\s*(=?)\\s*$");
        FEET_INCHES_ANYWHERE = Pattern.compile("(?iu)(?:^|[\\s:=-])(?:(?:рост|height)\\s*[:=-]?\\s*)?(\\d{1,2})\\s*(?:['’′`]|\\s*(?:ft\\.?|foot|feet|фут(?:а|ов)?))\\s*(\\d{1,2}(?:[.,]\\d+)?)\\s*(?:[\"”″]|in\\.?|inch(?:es)?|дюйм(?:а|ов)?)?(?=\\b|\\s|$|[.,!?])");
        WORLD_CLOCK_PATTERN = Pattern.compile("(?iu)(?:^|\\s)(?:(?:сколько\\s+(?:сейчас\\s+)?времен[ия]|какое\\s+время|который\\s+час|время|сейчас|time|clock|now)\\s+(?:в|во|на|in|at)?\\s*([a-zа-яё\\-]{2,22})|([a-zа-яё\\-]{2,22})\\s+(?:время|time|сейчас))\\s*\\??\\s*(=?)\\s*$");
        PREFIX_CURR_PATTERN = Pattern.compile("(?iu)(?:^|\\s)((?:HK\\$|NT\\$|NZ\\$|R\\$|C\\$|A\\$|S\\$|S/|E£|[€$£¥₽₸₴₺฿₾֏₼₹₩₫₱₪₦₵₡₲₭₮৳₨]))\\s*(\\d+(?:[.,]\\d+)?)(?:\\s*((?:тыс(?:яч[аи]?)?\\.?|млн\\.?|миллион(?:а|ов)?|млрд\\.?|миллиард(?:а|ов)?|[kкmм](?![a-zа-яё]))))?(?:\\s+(?:в|во|на|to|in|->|→)\\s+([a-zа-яё/²³.$€£¥₽₸₴₺฿₾֏₼₹₩₫₱₪₦₵₡₲₭₮৳₨★]{1,18}))?(?:\\s*(?:это\\s+сколько|сколько\\s+будет|сколько|плиз|пожалуйста|\\?+))?\\s*(=?)\\s*$");
        PREFIX_CURR_ANYWHERE = Pattern.compile("(?iu)(?:^|\\s)((?:HK\\$|NT\\$|NZ\\$|R\\$|C\\$|A\\$|S\\$|S/|E£|[€$£¥₽₸₴₺฿₾֏₼₹₩₫₱₪₦₵₡₲₭₮৳₨]))\\s*(\\d+(?:[.,]\\d+)?)(?:\\s*((?:тыс(?:яч[аи]?)?\\.?|млн\\.?|миллион(?:а|ов)?|млрд\\.?|миллиард(?:а|ов)?|[kкmм](?![a-zа-яё]))))?(?:\\s+(?:в|во|на|to|in|->|→)\\s+([a-zа-яё/²³.$€£¥₽₸₴₺฿₾֏₼₹₩₫₱₪₦₵₡₲₭₮৳₨★]{1,18}))?(?=\\b|\\s|$|[.,!?])");
        UNIT_OR_CURR_PATTERN = Pattern.compile("(?iu)(?:^|\\s)(-?\\d+(?:[.,]\\d+)?)(?:\\s*((?:тыс(?:яч[аи]?)?\\.?|млн\\.?|миллион(?:а|ов)?|млрд\\.?|миллиард(?:а|ов)?|[kкmм](?![a-zа-яё]))))?\\s*°?\\s*([a-zа-яё/²³.$€£¥₽₸₴₺฿₾֏₼₹₩₫₱₪₦₵₡₲₭₮৳₨★]{1,18})(?:\\s+(?:в|во|на|to|in|->|→)\\s+°?([a-zа-яё/²³.$€£¥₽₸₴₺฿₾֏₼₹₩₫₱₪₦₵₡₲₭₮৳₨★]{1,18}))?(?:\\s*(?:это\\s+сколько|сколько\\s+будет|сколько|плиз|пожалуйста|\\?+))?\\s*(=?)\\s*$");
        UNIT_OR_CURR_ANYWHERE = Pattern.compile("(?iu)(?:^|\\s)(-?\\d+(?:[.,]\\d+)?)(?:\\s*((?:тыс(?:яч[аи]?)?\\.?|млн\\.?|миллион(?:а|ов)?|млрд\\.?|миллиард(?:а|ов)?|[kкmм](?![a-zа-яё]))))?\\s*°?\\s*([a-zа-яё/²³.$€£¥₽₸₴₺฿₾֏₼₹₩₫₱₪₦₵₡₲₭₮৳₨★]{1,18})(?:\\s+(?:в|во|на|to|in|->|→)\\s+°?([a-zа-яё/²³.$€£¥₽₸₴₺฿₾֏₼₹₩₫₱₪₦₵₡₲₭₮৳₨★]{1,18}))?(?=\\b|\\s|$|[.,!?])");
        TAIL_MATH_PATTERN = Pattern.compile("(?:^|[\\s:;])((?:sqrt|sin|cos|tan)?[\\d().,+\\-*×/÷^%\\s]{3,64})\\s*(=?)\\s*$", 2);
        ZONE_ALIASES = new HashMap();
        ZONE_LABELS = new HashMap();
        USD_RATES = new ConcurrentHashMap();
        CURR_ALIASES = new HashMap();
        CURR_SYMBOLS = new HashMap();
        NON_FIAT_CODES = new HashSet();
        lastRatesFetchMs = 0;
        putZone("Europe/Moscow", "МСК", new String[]{"msk", "мск", "moscow", "москва", "москве", "спб", "питер", "питере", "петербург", "петербурге", "spb", "казань", "казани", "сочи"});
        putZone("UTC", "UTC", new String[]{"utc", "gmt", "гринвич", "гринвичу"});
        putZone("Europe/Paris", "Париж", new String[]{"paris", "париж", "париже", "франция", "франции"});
        putZone("Europe/Berlin", "Берлин", new String[]{"cet", "cest", "berlin", "берлин", "берлине", "frankfurt", "франкфурт", "франкфурте", "мюнхен", "мюнхене", "германия", "германии"});
        putZone("Europe/Rome", "Рим", new String[]{"rome", "рим", "риме", "милан", "милане", "италия", "италии"});
        putZone("Europe/Madrid", "Мадрид", new String[]{"madrid", "мадрид", "мадриде", "барселона", "барселоне", "испания", "испании"});
        putZone("Europe/Amsterdam", "Амстердам", new String[]{"amsterdam", "амстердам", "амстердаме", "нидерланды"});
        putZone("Europe/Vienna", "Вена", new String[]{"vienna", "вена", "вене", "австрия", "австрии"});
        putZone("Europe/Zurich", "Цюрих", new String[]{"zurich", "цюрих", "цюрихе", "женева", "женеве", "швейцария", "швейцарии"});
        putZone("Europe/Lisbon", "Лиссабон", new String[]{"lisbon", "лиссабон", "лиссабоне", "португалия", "португалии"});
        putZone("Europe/Athens", "Афины", new String[]{"athens", "афины", "афинах", "греция", "греции", "кипр", "кипре"});
        putZone("Europe/Stockholm", "Стокгольм", new String[]{"stockholm", "стокгольм", "стокгольме", "осло", "oslo", "копенгаген", "copenhagen"});
        putZone("Europe/Helsinki", "Хельсинки", new String[]{"helsinki", "хельсинки", "рига", "риге", "таллин", "таллине", "вильнюс", "вильнюсе"});
        putZone("Europe/London", "Лондон", new String[]{"london", "лондон", "лондоне", "bst", "uk", "англия", "англии", "британия", "британии"});
        putZone("America/New_York", "Нью-Йорк", new String[]{"ny", "nyc", "est", "edt", "нью-йорк", "нью-йорке", "ньюйорк", "ньюйорке", "вашингтон", "вашингтоне", "майами", "бостон", "бостоне"});
        putZone("America/Los_Angeles", "Лос-Анджелес", new String[]{"la", "pst", "pdt", "sf", "лос-анджелес", "лос-анджелесе", "сан-франциско", "сиэтл", "сиэтле", "калифорния", "калифорнии"});
        putZone("America/Chicago", "Чикаго", new String[]{"cst", "cdt", "chicago", "чикаго", "техас", "техасе"});
        putZone("America/Toronto", "Торонто", new String[]{"toronto", "торонто", "ванкувер"});
        putZone("America/Mexico_City", "Мехико", new String[]{"mexico", "мехико", "мексика", "мексике"});
        putZone("America/Sao_Paulo", "Сан-Паулу", new String[]{"brt", "сан-паулу", "рио", "бразилия", "бразилии"});
        putZone("America/Argentina/Buenos_Aires", "Буэнос-Айрес", new String[]{"buenos-aires", "буэнос-айрес", "буэнос-айресе", "аргентина", "аргентине"});
        putZone("Asia/Tokyo", "Токио", new String[]{"tokyo", "токио", "jst", "япония", "японии", "осака", "осаке"});
        putZone("Asia/Seoul", "Сеул", new String[]{"seoul", "сеул", "сеуле", "kst", "корея", "корее"});
        putZone("Asia/Shanghai", "Пекин", new String[]{"beijing", "пекин", "пекине", "cst_cn", "shanghai", "шанхай", "шанхае", "китай", "китае"});
        putZone("Asia/Hong_Kong", "Гонконг", new String[]{"hk", "hkt", "гонконг", "гонконге"});
        putZone("Asia/Singapore", "Сингапур", new String[]{"sg", "sgt", "сингапур", "сингапуре"});
        putZone("Asia/Kolkata", "Индия", new String[]{"ist", "дели", "мумбаи", "индия", "индии", "гоа"});
        putZone("Asia/Dubai", "Дубай", new String[]{"dubai", "дубай", "дубае", "gst", "оаэ", "абу-даби"});
        putZone("Asia/Jerusalem", "Тель-Авив", new String[]{"jerusalem", "иерусалим", "иерусалиме", "тель-авив", "тель-авиве", "израиль", "израиле"});
        putZone("Africa/Cairo", "Каир", new String[]{"cairo", "каир", "каире", "египет", "египте"});
        putZone("Asia/Almaty", "Алматы", new String[]{"almaty", "алматы", "astana", "астана", "астане", "казахстан", "казахстане"});
        putZone("Asia/Tashkent", "Ташкент", new String[]{"tashkent", "ташкент", "ташкенте", "узбекистан", "узбекистане", "самарканд"});
        putZone("Asia/Bishkek", "Бишкек", new String[]{"bishkek", "бишкек", "бишкеке", "кыргызстан"});
        putZone("Asia/Baku", "Баку", new String[]{"baku", "баку", "азербайджан"});
        putZone("Europe/Kyiv", "Киев", new String[]{"kyiv", "kiev", "киев", "киеве"});
        putZone("Europe/Minsk", "Минск", new String[]{"minsk", "минск", "минске", "беларусь", "беларуси"});
        putZone("Asia/Yekaterinburg", "Екб", new String[]{"ekb", "екб", "екатеринбург", "екатеринбурге", "yekaterinburg"});
        putZone("Asia/Novosibirsk", "Нск", new String[]{"nsk", "нск", "новосибирск", "новосибирске", "novosibirsk"});
        putZone("Asia/Krasnoyarsk", "Крск", new String[]{"krsk", "красноярск", "красноярске"});
        putZone("Asia/Irkutsk", "Ирк", new String[]{"irk", "иркутск", "иркутске"});
        putZone("Asia/Vladivostok", "Владивосток", new String[]{"vvo", "владивосток", "владивостоке", "vladivostok", "хабаровск", "хабаровске"});
        putZone("Europe/Kaliningrad", "Калининград", new String[]{"klgd", "калининград", "калининграде"});
        putZone("Europe/Samara", "Самара", new String[]{"samara", "самара", "самаре"});
        putZone("Europe/Istanbul", "Стамбул", new String[]{"istanbul", "стамбул", "стамбуле", "анталья", "анталье", "турция", "турции", "trt"});
        putZone("Asia/Bangkok", "Бангкок", new String[]{"bangkok", "бангкок", "бангкоке", "ict", "пхукет", "пхукете", "таиланд", "таиланде"});
        putZone("Asia/Makassar", "Бали", new String[]{"bali", "бали", "денпасар"});
        putZone("Asia/Ho_Chi_Minh", "Хошимин", new String[]{"hcmc", "вьетнам", "вьетнаме", "ханой", "ханое", "нячанг"});
        putZone("Asia/Tbilisi", "Тбилиси", new String[]{"tbilisi", "тбилиси", "батуми", "грузия", "грузии"});
        putZone("Asia/Yerevan", "Ереван", new String[]{"yerevan", "ереван", "ереване", "армения", "армении"});
        putZone("Europe/Warsaw", "Варшава", new String[]{"warsaw", "варшава", "варшаве", "польша", "польше"});
        putZone("Europe/Prague", "Прага", new String[]{"prague", "прага", "праге", "чехия", "чехии"});
        putZone("Europe/Belgrade", "Белград", new String[]{"belgrade", "белград", "белграде", "сербия", "сербии"});
        putZone("Australia/Sydney", "Сидней", new String[]{"sydney", "сидней", "сиднее", "мельбурн", "мельбурне", "aest"});
        regCurr("USD", 1.0d, "$", new String[]{"$", "usd", "dollar", "dollars", "доллар", "доллара", "долларов", "доллары", "долларах", "бакс", "бакса", "баксов", "баксы", "уе", "у.е."});
        regCurr("EUR", 0.94d, "€", new String[]{"€", "eur", "euro", "euros", "евро"});
        regCurr("GBP", 0.79d, "£", new String[]{"£", "gbp", "sterling", "фунт_стерлингов", "фунтов_стерлингов"});
        regCurr("CHF", 0.885d, "CHF", new String[]{"chf", "франк", "франка", "франков", "шв.франк"});
        regCurr("JPY", 153.5d, "¥", new String[]{"¥", "jpy", "yen", "иена", "иены", "иен", "йена", "йены", "йен"});
        regCurr("CNY", 7.25d, "¥", new String[]{"cny", "rmb", "yuan", "юань", "юаня", "юаней"});
        regCurr("RUB", 97.5d, "₽", new String[]{"₽", "rub", "rur", "руб", "руб.", "рубли", "рубль", "рубля", "рублей", "рублю", "рублем", "рублём", "рублях", "р", "р.", "деревянных"});
        regCurr("UAH", 41.6d, "₴", new String[]{"₴", "uah", "грн", "грн.", "гривна", "гривны", "гривен", "гривну"});
        regCurr("KZT", 498.0d, "₸", new String[]{"₸", "kzt", "тенге", "тг", "тг."});
        regCurr("BYN", 3.33d, "Br", new String[]{"byn", "byr", "бел.руб", "белруб", "б.р."});
        regCurr("UZS", 12860.0d, "сум", new String[]{"uzs", "сум", "сума", "сумов"});
        regCurr("KGS", 86.8d, "сом", new String[]{"kgs", "сом", "сома", "сомов"});
        regCurr("TJS", 10.9d, "SM", new String[]{"tjs", "сомони"});
        regCurr("TMT", 3.5d, "TMT", new String[]{"tmt", "манат_тм"});
        regCurr("AZN", 1.7d, "₼", new String[]{"₼", "azn", "манат", "маната", "манатов"});
        regCurr("GEL", 2.74d, "₾", new String[]{"₾", "gel", "лари"});
        regCurr("AMD", 393.0d, "֏", new String[]{"֏", "amd", "драм", "драма", "драмов"});
        regCurr("MDL", 18.2d, "MDL", new String[]{"mdl", "молд.лей", "леев"});
        regCurr("PLN", 4.06d, "zł", new String[]{"pln", "zł", "zl", "zloty", "злотый", "злотых", "злота"});
        regCurr("CZK", 23.8d, "Kč", new String[]{"czk", "kč", "kc", "koruna", "чеш.крона", "крон", "крона", "кроны"});
        regCurr("HUF", 386.0d, "Ft", new String[]{"huf", "ft", "forint", "форинт", "форинта", "форинтов"});
        regCurr("RON", 4.68d, "lei", new String[]{"ron", "lei", "рум.лей"});
        regCurr("BGN", 1.84d, "лв", new String[]{"bgn", "лв", "лев", "лева", "левов"});
        regCurr("RSD", 110.0d, "дин.", new String[]{"rsd", "дин", "динар", "динара", "динаров"});
        regCurr("SEK", 10.9d, "kr", new String[]{"sek", "kr", "шв.крона"});
        regCurr("NOK", 11.1d, "kr", new String[]{"nok", "норв.крона"});
        regCurr("DKK", 7.01d, "kr", new String[]{"dkk", "дат.крона"});
        regCurr("ISK", 138.0d, "kr", new String[]{"isk", "исл.крона"});
        regCurr("ALL", 93.0d, "ALL", new String[]{"all", "лек", "леков"});
        regCurr("MKD", 57.8d, "ден", new String[]{"mkd", "денар"});
        regCurr("BAM", 1.84d, "KM", new String[]{"bam"});
        regCurr("TRY", 34.9d, "₺", new String[]{"₺", "try", "tl", "lira", "лир", "лира", "лиры"});
        regCurr("AED", 3.6725d, "AED", new String[]{"aed", "dh", "dhs", "дирхам", "дирхама", "дирхамов"});
        regCurr("SAR", 3.75d, "SAR", new String[]{"sar", "риял", "рияла", "риялов", "риал"});
        regCurr("ILS", 3.72d, "₪", new String[]{"₪", "ils", "nis", "шекель", "шекеля", "шекелей"});
        regCurr("QAR", 3.64d, "QAR", new String[]{"qar", "катар.риял"});
        regCurr("KWD", 0.307d, "KWD", new String[]{"kwd", "кув.динар"});
        regCurr("BHD", 0.376d, "BHD", new String[]{"bhd", "бахр.динар"});
        regCurr("OMR", 0.385d, "OMR", new String[]{"omr", "оман.риал"});
        regCurr("JOD", 0.709d, "JOD", new String[]{"jod", "иорд.динар"});
        regCurr("IQD", 1310.0d, "IQD", new String[]{"iqd", "ирак.динар"});
        regCurr("IRR", 42100.0d, "IRR", new String[]{"irr", "иран.риал"});
        regCurr("LBP", 89500.0d, "LBP", new String[]{"lbp"});
        regCurr("SYP", 13000.0d, "SYP", new String[]{"syp"});
        regCurr("YER", 250.0d, "YER", new String[]{"yer"});
        regCurr("EGP", 49.6d, "E£", new String[]{"e£", "egp", "ег.фунт"});
        regCurr("MAD", 10.0d, "MAD", new String[]{"mad", "мар.дирхам"});
        regCurr("DZD", 134.0d, "DZD", new String[]{"dzd"});
        regCurr("TND", 3.14d, "TND", new String[]{"tnd"});
        regCurr("LYD", 4.86d, "LYD", new String[]{"lyd"});
        regCurr("KRW", 1405.0d, "₩", new String[]{"₩", "krw", "won", "вон", "вона", "воны"});
        regCurr("INR", 84.5d, "₹", new String[]{"₹", "inr", "rupee", "rupees", "рупия", "рупии", "рупий"});
        regCurr("THB", 34.5d, "฿", new String[]{"฿", "thb", "baht", "бат", "бата", "батов"});
        regCurr("VND", 25400.0d, "₫", new String[]{"₫", "vnd", "dong", "донг", "донга", "донгов"});
        regCurr("IDR", 15900.0d, "Rp", new String[]{"idr", "rp", "rupiah", "инд.рупия"});
        regCurr("MYR", 4.46d, "RM", new String[]{"myr", "rm", "ringgit", "ринггит", "ринггитов"});
        regCurr("SGD", 1.34d, "S$", new String[]{"s$", "sgd", "синг.доллар"});
        regCurr("HKD", 7.78d, "HK$", new String[]{"hk$", "hkd", "гонк.доллар"});
        regCurr("TWD", 32.5d, "NT$", new String[]{"nt$", "twd", "ntd", "тайв.доллар"});
        regCurr("PHP", 58.7d, "₱", new String[]{"₱", "php", "фил.песо"});
        regCurr("PKR", 278.0d, "₨", new String[]{"₨", "pkr", "пак.рупия"});
        regCurr("BDT", 119.5d, "৳", new String[]{"৳", "bdt", "taka", "така"});
        regCurr("LKR", 291.0d, "LKR", new String[]{"lkr", "шрил.рупия"});
        regCurr("NPR", 135.0d, "NPR", new String[]{"npr", "непал.рупия"});
        regCurr("MNT", 3410.0d, "₮", new String[]{"₮", "mnt", "тугрик", "тугрика", "тугриков"});
        regCurr("MMK", 2100.0d, "MMK", new String[]{"mmk", "кьят"});
        regCurr("KHR", 4060.0d, "KHR", new String[]{"khr", "риель"});
        regCurr("LAK", 21900.0d, "₭", new String[]{"₭", "lak", "кип"});
        regCurr("BND", 1.34d, "BND", new String[]{"bnd"});
        regCurr("MOP", 8.01d, "MOP", new String[]{"mop"});
        regCurr("MVR", 15.4d, "MVR", new String[]{"mvr", "руфия"});
        regCurr("AFN", 68.5d, "AFN", new String[]{"afn", "афгани"});
        regCurr("AUD", 1.54d, "A$", new String[]{"a$", "aud", "австр.доллар"});
        regCurr("NZD", 1.7d, "NZ$", new String[]{"nz$", "nzd", "новозел.доллар"});
        regCurr("FJD", 2.27d, "FJD", new String[]{"fjd"});
        regCurr("PGK", 3.98d, "PGK", new String[]{"pgk"});
        regCurr("CAD", 1.4d, "C$", new String[]{"c$", "cad", "кан.доллар"});
        regCurr("MXN", 20.3d, "MXN", new String[]{"mxn", "мекс.песо", "песо"});
        regCurr("BRL", 5.82d, "R$", new String[]{"r$", "brl", "real", "reais", "реал", "реала", "реалов"});
        regCurr("ARS", 1010.0d, "ARS", new String[]{"ars", "арг.песо"});
        regCurr("CLP", 975.0d, "CLP", new String[]{"clp", "чил.песо"});
        regCurr("COP", 4410.0d, "COP", new String[]{"cop", "колумб.песо"});
        regCurr("PEN", 3.77d, "S/", new String[]{"s/", "pen", "соль", "солей"});
        regCurr("UYU", 42.8d, "UYU", new String[]{"uyu"});
        regCurr("PYG", 7800.0d, "₲", new String[]{"₲", "pyg", "гуарани"});
        regCurr("BOB", 6.91d, "BOB", new String[]{"bob", "боливиано"});
        regCurr("VES", 46.5d, "VES", new String[]{"ves", "боливар"});
        regCurr("CRC", 509.0d, "₡", new String[]{"₡", "crc", "колон"});
        regCurr("DOP", 60.3d, "DOP", new String[]{"dop"});
        regCurr("GTQ", 7.72d, "GTQ", new String[]{"gtq", "кетсаль"});
        regCurr("HNL", 25.2d, "HNL", new String[]{"hnl"});
        regCurr("NIO", 36.8d, "NIO", new String[]{"nio"});
        regCurr("PAB", 1.0d, "PAB", new String[]{"pab", "бальбоа"});
        regCurr("JMD", 158.0d, "JMD", new String[]{"jmd"});
        regCurr("TTD", 6.78d, "TTD", new String[]{"ttd"});
        regCurr("BSD", 1.0d, "BSD", new String[]{"bsd"});
        regCurr("BBD", 2.0d, "BBD", new String[]{"bbd"});
        regCurr("CUP", 24.0d, "CUP", new String[]{"cup"});
        regCurr("HTG", 131.0d, "HTG", new String[]{"htg"});
        regCurr("SRD", 35.4d, "SRD", new String[]{"srd"});
        regCurr("GYD", 209.0d, "GYD", new String[]{"gyd"});
        regCurr("BZD", 2.0d, "BZD", new String[]{"bzd"});
        regCurr("AWG", 1.79d, "AWG", new String[]{"awg"});
        regCurr("ANG", 1.79d, "ANG", new String[]{"ang"});
        regCurr("XCD", 2.7d, "XCD", new String[]{"xcd"});
        regCurr("ZAR", 18.1d, "R", new String[]{"zar", "rand", "рэнд", "рэнда", "рэндов", "ранд"});
        regCurr("NGN", 1680.0d, "₦", new String[]{"₦", "ngn", "naira", "найра"});
        regCurr("KES", 129.5d, "KSh", new String[]{"kes", "ksh", "шиллинг"});
        regCurr("GHS", 15.8d, "₵", new String[]{"₵", "ghs", "седи"});
        regCurr("ETB", 123.0d, "ETB", new String[]{"etb", "быр"});
        regCurr("TZS", 2650.0d, "TZS", new String[]{"tzs"});
        regCurr("UGX", 3680.0d, "UGX", new String[]{"ugx"});
        regCurr("RWF", 1380.0d, "RWF", new String[]{"rwf"});
        regCurr("ZMW", 27.2d, "ZMW", new String[]{"zmw"});
        regCurr("BWP", 13.7d, "BWP", new String[]{"bwp", "пула"});
        regCurr("MUR", 46.6d, "MUR", new String[]{"mur"});
        regCurr("SCR", 13.9d, "SCR", new String[]{"scr"});
        regCurr("XOF", 616.0d, "CFA", new String[]{"xof", "cfa"});
        regCurr("XAF", 616.0d, "FCFA", new String[]{"xaf", "fcfa"});
        regCurr("XPF", 112.0d, "XPF", new String[]{"xpf"});
        regCurr("AOA", 915.0d, "AOA", new String[]{"aoa"});
        regCurr("MZN", 63.9d, "MZN", new String[]{"mzn"});
        regCurr("NAD", 18.1d, "NAD", new String[]{"nad"});
        regCurr("MWK", 1735.0d, "MWK", new String[]{"mwk"});
        regCurr("BIF", 2910.0d, "BIF", new String[]{"bif"});
        regCurr("CDF", 2850.0d, "CDF", new String[]{"cdf"});
        regCurr("DJF", 177.7d, "DJF", new String[]{"djf"});
        regCurr("GMD", 71.5d, "GMD", new String[]{"gmd"});
        regCurr("GNF", 8630.0d, "GNF", new String[]{"gnf"});
        regCurr("LSL", 18.1d, "LSL", new String[]{"lsl"});
        regCurr("MGA", 4660.0d, "MGA", new String[]{"mga"});
        regCurr("MRU", 39.8d, "MRU", new String[]{"mru"});
        regCurr("SLL", 22600.0d, "SLL", new String[]{"sll"});
        regCurr("SOS", 571.0d, "SOS", new String[]{"sos"});
        regCurr("SSP", 3200.0d, "SSP", new String[]{"ssp"});
        regCurr("SDG", 601.0d, "SDG", new String[]{"sdg"});
        regCurr("SZL", 18.1d, "SZL", new String[]{"szl"});
        regCurr("CVE", 103.6d, "CVE", new String[]{"cve"});
        regNonFiat("USDT", 1.0d, "USDT", new String[]{"usdt", "тезер"});
        regNonFiat("USDC", 1.0d, "USDC", new String[]{"usdc"});
        regNonFiat("DAI", 1.0d, "DAI", new String[]{"dai"});
        regNonFiat("TON", 0.17857142857142858d, "TON", new String[]{"ton", "toncoin", "тон", "тона", "тонов"});
        regNonFiat("BTC", 1.0638297872340426E-5d, "BTC", new String[]{"btc", "bitcoin", "биткоин", "биткоина", "биткоинов", "биток"});
        regNonFiat("ETH", 2.9850746268656717E-4d, "ETH", new String[]{"eth", "ethereum", "эфир", "эфира", "эфиров"});
        regNonFiat("SOL", 0.00425531914893617d, "SOL", new String[]{"sol", "solana", "солана"});
        regNonFiat("BNB", 0.0015625d, "BNB", new String[]{"bnb"});
        regNonFiat("XRP", 0.6896551724137931d, "XRP", new String[]{"xrp", "рипл"});
        regNonFiat("DOGE", 2.564102564102564d, "DOGE", new String[]{"doge", "доги"});
        regNonFiat("TRX", 5.0d, "TRX", new String[]{"trx", "трон"});
        regNonFiat("LTC", 0.01020408163265306d, "LTC", new String[]{"ltc", "лайткоин"});
        regNonFiat("ADA", 1.0204081632653061d, "ADA", new String[]{"ada", "кардано"});
        regNonFiat("AVAX", 0.024390243902439025d, "AVAX", new String[]{"avax"});
        regNonFiat("LINK", 0.05555555555555555d, "LINK", new String[]{"link"});
        regNonFiat("DOT", 0.12195121951219513d, "DOT", new String[]{"dot"});
        regNonFiat("NOT", 117.6470588235294d, "NOT", new String[]{"notcoin", "ноткоин"});
        regNonFiat("XTR", 55.55555555555556d, "★", new String[]{"★", "xtr", "stars", "star", "звезд", "звёзд", "звезды", "звёзды", "звезда"});
        regNonFiat("XAU", 3.773584905660377E-4d, "XAU", new String[]{"xau", "унц.золота"});
        regNonFiat("XAG", 0.03225806451612903d, "XAG", new String[]{"xag", "унц.серебра"});
        UNITS = new HashMap();
        regUnit("len", 1000.0d, "км", "mi", "mi", new String[]{"km", "км", "километр", "километра", "километров", "километрах"});
        regUnit("len", 1.0d, "м", "ft", "ft", new String[]{"m", "м", "метр", "метра", "метров", "метрах"});
        regUnit("len", 0.01d, "см", "in", "in", new String[]{"cm", "см", "сантиметр", "сантиметра", "сантиметров", "сантиметрах"});
        regUnit("len", 0.001d, "мм", "in", "in", new String[]{"mm", "мм", "миллиметр", "миллиметров"});
        regUnit("len", 1609.344d, "миль", "km", "km", new String[]{"mi", "mile", "miles", "миля", "мили", "миль", "милях"});
        regUnit("len", 0.3048d, "фт", "m", "m", new String[]{"ft", "foot", "feet", "фут", "фута", "футов", "футах"});
        regUnit("len", 0.0254d, "дюйм.", "cm", "cm", new String[]{"in", "inch", "inches", "дюйм", "дюйма", "дюймов", "дюймах"});
        regUnit("len", 0.9144d, "ярд.", "m", "m", new String[]{"yd", "yard", "yards", "ярд", "ярдов"});
        regUnit("mass", 1000000.0d, "т", "lb", "lb", new String[]{"t", "tonn", "тонна", "тонны", "тонн"});
        regUnit("mass", 1000.0d, "кг", "lb", "lb", new String[]{"kg", "кг", "килограмм", "килограмма", "килограммов"});
        regUnit("mass", 1.0d, "г", "oz", "oz", new String[]{"g", "г", "гр", "грамм", "грамма", "граммов"});
        regUnit("mass", 453.59237d, "фунт.", "kg", "kg", new String[]{"lb", "lbs", "pound", "pounds", "фунт", "фунта", "фунтов"});
        regUnit("mass", 28.349523125d, "унц.", "g", "g", new String[]{"oz", "ounce", "ounces", "унция", "унции", "унций"});
        regUnit("temp", 1.0d, "°C", "f", "f", new String[]{"c", "с", "celsius", "цельсий", "цельсия"});
        regUnit("temp", 2.0d, "°F", "c", "c", new String[]{"f", "ф", "fahrenheit", "фаренгейт", "фаренгейта"});
        regUnit("temp", 3.0d, "K", "c", "f", new String[]{"k", "kelvin", "кельвин"});
        regUnit("vol", 1.0d, "л", "gal", "gal", new String[]{"l", "л", "литр", "литра", "литров"});
        regUnit("vol", 0.001d, "мл", "floz", "floz", new String[]{"ml", "мл", "миллилитр", "миллилитров"});
        regUnit("vol", 3.785411784d, "гал.", "l", "l", new String[]{"gal", "gallon", "gallons", "галлон", "галлона", "галлонов"});
        regUnit("vol", 0.0295735296d, "fl oz", "ml", "ml", new String[]{"floz", "oz_fl"});
        regUnit("vol", 0.236588d, "стак.", "ml", "floz", new String[]{"cup", "cups", "стакан", "стакана", "стаканов"});
        regUnit("vol", 0.0147868d, "ст.л.", "ml", "floz", new String[]{"tbsp", "ст.л"});
        regUnit("vol", 0.00492892d, "ч.л.", "ml", "floz", new String[]{"tsp", "ч.л"});
        regUnit("area", 1.0d, "м²", "sqft", "sqft", new String[]{"m2", "м2", "м²", "кв.м"});
        regUnit("area", 10000.0d, "га", "acre", "acre", new String[]{"ha", "га", "гектар", "гектаров"});
        regUnit("area", 100.0d, "сот.", "m2", "sqft", new String[]{"сотка", "сотки", "соток"});
        regUnit("area", 4046.85642d, "акр.", "ha", "ha", new String[]{"acre", "acres", "акр", "акра", "акров"});
        regUnit("area", 0.09290304d, "ft²", "m2", "m2", new String[]{"sqft", "ft2", "кв.фут"});
        regUnit("speed", 0.2777777777777778d, "км/ч", "mph", "mph", new String[]{"km/h", "kmh", "км/ч", "кмч"});
        regUnit("speed", 0.44704d, "миль/ч", "km/h", "km/h", new String[]{"mph", "миль/ч"});
        regUnit("speed", 1.0d, "м/с", "km/h", "mph", new String[]{"m/s", "мс", "м/с"});
        regUnit("speed", 0.514444d, "узл.", "km/h", "mph", new String[]{"kt", "knots", "узел", "узла", "узлов"});
        regUnit("data", 1048576.0d, "ТБ", "gb", "gb", new String[]{"tb", "тб", "терабайт"});
        regUnit("data", 1024.0d, "ГБ", "mb", "mb", new String[]{"gb", "гб", "гигабайт"});
        regUnit("data", 1.0d, "МБ", "gb", "gb", new String[]{"mb", "мб", "мегабайт"});
        regUnit("power", 1.0d, "кВт", "hp", "hp", new String[]{"kw", "квт", "киловатт"});
        regUnit("power", 0.73549875d, "л.с.", "kw", "kw", new String[]{"hp", "лс", "л.с", "л.с."});
        regUnit("press", 1.0d, "бар", "psi", "psi", new String[]{"bar", "бар"});
        regUnit("press", 1.01325d, "атм", "bar", "psi", new String[]{"atm", "атм"});
        regUnit("press", 0.0689476d, "psi", "bar", "bar", new String[]{"psi"});
        regUnit("energy", 1.0d, "ккал", "kj", "kj", new String[]{"kcal", "ккал", "кал"});
        regUnit("energy", 0.239006d, "кДж", "kcal", "kcal", new String[]{"kj", "кдж"});
        regUnit("fuel", 1.0d, "л/100км", "mpg", "mpg", new String[]{"л/100км", "l/100km"});
        regUnit("fuel", 2.0d, "mpg", "л/100км", "л/100км", new String[]{"mpg"});
    }

    private static void putZone(String r4, String r5, String... r6) {
        ZONE_LABELS.put(r4, r5);
        int r7 = r6.length;
        int r0 = 0;
    L3:
        if (r0 >= r7) goto L5;
        String r1 = r6[r0];
        ZONE_ALIASES.put(r1.toLowerCase(Locale.ROOT), r4);
        r0 = r0 + 1;
        goto L3
    }

    private static void regCurr(String r2, double r3, String r5, String... r6) {
        USD_RATES.put(r2, Double.valueOf(r3));
        CURR_SYMBOLS.put(r2, r5);
        CURR_ALIASES.put(r2.toLowerCase(Locale.ROOT), r2);
        int r4 = r6.length;
        int r7 = 0;
    L3:
        if (r7 >= r4) goto L5;
        String r8 = r6[r7];
        CURR_ALIASES.put(r8.toLowerCase(Locale.ROOT), r2);
        r7 = r7 + 1;
        goto L3
    }

    private static void regNonFiat(String r1, double r2, String r4, String... r5) {
        NON_FIAT_CODES.add(r1);
        regCurr(r1, r2, r4, r5);
    }

    private static void ensureFreshRatesAsync() {
        long r0 = System.currentTimeMillis();
        if ((r0 - lastRatesFetchMs) >= 21600000) goto L5;
        return;
    L5:
        lastRatesFetchMs = r0;
        Utilities.globalQueue.postRunnable(new IosgramInlineCalc$$ExternalSyntheticLambda1());
    }

    static /* synthetic */ void lambda$ensureFreshRatesAsync$0() {
        String r1 = IosgramConfig.prefs().getString("inline_calc_rates_json", null);     // Catch: Throwable -> L15
        if (TextUtils.isEmpty(r1) == true) goto L6;
        applyRatesJson(new JSONObject(r1));     // Catch: Throwable -> L15
    L6:
        String r2 = IosgramHttp.getString("https://open.er-api.com/v6/latest/USD", 4500, 160000);     // Catch: Throwable -> L15
        if (TextUtils.isEmpty(r2) == true) goto L11;
        JSONObject r3 = new JSONObject(r2).optJSONObject("rates");     // Catch: Throwable -> L15
        if (r3 == null) goto L11;
        applyRatesJson(r3);     // Catch: Throwable -> L15
        IosgramConfig.prefs().edit().putString("inline_calc_rates_json", r3.toString()).apply();     // Catch: Throwable -> L15
    L11:
        String r0 = IosgramHttp.getString("https://api.coingecko.com/api/v3/simple/price?ids=the-open-network,bitcoin,ethereum,solana,binancecoin,ripple,dogecoin,tron,litecoin,cardano,avalanche-2,chainlink,polkadot,notcoin&vs_currencies=usd", 4500, 64000);     // Catch: Throwable -> L15
        if (TextUtils.isEmpty(r0) == true) goto L18;
        JSONObject r4 = new JSONObject(r0);     // Catch: Throwable -> L15
        updateCrypto("TON", r4.optJSONObject("the-open-network"));     // Catch: Throwable -> L15
        updateCrypto("BTC", r4.optJSONObject("bitcoin"));     // Catch: Throwable -> L15
        updateCrypto("ETH", r4.optJSONObject("ethereum"));     // Catch: Throwable -> L15
        updateCrypto("SOL", r4.optJSONObject("solana"));     // Catch: Throwable -> L15
        updateCrypto("BNB", r4.optJSONObject("binancecoin"));     // Catch: Throwable -> L15
        updateCrypto("XRP", r4.optJSONObject("ripple"));     // Catch: Throwable -> L15
        updateCrypto("DOGE", r4.optJSONObject("dogecoin"));     // Catch: Throwable -> L15
        updateCrypto("TRX", r4.optJSONObject("tron"));     // Catch: Throwable -> L15
        updateCrypto("LTC", r4.optJSONObject("litecoin"));     // Catch: Throwable -> L15
        updateCrypto("ADA", r4.optJSONObject("cardano"));     // Catch: Throwable -> L15
        updateCrypto("AVAX", r4.optJSONObject("avalanche-2"));     // Catch: Throwable -> L15
        updateCrypto("LINK", r4.optJSONObject("chainlink"));     // Catch: Throwable -> L15
        updateCrypto("DOT", r4.optJSONObject("polkadot"));     // Catch: Throwable -> L15
        updateCrypto("NOT", r4.optJSONObject("notcoin"));     // Catch: Throwable -> L15
        return;
    L18:
        return;
    }

    private static void updateCrypto(String r5, JSONObject r6) {
        if (r6 == null) goto L7;
        double r3 = r6.optDouble("usd", 0.0d);
        if (r3 <= 0.0d) goto L8;
        USD_RATES.put(r5, Double.valueOf(1.0d / r3));
        return;
    L8:
        return;
    }

    private static void applyRatesJson(JSONObject r7) {
        Iterator<String> r0 = r7.keys();
    L4:
        if (r0.hasNext() == false) goto L14;
        String r1 = r0.next();
        if (r1 == null) goto L4;
        String r2 = r1.toUpperCase(Locale.ROOT);
        if (NON_FIAT_CODES.contains(r2) == true) goto L4;
        double r5 = r7.optDouble(r1, 0.0d);
        if (r5 <= 0.0d) goto L4;
        USD_RATES.put(r2, Double.valueOf(r5));
        HashMap<String, String> r3 = CURR_SYMBOLS;
        if (r3.containsKey(r2) == true) goto L4;
        r3.put(r2, r2);
        CURR_ALIASES.put(r2.toLowerCase(Locale.ROOT), r2);
        goto L4
    }

    public static String regionalCurrency() {
        String r0 = IosgramPhoneCountry.currentUserIso2();
        r0.hashCode();
        byte r2 = -1;
        switch(r0.hashCode()) {
            case 2084: goto L282;
            case 2092: goto L279;
            case 2097: goto L276;
            case 2099: goto L273;
            case 2100: goto L270;
            case 2105: goto L267;
            case 2114: goto L264;
            case 2115: goto L261;
            case 2117: goto L258;
            case 2118: goto L255;
            case 2128: goto L252;
            case 2135: goto L249;
            case 2142: goto L246;
            case 2149: goto L243;
            case 2153: goto L240;
            case 2155: goto L237;
            case 2156: goto L234;
            case 2166: goto L231;
            case 2167: goto L228;
            case 2177: goto L225;
            case 2183: goto L222;
            case 2206: goto L219;
            case 2208: goto L216;
            case 2210: goto L213;
            case 2222: goto L210;
            case 2243: goto L207;
            case 2252: goto L204;
            case 2267: goto L201;
            case 2270: goto L198;
            case 2273: goto L195;
            case 2283: goto L192;
            case 2307: goto L189;
            case 2314: goto L186;
            case 2317: goto L183;
            case 2331: goto L180;
            case 2332: goto L177;
            case 2339: goto L174;
            case 2341: goto L171;
            case 2344: goto L168;
            case 2345: goto L165;
            case 2346: goto L162;
            case 2347: goto L159;
            case 2373: goto L156;
            case 2374: goto L153;
            case 2394: goto L150;
            case 2396: goto L147;
            case 2407: goto L144;
            case 2412: goto L141;
            case 2415: goto L138;
            case 2429: goto L135;
            case 2431: goto L132;
            case 2440: goto L129;
            case 2441: goto L126;
            case 2442: goto L123;
            case 2452: goto L120;
            case 2455: goto L117;
            case 2465: goto L114;
            case 2471: goto L111;
            case 2475: goto L108;
            case 2476: goto L105;
            case 2489: goto L102;
            case 2494: goto L99;
            case 2497: goto L96;
            case 2498: goto L93;
            case 2508: goto L90;
            case 2526: goto L87;
            case 2545: goto L84;
            case 2549: goto L81;
            case 2552: goto L78;
            case 2555: goto L75;
            case 2556: goto L72;
            case 2564: goto L69;
            case 2576: goto L66;
            case 2621: goto L63;
            case 2625: goto L60;
            case 2627: goto L57;
            case 2638: goto L54;
            case 2642: goto L51;
            case 2644: goto L48;
            case 2646: goto L45;
            case 2648: goto L42;
            case 2659: goto L39;
            case 2676: goto L36;
            case 2678: goto L33;
            case 2681: goto L30;
            case 2686: goto L27;
            case 2691: goto L24;
            case 2700: goto L21;
            case 2718: goto L18;
            case 2724: goto L15;
            case 2725: goto L12;
            case 2744: goto L9;
            case 2855: goto L6;
            default: goto L285;
        };
    L6:
        if (r0.equals("ZA") == false) goto L285;
        r2 = 92;
        goto L285
    L9:
        if (r0.equals("VN") == false) goto L285;
        r2 = 91;
        goto L285
    L12:
        if (r0.equals("UZ") == false) goto L285;
        r2 = 90;
        goto L285
    L15:
        if (r0.equals("UY") == false) goto L285;
        r2 = 89;
        goto L285
    L18:
        if (r0.equals("US") == false) goto L285;
        r2 = 88;
        goto L285
    L21:
        if (r0.equals("UA") == false) goto L285;
        r2 = 87;
        goto L285
    L24:
        if (r0.equals("TW") == false) goto L285;
        r2 = 86;
        goto L285
    L27:
        if (r0.equals("TR") == false) goto L285;
        r2 = 85;
        goto L285
    L30:
        if (r0.equals("TM") == false) goto L285;
        r2 = 84;
        goto L285
    L33:
        if (r0.equals("TJ") == false) goto L285;
        r2 = 83;
        goto L285
    L36:
        if (r0.equals("TH") == false) goto L285;
        r2 = 82;
        goto L285
    L39:
        if (r0.equals("SV") == false) goto L285;
        r2 = 81;
        goto L285
    L42:
        if (r0.equals("SK") == false) goto L285;
        r2 = 80;
        goto L285
    L45:
        if (r0.equals("SI") == false) goto L285;
        r2 = 79;
        goto L285
    L48:
        if (r0.equals("SG") == false) goto L285;
        r2 = 78;
        goto L285
    L51:
        if (r0.equals("SE") == false) goto L285;
        r2 = 77;
        goto L285
    L54:
        if (r0.equals("SA") == false) goto L285;
        r2 = 76;
        goto L285
    L57:
        if (r0.equals("RU") == false) goto L285;
        r2 = 75;
        goto L285
    L60:
        if (r0.equals("RS") == false) goto L285;
        r2 = 74;
        goto L285
    L63:
        if (r0.equals("RO") == false) goto L285;
        r2 = 73;
        goto L285
    L66:
        if (r0.equals("QA") == false) goto L285;
        r2 = 72;
        goto L285
    L69:
        if (r0.equals("PT") == false) goto L285;
        r2 = 71;
        goto L285
    L72:
        if (r0.equals("PL") == false) goto L285;
        r2 = 70;
        goto L285
    L75:
        if (r0.equals("PK") == false) goto L285;
        r2 = 69;
        goto L285
    L78:
        if (r0.equals("PH") == false) goto L285;
        r2 = 68;
        goto L285
    L81:
        if (r0.equals("PE") == false) goto L285;
        r2 = 67;
        goto L285
    L84:
        if (r0.equals("PA") == false) goto L285;
        r2 = 66;
        goto L285
    L87:
        if (r0.equals("OM") == false) goto L285;
        r2 = 65;
        goto L285
    L90:
        if (r0.equals("NZ") == false) goto L285;
        r2 = 64;
        goto L285
    L93:
        if (r0.equals("NP") == false) goto L285;
        r2 = 63;
        goto L285
    L96:
        if (r0.equals("NO") == false) goto L285;
        r2 = 62;
        goto L285
    L99:
        if (r0.equals("NL") == false) goto L285;
        r2 = 61;
        goto L285
    L102:
        if (r0.equals("NG") == false) goto L285;
        r2 = 60;
        goto L285
    L105:
        if (r0.equals("MY") == false) goto L285;
        r2 = 59;
        goto L285
    L108:
        if (r0.equals("MX") == false) goto L285;
        r2 = 58;
        goto L285
    L111:
        if (r0.equals("MT") == false) goto L285;
        r2 = 57;
        goto L285
    L114:
        if (r0.equals("MN") == false) goto L285;
        r2 = 56;
        goto L285
    L117:
        if (r0.equals("MD") == false) goto L285;
        r2 = 55;
        goto L285
    L120:
        if (r0.equals("MA") == false) goto L285;
        r2 = 54;
        goto L285
    L123:
        if (r0.equals("LV") == false) goto L285;
        r2 = 53;
        goto L285
    L126:
        if (r0.equals("LU") == false) goto L285;
        r2 = 52;
        goto L285
    L129:
        if (r0.equals("LT") == false) goto L285;
        r2 = 51;
        goto L285
    L132:
        if (r0.equals("LK") == false) goto L285;
        r2 = 50;
        goto L285
    L135:
        if (r0.equals("LI") == false) goto L285;
        r2 = 49;
        goto L285
    L138:
        if (r0.equals("KZ") == false) goto L285;
        r2 = 48;
        goto L285
    L141:
        if (r0.equals("KW") == false) goto L285;
        r2 = 47;
        goto L285
    L144:
        if (r0.equals("KR") == false) goto L285;
        r2 = 46;
        goto L285
    L147:
        if (r0.equals("KG") == false) goto L285;
        r2 = 45;
        goto L285
    L150:
        if (r0.equals("KE") == false) goto L285;
        r2 = 44;
        goto L285
    L153:
        if (r0.equals("JP") == false) goto L285;
        r2 = 43;
        goto L285
    L156:
        if (r0.equals("JO") == false) goto L285;
        r2 = 42;
        goto L285
    L159:
        if (r0.equals("IT") == false) goto L285;
        r2 = 41;
        goto L285
    L162:
        if (r0.equals("IS") == false) goto L285;
        r2 = 40;
        goto L285
    L165:
        if (r0.equals("IR") == false) goto L285;
        r2 = 39;
        goto L285
    L168:
        if (r0.equals("IQ") == false) goto L285;
        r2 = 38;
        goto L285
    L171:
        if (r0.equals("IN") == false) goto L285;
        r2 = 37;
        goto L285
    L174:
        if (r0.equals("IL") == false) goto L285;
        r2 = 36;
        goto L285
    L177:
        if (r0.equals("IE") == false) goto L285;
        r2 = 35;
        goto L285
    L180:
        if (r0.equals("ID") == false) goto L285;
        r2 = 34;
        goto L285
    L183:
        if (r0.equals("HU") == false) goto L285;
        r2 = 33;
        goto L285
    L186:
        if (r0.equals("HR") == false) goto L285;
        r2 = 32;
        goto L285
    L189:
        if (r0.equals("HK") == false) goto L285;
        r2 = 31;
        goto L285
    L192:
        if (r0.equals("GR") == false) goto L285;
        r2 = 30;
        goto L285
    L195:
        if (r0.equals("GH") == false) goto L285;
        r2 = 29;
        goto L285
    L198:
        if (r0.equals("GE") == false) goto L285;
        r2 = 28;
        goto L285
    L201:
        if (r0.equals("GB") == false) goto L285;
        r2 = 27;
        goto L285
    L204:
        if (r0.equals("FR") == false) goto L285;
        r2 = 26;
        goto L285
    L207:
        if (r0.equals("FI") == false) goto L285;
        r2 = 25;
        goto L285
    L210:
        if (r0.equals("ES") == false) goto L285;
        r2 = 24;
        goto L285
    L213:
        if (r0.equals("EG") == false) goto L285;
        r2 = 23;
        goto L285
    L216:
        if (r0.equals("EE") == false) goto L285;
        r2 = 22;
        goto L285
    L219:
        if (r0.equals("EC") == false) goto L285;
        r2 = 21;
        goto L285
    L222:
        if (r0.equals("DK") == false) goto L285;
        r2 = 20;
        goto L285
    L225:
        if (r0.equals("DE") == false) goto L285;
        r2 = 19;
        goto L285
    L228:
        if (r0.equals("CZ") == false) goto L285;
        r2 = 18;
        goto L285
    L231:
        if (r0.equals("CY") == false) goto L285;
        r2 = 17;
        goto L285
    L234:
        if (r0.equals("CO") == false) goto L285;
        r2 = 16;
        goto L285
    L237:
        if (r0.equals("CN") == false) goto L285;
        r2 = 15;
        goto L285
    L240:
        if (r0.equals("CL") == false) goto L285;
        r2 = 14;
        goto L285
    L243:
        if (r0.equals("CH") == false) goto L285;
        r2 = 13;
        goto L285
    L246:
        if (r0.equals("CA") == false) goto L285;
        r2 = 12;
        goto L285
    L249:
        if (r0.equals("BY") == false) goto L285;
        r2 = 11;
        goto L285
    L252:
        if (r0.equals("BR") == false) goto L285;
        r2 = 10;
        goto L285
    L255:
        if (r0.equals("BH") == false) goto L285;
        r2 = 9;
        goto L285
    L258:
        if (r0.equals("BG") == false) goto L285;
        r2 = 8;
        goto L285
    L261:
        if (r0.equals("BE") == false) goto L285;
        r2 = 7;
        goto L285
    L264:
        if (r0.equals("BD") == false) goto L285;
        r2 = 6;
        goto L285
    L267:
        if (r0.equals("AZ") == false) goto L285;
        r2 = 5;
        goto L285
    L270:
        if (r0.equals("AU") == false) goto L285;
        r2 = 4;
        goto L285
    L273:
        if (r0.equals("AT") == false) goto L285;
        r2 = 3;
        goto L285
    L276:
        if (r0.equals("AR") == false) goto L285;
        r2 = 2;
        goto L285
    L279:
        if (r0.equals("AM") == false) goto L285;
        r2 = 1;
        goto L285
    L282:
        if (r0.equals("AE") == false) goto L285;
        r2 = 0;
    L285:
        switch(r2) {
            case 0: goto L425;
            case 1: goto L423;
            case 2: goto L421;
            case 3: goto L419;
            case 4: goto L417;
            case 5: goto L415;
            case 6: goto L413;
            case 7: goto L419;
            case 8: goto L411;
            case 9: goto L409;
            case 10: goto L407;
            case 11: goto L405;
            case 12: goto L403;
            case 13: goto L401;
            case 14: goto L399;
            case 15: goto L397;
            case 16: goto L395;
            case 17: goto L419;
            case 18: goto L393;
            case 19: goto L419;
            case 20: goto L391;
            case 21: goto L427;
            case 22: goto L419;
            case 23: goto L389;
            case 24: goto L419;
            case 25: goto L419;
            case 26: goto L419;
            case 27: goto L387;
            case 28: goto L385;
            case 29: goto L383;
            case 30: goto L419;
            case 31: goto L381;
            case 32: goto L419;
            case 33: goto L379;
            case 34: goto L377;
            case 35: goto L419;
            case 36: goto L375;
            case 37: goto L373;
            case 38: goto L371;
            case 39: goto L369;
            case 40: goto L367;
            case 41: goto L419;
            case 42: goto L365;
            case 43: goto L363;
            case 44: goto L361;
            case 45: goto L359;
            case 46: goto L357;
            case 47: goto L355;
            case 48: goto L353;
            case 49: goto L401;
            case 50: goto L351;
            case 51: goto L419;
            case 52: goto L419;
            case 53: goto L419;
            case 54: goto L349;
            case 55: goto L347;
            case 56: goto L345;
            case 57: goto L419;
            case 58: goto L343;
            case 59: goto L341;
            case 60: goto L339;
            case 61: goto L419;
            case 62: goto L337;
            case 63: goto L335;
            case 64: goto L333;
            case 65: goto L331;
            case 66: goto L427;
            case 67: goto L329;
            case 68: goto L327;
            case 69: goto L325;
            case 70: goto L323;
            case 71: goto L419;
            case 72: goto L321;
            case 73: goto L319;
            case 74: goto L317;
            case 75: goto L316;
            case 76: goto L314;
            case 77: goto L312;
            case 78: goto L310;
            case 79: goto L419;
            case 80: goto L419;
            case 81: goto L427;
            case 82: goto L308;
            case 83: goto L306;
            case 84: goto L304;
            case 85: goto L302;
            case 86: goto L300;
            case 87: goto L298;
            case 88: goto L427;
            case 89: goto L296;
            case 90: goto L294;
            case 91: goto L292;
            case 92: goto L290;
            default: goto L287;
        };
    L290:
        return "ZAR";
    L292:
        return "VND";
    L294:
        return "UZS";
    L296:
        return "UYU";
    L298:
        return "UAH";
    L300:
        return "TWD";
    L302:
        return "TRY";
    L304:
        return "TMT";
    L306:
        return "TJS";
    L308:
        return "THB";
    L310:
        return "SGD";
    L312:
        return "SEK";
    L314:
        return "SAR";
    L316:
        return "RUB";
    L317:
        return "RSD";
    L319:
        return "RON";
    L321:
        return "QAR";
    L323:
        return "PLN";
    L325:
        return "PKR";
    L327:
        return "PHP";
    L329:
        return "PEN";
    L331:
        return "OMR";
    L333:
        return "NZD";
    L335:
        return "NPR";
    L337:
        return "NOK";
    L339:
        return "NGN";
    L341:
        return "MYR";
    L343:
        return "MXN";
    L345:
        return "MNT";
    L347:
        return "MDL";
    L349:
        return "MAD";
    L351:
        return "LKR";
    L353:
        return "KZT";
    L355:
        return "KWD";
    L357:
        return "KRW";
    L359:
        return "KGS";
    L361:
        return "KES";
    L363:
        return "JPY";
    L365:
        return "JOD";
    L367:
        return "ISK";
    L369:
        return "IRR";
    L371:
        return "IQD";
    L373:
        return "INR";
    L375:
        return "ILS";
    L377:
        return "IDR";
    L379:
        return "HUF";
    L381:
        return "HKD";
    L383:
        return "GHS";
    L385:
        return "GEL";
    L387:
        return "GBP";
    L389:
        return "EGP";
    L391:
        return "DKK";
    L393:
        return "CZK";
    L395:
        return "COP";
    L397:
        return "CNY";
    L399:
        return "CLP";
    L401:
        return "CHF";
    L403:
        return "CAD";
    L405:
        return "BYN";
    L407:
        return "BRL";
    L409:
        return "BHD";
    L411:
        return "BGN";
    L413:
        return "BDT";
    L415:
        return "AZN";
    L417:
        return "AUD";
    L419:
        return "EUR";
    L421:
        return "ARS";
    L423:
        return "AMD";
    L425:
        return "AED";
    L427:
        return "USD";
    L287:
        if (IosgramConfig.isRussian() == false) goto L289;
        return "RUB";
    L289:
        return "USD";
    }

    private static boolean userPrefersImperial() {
        String r0 = IosgramPhoneCountry.currentUserIso2();
        if ("US".equals(r0) == false) goto L5;
        return true;
    L5:
        if ("LR".equals(r0) == false) goto L7;
        return true;
    L7:
        if ("MM".equals(r0) == true) goto L13;
        return false;
    L13:
        return true;
    }

    private static void regUnit(String r7, double r8, String r10, String r11, String r12, String... r13) {
        UnitDef r0 = new UnitDef(r7, r8, r10, r11, r12);
        int r9 = r13.length;
        int r14 = 0;
    L3:
        if (r14 >= r9) goto L5;
        String r15 = r13[r14];
        UNITS.put(r15.toLowerCase(Locale.ROOT), r0);
        r14 = r14 + 1;
        goto L3
    }

    public static EvalResult evaluate(CharSequence r18) {
        if (IosgramConfig.inlineCalcEnabled() == true) goto L5;
    L43:
        return null;
    L5:
        if (TextUtils.isEmpty(r18) == true) goto L43;
        String r1 = r18.toString();
        if (r1.length() > 400) goto L43;
        if (r1.startsWith("/") == true) goto L43;
        ensureFreshRatesAsync();
        EvalResult r2 = tryEvalWorldClock(r1);
        if (r2 == null) goto L13;
        return r2;
    L13:
        EvalResult r3 = tryEvalFeetInches(r1, false);
        if (r3 == null) goto L16;
        return r3;
    L16:
        EvalResult r4 = tryEvalTimeZone(r1, false);
        if (r4 == null) goto L19;
        return r4;
    L19:
        EvalResult r5 = tryEvalPrefixCurrency(r1, false);
        if (r5 == null) goto L22;
        return r5;
    L22:
        EvalResult r6 = tryEvalUnitsOrCurrency(r1, false);
        if (r6 == null) goto L25;
        return r6;
    L25:
        Matcher r7 = PERCENT_OF_PATTERN.matcher(r1);
        if (r7.find() == true) goto L45;
    L29:
        EvalResult r0 = tryEvalMath(r1);
        if (r0 == null) goto L32;
        return r0;
    L32:
        EvalResult r8 = tryEvalFeetInches(r1, true);
        if (r8 == null) goto L35;
        return r8;
    L35:
        EvalResult r9 = tryEvalPrefixCurrency(r1, true);
        if (r9 == null) goto L38;
        return r9;
    L38:
        EvalResult r10 = tryEvalUnitsOrCurrency(r1, true);
        if (r10 == null) goto L42;
        return r10;
    L42:
        return tryEvalTimeZone(r1, true);
    L45:
        double r11 = parseDouble(r7.group(1));     // Catch: Throwable -> L44
        double r12 = parseDouble(r7.group(2));     // Catch: Throwable -> L44
        boolean r16 = "=".equals(r7.group(3));     // Catch: Throwable -> L44
        double r13 = (r11 / 100.0d) * r12;     // Catch: Throwable -> L44
        String r15 = formatNumber(r13, false);     // Catch: Throwable -> L44
        return new EvalResult(r7.group(1) + "% " + IosgramConfig.t("от ", "of ") + r7.group(2), "= " + formatNumber(r13, true), r15, r16, r7.start(1));
    }

    public static EvalResult evaluateInMessage(CharSequence r3) {
        if (TextUtils.isEmpty(r3) == false) goto L5;
        return null;
    L5:
        String r4 = r3.toString();
        if (r4.length() <= 4000) goto L8;
        return null;
    L8:
        ensureFreshRatesAsync();
        EvalResult r1 = tryEvalFeetInches(r4, true);
        if (r1 == null) goto L11;
        return r1;
    L11:
        EvalResult r2 = tryEvalPrefixCurrency(r4, true);
        if (r2 == null) goto L14;
        return r2;
    L14:
        EvalResult r5 = tryEvalUnitsOrCurrency(r4, true);
        if (r5 == null) goto L17;
        return r5;
    L17:
        EvalResult r0 = tryEvalTimeZone(r4, true);
        if (r0 == null) goto L20;
        return r0;
    L20:
        EvalResult r6 = tryEvalWorldClock(r4.trim());
        if (r6 == null) goto L24;
        return r6;
    L24:
        return evaluate(r4.trim());
    }

    private static double applyMagnitude(double r2, String r4) {
        if (r4 != null) goto L4;
    L28:
        return r2;
    L4:
        if (r4.isEmpty() == true) goto L28;
        String r5 = r4.toLowerCase(Locale.ROOT);
        if (r5.startsWith("млрд") == false) goto L8;
    L27:
        double r0 = 1.0E9d;
    L25:
        return r2 * r0;
    L8:
        if (r5.startsWith("миллиард") == true) goto L27;
        if (r5.startsWith("млн") == false) goto L12;
    L26:
        r0 = 1000000.0d;
        goto L25
    L12:
        if (r5.startsWith("миллион") == true) goto L26;
        if (r5.equals("m") == true) goto L26;
        if (r5.equals("м") == true) goto L26;
        if (r5.startsWith("тыс") == false) goto L20;
    L23:
        r0 = 1000.0d;
        goto L25
    L20:
        if (r5.equals("k") == true) goto L23;
        if (r5.equals("к") == false) goto L28;
        goto L23
    }

    private static EvalResult tryEvalFeetInches(String r21, boolean r22) {
        if (r22 == false) goto L5;
        Pattern r1 = FEET_INCHES_ANYWHERE;
    L6:
        Matcher r2 = r1.matcher(r21);
        EvalResult r3 = null;
    L8:
        if (r2.find() == false) goto L56;
        int r4 = Integer.parseInt(r2.group(1));     // Catch: Throwable -> L57
        if (r22 == false) goto L13;
    L15:
        double r8 = parseDouble(r2.group(2));     // Catch: Throwable -> L57
    L16:
        if (r4 < 0) goto L8;
        if (r4 > 12) goto L8;
        if (r8 < 0.0d) goto L8;
        if (r8 >= 12.0d) goto L8;
        if (r22 == false) goto L25;
    L29:
        String r12 = "см";
    L31:
        if (r22 == false) goto L33;
    L37:
        boolean r19 = false;
    L38:
        double r14 = ((((double) r4) * 12.0d) + r8) * 2.54d;     // Catch: Throwable -> L57
        if ("м".equals(r12) == false) goto L41;
    L43:
        boolean r10 = true;
    L45:
        if (r8 <= 0.0d) goto L47;
        StringBuilder r5 = new StringBuilder();     // Catch: Throwable -> L57
        r5.append(r4);     // Catch: Throwable -> L57
        r5.append("′");     // Catch: Throwable -> L57
        r5.append(formatNumberScale(r8, false, 1));     // Catch: Throwable -> L57
        r5.append("″");     // Catch: Throwable -> L57
    L48:
        String r6 = r5.toString();     // Catch: Throwable -> L57
        if (r10 == true) goto L52;
        String r7 = formatNumberScale(r14, true, 1) + " см";     // Catch: Throwable -> L57
        EvalResult r15 = new EvalResult(r6, "= " + r7, formatNumberScale(r14, false, 1) + " см", r19, r2.start(1));     // Catch: Throwable -> L57
    L54:
        r3 = r15;
        if (r22 == true) goto L8;
    L52:
        String r9 = formatNumberScale(r14 / 100.0d, false, 2) + " м";     // Catch: Throwable -> L57
        r15 = new EvalResult(r6, "= " + r9, r9, r19, r2.start(1));     // Catch: Throwable -> L57
        goto L54
    L47:
        r5 = new StringBuilder();     // Catch: Throwable -> L57
        r5.append(r4);     // Catch: Throwable -> L57
        r5.append("′");     // Catch: Throwable -> L57
        goto L48
    L41:
        if ("m".equals(r12) == true) goto L43;
        r10 = false;
        goto L45
    L33:
        if (r2.groupCount() < 4) goto L37;
        if ("=".equals(r2.group(4)) == false) goto L37;
        r19 = true;
        goto L38
    L25:
        if (r2.groupCount() < 3) goto L29;
        if (r2.group(3) == null) goto L29;
        r12 = r2.group(3).toLowerCase(Locale.ROOT);     // Catch: Throwable -> L57
        goto L31
    L13:
        if (r2.group(2) != null) goto L15;
        r8 = 0.0d;
    L56:
        return r3;
    L5:
        r1 = FEET_INCHES_PATTERN;
        goto L6
    }

    private static EvalResult tryEvalWorldClock(String r14) {
        Matcher r15 = WORLD_CLOCK_PATTERN.matcher(r14);
        if (r15.find() == true) goto L35;
        return null;
    L35:
    L34:
        return null;
    L7:
        if (r15.group(1) == null) goto L9;
        String r2 = r15.group(1);     // Catch: Throwable -> L34
    L10:
        String r3 = r2.toLowerCase(Locale.ROOT).trim();     // Catch: Throwable -> L34
        boolean r11 = "=".equals(r15.group(3));     // Catch: Throwable -> L34
        ZoneId r4 = resolveZone(r3);     // Catch: Throwable -> L34
        if (r4 != null) goto L13;
        return null;
    L13:
        ZoneId r5 = ZoneId.systemDefault();     // Catch: Throwable -> L34
        ZonedDateTime r6 = ZonedDateTime.now(r4);     // Catch: Throwable -> L34
        ZonedDateTime r7 = r6.withZoneSameInstant(r5);     // Catch: Throwable -> L34
        String r8 = r6.format(DateTimeFormatter.ofPattern("HH:mm", Locale.US));     // Catch: Throwable -> L34
        HashMap<String, String> r9 = ZONE_LABELS;     // Catch: Throwable -> L34
        if (r9.containsKey(r4.getId()) == false) goto L16;
        String r10 = r9.get(r4.getId());     // Catch: Throwable -> L34
    L17:
        String r12 = r10;
        int r13 = r6.getOffset().getTotalSeconds() - r7.getOffset().getTotalSeconds();
        if (r13 != 0) goto L21;
        String r16 = "";
    L28:
        String r17 = r12 + ": " + r8 + r16;     // Catch: Throwable -> L34
        String r18 = r8 + " (" + r12 + ")";     // Catch: Throwable -> L34
        if (r15.group(1) == null) goto L31;
        int r19 = r15.start(1);     // Catch: Throwable -> L34
    L32:
        return new EvalResult(r12, r17, r18, r11, Math.max(0, r19));
    L31:
        r19 = r15.start(2);     // Catch: Throwable -> L34
        goto L32
    L21:
        int r20 = r13 / 3600;     // Catch: Throwable -> L34
        int r110 = Math.abs((r13 % 3600) / 60);     // Catch: Throwable -> L34
        if (r13 <= 0) goto L24;
        String r21 = "+";
    L25:
        if (r110 != 0) goto L27;
        r16 = " (" + r21 + Math.abs(r20) + IosgramConfig.t(" ч)", "h)");     // Catch: Throwable -> L34
        goto L28
    L27:
        r16 = String.format(Locale.US, " (%s%d:%02d)", new Object[]{r21, Integer.valueOf(Math.abs(r20)), Integer.valueOf(r110)});     // Catch: Throwable -> L34
        goto L28
    L24:
        r21 = "−";
        goto L25
    L16:
        r10 = r4.getId();     // Catch: Throwable -> L34
        goto L17
    L9:
        r2 = r15.group(2);     // Catch: Throwable -> L34
        goto L10
    }

    private static EvalResult tryEvalPrefixCurrency(String r9, boolean r10) {
        if (r10 == false) goto L4;
        Pattern r0 = PREFIX_CURR_ANYWHERE;
    L5:
        Matcher r11 = r0.matcher(r9);
    L7:
        if (r11.find() == false) goto L20;
        String r5 = r11.group(1).toLowerCase(Locale.ROOT);     // Catch: Throwable -> L22
        double r3 = applyMagnitude(parseDouble(r11.group(2)), r11.group(3));     // Catch: Throwable -> L22
        String r6 = r11.group(4);     // Catch: Throwable -> L22
        if (r10 == false) goto L12;
    L16:
        boolean r7 = false;
    L17:
        EvalResult r1 = convertCurrency(r3, r5, r6, r7, r11.start(1));     // Catch: Throwable -> L22
        if (r1 == null) goto L7;
        return r1;
    L12:
        if (r11.groupCount() < 5) goto L16;
        if ("=".equals(r11.group(5)) == false) goto L16;
        r7 = true;
        goto L17
    L20:
        return null;
    L4:
        r0 = PREFIX_CURR_PATTERN;
        goto L5
    }

    private static EvalResult convertCurrency(double r16, String r18, String r19, boolean r20, int r21) {
        HashMap<String, String> r3 = CURR_ALIASES;
        String r4 = r3.get(r18.toLowerCase(Locale.ROOT));
        if (r4 != null) goto L5;
        return null;
    L5:
        if (r19 == null) goto L7;
        String r2 = r3.get(r19.toLowerCase(Locale.ROOT));
    L8:
        if (r2 != null) goto L15;
        r2 = regionalCurrency();
        if (r4.equals(r2) == false) goto L15;
        r2 = "USD";
        if ("USD".equals(r4) == false) goto L15;
        r2 = "EUR";
    L15:
        if (r4.equals(r2) == false) goto L17;
        return null;
    L17:
        ConcurrentHashMap<String, Double> r5 = USD_RATES;
        Double r6 = (Double) r5.get(r4);
        Double r7 = (Double) r5.get(r2);
        if (r6 == null) goto L34;
        if (r7 == null) goto L34;
        if (r6.doubleValue() <= 0.0d) goto L34;
        double r8 = (r16 / r6.doubleValue()) * r7.doubleValue();
        HashMap<String, String> r9 = CURR_SYMBOLS;
        String r10 = (String) Map.-EL.getOrDefault(r9, r2, r2);
        String r11 = (String) Map.-EL.getOrDefault(r9, r4, r4);
        if ("BTC".equals(r2) == false) goto L25;
    L31:
        int r12 = 6;
    L32:
        String r13 = formatNumberScale(r8, true, r12);
        String r14 = formatNumberScale(r8, false, r12);
        return new EvalResult(formatNumberScale(r16, true, 2) + " " + r11, "≈ " + (r13 + " " + r10), r14 + " " + r10, r20, r21);
    L25:
        if ("ETH".equals(r2) == true) goto L31;
        if ("XAU".equals(r2) == true) goto L31;
        if (Math.abs(r8) < 1.0d) goto L31;
        r12 = 2;
    L34:
        return null;
    L7:
        r2 = null;
        goto L8
    }

    private static EvalResult tryEvalTimeZone(String r16, boolean r17) {
        if (r17 == false) goto L4;
        Pattern r0 = TZ_ANYWHERE_PATTERN;
    L5:
        Matcher r1 = r0.matcher(r16);
    L6:
        String r2 = null;
        if (r1.find() == false) goto L64;
        int r3 = Integer.parseInt(r1.group(1));     // Catch: Throwable -> L65
        int r5 = Integer.parseInt(r1.group(2));     // Catch: Throwable -> L65
        if (r5 < 0) goto L6;
        if (r5 > 59) goto L6;
        if (r3 < 0) goto L6;
        if (r3 > 23) goto L6;
        String r7 = r1.group(3);     // Catch: Throwable -> L65
        if (r7 == null) goto L29;
        if (r3 < 1) goto L6;
        if (r3 > 12) goto L6;
        if (r7.equalsIgnoreCase("pm") == false) goto L26;
        if (r3 == 12) goto L26;
        r3 = r3 + 12;     // Catch: Throwable -> L65
    L26:
        if (r7.equalsIgnoreCase("am") == false) goto L29;
        if (r3 != 12) goto L29;
        r3 = 0;
    L29:
        String r8 = r1.group(4).toLowerCase(Locale.ROOT);     // Catch: Throwable -> L65
        if (r1.group(5) == null) goto L32;
        r2 = r1.group(5).toLowerCase(Locale.ROOT);     // Catch: Throwable -> L65
    L32:
        if (r17 == false) goto L34;
    L38:
        boolean r14 = false;
    L39:
        ZoneId r9 = resolveZone(r8);     // Catch: Throwable -> L65
        if (r9 == null) goto L6;
        if (r2 == null) goto L43;
        ZoneId r4 = resolveZone(r2);     // Catch: Throwable -> L65
    L44:
        if (r4 == null) goto L6;
        if (r9.equals(r4) == true) goto L6;
        ZonedDateTime r10 = ZonedDateTime.of(LocalDate.now(r9), LocalTime.of(r3, r5), r9);     // Catch: Throwable -> L65
        ZonedDateTime r11 = r10.withZoneSameInstant(r4);     // Catch: Throwable -> L65
        String r12 = r11.format(DateTimeFormatter.ofPattern("HH:mm", Locale.US));     // Catch: Throwable -> L65
        HashMap<String, String> r13 = ZONE_LABELS;     // Catch: Throwable -> L65
        if (r13.containsKey(r4.getId()) == false) goto L50;
        String r6 = r13.get(r4.getId());     // Catch: Throwable -> L65
    L52:
        if (r13.containsKey(r9.getId()) == false) goto L54;
        String r15 = r13.get(r9.getId());     // Catch: Throwable -> L65
    L55:
        int r18 = r11.toLocalDate().compareTo(r10.toLocalDate());     // Catch: Throwable -> L65
        if (r18 <= 0) goto L58;
        String r19 = " (+1 д)";
        String r110 = " (+1d)";
    L60:
        String r20 = IosgramConfig.t(r19, r110);     // Catch: Throwable -> L65
    L62:
        String r111 = r12 + " " + r6 + r20;     // Catch: Throwable -> L65
        return new EvalResult(String.format(Locale.US, "%02d:%02d %s", new Object[]{Integer.valueOf(r3), Integer.valueOf(r5), r15}), "= " + r111, r111, r14, r1.start(1));
    L58:
        if (r18 >= 0) goto L61;
        r19 = " (-1 д)";
        r110 = " (-1d)";
        goto L60
    L61:
        r20 = "";
        goto L62
    L54:
        r15 = r8.toUpperCase(Locale.ROOT);     // Catch: Throwable -> L65
        goto L55
    L50:
        r6 = r4.getId();     // Catch: Throwable -> L65
        goto L52
    L43:
        r4 = ZoneId.systemDefault();     // Catch: Throwable -> L65
        goto L44
    L34:
        if (r1.groupCount() < 6) goto L38;
        if ("=".equals(r1.group(6)) == false) goto L38;
        r14 = true;
        goto L39
    L64:
        return null;
    L4:
        r0 = TZ_PATTERN;
        goto L5
    }

    private static ZoneId resolveZone(String r1) {
        String r0 = ZONE_ALIASES.get(r1);
        if (r0 != null) goto L13;
    L11:
        return ZoneId.of(r1.toUpperCase(Locale.ROOT));
    L8:
        return null;
    L13:
        return ZoneId.of(r0);
    }

    private static EvalResult tryEvalUnitsOrCurrency(String r26, boolean r27) {
        if (r27 == false) goto L5;
        Pattern r1 = UNIT_OR_CURR_ANYWHERE;
    L6:
        Matcher r2 = r1.matcher(r26);
    L7:
        String r3 = null;
        if (r2.find() == false) goto L98;
        String r4 = r2.group(2);     // Catch: Throwable -> L99
        double r5 = parseDouble(r2.group(1));     // Catch: Throwable -> L99
        String r11 = r2.group(3).toLowerCase(Locale.ROOT);     // Catch: Throwable -> L99
        if (r2.group(4) == null) goto L13;
        r3 = r2.group(4).toLowerCase(Locale.ROOT);     // Catch: Throwable -> L99
    L13:
        String r12 = r3;
        if (r27 == false) goto L16;
    L20:
        boolean r17 = false;
    L21:
        if (r27 == false) goto L41;
        if (r12 != null) goto L41;
        if (r4 != null) goto L41;
        if (r11.equals("г") == true) goto L7;
        if (r11.equals("м") == true) goto L7;
        if (r11.equals("с") == true) goto L7;
        if (r11.equals("р") == true) goto L7;
        if (r11.equals("л") == true) goto L7;
        if (r11.equals("т") == true) goto L7;
        if (r11.equals("r") == true) goto L7;
        if (r11.equals("l") == true) goto L7;
    L41:
        if (CURR_ALIASES.containsKey(r11) == false) goto L45;
        boolean r13 = r17;
        EvalResult r7 = convertCurrency(applyMagnitude(r5, r4), r11, r12, r13, r2.start(1));     // Catch: Throwable -> L99
        r17 = r13;
        if (r7 == null) goto L45;
        return r7;
    L45:
        if (r4 != null) goto L7;
        HashMap<String, UnitDef> r6 = UNITS;     // Catch: Throwable -> L99
        UnitDef r8 = r6.get(r11);     // Catch: Throwable -> L99
        if (r8 == null) goto L7;
        if (r12 == null) goto L50;
    L60:
        UnitDef r9 = r6.get(r12);     // Catch: Throwable -> L99
        if (r9 == null) goto L7;
        if (r8.category.equals(r9.category) == false) goto L7;
        if (r8 == r9) goto L7;
        if ("temp".equals(r8.category) == true) goto L68;
        if ("fuel".equals(r8.category) == false) goto L86;
        if (r5 <= 0.0d) goto L7;
        double r10 = 235.214583d / r5;     // Catch: Throwable -> L99
    L87:
        String r14 = formatNumber(r10, false);     // Catch: Throwable -> L99
        String r15 = formatNumber(r10, true);     // Catch: Throwable -> L99
        if (r9.canonicalUnit.startsWith("°") == false) goto L91;
        String r16 = r9.canonicalUnit;     // Catch: Throwable -> L99
    L93:
        if (r8.canonicalUnit.startsWith("°") == false) goto L95;
        String r18 = r8.canonicalUnit;     // Catch: Throwable -> L99
    L96:
        return new EvalResult(formatNumber(r5, true) + r18, "= " + r15 + r16, r14 + r16, r17, r2.start(1));
    L95:
        r18 = " " + r8.canonicalUnit;     // Catch: Throwable -> L99
        goto L96
    L91:
        r16 = " " + r9.canonicalUnit;     // Catch: Throwable -> L99
        goto L93
    L86:
        r10 = (r8.toBase * r5) / r9.toBase;     // Catch: Throwable -> L99
        goto L87
    L68:
        if (r8.toBase != 1.0d) goto L72;
        r10 = r5;
    L76:
        if (r9.toBase == 1.0d) goto L87;
        if (r9.toBase != 2.0d) goto L80;
        r10 = ((r10 * 9.0d) / 5.0d) + 32.0d;     // Catch: Throwable -> L99
        goto L87
    L80:
        r10 = r10 + 273.15d;     // Catch: Throwable -> L99
        goto L87
    L72:
        if (r8.toBase != 2.0d) goto L74;
        r10 = ((r5 - 32.0d) * 5.0d) / 9.0d;     // Catch: Throwable -> L99
        goto L76
    L74:
        r10 = r5 - 273.15d;     // Catch: Throwable -> L99
        goto L76
    L50:
        if (userPrefersImperial() == false) goto L52;
        String r19 = r8.imperialTargetKey;     // Catch: Throwable -> L99
    L53:
        r12 = r19;
        if (r6.get(r12) != r8) goto L60;
        if (userPrefersImperial() == false) goto L58;
        String r20 = r8.metricTargetKey;     // Catch: Throwable -> L99
    L59:
        r12 = r20;
        goto L60
    L58:
        r20 = r8.imperialTargetKey;     // Catch: Throwable -> L99
        goto L59
    L52:
        r19 = r8.metricTargetKey;     // Catch: Throwable -> L99
        goto L53
    L16:
        if (r2.groupCount() < 5) goto L20;
        if ("=".equals(r2.group(5)) == false) goto L20;
        r17 = true;
        goto L21
    L98:
        return null;
    L5:
        r1 = UNIT_OR_CURR_PATTERN;
        goto L6
    }

    private static EvalResult tryEvalMath(String r10) {
        Matcher r11 = TAIL_MATH_PATTERN.matcher(r10);
        if (r11.find() == true) goto L5;
        return null;
    L5:
        String r5 = r11.group(1).trim();
        boolean r8 = "=".equals(r11.group(2));
        if (hasMathIntent(r5, r8) == true) goto L20;
        return null;
    L20:
        String r3 = r5.replace(215, '*').replace(247, '/').replace(',', '.').replaceAll("\\s+", "");     // Catch: Throwable -> L19
        double r6 = new MathParser(r3).parse();     // Catch: Throwable -> L19
        if (Double.isNaN(r6) == true) goto L18;
        if (Double.isInfinite(r6) == true) goto L18;
        if (containsOperatorOrFunc(r3) == true) goto L16;
        return null;
    L16:
        return new EvalResult(r5, "= " + formatNumber(r6, true), formatNumber(r6, false), r8, r11.start(1));
    L18:
        return null;
    }

    private static boolean hasMathIntent(String r1, boolean r2) {
        if (r2 == true) goto L20;
        if (r1.matches("^\\+?\\d[\\d\\s\\-()]{6,}$") == false) goto L17;
        if (r1.contains("*") == true) goto L17;
        if (r1.contains("/") == true) goto L17;
        if (r1.contains("×") == true) goto L17;
        if (r1.contains("÷") == true) goto L17;
        if (r1.contains("^") == true) goto L17;
        return false;
    L17:
        if (r1.matches("^\\d{1,4}-\\d{1,2}-\\d{1,4}$") == false) goto L20;
        return false;
    L20:
        return containsOperatorOrFunc(r1);
    }

    private static boolean containsOperatorOrFunc(String r4) {
        String r0 = r4.toLowerCase(Locale.ROOT);
        if (r0.contains("sqrt(") == false) goto L5;
    L33:
        return true;
    L5:
        if (r0.contains("sin(") == true) goto L33;
        if (r0.contains("cos(") == true) goto L33;
        if (r0.contains("tan(") == true) goto L33;
        int r1 = 1;
    L12:
        if (r1 >= r4.length()) goto L31;
        char r2 = r4.charAt(r1);
        if (r2 == '+') goto L30;
        if (r2 == '-') goto L30;
        if (r2 == '*') goto L30;
        if (r2 == 215) goto L30;
        if (r2 == '/') goto L30;
        if (r2 == 247) goto L30;
        if (r2 == '^') goto L30;
        if (r2 == '%') goto L30;
        r1 = r1 + 1;
    L30:
        return true;
    L31:
        return false;
    }

    private static double parseDouble(String r2) {
        return Double.parseDouble(r2.replace(',', '.').trim());
    }

    private static String formatNumber(double r1, boolean r3) {
        return formatNumberScale(r1, r3, 4);
    }

    private static String formatNumberScale(double r5, boolean r7, int r8) {
        if (Math.abs(r5) >= 1.0E-12d) goto L5;
        r5 = 0.0d;
    L5:
        String r6 = AmountUtils$Amount$.ExternalSyntheticBackportWithForwarding0.m(BigDecimal.valueOf(r5).setScale(r8, RoundingMode.HALF_UP)).toPlainString();
        if ("-0".equals(r6) == false) goto L8;
        r6 = "0";
    L8:
        boolean r9 = IosgramConfig.isRussian();
        char r10 = '.';
        int r0 = r6.indexOf(46);
        int r1 = 0;
        if (r0 < 0) goto L11;
        String r3 = r6.substring(0, r0);
        String r11 = r6.substring(r0 + 1);
    L12:
        if (r7 == false) goto L31;
        boolean r12 = r3.startsWith("-");
        if (r12 == false) goto L16;
        String r2 = r3.substring(1);
    L18:
        if (r2.length() < 4) goto L31;
        StringBuilder r4 = new StringBuilder();
        if (r12 == false) goto L23;
        r4.append('-');
    L23:
        if (r1 >= r2.length()) goto L29;
        if (r1 <= 0) goto L28;
        if (((r2.length() - r1) % 3) != 0) goto L28;
        r4.append(' ');
    L28:
        r4.append(r2.charAt(r1));
        r1 = r1 + 1;
        goto L23
    L29:
        r3 = r4.toString();
        goto L31
    L16:
        r2 = r3;
    L31:
        if (r11.isEmpty() == false) goto L33;
        return r3;
    L33:
        StringBuilder r13 = new StringBuilder();
        r13.append(r3);
        if (r9 == false) goto L36;
        r10 = ',';
    L36:
        r13.append(r10);
        r13.append(r11);
        return r13.toString();
    L11:
        r3 = r6;
        r11 = "";
        goto L12
    }

    public static View createContextMenuRow(Context r9, final EvalResult r10, final Runnable r11) {
        boolean r0 = Theme.isCurrentThemeDark();
        LinearLayout r1 = new LinearLayout(r9);
        r1.setOrientation(0);
        r1.setGravity(16);
        r1.setMinimumWidth(AndroidUtilities.dp(344.0f));
        r1.setPadding(AndroidUtilities.dp(16.0f), AndroidUtilities.dp(10.0f), AndroidUtilities.dp(14.0f), AndroidUtilities.dp(10.0f));
        r1.setBackground(Theme.getSelectorDrawable(false));
        LinearLayout r3 = new LinearLayout(r9);
        r3.setOrientation(1);
        TextView r5 = new TextView(r9);
        IosFonts.textViewSetTypeface(r5, IosFonts.regular());
        IosFonts.textViewSetTextSize(r5, 1, 12.0f);
        if (r0 == false) goto L5;
        int r2 = -1712591883;
    L6:
        r5.setTextColor(r2);
        r5.setSingleLine(true);
        r5.setEllipsize(TextUtils.TruncateAt.END);
        r5.setText(IosgramConfig.t("Конвертер: ", "Converter: ") + r10.sourceSummary);
        r3.addView(r5);
        TextView r4 = new TextView(r9);
        IosFonts.textViewSetTypeface(r4, IosFonts.semibold());
        IosFonts.textViewSetTextSize(r4, 1, 15.5f);
        r4.setTextColor(IosColors.accent());
        r4.setSingleLine(true);
        r4.setEllipsize(TextUtils.TruncateAt.END);
        r4.setText(r10.displayChip.replaceFirst("^[=≈]\\s*", ""));
        r3.addView(r4);
        r1.addView(r3, LayoutHelper.createLinear(0, -2, 1.0f));
        ImageView r6 = new ImageView(r9);
        r6.setImageResource(R$drawable.msg_copy);
        r6.setColorFilter(IosColors.accent());
        r1.addView(r6, LayoutHelper.createLinear(20, 20, 16, 8, 0, 2, 0));
        r1.setOnClickListener(new IosgramInlineCalc$$ExternalSyntheticLambda0(r10, r11));
        return r1;
    L5:
        r2 = -1724105661;
        goto L6
    }

    static /* synthetic */ void lambda$createContextMenuRow$1(EvalResult r0, Runnable r1, View r2) {
        AndroidUtilities.addToClipboard(r0.valueToInsert);
        r2.performHapticFeedback(3);     // Catch: Throwable -> L7
    L4:
        if (r1 == null) goto L10;
        r1.run();
        return;
    }
}
