// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk

import android.app.Application
import com.company.ithelpdesk.data.TicketNumberBackfill
import com.company.ithelpdesk.data.notify.NotificationWatcher
import com.company.ithelpdesk.data.notify.SystemNotifier
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class HelpdeskApp : Application() {

    @Inject lateinit var notificationWatcher: NotificationWatcher
    @Inject lateinit var ticketNumberBackfill: TicketNumberBackfill

    override fun onCreate() {
        super.onCreate()
        SystemNotifier.createChannel(this)
        notificationWatcher.start()
        ticketNumberBackfill.start()
    }
}
