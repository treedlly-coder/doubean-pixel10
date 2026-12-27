package com.github.bumblebee202111.doubean.data.db

import android.content.Context
import com.github.bumblebee202111.doubean.data.db.dao.SearchHistoryDao
import com.github.bumblebee202111.doubean.data.db.dao.UserDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object DatabaseModule {
    @Provides
    @Singleton
    fun providesAppDatabase(
        @ApplicationContext context: Context,
    ): AppDatabase = AppDatabase.buildDatabase(context)

    @Provides
    @Singleton
    fun providesCacheDatabase(
        @ApplicationContext context: Context,
    ): CacheDatabase = CacheDatabase.buildDatabase(context)

    @Provides
    fun providesSearchHistoryDao(appDatabase: AppDatabase): SearchHistoryDao =
        appDatabase.searchHistoryDao()

    @Provides
    fun providesUserDao(cacheDatabase: CacheDatabase): UserDao =
        cacheDatabase.userDao()
}