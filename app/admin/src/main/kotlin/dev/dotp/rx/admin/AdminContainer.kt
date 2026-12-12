package dev.dotp.rx.admin

import android.content.Context
import dev.dotp.rx.core.common.SharedPreferencesKeyValueStore
import dev.dotp.rx.feat.admin.AdminContainer
import dev.dotp.rx.feat.admin.FakeAdminContainer

internal fun createAdminContainer(context: Context): AdminContainer =
    FakeAdminContainer(
        keyValueStore = SharedPreferencesKeyValueStore(context.applicationContext),
    )
