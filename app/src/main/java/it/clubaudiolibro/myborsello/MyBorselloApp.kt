package it.clubaudiolibro.myborsello

import android.app.Application
import it.clubaudiolibro.myborsello.data.DriveBackup

class MyBorselloApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // il controllo giornaliero del backup; l'altro lavoro in background è del widget, solo se è sulla Home
        if (DriveBackup(this).enabled) DriveBackup.schedule(this)
    }
}
