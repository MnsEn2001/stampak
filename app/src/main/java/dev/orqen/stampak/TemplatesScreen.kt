package dev.orqen.stampak

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isThai) "บันทึกสไตล์ปัจจุบันเป็นเทมเพลตของฉัน" else "Save current style as my template",
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        items(templates, key = { it.id }) { template ->
            val isDefault = template.id == settings.defaultTemplateId
            Column(
                Modifier.fillMaxWidth().background(Color(0xFF1F2937), RoundedCornerShape(14.dp)).padding(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(template.name(settings.language), color = Color.White, fontWeight = FontWeight.Bold)
                        Text(if (template.builtIn) "เทมเพลตมาตรฐาน" else "เทมเพลตของฉัน", color = Color(0xFF9CA3AF))
                    }
                    if (isDefault) {
                        Text("ค่าเริ่มต้น", color = Color(0xFF86EFAC), fontWeight = FontWeight.Bold)
                    } else {
                        Button(onClick = { onSettingsChanged(settings.copy(defaultTemplateId = template.id)) }) {
                            Text("ตั้งเป็นค่าเริ่มต้น")
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                StampPreview(
                    model = previewModel.withTemplateVisuals(template.visuals),
                    modifier = Modifier.fillMaxWidth().aspectRatio(0.75f),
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
                        }) { Text("ลบเทมเพลต", color = Color(0xFFFCA5A5)) }
                    }
                }
            }
        }
    }
}
