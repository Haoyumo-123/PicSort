package com.picsort.demo

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.picsort.demo.data.Samples
import com.picsort.demo.navigation.*
import com.picsort.demo.platform.MediaChanges
import com.picsort.demo.platform.galleryPermissions
import com.picsort.demo.ui.compression.*
import com.picsort.demo.ui.home.*
import com.picsort.demo.ui.preview.Preview
import com.picsort.demo.ui.review.Review
import com.picsort.demo.ui.settings.SettingsPage
import com.picsort.demo.ui.theme.PicSortTheme
import com.picsort.demo.ui.theme.tokens
import com.picsort.demo.ui.trash.*
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var model: PicSortModel
    private lateinit var changes: MediaChanges
    private val permissionRequest = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        model.refresh(invalidateAccess = true)
    }

    private val trashConsent = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val launchFailed = result.data?.hasExtra(
            ActivityResultContracts.StartIntentSenderForResult.EXTRA_SEND_INTENT_EXCEPTION,
        ) == true
        model.receiveTrashResult(result.resultCode == Activity.RESULT_OK, launchFailed)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        model = ViewModelProvider(this)[PicSortModel::class.java]
        changes = MediaChanges(applicationContext) { model.refresh() }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.trashRequests.collect { request ->
                    try {
                        trashConsent.launch(IntentSenderRequest.Builder(request).build())
                    } catch (_: RuntimeException) {
                        model.receiveTrashResult(approved = false, launchFailed = true)
                    }
                }
            }
        }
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
                        if (app.loading && app.catalog.media.isEmpty() && page !in listOf(Page.Home, Page.Settings)) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        } else when (page) {
                            Page.Home -> Home(app, model, ::requestGallery, ::accessSettings)
                            Page.Albums -> Albums(app, model)
                            Page.Review -> Review(app, model)
                            Page.Pending -> Pending(app, model)
                            Page.Report -> Report(app, model)
                            Page.Settings -> SettingsPage(app, model, ::requestGallery, ::accessSettings)
                            Page.Jobs -> if (app.catalog.demo) JobsPage(app, model) else LocalJobs(model)
                            Page.Batch -> BatchCompression(app, model)
                            is Page.Output -> LocalOutput(page.id, app, model)
                            is Page.Preview -> app.catalog.byId[page.id]?.let { media ->
                                PicSortTheme(true) { Preview(media, app, model) }
                            } ?: Unit
                            is Page.Compress -> app.catalog.byId[page.id]?.let { Parameters(it, app, model) } ?: MediaUnavailable(model)
                            is Page.Compare -> if (app.catalog.demo) Compare(page, model) else Unit
                        }
                    }
                }
                if (app.storageReady && app.storageError) AlertDialog(
                    onDismissRequest = model::clearStorageError,
                    title = { Text("保存未完成") },
                    text = { Text("请稍后重试。此前保存的整理记录仍可查看。") },
                    confirmButton = { TextButton(onClick = model::clearStorageError) { Text("关闭") } },
                )
                if (app.newSession != null) AlertDialog(
                    onDismissRequest = model::cancelNewSession,
                    title = { Text("新建整理？") },
                    text = { Text("新会话会替换当前整理进度。待删除标记继续保留。") },
                    confirmButton = { TextButton(onClick = model::confirmNewSession) { Text("新建整理") } },
                    dismissButton = { TextButton(onClick = model::cancelNewSession) { Text("取消") } },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        changes.start()
        model.compression.foreground(true)
    }

    override fun onResume() {
        super.onResume()
        model.refresh(invalidateAccess = model.state.value.access.partial)
    }

    override fun onStop() {
        model.compression.foreground(false)
        changes.stop()
        super.onStop()
    }

    private fun requestGallery() = permissionRequest.launch(galleryPermissions())

    private fun accessSettings() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
    }
}
