package com.reader.app.features.library.di

import com.reader.app.data.goal.BookLookupRepository
import com.reader.app.features.library.data.BookLookupRepositoryImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Binds the library-backed book lookup used by the reading goal logic.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class BookLookupModule {

    @Binds
    @Singleton
    abstract fun bindBookLookupRepository(
        impl: BookLookupRepositoryImpl
    ): BookLookupRepository
}
