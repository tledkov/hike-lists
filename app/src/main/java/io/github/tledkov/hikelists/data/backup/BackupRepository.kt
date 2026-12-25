package io.github.tledkov.hikelists.data.backup

import android.content.Context
import android.net.Uri
import io.github.tledkov.hikelists.data.HikeListsDatabase
import io.github.tledkov.hikelists.data.csv.CSVReader
import io.github.tledkov.hikelists.data.entity.CategoryEntity
import io.github.tledkov.hikelists.data.entity.ItemEntity
import io.github.tledkov.hikelists.data.entity.ItemsListEntity
import io.github.tledkov.hikelists.data.entity.RelationItemToItemsListEntity
import androidx.room.withTransaction
import java.io.IOException
import java.io.StringReader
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
                    zip, FILE_CATEGORY, listOf("id", "name", "description", "color"),
                    snapshot.categories.map { listOf(it.id.toString(), it.name, it.description, it.color.toString()) }
                )
                writeCsv(
                    zip, FILE_ITEM,
                    listOf("id", "categoryId", "weightGr", "name", "description", "img"),
                    snapshot.items.map {
                        listOf(
                            it.id.toString(),
                            it.categoryId?.toString() ?: "",
                            it.weightGr.toString(),
                            it.name,
                            it.description,
                            it.img
                        )
                    }
                )
                writeCsv(
                    zip, FILE_ITEMS_LIST, listOf("id", "name", "description", "color"),
                    snapshot.lists.map { listOf(it.id.toString(), it.name, it.description, it.color.toString()) }
                )
                writeCsv(
                    zip, FILE_RELATION, listOf("id", "itemId", "listId", "count", "checked"),
                    snapshot.relations.map {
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
                zip.write("HikeLists backup\nschemaVersion=2\ndate=$date\n".toByteArray())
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
        val lists = parseLists(files[FILE_ITEMS_LIST])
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

        val rows = readRows(content)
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
                description = row.text(1),
                img = "",
            )
        }

        db.withTransaction {
            items.forEach { db.itemDao().upsert(it) }
        }
        return items.size
    }

    // --- Экспорт: минимальный CSV-райтер с кавычками (совместим с CSVReader)

    private fun writeCsv(
        zip: java.util.zip.ZipOutputStream,
        name: String,
        header: List<String>,
        rows: List<List<String>>
    ) {
        zip.putNextEntry(java.util.zip.ZipEntry(name))
        zip.write(csvLine(header).toByteArray(Charsets.UTF_8))
        rows.forEach { zip.write(csvLine(it).toByteArray(Charsets.UTF_8)) }
        zip.closeEntry()
    }

    private fun csvLine(fields: List<String>): String =
        fields.joinToString(",") { csvField(it) } + "\n"

    private fun csvField(value: String): String =
        if (value.contains(',') || value.contains('"') || value.contains('\n')) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }

    // --- Импорт

    private fun readRows(content: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val reader = CSVReader(StringReader(content))
        try {
            while (true) {
                val row = reader.readNext() ?: break
                rows.add(row.toList())
            }
        } finally {
            reader.close()
        }
        return rows
    }

    private fun parseCategories(content: String?): List<CategoryEntity> {
        val rows = expectRows(content, FILE_CATEGORY, listOf("id", "name", "description", "color"))
        return rows.map { row ->
            CategoryEntity(
                id = row.int(0),
                name = row.text(1),
                description = row.text(2),
                color = row.int(3),
            )
        }
    }

    private fun parseItems(content: String?): List<ItemEntity> {
        val rows = expectRows(
            content, FILE_ITEM,
            listOf("id", "categoryId", "weightGr", "name", "description", "img")
        )
        return rows.map { row ->
            ItemEntity(
                id = row.int(0),
                categoryId = row.intOrNull(1),
                weightGr = row.int(2),
                name = row.text(3),
                description = row.text(4),
                img = row.text(5),
            )
        }
    }

    private fun parseLists(content: String?): List<ItemsListEntity> {
        val rows = expectRows(content, FILE_ITEMS_LIST, listOf("id", "name", "description", "color"))
        return rows.map { row ->
            ItemsListEntity(
                id = row.int(0),
                name = row.text(1),
                description = row.text(2),
                color = row.int(3),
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

    private fun expectRows(content: String?, fileName: String, expectedHeader: List<String>): List<List<String>> {
        if (content == null) throw BackupFormatException("$fileName missing in backup")
        val rows = readRows(content)
        if (rows.isEmpty()) throw BackupFormatException("$fileName is empty")
        if (rows.first() != expectedHeader) {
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
        const val FILE_CATEGORY = "category.csv"
        const val FILE_ITEM = "item.csv"
        const val FILE_ITEMS_LIST = "items_list.csv"
        const val FILE_RELATION = "relation_item_to_items_list.csv"
        val EQUIPMENT_HEADER = listOf("name", "description", "weightGr")
    }
}

private fun List<String>.int(index: Int): Int =
    this.getOrNull(index)?.trim()?.toIntOrNull()
        ?: throw BackupFormatException("Invalid number at column $index: ${getOrNull(index)}")

private fun List<String>.intOrNull(index: Int): Int? =
    this.getOrNull(index)?.trim()?.takeIf { it.isNotEmpty() }?.toIntOrNull()

private fun List<String>.text(index: Int): String = this.getOrNull(index) ?: ""
