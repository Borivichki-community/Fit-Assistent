package dev.andre.nutritionist.data.local

import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

object DatabaseMigrations {

    val MIGRATION_2_3: Migration = object : Migration(2, 3) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `local_recipes` (
                    `id` TEXT NOT NULL,
                    `author_type` TEXT NOT NULL,
                    `author_id` TEXT,
                    `origin_recipe_id` TEXT,
                    `title` TEXT NOT NULL,
                    `description` TEXT,
                    `instructions` TEXT,
                    `visibility` TEXT NOT NULL,
                    `servings_count` INTEGER NOT NULL,
                    `total_weight_g` REAL NOT NULL,
                    `calories_per_100g` REAL NOT NULL,
                    `proteins_per_100g` REAL NOT NULL,
                    `fats_per_100g` REAL NOT NULL,
                    `carbs_per_100g` REAL NOT NULL,
                    `sync_status` TEXT NOT NULL,
                    `idempotency_key` TEXT NOT NULL,
                    `is_deleted` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )

            connection.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `local_recipe_ingredients` (
                    `id` TEXT NOT NULL,
                    `recipe_id` TEXT NOT NULL,
                    `product_id` TEXT,
                    `product_name` TEXT NOT NULL,
                    `weight_grams` REAL NOT NULL,
                    `calories` REAL NOT NULL,
                    `proteins` REAL NOT NULL,
                    `fats` REAL NOT NULL,
                    `carbs` REAL NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`recipe_id`) REFERENCES `local_recipes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent(),
            )

            connection.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_local_recipe_ingredients_recipe_id` ON `local_recipe_ingredients` (`recipe_id`)",
            )

            connection.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `local_meal_plans` (
                    `id` TEXT NOT NULL,
                    `author_id` TEXT NOT NULL,
                    `author_type` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `description` TEXT,
                    `duration_days` INTEGER NOT NULL,
                    `visibility` TEXT NOT NULL,
                    `access_mode` TEXT NOT NULL,
                    `price_amount_minor` INTEGER NOT NULL,
                    `currency` TEXT NOT NULL,
                    `avg_daily_calories` REAL NOT NULL,
                    `avg_daily_proteins` REAL NOT NULL,
                    `avg_daily_fats` REAL NOT NULL,
                    `avg_daily_carbs` REAL NOT NULL,
                    `sync_status` TEXT NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )

            connection.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `local_meal_plan_items` (
                    `id` TEXT NOT NULL,
                    `plan_id` TEXT NOT NULL,
                    `day_number` INTEGER NOT NULL,
                    `meal_slot` TEXT NOT NULL,
                    `item_type` TEXT NOT NULL,
                    `item_id` TEXT NOT NULL,
                    `name_snapshot` TEXT NOT NULL,
                    `weight_grams` REAL NOT NULL,
                    `calories` REAL NOT NULL,
                    `proteins` REAL NOT NULL,
                    `fats` REAL NOT NULL,
                    `carbs` REAL NOT NULL,
                    `estimated_cost_minor` INTEGER,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`plan_id`) REFERENCES `local_meal_plans`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent(),
            )

            connection.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_local_meal_plan_items_plan_id` ON `local_meal_plan_items` (`plan_id`)",
            )
        }
    }

    val MIGRATION_3_4: Migration = object : Migration(3, 4) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `favorite_products` (
                    `id` TEXT NOT NULL,
                    `product_id` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `category` TEXT NOT NULL,
                    `calories` REAL NOT NULL,
                    `proteins` REAL NOT NULL,
                    `fats` REAL NOT NULL,
                    `carbs` REAL NOT NULL,
                    `price_amount_minor` INTEGER,
                    `saved_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )

            connection.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `saved_recipes` (
                    `id` TEXT NOT NULL,
                    `plan_id` TEXT,
                    `title` TEXT NOT NULL,
                    `meal_type` TEXT NOT NULL,
                    `calories` REAL NOT NULL,
                    `proteins` REAL NOT NULL,
                    `fats` REAL NOT NULL,
                    `carbs` REAL NOT NULL,
                    `cost_minor` INTEGER NOT NULL,
                    `ingredients_json` TEXT NOT NULL,
                    `instructions` TEXT NOT NULL,
                    `saved_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )
        }
    }

    val MIGRATION_4_5: Migration = object : Migration(4, 5) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                "ALTER TABLE `meal_records` ADD COLUMN `is_deleted` INTEGER NOT NULL DEFAULT 0",
            )
        }
    }

    val MIGRATION_5_6: Migration = object : Migration(5, 6) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL("ALTER TABLE `favorite_products` ADD COLUMN `barcode` TEXT")
            connection.execSQL("ALTER TABLE `favorite_products` ADD COLUMN `description` TEXT")
            connection.execSQL("ALTER TABLE `favorite_products` ADD COLUMN `manufacturer` TEXT")
            connection.execSQL("ALTER TABLE `favorite_products` ADD COLUMN `country` TEXT")
            connection.execSQL("ALTER TABLE `favorite_products` ADD COLUMN `shelf_life` TEXT")
            connection.execSQL("ALTER TABLE `favorite_products` ADD COLUMN `storage_conditions` TEXT")
            connection.execSQL("ALTER TABLE `favorite_products` ADD COLUMN `author_id` TEXT")
            connection.execSQL(
                "ALTER TABLE `favorite_products` ADD COLUMN `visibility` TEXT NOT NULL DEFAULT 'PUBLIC'",
            )
            connection.execSQL(
                "ALTER TABLE `favorite_products` ADD COLUMN `is_verified` INTEGER NOT NULL DEFAULT 0",
            )
            connection.execSQL(
                "ALTER TABLE `favorite_products` ADD COLUMN `price_unit` TEXT NOT NULL DEFAULT '100G'",
            )
            connection.execSQL(
                "ALTER TABLE `favorite_products` ADD COLUMN `currency` TEXT NOT NULL DEFAULT 'RUB'",
            )

            connection.execSQL(
                "ALTER TABLE `saved_recipes` ADD COLUMN `author_type` TEXT NOT NULL DEFAULT 'USER'",
            )
            connection.execSQL("ALTER TABLE `saved_recipes` ADD COLUMN `author_id` TEXT")
            connection.execSQL("ALTER TABLE `saved_recipes` ADD COLUMN `origin_recipe_id` TEXT")
            connection.execSQL("ALTER TABLE `saved_recipes` ADD COLUMN `description` TEXT")
            connection.execSQL(
                "ALTER TABLE `saved_recipes` ADD COLUMN `visibility` TEXT NOT NULL DEFAULT 'PRIVATE'",
            )
            connection.execSQL(
                "ALTER TABLE `saved_recipes` ADD COLUMN `servings_count` INTEGER NOT NULL DEFAULT 1",
            )
            connection.execSQL(
                "ALTER TABLE `saved_recipes` ADD COLUMN `total_weight_grams` REAL NOT NULL DEFAULT 0.0",
            )
            connection.execSQL(
                "ALTER TABLE `saved_recipes` ADD COLUMN `cooking_time_minutes` INTEGER NOT NULL DEFAULT 0",
            )
            connection.execSQL(
                "ALTER TABLE `saved_recipes` ADD COLUMN `version` INTEGER NOT NULL DEFAULT 0",
            )
        }
    }

    val MIGRATION_6_7: Migration = object : Migration(6, 7) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL("ALTER TABLE `profiles` ADD COLUMN `regionId` TEXT")
        }
    }

    val MIGRATION_7_8: Migration = object : Migration(7, 8) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                """
                CREATE TABLE IF NOT EXISTS catalog_search_history (
                    user_id TEXT NOT NULL,
                    normalized_query TEXT NOT NULL,
                    query TEXT NOT NULL,
                    searched_at INTEGER NOT NULL,
                    PRIMARY KEY(user_id, normalized_query)
                )
                """.trimIndent(),
            )
        }
    }

    /** Диетические отметки в локальном кэше продуктов и рецептов. */
    val MIGRATION_8_9: Migration = object : Migration(8, 9) {
        override fun migrate(connection: SQLiteConnection) {
            listOf("favorite_products", "local_recipes", "saved_recipes").forEach { table ->
                connection.execSQL("ALTER TABLE `$table` ADD COLUMN `tags` TEXT NOT NULL DEFAULT ''")
            }
        }
    }

    /** Идентификаторы фото в локальном кэше продуктов и рецептов. */
    val MIGRATION_9_10: Migration = object : Migration(9, 10) {
        override fun migrate(connection: SQLiteConnection) {
            listOf("favorite_products", "local_recipes", "saved_recipes").forEach { table ->
                connection.execSQL("ALTER TABLE `$table` ADD COLUMN `image_id` TEXT")
            }
        }
    }

    /** Копии рационов, назначенных тренером, для применения без сети. */
    val MIGRATION_10_11: Migration = object : Migration(10, 11) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `assigned_plans` (`assignment_id` TEXT NOT NULL, " +
                    "`student_id` TEXT NOT NULL, `coach_id` TEXT NOT NULL, `link_id` TEXT NOT NULL, " +
                    "`status` TEXT NOT NULL, `start_date` TEXT, `note` TEXT NOT NULL, `has_access` INTEGER NOT NULL, " +
                    "`access_expires_at` INTEGER, `created_at` INTEGER NOT NULL, `applied_days` TEXT NOT NULL, " +
                    "`plan_id` TEXT NOT NULL, `plan_title` TEXT NOT NULL, `plan_description` TEXT, " +
                    "`plan_duration_days` INTEGER NOT NULL, `plan_avg_calories` REAL NOT NULL, " +
                    "`plan_avg_proteins` REAL NOT NULL, `plan_avg_fats` REAL NOT NULL, " +
                    "`plan_avg_carbs` REAL NOT NULL, PRIMARY KEY(`assignment_id`))",
            )
            connection.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_assigned_plans_student_id` ON `assigned_plans` (`student_id`)",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `assigned_plan_items` (`assignment_id` TEXT NOT NULL, " +
                    "`id` TEXT NOT NULL, `day_number` INTEGER NOT NULL, `meal_slot` TEXT NOT NULL, " +
                    "`item_type` TEXT NOT NULL, `item_id` TEXT NOT NULL, `name_snapshot` TEXT NOT NULL, " +
                    "`weight_grams` REAL NOT NULL, `calories` REAL NOT NULL, `proteins` REAL NOT NULL, " +
                    "`fats` REAL NOT NULL, `carbs` REAL NOT NULL, `estimated_cost_minor` INTEGER, " +
                    "PRIMARY KEY(`assignment_id`, `id`), FOREIGN KEY(`assignment_id`) " +
                    "REFERENCES `assigned_plans`(`assignment_id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
        }
    }

    /**
     * Владелец записи дневника. Если на устройстве бывал ровно один профиль, старые записи принадлежат ему.
     * Иначе владелец неизвестен: записи не показываются и не отправляются, пока сервер не подтвердит, чьи они.
     */
    val MIGRATION_11_12: Migration = object : Migration(11, 12) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL("ALTER TABLE `meal_records` ADD COLUMN `user_id` TEXT NOT NULL DEFAULT ''")
            connection.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_meal_records_user_id_recorded_at_epoch` " +
                    "ON `meal_records` (`user_id`, `recorded_at_epoch`)",
            )
            connection.execSQL(
                "UPDATE `meal_records` SET `user_id` = (SELECT `userId` FROM `profiles` LIMIT 1) " +
                    "WHERE (SELECT COUNT(*) FROM `profiles`) = 1",
            )
        }
    }

    /** Локальная копия уведомлений для показа без сети. */
    val MIGRATION_12_13: Migration = object : Migration(12, 13) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `inbox_events` (`user_id` TEXT NOT NULL, `event_id` TEXT NOT NULL, " +
                    "`type` TEXT NOT NULL, `link_id` TEXT NOT NULL, `coach_id` TEXT NOT NULL, " +
                    "`student_id` TEXT NOT NULL, `actor_id` TEXT NOT NULL, `plan_title` TEXT NOT NULL, " +
                    "`note` TEXT NOT NULL, `created_at_epoch` INTEGER NOT NULL, `counterpart_name` TEXT, " +
                    "`is_hidden` INTEGER NOT NULL, PRIMARY KEY(`user_id`, `event_id`))",
            )
        }
    }

    /** Отметка о профиле, изменённом без связи и ещё не отправленном на сервер. */
    val MIGRATION_13_14: Migration = object : Migration(13, 14) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL("ALTER TABLE `profiles` ADD COLUMN `pendingSync` INTEGER NOT NULL DEFAULT 0")
        }
    }

    val MIGRATION_14_15: Migration = object : Migration(14, 15) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL("ALTER TABLE `local_meal_plans` ADD COLUMN `pending_key` TEXT")
        }
    }
}
