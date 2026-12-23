package motor.log

import android.graphics.Bitmap
import android.net.Uri
import android.text.Html
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.File
import java.net.URL
import java.util.UUID
import javax.net.ssl.HttpsURLConnection

private data class Suggestion(val url:String, val credit:String)
private fun examples(make:String, model:String): List<Suggestion> = when ("${make.trim()} ${model.trim()}".lowercase()) {
    "ford mondeo" -> listOf(Suggestion("file:///android_asset/mondeo.jpg",
        "Ford Mondeo Mk III · рестайлинг · Ranger · Public domain · https://commons.wikimedia.org/wiki/File:Ford.mondeo.mk3-black.front-by.ranger.jpg"))
    "lada vesta", "лада веста" -> listOf(Suggestion("file:///android_asset/vesta.jpg",
        "LADA Vesta 2020 · седан · Throwawayacc222 · CC0 · https://commons.wikimedia.org/wiki/File:2020_Lada_Vesta_red_front.jpg"))
    else -> emptyList()
}

private fun search(make:String, model:String): List<Suggestion> {
    val query = Uri.encode("filetype:bitmap ${make.take(60)} ${model.take(80)}")
    val endpoint = "https://commons.wikimedia.org/w/api.php?action=query&format=json&generator=search&gsrnamespace=6&gsrlimit=6&gsrsearch=$query&prop=imageinfo&iiprop=url%7Cextmetadata&iiurlwidth=800"
    val http = URL(endpoint).openConnection() as HttpsURLConnection
    http.connectTimeout = 7000
    http.readTimeout = 9000
    http.setRequestProperty("User-Agent", "MotorLog/1.0 (Android vehicle journal; Wikimedia Commons picker)")
    val pages = try {
        http.inputStream.bufferedReader().use {
            JSONObject(it.readText()).optJSONObject("query")?.optJSONObject("pages")
        }
    } finally { http.disconnect() } ?: return emptyList()
    return pages.keys().asSequence().mapNotNull { key ->
        val info = pages.getJSONObject(key).optJSONArray("imageinfo")?.optJSONObject(0) ?: return@mapNotNull null
        val meta = info.optJSONObject("extmetadata") ?: return@mapNotNull null
        fun field(name:String) = Html.fromHtml(meta.optJSONObject(name)?.optString("value").orEmpty(), 0).toString().trim()
        val license = field("LicenseShortName")
        val author = field("Artist")
        val url = info.optString("thumburl")
        if (license !in listOf("CC0","Public domain") || author.isBlank() ||
            !url.startsWith("https://upload.wikimedia.org/")) return@mapNotNull null
        Suggestion(url,"$author · $license · ${info.optString("descriptionurl")}")
    }.take(3).toList()
}

@Composable fun Photo(path:String?, height:Dp) {
    val dir = LocalPhotos.current
    val file = remember(path,dir) { path?.takeIf { it.isNotBlank() }?.let { File(dir,it) } }
    var large by remember(path) { mutableStateOf(false) }
    var credit by remember(file) { mutableStateOf("") }
    LaunchedEffect(file) {
        if (file != null) credit = withContext(Dispatchers.IO) {
            runCatching { File(dir,file.name+".txt").readText() }.getOrDefault("")
        }
    }
    Box(Modifier.fillMaxWidth().height(height).clip(MaterialTheme.shapes.medium)
        .background(MaterialTheme.colorScheme.surfaceVariant).clickable(enabled = file != null) { large = true },
        contentAlignment = Alignment.Center) {
        Icon(Icons.Outlined.DirectionsCar, "Нет фотографии", Modifier.size(56.dp), tint = MaterialTheme.colorScheme.outline)
        if (file != null) AsyncImage(file,"Открыть фотографию",Modifier.fillMaxSize(),contentScale = ContentScale.Crop)
    }

    if (large) Dialog({large=false}) {
        Surface(shape=MaterialTheme.shapes.medium) {
            Column {
                AsyncImage(file,"Фотография",Modifier.fillMaxWidth().heightIn(max=360.dp).clickable { large=false })
                if (credit.isNotEmpty()) SelectionContainer { Text(credit,Modifier.padding(14.dp),style=MaterialTheme.typography.bodySmall) }
                TextButton({large=false}) { Text("Закрыть") }
            }
        }
    }
}

@Composable fun PhotoEditor(path:String?,onChange:(String?)->Unit) =
    PhotoEditor(path,"","",onChange)

@Composable fun PhotoEditor(path:String?,make:String,model:String,onChange:(String?)->Unit) {
    val ctx = LocalContext.current
    val dir = LocalPhotos.current
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var shot by rememberSaveable { mutableStateOf("") }
    val cameraDir = File(ctx.cacheDir,"camera")
    val changed by rememberUpdatedState(onChange)
    fun storeImage(data:Any,credit:String="") {
        if (loading) return
        loading=true
        error=""
        scope.launch {
            try {
                val name = withContext(Dispatchers.IO) {
                    dir.mkdirs()
                    val file = File(dir,"${UUID.randomUUID()}.jpg")
                    val request = ImageRequest.Builder(ctx).data(data).size(1920).allowHardware(false)
                        .setHeader("User-Agent","MotorLog/1.0 (Android vehicle journal)").build()
                    val bmp = checkNotNull(ctx.imageLoader.execute(request).drawable).toBitmap()
                    file.outputStream().use { check(bmp.compress(Bitmap.CompressFormat.JPEG,90,it)) }
                    if (credit.isNotEmpty()) File(dir,file.name+".txt").writeText(credit)
                    file.name
                }
                changed(name)
            } catch (e:CancellationException) { throw e }
            catch (_:Exception) { error="Не удалось сохранить снимок. Попробуйте другой файл." }
            finally {
                loading=false
                if (data is File) data.delete()
            }
        }
    }
    val pick = rememberLauncherForActivityResult(PickVisualMedia()) { if(it!=null) storeImage(it) }
    val camera = rememberLauncherForActivityResult(TakePicture()) { ok ->
        if (shot.isNotEmpty()) {
            val file = File(cameraDir,shot)
            if (ok) storeImage(file) else file.delete()
        }
    }
    if (!path.isNullOrBlank()) {
        Photo(path,160.dp)
        TextButton({changed(null)},enabled=!loading) { Text("Удалить фото") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton({
            runCatching { pick.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }
                .onFailure { error="Выбор фото недоступен" }
        },enabled=!loading) { Text("Галерея") }
        OutlinedButton({
            runCatching {
                cameraDir.mkdirs()
                shot="${UUID.randomUUID()}.jpg"
                camera.launch(FileProvider.getUriForFile(ctx,"motor.log.files",File(cameraDir,shot)))
            }.onFailure { error="Камера недоступна" }
        },enabled=!loading) { Text("Камера") }
    }
    if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (error.isNotEmpty()) Text(error,color=MaterialTheme.colorScheme.error)
    if (path.isNullOrBlank() && make.isNotBlank() && model.isNotBlank()) {
        var attempt by remember(make,model) { mutableIntStateOf(0) }
        var results by remember(make,model) { mutableStateOf(examples(make,model)) }
        var status by remember(make,model) { mutableStateOf("") }
        LaunchedEffect(make,model,attempt) {
            if (results.isNotEmpty() && attempt==0) return@LaunchedEffect
            delay(1000)
            status="Ищем фото на Wikimedia Commons…"
            try {
                results = examples(make,model) + withContext(Dispatchers.IO) { search(make,model) }
                status=if(results.isEmpty()) "Свободных снимков не найдено" else ""
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) { status="Поиск недоступен. Проверьте подключение." }
        }
        if(status.isNotEmpty()) Text(status)
        if(results.isNotEmpty()) Text("Проверьте поколение и кузов перед выбором")
        results.forEach { item ->
            AsyncImage(item.url,"Вариант фотографии",Modifier.fillMaxWidth().height(150.dp))
            Text(item.credit,style=MaterialTheme.typography.bodySmall)
            TextButton({storeImage(item.url,item.credit)},enabled=!loading) { Text("Выбрать снимок") }
        }
        TextButton({attempt++}) { Text("Повторить поиск") }
    }
}
