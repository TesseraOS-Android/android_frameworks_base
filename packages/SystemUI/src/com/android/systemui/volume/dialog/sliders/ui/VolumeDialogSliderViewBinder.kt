/*
 * Copyright (C) 2024 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.systemui.volume.dialog.sliders.ui

import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.compose.theme.PlatformTheme
import com.android.systemui.haptics.slider.compose.ui.SliderHapticsViewModel
import com.android.systemui.res.R
import com.android.systemui.volume.dialog.domain.interactor.DesktopAudioTileDetailsFeatureInteractor
import com.android.systemui.volume.dialog.sliders.dagger.VolumeDialogSliderScope
import com.android.systemui.volume.dialog.sliders.ui.viewmodel.VolumeDialogOverscrollViewModel
import com.android.systemui.volume.dialog.sliders.ui.viewmodel.VolumeDialogSliderViewModel
import javax.inject.Inject
import kotlin.math.roundToInt

@VolumeDialogSliderScope
class VolumeDialogSliderViewBinder
@Inject
constructor(
    private val viewModel: VolumeDialogSliderViewModel,
    private val overscrollViewModel: VolumeDialogOverscrollViewModel,
    private val hapticsViewModelFactory: SliderHapticsViewModel.Factory,
    private val desktopAudioTileDetailsFeatureInteractor: DesktopAudioTileDetailsFeatureInteractor,
) {
    fun bind(view: View) {
        val sliderComposeView: ComposeView = view.requireViewById(R.id.volume_dialog_slider)
        sliderComposeView.setContent {
            PlatformTheme {
                VolumeDialogSlider(
                    viewModel = viewModel,
                    overscrollViewModel = overscrollViewModel,
                )
            }
        }
    }
}

@Composable
private fun VolumeDialogSlider(
    viewModel: VolumeDialogSliderViewModel,
    overscrollViewModel: VolumeDialogOverscrollViewModel,
    modifier: Modifier = Modifier,
) {
    val accent = com.android.systemui.theme.TesseraAccent.color()
    val collectedSliderStateModel by viewModel.state.collectAsStateWithLifecycle(null)
    val sliderStateModel = collectedSliderStateModel ?: return
    val minVal = sliderStateModel.valueRange.start
    val maxVal = sliderStateModel.valueRange.endInclusive
    val span = (maxVal - minVal).coerceAtLeast(1f)
    val fraction = ((sliderStateModel.value - minVal) / span).coerceIn(0f, 1f)
    var trackWidthPx by remember { mutableFloatStateOf(1f) }

    fun updateFromX(x: Float) {
        if (sliderStateModel.isDisabled) return
        val pct = (x / trackWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val newValue = (minVal + pct * span).roundToInt().toFloat().coerceIn(minVal, maxVal)
        overscrollViewModel.setSlider(value = newValue, min = minVal, max = maxVal)
        viewModel.setStreamVolume(newValue, true)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = sliderStateModel.label,
                color = Color(0xCCFFFFFF),
                fontSize = 13.sp,
                fontWeight = FontWeight.Light,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${sliderStateModel.value.roundToInt()}/${maxVal.roundToInt()}",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Light,
                maxLines = 1,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(minVal, maxVal, sliderStateModel.isDisabled) {
                    detectTapGestures { offset ->
                        updateFromX(offset.x)
                        viewModel.onSliderChangeFinished(sliderStateModel.value)
                    }
                }
                .pointerInput(minVal, maxVal, sliderStateModel.isDisabled) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            viewModel.onSliderDragStarted()
                            updateFromX(offset.x)
                        },
                        onDragEnd = {
                            viewModel.onSliderDragFinished()
                            viewModel.onSliderChangeFinished(sliderStateModel.value)
                        },
                        onDragCancel = {
                            viewModel.onSliderDragFinished()
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            updateFromX(change.position.x)
                        },
                    )
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().height(16.dp)) {
                val barHeight = 4.dp.toPx()
                val barTop = (size.height - barHeight) / 2f
                drawRect(
                    color = Color(0xFF333333),
                    topLeft = Offset(0f, barTop),
                    size = Size(size.width, barHeight),
                )
                val fillW = (size.width * fraction).coerceIn(0f, size.width)
                drawRect(
                    color = if (sliderStateModel.isDisabled) Color(0xFF555555) else accent,
                    topLeft = Offset(0f, barTop),
                    size = Size(fillW, barHeight),
                )
                val thumbW = 4.dp.toPx()
                val thumbX = (fillW - thumbW / 2f).coerceIn(0f, (size.width - thumbW).coerceAtLeast(0f))
                drawRect(
                    color = Color.White,
                    topLeft = Offset(thumbX, 0f),
                    size = Size(thumbW, size.height),
                )
            }
        }
    }
}
