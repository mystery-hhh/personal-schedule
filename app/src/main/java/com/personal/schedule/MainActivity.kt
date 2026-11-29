package com.personal.schedule

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.personal.schedule.ui.navigation.ScheduleNavHost
import com.personal.schedule.ui.theme.PersonalScheduleTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PersonalScheduleTheme {
                ScheduleNavHost()
            }
        }
    }
}
