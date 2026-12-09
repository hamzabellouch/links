package com.tkno.links.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.multi.qrcode.QRCodeMultiReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.EnumMap

data class PdfQrResult(
    val text: String,
    val pageNumber: Int
)

object PdfQrDecoder {

    private val ALL_SUPPORTED_FORMATS = listOf(
        BarcodeFormat.QR_CODE,
        BarcodeFormat.AZTEC,
        BarcodeFormat.DATA_MATRIX,
        BarcodeFormat.PDF_417,
        BarcodeFormat.EAN_8,
        BarcodeFormat.EAN_13,
        BarcodeFormat.UPC_A,
        BarcodeFormat.UPC_E,
        BarcodeFormat.CODE_39,
        BarcodeFormat.CODE_93,
        BarcodeFormat.CODE_128,
        BarcodeFormat.ITF,
        BarcodeFormat.CODABAR
    )

    /**
     * Decodes all supported QR codes and 1D/2D barcodes from a given Bitmap.
     */
    fun decodeQrsFromBitmap(bitmap: Bitmap): List<String> {
        val results = mutableListOf<String>()
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val source = RGBLuminanceSource(width, height, pixels)
        val binaryBitmap = BinaryBitmap(HybridBinarizer(source))

        val qrOnlyHints = EnumMap<DecodeHintType, Any>(DecodeHintType::class.java).apply {
            put(DecodeHintType.POSSIBLE_FORMATS, listOf(BarcodeFormat.QR_CODE))
            put(DecodeHintType.TRY_HARDER, java.lang.Boolean.TRUE)
            put(DecodeHintType.CHARACTER_SET, "UTF-8")
        }

        val allFormatHints = EnumMap<DecodeHintType, Any>(DecodeHintType::class.java).apply {
            put(DecodeHintType.POSSIBLE_FORMATS, ALL_SUPPORTED_FORMATS)
            put(DecodeHintType.TRY_HARDER, java.lang.Boolean.TRUE)
            put(DecodeHintType.CHARACTER_SET, "UTF-8")
        }

        // 1. Try multi-reader first to capture all QR codes if there are multiple on the page
        try {
            val multiReader = QRCodeMultiReader()
            val multiResults = multiReader.decodeMultiple(binaryBitmap, qrOnlyHints)
            for (res in multiResults) {
                val text = res.text?.trim()
                if (!text.isNullOrEmpty() && !results.contains(text)) {
                    results.add(text)
                }
            }
        } catch (_: Exception) {}

        // 2. If multi-reader found nothing, try MultiFormatReader across all 1D/2D formats
        if (results.isEmpty()) {
            val singleReader = MultiFormatReader().apply { setHints(allFormatHints) }
            val candidates = buildList {
                add(binaryBitmap)
                add(BinaryBitmap(GlobalHistogramBinarizer(source)))
                if (source.isRotateSupported) {
                    val rotated = source.rotateCounterClockwise()
                    add(BinaryBitmap(HybridBinarizer(rotated)))
                    add(BinaryBitmap(GlobalHistogramBinarizer(rotated)))
                }
            }
            for (candidate in candidates) {
                try {
                    val singleResult = singleReader.decode(candidate)
                    val text = singleResult.text?.trim()
                    if (!text.isNullOrEmpty()) {
                        results.add(text)
                        break
                    }
                } catch (_: Exception) {
                } finally {
                    singleReader.reset()
                }
            }
        }

        return results
    }

    /**
     * Reads a PDF document from a content URI, renders each page in a background thread,
     * and extracts all QR codes with their respective page numbers.
     */
    suspend fun decodeQrFromPdf(
        context: Context,
        uri: Uri,
        maxPages: Int = 50
    ): List<PdfQrResult> = withContext(Dispatchers.IO) {
        val results = mutableListOf<PdfQrResult>()
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null

        try {
            pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return@withContext emptyList()
            renderer = PdfRenderer(pfd)
            val totalPages = renderer.pageCount
            val pagesToScan = minOf(totalPages, maxPages)

            for (pageIndex in 0 until pagesToScan) {
                var page: PdfRenderer.Page? = null
                var bitmap: Bitmap? = null
                try {
                    page = renderer.openPage(pageIndex)

                    // Render with 2x scaling for high QR barcode recognition accuracy
                    val scaleFactor = 2f
                    val renderWidth = (page.width * scaleFactor).toInt().coerceIn(600, 2400)
                    val renderHeight = (page.height * scaleFactor).toInt().coerceIn(600, 2400)

                    bitmap = Bitmap.createBitmap(renderWidth, renderHeight, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bitmap)
                    canvas.drawColor(Color.WHITE) // Ensure non-transparent white background

                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                    val qrCodes = decodeQrsFromBitmap(bitmap)
                    for (qr in qrCodes) {
                        if (results.none { it.text == qr }) {
                            results.add(PdfQrResult(text = qr, pageNumber = pageIndex + 1))
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    try { bitmap?.recycle() } catch (_: Exception) {}
                    try { page?.close() } catch (_: Exception) {}
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            try { renderer?.close() } catch (_: Exception) {}
            try { pfd?.close() } catch (_: Exception) {}
        }

        results
    }

    /**
     * Decodes a QR code from an Image URI.
     * Downscales overly large images before decoding to avoid OutOfMemoryError.
     */
    suspend fun decodeQrFromImageUri(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val boundsOptions = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            }

            var inSampleSize = 1
            val maxDim = 2048
            if (boundsOptions.outWidth > maxDim || boundsOptions.outHeight > maxDim) {
                val halfWidth = boundsOptions.outWidth / 2
                val halfHeight = boundsOptions.outHeight / 2
                while ((halfWidth / inSampleSize) >= maxDim && (halfHeight / inSampleSize) >= maxDim) {
                    inSampleSize *= 2
                }
            }

            val decodeOptions = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
            }
            val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return@withContext null

            val codes = try {
                decodeQrsFromBitmap(bitmap)
            } finally {
                try { bitmap.recycle() } catch (_: Exception) {}
            }
            codes.firstOrNull()
        } catch (e: Exception) {
            null
        }
    }
}
