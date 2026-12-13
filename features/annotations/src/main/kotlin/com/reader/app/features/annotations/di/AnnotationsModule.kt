package com.reader.app.features.annotations.di

import com.epub.renderer.JavaScriptBridge
import com.reader.app.features.annotations.mapper.CfiAnnotationMapper
import com.reader.app.features.annotations.renderer.HighlightRenderer
import com.reader.app.features.annotations.export.AnnotationExporter
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AnnotationsModule {


    @Provides
    @Singleton
    fun provideCfiAnnotationMapper(
        coroutineScope: CoroutineScope,
        javaScriptBridge: JavaScriptBridge?
    ): CfiAnnotationMapper {
        return CfiAnnotationMapper(coroutineScope, javaScriptBridge)
    }

    @Provides
    @Singleton
    fun provideHighlightRenderer(
        context: android.content.Context,
        javaScriptBridge: JavaScriptBridge?,
        coroutineScope: CoroutineScope
    ): HighlightRenderer {
        return HighlightRenderer(context, javaScriptBridge, coroutineScope)
    }

    @Provides
    @Singleton
    fun provideAnnotationExporter(): AnnotationExporter = AnnotationExporter()

    @Provides
    @Singleton
    fun provideAnnotationCoroutineScope(): CoroutineScope = CoroutineScope(Dispatchers.IO)
}
