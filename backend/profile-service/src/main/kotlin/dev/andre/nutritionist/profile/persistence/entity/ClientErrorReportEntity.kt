package dev.andre.nutritionist.profile.persistence.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant

@Entity
@Table(name = "client_error_reports")
class ClientErrorReportEntity(
    @Id
    @Column(name = "report_id", nullable = false, length = 64)
    val reportId: String,
    @Column(name = "user_id", nullable = false, length = 64)
    val userId: String,
    @Column(name = "kind", nullable = false, length = 16)
    val kind: String,
    @Column(name = "message", columnDefinition = "TEXT")
    val message: String? = null,
    @Column(name = "stack_trace", columnDefinition = "TEXT")
    val stackTrace: String? = null,
    @Column(name = "comment", columnDefinition = "TEXT")
    val comment: String? = null,
    @Column(name = "subject", length = 200)
    val subject: String? = null,
    @Column(name = "app_version", length = 64)
    val appVersion: String? = null,
    @Column(name = "android_version", length = 64)
    val androidVersion: String? = null,
    @Column(name = "device_model", length = 128)
    val deviceModel: String? = null,
    @Column(name = "occurred_at", nullable = false)
    val occurredAt: Instant,
    @Column(name = "received_at", nullable = false)
    val receivedAt: Instant = Instant.now(),
)
