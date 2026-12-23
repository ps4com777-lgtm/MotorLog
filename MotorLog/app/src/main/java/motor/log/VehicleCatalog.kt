package motor.log

import java.io.InputStream

internal fun String.searchKey() = lowercase().trim().replace('ё','е').replace('š','s').replace('ë','e')

/** Keep the compact lines indexed by model. Only expand the selected model. */
internal class VehicleCatalog(base: InputStream, variants: InputStream) {
    private val rows = mutableMapOf<String, MutableMap<String, MutableList<String>>>()
    private val makes = mutableMapOf<String,String>()
    private val models = mutableMapOf<String,MutableMap<String,String>>()

    init {
        for (stream in listOf(variants,base)) stream.bufferedReader().useLines { lines ->
            lines.forEach { line ->
                val head = line.split('\t', limit=4)
                val make = head[1].searchKey()
                val model = head[2].searchKey()
                makes.putIfAbsent(make,head[1])
                models.getOrPut(make) { mutableMapOf() }.putIfAbsent(model,head[2])
                rows.getOrPut(make) { mutableMapOf() }.getOrPut(model) { mutableListOf() }.add(line)
            }
        }
    }

    private val brands = makes.values.sortedBy { it.searchKey() }
    fun options(fields:List<String>): Selection {
        val make = fields[0].searchKey()
        val model = fields[1].searchKey()
        val choices = mutableListOf(brands, models[make]?.values?.sortedBy { it.searchKey() }.orEmpty())
        val records = rows[make]?.get(model).orEmpty().map { it.split('\t') }
        var active = records
        for (i in 2..8) {
            val names = if (i==3) active.flatMap { it.years().toList() }.distinct().sortedDescending().map(Int::toString)
                else active.mapNotNull { it.getOrNull(i+1) }.filter { it.isNotBlank() }.distinct().sorted()
            choices.add(names)
            val key = fields[i].searchKey()
            if (key.isNotEmpty()) active = active.filter {
                if (i==3) key.toIntOrNull()?.let { year -> year in it.years() } == true
                else it.getOrNull(i+1)?.searchKey()==key
            }
        }
        // Never attach an arbitrary configuration to a partially described car.
        val id = active.singleOrNull()?.first() ?: records.firstOrNull {
            it.size==7 && it[3].isBlank()
        }?.first().orEmpty()
        return Selection(choices,id,records.any { it.size==11 })
    }

    private fun List<String>.years(): IntRange {
        val start = this[4].toIntOrNull() ?: return IntRange.EMPTY
        return start..(getOrNull(10)?.toIntOrNull() ?: start)
    }
    data class Selection(val choices:List<List<String>>,val id:String,val detailed:Boolean)
}
