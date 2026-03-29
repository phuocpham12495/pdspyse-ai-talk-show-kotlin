package com.phuocpham.pdspyseaitalkshow

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.phuocpham.pdspyseaitalkshow.ui.navigation.AppNavigation
import com.phuocpham.pdspyseaitalkshow.ui.theme.PdspyseAITalkShowTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PdspyseAITalkShowTheme {
                AppNavigation()
            }
        }
    }
}
