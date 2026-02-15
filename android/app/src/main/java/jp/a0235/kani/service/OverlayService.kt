package jp.a0235.kani.service

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import jp.a0235.kani.KaniApp
import jp.a0235.kani.MainActivity
import jp.a0235.kani.R
import jp.a0235.kani.speech.SpeechRecognizerManager
import jp.a0235.kani.speech.SpeechResult
import jp.a0235.kani.speech.TextToSpeechManager
import jp.a0235.kani.ui.chat.ChatScreen
import jp.a0235.kani.ui.chat.ChatViewModel
import jp.a0235.kani.ui.theme.KaniTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class OverlayService : Service(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry

    private val store = ViewModelStore()
    override val viewModelStore: ViewModelStore get() = store

    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    private var windowManager: WindowManager? = null
    private var overlayView: ComposeView? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private lateinit var viewModel: ChatViewModel
    private lateinit var speechManager: SpeechRecognizerManager
    private lateinit var ttsManager: TextToSpeechManager

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        viewModel = ChatViewModel()
        speechManager = SpeechRecognizerManager(this)
        ttsManager = TextToSpeechManager(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, createNotification())

        val show = intent?.getBooleanExtra(EXTRA_SHOW, false) ?: false
        val autoListen = intent?.getBooleanExtra(EXTRA_AUTO_LISTEN, false) ?: false

        if (show) {
            showOverlay()
            if (autoListen && hasRecordPermission()) {
                startListening()
            }
        }

        return START_NOT_STICKY
    }

    private fun showOverlay() {
        if (overlayView != null) return

        lifecycleRegistry.currentState = Lifecycle.State.RESUMED

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        )
        params.gravity = Gravity.BOTTOM

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@OverlayService)
            setViewTreeViewModelStoreOwner(this@OverlayService)
            setViewTreeSavedStateRegistryOwner(this@OverlayService)

            setContent {
                OverlayContent(
                    viewModel = viewModel,
                    onDismiss = { hideOverlay() },
                )
            }
        }

        windowManager?.addView(view, params)
        overlayView = view
    }

    private fun hideOverlay() {
        overlayView?.let {
            windowManager?.removeView(it)
        }
        overlayView = null
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
        ttsManager.stop()
        stopSelf()
    }

    private fun startListening() {
        viewModel.setListening(true)
        serviceScope.launch {
            speechManager.listen().collect { result ->
                when (result) {
                    is SpeechResult.Final -> {
                        viewModel.setListening(false)
                        viewModel.sendMessage(result.text)
                    }
                    is SpeechResult.Error -> {
                        viewModel.setListening(false)
                    }
                    else -> {}
                }
            }
        }
    }

    private fun hasRecordPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun createNotification(): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )

        return Notification.Builder(this, KaniApp.CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_title))
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(pendingIntent)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        hideOverlay()
        serviceScope.cancel()
        speechManager.destroy()
        ttsManager.destroy()
        store.clear()
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        super.onDestroy()
    }

    @Composable
    private fun OverlayContent(
        viewModel: ChatViewModel,
        onDismiss: () -> Unit,
    ) {
        val state by viewModel.uiState.collectAsState()

        // Handle TTS + auto-listen cycle
        LaunchedEffect(state.lastResponseText) {
            if (state.lastResponseText.isNotEmpty()) {
                val text = viewModel.consumeLastResponse()
                ttsManager.speak(text)
                // After TTS completes, start listening again
                if (hasRecordPermission()) {
                    startListening()
                }
            }
        }

        // Handle listen request from ViewModel
        LaunchedEffect(state.shouldStartListening) {
            if (state.shouldStartListening) {
                viewModel.consumeListeningRequest()
            }
        }

        KaniTheme {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.4f))
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                    ) { onDismiss() },
                contentAlignment = Alignment.BottomCenter,
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 200.dp, max = 500.dp)
                        .padding(8.dp)
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                        ) { /* consume clicks on the card */ },
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    color = jp.a0235.kani.ui.theme.KaniSurface,
                ) {
                    ChatScreen(
                        state = state,
                        onSendMessage = { viewModel.sendMessage(it) },
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }

    companion object {
        const val EXTRA_AUTO_LISTEN = "auto_listen"
        const val EXTRA_SHOW = "show"
        private const val NOTIFICATION_ID = 1
    }
}
