package motor.log

import android.app.Application
import android.database.sqlite.SQLiteConstraintException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.LocalDate
import java.util.concurrent.Callable
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class LogState(
    val loading: Boolean = true, val user: User? = null,
    val cars: List<Car> = emptyList(), val jobs: List<Job> = emptyList(),
    val rules: List<Rule> = emptyList(), val parts: List<Part> = emptyList(),
    val error: String? = null, val busy: Boolean = false
) {
    internal fun photos() = (cars.map { it.photo } + jobs.map { it.photo }).filter(String::isNotEmpty).toSet()
}

private class Invalid(val reason: String) : Exception()
private fun checkInput(valid: Boolean, reason: String = "Проверьте введённые данные") {
    if (!valid) throw Invalid(reason)
}

private fun hash(password: String, salt: ByteArray): ByteArray {
    val spec = PBEKeySpec(password.toCharArray(), salt, 600000, 256)
    return try {
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    } finally {
        spec.clearPassword()
    }
}

private fun validDate(raw: String, actual: Boolean) {
    val day = runCatching { LocalDate.parse(raw) }.getOrNull()
    checkInput(day != null && day.year in 1886..9999 && (!actual || day <= LocalDate.now()), "Проверьте дату работы")
}

internal class Repository(private val db: LogDatabase, private val files: File) {
    private val dao = db.dao()

    fun register(name: String, login: String, password: String, repeat: String): Long {
        checkInput(name.isNotBlank() && login.isNotBlank() && password.isNotBlank(), "Заполните все поля")
        checkInput(name.length <= 100 && login.length <= 100 && password.length <= 256, "Слишком длинное имя, логин или пароль")
        checkInput(password == repeat, "Пароли не совпадают")
        val key = login.trim().lowercase()
        checkInput(dao.account(key) == null, "Логин уже занят")
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        return dao.insert(Account(name = name.trim(), login = key, salt = salt, digest = hash(password, salt)))
    }

    fun login(login: String, password: String): Long {
        checkInput(login.isNotBlank() && password.isNotBlank(), "Введите логин и пароль")
        val a = dao.account(login.trim().lowercase())
        if (a == null || password.length > 256 || !MessageDigest.isEqual(a.digest, hash(password, a.salt)))
            throw Invalid("Неверный логин или пароль")
        return a.id
    }

    fun rename(uid: Long, name: String) {
        checkInput(name.isNotBlank() && name.length <= 100, "Введите имя до 100 символов")
        dao.rename(uid, name.trim())
    }

    fun read(uid: Long): LogState = db.runInTransaction(Callable { snapshot(uid) })

    private fun snapshot(uid: Long): LogState {
        val user = dao.user(uid) ?: return LogState(loading = false)
        return LogState(false, user, dao.cars(uid), dao.jobs(uid), dao.rules(uid), dao.parts(uid))
    }

    private fun validatePhoto(uid: Long, photo: String) {
        if (photo.isEmpty()) return
        checkInput(photo.matches(Regex("[a-zA-Z0-9_-]{1,120}[.]jpg")) &&
            File(File(files, uid.toString()), photo).isFile, "Фото недоступно. Выберите его заново")
    }

    fun clean(uid: Long, removed: Set<String> = emptySet(), cold: Boolean = false) {
        val dir = File(files, uid.toString())
        val live = read(uid).photos()
        val cutoff = System.currentTimeMillis() - 86400000
        dir.listFiles()?.forEach { file ->
            val key = file.name.removeSuffix(".txt")
            if (file.isFile && key.endsWith(".jpg") && key !in live &&
                (key in removed || cold && file.lastModified() < cutoff)) file.delete()
        }
    }

    private fun writeRule(state: LogState, rule: Rule, reuse: Boolean): Long {
        val title = rule.title.trim()
        checkInput(title.isNotEmpty() && title.length <= 4096 && (rule.km ?: 1) in 1..10000000 &&
            (rule.months ?: 1) in 1..1200, "Проверьте название и интервал")
        val rules = state.rules.filter { it.carId == rule.carId }
        val matching = rules.firstOrNull { it.title.normal() == title.normal() }
        val id = when {
            rule.id != 0L -> {
                checkInput(rules.any { it.id == rule.id }, "Операция ТО не найдена")
                checkInput(matching == null || matching.id == rule.id, "Такая операция ТО уже есть")
                rule.id
            }
            matching == null -> return dao.insert(rule.copy(title = title))
            reuse -> matching.id
            else -> throw Invalid("Такая операция ТО уже есть")
        }
        dao.update(rule.copy(id = id, title = title))
        return id
    }

    fun saveService(uid: Long, job: Job, rule: Rule, updateKm: Boolean): Long =
        mutate(uid, job, false, updateKm, rule)

    fun change(uid: Long, item: Any, remove: Boolean = false, updateKm: Boolean = false): Long =
        mutate(uid, item, remove, updateKm, null)

    // Only the owner-scoped snapshot fetched inside this transaction authorizes writes.
    private fun mutate(uid: Long, item: Any, remove: Boolean, updateKm: Boolean, serviceRule: Rule?): Long {
        val (id, previous) = db.runInTransaction(Callable {
            val state = snapshot(uid)
            checkInput(state.user != null, "Войдите заново")
            fun car(id: Long) = state.cars.firstOrNull { it.id == id } ?: throw Invalid("Автомобиль не найден")
            fun texts(vararg values: String) = checkInput(values.all { it.length <= 4096 }, "Слишком длинный текст")
            val result = when (item) {
                is Car -> {
                    checkInput(item.ownerId == 0L || item.ownerId == uid)
                    if (item.id != 0L || remove) car(item.id)
                    if (remove) dao.delete(item) else {
                        texts(item.make,item.model,item.generation,item.body,item.engine,item.fuel,item.gearbox,
                            item.drive,item.plate,item.vin,item.nickname,item.features,item.catalogId,item.credit)
                        checkInput(item.make.isNotBlank() && item.model.isNotBlank() &&
                            item.year in 1886..(LocalDate.now().year + 1) && item.km in 0..99999999)
                        validatePhoto(uid, item.photo)
                        val row = item.copy(ownerId = uid)
                        if (row.id == 0L) return@Callable dao.insert(row) to state.photos()
                        dao.update(row)
                    }
                    item.id
                }
                is Part -> {
                    checkInput(item.ownerId == 0L || item.ownerId == uid)
                    if (item.id != 0L || remove) checkInput(state.parts.any { it.id == item.id })
                    if (remove) dao.delete(item) else {
                        texts(item.title,item.category)
                        checkInput(item.title.isNotBlank(), "Введите название детали")
                        val row = item.copy(ownerId = uid, title = item.title.trim())
                        if (row.id == 0L) return@Callable dao.insert(row) to state.photos()
                        dao.update(row)
                    }
                    item.id
                }
                is Rule -> {
                    car(item.carId)
                    if (remove) {
                        checkInput(state.rules.any { it.id == item.id && it.carId == item.carId })
                        dao.delete(item)
                        item.id
                    } else writeRule(state, item, reuse = false)
                }
                is Job -> {
                    val vehicle = car(item.carId)
                    val prior = state.jobs.find { it.id == item.id && it.carId == item.carId }
                    if (item.id != 0L || remove) checkInput(prior != null)
                    if (remove) dao.delete(item) else {
                        texts(item.title,item.category,item.part,item.position,item.action,item.note,item.brand,item.viscosity,item.volume)
                        checkInput(item.title.isNotBlank() && item.status in 0..2)
                        checkInput(prior?.status != 2 || item.status == 2, "Работа уже выполнена")
                        val ruleId = if (serviceRule != null) {
                            checkInput(serviceRule.carId == vehicle.id, "Регламент другого автомобиля")
                            val linked = writeRule(state, serviceRule, reuse = true)
                            checkInput((item.ruleId == null || item.ruleId == 0L || item.ruleId == linked) &&
                                (prior?.ruleId == null || prior.ruleId == linked), "Операция ТО не совпадает с записью")
                            linked
                        } else {
                            if (item.ruleId != null) checkInput(state.rules.any { it.id == item.ruleId && it.carId == item.carId })
                            item.ruleId
                        }
                        checkInput(listOfNotNull(item.estimate,item.materials,item.labor).all { it in 0L..99999999999L }, "Проверьте стоимость")
                        checkInput(listOfNotNull(item.km,item.planKm).all { it in 0..99999999 }, "Проверьте пробег")
                        if (item.planDate.isNotEmpty()) validDate(item.planDate, false)
                        if (item.status == 2) {
                            validDate(item.date, true)
                            val km = item.km ?: throw Invalid("Введите пробег")
                            if (updateKm && km > vehicle.km) dao.update(vehicle.copy(km = km))
                        }
                        validatePhoto(uid, item.photo)
                        val row = item.copy(ruleId = ruleId, service = ruleId != null || item.service)
                        if (serviceRule != null && item.id == 0L) {
                            // Replaying the same form after a commit must not duplicate expenses.
                            val saved = state.jobs.firstOrNull { it.ruleId == ruleId && it.copy(id = 0L) == row }
                            if (saved != null) return@Callable saved.id to state.photos()
                        }
                        if (item.id == 0L) return@Callable dao.insert(row) to state.photos()
                        dao.update(row)
                    }
                    item.id
                }
                else -> throw Invalid("Неизвестная запись")
            }
            result to state.photos()
        })
        runCatching { clean(uid, previous) }
        return id
    }
}

private object Storage {
    private var instance: Repository? = null
    @Synchronized fun open(app: Application): Repository =
        instance ?: Repository(Room.databaseBuilder(app, LogDatabase::class.java, "motor.db").build(), app.filesDir)
            .also { instance = it }
}

class LogVM(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("session", 0)
    private val repository = Storage.open(app)
    private val current = MutableStateFlow(LogState())
    val state = current.asStateFlow()

    init {
        runAction {
            val uid = prefs.getLong("uid", 0)
            if (uid != 0L) runCatching { repository.clean(uid, cold = true) }
            uid to 0L
        }
    }

    @android.annotation.SuppressLint("UseKtx") // commit() returns the success flag required for session writes.
    private fun runAction(done: (Long) -> Unit = {}, block: (Long) -> Pair<Long, Long>) {
        if (current.value.busy) return
        val before = current.value
        current.value = before.copy(busy = true, error = null)
        viewModelScope.launch {
            val result = try {
                withContext(Dispatchers.IO) {
                    val (uid, id) = block(before.user?.id ?: 0L)
                    val snapshot = repository.read(uid)
                    if (prefs.getLong("uid", 0) != (snapshot.user?.id ?: 0L))
                        checkInput(prefs.edit().putLong("uid", snapshot.user?.id ?: 0L).commit(), "Не удалось сохранить сеанс")
                    snapshot to id
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val error = when (e) {
                    is Invalid -> e.reason
                    is SQLiteConstraintException -> "Такое название или логин уже используется"
                    else -> "Не удалось открыть или сохранить данные. Проверьте свободное место"
                }
                current.value = before.copy(busy = false, loading = false, error = error)
                return@launch
            }
            current.value = result.first
            done(result.second)
        }
    }

    fun register(name: String, login: String, password: String, repeat: String) =
        runAction { repository.register(name, login, password, repeat) to 0L }
    fun login(login: String, password: String) = runAction {
        val uid = repository.login(login, password)
        runCatching { repository.clean(uid, cold = true) }
        uid to 0L
    }
    fun rename(name: String) = runAction { repository.rename(it, name); it to 0L }
    fun logout() = runAction { 0L to 0L }
    fun clearError() { current.value = current.value.copy(error = null) }
    fun save(item: Any, updateKm: Boolean = false, done: (Long) -> Unit = {}) =
        runAction(done) { it to repository.change(it, item, updateKm = updateKm) }
    fun saveService(job: Job, rule: Rule, updateKm: Boolean, done: () -> Unit) =
        runAction({ done() }) { it to repository.saveService(it, job, rule, updateKm) }
    fun delete(item: Any, done: () -> Unit = {}) =
        runAction({ done() }) { it to repository.change(it, item, remove = true) }
}
