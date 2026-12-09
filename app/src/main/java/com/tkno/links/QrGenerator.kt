package com.tkno.links

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.util.EnumMap

enum class QrDotsStyle {
    SQUARE,
    ROUNDED,
    DOTS,
    DIAMOND,
    LEAF,
    BARS
}

enum class QrMarkerBorder {
    SQUARE,
    ROUNDED,
    CIRCLE,
    LEAF,
    OCTAGON
}

enum class QrMarkerCenter {
    SQUARE,
    CIRCLE,
    ROUNDED,
    DIAMOND,
    STAR
}

enum class QrColor(val colorInt: Int, val label: String) {
    BLACK(0xFF000000.toInt(), "Black"),
    CHARCOAL(0xFF334155.toInt(), "Charcoal"),
    NAVY(0xFF1B437C.toInt(), "Navy Blue"),
    INDIGO(0xFF3730A3.toInt(), "Indigo"),
    DEEP_PURPLE(0xFF6B21A8.toInt(), "Deep Purple"),
    MAGENTA(0xFF9D174D.toInt(), "Magenta"),
    CRIMSON(0xFF991B1B.toInt(), "Crimson"),
    RED(0xFFDC2626.toInt(), "Red"),
    ORANGE(0xFFD65620.toInt(), "Orange"),
    BROWN(0xFF5C3A21.toInt(), "Espresso"),
    TEAL(0xFF0F766E.toInt(), "Teal"),
    GREEN(0xFF256631.toInt(), "Forest Green")
}

enum class QrExportFormat(val extension: String, val mimeType: String, val label: String) {
    PNG("png", "image/png", "PNG"),
    JPG("jpg", "image/jpeg", "JPG"),
    WEBP("webp", "image/webp", "WebP"),
    BMP("bmp", "image/bmp", "BMP"),
    SVG("svg", "image/svg+xml", "SVG"),
    PDF("pdf", "application/pdf", "PDF"),
    TXT("txt", "text/plain", "TXT")
}

enum class QrCreateType(
    val isBarcode: Boolean = false,
    val barcodeFormat: BarcodeFormat = BarcodeFormat.QR_CODE
) {
    CLIPBOARD(),
    URL(),
    TEXT(),
    CONTACT(),
    EMAIL(),
    SMS(),
    GEO(),
    PHONE(),
    CALENDAR(),
    WIFI(),
    MY_QR(),
    EAN_8(isBarcode = true, barcodeFormat = BarcodeFormat.EAN_8),
    EAN_13(isBarcode = true, barcodeFormat = BarcodeFormat.EAN_13),
    UPC_E(isBarcode = true, barcodeFormat = BarcodeFormat.UPC_E),
    UPC_A(isBarcode = true, barcodeFormat = BarcodeFormat.UPC_A),
    CODE_39(isBarcode = true, barcodeFormat = BarcodeFormat.CODE_39),
    CODE_93(isBarcode = true, barcodeFormat = BarcodeFormat.CODE_93),
    CODE_128(isBarcode = true, barcodeFormat = BarcodeFormat.CODE_128),
    ITF(isBarcode = true, barcodeFormat = BarcodeFormat.ITF),
    PDF_417(isBarcode = true, barcodeFormat = BarcodeFormat.PDF_417),
    CODABAR(isBarcode = true, barcodeFormat = BarcodeFormat.CODABAR),
    DATA_MATRIX(isBarcode = true, barcodeFormat = BarcodeFormat.DATA_MATRIX),
    AZTEC(isBarcode = true, barcodeFormat = BarcodeFormat.AZTEC),
    ISBN(isBarcode = true, barcodeFormat = BarcodeFormat.EAN_13),
    ISSN(isBarcode = true, barcodeFormat = BarcodeFormat.EAN_13),
    GS1_128(isBarcode = true, barcodeFormat = BarcodeFormat.CODE_128),
    ITF_14(isBarcode = true, barcodeFormat = BarcodeFormat.ITF);

    val is1DBarcode: Boolean
        get() = isBarcode && barcodeFormat != BarcodeFormat.PDF_417 &&
            barcodeFormat != BarcodeFormat.DATA_MATRIX &&
            barcodeFormat != BarcodeFormat.AZTEC
}

object QrGenerator {

    /**
     * Generates a styled QR Code bitmap from the given text.
     * Supports custom colors, dot shapes, and finder pattern border & center styles.
     */
    fun generate(
        text: String,
        size: Int = 512,
        color: QrColor = QrColor.BLACK,
        dotsStyle: QrDotsStyle = QrDotsStyle.SQUARE,
        markerBorder: QrMarkerBorder = QrMarkerBorder.SQUARE,
        markerCenter: QrMarkerCenter = QrMarkerCenter.SQUARE
    ): Bitmap? {
        if (text.trim().isEmpty()) return null

        return try {
            val margin = 2
            val hints = EnumMap<EncodeHintType, Any>(EncodeHintType::class.java).apply {
                put(EncodeHintType.CHARACTER_SET, "UTF-8")
                put(EncodeHintType.MARGIN, margin)
                put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.H)
            }
            val bitMatrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)
            val matrixSize = bitMatrix.width

            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)

            val qrPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color.colorInt
                style = Paint.Style.FILL
            }

            val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = Color.WHITE
                style = Paint.Style.FILL
            }

            val cellSize = size.toFloat() / matrixSize

            // Finder patterns bounds (7x7 modules each)
            val tlX = margin
            val tlY = margin
            val trX = matrixSize - margin - 7
            val trY = margin
            val blX = margin
            val blY = matrixSize - margin - 7

            fun isInFinderPattern(x: Int, y: Int): Boolean {
                val inTL = x >= tlX && x < tlX + 7 && y >= tlY && y < tlY + 7
                val inTR = x >= trX && x < trX + 7 && y >= trY && y < trY + 7
                val inBL = x >= blX && x < blX + 7 && y >= blY && y < blY + 7
                return inTL || inTR || inBL
            }

            // Draw Data Dots (modules outside the 3 finder patterns)
            for (y in 0 until matrixSize) {
                for (x in 0 until matrixSize) {
                    if (isInFinderPattern(x, y)) continue
                    if (bitMatrix.get(x, y)) {
                        val left = x * cellSize
                        val top = y * cellSize
                        val right = (x + 1) * cellSize
                        val bottom = (y + 1) * cellSize

                        when (dotsStyle) {
                            QrDotsStyle.SQUARE -> {
                                canvas.drawRect(left, top, right + 0.3f, bottom + 0.3f, qrPaint)
                            }
                            QrDotsStyle.ROUNDED -> {
                                val pad = cellSize * 0.06f
                                val corner = cellSize * 0.35f
                                canvas.drawRoundRect(
                                    left + pad,
                                    top + pad,
                                    right - pad,
                                    bottom - pad,
                                    corner,
                                    corner,
                                    qrPaint
                                )
                            }
                            QrDotsStyle.DOTS -> {
                                val cx = (x + 0.5f) * cellSize
                                val cy = (y + 0.5f) * cellSize
                                val radius = cellSize * 0.42f
                                canvas.drawCircle(cx, cy, radius, qrPaint)
                            }
                            QrDotsStyle.DIAMOND -> {
                                val cx = (x + 0.5f) * cellSize
                                val cy = (y + 0.5f) * cellSize
                                val half = cellSize * 0.48f
                                val path = Path().apply {
                                    moveTo(cx, cy - half)
                                    lineTo(cx + half, cy)
                                    lineTo(cx, cy + half)
                                    lineTo(cx - half, cy)
                                    close()
                                }
                                canvas.drawPath(path, qrPaint)
                            }
                            QrDotsStyle.LEAF -> {
                                val pad = cellSize * 0.05f
                                val r = cellSize * 0.42f
                                val radii = floatArrayOf(r, r, 0f, 0f, r, r, 0f, 0f)
                                val path = Path().apply {
                                    addRoundRect(
                                        RectF(left + pad, top + pad, right - pad, bottom - pad),
                                        radii,
                                        Path.Direction.CW
                                    )
                                }
                                canvas.drawPath(path, qrPaint)
                            }
                            QrDotsStyle.BARS -> {
                                val hasLeft = x > 0 && !isInFinderPattern(x - 1, y) && bitMatrix.get(x - 1, y)
                                val hasRight = x < matrixSize - 1 && !isInFinderPattern(x + 1, y) && bitMatrix.get(x + 1, y)
                                val vPad = cellSize * 0.1f
                                val leftR = if (hasLeft) 0f else cellSize * 0.4f
                                val rightR = if (hasRight) 0f else cellSize * 0.4f
                                val radii = floatArrayOf(leftR, leftR, rightR, rightR, rightR, rightR, leftR, leftR)
                                val path = Path().apply {
                                    addRoundRect(
                                        RectF(left, top + vPad, right + if (hasRight) 0.3f else 0f, bottom - vPad),
                                        radii,
                                        Path.Direction.CW
                                    )
                                }
                                canvas.drawPath(path, qrPaint)
                            }
                        }
                    }
                }
            }

            // Draw Finder Patterns (Top-Left, Top-Right, Bottom-Left)
            val finders = listOf(
                Pair(tlX, tlY),
                Pair(trX, trY),
                Pair(blX, blY)
            )

            for ((fx, fy) in finders) {
                val outerLeft = fx * cellSize
                val outerTop = fy * cellSize
                val outerRight = (fx + 7) * cellSize
                val outerBottom = (fy + 7) * cellSize

                val innerLeft = (fx + 1) * cellSize
                val innerTop = (fy + 1) * cellSize
                val innerRight = (fx + 6) * cellSize
                val innerBottom = (fy + 6) * cellSize

                // 1. Outer Border
                when (markerBorder) {
                    QrMarkerBorder.SQUARE -> {
                        canvas.drawRect(outerLeft, outerTop, outerRight, outerBottom, qrPaint)
                        canvas.drawRect(innerLeft, innerTop, innerRight, innerBottom, whitePaint)
                    }
                    QrMarkerBorder.ROUNDED -> {
                        val outerRadius = cellSize * 1.6f
                        val innerRadius = cellSize * 0.8f
                        canvas.drawRoundRect(outerLeft, outerTop, outerRight, outerBottom, outerRadius, outerRadius, qrPaint)
                        canvas.drawRoundRect(innerLeft, innerTop, innerRight, innerBottom, innerRadius, innerRadius, whitePaint)
                    }
                    QrMarkerBorder.CIRCLE -> {
                        val cx = (fx + 3.5f) * cellSize
                        val cy = (fy + 3.5f) * cellSize
                        canvas.drawCircle(cx, cy, cellSize * 3.5f, qrPaint)
                        canvas.drawCircle(cx, cy, cellSize * 2.5f, whitePaint)
                    }
                    QrMarkerBorder.LEAF -> {
                        val outerR = cellSize * 2.2f
                        val innerR = cellSize * 1.4f
                        val outerPath = Path().apply {
                            addRoundRect(
                                RectF(outerLeft, outerTop, outerRight, outerBottom),
                                floatArrayOf(outerR, outerR, 0f, 0f, outerR, outerR, 0f, 0f),
                                Path.Direction.CW
                            )
                        }
                        val innerPath = Path().apply {
                            addRoundRect(
                                RectF(innerLeft, innerTop, innerRight, innerBottom),
                                floatArrayOf(innerR, innerR, 0f, 0f, innerR, innerR, 0f, 0f),
                                Path.Direction.CW
                            )
                        }
                        canvas.drawPath(outerPath, qrPaint)
                        canvas.drawPath(innerPath, whitePaint)
                    }
                    QrMarkerBorder.OCTAGON -> {
                        val cutOuter = cellSize * 1.5f
                        val cutInner = cellSize * 1.0f
                        canvas.drawPath(createOctagonPath(outerLeft, outerTop, outerRight, outerBottom, cutOuter), qrPaint)
                        canvas.drawPath(createOctagonPath(innerLeft, innerTop, innerRight, innerBottom, cutInner), whitePaint)
                    }
                }

                // 2. Inner Center
                val centerLeft = (fx + 2) * cellSize
                val centerTop = (fy + 2) * cellSize
                val centerRight = (fx + 5) * cellSize
                val centerBottom = (fy + 5) * cellSize

                when (markerCenter) {
                    QrMarkerCenter.SQUARE -> {
                        canvas.drawRect(centerLeft, centerTop, centerRight, centerBottom, qrPaint)
                    }
                    QrMarkerCenter.CIRCLE -> {
                        val cx = (fx + 3.5f) * cellSize
                        val cy = (fy + 3.5f) * cellSize
                        val radius = cellSize * 1.45f
                        canvas.drawCircle(cx, cy, radius, qrPaint)
                    }
                    QrMarkerCenter.ROUNDED -> {
                        val r = cellSize * 0.85f
                        canvas.drawRoundRect(centerLeft, centerTop, centerRight, centerBottom, r, r, qrPaint)
                    }
                    QrMarkerCenter.DIAMOND -> {
                        val cx = (fx + 3.5f) * cellSize
                        val cy = (fy + 3.5f) * cellSize
                        val half = cellSize * 1.55f
                        val path = Path().apply {
                            moveTo(cx, cy - half)
                            lineTo(cx + half, cy)
                            lineTo(cx, cy + half)
                            lineTo(cx - half, cy)
                            close()
                        }
                        canvas.drawPath(path, qrPaint)
                    }
                    QrMarkerCenter.STAR -> {
                        val cx = (fx + 3.5f) * cellSize
                        val cy = (fy + 3.5f) * cellSize
                        val outerR = cellSize * 1.6f
                        val innerR = cellSize * 0.65f
                        val path = Path().apply {
                            moveTo(cx, cy - outerR)
                            lineTo(cx + innerR, cy - innerR)
                            lineTo(cx + outerR, cy)
                            lineTo(cx + innerR, cy + innerR)
                            lineTo(cx, cy + outerR)
                            lineTo(cx - innerR, cy + innerR)
                            lineTo(cx - outerR, cy)
                            lineTo(cx - innerR, cy - innerR)
                            close()
                        }
                        canvas.drawPath(path, qrPaint)
                    }
                }
            }

            bmp
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Generates a 1D or 2D Barcode bitmap (EAN-8, EAN-13, UPC-A, UPC-E, Code-39, Code-93,
     * Code-128, ITF, PDF-417, Codabar, Data Matrix, Aztec) using ZXing MultiFormatWriter.
     */
    fun generateBarcode(
        text: String,
        format: BarcodeFormat,
        color: QrColor = QrColor.BLACK,
        width: Int = 800,
        height: Int = 400
    ): Result<Bitmap> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Input is empty"))

        return try {
            val is2D = format == BarcodeFormat.DATA_MATRIX || format == BarcodeFormat.AZTEC || format == BarcodeFormat.QR_CODE
            val targetW = if (is2D) width.coerceAtMost(height) else width
            val targetH = if (is2D) targetW else height

            val hints = EnumMap<EncodeHintType, Any>(EncodeHintType::class.java).apply {
                put(EncodeHintType.CHARACTER_SET, "UTF-8")
                if (format != BarcodeFormat.DATA_MATRIX && format != BarcodeFormat.AZTEC) {
                    put(EncodeHintType.MARGIN, 2)
                }
            }

            val bitMatrix = MultiFormatWriter().encode(trimmed, format, targetW, targetH, hints)
            val w = bitMatrix.width
            val h = bitMatrix.height
            val pixels = IntArray(w * h)
            val fgColor = color.colorInt
            for (y in 0 until h) {
                val offset = y * w
                for (x in 0 until w) {
                    pixels[offset + x] = if (bitMatrix.get(x, y)) fgColor else Color.WHITE
                }
            }
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp.setPixels(pixels, 0, w, 0, 0, w, h)
            Result.success(bmp)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun buildVCard(
        fullName: String,
        organization: String,
        address: String,
        phone: String,
        email: String,
        notes: String
    ): String {
        val fields = listOf(fullName, organization, address, phone, email, notes)
        if (fields.all { it.isBlank() }) return ""
        return buildString {
            appendLine("BEGIN:VCARD")
            appendLine("VERSION:3.0")
            if (fullName.isNotBlank()) appendLine("FN:${fullName.trim()}")
            if (organization.isNotBlank()) appendLine("ORG:${organization.trim()}")
            if (address.isNotBlank()) appendLine("ADR:;;${address.trim()}")
            if (phone.isNotBlank()) appendLine("TEL:${phone.trim()}")
            if (email.isNotBlank()) appendLine("EMAIL:${email.trim()}")
            if (notes.isNotBlank()) appendLine("NOTE:${notes.trim()}")
            append("END:VCARD")
        }
    }

    fun buildEmailUri(email: String, subject: String, body: String): String {
        val e = email.trim()
        if (e.isEmpty()) return ""
        val params = mutableListOf<String>()
        if (subject.isNotBlank()) params.add("subject=${android.net.Uri.encode(subject.trim())}")
        if (body.isNotBlank()) params.add("body=${android.net.Uri.encode(body.trim())}")
        return if (params.isEmpty()) "mailto:$e" else "mailto:$e?${params.joinToString("&")}"
    }

    fun buildSmsUri(phone: String, message: String): String {
        val p = phone.trim()
        if (p.isEmpty() && message.isBlank()) return ""
        return if (message.isBlank()) "smsto:$p" else "smsto:$p:${message.trim()}"
    }

    fun buildGeoUri(latitude: String, longitude: String, query: String): String {
        val lat = latitude.trim()
        val lng = longitude.trim()
        if (lat.isEmpty() || lng.isEmpty()) return ""
        return if (query.isBlank()) {
            "geo:$lat,$lng"
        } else {
            "geo:$lat,$lng?q=${android.net.Uri.encode(query.trim())}"
        }
    }

    fun buildPhoneUri(phone: String): String {
        val p = phone.trim()
        return if (p.isEmpty()) "" else "tel:$p"
    }

    fun buildWifiPayload(ssid: String, password: String, encryption: String, hidden: Boolean): String {
        val s = ssid.trim()
        if (s.isEmpty()) return ""
        val auth = when (encryption) {
            "WEP" -> "WEP"
            "None" -> "nopass"
            else -> "WPA"
        }
        val escapedSsid = s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace(":", "\\:")
        val escapedPass = password.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace(":", "\\:")
        return "WIFI:T:$auth;S:$escapedSsid;P:${if (auth == "nopass") "" else escapedPass};H:$hidden;;"
    }

    fun buildCalendarEvent(
        eventName: String,
        startDateTime: String,
        endDateTime: String,
        allDay: Boolean,
        location: String,
        description: String
    ): String {
        if (eventName.isBlank()) return ""
        fun formatDate(raw: String, isAllDay: Boolean): String {
            val digits = raw.filter { it.isDigit() }
            return if (isAllDay) {
                if (digits.length >= 8) digits.substring(0, 8) else digits
            } else {
                when {
                    digits.length >= 12 -> "${digits.substring(0, 8)}T${digits.substring(8, 12)}00"
                    digits.length >= 8 -> "${digits.substring(0, 8)}T000000"
                    else -> digits
                }
            }
        }
        return buildString {
            appendLine("BEGIN:VEVENT")
            appendLine("SUMMARY:${eventName.trim()}")
            val dtStart = formatDate(startDateTime, allDay)
            val dtEnd = formatDate(endDateTime, allDay)
            if (dtStart.isNotEmpty()) {
                appendLine(if (allDay) "DTSTART;VALUE=DATE:$dtStart" else "DTSTART:$dtStart")
            }
            if (dtEnd.isNotEmpty()) {
                appendLine(if (allDay) "DTEND;VALUE=DATE:$dtEnd" else "DTEND:$dtEnd")
            }
            if (location.isNotBlank()) appendLine("LOCATION:${location.trim()}")
            if (description.isNotBlank()) appendLine("DESCRIPTION:${description.trim()}")
            append("END:VEVENT")
        }
    }

    private fun createOctagonPath(left: Float, top: Float, right: Float, bottom: Float, cut: Float): Path {
        return Path().apply {
            moveTo(left + cut, top)
            lineTo(right - cut, top)
            lineTo(right, top + cut)
            lineTo(right, bottom - cut)
            lineTo(right - cut, bottom)
            lineTo(left + cut, bottom)
            lineTo(left, bottom - cut)
            lineTo(left, top + cut)
            close()
        }
    }

    /**
     * Saves a QR Code in the selected export format (PNG, JPG, WebP, BMP, SVG, PDF, or TXT).
     */
    suspend fun saveQr(
        context: Context,
        bitmap: Bitmap,
        format: QrExportFormat,
        text: String = "",
        color: QrColor = QrColor.BLACK,
        dotsStyle: QrDotsStyle = QrDotsStyle.SQUARE,
        markerBorder: QrMarkerBorder = QrMarkerBorder.SQUARE,
        markerCenter: QrMarkerCenter = QrMarkerCenter.SQUARE,
        barcodeFormat: BarcodeFormat = BarcodeFormat.QR_CODE
    ) {
        val resultMessage: String = withContext(Dispatchers.IO) {
            try {
                if (format == QrExportFormat.PDF) {
                    val success = savePdfToStorage(context, bitmap)
                    return@withContext if (success) {
                        context.getString(R.string.saved_qr_success, format.label, "Downloads/Links")
                    } else {
                        "Failed to save PDF"
                    }
                }

                if (format == QrExportFormat.SVG) {
                    val svgContent = if (barcodeFormat == BarcodeFormat.QR_CODE) {
                        generateSvg(text, color, dotsStyle, markerBorder, markerCenter)
                    } else {
                        generateBarcodeSvg(text, barcodeFormat, color)
                    } ?: return@withContext "Failed to generate SVG"
                    val success = saveTextToDownloads(context, "QR_${System.currentTimeMillis()}.svg", format.mimeType, svgContent)
                    return@withContext if (success) {
                        context.getString(R.string.saved_qr_success, format.label, "Downloads/Links")
                    } else {
                        "Failed to save SVG"
                    }
                }

                if (format == QrExportFormat.TXT) {
                    val txtContent = generateAsciiQr(text, barcodeFormat)
                        ?: return@withContext "Failed to generate TXT"
                    val success = saveTextToDownloads(context, "QR_${System.currentTimeMillis()}.txt", format.mimeType, txtContent)
                    return@withContext if (success) {
                        context.getString(R.string.saved_qr_success, format.label, "Downloads/Links")
                    } else {
                        "Failed to save TXT"
                    }
                }

                val filename = "QR_${System.currentTimeMillis()}.${format.extension}"
                val contentValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
                    put(MediaStore.MediaColumns.MIME_TYPE, format.mimeType)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Links")
                    }
                }

                val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
                if (uri != null) {
                    val compressed = context.contentResolver.openOutputStream(uri)?.use { stream ->
                        when (format) {
                            QrExportFormat.PNG -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                            QrExportFormat.JPG -> bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)
                            QrExportFormat.WEBP -> {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSLESS, 100, stream)
                                } else {
                                    @Suppress("DEPRECATION")
                                    bitmap.compress(Bitmap.CompressFormat.WEBP, 100, stream)
                                }
                            }
                            QrExportFormat.BMP -> writeBmp(bitmap, stream)
                            QrExportFormat.PDF, QrExportFormat.SVG, QrExportFormat.TXT -> false
                        }
                    } ?: false

                    if (compressed) {
                        context.getString(R.string.saved_qr_success, format.label, "Pictures/Links")
                    } else {
                        runCatching { context.contentResolver.delete(uri, null, null) }
                        "Failed to save image"
                    }
                } else {
                    "Failed to save image"
                }
            } catch (e: Exception) {
                "Error saving: ${e.message}"
            }
        }

        withContext(Dispatchers.Main) {
            Toast.makeText(context, resultMessage, Toast.LENGTH_SHORT).show()
        }
    }

    private fun savePdfToStorage(context: Context, bitmap: Bitmap): Boolean {
        val pdfDocument = PdfDocument()
        return try {
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = pdfDocument.startPage(pageInfo)
            val canvas = page.canvas

            canvas.drawColor(Color.WHITE)

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 24f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText("QR Code", 595f / 2f, 130f, titlePaint)

            val qrDisplaySize = 360f
            val left = (595f - qrDisplaySize) / 2f
            val top = 200f
            val destRect = RectF(left, top, left + qrDisplaySize, top + qrDisplaySize)
            val filterPaint = Paint(Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(bitmap, null, destRect, filterPaint)

            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.GRAY
                textSize = 12f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Links - QR Code Generator", 595f / 2f, top + qrDisplaySize + 60f, footerPaint)

            pdfDocument.finishPage(page)

            val filename = "QR_${System.currentTimeMillis()}.pdf"
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Links")
                }
            }

            val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
            } else {
                context.contentResolver.insert(MediaStore.Files.getContentUri("external"), contentValues)
            }

            if (uri != null) {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    pdfDocument.writeTo(stream)
                }
                true
            } else {
                false
            }
        } catch (e: Exception) {
            e.printStackTrace()
            false
        } finally {
            pdfDocument.close()
        }
    }

    private fun writeBmp(bitmap: Bitmap, stream: java.io.OutputStream): Boolean {
        return try {
            val width = bitmap.width
            val height = bitmap.height
            val pixels = IntArray(width * height)
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

            val rowStride = (width * 3 + 3) and 3.inv()
            val pixelDataSize = rowStride * height
            val fileSize = 54 + pixelDataSize
            val buffer = ByteArray(fileSize)

            // BMP File Header (14 bytes)
            buffer[0] = 'B'.code.toByte()
            buffer[1] = 'M'.code.toByte()
            writeIntLE(buffer, 2, fileSize)
            writeIntLE(buffer, 10, 54)

            // DIB Header (BITMAPINFOHEADER, 40 bytes)
            writeIntLE(buffer, 14, 40)
            writeIntLE(buffer, 18, width)
            writeIntLE(buffer, 22, height)
            buffer[26] = 1
            buffer[28] = 24
            writeIntLE(buffer, 34, pixelDataSize)

            // Pixel Data (bottom-up, BGR)
            var offset = 54
            for (y in height - 1 downTo 0) {
                val rowStart = y * width
                for (x in 0 until width) {
                    val c = pixels[rowStart + x]
                    buffer[offset++] = (c and 0xFF).toByte()
                    buffer[offset++] = ((c shr 8) and 0xFF).toByte()
                    buffer[offset++] = ((c shr 16) and 0xFF).toByte()
                }
                val padding = rowStride - width * 3
                offset += padding
            }

            stream.write(buffer)
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    private fun writeIntLE(buffer: ByteArray, offset: Int, value: Int) {
        buffer[offset] = (value and 0xFF).toByte()
        buffer[offset + 1] = ((value shr 8) and 0xFF).toByte()
        buffer[offset + 2] = ((value shr 16) and 0xFF).toByte()
        buffer[offset + 3] = ((value shr 24) and 0xFF).toByte()
    }

    private fun generateSvg(
        text: String,
        color: QrColor,
        dotsStyle: QrDotsStyle,
        markerBorder: QrMarkerBorder,
        markerCenter: QrMarkerCenter
    ): String? {
        if (text.trim().isEmpty()) return null
        return try {
            val margin = 2
            val hints = EnumMap<EncodeHintType, Any>(EncodeHintType::class.java).apply {
                put(EncodeHintType.CHARACTER_SET, "UTF-8")
                put(EncodeHintType.MARGIN, margin)
                put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.H)
            }
            val bitMatrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)
            val matrixSize = bitMatrix.width
            val hexColor = String.format("#%06X", 0xFFFFFF and color.colorInt)

            val tlX = margin
            val tlY = margin
            val trX = matrixSize - margin - 7
            val trY = margin
            val blX = margin
            val blY = matrixSize - margin - 7

            fun isInFinderPattern(x: Int, y: Int): Boolean {
                val inTL = x >= tlX && x < tlX + 7 && y >= tlY && y < tlY + 7
                val inTR = x >= trX && x < trX + 7 && y >= trY && y < trY + 7
                val inBL = x >= blX && x < blX + 7 && y >= blY && y < blY + 7
                return inTL || inTR || inBL
            }

            val sb = StringBuilder()
            sb.append("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 $matrixSize $matrixSize" shape-rendering="geometricPrecision">""")
            sb.append("""<rect width="$matrixSize" height="$matrixSize" fill="#FFFFFF"/>""")

            // Data Dots
            for (y in 0 until matrixSize) {
                for (x in 0 until matrixSize) {
                    if (isInFinderPattern(x, y) || !bitMatrix.get(x, y)) continue
                    when (dotsStyle) {
                        QrDotsStyle.SQUARE -> {
                            sb.append("""<rect x="$x" y="$y" width="1.02" height="1.02" fill="$hexColor"/>""")
                        }
                        QrDotsStyle.ROUNDED -> {
                            sb.append("""<rect x="${x + 0.06f}" y="${y + 0.06f}" width="0.88" height="0.88" rx="0.32" ry="0.32" fill="$hexColor"/>""")
                        }
                        QrDotsStyle.DOTS -> {
                            sb.append("""<circle cx="${x + 0.5f}" cy="${y + 0.5f}" r="0.42" fill="$hexColor"/>""")
                        }
                        QrDotsStyle.DIAMOND -> {
                            val cx = x + 0.5f
                            val cy = y + 0.5f
                            val h = 0.48f
                            sb.append("""<polygon points="$cx,${cy - h} ${cx + h},$cy $cx,${cy + h} ${cx - h},$cy" fill="$hexColor"/>""")
                        }
                        QrDotsStyle.LEAF -> {
                            val l = x + 0.05f
                            val t = y + 0.05f
                            val r = x + 0.95f
                            val b = y + 0.95f
                            val rad = 0.4f
                            sb.append("""<path d="M${l + rad},$t H$r V${b - rad} A$rad,$rad 0 0 1 ${r - rad},$b H$l V${t + rad} A$rad,$rad 0 0 1 ${l + rad},$t Z" fill="$hexColor"/>""")
                        }
                        QrDotsStyle.BARS -> {
                            val hasLeft = x > 0 && !isInFinderPattern(x - 1, y) && bitMatrix.get(x - 1, y)
                            val hasRight = x < matrixSize - 1 && !isInFinderPattern(x + 1, y) && bitMatrix.get(x + 1, y)
                            val rx = if (!hasLeft || !hasRight) 0.35f else 0f
                            val w = if (hasRight) 1.02f else 1f
                            sb.append("""<rect x="$x" y="${y + 0.1f}" width="$w" height="0.8" rx="$rx" ry="$rx" fill="$hexColor"/>""")
                        }
                    }
                }
            }

            // Finder Patterns
            val finders = listOf(Pair(tlX, tlY), Pair(trX, trY), Pair(blX, blY))
            for ((fx, fy) in finders) {
                when (markerBorder) {
                    QrMarkerBorder.SQUARE -> {
                        sb.append("""<rect x="$fx" y="$fy" width="7" height="7" fill="$hexColor"/>""")
                        sb.append("""<rect x="${fx + 1}" y="${fy + 1}" width="5" height="5" fill="#FFFFFF"/>""")
                    }
                    QrMarkerBorder.ROUNDED -> {
                        sb.append("""<rect x="$fx" y="$fy" width="7" height="7" rx="1.6" ry="1.6" fill="$hexColor"/>""")
                        sb.append("""<rect x="${fx + 1}" y="${fy + 1}" width="5" height="5" rx="0.8" ry="0.8" fill="#FFFFFF"/>""")
                    }
                    QrMarkerBorder.CIRCLE -> {
                        val cx = fx + 3.5f
                        val cy = fy + 3.5f
                        sb.append("""<circle cx="$cx" cy="$cy" r="3.5" fill="$hexColor"/>""")
                        sb.append("""<circle cx="$cx" cy="$cy" r="2.5" fill="#FFFFFF"/>""")
                    }
                    QrMarkerBorder.LEAF -> {
                        val ol = fx.toFloat(); val ot = fy.toFloat(); val or = fx + 7f; val ob = fy + 7f; val oRad = 2.2f
                        sb.append("""<path d="M${ol + oRad},$ot H$or V${ob - oRad} A$oRad,$oRad 0 0 1 ${or - oRad},$ob H$ol V${ot + oRad} A$oRad,$oRad 0 0 1 ${ol + oRad},$ot Z" fill="$hexColor"/>""")
                        val il = fx + 1f; val it = fy + 1f; val ir = fx + 6f; val ib = fy + 6f; val iRad = 1.4f
                        sb.append("""<path d="M${il + iRad},$it H$ir V${ib - iRad} A$iRad,$iRad 0 0 1 ${ir - iRad},$ib H$il V${it + iRad} A$iRad,$iRad 0 0 1 ${il + iRad},$it Z" fill="#FFFFFF"/>""")
                    }
                    QrMarkerBorder.OCTAGON -> {
                        val ol = fx.toFloat(); val ot = fy.toFloat(); val or = fx + 7f; val ob = fy + 7f; val oc = 1.5f
                        sb.append("""<polygon points="${ol + oc},$ot ${or - oc},$ot $or,${ot + oc} $or,${ob - oc} ${or - oc},$ob ${ol + oc},$ob $ol,${ob - oc} $ol,${ot + oc}" fill="$hexColor"/>""")
                        val il = fx + 1f; val it = fy + 1f; val ir = fx + 6f; val ib = fy + 6f; val ic = 1.0f
                        sb.append("""<polygon points="${il + ic},$it ${ir - ic},$it $ir,${it + ic} $ir,${ib - ic} ${ir - ic},$ib ${il + ic},$ib $il,${ib - ic} $il,${it + ic}" fill="#FFFFFF"/>""")
                    }
                }

                when (markerCenter) {
                    QrMarkerCenter.SQUARE -> {
                        sb.append("""<rect x="${fx + 2}" y="${fy + 2}" width="3" height="3" fill="$hexColor"/>""")
                    }
                    QrMarkerCenter.CIRCLE -> {
                        sb.append("""<circle cx="${fx + 3.5f}" cy="${fy + 3.5f}" r="1.45" fill="$hexColor"/>""")
                    }
                    QrMarkerCenter.ROUNDED -> {
                        sb.append("""<rect x="${fx + 2}" y="${fy + 2}" width="3" height="3" rx="0.85" ry="0.85" fill="$hexColor"/>""")
                    }
                    QrMarkerCenter.DIAMOND -> {
                        val cx = fx + 3.5f; val cy = fy + 3.5f; val h = 1.55f
                        sb.append("""<polygon points="$cx,${cy - h} ${cx + h},$cy $cx,${cy + h} ${cx - h},$cy" fill="$hexColor"/>""")
                    }
                    QrMarkerCenter.STAR -> {
                        val cx = fx + 3.5f; val cy = fy + 3.5f; val oR = 1.6f; val iR = 0.65f
                        sb.append("""<polygon points="$cx,${cy - oR} ${cx + iR},${cy - iR} ${cx + oR},$cy ${cx + iR},${cy + iR} $cx,${cy + oR} ${cx - iR},${cy + iR} ${cx - oR},$cy ${cx - iR},${cy - iR}" fill="$hexColor"/>""")
                    }
                }
            }

            sb.append("</svg>")
            sb.toString()
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun generateBarcodeSvg(
        text: String,
        format: BarcodeFormat,
        color: QrColor
    ): String? {
        if (text.trim().isEmpty()) return null
        return try {
            val is2D = format == BarcodeFormat.DATA_MATRIX || format == BarcodeFormat.AZTEC
            val wHint = if (is2D) 0 else 200
            val hHint = if (is2D) 0 else 80
            val hints = EnumMap<EncodeHintType, Any>(EncodeHintType::class.java).apply {
                put(EncodeHintType.CHARACTER_SET, "UTF-8")
                if (!is2D) put(EncodeHintType.MARGIN, 2)
            }
            val bitMatrix = MultiFormatWriter().encode(text.trim(), format, wHint, hHint, hints)
            val w = bitMatrix.width
            val h = bitMatrix.height
            val hexColor = String.format("#%06X", 0xFFFFFF and color.colorInt)
            val sb = StringBuilder()
            sb.append("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 $w $h" shape-rendering="crispEdges">""")
            sb.append("""<rect width="$w" height="$h" fill="#FFFFFF"/>""")
            for (y in 0 until h) {
                for (x in 0 until w) {
                    if (bitMatrix.get(x, y)) {
                        sb.append("""<rect x="$x" y="$y" width="1" height="1" fill="$hexColor"/>""")
                    }
                }
            }
            sb.append("</svg>")
            sb.toString()
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun generateAsciiQr(text: String, format: BarcodeFormat = BarcodeFormat.QR_CODE): String? {
        if (text.trim().isEmpty()) return null
        return try {
            val hints = EnumMap<EncodeHintType, Any>(EncodeHintType::class.java).apply {
                put(EncodeHintType.CHARACTER_SET, "UTF-8")
                if (format == BarcodeFormat.QR_CODE) {
                    put(EncodeHintType.MARGIN, 1)
                    put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.H)
                }
            }
            val bitMatrix = MultiFormatWriter().encode(text.trim(), format, 0, 0, hints)
            val sb = StringBuilder()
            for (y in 0 until bitMatrix.height) {
                for (x in 0 until bitMatrix.width) {
                    sb.append(if (bitMatrix.get(x, y)) "██" else "  ")
                }
                sb.append('\n')
            }
            sb.toString()
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun saveTextToDownloads(
        context: Context,
        filename: String,
        mimeType: String,
        content: String
    ): Boolean {
        return try {
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Links")
                }
            }
            val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
            } else {
                context.contentResolver.insert(MediaStore.Files.getContentUri("external"), contentValues)
            }
            if (uri != null) {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(content.toByteArray(Charsets.UTF_8))
                }
                true
            } else {
                false
            }
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }
}
