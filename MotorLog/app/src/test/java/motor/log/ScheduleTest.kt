package motor.log

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ScheduleTest {
    private val last = Job(status=2, km=230000,date="2024-01-31",materials=15000L)
    private val oil = Rule(title="Моторное масло",km=10000)

    @Test fun distanceAndCalendar() {
        assertTrue(deadline(oil,last,238000).summary.contains("2\u00a0000 км"))
        assertTrue(deadline(oil,last,239000).summary.startsWith("Скоро"))
        assertTrue(deadline(oil,last,240000).summary.startsWith("Пора обслужить"))
        assertTrue(deadline(oil,last,240001).summary.startsWith("Просрочено"))
        val monthly=oil.copy(months=1)
        assertEquals(0.0,deadline(monthly,last,238000,LocalDate.parse("2024-02-29")).score,0.0)
        assertTrue(deadline(monthly,last,238000,LocalDate.parse("2024-03-01")).score<0)
        assertEquals("Нет записи",deadline(oil,null,240000).summary)
        assertEquals("Интервал не задан",deadline(oil.copy(km=null),last,240000).summary)
    }

    @Test fun prices() {
        assertEquals(1325L,parsePrice("13,25"))
        assertNull(parsePrice(""))
        assertTrue(runCatching {parsePrice("-2")}.isFailure)
        assertTrue(runCatching {parsePrice("1.234")}.isFailure)
        val rows=listOf(last,last.copy(status=0,estimate=20000))
        assertEquals(15000L,rows.spent {it.materials})
        assertNull(rows.spent {it.labor})
    }

    @Test fun mileage() {
        assertFalse(last.shouldRaise(238000))
        assertTrue(last.shouldRaise(220000))
        assertFalse(last.copy(status=1).shouldRaise(220000))
    }

    @Test fun titles() {
        assertEquals("Замена переднего правого рычага", workTitle("Замена","Рычаг подвески","Передний правый"))
        assertEquals("Замена задних отбойников",workTitle("Замена","Отбойник амортизатора","Задние"))
        assertEquals("Ремонт генератора",workTitle("Ремонт","Генератор",""))
        assertEquals("Замена прокладки ГБЦ",workTitle("Замена","Прокладка ГБЦ",""))
    }
}
