package com.github.ljarka.meshpic.core.database

import android.content.Context
import androidx.room.Room
import com.github.ljarka.meshpic.core.model.MessageStore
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
    fun messageStore(@ApplicationContext context: Context): MessageStore = RoomMessageStore(
        Room.databaseBuilder(context, MeshpicDatabase::class.java, "meshpic.db")
            .addMigrations(MIGRATION_1_2)
            .build()
            .messages(),
    )
}
