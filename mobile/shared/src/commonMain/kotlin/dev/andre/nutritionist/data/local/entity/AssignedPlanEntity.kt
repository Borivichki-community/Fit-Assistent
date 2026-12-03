package dev.andre.nutritionist.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/** Назначение тренера у клиента вместе с копией рациона, чтобы применять его без сети. */
@Entity(tableName = "assigned_plans", indices = [Index(value = ["student_id"])])
data class AssignedPlanEntity(
    @PrimaryKey @ColumnInfo(name = "assignment_id") val assignmentId: String,
    @ColumnInfo(name = "student_id") val studentId: String,
    @ColumnInfo(name = "coach_id") val coachId: String,
    @ColumnInfo(name = "link_id") val linkId: String,
    val status: String,
    @ColumnInfo(name = "start_date") val startDate: String? = null,
    val note: String = "",
    @ColumnInfo(name = "has_access") val hasAccess: Boolean = false,
    @ColumnInfo(name = "access_expires_at") val accessExpiresAtEpochMs: Long? = null,
    @ColumnInfo(name = "created_at") val createdAtEpochMs: Long = 0L,
    /** Номера перенесённых в дневник дней через запятую. */
    @ColumnInfo(name = "applied_days") val appliedDays: String = "",
    @ColumnInfo(name = "plan_id") val planId: String,
    @ColumnInfo(name = "plan_title") val planTitle: String,
    @ColumnInfo(name = "plan_description") val planDescription: String? = null,
    @ColumnInfo(name = "plan_duration_days") val planDurationDays: Int = 1,
    @ColumnInfo(name = "plan_avg_calories") val planAvgCalories: Double = 0.0,
    @ColumnInfo(name = "plan_avg_proteins") val planAvgProteins: Double = 0.0,
    @ColumnInfo(name = "plan_avg_fats") val planAvgFats: Double = 0.0,
    @ColumnInfo(name = "plan_avg_carbs") val planAvgCarbs: Double = 0.0,
    /** Выбранные тренером дни: сдвиги от даты старта через запятую; пусто — дни подряд. */
    @ColumnInfo(name = "day_offsets") val dayOffsets: String = "",
)

@Entity(
    tableName = "assigned_plan_items",
    primaryKeys = ["assignment_id", "id"],
    foreignKeys = [
        ForeignKey(
            entity = AssignedPlanEntity::class,
            parentColumns = ["assignment_id"],
            childColumns = ["assignment_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class AssignedPlanItemEntity(
    @ColumnInfo(name = "assignment_id") val assignmentId: String,
    val id: String,
    @ColumnInfo(name = "day_number") val dayNumber: Int,
    @ColumnInfo(name = "meal_slot") val mealSlot: String,
    @ColumnInfo(name = "item_type") val itemType: String,
    @ColumnInfo(name = "item_id") val itemId: String,
    @ColumnInfo(name = "name_snapshot") val nameSnapshot: String,
    @ColumnInfo(name = "weight_grams") val weightGrams: Double,
    val calories: Double,
    val proteins: Double,
    val fats: Double,
    val carbs: Double,
    @ColumnInfo(name = "estimated_cost_minor") val estimatedCostMinor: Long? = null,
)

data class AssignedPlanWithItems(
    @Embedded val assignment: AssignedPlanEntity,
    @Relation(parentColumn = "assignment_id", entityColumn = "assignment_id")
    val items: List<AssignedPlanItemEntity>,
)
