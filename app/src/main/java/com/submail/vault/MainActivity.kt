package com.submail.vault

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.browser.auth.AuthTabIntent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.submail.vault.core.auth.AuthTabLauncher
import com.submail.vault.core.data.ThreadEntity
import com.submail.vault.core.data.VaultDatabase
import com.submail.vault.core.data.VaultRepository
import com.submail.vault.core.network.GmailApiClient
import com.submail.vault.core.security.AccountTokenRecord
import com.submail.vault.core.security.BackingTier
import com.submail.vault.core.security.VaultCryptoStore
import com.submail.vault.core.security.VaultLockMode
import com.submail.vault.core.security.VaultSecrets
import com.submail.vault.ui.reader.HardenedEmailWebView
import com.submail.vault.ui.theme.SubMailMotion
import com.submail.vault.ui.theme.SubMailTheme
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

enum class VaultTab(val label: String) {
    INBOX("Inbox"),
    LABELS("Labels"),
    ACCOUNTS("Accounts"),
    VAULT("Vault")
}

class MainActivity : FragmentActivity() {
    private lateinit var cryptoStore: VaultCryptoStore
    private lateinit var repository: VaultRepository
    private var statusMessage by mutableStateOf<String?>(null)

    private val authTabLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callbackUri = result.data?.data ?: return@registerForActivityResult
        lifecycleScope.launch {
            runCatching { repository.handleAuthCallback(callbackUri) }
                .onSuccess { record ->
                    statusMessage = "Added ${record.email}"
                    runCatching { repository.syncAccount(record) }
                }
                .onFailure { err -> statusMessage = err.message ?: "Sign-in failed." }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        cryptoStore = VaultCryptoStore(this)
        val api = GmailApiClient(BuildConfig.GOOGLE_OAUTH_CLIENT_ID, cryptoStore)

        setContent {
            var repoReady by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                val passphrase = cryptoStore.getOrCreateSqlCipherPassphrase()
                val db = VaultDatabase.open(this@MainActivity, passphrase)
                repository = VaultRepository(
                    clientId = BuildConfig.GOOGLE_OAUTH_CLIENT_ID,
                    redirectUri = BuildConfig.OAUTH_REDIRECT_URI,
                    cryptoStore = cryptoStore,
                    database = db,
                    api = api
                )
                repoReady = true
            }

            SubMailTheme {
                if (!repoReady) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    SubMailVaultApp(
                        repository = repository,
                        backingTier = cryptoStore.keyInfo.tier,
                        statusBanner = statusMessage,
                        onClearStatus = { statusMessage = null },
                        onAddAccount = { launchAuthTab() },
                        onOpenExternalLink = { url ->
                            runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                        }
                    )
                }
            }
        }
    }

    private fun launchAuthTab() {
        if (BuildConfig.GOOGLE_OAUTH_CLIENT_ID.isBlank()) {
            statusMessage = "Missing oauth.client.id in local.properties / build config."
            return
        }
        val req = repository.startSignIn()
        val intent = AuthTabLauncher.buildIntent(this, preferEphemeral = true)
        AuthTabLauncher.launch(intent, authTabLauncher, req.authorizationUrl, "com.submail.vault")
    }
}

@Composable
private fun SubMailVaultApp(
    repository: VaultRepository,
    backingTier: BackingTier,
    statusBanner: String?,
    onClearStatus: () -> Unit,
    onAddAccount: () -> Unit,
    onOpenExternalLink: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val secrets by repository.observeSecrets().collectAsState(initial = VaultSecrets())
    val accounts = remember(secrets.accounts) { secrets.accounts.values.sortedBy { it.email } }

    var selectedTab by remember { mutableStateOf(VaultTab.INBOX) }
    var selectedAccountId by remember { mutableStateOf<String?>(null) }
    var activeLabel by remember { mutableStateOf("INBOX") }
    var accountMenuOpen by remember { mutableStateOf(false) }
    var isSyncing by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    var openThread by remember { mutableStateOf<ThreadEntity?>(null) }

    val activeAccount = accounts.firstOrNull { it.accountId == selectedAccountId } ?: accounts.firstOrNull()
    val threads by remember(activeAccount?.accountId, activeLabel) {
        if (activeAccount == null) flowOf(emptyList()) else repository.observeThreads(activeAccount.accountId, activeLabel)
    }.collectAsState(initial = emptyList())

    if (openThread != null && activeAccount != null) {
        ThreadReaderScreen(
            repository = repository,
            account = activeAccount,
            thread = openThread!!,
            onBack = { openThread = null },
            onOpenExternalLink = onOpenExternalLink
        )
        return
    }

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
                            Text(
                                text = activeAccount?.email ?: "No account added",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Switch subsidiary account", modifier = Modifier.size(18.dp))
                        }
                    }
                    DropdownMenu(expanded = accountMenuOpen, onDismissRequest = { accountMenuOpen = false }) {
                        accounts.forEach { acc ->
                            DropdownMenuItem(
                                text = { Text(acc.email) },
                                onClick = { selectedAccountId = acc.accountId; accountMenuOpen = false }
                            )
                        }
                        if (accounts.isNotEmpty()) HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Add subsidiary Gmail") },
                            leadingIcon = { Icon(Icons.Rounded.Add, null) },
                            onClick = { accountMenuOpen = false; onAddAccount() }
                        )
                    }
                }
                IconButton(
                    enabled = activeAccount != null && !isSyncing,
                    onClick = {
                        val acc = activeAccount ?: return@IconButton
                        scope.launch {
                            isSyncing = true
                            localError = null
                            runCatching { repository.syncAccount(acc, activeLabel) }
                                .onFailure { localError = it.message ?: "Sync failed." }
                            isSyncing = false
                        }
                    }
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Sync active account now", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar(modifier = Modifier.navigationBarsPadding(), containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                NavigationBarItem(selected = selectedTab == VaultTab.INBOX, onClick = { selectedTab = VaultTab.INBOX }, icon = { Icon(Icons.Rounded.Inbox, "Inbox") }, label = { Text("Inbox") })
                NavigationBarItem(selected = selectedTab == VaultTab.LABELS, onClick = { selectedTab = VaultTab.LABELS }, icon = { Icon(Icons.AutoMirrored.Rounded.Label, "Labels") }, label = { Text("Labels") })
                NavigationBarItem(selected = selectedTab == VaultTab.ACCOUNTS, onClick = { selectedTab = VaultTab.ACCOUNTS }, icon = { Icon(Icons.Rounded.AccountCircle, "Accounts") }, label = { Text("Accounts") })
                NavigationBarItem(selected = selectedTab == VaultTab.VAULT, onClick = { selectedTab = VaultTab.VAULT }, icon = { Icon(Icons.Rounded.Shield, "Vault") }, label = { Text("Vault") })
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 16.dp)) {
            val banner = localError ?: statusBanner
            if (!banner.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).clickable { localError = null; onClearStatus() }
                ) {
                    Text(text = banner, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                }
            }

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = { (fadeIn(SubMailMotion.vaultUnlockTween()) + scaleIn(initialScale = 0.985f)) togetherWith fadeOut(SubMailMotion.vaultUnlockTween()) },
                label = "VaultTabTransition",
                modifier = Modifier.fillMaxSize()
            ) { tab ->
                when (tab) {
                    VaultTab.INBOX -> InboxSection(
                        account = activeAccount,
                        threads = threads,
                        label = activeLabel,
                        onThreadClick = { openThread = it },
                        onAddAccount = onAddAccount
                    )
                    VaultTab.LABELS -> LabelsSection(
                        activeLabel = activeLabel,
                        onSelectLabel = {
                            activeLabel = it
                            selectedTab = VaultTab.INBOX
                        }
                    )
                    VaultTab.ACCOUNTS -> AccountsSection(
                        accounts = accounts,
                        onAddAccount = onAddAccount,
                        onRemoveAccount = { id -> scope.launch { repository.removeAccount(id) } }
                    )
                    VaultTab.VAULT -> VaultSettingsSection(
                        selectedMode = secrets.lockMode,
                        backingTier = backingTier,
                        onSelectMode = { mode -> scope.launch { repository.updateLockMode(mode) } }
                    )
                }
            }
        }
    }
}

@Composable
private fun InboxSection(
    account: AccountTokenRecord?,
    threads: List<ThreadEntity>,
    label: String,
    onThreadClick: (ThreadEntity) -> Unit,
    onAddAccount: () -> Unit
) {
    if (account == null) {
        Column(modifier = Modifier.fillMaxWidth().padding(top = 24.dp)) {
            EmptyStateCard("No subsidiary Gmail connected", "Connect an account using ephemeral Chrome Auth Tab + PKCE (S256). Zero system Google Account or App Passwords.")
            Spacer(Modifier.height(16.dp))
            Button(onClick = onAddAccount, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Add, null)
                Spacer(Modifier.width(8.dp))
                Text("Add subsidiary Gmail")
            }
        }
        return
    }
    if (threads.isEmpty()) {
        EmptyStateCard("No messages in $label", "Tap Refresh to run an on-demand sync for ${account.email}. Threads stay strictly isolated to this account.")
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(threads, key = { "${it.accountId}:${it.threadId}" }) { thread ->
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainer).clickable { onThreadClick(thread) }.padding(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (thread.isUnread) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = thread.sender,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (thread.isUnread) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = thread.subject,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (thread.isUnread) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (thread.snippet.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = thread.snippet,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun LabelsSection(activeLabel: String, onSelectLabel: (String) -> Unit) {
    val labels = listOf("INBOX", "STARRED", "SENT", "DRAFT", "SPAM", "TRASH")
    Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text("Gmail Labels", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(labels) { label ->
                FilterChip(selected = activeLabel == label, onClick = { onSelectLabel(label) }, label = { Text(label.lowercase().replaceFirstChar { it.uppercase() }) })
            }
        }
    }
}

@Composable
private fun AccountsSection(
    accounts: List<AccountTokenRecord>,
    onAddAccount: () -> Unit,
    onRemoveAccount: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(top = 12.dp)) {
        Button(onClick = onAddAccount, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.Add, null)
            Spacer(Modifier.width(8.dp))
            Text("Add subsidiary Gmail")
        }
        Spacer(Modifier.height(12.dp))
        if (accounts.isEmpty()) {
            EmptyStateCard("Zero connected accounts", "Tokens stay encrypted in Tink StreamingAead wrapped by StrongBox/TEE. Nothing is added to Android Settings → Accounts.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(accounts, key = { it.accountId }) { acc ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(acc.email, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Isolated SQLCipher cache", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onRemoveAccount(acc.accountId) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Remove account and wipe cache")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThreadReaderScreen(
    repository: VaultRepository,
    account: AccountTokenRecord,
    thread: ThreadEntity,
    onBack: () -> Unit,
    onOpenExternalLink: (String) -> Unit
) {
    val darkMode = isSystemInDarkTheme()
    var allowRemoteImages by remember { mutableStateOf(false) }
    var htmlDoc by remember { mutableStateOf<String?>(null) }
    var blockedCount by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(thread.threadId, allowRemoteImages, darkMode) {
        error = null
        runCatching { repository.loadSanitizedEmail(account, thread, allowRemoteImages, darkMode) }
            .onSuccess { htmlDoc = it.htmlDocument; blockedCount = it.blockedRemoteImageCount }
            .onFailure { error = it.message ?: "Failed to load message body." }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                Column(Modifier.weight(1f)) {
                    Text(thread.subject, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(thread.sender, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (blockedCount > 0 || allowRemoteImages) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (allowRemoteImages) "Remote images allowed" else "$blockedCount remote image(s) blocked",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Switch(checked = allowRemoteImages, onCheckedChange = { allowRemoteImages = it })
                }
            }
            when {
                error != null -> EmptyStateCard("Could not load email", error!!)
                htmlDoc == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                else -> HardenedEmailWebView(
                    sanitizedHtml = htmlDoc!!,
                    allowRemoteImages = allowRemoteImages,
                    onLinkTapped = onOpenExternalLink,
                    modifier = Modifier.fillMaxSize()
                )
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
private fun VaultSettingsSection(
    selectedMode: VaultLockMode,
    backingTier: BackingTier,
    onSelectMode: (VaultLockMode) -> Unit
) {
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
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Keystore backing: ${backingTier.name}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(12.dp))
        options.forEach { (mode, label) ->
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onSelectMode(mode) }.padding(vertical = 8.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = selectedMode == mode, onClick = { onSelectMode(mode) })
                Spacer(Modifier.width(8.dp))
                Text(text = label, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
