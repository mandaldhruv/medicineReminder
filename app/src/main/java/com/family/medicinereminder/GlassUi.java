package com.family.medicinereminder;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ImageSpan;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.LinearInterpolator;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

final class GlassUi {
    private final Activity activity;
    final boolean dark;
    final int text;
    final int muted;
    final int accent;
    final int indicator;
    final int danger;
    final int stroke;
    private final int glassTop;
    private final int glassBottom;
    private final int forest;
    private final int mint;
    private final int canvasColor;
    private final int ink;
    private final Typeface regular;
    private final Typeface medium;
    private final Typeface semibold;

    GlassUi(Activity activity, boolean dark) {
        this.activity = activity;
        this.dark = dark;
        forest = activity.getColor(R.color.reference_green);
        mint = activity.getColor(R.color.reference_mint);
        canvasColor = activity.getColor(R.color.reference_canvas);
        ink = activity.getColor(R.color.reference_ink);
        text = dark ? canvasColor : ink;
        muted = dark ? 0xFFC2D4CB : 0xFF436157;
        accent = dark ? mint : forest;
        indicator = activity.getColor(dark ? R.color.reference_leaf : R.color.reference_emerald);
        danger = dark ? 0xFFF1B6A5 : 0xFF873E30;
        stroke = dark ? 0x8D809F91 : 0xE6FFFFFF;
        glassTop = dark ? 0xC83A4942 : withAlpha(canvasColor, 234);
        glassBottom = dark ? 0xCF27332E : withAlpha(mint, 157);
        regular = font("Regular");
        medium = font("Medium");
        semibold = font("SemiBold");
    }

    private Typeface font(String weight) {
        return Typeface.createFromAsset(activity.getAssets(), "fonts/Poppins-" + weight + ".ttf");
    }

    int dp(float value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    LinearLayout column() {
        LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    LinearLayout row() {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    FrameLayout screen(View content) {
        FrameLayout frame = new FrameLayout(activity);
        frame.addView(new Backdrop(), new FrameLayout.LayoutParams(-1, -1));
        frame.addView(content, new FrameLayout.LayoutParams(-1, -1));
        return frame;
    }

    void frostTray(LinearLayout tray) {
        tray.setPadding(dp(8), dp(8), dp(8), dp(8));
        tray.setElevation(dp(9));
        tray.setBackground(shape(dark ? 0xD0425149 : withAlpha(canvasColor, 236),
                dark ? 0xDD25362E : withAlpha(mint, 182), 28, stroke));
    }

    ScrollView scroll(LinearLayout inner) {
        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.addView(inner, new ScrollView.LayoutParams(-1, -2));
        return scroll;
    }

    LinearLayout glass() {
        LinearLayout panel = column();
        panel.setPadding(dp(16), dp(14), dp(16), dp(14));
        panel.setBackground(shape(glassTop, glassBottom, 24, stroke));
        return panel;
    }

    void hero(LinearLayout panel) {
        int top = dark ? 0xD43F5147 : withAlpha(canvasColor, 244);
        int bottom = dark ? 0xEA293A32 : withAlpha(mint, 202);
        panel.setBackground(shape(top, bottom, 26, stroke));
    }

    TextView copy(CharSequence value, float size, int color, boolean bold) {
        TextView label = new TextView(activity);
        label.setText(value);
        label.setTextSize(size);
        label.setTextColor(color);
        label.setTypeface(bold ? semibold : regular);
        return label;
    }

    TextView heading(String value, float size) {
        TextView label = copy(value, size, text, true);
        if (Build.VERSION.SDK_INT >= 28) label.setAccessibilityHeading(true);
        return label;
    }

    LinearLayout markedHeading(String value) {
        return markedHeading(value, false);
    }

    LinearLayout markedHeading(String value, boolean live) {
        LinearLayout label = row();
        View dot = live ? new LiveDot() : new View(activity);
        dot.setBackground(shape(indicator, indicator, 9, 0));
        dot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(dp(9), dp(9));
        size.rightMargin = dp(8);
        label.addView(dot, size);
        label.addView(copy(value, 16, accent, true));
        return label;
    }

    Button button(String value, String kind, Runnable action) {
        Button button = new Button(activity);
        button.setAllCaps(false);
        button.setText(value);
        button.setTextSize(15);
        button.setTypeface(medium);
        button.setMinHeight(dp(50));
        button.setMinimumHeight(dp(50));
        button.setMinimumWidth(0);
        button.setMinWidth(0);
        button.setStateListAnimator(null);
        button.setPadding(dp(11), dp(6), dp(11), dp(6));
        int backgroundTop = glassTop;
        int backgroundBottom = glassBottom;
        int foreground = accent;
        if ("primary".equals(kind) || "selected".equals(kind)) {
            backgroundTop = "selected".equals(kind) ? activity.getColor(R.color.reference_selected) : forest;
            backgroundBottom = backgroundTop;
            foreground = canvasColor;
            button.setSelected("selected".equals(kind));
        } else if ("stop".equals(kind)) {
            backgroundTop = 0xFF873E35;
            backgroundBottom = 0xFF873E35;
            foreground = 0xFFFFF9F0;
        } else if ("danger".equals(kind)) {
            foreground = danger;
        } else if ("flat".equals(kind)) {
            backgroundTop = Color.TRANSPARENT;
            backgroundBottom = Color.TRANSPARENT;
        }
        int border = "flat".equals(kind) ? 0 : "stop".equals(kind) ? 0xFFAD6B5E : stroke;
        GradientDrawable fill = shape(backgroundTop, backgroundBottom, 17, border);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(dark ? 0x35DCF6E9 : 0x30114435),
                fill, shape(Color.WHITE, Color.WHITE, 17, 0)));
        button.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled}, new int[0]},
                new int[]{muted, foreground}));
        button.setOnClickListener(view -> action.run());
        return button;
    }

    Button iconButton(String label, int icon, String kind, Runnable action) {
        Button button = button(label, kind, action);
        button.setPadding(dp(2), dp(7), dp(2), dp(6));
        button.setMinHeight(dp(56));
        button.setMinimumHeight(dp(56));
        button.setTextSize(13);
        button.setMaxLines(1);
        button.setAutoSizeTextTypeUniformWithConfiguration(10, 13, 1,
                android.util.TypedValue.COMPLEX_UNIT_SP);
        button.setCompoundDrawablePadding(dp(2));
        button.setCompoundDrawables(null, iconDrawable(icon, 22, button.getCurrentTextColor()), null, null);
        return button;
    }

    ImageButton backButton(Runnable action) {
        ImageButton button = new ImageButton(activity);
        button.setImageDrawable(iconDrawable(R.drawable.ic_back, 22, accent));
        button.setScaleType(ImageView.ScaleType.CENTER);
        button.setContentDescription("Back");
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x227FDB9A),
                shape(glassTop, glassBottom, 23, stroke), null));
        button.setOnClickListener(view -> action.run());
        return button;
    }

    ImageView rowIcon(int icon, boolean tile) {
        ImageView image = new ImageView(activity);
        image.setImageDrawable(iconDrawable(icon, 22, accent));
        image.setScaleType(ImageView.ScaleType.CENTER);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        if (tile) {
            int tint = dark ? withAlpha(mint, 36) : withAlpha(forest, 26);
            image.setBackground(shape(tint, tint, 14, 0));
        }
        return image;
    }

    void rowAction(LinearLayout card, String description, Runnable action) {
        card.setFocusable(true);
        card.setContentDescription(description);
        card.setOnClickListener(view -> action.run());
        card.setForeground(new RippleDrawable(ColorStateList.valueOf(dark ? 0x28DCF6E9 : 0x20114435),
                null, shape(Color.WHITE, Color.WHITE, 24, 0)));
    }

    private Drawable iconDrawable(int icon, int size, int tint) {
        Drawable drawable = activity.getDrawable(icon).mutate();
        drawable.setTint(tint);
        drawable.setBounds(0, 0, dp(size), dp(size));
        return drawable;
    }

    Button stopAlarm(Runnable action) {
        Button button = button("Stop alarm", "stop", action);
        button.setMinimumHeight(dp(54));
        button.setMinHeight(dp(54));
        button.setTextSize(17);
        button.setTypeface(semibold);
        Drawable speaker = activity.getDrawable(R.drawable.ic_sound_off);
        if (speaker != null) {
            speaker.setBounds(0, 0, dp(21), dp(21));
            SpannableString label = new SpannableString("  Stop alarm");
            label.setSpan(new ImageSpan(speaker, ImageSpan.ALIGN_BOTTOM), 0, 1,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            button.setText(label);
        }
        button.setContentDescription("Stop alarm");
        return button;
    }

    EditText input(String hint, int type) {
        EditText field = new EditText(activity);
        field.setTypeface(regular);
        field.setTextColor(text);
        field.setHintTextColor(muted);
        field.setTextSize(16);
        field.setHint(hint);
        field.setInputType(type);
        field.setPadding(dp(12), dp(9), dp(12), dp(9));
        field.setMinHeight(dp(52));
        field.setBackground(shape(dark ? 0xBA1D2A24 : withAlpha(canvasColor, 230),
                dark ? 0xCB22302A : withAlpha(mint, 100), 15, dark ? 0xAA7D9D8F : 0xFFADC8BA));
        return field;
    }

    void label(LinearLayout panel, String text, View field) {
        TextView label = copy(text, 15, this.text, true);
        if (field.getId() == View.NO_ID) field.setId(View.generateViewId());
        label.setLabelFor(field.getId());
        gap(panel, label, 10);
        gap(panel, field, 4);
    }

    void gap(LinearLayout parent, View child, int top) {
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, -2);
        layout.topMargin = dp(top);
        parent.addView(child, layout);
    }

    void weight(LinearLayout row, View child, int leftMargin) {
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(0, -2, 1);
        layout.leftMargin = dp(leftMargin);
        row.addView(child, layout);
    }

    Sheet sheet(String title) {
        return new Sheet(title);
    }

    void animate(View target) {
        target.setAlpha(0.82f);
        target.setTranslationY(dp(6));
        target.animate().alpha(1).translationY(0).setDuration(150).start();
    }

    private GradientDrawable shape(int start, int end, float corner, int border) {
        GradientDrawable drawable = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{start, end});
        drawable.setCornerRadius(dp(corner));
        if (border != 0) drawable.setStroke(dp(1), border);
        return drawable;
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    private final class LiveDot extends View {
        private final ObjectAnimator blink = ObjectAnimator.ofFloat(this, View.ALPHA, 1f, 1f, 0.16f, 0.16f, 1f);

        LiveDot() {
            super(activity);
            blink.setDuration(1600);
            blink.setInterpolator(new LinearInterpolator());
            blink.setRepeatCount(ValueAnimator.INFINITE);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            updateBlink(isShown() && getWindowVisibility() == VISIBLE);
        }

        @Override
        public void onVisibilityAggregated(boolean visible) {
            super.onVisibilityAggregated(visible);
            updateBlink(visible);
        }

        @Override
        protected void onDetachedFromWindow() {
            updateBlink(false);
            super.onDetachedFromWindow();
        }

        private void updateBlink(boolean visible) {
            if (visible && ValueAnimator.areAnimatorsEnabled()) {
                if (!blink.isStarted()) blink.start();
            } else {
                blink.cancel();
                setAlpha(1f);
            }
        }
    }

    final class Sheet {
        final Dialog dialog = new Dialog(activity);
        final LinearLayout content = column();

        Sheet(String title) {
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            LinearLayout outer = column();
            outer.setPadding(dp(16), dp(12), dp(16), dp(12));
            outer.setBackground(shape(dark ? 0xF0374840 : withAlpha(canvasColor, 247),
                    dark ? 0xFA263831 : withAlpha(mint, 229), 29, stroke));
            View handle = new View(activity);
            handle.setBackground(shape(muted, muted, 4, 0));
            LinearLayout.LayoutParams handleLayout = new LinearLayout.LayoutParams(dp(40), dp(4));
            handleLayout.gravity = Gravity.CENTER_HORIZONTAL;
            outer.addView(handle, handleLayout);
            gap(outer, heading(title, 22), 10);
            gap(outer, content, 6);
            ScrollView scroll = new ScrollView(activity);
            scroll.addView(outer, new ScrollView.LayoutParams(-1, -2));
            dialog.setContentView(scroll);
            Window window = dialog.getWindow();
            if (window != null) {
                window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                window.setGravity(Gravity.BOTTOM);
                window.setDimAmount(dark ? 0.55f : 0.28f);
                window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                if (Build.VERSION.SDK_INT >= 31 && activity.getWindowManager().isCrossWindowBlurEnabled()) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                    WindowManager.LayoutParams attributes = window.getAttributes();
                    attributes.setBlurBehindRadius(dp(14));
                    window.setAttributes(attributes);
                }
                window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                        | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
                window.setWindowAnimations(android.R.style.Animation_InputMethod);
                window.setLayout(-1, -2);
            }
            content.setFocusableInTouchMode(true);
            content.requestFocus();
        }

        void show() {
            dialog.show();
            Window window = dialog.getWindow();
            if (window != null) window.setLayout(
                    Math.min(activity.getResources().getDisplayMetrics().widthPixels, dp(540)), -2);
        }

        void close() {
            dialog.dismiss();
        }
    }

    private final class Backdrop extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ivory = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint olive = new Paint(Paint.ANTI_ALIAS_FLAG);

        Backdrop() {
            super(activity);
            if (Build.VERSION.SDK_INT >= 31
                    && !activity.getSystemService(ActivityManager.class).isLowRamDevice()) {
                setRenderEffect(RenderEffect.createBlurEffect(dp(12), dp(12), Shader.TileMode.CLAMP));
            }
        }

        @Override
        protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
            if (width == 0 || height == 0) return;
            paint.setColor(dark ? ink : canvasColor);
            ivory.setShader(new RadialGradient(width * .16f, height * .19f, width * 1.18f,
                    withAlpha(mint, dark ? 24 : 215), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            olive.setShader(new RadialGradient(width * .95f, height * .78f, width * 1.21f,
                    withAlpha(indicator, dark ? 32 : 42), Color.TRANSPARENT, Shader.TileMode.CLAMP));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawPaint(paint);
            canvas.drawPaint(ivory);
            canvas.drawPaint(olive);
        }
    }
}
