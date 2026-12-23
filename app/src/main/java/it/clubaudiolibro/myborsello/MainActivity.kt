package it.clubaudiolibro.myborsello

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Text
import it.clubaudiolibro.myborsello.ui.theme.MyBorselloTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MyBorselloTheme { Text("MyBorsello") } }
    }
}
