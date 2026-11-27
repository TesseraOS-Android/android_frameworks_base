package com.android.systemui.tessera

import android.app.ActivityManager
import android.app.ActivityTaskManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.UserHandle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.systemui.theme.TesseraAccent
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class RecentTaskCardModel(
    val taskId: Int,
    val packageName: String,
    val title: String,
    val icon: ImageBitmap?,
    val snapshot: ImageBitmap?,
)

class TesseraRecentsActivity : ComponentActivity() {

    private var refreshCounter = mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.BLACK
        window.navigationBarColor = android.graphics.Color.BLACK
        setContent {
            val tick by refreshCounter
            TesseraRecentsScreen(
                refreshKey = tick,
                loadTasks = { loadRecentTasks(this) },
                onSelectTask = { taskId ->
                    try {
                        ActivityTaskManager.getService().startActivityFromRecents(taskId, null)
                    } catch (_: Throwable) {
                    }
                    finishAndRemoveTask()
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
                    finishAndRemoveTask()
                    overridePendingTransition(0, 0)
                },
                onDismiss = {
                    finishAndRemoveTask()
                    overridePendingTransition(0, 0)
                },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        refreshCounter.value += 1
    }

    override fun onResume() {
        super.onResume()
        refreshCounter.value += 1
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

    private fun loadRecentTasks(context: Context): List<RecentTaskCardModel> {
        val pm = context.packageManager
        val result = mutableListOf<RecentTaskCardModel>()
        val rawTasks: List<ActivityManager.RecentTaskInfo> =
            try {
                ActivityTaskManager.getService()
                    .getRecentTasks(24, ActivityManager.RECENT_IGNORE_UNAVAILABLE, UserHandle.myUserId())
                    ?.list
                    .orEmpty()
            } catch (_: Throwable) {
                emptyList()
            }
        val excluded = setOf("com.android.systemui", "com.tesseraos.home")
        for (info in rawTasks) {
            val taskId = info.taskId
            if (taskId < 0) continue
            val component = info.topActivity ?: info.baseActivity ?: info.baseIntent?.component
            val pkg = component?.packageName ?: continue
            if (pkg in excluded) continue
            val appInfo =
                try {
                    pm.getApplicationInfo(pkg, 0)
                } catch (_: Throwable) {
                    null
                }
            val title =
                info.taskDescription?.label?.takeIf { it.isNotBlank() }
                    ?: appInfo?.let { pm.getApplicationLabel(it).toString() }
                    ?: pkg
            val iconBitmap =
                try {
                    appInfo?.let { drawableToBitmap(pm.getApplicationIcon(it), 96)?.asImageBitmap() }
                } catch (_: Throwable) {
                    null
                }
            val snapBitmap =
                try {
                    val snap = ActivityTaskManager.getService().getTaskSnapshot(taskId, false)
                    val buffer = snap?.hardwareBuffer
                    if (buffer != null) {
                        val wrapped = Bitmap.wrapHardwareBuffer(buffer, snap.colorSpace)
                        val sw = wrapped?.copy(Bitmap.Config.ARGB_8888, false)
                        wrapped?.recycle()
                        buffer.close()
                        sw?.asImageBitmap()
                    } else {
                        null
                    }
                } catch (_: Throwable) {
                    null
                }
            result.add(
                RecentTaskCardModel(
                    taskId = taskId,
                    packageName = pkg,
                    title = title,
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
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bmp
    }
}

@Composable
private fun TesseraRecentsScreen(
    refreshKey: Int,
    loadTasks: () -> List<RecentTaskCardModel>,
    onSelectTask: (Int) -> Unit,
    onCloseTask: (Int) -> Unit,
    onCloseAll: (List<Int>) -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = TesseraAccent.color()
    var tasks by remember { mutableStateOf<List<RecentTaskCardModel>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    val enterScale = remember { Animatable(1.06f) }
    val enterAlpha = remember { Animatable(0f) }

    LaunchedEffect(refreshKey) {
        launch { enterScale.animateTo(1f, tween(180, easing = FastOutSlowInEasing)) }
        launch { enterAlpha.animateTo(1f, tween(140)) }
        val items = withContext(Dispatchers.IO) { loadTasks() }
        tasks = items
        loaded = true
    }

    Column(
        modifier =
            Modifier.fillMaxSize()
                .background(Color.Black)
                .windowInsetsPadding(WindowInsets.systemBars)
                .graphicsLayer {
                    scaleX = enterScale.value
                    scaleY = enterScale.value
                    alpha = enterAlpha.value
                }
                .padding(top = 12.dp, bottom = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Aplicativos abertos",
                color = Color(0xCCFFFFFF),
                fontSize = 22.sp,
                fontWeight = FontWeight.Light,
            )
            if (tasks.size > 1) {
                Box(
                    modifier =
                        Modifier.border(2.dp, Color.White)
                            .background(Color.Black)
                            .clickable { onCloseAll(tasks.map { it.taskId }) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Fechar tudo",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Normal,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        if (loaded && tasks.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().clickable { onDismiss() },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Nenhum aplicativo aberto",
                    color = Color(0xFF999999),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Light,
                )
            }
        } else {
            LazyRow(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 28.dp, end = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                itemsIndexed(tasks, key = { _, item -> item.taskId }) { index, item ->
                    RecentTaskCard(
                        item = item,
                        accent = accent,
                        isPrimary = index == 0,
                        onSelect = { onSelectTask(item.taskId) },
                        onRemove = {
                            onCloseTask(item.taskId)
                            tasks = tasks.filterNot { it.taskId == item.taskId }
                            if (tasks.isEmpty()) onDismiss()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentTaskCard(
    item: RecentTaskCardModel,
    accent: Color,
    isPrimary: Boolean,
    onSelect: () -> Unit,
    onRemove: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val dragOffsetY = remember(item.taskId) { Animatable(0f) }
    val alpha = (1f - (dragOffsetY.value / 420f)).coerceIn(0.15f, 1f)

    Column(
        modifier =
            Modifier.width(276.dp)
                .offset { IntOffset(0, dragOffsetY.value.roundToInt()) }
                .alpha(alpha)
                .pointerInput(item.taskId) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (dragOffsetY.value > 180f) {
                                    dragOffsetY.animateTo(900f, tween(160))
                                    onRemove()
                                } else {
                                    dragOffsetY.animateTo(0f, tween(160))
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch { dragOffsetY.animateTo(0f, tween(160)) }
                        },
                        onVerticalDrag = { _, dragAmount ->
                            scope.launch {
                                val next = (dragOffsetY.value + dragAmount).coerceAtLeast(0f)
                                dragOffsetY.snapTo(next)
                            }
                        },
                    )
                }
    ) {
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .height(498.dp)
                    .background(Color(0xFF0E0E0E))
                    .border(if (isPrimary) 2.dp else 1.dp, if (isPrimary) accent else Color(0xFF333333))
                    .clickable { onSelect() }
        ) {
            if (item.snapshot != null) {
                Image(
                    bitmap = item.snapshot,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (item.icon != null) {
                Box(
                    modifier = Modifier.fillMaxSize().background(Color(0xFF0E0E0E)),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = item.icon,
                        contentDescription = item.title,
                        modifier = Modifier.size(72.dp),
                    )
                }
            }

            Box(
                modifier =
                    Modifier.align(Alignment.TopEnd)
                        .size(36.dp)
                        .background(Color.Black)
                        .border(2.dp, Color.White)
                        .clickable { onRemove() },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(13.dp)) {
                    val stroke = 2.dp.toPx()
                    drawLine(
                        color = Color.White,
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height),
                        strokeWidth = stroke,
                        cap = StrokeCap.Square,
                    )
                    drawLine(
                        color = Color.White,
                        start = Offset(size.width, 0f),
                        end = Offset(0f, size.height),
                        strokeWidth = stroke,
                        cap = StrokeCap.Square,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clickable { onSelect() },
        ) {
            if (item.icon != null) {
                Box(
                    modifier = Modifier.size(30.dp).background(accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = item.icon,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text = item.title,
                color = Color.White,
                fontSize = 21.sp,
                fontWeight = FontWeight.Light,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
