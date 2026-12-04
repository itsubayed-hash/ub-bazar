import com.ub.bazar.domain.MigrationSql
fun main() {
    val out = StringBuilder()
    MigrationSql.V1_TO_V2.forEach { out.append(it).append("\n;;\n") }
    out.append("@@BACKFILL\n").append(MigrationSql.BACKFILL_HISTORY)
    println(out)
}
