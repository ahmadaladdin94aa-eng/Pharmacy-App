package dev.dotp.rx.core.data

import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.FixedTimeProvider
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.model.AuditAction
import dev.dotp.rx.core.model.AuditEntry
import dev.dotp.rx.core.model.Prescription
import dev.dotp.rx.core.model.StaffRole
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class AuditAndPrescriptionTest {

    @Test
    fun prescriptionSignedUrlsAndAdminAuditRulesEnforced() = runTest {
        val t0 = Instant.fromEpochSeconds(1_765_000_000L)
        val module = FakeDataModule(timeProvider = FixedTimeProvider(t0), seed = 404L)
        val demo = requireNotNull(module.demoBundle)
        val pharmacyId = demo.pharmacy.id
        val staff = demo.staff.first()
        val orderId = module.server.idGenerator.nextId()

        val uploaded = assertIs<Outcome.Success<Prescription>>(
            module.prescriptionRepository.upload(
                pharmacyId = pharmacyId,
                orderId = orderId,
                customerId = demo.customer.id,
                fileName = "rx_photo.jpg",
                mimeType = "image/jpeg",
                bytes = byteArrayOf(10, 20, 30, 40),
                retainUntil = t0 + 180.days,
            ),
        ).value

        assertTrue(uploaded.storagePath.startsWith("private/$pharmacyId/"))
        assertFalse(uploaded.storagePath.startsWith("http"))

        // Staff views prescription -> signed URL + VIEW_PRESCRIPTION audit entry appended
        val staffViewer = ViewerContext(userId = staff.id, role = staff.role, pharmacyId = pharmacyId)
        val staffSignedUrl = assertIs<Outcome.Success<String>>(
            module.prescriptionRepository.getSignedUrl(pharmacyId, uploaded.id, staffViewer),
        ).value
        assertTrue(staffSignedUrl.startsWith("signed://private/"))

        val afterStaffAudit = module.auditRepository.observe(pharmacyId).first()
        assertEquals(1, afterStaffAudit.size)
        assertEquals(AuditAction.VIEW_PRESCRIPTION, afterStaffAudit.first().action)
        assertEquals(staff.id, afterStaffAudit.first().actorId)

        // Platform admin without reason -> Failure(Forbidden), no new audit entry
        val adminViewer = ViewerContext(
            userId = "platform-admin-1",
            role = StaffRole.OWNER,
            pharmacyId = null,
            isPlatformAdmin = true,
        )
        val adminWithoutNullReason = module.prescriptionRepository.getSignedUrl(
            pharmacyId = pharmacyId,
            prescriptionId = uploaded.id,
            viewer = adminViewer,
            reason = null,
        )
        assertIs<AppError.Forbidden>(assertIs<Outcome.Failure>(adminWithoutNullReason).error)

        val adminWithBlankReason = module.prescriptionRepository.getSignedUrl(
            pharmacyId = pharmacyId,
            prescriptionId = uploaded.id,
            viewer = adminViewer,
            reason = "   ",
        )
        assertIs<AppError.Forbidden>(assertIs<Outcome.Failure>(adminWithBlankReason).error)
        assertEquals(1, module.auditRepository.observe(pharmacyId).first().size)

        // Platform admin with non-blank reason -> Success + audit entry containing reason
        val reasonText = "Support dispute #4812"
        val adminWithReason = assertIs<Outcome.Success<String>>(
            module.prescriptionRepository.getSignedUrl(
                pharmacyId = pharmacyId,
                prescriptionId = uploaded.id,
                viewer = adminViewer,
                reason = reasonText,
            ),
        ).value
        assertTrue(adminWithReason.startsWith("signed://private/"))

        val afterAdminAudit = module.auditRepository.observe(pharmacyId).first()
        assertEquals(2, afterAdminAudit.size)
        val adminEntry = afterAdminAudit.last()
        assertEquals(AuditAction.VIEW_PRESCRIPTION, adminEntry.action)
        assertEquals("platform-admin-1", adminEntry.actorId)
        assertTrue(adminEntry.metadataJson?.contains(reasonText) == true)

        // Verify AuditRepository contract is strictly append-only (observe + record only)
        val customEntry = AuditEntry(
            id = module.server.idGenerator.nextId(),
            pharmacyId = pharmacyId,
            actorId = staff.id,
            actorRole = staff.role,
            action = AuditAction.EDIT_ORDER_PRICING,
            targetType = "order",
            targetId = orderId,
            createdAt = t0,
        )
        assertIs<Outcome.Success<AuditEntry>>(module.auditRepository.record(customEntry))
        assertEquals(3, module.auditRepository.observe(pharmacyId).first().size)
    }
}
