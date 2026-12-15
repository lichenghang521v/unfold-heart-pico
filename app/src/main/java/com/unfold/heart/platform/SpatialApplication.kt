package com.unfold.heart.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import com.unfold.heart.mainApp

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        launch(::mainApp)
    }
}
