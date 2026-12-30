package io.github.tledkov.hikelists.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import io.github.tledkov.hikelists.data.HikeListsDatabase
import io.github.tledkov.hikelists.data.csv.CsvUtil
import io.github.tledkov.hikelists.data.entity.CategoryEntity
import io.github.tledkov.hikelists.data.entity.ItemEntity
import io.github.tledkov.hikelists.data.entity.ItemsListEntity
import io.github.tledkov.hikelists.data.entity.RelationItemToItemsListEntity
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Ошибка формата/целостности бэкапа. */
class BackupFormatException(message: String) : Exception(message)

/**
 * Экспорт/импорт всех данных приложения в ZIP-архив с CSV по таблицам
 * (фазы 2.3–2.5). Импорт — полная замена текущих данных (Q3) в одной транзакции.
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
    )

    suspend fun backup(uri: Uri) {
        val snapshot = db.withTransaction {
            Snapshot(
                db.categoryDao().getAllSnapshot(),
                db.itemDao().getAllSnapshot(),
                db.itemListsDao().getAllSnapshot(),
                db.relationItemToItemListsDao().getAllSnapshot(),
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
                            it.isBigThree.toString(), it.isVariable.toString()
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

        validate(categories, items, lists, relations)

        db.withTransaction {
            db.relationItemToItemListsDao().deleteAll()
            db.itemListsDao().deleteAll()
            db.itemDao().deleteAll()
            db.categoryDao().deleteAll()

            categories.forEach { db.categoryDao().upsert(it) }
            items.forEach { db.itemDao().upsert(it) }
            lists.forEach { db.itemListsDao().upsert(it) }
            relations.forEach { db.relationItemToItemListsDao().upsert(it) }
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

    // --- Импорт. Принимаются копии обеих версий схемы: в старых (версия 2)
    //       нет колонок флагов и времени — берутся значения по умолчанию.

    private fun parseCategories(content: String?): List<CategoryEntity> {
        val rows = expectRows(content, FILE_CATEGORY, CATEGORY_HEADER_V2, CATEGORY_HEADER)
        return rows.map { row ->
            CategoryEntity(
                id = row.int(0),
                name = row.text(1),
                description = row.text(2),
                color = row.int(3),
                isBigThree = row.bool(4) ?: false,
                isVariable = row.bool(5) ?: false,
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

    private fun validate(
        categories: List<CategoryEntity>,
        items: List<ItemEntity>,
        lists: List<ItemsListEntity>,
        relations: List<RelationItemToItemsListEntity>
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
    }

    private companion object {
        const val SCHEMA_VERSION = 7
        const val FILE_CATEGORY = "category.csv"
        const val FILE_ITEM = "item.csv"
        const val FILE_ITEMS_LIST = "items_list.csv"
        const val FILE_RELATION = "relation_item_to_items_list.csv"
        val EQUIPMENT_HEADER = listOf("name", "description", "weightGr")

        /** Заголовки копий схем 2–6 и текущей (v7 — без img у предметов). */
        val CATEGORY_HEADER_V2 = listOf("id", "name", "description", "color")
        val CATEGORY_HEADER = CATEGORY_HEADER_V2 + listOf("isBigThree", "isVariable")
        val LIST_HEADER_V2 = CATEGORY_HEADER_V2
        val LIST_HEADER_V3 = LIST_HEADER_V2 + listOf("savedAt")
        val LIST_HEADER_V4 = LIST_HEADER_V3 + listOf("targetGr")
        val LIST_HEADER_V5 = LIST_HEADER_V4 + listOf("path")
        val LIST_HEADER = LIST_HEADER_V5 + listOf("manualOrder")

        /** item.csv до v7: последней шла колонка img (спящее поле, удалено). */
        val ITEM_HEADER_V6 = listOf("id", "categoryId", "weightGr", "name", "description", "img")
        val ITEM_HEADER = ITEM_HEADER_V6.dropLast(1)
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

private fun List<String>.text(index: Int): String = this.getOrNull(index) ?: ""
