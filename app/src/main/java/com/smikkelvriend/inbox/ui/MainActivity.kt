package com.smikkelvriend.inbox.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.smikkelvriend.inbox.BuildConfig
import com.smikkelvriend.inbox.data.Conversation
import com.smikkelvriend.inbox.data.Message
import com.smikkelvriend.inbox.data.Prefs
import com.smikkelvriend.inbox.data.Store
import com.smikkelvriend.inbox.listen.MessageListener
import com.smikkelvriend.inbox.listen.Notifier
import com.smikkelvriend.inbox.listen.Replier
import com.smikkelvriend.inbox.update.CheckResult
import com.smikkelvriend.inbox.update.InstallResultReceiver
import com.smikkelvriend.inbox.update.Release
import com.smikkelvriend.inbox.update.UpdateScheduler
import com.smikkelvriend.inbox.update.Updater
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface Screen {
    data object Inbox : Screen
    data class Chat(val id: String) : Screen
    data object Settings : Screen
}

class MainActivity : ComponentActivity() {
    private var screen by mutableStateOf<Screen>(Screen.Inbox)
    private var hasAccess by mutableStateOf(false)
    private var update by mutableStateOf<UpdateUi>(UpdateUi.Idle)
    private var hideOriginals by mutableStateOf(true)
    private var release: Release? = null

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        Store.init(this)
        Notifier.createChannel(this)
        hideOriginals = Prefs.hideOriginals(this)
        handleIntent(intent)
        if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)

        setContent {
            InboxTheme {
                Surface(color = MaterialTheme.colorScheme.background) { App() }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        hasAccess = MessageListener.hasAccess(this)
        if (hasAccess && !MessageListener.connected.value) MessageListener.requestRebind(this)
        (screen as? Screen.Chat)?.let { openChat(it.id) }
    }

    override fun onPause() {
        super.onPause()
        Notifier.openConversation = null
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        intent.getStringExtra(Notifier.EXTRA_CONVERSATION)?.let { id ->
            if (Store.conversation(id) != null) openChat(id)
            intent.removeExtra(Notifier.EXTRA_CONVERSATION)
        }
        if (intent.getBooleanExtra(UpdateScheduler.EXTRA_OPEN_UPDATES, false)) {
            intent.removeExtra(UpdateScheduler.EXTRA_OPEN_UPDATES)
            screen = Screen.Settings
            checkUpdate()
        }
    }

    private fun openChat(id: String) {
        screen = Screen.Chat(id)
        Notifier.openConversation = id
        Store.markRead(id)
        Notifier.cancel(this, id)
    }

    @Composable
    private fun App() {
        val changes by Store.changes.collectAsState()
        val actionsVersion by MessageListener.actionsChanged.collectAsState()
        val listening by MessageListener.connected.collectAsState()
        val installError by InstallResultReceiver.status.collectAsState()
        val scope = rememberCoroutineScope()

        // De toegang opnieuw controleren zodra je terugkomt uit de Android-instellingen.
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { hasAccess = MessageListener.hasAccess(this@MainActivity) }
        }
        LaunchedEffect(installError) { installError?.let { update = UpdateUi.Error(it) } }

        if (!hasAccess) {
            SetupScreen(onGrant = ::openNotificationAccess, onAppInfo = ::openAppInfo)
            return
        }

        val conversations by produceState(emptyList<Conversation>(), changes) {
            value = withContext(Dispatchers.IO) { Store.conversations() }
        }

        when (val s = screen) {
            Screen.Inbox -> InboxScreen(
                conversations = conversations,
                listening = listening,
                onOpen = { openChat(it.id) },
                onDelete = { c -> scope.launch(Dispatchers.IO) { Store.deleteConversation(c.id) }; Notifier.cancel(this, c.id) },
                onSettings = { screen = Screen.Settings },
            )
            is Screen.Chat -> {
                BackHandler { Notifier.openConversation = null; screen = Screen.Inbox }
                val conv = conversations.firstOrNull { it.id == s.id } ?: Store.conversation(s.id)
                if (conv == null) {
                    LaunchedEffect(Unit) { screen = Screen.Inbox }
                    return
                }
                val messages by produceState(emptyList<Message>(), changes, s.id) {
                    value = withContext(Dispatchers.IO) { Store.messages(s.id) }
                }
                // Nieuw bericht terwijl het gesprek open staat: meteen als gelezen markeren.
                LaunchedEffect(conv.unread) { if (conv.unread > 0) Store.markRead(s.id) }
                val canReply = actionsVersion >= 0 && MessageListener.actions[s.id]?.reply != null
                ChatScreen(
                    conversation = conv,
                    messages = messages,
                    canReply = canReply,
                    onBack = { Notifier.openConversation = null; screen = Screen.Inbox },
                    onSend = { text -> send(conv, text) },
                    onOpenApp = { openInApp(conv) },
                    onDelete = {
                        Notifier.openConversation = null
                        screen = Screen.Inbox
                        scope.launch(Dispatchers.IO) { Store.deleteConversation(conv.id) }
                    },
                )
            }
            Screen.Settings -> {
                BackHandler { screen = Screen.Inbox }
                SettingsScreen(
                    version = BuildConfig.VERSION_NAME,
                    update = update,
                    hideOriginals = hideOriginals,
                    onHideOriginals = { hideOriginals = it; Prefs.setHideOriginals(this, it) },
                    onBack = { screen = Screen.Inbox },
                    onCheck = ::checkUpdate,
                    onInstall = ::installUpdate,
                    onNotificationAccess = ::openNotificationAccess,
                    onAppNotifications = ::openAppNotificationSettings,
                    onDeleteAll = {
                        scope.launch(Dispatchers.IO) { Store.deleteAll() }
                        Notifier.cancelAll(this)
                    },
                )
            }
        }
    }

    private fun send(conv: Conversation, text: String): Boolean {
        val action = MessageListener.actions[conv.id]?.reply ?: return false
        if (!Replier.send(this, action, text)) return false
        Store.saveSent(conv.id, text)
        return true
    }

    private fun openInApp(conv: Conversation) {
        // Eerst de melding zelf: die opent precies dit gesprek. Anders gewoon de app.
        val open = MessageListener.actions[conv.id]?.open
        if (open != null && runCatching {
                val opts = if (Build.VERSION.SDK_INT >= 34) android.app.ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                    .toBundle() else null
                open.send(this, 0, null, null, null, null, opts)
            }.isSuccess) return
        val launch = packageManager.getLaunchIntentForPackage(conv.pkg)
        if (launch != null) startActivity(launch)
        else Toast.makeText(this, "${conv.source.label} is niet geïnstalleerd.", Toast.LENGTH_SHORT).show()
    }

    private fun openNotificationAccess() {
        val detail = if (Build.VERSION.SDK_INT >= 30) Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                android.content.ComponentName(this, MessageListener::class.java).flattenToString()) else null
        val list = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        try { startActivity(detail ?: list) } catch (e: ActivityNotFoundException) { startActivity(list) }
    }

    private fun openAppInfo() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
    }

    private fun openAppNotificationSettings() {
        startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
    }

    private fun checkUpdate() {
        update = UpdateUi.Checking
        lifecycleScope.launch {
            update = when (val r = Updater.check()) {
                is CheckResult.Available -> { release = r.release; UpdateUi.Available(r.release.version) }
                CheckResult.UpToDate -> UpdateUi.UpToDate
                is CheckResult.Failed -> UpdateUi.Error(r.reason)
            }
        }
    }

    private fun installUpdate() {
        val r = release ?: return checkUpdate()
        if (!Updater.canInstall(this)) {
            Toast.makeText(this, "Sta Inbox toe om apps te installeren, en tik daarna opnieuw.", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            return
        }
        InstallResultReceiver.status.value = null
        update = UpdateUi.Downloading(0f)
        lifecycleScope.launch {
            try {
                val apk = Updater.download(this@MainActivity, r) { p ->
                    runOnUiThread { if (update is UpdateUi.Downloading) update = UpdateUi.Downloading(p) }
                }
                update = UpdateUi.Installing
                withContext(Dispatchers.IO) { Updater.install(this@MainActivity, apk) }
            } catch (e: Exception) {
                update = UpdateUi.Error(e.message ?: "Update mislukt.")
            }
        }
    }
}
