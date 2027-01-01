package io.github.tledkov.hikelists.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import io.github.tledkov.hikelists.data.HikeListsDatabase
import io.github.tledkov.hikelists.data.csv.CsvUtil
import io.github.tledkov.hikelists.data.entity.CategoryEntity
import io.github.tledkov.hikelists.data.entity.FoodGroupEntity
import io.github.tledkov.hikelists.data.entity.FoodPlanEntity
import io.github.tledkov.hikelists.data.entity.FoodPlanExtraEntity
import io.github.tledkov.hikelists.data.entity.FoodPlanSlotEntity
import io.github.tledkov.hikelists.data.entity.FoodProductEntity
import io.github.tledkov.hikelists.data.entity.ItemEntity
import io.github.tledkov.hikelists.data.entity.ItemsListEntity
import io.github.tledkov.hikelists.data.entity.MealOptionEntity
import io.github.tledkov.hikelists.data.entity.MealOptionIngredientEntity
import io.github.tledkov.hikelists.data.entity.RelationItemToItemsListEntity
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Ошибка формата/целостности бэкапа. */
class BackupFormatException(message: String) : Exception(message)

/**
 * Экспорт/импорт всех данных приложения в ZIP-архив с CSV по таблицам.
 * Импорт — полная замена текущих данных (Q3) в одной транзакции.
 * С v8 в бэкап входят и таблицы модуля «Раскладка»; копии до v7 (без food-файлов
 * и без isFood у категории) принимаются.
 */
class BackupRepository(
    private val context: Context,
    private val db: HikeListsDatabase,
) {

    private data class Snapshot(
        val categories: List<CategoryEntity>,
        val items: List<ItemEntity>,
        val lists: List<ItemsListEntity>,
        val relations: List<RelationItemToItemsListEntity>,
        val foodGroups: List<FoodGroupEntity>,
        val foodProducts: List<FoodProductEntity>,
        val mealOptions: List<MealOptionEntity>,
        val mealIngredients: List<MealOptionIngredientEntity>,
        val foodPlans: List<FoodPlanEntity>,
        val foodPlanSlots: List<FoodPlanSlotEntity>,
        val foodPlanExtras: List<FoodPlanExtraEntity>,
    )

    suspend fun backup(uri: Uri) {
        val snapshot = db.withTransaction {
            Snapshot(
                db.categoryDao().getAllSnapshot(),
                db.itemDao().getAllSnapshot(),
                db.itemListsDao().getAllSnapshot(),
                db.relationItemToItemListsDao().getAllSnapshot(),
                db.foodGroupDao().getAllSnapshot(),
                db.foodProductDao().getAllSnapshot(),
                db.mealOptionDao().getAllSnapshot(),
                db.mealOptionDao().getAllIngredientsSnapshot(),
                db.foodPlanDao().getAllSnapshot(),
                db.foodPlanDao().getAllSlotsSnapshot(),
                db.foodPlanDao().getAllExtrasSnapshot(),
            )
        }
        val output = context.contentResolver.openOutputStream(uri)
            ?: throw IOException("Cannot open output stream")

        output.use { out ->
            java.util.zip.ZipOutputStream(out.buffered()).use { zip ->
                writeCsv(
                    zip, FILE_CATEGORY, CATEGORY_HEADER,
                    snapshot.categories.map {
                        listOf(
                            it.id.toString(), it.name, it.description, it.color.toString(),
                            it.isBigThree.toString(), it.isVariable.toString(), it.isFood.toString(),
                            it.manualOrder.toString()
                        )
                    }
                )
                writeCsv(
                    zip, FILE_ITEM, ITEM_HEADER,
                    snapshot.items.map {
                        listOf(
                            it.id.toString(),
                            it.categoryId?.toString() ?: "",
                            it.weightGr.toString(),
                            it.name,
                            it.description
                        )
                    }
                )
                writeCsv(
                    zip, FILE_ITEMS_LIST, LIST_HEADER,
                    snapshot.lists.map {
                        listOf(
                            it.id.toString(), it.name, it.description, it.color.toString(),
                            it.savedAt.toString(), it.targetGr?.toString() ?: "", it.path,
                            it.manualOrder.toString()
                        )
                    }
                )
                // «Сироты» (связь с уже удалённым предметом или списком) не экспортируем:
                // иначе такой бэкап не пройдёт валидацию при restore.
                val itemIds = snapshot.items.map { it.id }.toSet()
                val listIds = snapshot.lists.map { it.id }.toSet()
                writeCsv(
                    zip, FILE_RELATION, listOf("id", "itemId", "listId", "count", "checked"),
                    snapshot.relations
                        .filter { it.itemId in itemIds && it.listId in listIds }
                        .map {
                            listOf(
                                it.id.toString(),
                                it.itemId.toString(),
                                it.listId.toString(),
                                it.count.toString(),
                                it.checked.toString()
                            )
                        }
                )

                // --- «Раскладка»: сироты тоже фильтруются (грабля 14)
                val foodGroupIds = snapshot.foodGroups.map { it.id }.toSet()
                val foodProductIds = snapshot.foodProducts.map { it.id }.toSet()
                val mealOptionIds = snapshot.mealOptions.map { it.id }.toSet()
                val foodPlanIds = snapshot.foodPlans.map { it.id }.toSet()

                writeCsv(
                    zip, FILE_FOOD_GROUP, FOOD_GROUP_HEADER,
                    snapshot.foodGroups.map {
                        listOf(
                            it.id.toString(), it.name, it.color.toString(), it.manualOrder.toString()
                        )
                    }
                )
                writeCsv(
                    zip, FILE_FOOD_PRODUCT, FOOD_PRODUCT_HEADER,
                    snapshot.foodProducts.map {
                        listOf(
                            it.id.toString(),
                            it.foodGroupId?.toString() ?: "",
                            it.name, it.measureType, it.unitWeightGr.toString(),
                            it.pieceUnitLabel, it.notNormalizedPerPerson.toString(), it.description
                        )
                    }
                )
                writeCsv(
                    zip, FILE_MEAL_OPTION, MEAL_OPTION_HEADER,
                    snapshot.mealOptions.map {
                        listOf(
                            it.id.toString(), it.name, it.mealType,
                            it.description, it.savedAt.toString()
                        )
                    }
                )
                writeCsv(
                    zip, FILE_MEAL_INGREDIENT, INGREDIENT_HEADER,
                    snapshot.mealIngredients
                        .filter { it.mealOptionId in mealOptionIds && it.foodProductId in foodProductIds }
                        .map {
                            listOf(
                                it.id.toString(), it.mealOptionId.toString(),
                                it.foodProductId.toString(), it.quantity.toString(), it.sortOrder.toString()
                            )
                        }
                )
                writeCsv(
                    zip, FILE_FOOD_PLAN, FOOD_PLAN_HEADER,
                    snapshot.foodPlans.map {
                        listOf(
                            it.id.toString(), it.name, it.description, it.color.toString(),
                            it.daysCount.toString(), it.participantsCount.toString(),
                            it.startDate?.toString() ?: "", it.savedAt.toString()
                        )
                    }
                )
                writeCsv(
                    zip, FILE_FOOD_PLAN_EXTRA, EXTRA_HEADER,
                    snapshot.foodPlanExtras
                        .filter { it.foodPlanId in foodPlanIds && it.foodProductId in foodProductIds }
                        .map {
                            listOf(
                                it.id.toString(), it.foodPlanId.toString(),
                                it.foodProductId.toString(), it.quantity.toString(), it.sortOrder.toString()
                            )
                        }
                )
                writeCsv(
                    zip, FILE_FOOD_PLAN_SLOT, SLOT_HEADER,
                    snapshot.foodPlanSlots
                        .filter { it.foodPlanId in foodPlanIds }
                        .filter { it.mealOptionId == null || it.mealOptionId in mealOptionIds }
                        .map {
                            listOf(
                                it.id.toString(), it.foodPlanId.toString(), it.dayNumber.toString(),
                                it.mealType, it.mealOptionId?.toString() ?: "", it.sortOrder.toString()
                            )
                        }
                )

                zip.putNextEntry(java.util.zip.ZipEntry("manifest.txt"))
                val date = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
                zip.write("HikeLists backup\nschemaVersion=$SCHEMA_VERSION\ndate=$date\n".toByteArray())
                zip.closeEntry()
            }
        }
    }

    suspend fun restore(uri: Uri) {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Cannot open input stream")

        val files = mutableMapOf<String, String>()
        input.use { input ->
            java.util.zip.ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    // Читаем запись ЦЕЛИКОМ в память: BufferedReader мог бы
                    // "переехать" в следующую zip-запись.
                    files[entry.name] = String(zip.readBytes(), Charsets.UTF_8)
                    entry = zip.nextEntry
                }
            }
        }

        val categories = parseCategories(files[FILE_CATEGORY])
        val items = parseItems(files[FILE_ITEM])
        val lists = sanitizePaths(parseLists(files[FILE_ITEMS_LIST]))
        val relations = parseRelations(files[FILE_RELATION])
        // Копии до v7 food-файлов не содержат — они необязательны.
        val foodGroups = parseFoodGroups(files[FILE_FOOD_GROUP])
        val foodProducts = parseFoodProducts(files[FILE_FOOD_PRODUCT])
        val mealOptions = parseMealOptions(files[FILE_MEAL_OPTION])
        val mealIngredients = parseIngredients(files[FILE_MEAL_INGREDIENT])
        val foodPlans = parseFoodPlans(files[FILE_FOOD_PLAN])
        val foodPlanSlots = parseSlots(files[FILE_FOOD_PLAN_SLOT])
        val foodPlanExtras = parseExtras(files[FILE_FOOD_PLAN_EXTRA])

        validate(
            categories, items, lists, relations,
            foodGroups, foodProducts, mealOptions, mealIngredients, foodPlans, foodPlanSlots, foodPlanExtras,
        )

        db.withTransaction {
            db.foodPlanDao().deleteAllSlots()
            db.foodPlanDao().deleteAllExtras()
            db.foodPlanDao().deleteAll()
            db.mealOptionDao().deleteAllIngredients()
            db.mealOptionDao().deleteAll()
            db.foodProductDao().deleteAll()
            db.foodGroupDao().deleteAll()

            db.relationItemToItemListsDao().deleteAll()
            db.itemListsDao().deleteAll()
            db.itemDao().deleteAll()
            db.categoryDao().deleteAll()

            categories.forEach { db.categoryDao().upsert(it) }
            items.forEach { db.itemDao().upsert(it) }
            lists.forEach { db.itemListsDao().upsert(it) }
            relations.forEach { db.relationItemToItemListsDao().upsert(it) }

            foodGroups.forEach { db.foodGroupDao().upsert(it) }
            foodProducts.forEach { db.foodProductDao().upsert(it) }
            mealOptions.forEach { db.mealOptionDao().upsert(it) }
            mealIngredients.forEach { db.mealOptionDao().upsertIngredient(it) }
            foodPlans.forEach { db.foodPlanDao().upsert(it) }
            if (foodPlanSlots.isNotEmpty()) db.foodPlanDao().upsertSlots(foodPlanSlots)
            if (foodPlanExtras.isNotEmpty()) db.foodPlanDao().upsertExtras(foodPlanExtras)
        }
    }

    /**
     * Импорт оборудования из одного CSV со схемой (name, description, weightGr).
     * Строки ДОБАВЛЯЮТСЯ в таблицу item (новые id, без категории).
     * @return количество добавленных предметов.
     */
    suspend fun importEquipment(uri: Uri): Int {
        val content = context.contentResolver.openInputStream(uri)?.use { stream ->
            String(stream.readBytes(), Charsets.UTF_8)
        } ?: throw IOException("Cannot open input stream")

        val rows = CsvUtil.rows(content)
        if (rows.isEmpty()) throw BackupFormatException("File is empty")
        if (rows.first() != EQUIPMENT_HEADER) {
            throw BackupFormatException(
                "Unexpected header ${rows.first()}, expected $EQUIPMENT_HEADER"
            )
        }

        val items = rows.drop(1).map { row ->
            ItemEntity(
                id = 0,
                categoryId = null,
                weightGr = row.int(2),
                name = row.text(0),
                description = row.text(1)
            )
        }

        db.withTransaction {
            items.forEach { db.itemDao().upsert(it) }
        }
        return items.size
    }

    // --- Экспорт

    private fun writeCsv(
        zip: java.util.zip.ZipOutputStream,
        name: String,
        header: List<String>,
        rows: List<List<String>>
    ) {
        zip.putNextEntry(java.util.zip.ZipEntry(name))
        zip.write(CsvUtil.line(header).toByteArray(Charsets.UTF_8))
        rows.forEach { zip.write(CsvUtil.line(it).toByteArray(Charsets.UTF_8)) }
        zip.closeEntry()
    }

    // --- Импорт. Принимаются копии старых версий: в них нет колонок флагов/времени
    //       (категории) и food-файлов («Раскладка» появилась в v8).

    private fun parseCategories(content: String?): List<CategoryEntity> {
        val rows = expectRows(
            content, FILE_CATEGORY,
            CATEGORY_HEADER_V2, CATEGORY_HEADER_V7, CATEGORY_HEADER_V8, CATEGORY_HEADER
        )
        return rows.map { row ->
            CategoryEntity(
                id = row.int(0),
                name = row.text(1),
                description = row.text(2),
                color = row.int(3),
                isBigThree = row.bool(4) ?: false,
                isVariable = row.bool(5) ?: false,
                isFood = row.bool(6) ?: false,
                manualOrder = row.intOrNull(7) ?: 0,
            )
        }
    }

    private fun parseItems(content: String?): List<ItemEntity> {
        // До v7 у предмета была колонка img (спящее поле, удалено) — старые
        // копии принимаются, шестая колонка отбрасывается.
        val rows = expectRows(content, FILE_ITEM, ITEM_HEADER_V6, ITEM_HEADER)
        return rows.map { row ->
            ItemEntity(
                id = row.int(0),
                categoryId = row.intOrNull(1),
                weightGr = row.int(2),
                name = row.text(3),
                description = row.text(4)
            )
        }
    }

    private fun parseLists(content: String?): List<ItemsListEntity> {
        val rows = expectRows(
            content, FILE_ITEMS_LIST,
            LIST_HEADER_V2, LIST_HEADER_V3, LIST_HEADER_V4, LIST_HEADER_V5, LIST_HEADER
        )
        return rows.map { row ->
            ItemsListEntity(
                id = row.int(0),
                name = row.text(1),
                description = row.text(2),
                color = row.int(3),
                savedAt = row.long(4) ?: 0L,
                targetGr = row.intOrNull(5),
                path = row.text(6),
                manualOrder = row.intOrNull(7) ?: 0,
            )
        }
    }

    private fun parseRelations(content: String?): List<RelationItemToItemsListEntity> {
        val rows = expectRows(
            content, FILE_RELATION,
            listOf("id", "itemId", "listId", "count", "checked")
        )
        return rows.map { row ->
            RelationItemToItemsListEntity(
                id = row.int(0),
                itemId = row.int(1),
                listId = row.int(2),
                count = row.int(3),
                checked = row.text(4).toBooleanStrictOrNull()
                    ?: throw BackupFormatException("Invalid checked value: ${row[4]}"),
            )
        }
    }

    /** Food-файлы появились в v8 — в старых копиях их нет, отсутствие = пустые таблицы. */
    private fun parseFoodGroups(content: String?): List<FoodGroupEntity> {
        // Разбор позиционный, прежний заголовок sortOrder (тестовые копии v8 до Ф19)
        // принимается наравне с manualOrder.
        val rows = optionalRows(content, FILE_FOOD_GROUP, FOOD_GROUP_HEADER_LEGACY, FOOD_GROUP_HEADER)
            ?: return emptyList()
        return rows.map { row ->
            FoodGroupEntity(
                id = row.int(0),
                name = row.text(1),
                color = row.int(2),
                manualOrder = row.int(3),
            )
        }
    }

    private fun parseFoodProducts(content: String?): List<FoodProductEntity> {
        val rows = optionalRows(content, FILE_FOOD_PRODUCT, FOOD_PRODUCT_HEADER) ?: return emptyList()
        return rows.map { row ->
            FoodProductEntity(
                id = row.int(0),
                foodGroupId = row.intOrNull(1),
                name = row.text(2),
                measureType = row.text(3),
                unitWeightGr = row.int(4),
                pieceUnitLabel = row.text(5),
                notNormalizedPerPerson = row.bool(6) ?: false,
                description = row.text(7),
            )
        }
    }

    private fun parseMealOptions(content: String?): List<MealOptionEntity> {
        val rows = optionalRows(content, FILE_MEAL_OPTION, MEAL_OPTION_HEADER) ?: return emptyList()
        return rows.map { row ->
            MealOptionEntity(
                id = row.int(0),
                name = row.text(1),
                mealType = row.text(2),
                description = row.text(3),
                savedAt = row.long(4) ?: 0L,
            )
        }
    }

    private fun parseIngredients(content: String?): List<MealOptionIngredientEntity> {
        val rows = optionalRows(content, FILE_MEAL_INGREDIENT, INGREDIENT_HEADER) ?: return emptyList()
        return rows.map { row ->
            MealOptionIngredientEntity(
                id = row.int(0),
                mealOptionId = row.int(1),
                foodProductId = row.int(2),
                quantity = row.int(3),
                sortOrder = row.int(4),
            )
        }
    }

    private fun parseFoodPlans(content: String?): List<FoodPlanEntity> {
        val rows = optionalRows(content, FILE_FOOD_PLAN, FOOD_PLAN_HEADER) ?: return emptyList()
        return rows.map { row ->
            FoodPlanEntity(
                id = row.int(0),
                name = row.text(1),
                description = row.text(2),
                color = row.int(3),
                daysCount = row.int(4),
                participantsCount = row.int(5),
                startDate = row.longOrNull(6),
                savedAt = row.long(7) ?: 0L,
            )
        }
    }

    private fun parseSlots(content: String?): List<FoodPlanSlotEntity> {
        val rows = optionalRows(content, FILE_FOOD_PLAN_SLOT, SLOT_HEADER) ?: return emptyList()
        return rows.map { row ->
            FoodPlanSlotEntity(
                id = row.int(0),
                foodPlanId = row.int(1),
                dayNumber = row.int(2),
                mealType = row.text(3),
                mealOptionId = row.intOrNull(4),
                sortOrder = row.int(5),
            )
        }
    }

    private fun parseExtras(content: String?): List<FoodPlanExtraEntity> {
        val rows = optionalRows(content, FILE_FOOD_PLAN_EXTRA, EXTRA_HEADER) ?: return emptyList()
        return rows.map { row ->
            FoodPlanExtraEntity(
                id = row.int(0),
                foodPlanId = row.int(1),
                foodProductId = row.int(2),
                quantity = row.int(3),
                sortOrder = row.int(4),
            )
        }
    }

    /**
     * Чинит пути из чужих/битых копий: цепочка предков должна сходиться
     * (каждый предок существует, его путь — префикс цепочки, сам список в ней
     * не встречается). Не сходится — список становится корнем.
     */
    private fun sanitizePaths(lists: List<ItemsListEntity>): List<ItemsListEntity> {
        val byId = lists.associateBy { it.id }

        fun validPath(list: ItemsListEntity): String {
            if (list.path.isEmpty()) return list.path
            var prefix = ""
            for (segment in list.path.split("/")) {
                val ancestorId = segment.toIntOrNull()
                val ancestor = byId[ancestorId]
                if (ancestorId == null || ancestor == null || ancestorId == list.id || ancestor.path != prefix) {
                    return ""
                }
                prefix = if (prefix.isEmpty()) "$ancestorId" else "$prefix/$ancestorId"
            }
            return list.path
        }

        return lists.map { list ->
            val path = validPath(list)
            if (path != list.path) list.copy(path = path) else list
        }
    }

    /** Заголовок должен совпадать с одним из допустимых (старый или новый формат). */
    private fun expectRows(
        content: String?,
        fileName: String,
        vararg expectedHeaders: List<String>
    ): List<List<String>> {
        if (content == null) throw BackupFormatException("$fileName missing in backup")
        val rows = CsvUtil.rows(content)
        if (rows.isEmpty()) throw BackupFormatException("$fileName is empty")
        if (rows.first() !in expectedHeaders) {
            throw BackupFormatException("$fileName: unexpected header ${rows.first()}")
        }
        return rows.drop(1)
    }

    /** Как [expectRows], но отсутствующий файл допустим (null) — колонки до v8. */
    private fun optionalRows(
        content: String?,
        fileName: String,
        vararg expectedHeaders: List<String>
    ): List<List<String>>? {
        if (content == null) return null
        val rows = CsvUtil.rows(content)
        if (rows.isEmpty()) throw BackupFormatException("$fileName is empty")
        if (rows.first() !in expectedHeaders) {
            throw BackupFormatException("$fileName: unexpected header ${rows.first()}")
        }
        return rows.drop(1)
    }

    private fun validate(
        categories: List<CategoryEntity>,
        items: List<ItemEntity>,
        lists: List<ItemsListEntity>,
        relations: List<RelationItemToItemsListEntity>,
        foodGroups: List<FoodGroupEntity>,
        foodProducts: List<FoodProductEntity>,
        mealOptions: List<MealOptionEntity>,
        mealIngredients: List<MealOptionIngredientEntity>,
        foodPlans: List<FoodPlanEntity>,
        foodPlanSlots: List<FoodPlanSlotEntity>,
        foodPlanExtras: List<FoodPlanExtraEntity>,
    ) {
        val categoryIds = categories.map { it.id }.toSet()
        val itemIds = items.map { it.id }.toSet()
        val listIds = lists.map { it.id }.toSet()

        items.forEach { item ->
            if (item.categoryId != null && item.categoryId !in categoryIds) {
                throw BackupFormatException("item ${item.id}: unknown categoryId ${item.categoryId}")
            }
        }
        relations.forEach { relation ->
            if (relation.itemId !in itemIds) {
                throw BackupFormatException("relation ${relation.id}: unknown itemId ${relation.itemId}")
            }
            if (relation.listId !in listIds) {
                throw BackupFormatException("relation ${relation.id}: unknown listId ${relation.listId}")
            }
        }

        val foodGroupIds = foodGroups.map { it.id }.toSet()
        val foodProductIds = foodProducts.map { it.id }.toSet()
        val mealOptionIds = mealOptions.map { it.id }.toSet()
        val foodPlanIds = foodPlans.map { it.id }.toSet()

        foodProducts.forEach { product ->
            if (product.foodGroupId != null && product.foodGroupId !in foodGroupIds) {
                throw BackupFormatException("food_product ${product.id}: unknown foodGroupId ${product.foodGroupId}")
            }
        }
        mealIngredients.forEach { ingredient ->
            if (ingredient.mealOptionId !in mealOptionIds) {
                throw BackupFormatException("meal_option_ingredient ${ingredient.id}: unknown mealOptionId ${ingredient.mealOptionId}")
            }
            if (ingredient.foodProductId !in foodProductIds) {
                throw BackupFormatException("meal_option_ingredient ${ingredient.id}: unknown foodProductId ${ingredient.foodProductId}")
            }
        }
        foodPlanSlots.forEach { slot ->
            if (slot.foodPlanId !in foodPlanIds) {
                throw BackupFormatException("food_plan_slot ${slot.id}: unknown foodPlanId ${slot.foodPlanId}")
            }
            if (slot.mealOptionId != null && slot.mealOptionId !in mealOptionIds) {
                throw BackupFormatException("food_plan_slot ${slot.id}: unknown mealOptionId ${slot.mealOptionId}")
            }
        }
        foodPlanExtras.forEach { extra ->
            if (extra.foodPlanId !in foodPlanIds) {
                throw BackupFormatException("food_plan_extra ${extra.id}: unknown foodPlanId ${extra.foodPlanId}")
            }
            if (extra.foodProductId !in foodProductIds) {
                throw BackupFormatException("food_plan_extra ${extra.id}: unknown foodProductId ${extra.foodProductId}")
            }
        }
    }

    private companion object {
        const val SCHEMA_VERSION = 8
        const val FILE_CATEGORY = "category.csv"
        const val FILE_ITEM = "item.csv"
        const val FILE_ITEMS_LIST = "items_list.csv"
        const val FILE_RELATION = "relation_item_to_items_list.csv"
        const val FILE_FOOD_GROUP = "food_group.csv"
        const val FILE_FOOD_PRODUCT = "food_product.csv"
        const val FILE_MEAL_OPTION = "meal_option.csv"
        const val FILE_MEAL_INGREDIENT = "meal_option_ingredient.csv"
        const val FILE_FOOD_PLAN = "food_plan.csv"
        const val FILE_FOOD_PLAN_EXTRA = "food_plan_extra.csv"
        const val FILE_FOOD_PLAN_SLOT = "food_plan_slot.csv"
        val EQUIPMENT_HEADER = listOf("name", "description", "weightGr")

        /** Заголовки копий старых схем и текущей (v8 — с isFood и manualOrder у категории). */
        val CATEGORY_HEADER_V2 = listOf("id", "name", "description", "color")
        val CATEGORY_HEADER_V7 = CATEGORY_HEADER_V2 + listOf("isBigThree", "isVariable")
        // Тестовые копии v8 до Ф19: isFood без manualOrder — принимаются.
        val CATEGORY_HEADER_V8 = CATEGORY_HEADER_V7 + listOf("isFood")
        val CATEGORY_HEADER = CATEGORY_HEADER_V8 + listOf("manualOrder")
        val LIST_HEADER_V2 = CATEGORY_HEADER_V2
        val LIST_HEADER_V3 = LIST_HEADER_V2 + listOf("savedAt")
        val LIST_HEADER_V4 = LIST_HEADER_V3 + listOf("targetGr")
        val LIST_HEADER_V5 = LIST_HEADER_V4 + listOf("path")
        val LIST_HEADER = LIST_HEADER_V5 + listOf("manualOrder")

        /** item.csv до v7: последней шла колонка img (спящее поле, удалено). */
        val ITEM_HEADER_V6 = listOf("id", "categoryId", "weightGr", "name", "description", "img")
        val ITEM_HEADER = ITEM_HEADER_V6.dropLast(1)

        val FOOD_GROUP_HEADER_LEGACY = listOf("id", "name", "color", "sortOrder")
        val FOOD_GROUP_HEADER = listOf("id", "name", "color", "manualOrder")
        val FOOD_PRODUCT_HEADER = listOf(
            "id", "foodGroupId", "name", "measureType", "unitWeightGr", "pieceUnitLabel",
            "notNormalizedPerPerson", "description"
        )
        val MEAL_OPTION_HEADER = listOf("id", "name", "mealType", "description", "savedAt")
        val INGREDIENT_HEADER = listOf("id", "mealOptionId", "foodProductId", "quantity", "sortOrder")
        val FOOD_PLAN_HEADER = listOf(
            "id", "name", "description", "color", "daysCount", "participantsCount", "startDate", "savedAt"
        )
        val SLOT_HEADER = listOf("id", "foodPlanId", "dayNumber", "mealType", "mealOptionId", "sortOrder")
        val EXTRA_HEADER = listOf("id", "foodPlanId", "foodProductId", "quantity", "sortOrder")
    }
}

private fun List<String>.int(index: Int): Int =
    this.getOrNull(index)?.trim()?.toIntOrNull()
        ?: throw BackupFormatException("Invalid number at column $index: ${getOrNull(index)}")

private fun List<String>.intOrNull(index: Int): Int? =
    this.getOrNull(index)?.trim()?.takeIf { it.isNotEmpty() }?.toIntOrNull()

/** Колонка может отсутствовать (копия старой версии) — тогда null; иначе строго true/false. */
private fun List<String>.bool(index: Int): Boolean? {
    val value = getOrNull(index)?.trim()
    if (value.isNullOrEmpty()) return null
    return value.toBooleanStrictOrNull()
        ?: throw BackupFormatException("Invalid boolean at column $index: $value")
}

private fun List<String>.long(index: Int): Long? {
    val value = getOrNull(index)?.trim()
    if (value.isNullOrEmpty()) return null
    return value.toLongOrNull()
        ?: throw BackupFormatException("Invalid number at column $index: $value")
}

private fun List<String>.longOrNull(index: Int): Long? = long(index)

private fun List<String>.text(index: Int): String = this.getOrNull(index) ?: ""
