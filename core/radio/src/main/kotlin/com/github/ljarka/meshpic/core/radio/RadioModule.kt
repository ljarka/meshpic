package com.github.ljarka.meshpic.core.radio

import android.content.Context
import com.github.ljarka.meshpic.core.model.MessageStore
import com.github.ljarka.meshpic.core.model.RadioRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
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
    fun radioRepository(@ApplicationContext context: Context, messages: MessageStore): RadioRepository =
        MeshtasticRadioRepository(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            messages = messages,
            memory = PreferencesRadioMemory(context.getSharedPreferences("radio", Context.MODE_PRIVATE)),
            openTransport = { address -> BleTransport(address) },
        )
}
