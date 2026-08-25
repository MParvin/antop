package com.example.data

import android.app.ActivityManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import com.topjohnwu.superuser.Shell
import java.util.Calendar

class ProcessRepository(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager
    private val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

    private val packageCache = mutableMapOf<String, CachedAppInfo>()

    data class CachedAppInfo(
        val appName: String,
        val icon: Drawable?,
        val isSystemApp: Boolean
    )

    fun isRootAvailable(): Boolean {
        return try {
            Shell.isAppGrantedRoot() == true
        } catch (e: Exception) {
            false
        }
    }

    private fun getCachedAppInfo(packageName: String): CachedAppInfo {
        return packageCache.getOrPut(packageName) {
            try {
                val appInfo = packageManager.getApplicationInfo(packageName, 0)
                val name = packageManager.getApplicationLabel(appInfo).toString()
                val icon = packageManager.getApplicationIcon(appInfo)
                val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                CachedAppInfo(name, icon, isSystem)
            } catch (e: PackageManager.NameNotFoundException) {
                // Fallback for non-app processes
                CachedAppInfo(packageName, null, true)
            }
        }
    }

    fun getProcesses(showSystemApps: Boolean): List<ProcessInfo> {
        val rootMode = isRootAvailable()
        val ownPackage = context.packageName

        if (rootMode) {
            val result = Shell.cmd("top -b -n 1").exec()
            if (result.isSuccess) {
                val parsed = parseTopOutput(result.out)
                val activeNotifPkgs = NotificationService.getActivePackages()

                return parsed.map { raw ->
                    val info = getCachedAppInfo(raw.name)
                    ProcessInfo(
                        pid = raw.pid,
                        packageName = raw.name,
                        appName = info.appName,
                        icon = info.icon,
                        cpuPercent = raw.cpuPercent,
                        memorySizeMB = raw.memorySizeKb / 1024,
                        isSystemApp = info.isSystemApp,
                        isActiveNotification = activeNotifPkgs.contains(raw.name)
                    )
                }.filter {
                    it.packageName != ownPackage && (showSystemApps || !it.isSystemApp)
                }
            }
        }

        // Standard Mode
        return getStandardModeProcesses(showSystemApps)
    }

    private fun getStandardModeProcesses(showSystemApps: Boolean): List<ProcessInfo> {
        val activeNotifPkgs = NotificationService.getActivePackages()
        val ownPackage = context.packageName

        // Query usage stats over last 90 minutes
        val cal = Calendar.getInstance()
        cal.add(Calendar.MINUTE, -90)
        val stats = usageStatsManager.queryUsageStats(
            UsageStatsManager.INTERVAL_DAILY,
            cal.timeInMillis,
            System.currentTimeMillis()
        ) ?: emptyList()

        val uniquePackages = mutableMapOf<String, Long>()
        for (stat in stats) {
            if (stat.lastTimeUsed > 0) {
                val currentMax = uniquePackages[stat.packageName] ?: 0L
                if (stat.lastTimeUsed > currentMax) {
                    uniquePackages[stat.packageName] = stat.lastTimeUsed
                }
            }
        }

        // Add packages with active notifications that might not be in usage stats
        for (pkg in activeNotifPkgs) {
            if (!uniquePackages.containsKey(pkg)) {
                uniquePackages[pkg] = System.currentTimeMillis()
            }
        }

        val list = mutableListOf<ProcessInfo>()
        for ((pkg, lastUsed) in uniquePackages) {
            if (pkg == ownPackage) continue

            val info = getCachedAppInfo(pkg)
            if (!showSystemApps && info.isSystemApp) {
                continue
            }

            list.add(
                ProcessInfo(
                    pid = -1, // No PID in Standard Mode
                    packageName = pkg,
                    appName = info.appName,
                    icon = info.icon,
                    cpuPercent = null,
                    memorySizeMB = null,
                    isSystemApp = info.isSystemApp,
                    lastActiveTime = lastUsed,
                    isActiveNotification = activeNotifPkgs.contains(pkg)
                )
            )
        }

        // Sort by recency by default
        return list.sortedByDescending { it.lastActiveTime }
    }

    fun killProcess(packageName: String, pid: Int): Boolean {
        if (isRootAvailable()) {
            // Guarantee stop using root am force-stop
            Shell.cmd("am force-stop $packageName").exec()
            if (pid > 0) {
                Shell.cmd("kill -9 $pid").exec()
            }
            return true
        } else {
            // Standard Best-effort kill
            activityManager.killBackgroundProcesses(packageName)
            return true
        }
    }

    fun parseTopOutput(lines: List<String>): List<ParsedProcess> {
        val result = mutableListOf<ParsedProcess>()
        var pidIdx = -1
        var cpuIdx = -1
        var rssIdx = -1
        var nameIdx = -1

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            val parts = trimmed.split("\\s+".toRegex())

            // Identify header row
            if (trimmed.contains("PID") && (trimmed.contains("CPU") || trimmed.contains("VIRT") || trimmed.contains("RES") || trimmed.contains("NAME") || trimmed.contains("CMD") || trimmed.contains("ARGS") || trimmed.contains("COMMAND"))) {
                pidIdx = parts.indexOfFirst { it.contains("PID", ignoreCase = true) }
                cpuIdx = parts.indexOfFirst { it.contains("CPU", ignoreCase = true) }
                rssIdx = parts.indexOfFirst { it.contains("RES", ignoreCase = true) || it.contains("RSS", ignoreCase = true) }
                nameIdx = parts.indexOfFirst { it.contains("NAME", ignoreCase = true) || it.contains("CMD", ignoreCase = true) || it.contains("ARGS", ignoreCase = true) || it.contains("COMMAND", ignoreCase = true) }
                continue
            }

            if (parts.isEmpty()) continue
            val pidVal = parts[0].toIntOrNull()
            if (pidVal != null) {
                var pid = pidVal
                var cpu = 0.0
                var rssKb = 0L
                var processName = ""

                if (pidIdx != -1 && pidIdx < parts.size) {
                    pid = parts[pidIdx].toIntOrNull() ?: pidVal
                }

                if (cpuIdx != -1 && cpuIdx < parts.size) {
                    val cpuStr = parts[cpuIdx].replace("%", "")
                    cpu = cpuStr.toDoubleOrNull() ?: 0.0
                } else {
                    // fallback heuristic: first column with a decimal
                    for (i in 1 until parts.size) {
                        if (parts[i].contains(".")) {
                            val d = parts[i].replace("%", "").toDoubleOrNull()
                            if (d != null && d in 0.0..1000.0) {
                                cpu = d
                                break
                            }
                        }
                    }
                }

                if (rssIdx != -1 && rssIdx < parts.size) {
                    val rssStr = parts[rssIdx]
                    rssKb = parseMemoryKb(rssStr)
                } else {
                    // fallback heuristic: look for large digits
                    for (i in 1 until parts.size) {
                        val p = parts[i]
                        if (p.all { it.isDigit() } && p.length >= 4) {
                            rssKb = p.toLongOrNull() ?: 0L
                            break
                        }
                    }
                }

                if (nameIdx != -1 && nameIdx < parts.size) {
                    processName = parts.subList(nameIdx, parts.size).joinToString(" ")
                } else {
                    processName = parts.last()
                }

                // Clean package / process name
                if (processName.startsWith("[") && processName.endsWith("]")) {
                    continue // kernel process thread
                }
                // Strip path if it's a relative/absolute path binary
                if (processName.contains("/")) {
                    processName = processName.substringAfterLast("/")
                }

                result.add(ParsedProcess(pid = pid, name = processName, cpuPercent = cpu, memorySizeKb = rssKb))
            }
        }

        // Fallback parsing if list is completely empty
        if (result.isEmpty()) {
            for (line in lines) {
                val trimmed = line.trim()
                val parts = trimmed.split("\\s+".toRegex())
                if (parts.size >= 4) {
                    val pid = parts[0].toIntOrNull()
                    if (pid != null) {
                        val last = parts.last()
                        if (last.startsWith("[") && last.endsWith("]")) continue
                        val cpu = parts.firstOrNull { it.contains(".") }?.toDoubleOrNull() ?: 0.0
                        result.add(ParsedProcess(pid = pid, name = last, cpuPercent = cpu, memorySizeKb = 0L))
                    }
                }
            }
        }

        return result
    }

    fun parseMemoryKb(memStr: String): Long {
        val clean = memStr.uppercase().trim()
        try {
            if (clean.endsWith("G")) {
                val num = clean.removeSuffix("G").toDoubleOrNull() ?: 0.0
                return (num * 1024 * 1024).toLong()
            }
            if (clean.endsWith("M")) {
                val num = clean.removeSuffix("M").toDoubleOrNull() ?: 0.0
                return (num * 1024).toLong()
            }
            if (clean.endsWith("K")) {
                val num = clean.removeSuffix("K").toDoubleOrNull() ?: 0.0
                return num.toLong()
            }
            return clean.filter { it.isDigit() }.toLongOrNull() ?: 0L
        } catch (e: Exception) {
            return 0L
        }
    }
}
