package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.data.ProcessInfo
import com.example.ui.HtopViewModel
import com.example.ui.HtopViewModelFactory
import com.example.ui.SortColumn
import com.example.ui.theme.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                MainScreen()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen() {
    val context = LocalContext.current
    val viewModel: HtopViewModel = viewModel(factory = HtopViewModelFactory(context))

    val processes by viewModel.processes.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val isRootMode by viewModel.isRootMode.collectAsStateWithLifecycle()
    val showSystemApps by viewModel.showSystemApps.collectAsStateWithLifecycle()
    val isUsageAccessGranted by viewModel.isUsageAccessGranted.collectAsStateWithLifecycle()
    val isNotificationListenerGranted by viewModel.isNotificationListenerGranted.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val sortColumn by viewModel.sortColumn.collectAsStateWithLifecycle()
    val sortAscending by viewModel.sortAscending.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableStateOf(0) }
    var showStopDialogForApp by remember { mutableStateOf<ProcessInfo?>(null) }
    var showStandardModeExplainerForApp by remember { mutableStateOf<ProcessInfo?>(null) }

    // Start refresh loop in onStart and stop in onStop
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_START) {
                viewModel.checkPermissions()
                viewModel.checkRoot()
                viewModel.startRefreshLoop()
            } else if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                viewModel.stopRefreshLoop()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.stopRefreshLoop()
        }
    }

    // Trigger widget updates whenever list finishes updating
    LaunchedEffect(processes) {
        try {
            val intent = Intent("dev.madvin.htop.REFRESH_WIDGET").apply {
                setPackage(context.packageName)
            }
            context.sendBroadcast(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "htop",
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 24.sp
                        )
                        ModeBadge(isRoot = isRootMode)
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.refreshProcesses() },
                        modifier = Modifier.testTag("manual_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh list"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.List, contentDescription = "Processes") },
                    label = { Text("Processes") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                    label = { Text("Settings") }
                )
            }
        }
    ) { innerPadding ->
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            color = MaterialTheme.colorScheme.background
        ) {
            if (selectedTab == 0) {
                if (!isUsageAccessGranted && !isRootMode) {
                    OnboardingCard(
                        onGrantUsage = {
                            val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                            context.startActivity(intent)
                        },
                        onGrantNotification = {
                            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                            context.startActivity(intent)
                        },
                        isNotificationGranted = isNotificationListenerGranted
                    )
                } else {
                    ProcessesScreen(
                        processes = processes,
                        searchQuery = searchQuery,
                        onSearchChange = { viewModel.setSearchQuery(it) },
                        sortColumn = sortColumn,
                        sortAscending = sortAscending,
                        onSortToggle = { viewModel.toggleSort(it) },
                        isRootMode = isRootMode,
                        onStopClick = { showStopDialogForApp = it },
                        onCellClick = { showStandardModeExplainerForApp = it }
                    )
                }
            } else {
                SettingsScreen(
                    showSystemApps = showSystemApps,
                    onSystemAppsToggle = { viewModel.setShowSystemApps(it) },
                    isRootMode = isRootMode,
                    isUsageGranted = isUsageAccessGranted,
                    isNotificationGranted = isNotificationListenerGranted,
                    onRecheckRoot = { viewModel.checkRoot() },
                    onRecheckPermissions = { viewModel.checkPermissions() }
                )
            }
        }
    }

    // Stop Confirmation Dialog (especially critical for root mode)
    showStopDialogForApp?.let { app ->
        AlertDialog(
            onDismissRequest = { showStopDialogForApp = null },
            icon = { Icon(Icons.Default.Warning, contentDescription = "Warning", tint = MaterialTheme.colorScheme.error) },
            title = { Text("Stop Application") },
            text = {
                Text(
                    text = if (isRootMode) {
                        "Are you sure you want to force stop ${app.appName.ifEmpty { app.packageName }}? This is a guaranteed kill and will lose any unsaved data."
                    } else {
                        "Stop request will be sent to ${app.appName.ifEmpty { app.packageName }}. This is a background kill attempt."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.stopProcess(app.packageName, app.pid) { success ->
                            if (success) {
                                Toast.makeText(context, "Stop requested for ${app.appName}", Toast.LENGTH_SHORT).show()
                            }
                        }
                        showStopDialogForApp = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Stop", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showStopDialogForApp = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Standard Mode Metric Tap Explainer / deep-link to Settings
    showStandardModeExplainerForApp?.let { app ->
        AlertDialog(
            onDismissRequest = { showStandardModeExplainerForApp = null },
            icon = { Icon(Icons.Default.Info, contentDescription = "Info", tint = MaterialTheme.colorScheme.secondary) },
            title = { Text("Standard Mode Limitations") },
            text = {
                Text(
                    text = "Android blocks third-party apps from reading other apps' memory and CPU for security reasons. To view live metrics, Root access is required.\n\nYou can manually inspect this app's storage and memory details in the system settings."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        try {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.parse("package:${app.packageName}")
                            }
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            Toast.makeText(context, "Could not open settings", Toast.LENGTH_SHORT).show()
                        }
                        showStandardModeExplainerForApp = null
                    }
                ) {
                    Text("Inspect in Settings")
                }
            },
            dismissButton = {
                TextButton(onClick = { showStandardModeExplainerForApp = null }) {
                    Text("Dismiss")
                }
            }
        )
    }
}

@Composable
fun ModeBadge(isRoot: Boolean) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (isRoot) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.1f))
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (isRoot) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            )
            Text(
                text = if (isRoot) "Root Mode" else "Standard Mode",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (isRoot) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProcessesScreen(
    processes: List<ProcessInfo>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    sortColumn: SortColumn,
    sortAscending: Boolean,
    onSortToggle: (SortColumn) -> Unit,
    isRootMode: Boolean,
    onStopClick: (ProcessInfo) -> Unit,
    onCellClick: (ProcessInfo) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Search Filter
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("search_input"),
            placeholder = { Text("Filter by name or package...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
            trailingIcon = if (searchQuery.isNotEmpty()) {
                {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear search")
                    }
                }
            } else null,
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline
            ),
            shape = RoundedCornerShape(12.dp)
        )

        // Custom Table
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            // Sticky Table Header
            stickyHeader {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // App name header (Weight 0.40)
                    Row(
                        modifier = Modifier
                            .weight(0.40f)
                            .clickable { onSortToggle(SortColumn.APP) }
                            .testTag("sort_app_header"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "APP" + if (sortColumn == SortColumn.APP) (if (sortAscending) " ▲" else " ▼") else "",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = if (sortColumn == SortColumn.APP) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Memory Header (Weight 0.22)
                    Row(
                        modifier = Modifier
                            .weight(0.22f)
                            .clickable { onSortToggle(SortColumn.MEMORY) }
                            .testTag("sort_memory_header"),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = (if (isRootMode) "MEM" else "STATUS") + if (sortColumn == SortColumn.MEMORY) (if (sortAscending) " ▲" else " ▼") else "",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = if (sortColumn == SortColumn.MEMORY) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // CPU Header (Weight 0.18)
                    Row(
                        modifier = Modifier
                            .weight(0.18f)
                            .clickable { onSortToggle(SortColumn.CPU) }
                            .testTag("sort_cpu_header"),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "CPU%" + if (sortColumn == SortColumn.CPU) (if (sortAscending) " ▲" else " ▼") else "",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = if (sortColumn == SortColumn.CPU) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Stop button column header spacer (Weight 0.20)
                    Box(
                        modifier = Modifier.weight(0.20f),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        Text(
                            text = "KILL",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End
                        )
                    }
                }
            }

            if (processes.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "No processes found",
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        )
                        Text(
                            text = "No processes running",
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Try clearing your search query or enabling 'Show system apps' in Settings.",
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                }
            } else {
                items(processes, key = { it.packageName }) { app ->
                    ProcessRow(
                        app = app,
                        isRootMode = isRootMode,
                        onStopClick = { onStopClick(app) },
                        onCellClick = { onCellClick(app) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                }
            }
        }
    }
}

@Composable
fun ProcessRow(
    app: ProcessInfo,
    isRootMode: Boolean,
    onStopClick: () -> Unit,
    onCellClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // App column (Weight 0.40)
        Row(
            modifier = Modifier.weight(0.40f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (app.icon != null) {
                AsyncImage(
                    model = app.icon,
                    contentDescription = "${app.appName} icon",
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(6.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Android,
                        contentDescription = "Fallback Icon",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column {
                Text(
                    text = app.appName.ifEmpty { app.packageName },
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = app.packageName,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        // Memory Column (Weight 0.22)
        Box(
            modifier = Modifier
                .weight(0.22f)
                .clickable(enabled = !isRootMode) { onCellClick() },
            contentAlignment = Alignment.CenterEnd
        ) {
            if (isRootMode) {
                val mem = app.memorySizeMB ?: 0L
                Text(
                    text = "$mem MB",
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.secondary,
                    textAlign = TextAlign.End
                )
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (app.isActiveNotification) "Active" else "Recent",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (app.isActiveNotification) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Standard limits",
                        modifier = Modifier.size(11.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                }
            }
        }

        // CPU Column (Weight 0.18)
        Box(
            modifier = Modifier
                .weight(0.18f)
                .clickable(enabled = !isRootMode) { onCellClick() },
            contentAlignment = Alignment.CenterEnd
        ) {
            if (isRootMode) {
                val cpu = app.cpuPercent ?: 0.0
                Text(
                    text = "${String.format("%.1f", cpu)}%",
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium,
                    color = if (cpu > 15.0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.End
                )
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "—",
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Standard limits",
                        modifier = Modifier.size(11.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                }
            }
        }

        // Stop Column (Weight 0.20)
        Box(
            modifier = Modifier.weight(0.20f),
            contentAlignment = Alignment.CenterEnd
        ) {
            IconButton(
                onClick = onStopClick,
                modifier = Modifier
                    .size(36.dp)
                    .testTag("stop_button_${app.packageName}")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Stop ${app.appName}",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
fun OnboardingCard(
    onGrantUsage: () -> Unit,
    onGrantNotification: () -> Unit,
    isNotificationGranted: Boolean
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = "Setup guide",
                modifier = Modifier.size(40.dp),
                tint = MaterialTheme.colorScheme.primary
            )

            Text(
                text = "Usage Permission Required",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Text(
                text = "htop requires Usage Access to show which applications run on your system in Standard Mode. To track active foreground/background tasks, please grant this permission.",
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
            )

            Button(
                onClick = onGrantUsage,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Grant Usage Access")
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Recommended Enhancement",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )

            Text(
                text = "An active background app typically has a persistent notification. Granting Notification Listener Access dramatically increases Standard Mode's accuracy.",
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )

            OutlinedButton(
                onClick = onGrantNotification,
                modifier = Modifier.fillMaxWidth(),
                enabled = !isNotificationGranted,
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(if (isNotificationGranted) "Notification Access Active ✅" else "Enable Notification Listener")
            }
        }
    }
}

@Composable
fun SettingsScreen(
    showSystemApps: Boolean,
    onSystemAppsToggle: (Boolean) -> Unit,
    isRootMode: Boolean,
    isUsageGranted: Boolean,
    isNotificationGranted: Boolean,
    onRecheckRoot: () -> Unit,
    onRecheckPermissions: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "htop Configuration",
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Preferences",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.primary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Show System Apps",
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "Display system/OS components",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                    Switch(
                        checked = showSystemApps,
                        onCheckedChange = onSystemAppsToggle,
                        modifier = Modifier.testTag("system_apps_toggle")
                    )
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "System Access & Status",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.primary
                )

                StatusRow(title = "Usage Access", value = isUsageGranted)
                StatusRow(title = "Notification Listener", value = isNotificationGranted)
                StatusRow(title = "Root Privileges", value = isRootMode)

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = onRecheckRoot,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Probe Root")
                    }

                    OutlinedButton(
                        onClick = onRecheckPermissions,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Refresh Sync")
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "About htop for Android",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Text(
                    text = "Inspired by Linux's iconic process monitor, htop brings offline system transparency to Android. Sideloaded build removes app store restriction constraints.\n\nRoot Mode leverages Magisk to display real CPU/RAM metrics and perform true force-stop operations.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
            }
        }
    }
}

@Composable
fun StatusRow(title: String, value: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (value) NeonGreen else DestructiveRed)
            )
            Text(
                text = if (value) "Active / Granted" else "Inactive / Denied",
                fontSize = 12.sp,
                color = if (value) NeonGreen else DestructiveRed,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
