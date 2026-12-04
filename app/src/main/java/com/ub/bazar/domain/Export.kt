package com.ub.bazar.domain

import com.ub.bazar.data.ShoppingItemEntity
import com.ub.bazar.data.ShoppingSessionEntity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object CsvExport {

    /** Quotes a cell when needed. Cells starting with = + - @ get a leading quote so spreadsheets never run them as formulas. */
    fun cell(raw: String): String {
        var text = raw
        if (text.isNotEmpty() && text[0] in "=+-@") text = "'$text"
        return if (text.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + text.replace("\"", "\"\"") + "\"" else text
    }

    private fun taka(poisha: Long): String = Money.plainTaka(poisha)

    /** One row per product of every finished trip. Prices are plain numbers in taka so they work in Excel. */
    fun history(
        rows: List<Pair<ShoppingSessionEntity, List<ShoppingItemEntity>>>,
        zone: ZoneId
    ): String {
        val dateFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(zone)
        val sb = StringBuilder()
        sb.append("date,product,category,quantity,unit,estimated_unit_price,actual_unit_price,purchased,line_total\r\n")
        for ((session, items) in rows) {
            val date = dateFmt.format(Instant.ofEpochMilli(session.completedAt ?: session.updatedAt))
            for (i in items) {
                val total = if (i.purchased) i.actualTotal() else i.estimatedTotal()
                sb.append(cell(date)).append(',')
                    .append(cell(i.name)).append(',')
                    .append(cell(i.category)).append(',')
                    .append(Money.plainQuantity(i.quantityMilli)).append(',')
                    .append(cell(i.unit)).append(',')
                    .append(taka(i.estUnitPricePoisha)).append(',')
                    .append(i.actualUnitPricePoisha?.let { taka(it) } ?: "").append(',')
                    .append(if (i.purchased) "yes" else "no").append(',')
                    .append(taka(total)).append("\r\n")
            }
        }
        return sb.toString()
    }
}
