package motor.log

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.LocalDate
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester

@Composable
private fun Sheet(title:String, close:()->Unit, body:@Composable ()->Unit) {
    Dialog(onDismissRequest=close,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement=Arrangement.spacedBy(10.dp)) {
                TextButton(onClick=close) { Text("‹  Назад") }
                Heading(title)
                body()
            }
        }
    }
}

@Composable
private fun Pick(label:String, value:String, list:List<String>, set:(String)->Unit) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick={open=true}) { Text(label + (if(value.isBlank()) "" else " · $value") + " ▾") }
    if(open) Sheet(label,{open=false}) {
        list.forEach { option ->
            TextButton(onClick={set(option); open=false}) { Text(option.ifBlank { "Не указано" }) }
        }
    }
}

@Composable
fun Journal(vm: LogVM, tasks:Boolean) {
    val state by vm.state.collectAsState()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Heading(if(tasks) "Задачи" else "История")
        if(state.cars.isEmpty()) Text("Добавьте автомобиль в гараж")
        else Records(vm,state,null,tasks)
    }
}

@Composable
fun CarJournal(vm: LogVM, car: Car) {
    val state by vm.state.collectAsState()
    var tab by rememberSaveable(car.id) { mutableIntStateOf(0) }
    var step by rememberSaveable(car.id) { mutableIntStateOf(0) }
    var operation by rememberSaveable(car.id) { mutableStateOf("") }
    val rules=state.rules.filter { it.carId==car.id }
    Box(Modifier.padding(vertical=12.dp)) {
        Primary("+ Добавить работу") { step=1 }
    }
    when(step) {
        1 -> Sheet("Добавить работу",{step=0}) {
            listOf(
                "Записать ТО" to "Замена масла, фильтров и другие регулярные работы с интервалом.",
                "Записать ремонт" to "Разовая работа, которую уже выполнили. Стоимость войдёт в расходы.",
                "Запланировать работу" to "Задача на будущее. Расходы появятся после завершения."
            ).forEachIndexed { index, (action,description) ->
                Column(Modifier.fillMaxWidth().clickable { step=index+2 }.padding(vertical=14.dp),
                    verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    Text(action,style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.primary)
                    Text(description,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider()
            }
        }
        2 -> Sheet("Выберите операцию",{step=1}) {
            val existing=rules.map { it.title.normal() }.toSet()
            if(rules.isNotEmpty()) {
                Text("Мои операции",style=MaterialTheme.typography.titleMedium)
                rules.forEach { rule ->
                    TextButton({operation=rule.title;step=5}) { Text(rule.title) }
                }
                HorizontalDivider()
            }
            Text("Новая операция",style=MaterialTheme.typography.titleMedium)
            routine.filterNot { it.normal() in existing }.forEach { name ->
                TextButton({operation=name;step=5}) { Text(name) }
            }
            OutlinedButton({operation="";step=6}) { Text("Своя операция") }
        }
        3,4 -> EditJob(vm,state,car,Job(carId=car.id,status=if(step==3) 2 else 0,category="Прочее"),
            onSaved={tab=if(step==3) 2 else 1; step=0}) { step=1 }
        5 -> {
            val rule=rules.firstOrNull { it.title==operation }
                ?: rules.firstOrNull { it.title.normal()==operation.normal() }
            val name=rule?.title ?: operation
            EditJob(vm,state,car,Job(carId=car.id,ruleId=rule?.id,service=true,status=2,category="ТО",title=name,part=name),
                onSaved={tab=0;step=0}) { step=2 }
        }
        6 -> {
            var discard by remember { mutableStateOf(false) }
            Sheet("Своя операция",{if(operation.isBlank()) step=2 else discard=true}) {
                Field("Название",operation) {operation=it}
                Button({operation=operation.trim();step=5},enabled=operation.isNotBlank()) {Text("Продолжить")}
                if(discard) Confirm("Выйти без сохранения?",{discard=false}) {step=2}
            }
        }
    }
    ScrollableTabRow(tab,edgePadding=0.dp) {
        listOf("Обслуживание","Задачи","История").forEachIndexed { index,name ->
            Tab(tab==index,{tab=index},unselectedContentColor=MaterialTheme.colorScheme.onSurfaceVariant,text={Text(name)})
        }
    }
    Column(Modifier.fillMaxWidth().padding(vertical=12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        key(tab) {
            if(tab==0) Services(vm,state,car)
            else Records(vm,state,car,tab==1)
        }
    }
}

private fun Car.caption(cars:List<Car> = emptyList()):String {
    fun Car.label()=listOf(title,year.toString(),plate).filter(String::isNotBlank).joinToString(" · ")
    val base=label()
    val duplicates=cars.filter { it.label()==base }.sortedBy { it.id }
    if(duplicates.size<2) return base
    return "$base · авто ${duplicates.indexOfFirst { it.id==id }+1}"
}

@Composable
private fun Records(vm:LogVM,state:LogState,fixed:Car?,tasks:Boolean) {
    var carId by rememberSaveable { mutableStateOf<Long?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf("") }
    var since by rememberSaveable { mutableStateOf("") }
    var until by rememberSaveable { mutableStateOf("") }
    var filters by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    val chosen=fixed ?: state.cars.find { it.id==carId }
    if(fixed==null) Pick("Автомобиль",chosen?.caption(state.cars) ?: "Все",listOf("Все")+state.cars.map { it.caption(state.cars) }) { value ->
        carId=state.cars.find { it.caption(state.cars)==value }?.id
        category=""
    }
    if(fixed==null && tasks) Primary("+ Задача") { adding=true }
    if(adding) {
        val car=chosen ?: state.cars.singleOrNull()
        if(car==null) Sheet("Выберите автомобиль",{adding=false}) {
            state.cars.forEach { c -> TextButton({carId=c.id}) { Text(c.caption(state.cars)) } }
        } else EditJob(vm,state,car,Job(carId=car.id,status=if(tasks) 0 else 2,category="Прочее")) { adding=false }
    }
    val active=state.jobs.filter { (it.status!=2)==tasks && (chosen==null || chosen.id==it.carId) }
    if(active.isEmpty()) {
        Text(if(tasks) "Нет активных задач" else "Здесь появятся выполненные работы и расходы.")
        return
    }
    Field("Поиск по работам и деталям",query) { query=it }
    TextButton({filters=!filters}) { Text(if(filters) "Свернуть фильтры" else "Фильтры  ▾  "+listOf(category,type,since,until).filter { it.isNotBlank() }.joinToString(" · ")) }
    if(filters) {
        Pick("Категория",category,listOf("")+active.map { it.category }.distinct()) {category=it}
        Pick("Тип",type,listOf("","ТО","Ремонт")) {type=it}
        if(!tasks) {
            Pick("Период","",listOf("Всё время","Текущий месяц","Текущий год")) {
                val now=LocalDate.now()
                since=when(it) {
                    "Текущий месяц" -> now.withDayOfMonth(1).format(russianDate)
                    "Текущий год" -> now.withDayOfYear(1).format(russianDate)
                    else -> ""
                }
                until=""
            }
            Field("С · дд.мм.гггг",since) {since=it}
            Field("По · дд.мм.гггг",until) {until=it}
        }
        TextButton({ category=""; type=""; since=""; until=""; query="" }) { Text("Сбросить") }
    }
    val start=runCatching { if(since.isBlank()) "" else LocalDate.parse(since,russianDate).toString() }.getOrNull()
    val end=runCatching { if(until.isBlank()) "9999-12-31" else LocalDate.parse(until,russianDate).toString() }.getOrNull()
    if(start==null || end==null || start>end) {
        Text("Проверьте даты периода",color=MaterialTheme.colorScheme.error)
        return
    }
    val result=active.filter {
        (category.isBlank() || category==it.category) && (type.isBlank() || (type=="ТО")==it.service) &&
            (tasks || it.date in start..end) && "${it.title} ${it.part} ${it.note}".normal().contains(query.normal())
    }
    if(!tasks && result.isNotEmpty()) {
        val parts=result.spent { it.materials }
        val labor=result.spent { it.labor }
        Text("Итого  "+listOfNotNull(parts,labor).reduceOrNull(Long::plus).rub(), style=MaterialTheme.typography.titleLarge)
        Text("Детали  ${parts.rub()}   ·   Работа  ${labor.rub()}")
    }
    if(result.isEmpty()) Text("Ничего не найдено")
    result.forEach { job ->
        val car=state.cars.find { it.id==job.carId } ?: return@forEach
        key(job.id) { JobRow(vm,state,car,job,fixed==null) }
    }
}

@Composable
private fun JobRow(vm:LogVM,state:LogState,car:Car,j:Job,all:Boolean=false) {
    var edit by rememberSaveable { mutableStateOf(false) }
    var finish by rememberSaveable { mutableStateOf(false) }
    val done=j.status==2
    HorizontalDivider()
    Column(Modifier.fillMaxWidth().clickable { edit=true }.padding(vertical=10.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
        if(all) Text(car.caption(state.cars),style=MaterialTheme.typography.labelMedium)
        Text(j.title,style=MaterialTheme.typography.titleMedium)
        val amount=if(done) listOfNotNull(j.materials,j.labor).reduceOrNull(Long::plus) else j.estimate
        Text(listOfNotNull(listOf("Запланировано","В процессе","Выполнено")[j.status],
            (if(done) j.date else j.planDate).displayDate(), (if(done) j.km else j.planKm)?.let { "%,d км".format(java.util.Locale("ru"),it) }).filter(String::isNotBlank).joinToString(" · "),color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(amount!=null) Text(if(done) amount.rub() else "Оценка · "+amount.rub(),style=MaterialTheme.typography.titleMedium)
        if(!done) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            if(j.status==0) OutlinedButton({vm.save(j.copy(status=1),false){}},Modifier.weight(1f)) {Text("Начать работу")}
            Button({finish=true},Modifier.weight(1f)) {Text("Завершить")}
        }
        TextButton({edit=true}) {Text("Редактировать")}
    }
    if(edit || finish) EditJob(vm,state,car,if(finish) j.copy(status=2) else j) { edit=false; finish=false }
}

private val routine=listOf("Моторное масло","Масляный фильтр","Воздушный фильтр","Салонный фильтр","Топливный фильтр","Свечи зажигания","Свечи накаливания","Охлаждающая жидкость","Тормозная жидкость","Масло МКПП","Жидкость АКПП","Масло редуктора","Ремень ГРМ","Приводной ремень","Тормозные колодки")

@Composable
private fun Services(vm:LogVM,state:LogState,car:Car) {
    val rules=state.rules.filter { it.carId==car.id }
    if(rules.isEmpty()) Text("Чтобы следить за сроками, выберите «Добавить работу» → «Записать ТО» и укажите интервал.")
    rules.sortedByDescending { it.enabled }.forEach { rule -> key(rule.id) {
        var mode by rememberSaveable { mutableIntStateOf(0) }
        var menu by remember { mutableStateOf(false) }
        val history=state.previous(rule)
        val last=history.firstOrNull()
        val due=deadline(rule,last,car.km)
        HorizontalDivider()
        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            val name=rule.title.normal()
            val symbol=when {
                "фильтр" in name -> Icons.Outlined.Air
                "масло" in name || "жидкость" in name -> Icons.Outlined.WaterDrop
                "свеч" in name -> Icons.Outlined.Bolt
                else -> Icons.Outlined.Build
            }
            Icon(symbol,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
            Text(rule.title,style=MaterialTheme.typography.titleMedium)
        }
        last?.let { Text("Последнее ТО · ${it.date.displayDate()} · ${"%,d".format(java.util.Locale("ru"),it.km)} км") }
        Text(if(rule.enabled) due.summary else "Отключено",
            color=if(rule.enabled && due.score<=1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            if(rule.enabled) {
                OutlinedButton({mode=1},Modifier.weight(1f)) {Text("Записать замену")}
            } else {
                TextButton({vm.save(rule.copy(enabled=true))},Modifier.weight(1f)) {Text("Включить")}
            }
            Box {
                IconButton({menu=true}) { Icon(Icons.Outlined.MoreVert,"Меню операции") }
                DropdownMenu(expanded=menu,onDismissRequest={menu=false}) {
                    DropdownMenuItem(text={Text("Интервал")},onClick={menu=false;mode=3})
                    DropdownMenuItem(text={Text("История замен")},onClick={menu=false;mode=4})
                    if(rule.enabled) {
                        DropdownMenuItem(text={Text("В задачи")},onClick={menu=false;mode=2})
                        DropdownMenuItem(text={Text("Отключить")},onClick={menu=false;vm.save(rule.copy(enabled=false))})
                    }
                }
            }
        }
        when(mode) {
            1,2 -> EditJob(vm,state,car,Job(carId=car.id,ruleId=rule.id,title=rule.title,category="ТО",part=rule.title,status=if(mode==1) 2 else 0)) {mode=0}
            3 -> EditRule(vm,state,rule) {mode=0}
            4 -> Sheet(rule.title,{mode=0}) {
                if(history.isEmpty()) Text("Замен пока нет")
                history.forEach { key(it.id) {JobRow(vm,state,car,it)} }
            }
        }
    }}
}

@Composable
private fun EditRule(vm:LogVM,state:LogState,r:Rule,close:()->Unit) {
    var title by rememberSaveable {mutableStateOf(r.title)}
    var km by rememberSaveable {mutableStateOf(r.km?.toString().orEmpty())}
    var months by rememberSaveable {mutableStateOf(r.months?.toString().orEmpty())}
    var enabled by rememberSaveable {mutableStateOf(r.enabled)}
    var error by rememberSaveable {mutableStateOf("")}
    var discard by remember {mutableStateOf(false)}
    val changed=title!=r.title || km!=r.km?.toString().orEmpty() ||
        months!=r.months?.toString().orEmpty() || enabled!=r.enabled
    Sheet("Регламент ТО",{if(changed) discard=true else close()}) {
        if(r.id==0L) Pick("Операция","",routine) {title=it}
        Field("Название",title) {title=it}
        Field("Интервал, км",km) {km=it}
        Field("Интервал, месяцев",months) {months=it}
        Row { Checkbox(enabled,{enabled=it}); Text("Учитывать в графике",Modifier.padding(top=12.dp)) }
        Text(state.error ?: error,color=MaterialTheme.colorScheme.error)
        Primary("Сохранить") {
            if(title.isBlank() || (km.isNotBlank() && (km.toIntOrNull() ?: 0) !in 1..10000000) ||
                (months.isNotBlank() && (months.toIntOrNull() ?: 0) !in 1..1200)) error="Укажите название и положительные интервалы или оставьте интервалы пустыми"
            else vm.save(r.copy(title=title.trim(),km=km.toIntOrNull(),months=months.toIntOrNull(),enabled=enabled)){close()}
        }
        if(discard) Confirm("Выйти без сохранения?",{discard=false},close)
    }
}

private fun Long?.priceText() = this?.toBigDecimal()?.movePointLeft(2)?.toPlainString().orEmpty()

@Composable
private fun EditJob(vm:LogVM,state:LogState,car:Car,j:Job,onSaved:(()->Unit)?=null,close:()->Unit) {
    val done=j.status==2
    val finishing=done && j.id!=0L && j.date.isEmpty()
    var title by rememberSaveable { mutableStateOf(j.title) }
    var part by rememberSaveable { mutableStateOf(j.part) }
    var position by rememberSaveable { mutableStateOf(j.position) }
    var category by rememberSaveable { mutableStateOf(j.category) }
    var brand by rememberSaveable { mutableStateOf(j.brand) }
    var viscosity by rememberSaveable { mutableStateOf(j.viscosity) }
    var volume by rememberSaveable { mutableStateOf(j.volume) }
    var note by rememberSaveable { mutableStateOf(j.note) }
    var photo by rememberSaveable { mutableStateOf(j.photo) }
    var status by rememberSaveable { mutableIntStateOf(j.status) }
    var action by rememberSaveable {mutableStateOf(j.action.ifBlank {"Замена"})}
    var date by rememberSaveable {mutableStateOf(if(done) j.date.displayDate().ifBlank {LocalDate.now().format(russianDate)} else j.planDate.displayDate())}
    var km by rememberSaveable {mutableStateOf((if(done) j.km ?: car.km else j.planKm)?.toString().orEmpty())}
    var price by rememberSaveable {mutableStateOf((if(done) j.materials else j.estimate).priceText())}
    var labor by rememberSaveable {mutableStateOf(j.labor.priceText())}
    val context=LocalContext.current
    var positioned by rememberSaveable {mutableStateOf(j.position.isNotEmpty() ||
        (j.part.isNotBlank() && !j.service && catalogParts(context).any { (p,pos) -> pos && p.title==j.part && p.category==j.category }))}
    val originalRule = state.rules.firstOrNull { it.id==j.ruleId && it.carId==car.id }
    val scheduling = done && j.service && (j.id==0L || finishing)
    var interval by rememberSaveable { mutableStateOf(originalRule?.km?.toString().orEmpty()) }
    var months by rememberSaveable { mutableStateOf(originalRule?.months?.toString().orEmpty()) }
    var prompt by rememberSaveable { mutableIntStateOf(0) }
    var pending by remember { mutableStateOf<Job?>(null) }
    val oil=part.normal().contains("масло") || part.normal().contains("жидкость акпп")
    var manualTitle by rememberSaveable {
        mutableStateOf(j.title.isNotBlank() && j.title!=workTitle(action,part,position))
    }
    fun suggest() {
        if (!manualTitle || title.isBlank()) {
            manualTitle=false
            title=workTitle(action,part,position)
        }
    }
    val current = arrayListOf(title,part,position,category,brand,viscosity,volume,note,photo,
        status.toString(),action,date,km,price,labor,interval,months)
    val initial = rememberSaveable { current }
    var errorAt by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }
    val requests = remember { mutableMapOf<String,FocusRequester>() }
    fun invalid(key:String, reason:String) {
        errorAt=key
        message=reason
        requests[key]?.requestFocus()
    }
    @Composable fun Input(key:String,label:String,value:String,keyboard:KeyboardType=KeyboardType.Text,change:(String)->Unit) {
        val requester=remember(key) { FocusRequester().also { requests[key]=it } }
        OutlinedTextField(value, {
            if(it.length<=4096) {
                if(errorAt==key) errorAt=""
                change(it)
            }
        },Modifier.fillMaxWidth().focusRequester(requester),label={Text(label)},isError=errorAt==key,
            keyboardOptions=KeyboardOptions(keyboardType=keyboard),maxLines=3)
        if(errorAt==key) Text(message,color=MaterialTheme.colorScheme.error)
    }
    fun commit(record:Job,raise:Boolean) {
        val success=onSaved ?: close
        if(scheduling) {
            val rule=originalRule ?: Rule(carId=car.id,title=part.ifBlank { record.title })
            vm.saveService(record,rule.copy(enabled=true,km=interval.toIntOrNull(),months=months.toIntOrNull()),raise,success)
        } else vm.save(record,raise){success()}
    }
    fun save() {
        if(title.isBlank()) return invalid("title","Введите название работы")
        val iso=if(!done && date.isBlank()) "" else {
            val day=runCatching {LocalDate.parse(date,russianDate)}.getOrNull()
            if(day==null || day.year !in 1886..9999) return invalid("date","Введите дату в формате дд.мм.гггг")
            if(done && day>LocalDate.now()) return invalid("date","Дата выполнения не может быть в будущем")
            day.toString()
        }
        val distance=km.toIntOrNull()
        if((done || km.isNotBlank()) && (distance ?: -1) !in 0..99999999)
            return invalid("km","Введите целый пробег от 0 до 99 999 999")
        val materials=runCatching {parsePrice(price)}.getOrElse {return invalid("price","Введите сумму в рублях, например 1250,50")}
        val work=runCatching {parsePrice(labor)}.getOrElse {return invalid("labor","Введите сумму в рублях, например 900")}
        if(scheduling && interval.isNotBlank() && (interval.toIntOrNull() ?: 0) !in 1..10000000)
            return invalid("interval","Укажите от 1 до 10 000 000 км или оставьте поле пустым")
        if(scheduling && months.isNotBlank() && (months.toIntOrNull() ?: 0) !in 1..1200)
            return invalid("months","Укажите от 1 до 1 200 месяцев или оставьте поле пустым")
        val base=j.copy(title=title.trim(),part=part,category=category.ifBlank {"Прочее"},action=if(part.isBlank()) "" else action,
            status=status,position=position,note=note)
        val record=if(done) base.copy(date=iso,km=distance,materials=materials,labor=work,brand=brand,
            viscosity=if(oil) viscosity else "",volume=if(oil) volume else "",photo=photo)
        else base.copy(planDate=iso,planKm=distance,estimate=materials)
        if(record.shouldRaise(car.km)) pending=record else commit(record,false)
    }
    val heading=when {
        finishing -> "Результат работы"
        !done -> if(j.id==0L) "Запланировать работу" else "Задача"
        j.service -> if(j.id==0L) "Записать ТО" else "Обслуживание"
        else -> if(j.id==0L) "Записать ремонт" else "Ремонт"
    }
    Sheet(heading,{if(!state.busy) { if(initial==current) close() else prompt=1 }}) {
        Text(car.caption(state.cars),color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(!j.service) {
            OutlinedButton({prompt=3}) { Text(part.ifBlank { "Выбрать деталь" }) }
            if(part.isNotBlank()) {
                Text(category)
                if(positioned) Pick("Расположение",position,listOf("","Передний правый","Передний левый","Задний правый","Задний левый","Передние","Задние","Левый","Правый","Оба","Комплект","Верхний","Нижний")) {
                    position=it; suggest()
                }
                Pick("Вид работы",action,listOf("Замена","Ремонт","Установка","Диагностика","Проверка","Обслуживание","Другое")) {
                    action=it; suggest()
                }
                TextButton({part="";position="";category="Прочее";positioned=false}) {Text("Отвязать деталь")}
            } else Field("Категория",category){category=it}
        }
        Input("title","Название работы",title){title=it;manualTitle=it.isNotBlank() && it!=workTitle(action,part,position)}
        if(!done) Pick("Статус",if(status==0) "Запланировано" else "В процессе",listOf("Запланировано","В процессе")) {status=if(it=="В процессе") 1 else 0}
        Text(if(done) "Фактические данные" else "План · необязательно",style=MaterialTheme.typography.titleMedium)
        Input("date","Дата · дд.мм.гггг",date){date=it}
        Input("km","Пробег, км",km,KeyboardType.Number){km=it}
        if(done) {
            Field(if(oil) "Марка масла" else "Бренд или артикул",brand){brand=it}
            if(oil) {
                Field("Вязкость",viscosity){viscosity=it}
                Field("Объём, л",volume){volume=it}
            }
        }
        Input("price",if(done) "Запчасти и материалы, ₽" else "Оценка, ₽",price,KeyboardType.Decimal){price=it}
        if(done) Input("labor","Работа, ₽",labor,KeyboardType.Decimal){labor=it}
        if(scheduling) {
            HorizontalDivider()
            Text("Следующее ТО",style=MaterialTheme.typography.titleMedium)
            Text("Укажите пробег между заменами или срок. Оба поля можно оставить пустыми.",
                color=MaterialTheme.colorScheme.onSurfaceVariant)
            Input("interval","Интервал, км",interval,KeyboardType.Number){interval=it}
            Input("months","Интервал, месяцев",months,KeyboardType.Number){months=it}
            if(originalRule?.enabled==false) Text("После сохранения операция вернётся в график ТО.")
        }
        Field("Заметка",note){note=it}
        if(done) PhotoEditor(photo){photo=it.orEmpty()}
        if(errorAt.isNotEmpty()) Text(message,color=MaterialTheme.colorScheme.error)
        Primary(if(finishing) "Подтвердить выполнение" else "Сохранить") {save()}
        if(j.id!=0L && !finishing) TextButton({prompt=2}) { Text("Удалить",color=MaterialTheme.colorScheme.error) }
        when(prompt) {
            1 -> Confirm("Выйти без сохранения?",{prompt=0},close)
            2 -> Confirm("Удалить запись и вложение?",{prompt=0}) {vm.delete(j,close)}
            3 -> Parts(vm,state,{prompt=0}) { p,pos ->
                part=p.title; category=p.category; positioned=pos; position=""
                suggest(); prompt=0
            }
        }
        pending?.let { row ->
            AlertDialog(onDismissRequest={pending=null}, title={Text("Обновить пробег до ${row.km} км?")},
                confirmButton={ TextButton({pending=null;commit(row,true)}){ Text("Обновить") } },
                dismissButton={TextButton({pending=null;commit(row,false)}){ Text("Только запись") }})
        }
    }
}

private fun catalogParts(context:android.content.Context) =
        context.assets.open("parts.txt").bufferedReader().useLines { lines ->
            lines.flatMap { line ->
                line.substringAfter('|').split(';').map {
                    Part(title=it.removePrefix("*"),category=line.substringBefore('|')) to it.startsWith("*")
                }
            }.toList()
        }

@Composable
private fun Parts(vm:LogVM,state:LogState,close:()->Unit,select:(Part,Boolean)->Unit) {
    val context=LocalContext.current
    val builtIn=remember { catalogParts(context) }
    var query by rememberSaveable {mutableStateOf("")}
    var group by rememberSaveable {mutableStateOf("")}
    var editing by rememberSaveable {mutableStateOf<Long?>(null)}
    val aliases=mapOf("ШРУС" to "граната","Помпа" to "водяной насос","Антифриз" to "охлаждающая жидкость тосол",
        "Стойка стабилизатора" to "косточка","Прокладка ГБЦ" to "прокладка головки блока цилиндров","Лямбда-зонд" to "датчик кислорода")
    Sheet("Детали",close) {
        Field("Поиск по названию",query){query=it}
        val groups=(state.parts.map {it.category}+builtIn.map {it.first.category}).distinct()
        Pick("Категория",group,listOf("")+groups){group=it}
        TextButton({editing=0L}) {Text("+  Своя деталь")}
        val matches=(state.parts.map {it to false}+builtIn).filter { (p,_) ->
            (group.isBlank() || p.category==group) && "${p.title} ${aliases[p.title].orEmpty()}".normal().contains(query.normal())
        }
        if(matches.isEmpty()) Text("Ничего не найдено")
        var count by rememberSaveable(query,group) {mutableIntStateOf(30)}
        matches.take(count).forEach { (p,pos) ->
            Row(Modifier.fillMaxWidth()) {
                Text(p.title,Modifier.weight(1f).clickable {select(p,pos)}.padding(vertical=14.dp))
                if(p.id!=0L) TextButton({editing=p.id}) {Text("Изменить")}
            }
            HorizontalDivider()
        }
        if(matches.size>count) TextButton({count+=30}) {Text("Показать ещё")}
        editing?.let { id ->
            val part=state.parts.firstOrNull {it.id==id} ?: Part(category=group.ifBlank {"Прочее"})
            var title by rememberSaveable {mutableStateOf(part.title)}
            var category by rememberSaveable {mutableStateOf(part.category)}
            var remove by remember {mutableStateOf(false)}
            var discard by remember {mutableStateOf(false)}
            val changed=title!=part.title || category!=part.category
            Sheet("Своя деталь",{if(changed) discard=true else editing=null}) {
                Field("Название",title){title=it}
                Field("Категория",category){category=it}
                state.error?.let {Text(it,color=MaterialTheme.colorScheme.error)}
                Primary("Сохранить") {
                    vm.save(part.copy(title=title,category=category.ifBlank {"Прочее"})){editing=null;query="";group=""}
                }
                if(id!=0L) TextButton({remove=true}) {Text("Удалить")}
                if(remove) Confirm("Удалить деталь? Работы сохранятся.",{remove=false}) {vm.delete(part){editing=null}}
                if(discard) Confirm("Выйти без сохранения?",{discard=false}){editing=null}
            }
        }
    }
}
