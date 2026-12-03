package com.nexora.bedrocklite

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.nexora.bedrocklite.ui.NexoraRoot
import com.nexora.bedrocklite.ui.theme.NexoraTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NexoraTheme { NexoraRoot() } }
    }
}
