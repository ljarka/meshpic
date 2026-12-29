package com.github.ljarka.meshpic

import javax.inject.Inject
import javax.inject.Singleton

/** Whether the app is on the screen; then unread counters replace notifications. */
@Singleton
class AppVisibility @Inject constructor() {
    @Volatile
    var isVisible = false
}
