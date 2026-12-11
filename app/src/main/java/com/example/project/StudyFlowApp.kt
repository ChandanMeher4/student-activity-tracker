package com.example.project

import android.app.Application
import com.example.project.data.StudyFlowRepository

class StudyFlowApp : Application() {
    val repository: StudyFlowRepository by lazy { StudyFlowRepository(this) }
}
