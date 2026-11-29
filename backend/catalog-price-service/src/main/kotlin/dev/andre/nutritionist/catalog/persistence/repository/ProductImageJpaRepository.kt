package dev.andre.nutritionist.catalog.persistence.repository

import dev.andre.nutritionist.catalog.persistence.entity.ProductImageEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface ProductImageJpaRepository : JpaRepository<ProductImageEntity, UUID>
