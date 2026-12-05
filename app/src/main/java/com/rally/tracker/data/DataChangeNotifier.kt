package com.rally.tracker.data

/** Told whenever workout data changes, so out-of-process views (the widget) can refresh. */
fun interface DataChangeNotifier {
    fun onWorkoutDataChanged()
}
