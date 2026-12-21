package com.picsort.demo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.picsort.demo.data.Samples
import com.picsort.demo.navigation.*
import com.picsort.demo.ui.compression.*
import com.picsort.demo.ui.home.*
import com.picsort.demo.ui.preview.Preview
import com.picsort.demo.ui.review.Review
import com.picsort.demo.ui.settings.SettingsPage
import com.picsort.demo.ui.theme.PicSortTheme
import com.picsort.demo.ui.theme.tokens
import com.picsort.demo.ui.trash.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val model = ViewModelProvider(this)[PicSortModel::class.java]
        setContent {
            val app by model.state.collectAsState()
            val dark = when (app.appearance) {
                Appearance.SYSTEM -> isSystemInDarkTheme()
                Appearance.LIGHT -> false
                Appearance.DARK -> true
            }
            val immersive = app.page is Page.Preview
            SideEffect {
                val bar = if (dark || immersive) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = bar, navigationBarStyle = bar)
            }
            BackHandler(app.stack.size > 1, model::back)
            PicSortTheme(dark) {
                Box(Modifier.fillMaxSize().background(if (immersive) Color(0xFF141414) else tokens.canvas)
                    .windowInsetsPadding(WindowInsets.safeDrawing)) {
                    AnimatedContent(app.page, transitionSpec = {
                        val preview = initialState is Page.Preview || targetState is Page.Preview
                        fadeIn(tween(if (preview) 280 else 140)) togetherWith fadeOut(tween(if (preview) 260 else 100))
                    }, label = "页面") { page ->
                        when (page) {
                            Page.Home -> Home(app, model)
                            Page.Albums -> Albums(app, model)
                            Page.Review -> Review(app, model)
                            Page.Pending -> Pending(app, model)
                            Page.Report -> Report(app, model)
                            Page.Settings -> SettingsPage(app, model)
                            Page.Jobs -> JobsPage(app, model)
                            is Page.Preview -> PicSortTheme(true) { Preview(Samples.byId.getValue(page.id), app, model) }
                            is Page.Compress -> Parameters(Samples.byId.getValue(page.id), app, model)
                            is Page.Compare -> Compare(page, model)
                        }
                    }
                }
            }
        }
    }
}
