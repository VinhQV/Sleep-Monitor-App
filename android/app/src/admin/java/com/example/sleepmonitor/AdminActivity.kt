package com.example.sleepmonitor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.example.sleepmonitor.ui.admin.AdminConsole
import com.example.sleepmonitor.ui.theme.SleepTheme

// Diem vao cua ban Admin. Ban nay mo truc tiep man quan tri.
class AdminActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SleepTheme { AdminConsole() } }
    }
}
