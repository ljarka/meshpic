package com.github.ljarka.meshpic.core.radio

import android.content.Context
import com.github.ljarka.meshpic.core.model.ChannelManager
import com.github.ljarka.meshpic.core.model.MessageStore
import com.github.ljarka.meshpic.core.model.RadioRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.meshtastic.sdk.transport.ble.BleTransport

@Module
@InstallIn(SingletonComponent::class)
internal object RadioModule {
    @Provides
    @Singleton
    fun repository(@ApplicationContext context: Context, messages: MessageStore) = MeshtasticRadioRepository(
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        messages = messages,
        memory = PreferencesRadioMemory(context.getSharedPreferences("radio", Context.MODE_PRIVATE)),
        backup = FileChannelBackup(File(context.filesDir, "channel-copies")),
        openTransport = { address -> BleTransport(address) },
    )

    @Provides
    fun radioRepository(repository: MeshtasticRadioRepository): RadioRepository = repository

    @Provides
    fun channelManager(repository: MeshtasticRadioRepository): ChannelManager = repository
}
