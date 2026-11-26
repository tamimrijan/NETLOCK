package com.netlock.firewall.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.netlock.firewall.firewall.StartResult
import com.netlock.firewall.system.Notifications
import com.netlock.firewall.ui.theme.NetlockTheme

enum class PendingDialog { INTRO, OTHER_VPN, CONSENT_DENIED }

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()
    private var dialog by mutableStateOf<PendingDialog?>(null)
    private var lastAppRefresh = 0L

    private val vpnConsent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            startFirewallNow()
        } else {
            dialog = PendingDialog.CONSENT_DENIED
        }
    }

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        // Either way, continue: the firewall works without notifications, the user just sees less.
        startFirewallNow()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            NetlockTheme(settings.theme, settings.dynamicColor) {
                NetlockRoot(
                    vm = vm,
                    pendingDialog = dialog,
                    onDismissDialog = { dialog = null },
                    onIntroAccepted = {
                        vm.updateSettings { it.copy(introSeen = true) }
                        dialog = null
                        continueEnable()
                    },
                    onOtherVpnAccepted = {
                        dialog = null
                        continueEnable(skipVpnCheck = true)
                    },
                    onToggleFirewall = { enable -> if (enable) requestEnable() else vm.controller.stop(this) },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        Notifications.cancelStopped(this)
        vm.refreshUsage()
        vm.refreshActivity()
        val now = SystemClock.elapsedRealtime()
        if (now - lastAppRefresh > 60_000 || lastAppRefresh == 0L) {
            lastAppRefresh = now
            vm.refreshApps()
        }
        // Self-heal: the user wants protection, the firewall is not running, and consent exists.
        val s = vm.settings.value
        if (s.firewallEnabled && !vm.status.value.isRunning && vm.controller.hasVpnConsent()) {
            vm.controller.start(this)
        }
    }

    private fun requestEnable() {
        if (!vm.settings.value.introSeen) {
            dialog = PendingDialog.INTRO
            return
        }
        continueEnable()
    }

    private fun continueEnable(skipVpnCheck: Boolean = false) {
        if (!skipVpnCheck && vm.controller.otherVpnActive()) {
            dialog = PendingDialog.OTHER_VPN
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        startFirewallNow()
    }

    private fun startFirewallNow() {
        when (val r = vm.controller.start(this)) {
            is StartResult.NeedsConsent -> vpnConsent.launch(r.intent)
            is StartResult.Failed -> vm.message("Could not start the firewall: ${r.reason}")
            StartResult.Started -> Unit
        }
    }
}
