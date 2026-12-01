package com.omegaiptv.streamplayer

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.InputType
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.widget.TextViewCompat

/** Panelleri koddan kurmak için küçük yardımcılar (forumdaki tvOS görünümüyle uyumlu). */
object UiKit {

    fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    fun pill(ctx: Context, text: String, icon: Int = 0, onClick: (() -> Unit)? = null): TextView =
        TextView(ContextThemeWrapper(ctx, R.style.OmegaPill), null, 0).apply {
            this.text = text
            setBackgroundResource(R.drawable.bg_pill_btn)
            setTextColor(ContextCompat.getColorStateList(ctx, R.color.pill_text))
            // API 23 altı (eski TV box) için uyumlu ikon renklendirme
            TextViewCompat.setCompoundDrawableTintList(this, ContextCompat.getColorStateList(ctx, R.color.pill_text))
            if (icon != 0) setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0)
            compoundDrawablePadding = ctx.dp(8)
            gravity = Gravity.CENTER
            setPadding(ctx.dp(16), 0, ctx.dp(16), 0)
            textSize = 14f
            isSingleLine = true
            isFocusable = true
            isClickable = true
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ctx.dp(40))
            onClick?.let { cb -> setOnClickListener { cb() } }
        }

    fun primaryButton(ctx: Context, text: String, onClick: () -> Unit) = TextView(ctx).apply {
        this.text = text
        setBackgroundResource(R.drawable.bg_primary_btn)
        setTextColor(Color.parseColor("#0B0F14"))
        typeface = Typeface.DEFAULT_BOLD
        textSize = 17f
        gravity = Gravity.CENTER
        isFocusable = true
        isClickable = true
        setOnClickListener { onClick() }
    }

    fun label(ctx: Context, text: String, size: Float = 15f, bold: Boolean = false, alpha: Float = 1f) = TextView(ctx).apply {
        this.text = text
        textSize = size
        setTextColor(Color.WHITE)
        this.alpha = alpha
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    fun input(ctx: Context, hint: String, type: Int = InputType.TYPE_CLASS_TEXT) = EditText(ctx).apply {
        this.hint = hint
        inputType = type
        isSingleLine = type != (InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE)
        setBackgroundResource(R.drawable.bg_input)
        setTextColor(Color.WHITE)
        setHintTextColor(Color.parseColor("#80FFFFFF"))
        textSize = 15f
        setPadding(ctx.dp(14), ctx.dp(10), ctx.dp(14), ctx.dp(10))
        backgroundTintList = null
        // Yatay telefonda klavye tüm ekranı kaplayıp paneli gizlemesin
        imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
    }

    fun vbox(ctx: Context, padding: Int = 0) = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(padding, padding, padding, padding)
    }

    fun hbox(ctx: Context) = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    fun hscroll(ctx: Context, content: View) = HorizontalScrollView(ctx).apply {
        isHorizontalScrollBarEnabled = false
        clipToPadding = false
        addView(content)
    }

    fun space(ctx: Context, h: Int = 0, w: Int = 0) = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(ctx.dp(w), ctx.dp(h))
    }

    /** Ortalanmış, buzlu cam görünümlü panel. */
    fun panel(ctx: Context, widthDp: Int, heightDp: Int = 0): LinearLayout = vbox(ctx, ctx.dp(28)).apply {
        setBackgroundResource(R.drawable.bg_overlay_panel)
        layoutParams = FrameLayout.LayoutParams(
            // Telefon ekranından büyükse ekrana sığacak kadar küçült
            minOf(ctx.dp(widthDp), ctx.resources.displayMetrics.widthPixels - ctx.dp(16)),
            if (heightDp > 0) minOf(ctx.dp(heightDp), ctx.resources.displayMetrics.heightPixels - ctx.dp(16)) else ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        )
    }

    fun LinearLayout.add(v: View, topDp: Int = 0, startDp: Int = 0, weight: Float = 0f, widthDp: Int = -1, heightDp: Int = -1): View {
        val lp = (v.layoutParams as? LinearLayout.LayoutParams) ?: LinearLayout.LayoutParams(
            if (orientation == LinearLayout.VERTICAL) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        val p = LinearLayout.LayoutParams(lp)
        if (widthDp >= 0) p.width = context.dp(widthDp)
        if (heightDp >= 0) p.height = context.dp(heightDp)
        if (weight > 0f) { p.weight = weight; if (orientation == LinearLayout.HORIZONTAL) p.width = 0 }
        p.topMargin = context.dp(topDp)
        p.marginStart = context.dp(startDp)
        addView(v, p)
        return v
    }
}
