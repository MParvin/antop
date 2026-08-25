package com.example.ui

import android.app.AppOpsManager
import android.content.Context
import android.os.Process
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.ProcessInfo
import com.example.data.ProcessRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class SortColumn {
    APP, MEMORY, CPU
}

class HtopViewModel(private val context: Context) : ViewModel() {

    private val repository = ProcessRepository(context)
    private val prefs = context.getSharedPreferences("htop_prefs", Context.MODE_PRIVATE)

    private val _processes = MutableStateFlow<List<ProcessInfo>>(emptyList())
    val processes: StateFlow<List<ProcessInfo>> = _processes.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _isRootMode = MutableStateFlow(false)
    val isRootMode: StateFlow<Boolean> = _isRootMode.asStateFlow()

    private val _showSystemApps = MutableStateFlow(prefs.getBoolean("show_system_apps", false))
    val showSystemApps: StateFlow<Boolean> = _showSystemApps.asStateFlow()

    private val _isUsageAccessGranted = MutableStateFlow(false)
    val isUsageAccessGranted: StateFlow<Boolean> = _isUsageAccessGranted.asStateFlow()

    private val _isNotificationListenerGranted = MutableStateFlow(false)
    val isNotificationListenerGranted: StateFlow<Boolean> = _isNotificationListenerGranted.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortColumn = MutableStateFlow(SortColumn.APP)
    val sortColumn: StateFlow<SortColumn> = _sortColumn.asStateFlow()

    private val _sortAscending = MutableStateFlow(true)
    val sortAscending: StateFlow<Boolean> = _sortAscending.asStateFlow()

    private var refreshJob: Job? = null

    init {
        checkPermissions()
        checkRoot()
    }

    fun checkPermissions() {
        _isUsageAccessGranted.value = hasUsageStatsPermission()
        _isNotificationListenerGranted.value = hasNotificationListenerPermission()
    }

    fun checkRoot() {
        viewModelScope.launch {
            _isRootMode.value = repository.isRootAvailable()
        }
    }

    private fun hasUsageStatsPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.noteOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun hasNotificationListenerPermission(): Boolean {
        val packageNames = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        )
        return packageNames != null && packageNames.contains(context.packageName)
    }

    fun setShowSystemApps(show: Boolean) {
        _showSystemApps.value = show
        prefs.edit().putBoolean("show_system_apps", show).apply()
        refreshProcesses()
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleSort(column: SortColumn) {
        if (_sortColumn.value == column) {
            _sortAscending.value = !_sortAscending.value
        } else {
            _sortColumn.value = column
            _sortAscending.value = true // Reset to ascending on first tap of a new column
        }
    }

    fun startRefreshLoop() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            while (true) {
                // Only load if usage access is granted, or in root mode
                if (_isUsageAccessGranted.value || _isRootMode.value) {
                    loadProcesses()
                }
                delay(2000L)
            }
        }
    }

    fun stopRefreshLoop() {
        refreshJob?.cancel()
        refreshJob = null
    }

    fun refreshProcesses() {
        viewModelScope.launch {
            _isRefreshing.value = true
            checkPermissions()
            checkRoot()
            loadProcesses()
            _isRefreshing.value = false
        }
    }

    private fun loadProcesses() {
        try {
            val rawList = repository.getProcesses(_showSystemApps.value)
            
            // Filter
            val filteredList = if (_searchQuery.value.trim().isEmpty()) {
                rawList
            } else {
                val q = _searchQuery.value.lowercase().trim()
                rawList.filter {
                    it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
                }
            }

            // Sort
            val sortedList = when (_sortColumn.value) {
                SortColumn.APP -> {
                    if (_sortAscending.value) {
                        filteredList.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.appName.ifEmpty { it.packageName } })
                    } else {
                        filteredList.sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.appName.ifEmpty { it.packageName } })
                    }
                }
                SortColumn.MEMORY -> {
                    // Standard mode doesn't have memory, so sort by last active time instead
                    if (_isRootMode.value) {
                        if (_sortAscending.value) {
                            filteredList.sortedBy { it.memorySizeMB ?: 0L }
                        } else {
                            filteredList.sortedByDescending { it.memorySizeMB ?: 0L }
                        }
                    } else {
                        if (_sortAscending.value) {
                            filteredList.sortedBy { it.lastActiveTime }
                        } else {
                            filteredList.sortedByDescending { it.lastActiveTime }
                        }
                    }
                }
                SortColumn.CPU -> {
                    if (_sortAscending.value) {
                        filteredList.sortedBy { it.cpuPercent ?: 0.0 }
                    } else {
                        filteredList.sortedByDescending { it.cpuPercent ?: 0.0 }
                    }
                }
            }

            _processes.value = sortedList
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun stopProcess(packageName: String, pid: Int, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            val success = repository.killProcess(packageName, pid)
            loadProcesses()
            onComplete(success)
        }
    }
}

class HtopViewModelFactory(private val context: Context) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(HtopViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return HtopViewModel(context) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
