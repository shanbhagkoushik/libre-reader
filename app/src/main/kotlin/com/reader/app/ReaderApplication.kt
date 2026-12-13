package com.reader.app

import android.app.Application
import com.reader.app.data.repository.ReadingProgressRepository
import com.reader.app.widget.WidgetScheduler
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class ReaderApplication : Application() {

    // Repository accessor for widgets, which run outside of a Hilt entry point.
    lateinit var repository: ReadingProgressRepository

    override fun onCreate() {
        super.onCreate()

        repository = EntryPointAccessors.fromApplication(
            this,
            RepositoryEntryPoint::class.java
        ).readingProgressRepository

        // Schedule periodic widget updates.
        WidgetScheduler.getInstance(this).schedulePeriodicUpdates()
    }

    @dagger.hilt.EntryPoint
    @dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
    interface RepositoryEntryPoint {
        val readingProgressRepository: ReadingProgressRepository
    }
}
