package dev.andre.nutritionist.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import dev.andre.nutritionist.data.local.entity.AssignedPlanEntity
import dev.andre.nutritionist.data.local.entity.AssignedPlanItemEntity
import dev.andre.nutritionist.data.local.entity.AssignedPlanWithItems
import kotlinx.coroutines.flow.Flow

@Dao
interface AssignedPlanDao {

    @Transaction
    @Query("SELECT * FROM assigned_plans WHERE student_id = :studentId ORDER BY created_at DESC")
    fun observe(studentId: String): Flow<List<AssignedPlanWithItems>>

    @Query("SELECT * FROM assigned_plans WHERE assignment_id = :assignmentId LIMIT 1")
    suspend fun get(assignmentId: String): AssignedPlanEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(assignment: AssignedPlanEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<AssignedPlanItemEntity>)

    @Query("DELETE FROM assigned_plan_items WHERE assignment_id = :assignmentId")
    suspend fun deleteItems(assignmentId: String)

    /** Заменяет копию назначения, сохраняя отметки о перенесённых днях. */
    @Transaction
    suspend fun save(
        assignment: AssignedPlanEntity,
        items: List<AssignedPlanItemEntity>,
    ) {
        val appliedDays = get(assignment.assignmentId)?.appliedDays.orEmpty()
        upsert(assignment.copy(appliedDays = appliedDays))
        deleteItems(assignment.assignmentId)
        if (items.isNotEmpty()) insertItems(items)
    }

    @Query("DELETE FROM assigned_plans WHERE student_id = :studentId AND assignment_id NOT IN (:kept)")
    suspend fun deleteMissing(
        studentId: String,
        kept: List<String>,
    )

    @Query("UPDATE assigned_plans SET applied_days = :appliedDays WHERE assignment_id = :assignmentId")
    suspend fun setAppliedDays(
        assignmentId: String,
        appliedDays: String,
    )

    @Query("DELETE FROM assigned_plans WHERE student_id != :userId")
    suspend fun deleteOfOthers(userId: String)
}
