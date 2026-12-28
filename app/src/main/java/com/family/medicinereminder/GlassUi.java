package com.family.medicinereminder;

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
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

final class GlassUi {
    private final Activity activity;
    final boolean dark;
    final int text;
    final int muted;
    final int accent;
    final int terracotta;
    final int danger;
    final int stroke;
    private final int glassTop;
    private final int glassBottom;
    private final Typeface regular;
    private final Typeface medium;
    private final Typeface semibold;

    GlassUi(Activity activity, boolean dark) {
        this.activity = activity;
        this.dark = dark;
        text = dark ? 0xFFFFF9F0 : 0xFF2C2925;
        muted = dark ? 0xFFD2C6B7 : 0xFF5F584E;
        accent = dark ? 0xFFD9DCBE : 0xFF4B563D;
        terracotta = dark ? 0xFFE2A58C : 0xFFAD624D;
        danger = dark ? 0xFFF1B6A5 : 0xFF873E30;
        stroke = dark ? 0x736F725A : 0xFFDCD2C2;
        glassTop = dark ? 0xEB34372A : 0xF2FFF9F0;
        glassBottom = dark ? 0xDD2D3025 : 0xE8FFF9F0;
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

    FrameLayout screen(LinearLayout content) {
        FrameLayout frame = new FrameLayout(activity);
        frame.addView(new Backdrop(), new FrameLayout.LayoutParams(-1, -1));
        frame.addView(content, new FrameLayout.LayoutParams(-1, -1));
        return frame;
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
        panel.setBackground(shape(glassTop, glassBottom, 23, stroke));
        return panel;
    }

    void hero(LinearLayout panel) {
        int top = dark ? 0xF53C4131 : 0xFCFFF9F0;
        int bottom = dark ? 0xEA373B2E : 0xF0FCF5E9;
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
        button.setPadding(dp(11), dp(6), dp(11), dp(6));
        int backgroundTop = glassTop;
        int backgroundBottom = glassBottom;
        int foreground = accent;
        if ("primary".equals(kind) || "selected".equals(kind)) {
            backgroundTop = 0xFF4B563D;
            backgroundBottom = 0xFF4B563D;
            foreground = 0xFFFFF9F0;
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
        GradientDrawable fill = shape(backgroundTop, backgroundBottom, 15, border);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(dark ? 0x35E7DBC3 : 0x30566144),
                fill, shape(Color.WHITE, Color.WHITE, 15, 0)));
        button.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled}, new int[0]},
                new int[]{muted, foreground}));
        button.setOnClickListener(view -> action.run());
        return button;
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
        field.setBackground(shape(dark ? 0xFF282A20 : 0xFFFFFBF5,
                dark ? 0xFF282A20 : 0xFFFFFBF5, 13, dark ? 0xFF777861 : 0xFFBAAE99));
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

    final class Sheet {
        final Dialog dialog = new Dialog(activity);
        final LinearLayout content = column();

        Sheet(String title) {
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            LinearLayout outer = column();
            outer.setPadding(dp(16), dp(12), dp(16), dp(12));
            outer.setBackground(shape(dark ? 0xFA34372A : 0xFAFFF9F0,
                    dark ? 0xF52D3025 : 0xF5FFF9F0, 26, stroke));
            View handle = new View(activity);
            handle.setBackground(shape(dark ? 0xFFABA687 : 0xFF8F8776,
                    dark ? 0xFFABA687 : 0xFF8F8776, 4, 0));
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
            paint.setColor(dark ? 0xFF211B17 : 0xFFF5EFE4);
            ivory.setShader(new RadialGradient(width * .14f, height * .17f, width * 1.3f,
                    dark ? 0x514F3D30 : 0xA6FFF9F0, Color.TRANSPARENT, Shader.TileMode.CLAMP));
            olive.setShader(new RadialGradient(width * .97f, height * .75f, width * 1.05f,
                    dark ? 0x4B454A34 : 0x35CCD0B7, Color.TRANSPARENT, Shader.TileMode.CLAMP));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawPaint(paint);
            canvas.drawPaint(ivory);
            canvas.drawPaint(olive);
        }
    }
}
