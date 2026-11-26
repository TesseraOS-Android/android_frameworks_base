/*
 * Copyright (C) 2022 The Android Open Source Project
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

package com.android.settingslib.spa.widget.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.android.settingslib.spa.framework.compose.contentDescription
import com.android.settingslib.spa.framework.util.wrapOnSwitchWithLog

@Composable
internal fun SettingsSwitch(
    checked: Boolean?,
    changeable: () -> Boolean,
    contentDescription: String? = null,
    onCheckedChange: ((newChecked: Boolean) -> Unit)? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val isChecked = checked == true
    val isEnabled = checked != null && changeable()
    val wrapped = wrapOnSwitchWithLog(onCheckedChange)
    val thumbOffset by animateDpAsState(
        targetValue = if (isChecked) 42.dp else 0.dp,
        animationSpec = tween(durationMillis = 120),
        label = "wp81SwitchThumb",
    )
    val trackFill = if (isChecked) MaterialTheme.colorScheme.primary else Color.Black

    Box(
        modifier = Modifier
            .contentDescription(contentDescription)
            .alpha(if (isEnabled) 1f else 0.38f)
            .width(58.dp)
            .height(24.dp)
            .then(
                if (isEnabled && wrapped != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Switch,
                    ) {
                        wrapped(!isChecked)
                    }
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .width(58.dp)
                .height(24.dp)
                .border(2.dp, Color.White)
                .padding(3.dp)
                .background(trackFill)
        )
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(16.dp)
                .fillMaxHeight()
                .background(Color.White)
        )
    }
}
