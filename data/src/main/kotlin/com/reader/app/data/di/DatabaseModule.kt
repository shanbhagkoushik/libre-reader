package com.reader.app.data.di

import android.content.Context
import com.reader.app.core.database.AppDatabase
import com.reader.app.core.dao.AnnotationDao
import com.reader.app.core.dao.BookDao
import com.reader.app.core.dao.CollectionDao
import com.reader.app.core.dao.PdfPageDao
import com.reader.app.core.dao.ReadingProgressDao
import com.reader.app.data.pdf.PdfBoxTextExtractor
import com.reader.app.data.pdf.PdfTextExtractor
import com.reader.app.data.repository.AnnotationRepository
import com.reader.app.data.repository.AnnotationRepositoryImpl
import com.reader.app.data.repository.BookRepository
import com.reader.app.data.repository.BookRepositoryImpl
import com.reader.app.data.repository.CollectionRepository
import com.reader.app.data.repository.CollectionRepositoryImpl
import com.reader.app.data.repository.ReadingProgressRepository
import com.reader.app.data.repository.ReadingProgressRepositoryImpl
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase {
        return AppDatabase.getInstance(context)
    }

    @Provides
    @Singleton
    fun provideBookDao(database: AppDatabase): BookDao = database.bookDao()

    @Provides
    @Singleton
    fun provideCollectionDao(database: AppDatabase): CollectionDao = database.collectionDao()

    @Provides
    @Singleton
    fun provideAnnotationDao(database: AppDatabase): AnnotationDao = database.annotationDao()

    @Provides
    @Singleton
    fun provideReadingProgressDao(database: AppDatabase): ReadingProgressDao = database.readingProgressDao()

    @Provides
    @Singleton
    fun providePdfPageDao(database: AppDatabase): PdfPageDao = database.pdfPageDao()

    @Provides
    @Singleton
    fun providePdfTextExtractor(impl: PdfBoxTextExtractor): PdfTextExtractor = impl

    @Provides
    @Singleton
    fun provideBookRepository(impl: BookRepositoryImpl): BookRepository = impl

    @Provides
    @Singleton
    fun provideCollectionRepository(impl: CollectionRepositoryImpl): CollectionRepository = impl

    @Provides
    @Singleton
    fun provideAnnotationRepository(impl: AnnotationRepositoryImpl): AnnotationRepository = impl

    @Provides
    @Singleton
    fun provideReadingProgressRepository(impl: ReadingProgressRepositoryImpl): ReadingProgressRepository = impl

    @Provides
    @Singleton
    fun provideEncryptedDatabaseProvider(
        @ApplicationContext context: Context
    ): com.reader.app.core.database.EncryptedDatabaseProvider =
        com.reader.app.core.database.EncryptedDatabaseProvider.getInstance(context)
}