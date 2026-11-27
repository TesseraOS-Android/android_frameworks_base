package com.android.systemui.tessera

import android.app.ActivityManager
import android.app.ActivityTaskManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.UserHandle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.android.systemui.theme.TesseraAccent
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class TesseraTaskCard(
    val taskId: Int,
    val packageName: String,
    val label: String,
    val icon: ImageBitmap?,
    val snapshot: ImageBitmap?,
)

class TesseraRecentsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = AndroidColor.BLACK
        window.navigationBarColor = AndroidColor.BLACK
        setContent {
            TesseraTaskSwitcherScreen(
                loadTasks = { loadRecentTaskCards() },
                onSelectTask = { taskId ->
                    try {
                        ActivityTaskManager.getService().startActivityFromRecents(taskId, null)
                    } catch (_: Throwable) {
                    }
                    finish()
                    overridePendingTransition(0, 0)
                },
                onCloseTask = { taskId ->
                    try {
                        ActivityTaskManager.getService().removeTask(taskId)
                    } catch (_: Throwable) {
                    }
                },
                onCloseAll = { ids ->
                    for (id in ids) {
                        try {
                            ActivityTaskManager.getService().removeTask(id)
                        } catch (_: Throwable) {
                        }
                    }
                    finish()
                    overridePendingTransition(0, 0)
                },
                onDismiss = {
                    finish()
                    overridePendingTransition(0, 0)
                },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        recreate()
    }

    private fun loadRecentTaskCards(): List<TesseraTaskCard> {
        val service = ActivityTaskManager.getService() ?: return emptyList()
        val raw =
            try {
                service
                    .getRecentTasks(
                        24,
                        ActivityManager.RECENT_IGNORE_UNAVAILABLE,
                        UserHandle.myUserId(),
                    )
                    ?.list
                    ?: emptyList()
            } catch (_: Throwable) {
                emptyList()
            }

        val pm = packageManager
        val result = ArrayList<TesseraTaskCard>()
        val excluded = setOf("com.android.systemui", "com.tesseraos.home")

        for (info in raw) {
            val component = info.baseIntent?.component ?: info.topActivity ?: continue
            val pkg = component.packageName ?: continue
            if (pkg in excluded) continue

            val label =
                try {
                    val appInfo = pm.getApplicationInfo(pkg, 0)
                    pm.getApplicationLabel(appInfo).toString()
                } catch (_: Throwable) {
                    pkg
                }

            val iconBitmap =
                try {
                    drawableToBitmap(pm.getApplicationIcon(pkg), 72)?.asImageBitmap()
                } catch (_: Throwable) {
                    null
                }

            val snapBitmap =
                try {
                    val snapshot = service.getTaskSnapshot(info.taskId, false)
                    val buffer = snapshot?.hardwareBuffer
                    if (buffer != null) {
                        try {
                            val wrapped = Bitmap.wrapHardwareBuffer(buffer, snapshot.colorSpace)
                            val copy = wrapped?.copy(Bitmap.Config.ARGB_8888, false)
                            wrapped?.recycle()
                            copy?.asImageBitmap()
                        } finally {
                            buffer.close()
                        }
                    } else {
                        null
                    }
                } catch (_: Throwable) {
                    null
                }

            result.add(
                TesseraTaskCard(
                    taskId = info.taskId,
                    packageName = pkg,
                    label = label,
                    icon = iconBitmap,
                    snapshot = snapBitmap,
                )
            )
        }
        return result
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

@Composable
private fun TesseraTaskSwitcherScreen(
    loadTasks: () -> List<TesseraTaskCard>,
    onSelectTask: (Int) -> Unit,
    onCloseTask: (Int) -> Unit,
    onCloseAll: (List<Int>) -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = TesseraAccent.color()
    val tasks = remember { mutableStateListOf<TesseraTaskCard>() }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val fetched = withContext(Dispatchers.IO) { loadTasks() }
        tasks.clear()
        tasks.addAll(fetched)
        loaded = true
    }

    Column(
        modifier =
            Modifier.fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
                .clickable(onClick = onDismiss)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "aplicativos abertos",
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.Light,
            )
            if (tasks.isNotEmpty()) {
                Box(
                    modifier =
                        Modifier.border(1.5.dp, Color.White)
                            .background(Color.Black)
                            .clickable { onCloseAll(tasks.map { it.taskId }) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "fechar tudo",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Normal,
                    )
                }
            }
        }

        Box(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            if (loaded && tasks.isEmpty()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 32.dp),
                ) {
                    Text(
                        text = "nenhum aplicativo aberto",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Light,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "mantenha voltar pressionado para alternar entre apps",
                        color = Color(0xFF999999),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Light,
                    )
                }
            } else {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 36.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items(items = tasks, key = { it.taskId }) { task ->
                        WP81TaskCardItem(
                            task = task,
                            accent = accent,
                            onSelect = { onSelectTask(task.taskId) },
                            onClose = {
                                onCloseTask(task.taskId)
                                tasks.removeAll { it.taskId == task.taskId }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WP81TaskCardItem(
    task: TesseraTaskCard,
    accent: Color,
    onSelect: () -> Unit,
    onClose: () -> Unit,
) {
    var dragOffsetY by remember(task.taskId) { mutableFloatStateOf(0f) }

    Column(
        modifier =
            Modifier.width(236.dp)
                .offset { IntOffset(0, dragOffsetY.roundToInt()) }
                .draggable(
                    orientation = Orientation.Vertical,
                    state =
                        rememberDraggableState { delta ->
                            dragOffsetY = (dragOffsetY + delta).coerceAtLeast(0f)
                        },
                    onDragStopped = {
                        if (dragOffsetY > 150f) {
                            onClose()
                        } else {
                            dragOffsetY = 0f
                        }
                    },
                )
    ) {
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .height(440.dp)
                    .background(Color(0xFF101010))
                    .border(1.dp, Color(0xFF333333))
                    .clickable(onClick = onSelect)
        ) {
            if (task.snapshot != null) {
                Image(
                    bitmap = task.snapshot,
                    contentDescription = task.label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (task.icon != null) {
                Box(
                    modifier = Modifier.fillMaxSize().background(Color(0xFF0D0D0D)),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = task.icon,
                        contentDescription = task.label,
                        modifier = Modifier.size(64.dp),
                    )
                }
            }

            Box(
                modifier =
                    Modifier.align(Alignment.TopEnd)
                        .size(36.dp)
                        .background(Color(0xDD000000))
                        .border(1.5.dp, Color.White)
                        .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(14.dp)) {
                    drawLine(
                        color = Color.White,
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height),
                        strokeWidth = 3.5f,
                        cap = StrokeCap.Square,
                    )
                    drawLine(
                        color = Color.White,
                        start = Offset(size.width, 0f),
                        end = Offset(0f, size.height),
                        strokeWidth = 3.5f,
                        cap = StrokeCap.Square,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clickable(onClick = onSelect),
        ) {
            Box(
                modifier = Modifier.size(28.dp).background(accent),
                contentAlignment = Alignment.Center,
            ) {
                if (task.icon != null) {
                    Image(
                        bitmap = task.icon,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = task.label,
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.Light,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
