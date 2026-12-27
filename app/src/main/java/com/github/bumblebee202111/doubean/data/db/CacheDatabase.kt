package com.github.bumblebee202111.doubean.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.RewriteQueriesToDropUnusedColumns
import androidx.room.Room.databaseBuilder
import androidx.room.RoomDatabase
import com.github.bumblebee202111.doubean.data.db.dao.UserDao
import com.github.bumblebee202111.doubean.data.db.model.UserEntity
import com.github.bumblebee202111.doubean.util.CACHE_DATABASE_NAME

@Database(
    entities = [
        UserEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
@RewriteQueriesToDropUnusedColumns
abstract class CacheDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao

    companion object {
        fun buildDatabase(context: Context): CacheDatabase {
            return databaseBuilder(context, CacheDatabase::class.java, CACHE_DATABASE_NAME)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
        }
    }
}