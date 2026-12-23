package motor.log

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Year
import java.util.Locale

@Composable
private fun CarCaption(car: Car, state: LogState, editKm: (() -> Unit)? = null) {
    val details = listOf(
        if (car.nickname.isNotBlank()) "${car.make} ${car.model}" else "",
        car.generation.replace(Regex(""" · [0-9]{4}[–-][0-9]{4}$"""), ""), "${car.year} г.", car.plate
    )
    if (editKm == null) Text(car.title, style = MaterialTheme.typography.titleLarge)
    Text(details.filter(String::isNotBlank).joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("%,d км".format(Locale("ru"), car.km), Modifier.weight(1f, fill = false),
            style = MaterialTheme.typography.headlineSmall)
        if (editKm != null) IconButton(onClick = editKm) {
            Icon(Icons.Outlined.Edit, "Изменить пробег", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        }
    }
    nearest(state, car)?.let {
        Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun Garage(vm: LogVM, nav: NavHostController) {
    val state by vm.state.collectAsState()
    LazyColumn(contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Heading("Гараж") }
                if (state.cars.isNotEmpty()) FilledIconButton(onClick = { nav.navigate("edit/0") }) {
                    Icon(Icons.Outlined.Add, "Добавить автомобиль")
                }
            }
        }
        if (state.cars.isEmpty()) item {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Spacer(Modifier.height(36.dp))
                Icon(Icons.Outlined.DirectionsCar, null, Modifier.size(58.dp), tint = MaterialTheme.colorScheme.primary)
                Text("Первый автомобиль", style = MaterialTheme.typography.titleLarge)
                Text("Укажите марку, модель, год выпуска и пробег. Фотографию и историю обслуживания можно добавить позже.")
                Primary("Добавить автомобиль") { nav.navigate("edit/0") }
            }
        }
        items(state.cars, key = { it.id }) { car ->
            Surface(onClick = { nav.navigate("car/${car.id}") }, shape = RoundedCornerShape(12.dp)) {
                Column(Modifier.fillMaxWidth()) {
                    Photo(car.photo.ifBlank { null }, 180.dp)
                    Column(Modifier.padding(16.dp)) { CarCaption(car, state) }
                }
            }
        }
    }
}

@Composable
private fun CarHeader(nav: NavHostController, label: String, onBack: () -> Unit = { nav.popBackStack() }, action: @Composable () -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Назад") }
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        action()
    }
}

@Composable
fun VehicleDetail(vm: LogVM, nav: NavHostController, id: Long) {
    val state by vm.state.collectAsState()
    val car = state.cars.find { it.id == id } ?: return
    var more by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    if (deleting) Confirm("Удалить ${car.title} вместе с задачами, историей, снимками и настройками ТО?",
        { deleting = false }) {
        deleting = false
        vm.delete(car) { nav.popBackStack() }
    }
    if (editing) MileageDialog(car, vm) { editing = false }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        CarHeader(nav, car.title) {
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Outlined.MoreVert, "Меню автомобиля")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Изменить автомобиль") }, onClick = {
                        menu = false
                        nav.navigate("edit/$id")
                    })
                    DropdownMenuItem(text = { Text("Удалить автомобиль", color = MaterialTheme.colorScheme.error) },
                        onClick = { menu = false; deleting = true })
                }
            }
        }
        Photo(car.photo.ifBlank { null }, 164.dp)
        Spacer(Modifier.height(12.dp))
        CarCaption(car, state) { editing = true }
        val info = listOf(car.body, car.engine, car.fuel, car.gearbox, car.drive, car.vin, car.features, car.credit)
            .filter(String::isNotBlank)
        if (info.isNotEmpty()) {
            TextButton(onClick = { more = !more }) { Text(if (more) "Свернуть" else "Подробнее") }
            if (more) Text(info.joinToString(" · "))
        }
        Spacer(Modifier.height(12.dp))
        CarJournal(vm, car)
    }
}

@Composable
private fun MileageDialog(car: Car, vm: LogVM, close: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(car.km.toString()) }
    var lowering by rememberSaveable { mutableStateOf(false) }
    val value = text.toIntOrNull() ?: -1
    val valid = value in 0..99999999
    fun save() { vm.save(car.copy(km = value)) { close() } }
    if (lowering) {
        Confirm("Уменьшить пробег с ${car.km} до $value км?", { lowering = false }) {
            lowering = false
            save()
        }
        return
    }
    AlertDialog(onDismissRequest = close, title = { Text("Изменить пробег") },
        text = {
            Column {
                Choice("Пробег, км", text, emptyList(), numeric = true,
                    error = if (valid) null else "Введите целое число от 0 до 99 999 999") { text = it }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { if (value < car.km) lowering = true else save() }) {
                Text("Сохранить")
            }
        },
        dismissButton = { TextButton(onClick = close) { Text("Отмена") } })
}

@Composable
private fun Choice(label: String, value: String, options: List<String>, modifier: Modifier = Modifier,
                   numeric: Boolean = false, error: String? = null, change: (String) -> Unit) {
    val manager = LocalFocusManager.current
    var typing by remember { mutableStateOf(false) }
    var focus by remember(options) { mutableStateOf(false) }
    OutlinedTextField(
        value, { if (it.length <= 100) { focus = false; typing = true; change(it) } }, label = { Text(label) },
        modifier = modifier.fillMaxWidth().onFocusChanged {
            if (!it.hasFocus) { typing = false; focus = false }
        }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text),
        isError = error != null,
        trailingIcon = {
            if (options.isNotEmpty()) IconButton(onClick = { val open = !focus; manager.clearFocus(); focus = open }) {
                Icon(Icons.Outlined.ArrowDropDown, "Варианты · $label")
            }
        }
    )
    if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
    val matches = options.filter { it.searchKey().contains(value.searchKey()) && it != value }
    if (focus || (typing && value.isNotEmpty() && value !in options && matches.isNotEmpty())) {
        val list = if (focus) options else matches
        val select: @Composable (String) -> Unit = { option ->
            Text(option, Modifier.fillMaxWidth().clickable { change(option); focus = false; typing = false; manager.clearFocus() }.padding(14.dp))
        }
        if (list.size <= 4) {
            list.forEach { select(it) }
        } else LazyColumn(Modifier.fillMaxWidth().heightIn(max = 180.dp)) {
            items(list) { select(it) }
        }
    }
}

@Composable
fun VehicleForm(vm: LogVM, nav: NavHostController, id: Long) {
    val state by vm.state.collectAsState()
    val user = state.user ?: return
    val original = if (id == 0L) Car(ownerId = user.id) else state.cars.find { it.id == id } ?: return
    val context = LocalContext.current
    var failed by remember { mutableStateOf(false) }
    val catalog by produceState<VehicleCatalog?>(null) {
        try {
            value = withContext(Dispatchers.IO) {
                VehicleCatalog(context.assets.open("vehicles.tsv"),context.assets.open("variants.tsv"))
            }
        } catch (_: java.io.IOException) { failed=true }
    }
    val start = listOf(original.make, original.model, original.generation, original.year.takeIf { id != 0L }?.toString().orEmpty(),
        original.body, original.engine, original.fuel, original.gearbox, original.drive, original.plate, original.vin,
        original.nickname, original.features, original.km.takeIf { id != 0L }?.toString().orEmpty(), original.photo)
    var fields by rememberSaveable(id) { mutableStateOf<List<String>>(ArrayList(start)) }
    var ask by rememberSaveable { mutableStateOf("") }
    var check by rememberSaveable { mutableStateOf(false) }
    var extra by rememberSaveable { mutableStateOf(false) }
    val year = fields[3].toIntOrNull() ?: 0
    val km = fields[13].toIntOrNull() ?: -1
    val requesters = remember { List(14) { FocusRequester() } }
    val errors = mapOf(
        0 to "Укажите марку".takeIf { fields[0].isBlank() },
        1 to "Укажите модель".takeIf { fields[1].isBlank() },
        3 to "Проверьте год выпуска".takeUnless { year in 1886..(Year.now().value + 1) },
        13 to "Допустимый пробег от 0 до 99 999 999 км".takeIf { km !in 0..99999999 }
    )
    fun setField(i: Int, s: String) {
        if (fields[i] == s) return
        fields = ArrayList(fields).apply {
            this[i] = s
            // A year is typed one digit at a time. Never discard an existing variant while correcting it.
            if (i in 0..7 && i != 3) for (j in i+1..8) this[j] = ""
        }
    }
    val selection = remember(catalog, fields.take(9)) { catalog?.options(fields) }
    val options = selection?.choices ?: List(9) { emptyList<String>() }
    fun save() {
        val f = fields.map { it.trim() }
        val catalogId = if (fields.take(9) == start.take(9)) original.catalogId else selection?.id.orEmpty()
        vm.save(original.copy(make=f[0], model=f[1], generation=f[2], year=year, km=km,
            body=f[4], engine=f[5], fuel=f[6], gearbox=f[7], drive=f[8], plate=f[9], vin=f[10],
            nickname=f[11], features=f[12], photo=f[14], catalogId=catalogId,
            credit=if (f[14] == original.photo) original.credit else "")) { saved ->
            nav.popBackStack()
            if (id == 0L) nav.navigate("car/$saved")
        }
    }
    fun back() {
        if (!state.busy) {
            if (fields != start) ask = "Выйти без сохранения изменений?" else nav.popBackStack()
        }
    }
    BackHandler { back() }
    if (ask.isNotEmpty()) Confirm(ask, { ask = "" }) {
        val prompt = ask
        ask = ""
        when {
            prompt.startsWith("Уменьшить") -> save()
            else -> nav.popBackStack()
        }
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CarHeader(nav, if (id == 0L) "Добавить автомобиль" else "Изменить автомобиль", ::back)
        Text("Выберите вариант или введите свой. Обязательные поля отмечены звёздочкой.",
            style = MaterialTheme.typography.bodyMedium)
        if (failed) Text("Справочник недоступен. Введите данные вручную.")
        else if (catalog == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        listOf("Марка *", "Модель *", "Поколение / рестайлинг", "Год выпуска *").forEachIndexed { i, label ->
            if (i == 0 || fields[i-1].isNotBlank() || (i == 3 && fields[1].isNotBlank())) {
                Choice(label, fields[i], options[i], Modifier.focusRequester(requesters[i]), i == 3, errors[i].takeIf { check }) { setField(i, it) }
            }
        }
        Choice("Пробег, км *", fields[13], emptyList(), Modifier.focusRequester(requesters[13]), true, errors[13].takeIf { check }) { setField(13, it) }
        if (fields[1].isNotBlank()) {
            HorizontalDivider()
            Text("Модификация", style=MaterialTheme.typography.titleMedium)
            if (selection?.detailed == true && fields[3].isNotEmpty() && options[5].isEmpty())
                Text("Для этого сочетания нет двигателя в каталоге. Уточните выбор или введите данные вручную.")
            listOf("Кузов","Двигатель","Топливо","Коробка передач","Привод").forEachIndexed { index, label ->
                val i=index+4
                Choice(label,fields[i],options[i]) { setField(i,it) }
            }
        }
        TextButton(onClick = { extra = !extra }) { Text(if (extra) "Скрыть документы" else "Документы и название") }
        if (extra) {
            listOf("Госномер","VIN","Своё название","Особенности").forEachIndexed { i, name ->
                Field(name, fields[i+9]) { setField(i+9, it) }
            }
        }
        PhotoEditor(fields[14].ifBlank { null }, fields[0], fields[1]) { setField(14, it.orEmpty()) }
        if (check && errors.values.any { it != null }) Text("Проверьте обязательные поля", color = MaterialTheme.colorScheme.error)
        Primary("Сохранить") {
            check = true
            val invalid = errors.entries.firstOrNull { it.value != null }
            if (invalid != null) requesters[invalid.key].requestFocus()
            else if (!state.busy) {
                if (km < original.km) ask = "Уменьшить пробег с ${original.km} до $km км?" else save()
            }
        }
    }
}
