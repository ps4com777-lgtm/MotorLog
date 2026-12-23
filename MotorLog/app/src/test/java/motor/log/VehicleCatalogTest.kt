package motor.log

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class VehicleCatalogTest {
    private val catalog by lazy {
        val root = File("src/main/assets")
        VehicleCatalog(File(root,"vehicles.tsv").inputStream(),File(root,"variants.tsv").inputStream())
    }

    @Test fun matching() {
        val car = mutableListOf("Ford","Mondeo","Mk III · рестайлинг 2 · 2005–2007","2005","Седан","2.0L TDCi (130 л.с.)","","","")
        val match = catalog.options(car)
        assertEquals(listOf("2007","2006","2005"),match.choices[3])
        assertEquals(listOf("Дизель"),match.choices[6])
        assertEquals(listOf("МКПП · 6 ст."),match.choices[7])
        assertTrue(match.id.startsWith("vmm-"))
        car[3]="2008"
        assertTrue(catalog.options(car).choices[5].isEmpty())
        car[3]="2005"
        car[6]="Бензин"
        assertTrue(catalog.options(car).choices[7].isEmpty())
        assertFalse(catalog.options(car).id.startsWith("vmm-"))
    }

    @Test fun modelOnlyAndManual() {
        val fields=MutableList(9){""}
        fields[0]="skoda"
        fields[1]="Octavia"
        val options=catalog.options(fields)
        assertTrue(options.choices[2].any { it.contains("рестайлинг") && it.contains("2017") })
        assertFalse(options.id.startsWith("vmm-"))
        fields[1]="Своя модель"
        assertEquals("",catalog.options(fields).id)
    }
}
