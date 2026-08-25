package com.example.data

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.Collections

class NotificationService : NotificationListenerService() {
    companion object {
        private val activePackages = Collections.synchronizedSet(mutableSetOf<String>())

        fun getActivePackages(): Set<String> {
            return activePackages.toSet()
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        updatePackages()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        sbn?.packageName?.let {
            activePackages.add(it)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        updatePackages()
    }

    private fun updatePackages() {
        try {
            val notifications = activeNotifications
            if (notifications != null) {
                val pkgs = notifications.map { it.packageName }
                activePackages.clear()
                activePackages.addAll(pkgs)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
