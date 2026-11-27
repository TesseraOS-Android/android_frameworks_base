package com.android.systemui.tessera

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.systemui.theme.TesseraAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SearchAppEntry(
    val label: String,
    val packageName: String,
    val className: String,
    val icon: ImageBitmap?,
)

data class SearchSettingEntry(
    val title: String,
    val keywords: String,
    val action: String,
)

class TesseraSearchActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.BLACK
        window.navigationBarColor = android.graphics.Color.BLACK
        setContent {
            TesseraSearchScreen(
                loadApps = { loadInstalledApps(this) },
                onLaunchApp = { entry ->
                    try {
                        val launch =
                            Intent(Intent.ACTION_MAIN).apply {
                                addCategory(Intent.CATEGORY_LAUNCHER)
                                setClassName(entry.packageName, entry.className)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        startActivity(launch)
                    } catch (_: Throwable) {
                    }
                    finishAndRemoveTask()
                    overridePendingTransition(0, 0)
                },
                onLaunchSetting = { action ->
                    try {
                        val intent =
                            Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                        startActivity(intent)
                    } catch (_: Throwable) {
                        try {
                            startActivity(
                                Intent(Settings.ACTION_SETTINGS).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                            )
                        } catch (_: Throwable) {
                        }
                    }
                    finishAndRemoveTask()
                    overridePendingTransition(0, 0)
                },
                onSearchWeb = { query ->
                    try {
                        val url = "https://www.google.com/search?q=" + Uri.encode(query)
                        val intent =
                            Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        startActivity(intent)
                    } catch (_: Throwable) {
                    }
                    finishAndRemoveTask()
                    overridePendingTransition(0, 0)
                },
            )
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        finishAndRemoveTask()
        overridePendingTransition(0, 0)
    }

    override fun onStop() {
        super.onStop()
        if (!isFinishing) {
            finishAndRemoveTask()
            overridePendingTransition(0, 0)
        }
    }

    private fun loadInstalledApps(context: Context): List<SearchAppEntry> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(intent, 0)
        return resolved
            .filter { it.activityInfo.packageName != "com.tesseraos.home" }
            .map { ri ->
                val label = ri.loadLabel(pm).toString()
                val icon =
                    try {
                        drawableToBitmap(ri.loadIcon(pm), 96)?.asImageBitmap()
                    } catch (_: Throwable) {
                        null
                    }
                SearchAppEntry(
                    label = label,
                    packageName = ri.activityInfo.packageName,
                    className = ri.activityInfo.name,
                    icon = icon,
                )
            }
            .sortedBy { it.label.lowercase() }
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap? {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return drawable.bitmap
        }
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bmp
    }
}

private val BUILTIN_SETTINGS =
    listOf(
        SearchSettingEntry("Wi-Fi", "wifi internet rede sem fio", Settings.ACTION_WIFI_SETTINGS),
        SearchSettingEntry("Bluetooth", "bluetooth fone parear", Settings.ACTION_BLUETOOTH_SETTINGS),
        SearchSettingEntry("Tela e brilho", "tela brilho fonte tema", Settings.ACTION_DISPLAY_SETTINGS),
        SearchSettingEntry("Som e volume", "som volume toque audio vibracao", Settings.ACTION_SOUND_SETTINGS),
        SearchSettingEntry("Bateria", "bateria energia carga economia", Intent.ACTION_POWER_USAGE_SUMMARY),
        SearchSettingEntry("Armazenamento", "armazenamento espaco memoria arquivos", Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
        SearchSettingEntry("Aplicativos", "apps aplicativos gerenciar", Settings.ACTION_APPLICATION_SETTINGS),
        SearchSettingEntry("Rede móvel e dados", "dados moveis 5g 4g sim chip", Settings.ACTION_DATA_ROAMING_SETTINGS),
        SearchSettingEntry("Segurança", "seguranca bloqueio senha pin biometria", Settings.ACTION_SECURITY_SETTINGS),
        SearchSettingEntry("Localização", "localizacao gps mapa", Settings.ACTION_LOCATION_SOURCE_SETTINGS),
        SearchSettingEntry("Data e hora", "data hora relogio fuso", Settings.ACTION_DATE_SETTINGS),
        SearchSettingEntry("Idioma e entrada", "idioma teclado lingua", Settings.ACTION_LOCALE_SETTINGS),
        SearchSettingEntry("Acessibilidade", "acessibilidade fonte contraste", Settings.ACTION_ACCESSIBILITY_SETTINGS),
        SearchSettingEntry("Sobre o dispositivo", "sobre dispositivo versao tesseraos sistema", Settings.ACTION_DEVICE_INFO_SETTINGS),
    )

@Composable
private fun TesseraSearchScreen(
    loadApps: () -> List<SearchAppEntry>,
    onLaunchApp: (SearchAppEntry) -> Unit,
    onLaunchSetting: (String) -> Unit,
    onSearchWeb: (String) -> Unit,
) {
    val accent = TesseraAccent.color()
    var query by remember { mutableStateOf("") }
    var allApps by remember { mutableStateOf<List<SearchAppEntry>>(emptyList()) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        allApps = withContext(Dispatchers.IO) { loadApps() }
    }

    LaunchedEffect(Unit) {
        try {
            focusRequester.requestFocus()
        } catch (_: Throwable) {
        }
    }

    val trimmed = query.trim()
    val filteredApps =
        remember(trimmed, allApps) {
            if (trimmed.isEmpty()) allApps.take(8)
            else allApps.filter { it.label.contains(trimmed, ignoreCase = true) }
        }
    val filteredSettings =
        remember(trimmed) {
            if (trimmed.isEmpty()) BUILTIN_SETTINGS.take(5)
            else
                BUILTIN_SETTINGS.filter {
                    it.title.contains(trimmed, ignoreCase = true) ||
                        it.keywords.contains(trimmed, ignoreCase = true)
                }
        }

    Column(
        modifier =
            Modifier.fillMaxSize()
                .background(Color.Black)
                .windowInsetsPadding(WindowInsets.systemBars)
                .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        Text(
            text = "Pesquisar",
            color = Color.White,
            fontSize = 36.sp,
            fontWeight = FontWeight.Light,
        )

        Spacer(Modifier.height(16.dp))

        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .height(48.dp)
                    .background(Color(0xFF141414))
                    .border(2.dp, accent)
                    .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Canvas(modifier = Modifier.size(18.dp)) {
                val stroke = 2.dp.toPx()
                val r = size.minDimension * 0.34f
                val c = Offset(r + stroke, r + stroke)
                drawCircle(color = Color.White, radius = r, center = c, style = Stroke(stroke))
                drawLine(
                    color = Color.White,
                    start = Offset(c.x + r * 0.72f, c.y + r * 0.72f),
                    end = Offset(size.width - stroke, size.height - stroke),
                    strokeWidth = stroke,
                    cap = StrokeCap.Square,
                )
            }
            Spacer(Modifier.width(12.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        text = "Apps, configurações ou web",
                        color = Color(0xFF888888),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Light,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    cursorBrush = SolidColor(accent),
                    textStyle =
                        TextStyle(
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Normal,
                        ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions =
                        KeyboardActions(
                            onSearch = {
                                if (trimmed.isNotEmpty()) onSearchWeb(trimmed)
                            }
                        ),
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                )
            }
            if (query.isNotEmpty()) {
                Box(
                    modifier = Modifier.size(32.dp).clickable { query = "" },
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.size(12.dp)) {
                        val s = 2.dp.toPx()
                        drawLine(Color.White, Offset(0f, 0f), Offset(size.width, size.height), s)
                        drawLine(Color.White, Offset(size.width, 0f), Offset(0f, size.height), s)
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (trimmed.isNotEmpty()) {
                item(key = "web_search") {
                    Column {
                        Text(
                            text = "Web",
                            color = accent,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Normal,
                        )
                        Spacer(Modifier.height(8.dp))
                        Box(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .border(2.dp, Color.White)
                                    .background(Color.Black)
                                    .clickable { onSearchWeb(trimmed) }
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Text(
                                text = "Pesquisar \"$trimmed\" na web",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Light,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            if (filteredApps.isNotEmpty()) {
                item(key = "apps_header") {
                    Text(
                        text = "Aplicativos",
                        color = accent,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Normal,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                items(filteredApps, key = { "app:${it.packageName}/${it.className}" }) { app ->
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clickable { onLaunchApp(app) }
                                .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier.size(42.dp).background(accent),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (app.icon != null) {
                                Image(
                                    bitmap = app.icon,
                                    contentDescription = app.label,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = app.label,
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Light,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (filteredSettings.isNotEmpty()) {
                item(key = "settings_header") {
                    Text(
                        text = "Configurações",
                        color = accent,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Normal,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
                items(filteredSettings, key = { "set:${it.title}" }) { item ->
                    Column(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clickable { onLaunchSetting(item.action) }
                                .padding(vertical = 6.dp)
                    ) {
                        Text(
                            text = item.title,
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Light,
                        )
                    }
                }
            }
        }
    }
}
