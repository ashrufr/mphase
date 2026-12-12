package com.mphase

import androidx.appcompat.app.AppCompatActivity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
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
 * **App frontend**: launchable settings screen controlling every widget
 * option. Shares [MoonWidgetPrefs] with [MoonWidgetConfigActivity]; changes
 * persist and refresh all placed moon widgets.
 *
 * Options:
 *  - Hemisphere (North / South; the south flips the image 180°)
 *  - Dark side transparency (0–100%)
 *  - Dark side color (RGB + presets + live preview + hex)
 *  - Black→transparent cutoff ("black cutoff", 0–255; `0` = exact `#000000`)
 *  - Reset to defaults
 *
 * (Gradient terminator, slight glow, real-moon texture, phase accuracy and
 * battery-minimal scheduling are built-in; see `MoonWidgetSettings`.)
 */
class MoonWidgetAppActivity : AppCompatActivity() {

    private lateinit var transparencySeek: Slider
    private lateinit var transparencyValue: TextView
    private lateinit var redSeek: Slider
    private lateinit var greenSeek: Slider
    private lateinit var blueSeek: Slider
    private lateinit var colorPreview: View
    private lateinit var colorHex: TextView
    private lateinit var blackThresholdSeek: Slider
    private lateinit var blackThresholdValue: TextView
    private lateinit var glowSeek: Slider
    private lateinit var glowValue: TextView
    private lateinit var hemisphereGroup: MaterialButtonToggleGroup
    private lateinit var deathStarCheck: MaterialCheckBox

    private val presets = intArrayOf(
        Color.BLACK,
        Color.argb(0xFF, 22, 21, 20),
        Color.argb(0xFF, 0x30, 0x30, 0x30),
        Color.argb(0xFF, 0x10, 0x18, 0x28),
        Color.argb(0xFF, 0x28, 0x10, 0x10),
        Color.argb(0xFF, 0x10, 0x20, 0x10),
        Color.argb(0xFF, 0x20, 0x18, 0x10),
        Color.WHITE,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_moon_widget_app)

        transparencySeek = findViewById(R.id.app_dark_transparency)
        transparencyValue = findViewById(R.id.app_transparency_value)
        redSeek = findViewById(R.id.app_seek_red)
        greenSeek = findViewById(R.id.app_seek_green)
        blueSeek = findViewById(R.id.app_seek_blue)
        colorPreview = findViewById(R.id.app_color_preview)
        colorHex = findViewById(R.id.app_color_hex)
        blackThresholdSeek = findViewById(R.id.app_black_threshold)
        blackThresholdValue = findViewById(R.id.app_black_threshold_value)
        glowSeek = findViewById(R.id.app_glow)
        glowValue = findViewById(R.id.app_glow_value)
        hemisphereGroup = findViewById(R.id.app_hemisphere_group)
        deathStarCheck = findViewById(R.id.app_death_star)

        loadIntoUi(MoonWidgetPrefs.load(this))

        val listener = Slider.OnChangeListener { _, _, _ ->
            updatePreview()
            updateValueLabels()
        }
        transparencySeek.addOnChangeListener(listener)
        redSeek.addOnChangeListener(listener)
        greenSeek.addOnChangeListener(listener)
        blueSeek.addOnChangeListener(listener)
        blackThresholdSeek.addOnChangeListener(listener)
        glowSeek.addOnChangeListener(listener)

        // preset swatches
        val presetRow = findViewById<LinearLayout>(R.id.app_preset_row)
        for (color in presets) {
            val swatch = View(this)
            val size = (36 * resources.displayMetrics.density).toInt()
            val lp = LinearLayout.LayoutParams(size, size)
            lp.marginEnd = (6 * resources.displayMetrics.density).toInt()
            swatch.layoutParams = lp
            swatch.setBackgroundColor(color)
            swatch.setOnClickListener { setColor(color and 0xFFFFFF) }
            presetRow.addView(swatch)
        }

        findViewById<com.google.android.material.button.MaterialButton>(R.id.app_about).setOnClickListener {
            startActivity(android.content.Intent(this, MoonWidgetAboutActivity::class.java))
        }
        findViewById<com.google.android.material.button.MaterialButton>(R.id.app_reset).setOnClickListener { loadIntoUi(MoonWidgetSettings()) }
        findViewById<com.google.android.material.button.MaterialButton>(R.id.app_done).setOnClickListener { saveAndRefresh() }
    }

    private fun loadIntoUi(s: MoonWidgetSettings) {
        transparencySeek.value = s.darkTransparencyPercent.toFloat()
        setColor(s.darkColor and 0xFFFFFF)
        blackThresholdSeek.value = s.blackThreshold.toFloat()
        glowSeek.value = (s.glowStrength * 100f).coerceIn(0f, 100f)
        hemisphereGroup.check(
            if (s.hemisphere == Hemisphere.SOUTH) R.id.app_hemisphere_south else R.id.app_hemisphere_north,
        )
        deathStarCheck.isChecked = s.deathStar
        updatePreview()
        updateValueLabels()
    }

    private fun currentColor(): Int = Color.rgb(redSeek.value.toInt(), greenSeek.value.toInt(), blueSeek.value.toInt())

    private fun setColor(rgb: Int) {
        redSeek.value = ((rgb shr 16) and 0xFF).toFloat()
        greenSeek.value = ((rgb shr 8) and 0xFF).toFloat()
        blueSeek.value = (rgb and 0xFF).toFloat()
        updatePreview()
    }

    private fun updatePreview() {
        val color = currentColor()
        colorPreview.setBackgroundColor(color)
        colorHex.text = String.format("#%06X", 0xFFFFFF and color)
    }

    private fun updateValueLabels() {
        transparencyValue.text = getString(R.string.config_transparency_value, transparencySeek.value.toInt())
        blackThresholdValue.text = blackThresholdSeek.value.toInt().toString()
        glowValue.text = getString(R.string.config_transparency_value, glowSeek.value.toInt())
    }

    private fun saveAndRefresh() {
        val settings = MoonWidgetSettings(
            darkTransparencyPercent = transparencySeek.value.toInt().coerceIn(0, 100),
            darkColor = currentColor() or (0xFF shl 24),
            blackThreshold = blackThresholdSeek.value.toInt().coerceIn(0, 255),
            glowStrength = glowSeek.value.coerceIn(0f, 100f) / 100f,
            hemisphere = if (hemisphereGroup.checkedButtonId == R.id.app_hemisphere_south) {
                Hemisphere.SOUTH
            } else {
                Hemisphere.NORTH
            },
            deathStar = deathStarCheck.isChecked,
        )
        MoonWidgetPrefs.save(this, settings)
        MoonWidgetRenderer.clearCache()

        val appWidgetManager = AppWidgetManager.getInstance(this)
        val ids = appWidgetManager.getAppWidgetIds(ComponentName(this, MoonWidgetProvider::class.java))
        for (id in ids) MoonWidgetRenderer.update(this, appWidgetManager, id)

        // close the frontend after applying changes
        finish()
    }
}
