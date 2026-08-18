package com.example.fitnessapp

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    companion object {
        private const val NOTIFICATION_PERMISSION_CODE = 100
        private const val OVERLAY_PERMISSION_CODE = 101
    }

    private lateinit var webView: WebView

    inner class AndroidBridge {

        /**
         * HTML 开始组间休息时调用。
         */
        @JavascriptInterface
        fun startRestTimer(seconds: Int, exerciseName: String) {
            runOnUiThread {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    requestOverlayPermission()
                }

                val intent = Intent(
                    this@MainActivity,
                    RestTimerService::class.java
                ).apply {
                    action = RestTimerService.ACTION_START
                    putExtra(
                        RestTimerService.EXTRA_SECONDS,
                        seconds.coerceIn(1, 3600)
                    )
                    putExtra(
                        RestTimerService.EXTRA_EXERCISE_NAME,
                        exerciseName
                    )
                }

                ContextCompat.startForegroundService(
                    this@MainActivity,
                    intent
                )
            }
        }

        /**
         * 保留旧接口，防止旧 HTML 调用时报错。
         * 新版计时完成、振动和通知均由 RestTimerService 负责。
         */
        @JavascriptInterface
        fun restFinished() = Unit

        /**
         * 完成一个训练动作时短震动。
         */
        @JavascriptInterface
        fun exerciseCompleted() {
            runOnUiThread {
                VibrationHelper.vibrateExerciseCompleted(
                    this@MainActivity
                )
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        RestTimerService.ensureNotificationChannels(this)
        requestNotificationPermission()

        webView = findViewById(R.id.webView)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            allowFileAccess = true
            allowContentAccess = true
        }

        webView.webViewClient = WebViewClient()
        webView.addJavascriptInterface(AndroidBridge(), "NativeApp")

        if (savedInstanceState == null) {
            webView.loadUrl("file:///android_asset/index.html")
        } else {
            webView.restoreState(savedInstanceState)
        }

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (webView.canGoBack()) {
                        webView.goBack()
                    } else {
                        finish()
                    }
                }
            }
        )
    }

    private fun requestNotificationPermission() {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                NOTIFICATION_PERMISSION_CODE
            )
        }
    }

    private fun requestOverlayPermission() {
        if (Settings.canDrawOverlays(this)) return

        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        startActivityForResult(intent, OVERLAY_PERMISSION_CODE)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        webView.saveState(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        webView.removeJavascriptInterface("NativeApp")
        webView.destroy()
        super.onDestroy()
    }
}