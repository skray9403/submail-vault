package com.submail.vault

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.submail.vault.core.security.VaultLockMode
import com.submail.vault.ui.theme.SubMailMotion
import com.submail.vault.ui.theme.SubMailTheme

enum class VaultTab(val label: String) {
    INBOX("Inbox"),
    LABELS("Labels"),
    ACCOUNTS("Accounts"),
    VAULT("Vault")
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { SubMailTheme { SubMailVaultApp() } }
    }
}

@Composable
private fun SubMailVaultApp() {
    var selectedTab by remember { mutableStateOf(VaultTab.INBOX) }
    var selectedAccountIndex by remember { mutableIntStateOf(0) }
    var lockMode by remember { mutableStateOf(VaultLockMode.TIMED_GRACE_PERIOD) }
    var accountMenuOpen by remember { mutableStateOf(false) }
    val accounts = listOf("alias1@gmail.com", "alias2@gmail.com")
    val activeAccount = accounts[selectedAccountIndex]

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.clickable { accountMenuOpen = true }
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                            Spacer(Modifier.width(8.dp))
                            Text(text = activeAccount, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
                            Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Switch subsidiary account", modifier = Modifier.size(18.dp))
                        }
                    }
                    DropdownMenu(expanded = accountMenuOpen, onDismissRequest = { accountMenuOpen = false }) {
                        accounts.forEachIndexed { index, email ->
                            DropdownMenuItem(text = { Text(email) }, onClick = { selectedAccountIndex = index; accountMenuOpen = false })
                        }
                    }
                }
                IconButton(onClick = { }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Sync active account now", tint = MaterialTheme.colorScheme.primary)
                }
            }
        },
        bottomBar = {
            NavigationBar(modifier = Modifier.navigationBarsPadding(), containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                NavigationBarItem(selected = selectedTab == VaultTab.INBOX, onClick = { selectedTab = VaultTab.INBOX }, icon = { Icon(Icons.Rounded.Inbox, "Inbox") }, label = { Text("Inbox") })
                NavigationBarItem(selected = selectedTab == VaultTab.LABELS, onClick = { selectedTab = VaultTab.LABELS }, icon = { Icon(Icons.Rounded.Label, "Labels") }, label = { Text("Labels") })
                NavigationBarItem(selected = selectedTab == VaultTab.ACCOUNTS, onClick = { selectedTab = VaultTab.ACCOUNTS }, icon = { Icon(Icons.Rounded.AccountCircle, "Accounts") }, label = { Text("Accounts") })
                NavigationBarItem(selected = selectedTab == VaultTab.VAULT, onClick = { selectedTab = VaultTab.VAULT }, icon = { Icon(Icons.Rounded.Shield, "Vault") }, label = { Text("Vault") })
            }
        }
    ) { innerPadding ->
        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = { (fadeIn(SubMailMotion.vaultUnlockTween()) + scaleIn(initialScale = 0.985f)) togetherWith fadeOut(SubMailMotion.vaultUnlockTween()) },
            label = "VaultTabTransition",
            modifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 16.dp)
        ) { tab ->
            when (tab) {
                VaultTab.INBOX -> EmptyStateCard("No messages synced for $activeAccount", "Tap Refresh to run an on-demand delta sync. Threads stay strictly isolated to this account.")
                VaultTab.LABELS -> EmptyStateCard("Labels ($activeAccount)", "Starred, Sent, Drafts, Spam, and custom Gmail labels load on demand.")
                VaultTab.ACCOUNTS -> EmptyStateCard("Add subsidiary Gmail via Auth Tab", "Uses ephemeral Chrome Auth Tab + PKCE (S256). Zero system Google Account or App Passwords.")
                VaultTab.VAULT -> VaultSettingsSection(selectedMode = lockMode, onSelectMode = { lockMode = it })
            }
        }
    }
}

@Composable
private fun EmptyStateCard(title: String, body: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 24.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(20.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(6.dp))
        Text(text = body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun VaultSettingsSection(selectedMode: VaultLockMode, onSelectMode: (VaultLockMode) -> Unit) {
    val options = listOf(
        VaultLockMode.DEVICE_UNLOCK_ONLY to "Unlocked with device lock",
        VaultLockMode.TIMED_GRACE_PERIOD to "Timed biometric grace period (5 min)",
        VaultLockMode.STRICT_IMMEDIATE to "Strict immediate biometric lock",
        VaultLockMode.PER_ACCOUNT_LOCK to "Per-account biometric lock"
    )
    Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Lock, contentDescription = "StrongBox Vault Lock", tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text(text = "StrongBox Vault Lock Mode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(12.dp))
        options.forEach { (mode, label) ->
            Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onSelectMode(mode) }.padding(vertical = 8.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = selectedMode == mode, onClick = { onSelectMode(mode) })
                Spacer(Modifier.width(8.dp))
                Text(text = label, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
