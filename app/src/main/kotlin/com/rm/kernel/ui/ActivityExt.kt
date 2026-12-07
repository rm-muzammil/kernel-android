package com.rm.kernel.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper

/** Unwraps ContextWrappers until it finds the hosting Activity, or null if there isn't one. */
tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
