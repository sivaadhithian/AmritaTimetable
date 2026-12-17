package com.siva.amritatimetable

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.siva.amritatimetable.ui.AmritaTimetableApp
import com.siva.amritatimetable.ui.theme.AmritaTimetableTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AmritaTimetableTheme {
                AmritaTimetableApp()
            }
        }
    }
}
