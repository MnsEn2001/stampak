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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
    val previewModel = remember(sampleModel, settings.language) {
        StampFormat.refreshTimestamp(sampleModel, settings.language)
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 4.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            val isThai = settings.language == AppLanguage.TH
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
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    text = if (isThai) "บันทึกสไตล์ปัจจุบันเป็นเทมเพลตของฉัน" else "Save current style as my template",
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        items(templates, key = { it.id }) { template ->
            val isDefault = template.id == settings.defaultTemplateId
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                    .padding(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = template.name(settings.language),
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (template.builtIn) "เทมเพลตมาตรฐาน" else "เทมเพลตของฉัน",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    if (isDefault) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "ค่าเริ่มต้น",
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onSettingsChanged(settings.copy(defaultTemplateId = template.id)) },
                            shape = RoundedCornerShape(50)
                        ) {
                            Text("ตั้งเป็นค่าเริ่มต้น", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                StampPreview(
                    model = previewModel.withTemplateVisuals(template.visuals),
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.75f)
                        .clip(RoundedCornerShape(14.dp)),
                    language = settings.language,
                    previewQuality = 0.55f
                )
                if (!template.builtIn) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = {
                            AppPreferences.deleteCustomTemplate(context, template.id)
                            if (settings.defaultTemplateId == template.id) {
                                onSettingsChanged(settings.copy(defaultTemplateId = TemplateCatalog.builtIns.first().id))
                            }
                            onTemplatesChanged()
                        }) {
                            Text(
                                text = "ลบเทมเพลต",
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
