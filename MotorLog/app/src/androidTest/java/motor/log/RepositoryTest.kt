package motor.log

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class RepositoryTest {
    @Test fun atomicServiceAndIdempotentCompletion() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(ctx, LogDatabase::class.java).build()
        try {
            val repo = Repository(db, File(ctx.cacheDir, "service-fixture"))
            val uid = repo.register("Анна", "anna", "123456", "123456")
            val other = repo.register("Иван", "ivan", "123456", "123456")
            val car = Car(make = "Ford", model = "Mondeo", year = 2005, km = 238000)
            val id = repo.change(uid, car)
            val second = repo.change(uid, car)
            val rule = Rule(carId = id, title = "Моторное масло", km = 10000)
            val job = Job(carId = id, title = "Замена масла", status = 2,
                date = "2024-01-02", km = 230000, materials = 12500)
            fun rejected(owner: Long, row: Job, proposed: Rule) {
                val before = repo.read(uid)
                assertTrue(runCatching { repo.saveService(owner, row, proposed, true) }.isFailure)
                assertEquals(before, repo.read(uid))
            }
            rejected(other, job, rule)
            rejected(uid, job, rule.copy(carId = second))
            // Photo validation runs after the odometer update and the insert into Rule.
            rejected(uid, job.copy(km = 240000, photo = "../outside.jpg"), rule)
            val first = repo.saveService(uid, job, rule, true)
            assertEquals(first, repo.saveService(uid, job, rule, true))
            val stored = repo.read(uid).rules.single()
            val record = repo.read(uid).jobs.single()
            assertTrue(record.service)
            assertEquals(stored.id, record.ruleId)
            assertEquals(238000, repo.read(uid).cars.single { it.id == id }.km)
            rejected(uid, record, stored.copy(km = 0))
            rejected(uid, record.copy(date = "2024-02-31"), stored.copy(months = 12))
            rejected(uid, record.copy(carId = second), stored.copy(carId = second))
            rejected(uid, job.copy(carId = second), stored.copy(carId = second))
            val plan = Job(carId = id, title = "Следующая замена")
            val plannedId = repo.saveService(uid, plan, rule.copy(title = " моторное МАСЛО "), false)
            val done = plan.copy(id = plannedId, status = 2, date = "2024-08-03", km = 240000)
            val interval = stored.copy(months = 12)
            assertEquals(plannedId, repo.saveService(uid, done, interval, false))
            assertEquals(238000, repo.read(uid).cars.single { it.id == id }.km)
            assertEquals(plannedId, repo.saveService(uid, done, interval, true))
            with(repo.read(uid)) {
                assertEquals(240000, cars.single { it.id == id }.km)
                assertEquals(interval, rules.single())
                assertEquals(2, jobs.size)
                assertTrue(jobs.all { it.ruleId == stored.id && it.status == 2 })
            }
        } finally {
            db.close()
        }
    }

    @Test fun isolationHistoryAndForeignKeys() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(ctx, LogDatabase::class.java).build()
        try {
            val repo = Repository(db, File(ctx.cacheDir, "room-fixture"))
            val a = repo.register("Анна", "Anna", "123456", "123456")
            val b = repo.register("Иван", "Ivan", "654321", "654321")
            assertEquals(a, repo.login(" anna ", "123456"))
            assertTrue(runCatching { repo.login("anna", "654321") }.isFailure)
            assertTrue(runCatching { repo.register("Анна", "ANNA", "123456", "123456") }.isFailure)
            val car = Car(make = "Ford", model = "Mondeo", year = 2005, km = 238000)
            val id = repo.change(a, car)
            val second = repo.change(a, car.copy(nickname = "Вторая"))
            val rule = repo.change(a, Rule(carId = id, title = "Масло", km = 10000))
            val part = repo.change(a, Part(title = "Рычаг"))
            val job = Job(carId = id, ruleId = rule, title = "Замена масла", estimate = 12300)
            val planned = repo.change(a, job)
            val done = job.copy(id = planned, date = "2024-01-02", km = 230000, status = 2, labor = 10000)
            repeat(2) { repo.change(a, done, updateKm = true) }
            assertEquals(done, repo.read(a).jobs.single())
            assertEquals(238000, repo.read(a).cars.first { it.id == id }.km)
            assertTrue(runCatching { repo.change(a, job.copy(carId = second)) }.isFailure)
            assertTrue(runCatching { repo.change(b, done) }.isFailure)
            assertTrue(runCatching { repo.change(b, car.copy(id = id), remove = true) }.isFailure)
            assertTrue(runCatching { repo.change(b, Part(id = part, title = "Чужая")) }.isFailure)
            with(repo.read(b)) {
                assertTrue(cars.isEmpty() && jobs.isEmpty() && parts.isEmpty() && rules.isEmpty())
            }
            repo.change(a, repo.read(a).rules.single(), remove = true)
            assertNull(repo.read(a).jobs.single().ruleId)
            repo.change(a, car.copy(id = id), remove = true)
            assertTrue(repo.read(a).jobs.isEmpty())
            assertEquals(second, repo.read(a).cars.single().id)
        } finally {
            db.close()
        }
    }
}
