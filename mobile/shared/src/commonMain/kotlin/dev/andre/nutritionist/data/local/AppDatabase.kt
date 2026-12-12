package dev.andre.nutritionist.data.local

import androidx.room.AutoMigration
import dev.andre.nutritionist.data.local.dao.FavoriteProductRoomDao
import dev.andre.nutritionist.data.local.dao.SavedRecipeRoomDao
import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import dev.andre.nutritionist.data.local.dao.AssignedPlanDao
import dev.andre.nutritionist.data.local.dao.CatalogSearchHistoryDao
import dev.andre.nutritionist.data.local.dao.DeviceProductDao
import dev.andre.nutritionist.data.local.dao.ExerciseDao
import dev.andre.nutritionist.data.local.dao.InboxEventDao
import dev.andre.nutritionist.data.local.dao.LocalMealPlanDao
import dev.andre.nutritionist.data.local.dao.LocalRecipeDao
import dev.andre.nutritionist.data.local.dao.MealRecordDao
import dev.andre.nutritionist.data.local.dao.ProfileDao
import dev.andre.nutritionist.data.local.dao.ProgressDao
import dev.andre.nutritionist.data.local.entity.AssignedPlanEntity
import dev.andre.nutritionist.data.local.entity.AssignedPlanItemEntity
import dev.andre.nutritionist.data.local.entity.CatalogSearchEntryEntity
import dev.andre.nutritionist.data.local.entity.DeviceProductEntity
import dev.andre.nutritionist.data.local.entity.ExerciseRecordEntity
import dev.andre.nutritionist.data.local.entity.FavoriteProductEntity
import dev.andre.nutritionist.data.local.entity.InboxEventEntity
import dev.andre.nutritionist.data.local.entity.LocalMealPlanEntity
import dev.andre.nutritionist.data.local.entity.LocalMealPlanItemEntity
import dev.andre.nutritionist.data.local.entity.LocalRecipeEntity
import dev.andre.nutritionist.data.local.entity.LocalRecipeIngredientEntity
import dev.andre.nutritionist.data.local.entity.MealRecordEntity
import dev.andre.nutritionist.data.local.entity.ProfileEntity
import dev.andre.nutritionist.data.local.entity.ProgressEntryEntity
import dev.andre.nutritionist.data.local.entity.SavedRecipeEntity
import dev.andre.nutritionist.data.local.entity.ExerciseCardEntity
import dev.andre.nutritionist.data.local.dao.ExerciseCardDao
import dev.andre.nutritionist.data.local.dao.CoachCoverDao
import dev.andre.nutritionist.data.local.entity.CoachCoverEntity

@Database(
    entities = [
        ProfileEntity::class,
        MealRecordEntity::class,
        LocalRecipeEntity::class,
        LocalRecipeIngredientEntity::class,
        LocalMealPlanEntity::class,
        LocalMealPlanItemEntity::class,
        FavoriteProductEntity::class,
        SavedRecipeEntity::class,
        CatalogSearchEntryEntity::class,
        AssignedPlanEntity::class,
        AssignedPlanItemEntity::class,
        InboxEventEntity::class,
        DeviceProductEntity::class,
        ProgressEntryEntity::class,
        ExerciseRecordEntity::class,
        ExerciseCardEntity::class,
        CoachCoverEntity::class,
    ],
    // Начиная с версии 4 база переносится, а не пересоздаётся: на устройствах лежат несохранённые на сервере
    // данные. При изменении таблиц увеличить номер и добавить переход.
    version = 12,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7), AutoMigration(from = 7, to = 8), AutoMigration(from = 8, to = 9), AutoMigration(from = 9, to = 10), AutoMigration(from = 10, to = 11), AutoMigration(from = 11, to = 12)],
)
@ConstructedBy(AppDatabaseConstructor::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun mealRecordDao(): MealRecordDao
    abstract fun localRecipeDao(): LocalRecipeDao
    abstract fun localMealPlanDao(): LocalMealPlanDao
    abstract fun favoriteProductRoomDao(): FavoriteProductRoomDao
    abstract fun savedRecipeRoomDao(): SavedRecipeRoomDao
    abstract fun catalogSearchHistoryDao(): CatalogSearchHistoryDao
    abstract fun assignedPlanDao(): AssignedPlanDao
    abstract fun inboxEventDao(): InboxEventDao
    abstract fun deviceProductDao(): DeviceProductDao
    abstract fun progressDao(): ProgressDao
    abstract fun exerciseDao(): ExerciseDao
    abstract fun exerciseCardDao(): ExerciseCardDao
    abstract fun coachCoverDao(): CoachCoverDao
}

@Suppress("KotlinNoActualForExpect")
expect object AppDatabaseConstructor : RoomDatabaseConstructor<AppDatabase> {
    override fun initialize(): AppDatabase
}
