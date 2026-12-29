package com.posecam.app.camera

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/**
 * 工具面板：参考图调整（翻转/旋转/裁剪/锁定/模板）+ 相机设置（画幅/网格/水平仪/镜像/水印/高清合成）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraToolSheet(
    overlay: OverlayState,
    transform: RefTransform,
    templates: List<RefTemplate>,
    onTransformChange: (RefTransform) -> Unit,
    onSaveTemplate: (String) -> Unit,
    onApplyTemplate: (RefTemplate) -> Unit,
    onDeleteTemplate: (RefTemplate) -> Unit,
    alignOn: Boolean,
    onAlignOn: (Boolean) -> Unit,
    gridMode: GridMode,
    onGridMode: (GridMode) -> Unit,
    levelOn: Boolean,
    onLevelOn: (Boolean) -> Unit,
    captureAspect: CaptureAspect,
    onCaptureAspect: (CaptureAspect) -> Unit,
    mirrorFront: Boolean,
    onMirrorFront: (Boolean) -> Unit,
    watermarkOn: Boolean,
    onWatermarkOn: (Boolean) -> Unit,
    highQuality: Boolean,
    onHighQuality: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var templateName by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            SectionTitle("参考图")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolButton("水平翻转", transform.flipH) { onTransformChange(transform.toggledFlipH()) }
                ToolButton("垂直翻转", transform.flipV) { onTransformChange(transform.toggledFlipV()) }
                ToolButton("旋转90°", transform.rotationQuarters % 4 != 0) {
                    onTransformChange(transform.rotatedCw())
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ToolButton("裁剪 ${transform.crop.label}", transform.crop != RefCrop.NONE) {
                    onTransformChange(transform.nextCrop())
                }
                ToolButton("重置调整", false) { onTransformChange(RefTransform.IDENTITY) }
                FilterChip(
                    selected = overlay.locked,
                    onClick = { overlay.locked = !overlay.locked },
                    label = { Text(if (overlay.locked) "已锁定" else "锁定位置") }
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = templateName,
                    onValueChange = { templateName = it },
                    singleLine = true,
                    label = { Text("模板名称") },
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    onSaveTemplate(templateName.trim().ifBlank { "模板 ${templates.size + 1}" })
                    templateName = ""
                }) { Text("存为模板") }
            }
            templates.forEach { t ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        t.name,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { onApplyTemplate(t) }) { Text("应用") }
                    TextButton(onClick = { onDeleteTemplate(t) }) { Text("删除") }
                }
            }
            if (templates.isEmpty()) {
                Text(
                    "模板会保存参考图、翻转/裁剪、叠加位置/透明度/模式，可一键恢复同一套构图",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SectionDivider()
            SectionTitle("相机")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CaptureAspect.values().forEach { a ->
                    FilterChip(
                        selected = captureAspect == a,
                        onClick = { onCaptureAspect(a) },
                        label = { Text(a.label) }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GridMode.values().forEach { g ->
                    FilterChip(
                        selected = gridMode == g,
                        onClick = { onGridMode(g) },
                        label = { Text("网格 ${g.label}") }
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            SwitchRow("实时姿势对齐（评分 + 骨架叠加）", alignOn, onAlignOn)
            SwitchRow("水平仪", levelOn, onLevelOn)
            SwitchRow("前置镜像", mirrorFront, onMirrorFront)
            SwitchRow("成片加水印「照样相机」", watermarkOn, onWatermarkOn)
            SwitchRow("高清合成（长边 4096）", highQuality, onHighQuality)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(vertical = 6.dp)
    )
}

@Composable
private fun SectionDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outline,
        modifier = Modifier.padding(vertical = 10.dp)
    )
}

@Composable
private fun ToolButton(label: String, active: Boolean, onClick: () -> Unit) {
    if (active) {
        Button(
            onClick = onClick,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.clip(RoundedCornerShape(10.dp))
        ) { Text(label) }
    } else {
        OutlinedButton(
            onClick = onClick,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.clip(RoundedCornerShape(10.dp))
        ) { Text(label) }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
