package dev.orqen.stampak

enum class AppLanguage(val code: String) {
    TH("th"),
    EN("en")
}

enum class CameraQuality(val labelTh: String, val labelEn: String) {
    STANDARD("มาตรฐาน", "Standard"),
    HIGH("สูง", "High"),
    MAX("สูงสุด", "Maximum")
}

enum class ExportFormat(val mimeType: String, val extension: String) {
    JPEG("image/jpeg", "jpg"),
    PNG("image/png", "png"),
    WEBP("image/webp", "webp")
}

enum class ExportResolution(val labelTh: String, val labelEn: String) {
    ORIGINAL("ขนาดต้นฉบับ", "Original size"),
    FULL_HD("Full HD", "Full HD"),
    K2("2K", "2K"),
    K4K("4K", "4K")
}

enum class UnitSystem(val labelTh: String, val labelEn: String) {
    METRIC("เมตริก", "Metric"),
    IMPERIAL("อิมพีเรียล", "Imperial")
}

data class AppSettings(
    val language: AppLanguage = AppLanguage.TH,
    val darkTheme: Boolean = false,
    val datePattern: DatePattern = DatePattern.DMY_DOT,
    val timePattern: TimePattern = TimePattern.H24_HM,
    val yearEra: YearEra = YearEra.CE,
    val cameraQuality: CameraQuality = CameraQuality.HIGH,
    val exportQuality: Int = 92,
    val defaultTemplateId: String = "classic_gps",
    /** null = ใช้ประเภทแผนที่ตามเทมเพลตที่เลือก */
    val mapLayer: MapLayer? = MapLayer.SATELLITE,
    /** null = ใช้สไตล์แผนที่ตามเทมเพลตที่เลือก */
    val mapStyle: MapStyle? = null,
    val units: UnitSystem = UnitSystem.METRIC,
    val saveOriginal: Boolean = true,
    val exportFormat: ExportFormat = ExportFormat.JPEG,
    val exportResolution: ExportResolution = ExportResolution.ORIGINAL,
    val showGps: Boolean = true,
    val showPlaceName: Boolean = true,
    val showHeading: Boolean = true,
    val showLogo: Boolean = true,
    val showPhotoNumber: Boolean = true,
    val saveOriginalsWithoutStamp: Boolean = true
)

data class StampTemplate(
    val id: String,
    val nameTh: String,
    val nameEn: String,
    val builtIn: Boolean = false,
    val visuals: StampModel = StampModel()
) {
    fun name(language: AppLanguage): String =
        if (language == AppLanguage.TH) nameTh else nameEn
}

/**
 * คัดลอกเฉพาะรูปแบบการแสดงผลจากเทมเพลต
 * ข้อมูลจริง วันที่ เวลา พิกัด ที่อยู่ และข้อความของผู้ใช้จะไม่ถูกแทนที่
 */
fun StampModel.withTemplateVisuals(template: StampModel): StampModel = copy(
    mapVisible = template.mapVisible,
    mapCorner = template.mapCorner,
    mapSize = template.mapSize,
    zoom = template.zoom,
    mapStyle = template.mapStyle,
    mapLayer = template.mapLayer,
    showHeadingCone = template.showHeadingCone,
    pinColorArgb = template.pinColorArgb,
    cardTheme = template.cardTheme,
    accentArgb = template.accentArgb,
    font = template.font,
    fontScale = template.fontScale,
    opacity = template.opacity,
    panelOpacity = template.panelOpacity,
    textBackgroundArgb = template.textBackgroundArgb,
    infoDock = template.infoDock,
    textOffsetX = template.textOffsetX,
    textOffsetY = template.textOffsetY,
    showTitle = template.showTitle,
    showPlace = template.showPlace,
    showCaption = template.showCaption,
    showDate = template.showDate,
    showTime = template.showTime,
    showAddress = template.showAddress,
    showCoordinates = template.showCoordinates,
    showLogo = template.showLogo,
    showPhotoNumber = template.showPhotoNumber,
    showAltitude = template.showAltitude,
    showAccuracy = template.showAccuracy,
    showCompany = template.showCompany,
    showEmployee = template.showEmployee,
    showJobDetail = template.showJobDetail,
    showNote = template.showNote,
    showPanelBackground = template.showPanelBackground
)

object TemplateCatalog {
    val builtIns: List<StampTemplate> = listOf(
        StampTemplate(
            id = "classic_gps",
            nameTh = "Classic GPS",
            nameEn = "Classic GPS",
            builtIn = true,
            visuals = StampModel(
                mapVisible = true,
                mapCorner = MapCorner.BOTTOM_RIGHT,
                mapSize = 0.26f,
                mapLayer = MapLayer.STREET,
                mapStyle = MapStyle.STANDARD,
                cardTheme = CardTheme.GLASS,
                accentArgb = 0xFFF4A261,
                font = StampFont.SANS,
                panelOpacity = 0.86f,
                infoDock = InfoDock.BOTTOM_LEFT
            )
        ),
        StampTemplate(
            id = "satellite_map",
            nameTh = "แผนที่ดาวเทียม",
            nameEn = "Satellite Map",
            builtIn = true,
            visuals = StampModel(
                mapVisible = true,
                mapCorner = MapCorner.BOTTOM_RIGHT,
                mapSize = 0.30f,
                mapLayer = MapLayer.SATELLITE,
                mapStyle = MapStyle.STANDARD,
                cardTheme = CardTheme.INK,
                accentArgb = 0xFFF8FAFC,
                font = StampFont.SANS,
                panelOpacity = 0.82f,
                infoDock = InfoDock.BOTTOM_LEFT,
                showHeadingCone = true
            )
        ),
        StampTemplate(
            id = "minimal_timestamp",
            nameTh = "เวลาแบบมินิมอล",
            nameEn = "Minimal Timestamp",
            builtIn = true,
            visuals = StampModel(
                mapVisible = false,
                cardTheme = CardTheme.PAPER,
                accentArgb = 0xFFFFD166,
                font = StampFont.SANS,
                panelOpacity = 0.78f,
                infoDock = InfoDock.BOTTOM_LEFT,
                showTitle = false,
                showPlace = false,
                showCaption = false,
                showAddress = false,
                showCoordinates = false,
                showLogo = false,
                showPhotoNumber = false,
                showCompany = false,
                showEmployee = false,
                showJobDetail = false,
                showNote = false
            )
        ),
        StampTemplate(
            id = "professional_work",
            nameTh = "งานมืออาชีพ",
            nameEn = "Professional Work",
            builtIn = true,
            visuals = StampModel(
                mapVisible = true,
                mapCorner = MapCorner.BOTTOM_RIGHT,
                mapSize = 0.25f,
                mapLayer = MapLayer.STREET,
                cardTheme = CardTheme.GLASS,
                accentArgb = 0xFF2EC4B6,
                font = StampFont.SANS,
                panelOpacity = 0.90f,
                infoDock = InfoDock.BOTTOM_LEFT,
                showCompany = true,
                showEmployee = true,
                showJobDetail = true,
                showNote = true,
                showPhotoNumber = true
            )
        ),
        StampTemplate(
            id = "construction_report",
            nameTh = "รายงานหน้างานก่อสร้าง",
            nameEn = "Construction Report",
            builtIn = true,
            visuals = StampModel(
                mapVisible = true,
                mapCorner = MapCorner.BOTTOM_RIGHT,
                mapSize = 0.29f,
                mapLayer = MapLayer.SATELLITE,
                cardTheme = CardTheme.INK,
                accentArgb = 0xFFF4A261,
                font = StampFont.SANS,
                panelOpacity = 0.92f,
                infoDock = InfoDock.BOTTOM_LEFT,
                showCompany = true,
                showEmployee = true,
                showJobDetail = true,
                showNote = true,
                showHeadingCone = true,
                showAccuracy = true
            )
        ),
        StampTemplate(
            id = "delivery_report",
            nameTh = "รายงานส่งมอบ",
            nameEn = "Delivery Report",
            builtIn = true,
            visuals = StampModel(
                mapVisible = true,
                mapCorner = MapCorner.BOTTOM_RIGHT,
                mapSize = 0.26f,
                mapLayer = MapLayer.STREET,
                cardTheme = CardTheme.GLASS,
                accentArgb = 0xFFB7E36B,
                font = StampFont.SANS,
                panelOpacity = 0.88f,
                infoDock = InfoDock.BOTTOM_LEFT,
                showCompany = true,
                showEmployee = true,
                showJobDetail = true,
                showNote = false,
                showPhotoNumber = true
            )
        )
    )

    val customIdPrefix: String = "custom_"
}

fun AppLanguage.t(th: String, en: String): String = if (this == AppLanguage.TH) th else en
