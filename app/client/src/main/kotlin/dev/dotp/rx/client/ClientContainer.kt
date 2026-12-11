package dev.dotp.rx.client

import android.content.Context
import dev.dotp.rx.core.common.SharedPreferencesKeyValueStore
import dev.dotp.rx.feat.client.ClientContainer
import dev.dotp.rx.feat.client.FakeClientContainer

internal fun createClientContainer(context: Context): ClientContainer =
    FakeClientContainer(
        enableDebugSimulator = BuildConfig.DEBUG,
        keyValueStore = SharedPreferencesKeyValueStore(context.applicationContext),
    )
