package com.rm.kernel.util

import android.app.Activity
import android.app.Application
import android.os.Bundle

/**
 * Counts how many times the app has come to the foreground. [epoch] goes up
 * by one each time the first activity starts after the app was in the
 * background (a rotation does not count: the new activity starts before the
 * old one stops). Used to limit the Faith guidance request to once per
 * foreground.
 */
object AppForeground {

    @Volatile
    var epoch: Int = 0
        private set

    private var startedActivities = 0

    /** Call once from Application.onCreate. */
    fun init(application: Application) {
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                if (startedActivities == 0) epoch++
                startedActivities++
            }

            override fun onActivityStopped(activity: Activity) {
                if (startedActivities > 0) startedActivities--
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }
}
