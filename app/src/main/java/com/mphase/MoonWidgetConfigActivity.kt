package com.mphase

import androidx.appcompat.app.AppCompatActivity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.slider.Slider
import android.widget.TextView

/**
 * Frontend (app-widget configuration activity) to control the **hemisphere**
 * (North/South, the south flips the image 180°) and the dark side of the moon:
 * **transparency** (0..100%) and **color**.
 *
 * Registered via `android:configure` in `@xml/moon_widget_info`. Settings are
 * persisted in [MoonWidgetPrefs] and applied at render time by
 * [MoonImageProcessor]; all moon widgets refresh on save.
 *
 * Launched by the system when the widget is added; re-launchable for editing.
 */
class MoonWidgetConfigActivity : AppCompatActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    private lateinit var transparencySeek: Slider
    private lateinit var transparencyValue: TextView
    private lateinit var redSeek: Slider
    private lateinit var greenSeek: Slider
    private lateinit var blueSeek: Slider
    private lateinit var colorPreview: View
    private lateinit var colorHex: TextView
    private lateinit var hemisphereGroup: MaterialButtonToggleGroup
    private lateinit var deathStarCheck: MaterialCheckBox

    /** Preset dark-side colors. */
    private val presets = intArrayOf(
        Color.BLACK,
        Color.argb(0xFF, 22, 21, 20),   // real shadowed moon
        Color.argb(0xFF, 0x30, 0x30, 0x30),
        Color.argb(0xFF, 0x10, 0x18, 0x28), // dark blue
        Color.argb(0xFF, 0x28, 0x10, 0x10), // dark red
        Color.argb(0xFF, 0x10, 0x20, 0x10), // dark green
        Color.argb(0xFF, 0x20, 0x18, 0x10), // dark brown
        Color.WHITE,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_moon_widget_config)

        // App-widget configuration contract: default CANCELED until saved.
        setResult(RESULT_CANCELED)
        appWidgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        transparencySeek = findViewById(R.id.dark_transparency)
        transparencyValue = findViewById(R.id.transparency_value)
        redSeek = findViewById(R.id.seek_red)
        greenSeek = findViewById(R.id.seek_green)
        blueSeek = findViewById(R.id.seek_blue)
        colorPreview = findViewById(R.id.color_preview)
        colorHex = findViewById(R.id.color_hex)
        hemisphereGroup = findViewById(R.id.hemisphere_group)
        deathStarCheck = findViewById(R.id.death_star)

        // Load persisted settings.
        val settings = MoonWidgetPrefs.load(this)
        transparencySeek.value = settings.darkTransparencyPercent.toFloat()
        setColor(settings.darkColor and 0xFFFFFF, updateSeekbars = true)
        hemisphereGroup.check(
            if (settings.hemisphere == Hemisphere.SOUTH) R.id.hemisphere_south else R.id.hemisphere_north,
        )
        deathStarCheck.isChecked = settings.deathStar
        updateTransparencyLabel()

        val listener = Slider.OnChangeListener { _, _, _ ->
            updatePreview()
            updateTransparencyLabel()
        }
        transparencySeek.addOnChangeListener(listener)
        redSeek.addOnChangeListener(listener)
        greenSeek.addOnChangeListener(listener)
        blueSeek.addOnChangeListener(listener)

        // Preset swatches.
        val presetRow = findViewById<LinearLayout>(R.id.preset_row)
        for (color in presets) {
            val swatch = View(this)
            val size = (36 * resources.displayMetrics.density).toInt()
            val lp = LinearLayout.LayoutParams(size, size)
            lp.marginEnd = (6 * resources.displayMetrics.density).toInt()
            swatch.layoutParams = lp
            swatch.setBackgroundColor(color)
            swatch.setOnClickListener { setColor(color and 0xFFFFFF, updateSeekbars = true) }
            presetRow.addView(swatch)
        }

        findViewById<com.google.android.material.button.MaterialButton>(R.id.save_button).setOnClickListener { saveAndFinish() }

        updatePreview()
    }

    private fun currentColor(): Int =
        Color.rgb(redSeek.value.toInt(), greenSeek.value.toInt(), blueSeek.value.toInt())

    private fun setColor(rgb: Int, updateSeekbars: Boolean) {
        if (updateSeekbars) {
            redSeek.value = ((rgb shr 16) and 0xFF).toFloat()
            greenSeek.value = ((rgb shr 8) and 0xFF).toFloat()
            blueSeek.value = (rgb and 0xFF).toFloat()
        }
        updatePreview()
    }

    private fun updatePreview() {
        val color = currentColor()
        colorPreview.setBackgroundColor(color)
        colorHex.text = String.format("#%06X", 0xFFFFFF and color)
    }

    private fun updateTransparencyLabel() {
        transparencyValue.text = getString(R.string.config_transparency_value, transparencySeek.value.toInt())
    }

    private fun saveAndFinish() {
        // preserve other persisted options (e.g. black cutoff); only change dark side
        val settings = MoonWidgetPrefs.load(this).copy(
            darkTransparencyPercent = transparencySeek.value.toInt().coerceIn(0, 100),
            darkColor = currentColor() or (0xFF shl 24),
            hemisphere = if (hemisphereGroup.checkedButtonId == R.id.hemisphere_south) {
                Hemisphere.SOUTH
            } else {
                Hemisphere.NORTH
            },
            deathStar = deathStarCheck.isChecked,
        )
        MoonWidgetPrefs.save(this, settings)

        // Refresh every placed widget so changes apply immediately.
        val appWidgetManager = AppWidgetManager.getInstance(this)
        val componentName = ComponentName(this, MoonWidgetProvider::class.java)
        val ids = appWidgetManager.getAppWidgetIds(componentName)
        if (ids.isNotEmpty()) {
            for (id in ids) MoonWidgetRenderer.update(this, appWidgetManager, id)
        } else if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            MoonWidgetRenderer.update(this, appWidgetManager, appWidgetId)
        }

        // App-widget configuration contract: report success + widget id.
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        setResult(RESULT_OK, result)
        finish()
    }
}
