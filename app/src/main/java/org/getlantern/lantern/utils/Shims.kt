package org.getlantern.lantern.utils

import android.util.Log
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object AppLogger {
    fun d(tag: String, msg: String, e: Throwable? = null) { Log.d(tag, msg, e) }
    fun i(tag: String, msg: String, e: Throwable? = null) { Log.i(tag, msg, e) }
    fun w(tag: String, msg: String, e: Throwable? = null) { Log.w(tag, msg, e) }
    fun e(tag: String, msg: String, e: Throwable? = null) { Log.e(tag, msg, e) }
}

fun <T> Continuation<T>.tryResume(value: T) {
    try { resume(value) } catch (_: IllegalStateException) { }
}

fun <T> Continuation<T>.tryResumeWithException(exception: Throwable) {
    try { resumeWithException(exception) } catch (_: IllegalStateException) { }
}
