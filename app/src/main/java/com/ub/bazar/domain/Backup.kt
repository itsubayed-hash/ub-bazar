package com.ub.bazar.domain

import com.ub.bazar.data.CatalogProductEntity
import com.ub.bazar.data.FavoriteEntity
import com.ub.bazar.data.PriceHistoryEntity
import com.ub.bazar.data.ReminderEntity
import com.ub.bazar.data.ReminderType
import com.ub.bazar.data.SessionStatus
import com.ub.bazar.data.ShoppingHistoryEntity
import com.ub.bazar.data.ShoppingItemEntity
import com.ub.bazar.data.ShoppingSessionEntity

/** Everything a backup file holds. Family chat and account data are deliberately NOT included. */
data class BackupData(
    val createdAt: Long,
    val sessions: List<ShoppingSessionEntity>,
    val items: List<ShoppingItemEntity>,
    val history: List<ShoppingHistoryEntity>,
    val catalog: List<CatalogProductEntity>,
    val favorites: List<FavoriteEntity>,
    val prices: List<PriceHistoryEntity>,
    val reminders: List<ReminderEntity>,
    val settings: Map<String, String>
)

class BackupException(val code: Code, message: String) : Exception(message) {
    enum class Code { NOT_JSON, NOT_UB_BAZAR, NEWER_VERSION, TOO_LARGE, INVALID_DATA }
}

object BackupCodec {
    const val APP = "UBBazar"
    const val VERSION = 1
    const val MAX_FILE_CHARS = 20_000_000
    const val MAX_ROWS = 200_000

    fun encode(data: BackupData): String {
        val root = linkedMapOf<String, Any?>(
            "app" to APP,
            "version" to VERSION.toLong(),
            "createdAt" to data.createdAt,
            "sessions" to data.sessions.map { s ->
                linkedMapOf<String, Any?>(
                    "id" to s.id, "title" to s.title, "budgetPoisha" to s.budgetPoisha, "status" to s.status,
                    "createdAt" to s.createdAt, "updatedAt" to s.updatedAt, "completedAt" to s.completedAt, "note" to s.note
                )
            },
            "items" to data.items.map { i ->
                linkedMapOf<String, Any?>(
                    "id" to i.id, "sessionId" to i.sessionId, "name" to i.name, "category" to i.category,
                    "quantityMilli" to i.quantityMilli, "unit" to i.unit, "estUnitPricePoisha" to i.estUnitPricePoisha,
                    "actualUnitPricePoisha" to i.actualUnitPricePoisha, "purchased" to i.purchased,
                    "createdAt" to i.createdAt, "updatedAt" to i.updatedAt
                )
            },
            "history" to data.history.map { h ->
                linkedMapOf<String, Any?>(
                    "sessionId" to h.sessionId, "completedAt" to h.completedAt, "budgetPoisha" to h.budgetPoisha,
                    "estimatedPoisha" to h.estimatedPoisha, "spentPoisha" to h.spentPoisha,
                    "totalItems" to h.totalItems.toLong(), "purchasedItems" to h.purchasedItems.toLong()
                )
            },
            "catalog" to data.catalog.map { c ->
                linkedMapOf<String, Any?>(
                    "id" to c.id, "name" to c.name, "category" to c.category, "defaultQtyMilli" to c.defaultQtyMilli,
                    "defaultUnit" to c.defaultUnit, "defaultPricePoisha" to c.defaultPricePoisha,
                    "seasons" to c.seasons.toLong(), "isCustom" to c.isCustom, "sortOrder" to c.sortOrder.toLong(),
                    "updatedAt" to c.updatedAt
                )
            },
            "favorites" to data.favorites.map { f ->
                linkedMapOf<String, Any?>(
                    "id" to f.id, "name" to f.name, "category" to f.category, "qtyMilli" to f.qtyMilli,
                    "unit" to f.unit, "pricePoisha" to f.pricePoisha, "createdAt" to f.createdAt
                )
            },
            "prices" to data.prices.map { p ->
                linkedMapOf<String, Any?>(
                    "name" to p.name, "unit" to p.unit, "unitPricePoisha" to p.unitPricePoisha,
                    "recordedAt" to p.recordedAt, "sessionId" to p.sessionId
                )
            },
            "reminders" to data.reminders.map { r ->
                linkedMapOf<String, Any?>(
                    "id" to r.id, "type" to r.type, "label" to r.label, "triggerAt" to r.triggerAt,
                    "hour" to r.hour.toLong(), "minute" to r.minute.toLong(), "daysMask" to r.daysMask.toLong(),
                    "delayMinutes" to r.delayMinutes.toLong(), "enabled" to r.enabled, "createdAt" to r.createdAt
                )
            },
            "settings" to data.settings
        )
        return Json.stringify(root)
    }

    fun decode(text: String): BackupData {
        if (text.length > MAX_FILE_CHARS) throw BackupException(BackupException.Code.TOO_LARGE, "File is too large")
        val parsed = try {
            Json.parse(text)
        } catch (e: Json.JsonException) {
            throw BackupException(BackupException.Code.NOT_JSON, "Not a valid backup file")
        }
        val root = parsed as? Map<*, *> ?: throw BackupException(BackupException.Code.NOT_JSON, "Not a valid backup file")
        if (root["app"] != APP) throw BackupException(BackupException.Code.NOT_UB_BAZAR, "This file is not an UB Bazar backup")
        val version = (root["version"] as? Long) ?: throw invalid("version")
        if (version > VERSION) throw BackupException(BackupException.Code.NEWER_VERSION, "Backup was made by a newer app version")
        if (version < 1) throw invalid("version")

        val sessions = rows(root, "sessions").map { r ->
            ShoppingSessionEntity(
                id = r.id("id"), title = r.text("title", 100), budgetPoisha = r.long("budgetPoisha", 0, Limits.MAX_BUDGET_POISHA),
                status = r.oneOf("status", SessionStatus.ACTIVE, SessionStatus.COMPLETED),
                createdAt = r.long("createdAt", 0), updatedAt = r.long("updatedAt", 0),
                completedAt = r.longOrNull("completedAt", 0), note = r.text("note", Limits.MAX_NOTE, required = false)
            )
        }
        val sessionIds = unique(sessions.map { it.id }, "sessions")
        if (sessions.count { it.status == SessionStatus.ACTIVE } > 1) throw invalid("sessions: more than one active list")

        val items = rows(root, "items").map { r ->
            ShoppingItemEntity(
                id = r.id("id"), sessionId = r.id("sessionId"), name = r.name("name"),
                category = r.text("category", Limits.MAX_NAME), quantityMilli = r.long("quantityMilli", 1, Limits.MAX_QUANTITY_MILLI),
                unit = r.text("unit", 30), estUnitPricePoisha = r.long("estUnitPricePoisha", 0, Limits.MAX_PRICE_POISHA),
                actualUnitPricePoisha = r.longOrNull("actualUnitPricePoisha", 0, Limits.MAX_PRICE_POISHA),
                purchased = r.bool("purchased"), createdAt = r.long("createdAt", 0), updatedAt = r.long("updatedAt", 0)
            )
        }
        unique(items.map { it.id }, "items")
        if (items.any { it.sessionId !in sessionIds }) throw invalid("items: unknown list")

        val history = rows(root, "history").map { r ->
            ShoppingHistoryEntity(
                sessionId = r.id("sessionId"), completedAt = r.long("completedAt", 0),
                budgetPoisha = r.long("budgetPoisha", 0, Limits.MAX_BUDGET_POISHA),
                estimatedPoisha = r.long("estimatedPoisha", 0), spentPoisha = r.long("spentPoisha", 0),
                totalItems = r.long("totalItems", 0, 1_000_000).toInt(), purchasedItems = r.long("purchasedItems", 0, 1_000_000).toInt()
            )
        }
        unique(history.map { it.sessionId }, "history")
        if (history.any { it.sessionId !in sessionIds }) throw invalid("history: unknown list")

        val catalog = rows(root, "catalog").map { r ->
            CatalogProductEntity(
                id = r.id("id"), name = r.name("name"), category = r.text("category", Limits.MAX_NAME),
                defaultQtyMilli = r.long("defaultQtyMilli", 1, Limits.MAX_QUANTITY_MILLI), defaultUnit = r.text("defaultUnit", 30),
                defaultPricePoisha = r.long("defaultPricePoisha", 0, Limits.MAX_PRICE_POISHA),
                seasons = r.long("seasons", 0, 7).toInt(), isCustom = r.bool("isCustom"),
                sortOrder = r.long("sortOrder", 0, 1_000_000).toInt(), updatedAt = r.long("updatedAt", 0)
            )
        }
        unique(catalog.map { it.id }, "catalog")
        unique(catalog.map { it.name.lowercase() + "|" + it.category.lowercase() }, "catalog names")

        val favorites = rows(root, "favorites").map { r ->
            FavoriteEntity(
                id = r.id("id"), name = r.name("name"), category = r.text("category", Limits.MAX_NAME),
                qtyMilli = r.long("qtyMilli", 1, Limits.MAX_QUANTITY_MILLI), unit = r.text("unit", 30),
                pricePoisha = r.long("pricePoisha", 0, Limits.MAX_PRICE_POISHA), createdAt = r.long("createdAt", 0)
            )
        }
        unique(favorites.map { it.id }, "favorites")
        unique(favorites.map { it.name }, "favorite names")

        val prices = rows(root, "prices").map { r ->
            PriceHistoryEntity(
                id = 0, name = r.name("name"), unit = r.text("unit", 30),
                unitPricePoisha = r.long("unitPricePoisha", 0, Limits.MAX_PRICE_POISHA),
                recordedAt = r.long("recordedAt", 0), sessionId = r.id("sessionId")
            )
        }

        val reminders = rows(root, "reminders").map { r ->
            ReminderEntity(
                id = r.id("id"), type = r.oneOf("type", ReminderType.QUICK, ReminderType.SCHEDULED, ReminderType.RECURRING),
                label = r.text("label", Limits.MAX_NAME, required = false), triggerAt = r.long("triggerAt", 0),
                hour = r.long("hour", 0, 23).toInt(), minute = r.long("minute", 0, 59).toInt(),
                daysMask = r.long("daysMask", 0, 127).toInt(), delayMinutes = r.long("delayMinutes", 0, ReminderTime.MAX_DELAY_MINUTES.toLong()).toInt(),
                enabled = r.bool("enabled"), createdAt = r.long("createdAt", 0)
            )
        }
        unique(reminders.map { it.id }, "reminders")

        val settings = LinkedHashMap<String, String>()
        val rawSettings = root["settings"]
        if (rawSettings != null) {
            val map = rawSettings as? Map<*, *> ?: throw invalid("settings")
            if (map.size > 50) throw invalid("settings")
            for ((k, v) in map) {
                if (k !is String || v !is String || v.length > 500) throw invalid("settings")
                settings[k] = v
            }
        }

        return BackupData(
            createdAt = (root["createdAt"] as? Long) ?: 0L,
            sessions = sessions, items = items, history = history, catalog = catalog,
            favorites = favorites, prices = prices, reminders = reminders, settings = settings
        )
    }

    private fun invalid(what: String) = BackupException(BackupException.Code.INVALID_DATA, "Invalid backup data: $what")

    private fun unique(values: List<String>, what: String): Set<String> {
        val set = HashSet<String>()
        for (v in values) if (!set.add(v)) throw invalid("$what has duplicates")
        return set
    }

    private fun rows(root: Map<*, *>, key: String): List<Row> {
        val raw = root[key] ?: return emptyList()
        val list = raw as? List<*> ?: throw invalid(key)
        if (list.size > MAX_ROWS) throw BackupException(BackupException.Code.TOO_LARGE, "Too many rows in $key")
        return list.map { element ->
            val map = element as? Map<*, *> ?: throw invalid(key)
            Row(key, map)
        }
    }

    private class Row(private val table: String, private val map: Map<*, *>) {
        private fun bad(field: String) = BackupException(BackupException.Code.INVALID_DATA, "Invalid backup data: $table.$field")

        fun id(field: String): String {
            val v = map[field] as? String ?: throw bad(field)
            if (v.isEmpty() || v.length > 100) throw bad(field)
            return v
        }

        fun name(field: String): String {
            val v = map[field] as? String ?: throw bad(field)
            if (!Validation.isValidName(v)) throw bad(field)
            return v
        }

        fun text(field: String, max: Int, required: Boolean = true): String {
            val v = map[field] as? String ?: if (required) throw bad(field) else return ""
            if (v.length > max || (required && v.isBlank())) throw bad(field)
            return v
        }

        fun long(field: String, min: Long, max: Long = Long.MAX_VALUE): Long {
            val v = map[field] as? Long ?: throw bad(field)
            if (v < min || v > max) throw bad(field)
            return v
        }

        fun longOrNull(field: String, min: Long, max: Long = Long.MAX_VALUE): Long? {
            val raw = map[field] ?: return null
            val v = raw as? Long ?: throw bad(field)
            if (v < min || v > max) throw bad(field)
            return v
        }

        fun bool(field: String): Boolean = map[field] as? Boolean ?: throw bad(field)

        fun oneOf(field: String, vararg allowed: String): String {
            val v = map[field] as? String ?: throw bad(field)
            if (v !in allowed) throw bad(field)
            return v
        }
    }
}
