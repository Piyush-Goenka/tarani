package com.cohelper

import android.app.Application
import android.content.Context

/** Builds the [AppGraph] once per process. Components reach it through [appGraph]. */
class CoHelperApp : Application() {

    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
    }
}

/** The app's graph, from any Context: activities, services, receivers. */
val Context.appGraph: AppGraph
    get() = (applicationContext as CoHelperApp).graph
