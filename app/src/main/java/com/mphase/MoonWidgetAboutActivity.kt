package com.mphase

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton

/** About screen: app name, description, credits, license. */
class MoonWidgetAboutActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_moon_widget_about)
        findViewById<MaterialButton>(R.id.about_close).setOnClickListener { finish() }
    }
}
