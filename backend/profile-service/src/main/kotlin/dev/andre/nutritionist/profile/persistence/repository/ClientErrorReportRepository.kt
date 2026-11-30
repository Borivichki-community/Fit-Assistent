package dev.andre.nutritionist.profile.persistence.repository

import dev.andre.nutritionist.profile.persistence.entity.ClientErrorReportEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.time.Instant

@Repository
interface ClientErrorReportRepository : JpaRepository<ClientErrorReportEntity, String> {
    fun countByUserIdAndReceivedAtAfter(
        userId: String,
        after: Instant,
    ): Long
}
