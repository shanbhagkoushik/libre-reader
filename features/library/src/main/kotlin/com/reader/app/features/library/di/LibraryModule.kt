package com.reader.app.features.library.di

import com.reader.app.features.library.data.LibraryRepository
import com.reader.app.features.library.data.LibraryRepositoryImpl
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object LibraryModule {

    @Provides
    @Singleton
    fun provideLibraryRepository(
        repositoryImpl: LibraryRepositoryImpl,
    ): LibraryRepository {
        return repositoryImpl
    }
}
