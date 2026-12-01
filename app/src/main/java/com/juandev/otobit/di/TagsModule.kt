package com.juandev.otobit.di

import com.juandev.otobit.data.tags.TaglibTagWriter
import com.juandev.otobit.domain.repository.TagWriter
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class TagsModule {
    @Binds
    abstract fun bindTagWriter(impl: TaglibTagWriter): TagWriter
}
