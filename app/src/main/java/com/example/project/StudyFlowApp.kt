package com.example.project

import android.app.Application
import com.example.project.data.StudyFlowRepository
import com.example.project.notifications.NotificationHelper
import com.example.project.notifications.ReminderScheduler

class StudyFlowApp : Application() {
    val repository: StudyFlowRepository by lazy { StudyFlowRepository(this) }

    override fun onCreate() {
        super.onCreate()
        runCatching { NotificationHelper.ensureChannels(this) }
        runCatching { ReminderScheduler.schedule(this) }
    }
}
