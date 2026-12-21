package pl.mateusz.helios;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

/**
 * Fork-only: restarts the Helios process from the menu. A new process binds the OEM dock service again, which
 * cleared a stuck dock lamp on 2026-12-21. Helios is an ordinary app, so it cannot reboot the clock itself.
 */
final class AppRestart {
    /** Time for HeliosService.onDestroy (dock lamp restore, sockets) before the process ends. */
    static final long STOP_MS=700;
    /** The new MainActivity starts this long after the process ends; the HOME role also brings it back. */
    static final long RELAUNCH_MS=1500;
    private AppRestart(){}
    static void run(Activity activity){
        Context app=activity.getApplicationContext();
        Intent launch=new Intent(app,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK);
        PendingIntent pending=PendingIntent.getActivity(app,0x4e57,launch,PendingIntent.FLAG_CANCEL_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        AlarmManager alarms=(AlarmManager)app.getSystemService(Context.ALARM_SERVICE);
        if(alarms!=null)alarms.set(AlarmManager.ELAPSED_REALTIME,SystemClock.elapsedRealtime()+STOP_MS+RELAUNCH_MS,pending);
        app.stopService(new Intent(app,HeliosService.class));
        activity.finishAffinity();
        new Handler(Looper.getMainLooper()).postDelayed(()->android.os.Process.killProcess(android.os.Process.myPid()),STOP_MS);
    }
}
