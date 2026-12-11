package dev.dotp.rx.client

import dev.dotp.rx.feat.client.ClientContainer
import dev.dotp.rx.feat.client.FakeClientContainer

internal fun createClientContainer(): ClientContainer =
    FakeClientContainer(enableDebugSimulator = BuildConfig.DEBUG)
