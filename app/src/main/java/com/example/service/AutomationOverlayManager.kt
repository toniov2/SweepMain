package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.graphics.toColorInt
import java.util.Locale

class AutomationOverlayManager(context: Context) {

    private val appContext = context.applicationContext
    private val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var rootOverlayView: FrameLayout? = null
    private var rootLayoutParams: WindowManager.LayoutParams? = null
    private var badgeView: TextView? = null
    private var headlineView: TextView? = null
    private var warningView: TextView? = null
    private var subtitleView: TextView? = null
    private var progressBar: ProgressBar? = null
    private var skipButton: TextView? = null
    private var cancelButton: TextView? = null

    private var skipClickAction: (() -> Unit)? = null
    private var stopClickAction: (() -> Unit)? = null

    fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(appContext)

    fun showOrUpdate(
        title: String,
        subtitle: String,
        currentStep: Int,
        totalSteps: Int,
        isRussian: Boolean = Locale.getDefault().language.equals("ru", ignoreCase = true),
        onSkipClick: () -> Unit = {},
        onStopClick: () -> Unit,
    ) {
        if (!canDrawOverlays()) return
        skipClickAction = onSkipClick
        stopClickAction = onStopClick
        mainHandler.post {
            if (rootOverlayView == null) {
                createOverlay()
            }
            applyLocalizedContent(
                title = title,
                subtitle = subtitle,
                currentStep = currentStep,
                totalSteps = totalSteps,
                isRussian = isRussian,
            )
        }
    }

    /**
     * Temporarily lets Accessibility dispatchGesture taps pass through the touch-blocking
     * scrim to Android Settings underneath, then restores full touch blocking immediately.
     */
    fun setPassThroughForGesture(passThrough: Boolean) {
        mainHandler.post {
            val view = rootOverlayView ?: return@post
            val params = rootLayoutParams ?: return@post
            val nextFlags = if (passThrough) {
                params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            } else {
                params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            }
            if (params.flags != nextFlags) {
                params.flags = nextFlags
                runCatching { windowManager.updateViewLayout(view, params) }
            }
        }
    }

    fun hide() {
        mainHandler.post {
            val view = rootOverlayView ?: return@post
            runCatching { windowManager.removeView(view) }
            rootOverlayView = null
            rootLayoutParams = null
            badgeView = null
            headlineView = null
            warningView = null
            subtitleView = null
            progressBar = null
            skipButton = null
            cancelButton = null
        }
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        appContext.resources.displayMetrics,
    ).toInt()

    @SuppressLint("SetTextI18n")
    private fun applyLocalizedContent(
        title: String,
        subtitle: String,
        currentStep: Int,
        totalSteps: Int,
        isRussian: Boolean,
    ) {
        badgeView?.text = title
        headlineView?.text = if (isRussian) {
            "Идёт очистка кэша приложений"
        } else {
            "Cleaning App Caches"
        }
        warningView?.text = if (isRussian) {
            "Вы не можете пользоваться устройством, пока не закончится процесс очистки, либо нажмите «Отменить»."
        } else {
            "You cannot use your device until cache cleaning finishes, or tap Cancel."
        }
        subtitleView?.text = subtitle
        val safeMax = totalSteps.coerceAtLeast(1)
        progressBar?.max = safeMax
        progressBar?.progress = currentStep.coerceIn(0, safeMax)
        skipButton?.text = if (isRussian) "Пропустить" else "Skip"
        cancelButton?.text = if (isRussian) "Отменить" else "Cancel"
    }

    private fun createOverlay() {
        val accentColor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { appContext.getColor(android.R.color.system_accent1_200) }
                .getOrDefault("#B8C8FF".toColorInt())
        } else {
            "#B8C8FF".toColorInt()
        }

        val onAccentContainer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { appContext.getColor(android.R.color.system_accent1_900) }
                .getOrDefault("#1B2D60".toColorInt())
        } else {
            "#1B2D60".toColorInt()
        }

        val scrimColor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val base = appContext.getColor(android.R.color.system_neutral1_1000)
                Color.argb(236, Color.red(base), Color.green(base), Color.blue(base))
            }.getOrDefault("#EC0F1117".toColorInt())
        } else {
            "#EC0F1117".toColorInt()
        }

        val cardSurface = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val base = appContext.getColor(android.R.color.system_neutral1_900)
                Color.argb(252, Color.red(base), Color.green(base), Color.blue(base))
            }.getOrDefault("#FC1C1F27".toColorInt())
        } else {
            "#FC1C1F27".toColorInt()
        }

        val backdrop = FrameLayout(appContext).apply {
            setBackgroundColor(scrimColor)
            isClickable = true
            isFocusable = false
            setPadding(dp(20), dp(24), dp(20), dp(24))
        }

        val maxCardWidth = minOf(
            dp(420),
            (appContext.resources.displayMetrics.widthPixels - dp(32)).coerceAtLeast(dp(260)),
        )

        val card = LinearLayout(appContext).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(24), dp(24), dp(22))
            isClickable = true
            background = GradientDrawable().apply {
                setColor(cardSurface)
                cornerRadius = dp(32).toFloat()
                setStroke(
                    dp(1),
                    Color.argb(72, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                )
            }
            elevation = dp(18).toFloat()
        }

        val badge = TextView(appContext).apply {
            setTextColor(accentColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            paint.isFakeBoldText = true
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(14), dp(6), dp(14), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.argb(56, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)))
                cornerRadius = dp(20).toFloat()
            }
        }

        val headline = TextView(appContext).apply {
            setTextColor("#F3F4FA".toColorInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = dp(16)
            }
        }

        val warning = TextView(appContext).apply {
            setTextColor("#CFD4E3".toColorInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            gravity = Gravity.CENTER
            setLineSpacing(dp(3).toFloat(), 1f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = dp(10)
            }
        }

        val statusPill = LinearLayout(appContext).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = dp(18)
            }
            background = GradientDrawable().apply {
                setColor("#262A36".toColorInt())
                cornerRadius = dp(20).toFloat()
            }
        }

        val sView = TextView(appContext).apply {
            setTextColor("#E7EAF4".toColorInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            paint.isFakeBoldText = true
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.MIDDLE
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val bar = ProgressBar(appContext, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = false
            progressTintList = ColorStateList.valueOf(accentColor)
            progressBackgroundTintList = ColorStateList.valueOf("#414656".toColorInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(8),
            ).apply {
                topMargin = dp(10)
            }
        }

        statusPill.addView(sView)
        statusPill.addView(bar)

        val btnRow = LinearLayout(appContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = dp(20)
            }
        }

        val skipBtn = TextView(appContext).apply {
            setTextColor(accentColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
            minHeight = dp(50)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f,
            ).apply {
                marginEnd = dp(8)
            }
            background = GradientDrawable().apply {
                setColor(Color.argb(44, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)))
                cornerRadius = dp(25).toFloat()
            }
            setOnClickListener { skipClickAction?.invoke() }
        }

        val stopBtn = TextView(appContext).apply {
            setTextColor("#410004".toColorInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
            minHeight = dp(50)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1.25f,
            )
            background = GradientDrawable().apply {
                setColor("#FFB4AB".toColorInt())
                cornerRadius = dp(25).toFloat()
                setStroke(dp(1), Color.argb(60, Color.red(onAccentContainer), Color.green(onAccentContainer), Color.blue(onAccentContainer)))
            }
            setOnClickListener { stopClickAction?.invoke() }
        }

        btnRow.addView(skipBtn)
        btnRow.addView(stopBtn)

        card.addView(badge)
        card.addView(headline)
        card.addView(warning)
        card.addView(statusPill)
        card.addView(btnRow)

        backdrop.addView(
            card,
            FrameLayout.LayoutParams(
                maxCardWidth,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER,
            ),
        )

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.CENTER
        }

        runCatching {
            windowManager.addView(backdrop, params)
            rootOverlayView = backdrop
            rootLayoutParams = params
            badgeView = badge
            headlineView = headline
            warningView = warning
            subtitleView = sView
            progressBar = bar
            skipButton = skipBtn
            cancelButton = stopBtn
        }
    }
}
