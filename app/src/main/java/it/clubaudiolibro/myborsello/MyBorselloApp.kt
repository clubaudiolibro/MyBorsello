package it.clubaudiolibro.myborsello

import android.app.Application
import it.clubaudiolibro.myborsello.data.DriveBackup

class MyBorselloApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // l'unico lavoro in background: il controllo giornaliero del backup
        if (DriveBackup(this).enabled) DriveBackup.schedule(this)
    }
}
