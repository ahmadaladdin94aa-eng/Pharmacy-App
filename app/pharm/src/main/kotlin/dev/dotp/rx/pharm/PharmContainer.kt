package dev.dotp.rx.pharm

import android.content.Context
import dev.dotp.rx.core.common.SharedPreferencesKeyValueStore
import dev.dotp.rx.feat.pharm.FakePharmContainer
import dev.dotp.rx.feat.pharm.PharmContainer

internal fun createPharmContainer(context: Context): PharmContainer =
    FakePharmContainer(
        enableDebugSimulator = BuildConfig.DEBUG,
        keyValueStore = SharedPreferencesKeyValueStore(context.applicationContext),
    )
