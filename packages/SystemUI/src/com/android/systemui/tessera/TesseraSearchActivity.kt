package com.android.systemui.tessera

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.core.view.WindowCompat
import com.android.systemui.theme.TesseraAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class SearchableApp(
    val packageName: String,
    val activityName: String,
    val label: String,
    val icon: ImageBitmap?,
)

private data class SearchableSetting(
    val title: String,
    val keywords: String,
    val action: String,
)

class TesseraSearchActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = AndroidColor.BLACK
        window.navigationBarColor = AndroidColor.BLACK
        setContent {
            TesseraGlobalSearchScreen(
                loadApps = { loadInstalledApps() },
                onLaunchApp = { app ->
                    try {
                        val intent =
                            Intent(Intent.ACTION_MAIN).apply {
                                addCategory(Intent.CATEGORY_LAUNCHER)
                                setClassName(app.packageName, app.activityName)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        startActivity(intent)
                        finish()
                        overridePendingTransition(0, 0)
                    } catch (_: Throwable) {
                    }
                },
                onLaunchSetting = { action ->
                    try {
                        val intent =
                            Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                        startActivity(intent)
                        finish()
                        overridePendingTransition(0, 0)
                    } catch (_: Throwable) {
                    }
                },
                onSearchWeb = { query ->
                    val trimmed = query.trim()
                    if (trimmed.isNotEmpty()) {
                        try {
                            val webIntent =
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse(
                                        "https://www.google.com/search?q=" + Uri.encode(trimmed)
                                    ),
                                )
                                    .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                            startActivity(webIntent)
                            finish()
                            overridePendingTransition(0, 0)
                        } catch (_: Throwable) {
                        }
                    }
                },
            )
        }
    }

    private fun loadInstalledApps(): List<SearchableApp> {
        val pm = packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(mainIntent, 0)
        return resolved
            .mapNotNull { ri ->
                val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
                val cls = ri.activityInfo?.name ?: return@mapNotNull null
                if (pkg == "com.tesseraos.home") return@mapNotNull null
                val label = ri.loadLabel(pm)?.toString() ?: pkg
                val icon =
                    try {
                        drawableToBitmap(ri.loadIcon(pm), 72)?.asImageBitmap()
                    } catch (_: Throwable) {
                        null
                    }
                SearchableApp(pkg, cls, label, icon)
            }
            .sortedBy { it.label.lowercase() }
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap? {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return drawable.bitmap
        }
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        return bitmap
    }
}

private val METRO_SETTINGS_ENTRIES =
    listOf(
        SearchableSetting("Wi-Fi", "wifi rede internet sem fio wireless", Settings.ACTION_WIFI_SETTINGS),
        SearchableSetting("Bluetooth", "bluetooth parear fone audio", Settings.ACTION_BLUETOOTH_SETTINGS),
        SearchableSetting("Tela e brilho", "tela display brilho fonte tema escuro 120hz", Settings.ACTION_DISPLAY_SETTINGS),
        SearchableSetting("Som e volume", "som audio volume toque vibracao alarme", Settings.ACTION_SOUND_SETTINGS),
        SearchableSetting("Bateria", "bateria carga energia economia", Intent.ACTION_POWER_USAGE_SUMMARY),
        SearchableSetting("Armazenamento", "armazenamento espaco memoria arquivos", Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
        SearchableSetting("Aplicativos", "apps aplicativos gerenciar desinstalar", Settings.ACTION_APPLICATION_SETTINGS),
        SearchableSetting("Rede mÃ³vel e dados", "rede movel 5g 4g dados sim chip", Settings.ACTION_NETWORK_OPERATOR_SETTINGS),
        SearchableSetting("NotificaÃ§Ãµes", "notificacoes alertas silencioso", Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS),
        SearchableSetting("SeguranÃ§a e bloqueio", "seguranca senha pin digital bloqueio", Settings.ACTION_SECURITY_SETTINGS),
        SearchableSetting("LocalizaÃ§Ã£o", "gps localizacao mapa", Settings.ACTION_LOCATION_SOURCE_SETTINGS),
        SearchableSetting("Data e hora", "data hora relogio fuso", Settings.ACTION_DATE_SETTINGS),
        SearchableSetting("Idioma e teclado", "idioma teclado lingua portugues", Settings.ACTION_LOCALE_SETTINGS),
        SearchableSetting("Acessibilidade", "acessibilidade fonte contraste", Settings.ACTION_ACCESSIBILITY_SETTINGS),
        SearchableSetting("Sobre o dispositivo", "sobre telefone versao tesseraos modelo sistema", Settings.ACTION_DEVICE_INFO_SETTINGS),
        SearchableSetting("ConfiguraÃ§Ãµes", "configuracoes sistema ajustes", Settings.ACTION_SETTINGS),
    )

@Composable
private fun TesseraGlobalSearchScreen(
    loadApps: () -> List<SearchableApp>,
    onLaunchApp: (SearchableApp) -> Unit,
    onLaunchSetting: (String) -> Unit,
    onSearchWeb: (String) -> Unit,
) {
    val accent = TesseraAccent.color()
    var query by remember { mutableStateOf("") }
    var apps by remember { mutableStateOf<List<SearchableApp>>(emptyList()) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        apps = withContext(Dispatchers.IO) { loadApps() }
    }

    val normalized = query.trim().lowercase()
    val filteredApps =
        remember(apps, normalized) {
            if (normalized.isEmpty()) {
                apps.take(8)
            } else {
                apps.filter { it.label.lowercase().contains(normalized) }.take(12)
            }
        }
    val filteredSettings =
        remember(normalized) {
            if (normalized.isEmpty()) {
                METRO_SETTINGS_ENTRIES.take(5)
            } else {
                METRO_SETTINGS_ENTRIES.filter {
                    it.title.lowercase().contains(normalized) ||
                        it.keywords.contains(normalized)
                }
            }
        }

    Column(
        modifier =
            Modifier.fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
    ) {
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "pesquisa",
            color = Color.White,
            fontSize = 36.sp,
            fontWeight = FontWeight.Light,
        )
        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .height(50.dp)
                    .background(Color(0xFF0A0A0A))
                    .border(2.dp, accent)
                    .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        text = "buscar apps, configuraÃ§Ãµes ou na web",
                        color = Color(0xFF777777),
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
                    keyboardActions = KeyboardActions(onSearch = { onSearchWeb(query) }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                )
            }

            if (query.isNotEmpty()) {
                Box(
                    modifier = Modifier.size(32.dp).clickable { query = "" },
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.size(12.dp)) {
                        drawLine(
                            color = Color.White,
                            start = Offset(0f, 0f),
                            end = Offset(size.width, size.height),
                            strokeWidth = 3f,
                            cap = StrokeCap.Square,
                        )
                        drawLine(
                            color = Color.White,
                            start = Offset(size.width, 0f),
                            end = Offset(0f, size.height),
                            strokeWidth = 3f,
                            cap = StrokeCap.Square,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (normalized.isNotEmpty()) {
                item(key = "web_search") {
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .background(accent)
                                .clickable { onSearchWeb(query) }
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Canvas(modifier = Modifier.size(20.dp)) {
                            val r = size.minDimension * 0.34f
                            val cx = size.width * 0.42f
                            val cy = size.height * 0.42f
                            drawCircle(
                                color = Color.White,
                                radius = r,
                                center = Offset(cx, cy),
                                style = Stroke(width = 3.5f),
                            )
                            drawLine(
                                color = Color.White,
                                start = Offset(cx + r * 0.72f, cy + r * 0.72f),
                                end = Offset(size.width * 0.92f, size.height * 0.92f),
                                strokeWidth = 3.5f,
                                cap = StrokeCap.Square,
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(
                            text = "pesquisar \"${query.trim()}\" na web",
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (filteredApps.isNotEmpty()) {
                item(key = "header_apps") {
                    Text(
                        text = "APLICATIVOS",
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                    )
                }
                items(
                    items = filteredApps,
                    key = { "app_${it.packageName}_${it.activityName}" },
                ) { app ->
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clickable { onLaunchApp(app) }
                                .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier.size(40.dp).background(accent),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (app.icon != null) {
                                Image(
                                    bitmap = app.icon,
                                    contentDescription = app.label,
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(
                            text = app.label,
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Light,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (filteredSettings.isNotEmpty()) {
                item(key = "header_settings") {
                    Text(
                        text = "CONFIGURAÃ‡Ã•ES",
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                    )
                }
                items(items = filteredSettings, key = { "set_${it.title}" }) { item ->
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .border(1.dp, Color(0xFF222222))
                                .background(Color(0xFF0A0A0A))
                                .clickable { onLaunchSetting(item.action) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = item.title,
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Light,
                        )
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
