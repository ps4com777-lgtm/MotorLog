package motor.log

import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.*
import java.io.File

val LocalPhotos = staticCompositionLocalOf<File> { error("Нет сеанса") }
private val rust = Color(0xFFAE4020)
private val ink = Color(0xFF1B1B1B)
private val paper = Color(0xFFF5F4F0)
private val colors = lightColorScheme(
    primary = rust, secondary = ink, tertiary = rust, background = paper,
    surface = paper, onSurface = ink, onBackground = ink, surfaceTint = Color.Transparent,
    onSurfaceVariant = Color(0xFF595650), outline = Color(0xFF807D76),
    outlineVariant = Color(0xFFD8D5CD), surfaceVariant = Color(0xFFEAE7DF),
    primaryContainer = Color(0xFFF8DED3), onPrimaryContainer = Color(0xFF77280F),
    secondaryContainer = Color(0xFFE9E6DE), onSecondaryContainer = ink,
    surfaceContainer = Color(0xFFEDEBE5), surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFE6E4DD), surfaceContainerLow = Color.White
)

class MainActivity : ComponentActivity() {
    private val vm by viewModels<LogVM>()
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = colors, shapes = Shapes(
                small = RoundedCornerShape(6.dp), medium = RoundedCornerShape(10.dp),
                large = RoundedCornerShape(12.dp), extraLarge = RoundedCornerShape(16.dp)
            )) {
                val state by vm.state.collectAsStateWithLifecycle()
                val user = state.user
                Surface(Modifier.fillMaxSize()) {
                    when {
                        state.loading -> LinearProgressIndicator(Modifier.wrapContentSize())
                        user == null -> Auth(vm, state.busy)
                        else -> key(user.id) {
                            CompositionLocalProvider(LocalPhotos provides File(filesDir, user.id.toString())) {
                                Home(vm, user)
                            }
                        }
                    }
                }
                state.error?.let { message ->
                    AlertDialog(onDismissRequest = vm::clearError, text = { Text(message) },
                        confirmButton = { TextButton(onClick = vm::clearError) { Text("Понятно") } })
                }
            }
        }
    }
}

@Composable fun Field(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(value, { if (it.length <= 4096) onChange(it) },
        Modifier.fillMaxWidth().padding(vertical = 3.dp), label = { Text(label) }, maxLines = 5)
}
@Composable fun Heading(title: String) {
    Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
}
@Composable fun Primary(label: String, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = MaterialTheme.shapes.small) {
        Text(label, style = MaterialTheme.typography.titleMedium)
    }
}
@Composable fun Confirm(text: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Подтвердить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } })
}

@Composable private fun Auth(vm: LogVM, busy: Boolean) {
    var register by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var login by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    fun switch() { register = !register; repeat = ""; password = "" }
    BackHandler(register) { switch() }
    Column(Modifier.safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(26.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Spacer(Modifier.height(32.dp))
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.mark), null, Modifier.size(44.dp), tint = Color.Unspecified)
            Text("MotorLog", Modifier.padding(start = 12.dp), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
        }
        Text("Сервисная книжка автомобиля", color = colors.onSurfaceVariant)
        Spacer(Modifier.height(22.dp))
        HorizontalDivider()
        Heading(if (register) "Регистрация" else "Вход")
        if (register) Field("Имя", name) { name = it }
        Field("Логин", login) { login = it }
        @Composable fun secret(label: String, value: String, change: (String) -> Unit) {
            OutlinedTextField(value, { if (it.length <= 256) change(it) }, Modifier.fillMaxWidth(),
                label = { Text(label) }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
        }
        secret("Пароль", password) { password = it }
        if (register) secret("Повторите пароль", repeat) { repeat = it }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Primary(if (register) "Зарегистрироваться" else "Войти") {
            if (register) vm.register(name, login, password, repeat) else vm.login(login, password)
        }
        TextButton(onClick = { switch() }, enabled = !busy) {
            Text(if (register) "Уже есть аккаунт" else "Создать аккаунт")
        }
        Text("Аккаунт и записи хранятся только на этом устройстве.", color = colors.onSurfaceVariant)
    }
}

@Composable private fun Home(vm: LogVM, user: User) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val tabs = listOf("Гараж", "Задачи", "История", "Профиль")
    val icons = listOf(Icons.Outlined.DirectionsCar, Icons.Outlined.Checklist, Icons.Outlined.History, Icons.Outlined.Person)
    val route = entry?.destination?.route
    Scaffold(Modifier.imePadding(), bottomBar = {
        if (route in tabs) NavigationBar(containerColor = Color.White) {
            tabs.forEachIndexed { index, label ->
                NavigationBarItem(route == label, {
                    if (route != label) nav.navigate(label) {
                        popUpTo(tabs.first()) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }, icon = { Icon(icons[index], null) }, label = { Text(label) },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = rust,
                        selectedTextColor = rust, indicatorColor = colors.primaryContainer))
            }
        }
    }) { padding ->
        NavHost(nav, tabs.first(), Modifier.padding(padding).consumeWindowInsets(padding)) {
            composable(tabs[0]) { Garage(vm, nav) }
            composable(tabs[1]) { Journal(vm, true) }
            composable(tabs[2]) { Journal(vm, false) }
            composable(tabs[3]) { Profile(vm, user) }
            val args = listOf(navArgument("id") { type = NavType.LongType })
            composable("car/{id}", args) { VehicleDetail(vm, nav, it.arguments!!.getLong("id")) }
            composable("edit/{id}", args) { VehicleForm(vm, nav, it.arguments!!.getLong("id")) }
        }
    }
}

@Composable private fun Profile(vm: LogVM, user: User) {
    var name by rememberSaveable(user.name) { mutableStateOf(user.name) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Heading("Профиль")
        Text("@${user.login}", color = colors.onSurfaceVariant)
        Field("Имя", name) { name = it }
        if (name != user.name) Primary("Сохранить имя") { vm.rename(name) }
        HorizontalDivider()
        Heading("Об приложении")
        Text("MotorLog 1.2 Личная сервисная книжка")
        OutlinedButton(onClick = vm::logout, modifier = Modifier.fillMaxWidth()) { Text("Выйти из аккаунта") }
    }
}
