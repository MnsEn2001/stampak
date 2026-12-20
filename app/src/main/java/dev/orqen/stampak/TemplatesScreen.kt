package dev.orqen.stampak

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun TemplatesScreen(
    settings: AppSettings,
    templates: List<StampTemplate>,
    sampleModel: StampModel,
    onTemplatesChanged: () -> Unit,
    onSettingsChanged: (AppSettings) -> Unit
) {
    val context = LocalContext.current
    val isThai = settings.language == AppLanguage.TH
    val previewModel = remember(sampleModel, settings.language) {
        StampFormat.refreshTimestamp(sampleModel, settings.language)
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        StampakSectionLabel(if (isThai) "คลังเทมเพลต" else "TEMPLATE LIBRARY")
                        Text(
                            text = if (isThai) {
                                "เลือกสไตล์ที่ชอบเป็นค่าเริ่มต้นสำหรับภาพใหม่ทุกภาพ"
                            } else {
                                "Pick a style as the default for every new photo"
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    StampakPill(
                        text = if (isThai) "${templates.size} สไตล์" else "${templates.size} styles"
                    )
                }
                Button(
                    onClick = {
                        val nextNumber = templates.count { !it.builtIn } + 1
                        val saved = AppPreferences.saveCustomTemplate(
                            context,
                            StampTemplate(
                                id = "",
                                nameTh = "เทมเพลตของฉัน $nextNumber",
                                nameEn = "My template $nextNumber",
                                builtIn = false,
                                visuals = previewModel
                            )
                        )
                        onTemplatesChanged()
                        onSettingsChanged(settings.copy(defaultTemplateId = saved.id))
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    )
                ) {
                    Text(
                        text = if (isThai) "บันทึกสไตล์นี้เป็นเทมเพลต" else "Save this style as a template",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        items(templates, key = { it.id }) { template ->
            val isDefault = template.id == settings.defaultTemplateId
            val cardShape = RoundedCornerShape(20.dp)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(
                        width = if (isDefault) 1.5.dp else 1.dp,
                        color = if (isDefault) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant,
                        shape = cardShape
                    )
                    .padding(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = template.name(settings.language),
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                template.builtIn && isThai -> "เทมเพลตมาตรฐาน"
                                template.builtIn -> "Built-in template"
                                isThai -> "เทมเพลตของฉัน"
                                else -> "My template"
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    if (isDefault) {
                        StampakPill(
                            text = if (isThai) "★ ค่าเริ่มต้น" else "★ Default",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    } else {
                        OutlinedButton(
                            onClick = { onSettingsChanged(settings.copy(defaultTemplateId = template.id)) },
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (isThai) "ตั้งเป็นค่าเริ่มต้น" else "Set default",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(3.dp)
                ) {
                    StampPreview(
                        model = previewModel.withTemplateVisuals(template.visuals),
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.75f)
                            .clip(RoundedCornerShape(13.dp)),
                        language = settings.language,
                        previewQuality = 0.55f
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when {
                            isDefault && isThai -> "ใช้กับภาพใหม่อัตโนมัติ"
                            isDefault -> "Applied to new photos automatically"
                            template.builtIn && isThai -> "สไตล์มาตรฐานจาก Stampak ใช้ได้ทันที"
                            template.builtIn -> "Built-in Stampak style"
                            isThai -> "สไตล์ของคุณ เก็บไว้ในเครื่องนี้"
                            else -> "Your style, stored on this device"
                        },
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!template.builtIn) {
                        TextButton(onClick = {
                            AppPreferences.deleteCustomTemplate(context, template.id)
                            if (settings.defaultTemplateId == template.id) {
                                onSettingsChanged(settings.copy(defaultTemplateId = TemplateCatalog.builtIns.first().id))
                            }
                            onTemplatesChanged()
                        }) {
                            Text(
                                text = if (isThai) "ลบเทมเพลต" else "Delete",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
        }
    }
}
