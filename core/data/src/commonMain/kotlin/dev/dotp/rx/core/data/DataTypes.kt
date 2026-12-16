package dev.dotp.rx.core.data

import dev.dotp.rx.core.model.StaffRole

data class Session(
    val userId: String,
    val role: StaffRole? = null,
    val pharmacyId: String? = null,
    val isPlatformAdmin: Boolean = false,
    val email: String? = null,
)

data class ViewerContext(
    val userId: String,
    val role: StaffRole? = null,
    val pharmacyId: String? = null,
    val isPlatformAdmin: Boolean = false,
)
