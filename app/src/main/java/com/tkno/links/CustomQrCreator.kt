package com.tkno.links

import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.tkno.links.ui.icon.FormatListBulleted
import com.tkno.links.ui.icon.QrCodeIcon
import com.tkno.links.ui.icon.StyleIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MY_QR_PREFS = "my_qr_prefs"

@Composable
fun CustomQrCreator(
    softBlue: Color,
    borderGrey: Color,
    textMuted: Color
) {
    var selectedType by remember { mutableStateOf<QrCreateType?>(null) }

    BackHandler(enabled = selectedType != null) {
        selectedType = null
    }

    val currentType = selectedType
    if (currentType == null) {
        CustomQrTypeList(
            softBlue = softBlue,
            textMuted = textMuted,
            onTypeSelected = { type ->
                selectedType = type
            }
        )
    } else {
        CustomQrTypeFormScreen(
            type = currentType,
            initialText = "",
            softBlue = softBlue,
            borderGrey = borderGrey,
            textMuted = textMuted,
            onBack = {
                selectedType = null
            }
        )
    }
}

/**
 * Displays QR and barcode creation options in a 2-column capsule grid.
 */
@Composable
fun CustomQrTypeList(
    softBlue: Color,
    textMuted: Color,
    onTypeSelected: (QrCreateType) -> Unit,
    scrollState: ScrollState = rememberScrollState(),
    bottomContentPadding: Dp = 96.dp,
    modifier: Modifier = Modifier
) {
    val qrTypes = remember {
        listOf(
            QrCreateType.TEXT,
            QrCreateType.CONTACT,
            QrCreateType.EMAIL,
            QrCreateType.SMS,
            QrCreateType.GEO,
            QrCreateType.PHONE,
            QrCreateType.CALENDAR,
            QrCreateType.WIFI,
            QrCreateType.MY_QR
        )
    }
    val barcodeTypes = remember {
        QrCreateType.entries.filter { it.isBarcode }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 12.dp)
            .padding(top = 8.dp)
            .navigationBarsPadding()
            .padding(bottom = bottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        QrTypeTwoColumnGrid(
            types = qrTypes,
            softBlue = softBlue,
            onTypeSelected = onTypeSelected
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = stringResource(R.string.qr_other_types),
            color = textMuted,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )

        QrTypeTwoColumnGrid(
            types = barcodeTypes,
            softBlue = softBlue,
            onTypeSelected = onTypeSelected
        )
    }
}

@Composable
private fun QrTypeTwoColumnGrid(
    types: List<QrCreateType>,
    softBlue: Color,
    onTypeSelected: (QrCreateType) -> Unit
) {
    val rows = remember(types) { types.chunked(2) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowItems.forEach { type ->
                    QrTypeListItem(
                        type = type,
                        softBlue = softBlue,
                        onClick = { onTypeSelected(type) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (rowItems.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun QrTypeListItem(
    type: QrCreateType,
    softBlue: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.heightIn(min = 52.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        ) {
            if (type.isBarcode) {
                BarcodeMiniIcon(
                    tint = softBlue,
                    modifier = Modifier.size(18.dp)
                )
            } else {
                Icon(
                    imageVector = qrTypeIcon(type),
                    contentDescription = null,
                    tint = softBlue,
                    modifier = Modifier.size(18.dp)
                )
            }

            Text(
                text = qrTypeLabel(type),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun BarcodeMiniIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val barWidths = listOf(0.14f, 0.08f, 0.16f, 0.08f, 0.14f)
        val gap = 0.08f
        var x = size.width * 0.06f
        val top = size.height * 0.15f
        val h = size.height * 0.70f
        barWidths.forEach { wFrac ->
            val w = size.width * wFrac
            drawRect(
                color = tint,
                topLeft = Offset(x, top),
                size = Size(w, h)
            )
            x += w + size.width * gap
        }
    }
}

@Composable
private fun qrTypeIcon(type: QrCreateType): ImageVector {
    return when (type) {
        QrCreateType.CLIPBOARD -> Icons.Outlined.ContentPaste
        QrCreateType.URL -> Icons.Default.Link
        QrCreateType.TEXT -> Icons.Outlined.TextFields
        QrCreateType.CONTACT -> Icons.Outlined.Person
        QrCreateType.EMAIL -> Icons.Outlined.Email
        QrCreateType.SMS -> Icons.Outlined.Sms
        QrCreateType.GEO -> Icons.Outlined.LocationOn
        QrCreateType.PHONE -> Icons.Outlined.Phone
        QrCreateType.CALENDAR -> Icons.Outlined.CalendarMonth
        QrCreateType.WIFI -> Icons.Outlined.Wifi
        QrCreateType.MY_QR -> Icons.Outlined.Badge
        else -> Icons.Outlined.QrCode2
    }
}

@Composable
private fun qrTypeLabel(type: QrCreateType): String {
    return when (type) {
        QrCreateType.CLIPBOARD -> stringResource(R.string.qr_type_clipboard)
        QrCreateType.URL -> stringResource(R.string.qr_type_url)
        QrCreateType.TEXT -> stringResource(R.string.qr_type_text)
        QrCreateType.CONTACT -> stringResource(R.string.qr_type_contact)
        QrCreateType.EMAIL -> stringResource(R.string.qr_type_email)
        QrCreateType.SMS -> stringResource(R.string.qr_type_sms)
        QrCreateType.GEO -> stringResource(R.string.qr_type_geo)
        QrCreateType.PHONE -> stringResource(R.string.qr_type_phone)
        QrCreateType.CALENDAR -> stringResource(R.string.qr_type_calendar)
        QrCreateType.WIFI -> stringResource(R.string.qr_type_wifi)
        QrCreateType.MY_QR -> stringResource(R.string.qr_type_my_qr)
        QrCreateType.EAN_8 -> "EAN_8"
        QrCreateType.EAN_13 -> "EAN_13"
        QrCreateType.UPC_E -> "UPC_E"
        QrCreateType.UPC_A -> "UPC_A"
        QrCreateType.CODE_39 -> "CODE_39"
        QrCreateType.CODE_93 -> "CODE_93"
        QrCreateType.CODE_128 -> "CODE_128"
        QrCreateType.ITF -> "ITF"
        QrCreateType.PDF_417 -> "PDF_417"
        QrCreateType.CODABAR -> "CODABAR"
        QrCreateType.DATA_MATRIX -> "DATA_MATRIX"
        QrCreateType.AZTEC -> "AZTEC"
        QrCreateType.ISBN -> "ISBN"
        QrCreateType.ISSN -> "ISSN"
        QrCreateType.GS1_128 -> "GS1-128"
        QrCreateType.ITF_14 -> "ITF-14"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomQrTypeFormScreen(
    type: QrCreateType,
    initialText: String = "",
    softBlue: Color,
    borderGrey: Color,
    textMuted: Color,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val prefs = remember { context.getSharedPreferences(MY_QR_PREFS, Context.MODE_PRIVATE) }

    // Single-field / Barcode input
    var singleInput by remember(type, initialText) { mutableStateOf(initialText) }

    // Contact / My QR fields
    var fullName by remember(type) { mutableStateOf(if (type == QrCreateType.MY_QR) prefs.getString("full_name", "").orEmpty() else "") }
    var organization by remember(type) { mutableStateOf(if (type == QrCreateType.MY_QR) prefs.getString("organization", "").orEmpty() else "") }
    var address by remember(type) { mutableStateOf(if (type == QrCreateType.MY_QR) prefs.getString("address", "").orEmpty() else "") }
    var contactPhone by remember(type) { mutableStateOf(if (type == QrCreateType.MY_QR) prefs.getString("phone", "").orEmpty() else "") }
    var contactEmail by remember(type) { mutableStateOf(if (type == QrCreateType.MY_QR) prefs.getString("email", "").orEmpty() else "") }
    var notes by remember(type) { mutableStateOf(if (type == QrCreateType.MY_QR) prefs.getString("notes", "").orEmpty() else "") }
    var isEditingMyQr by remember(type) {
        mutableStateOf(
            type != QrCreateType.MY_QR ||
                listOf(fullName, organization, address, contactPhone, contactEmail, notes).all { it.isBlank() }
        )
    }

    // Email fields
    var emailTo by remember(type) { mutableStateOf("") }
    var emailSubject by remember(type) { mutableStateOf("") }
    var emailBody by remember(type) { mutableStateOf("") }

    // SMS fields
    var smsPhone by remember(type) { mutableStateOf("") }
    var smsMessage by remember(type) { mutableStateOf("") }

    // Geo fields
    var geoLat by remember(type) { mutableStateOf("") }
    var geoLng by remember(type) { mutableStateOf("") }
    var geoQuery by remember(type) { mutableStateOf("") }

    // Calendar fields
    var calEventName by remember(type) { mutableStateOf("") }
    var calStart by remember(type) { mutableStateOf("") }
    var calEnd by remember(type) { mutableStateOf("") }
    var calAllDay by remember(type) { mutableStateOf(false) }
    var calLocation by remember(type) { mutableStateOf("") }
    var calDescription by remember(type) { mutableStateOf("") }

    // Wifi fields
    var wifiSsid by remember(type) { mutableStateOf("") }
    var wifiPassword by remember(type) { mutableStateOf("") }
    var wifiEncryption by remember(type) { mutableStateOf("WPA/WPA2") }
    var wifiMenuExpanded by remember { mutableStateOf(false) }
    var wifiHidden by remember(type) { mutableStateOf(false) }

    // Visual & Export State
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var barcodeError by remember { mutableStateOf<String?>(null) }
    var selectedColor by remember { mutableStateOf(QrColor.BLACK) }
    var dotsStyle by remember { mutableStateOf(QrDotsStyle.SQUARE) }
    var markerBorder by remember { mutableStateOf(QrMarkerBorder.SQUARE) }
    var markerCenter by remember { mutableStateOf(QrMarkerCenter.SQUARE) }
    var exportFormat by remember { mutableStateOf(QrExportFormat.PNG) }
    var showFormatDialog by remember { mutableStateOf(false) }
    var showColorPanel by remember { mutableStateOf(false) }
    var showStylePanel by remember { mutableStateOf(false) }

    val payload = remember(
        type, singleInput,
        fullName, organization, address, contactPhone, contactEmail, notes,
        emailTo, emailSubject, emailBody,
        smsPhone, smsMessage,
        geoLat, geoLng, geoQuery,
        calEventName, calStart, calEnd, calAllDay, calLocation, calDescription,
        wifiSsid, wifiPassword, wifiEncryption, wifiHidden
    ) {
        when (type) {
            QrCreateType.CLIPBOARD, QrCreateType.URL, QrCreateType.TEXT -> singleInput.trim()
            QrCreateType.CONTACT, QrCreateType.MY_QR -> QrGenerator.buildVCard(fullName, organization, address, contactPhone, contactEmail, notes)
            QrCreateType.EMAIL -> QrGenerator.buildEmailUri(emailTo, emailSubject, emailBody)
            QrCreateType.SMS -> QrGenerator.buildSmsUri(smsPhone, smsMessage)
            QrCreateType.GEO -> QrGenerator.buildGeoUri(geoLat, geoLng, geoQuery)
            QrCreateType.PHONE -> QrGenerator.buildPhoneUri(singleInput)
            QrCreateType.CALENDAR -> QrGenerator.buildCalendarEvent(calEventName, calStart, calEnd, calAllDay, calLocation, calDescription)
            QrCreateType.WIFI -> QrGenerator.buildWifiPayload(wifiSsid, wifiPassword, wifiEncryption, wifiHidden)
            QrCreateType.ISBN, QrCreateType.ISSN, QrCreateType.ITF_14 -> singleInput.replace("-", "").replace(" ", "").trim()
            else -> singleInput.trim()
        }
    }

    LaunchedEffect(type, payload, selectedColor, dotsStyle, markerBorder, markerCenter) {
        if (payload.isEmpty()) {
            qrBitmap = null
            barcodeError = null
            return@LaunchedEffect
        }
        if (type.isBarcode) {
            val result = withContext(Dispatchers.Default) {
                QrGenerator.generateBarcode(
                    text = payload,
                    format = type.barcodeFormat,
                    color = selectedColor,
                    width = if (type.is1DBarcode) 900 else 512,
                    height = if (type.is1DBarcode) 360 else 512
                )
            }
            qrBitmap = result.getOrNull()
            barcodeError = result.exceptionOrNull()?.message
        } else {
            barcodeError = null
            qrBitmap = withContext(Dispatchers.Default) {
                QrGenerator.generate(
                    text = payload,
                    size = 512,
                    color = selectedColor,
                    dotsStyle = dotsStyle,
                    markerBorder = markerBorder,
                    markerCenter = markerCenter
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
            .navigationBarsPadding()
            .padding(bottom = 24.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header Row with Back, Type Icon + Label, and optional Save/Edit for My QR (same level as History / Scan QR Code)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 28.dp, bottom = 12.dp)
                .height(48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (type.isBarcode) {
                    BarcodeMiniIcon(tint = softBlue, modifier = Modifier.size(22.dp))
                } else {
                    Icon(
                        imageVector = qrTypeIcon(type),
                        contentDescription = null,
                        tint = softBlue,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = qrTypeLabel(type),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (type == QrCreateType.MY_QR) {
                if (isEditingMyQr) {
                    IconButton(
                        onClick = {
                            prefs.edit()
                                .putString("full_name", fullName.trim())
                                .putString("organization", organization.trim())
                                .putString("address", address.trim())
                                .putString("phone", contactPhone.trim())
                                .putString("email", contactEmail.trim())
                                .putString("notes", notes.trim())
                                .apply()
                            isEditingMyQr = false
                            keyboardController?.hide()
                            Toast.makeText(context, context.getString(R.string.my_qr_saved), Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = stringResource(R.string.save),
                            tint = softBlue
                        )
                    }
                } else {
                    IconButton(onClick = { isEditingMyQr = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Edit",
                            tint = softBlue
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Form Fields per Type
        if (type != QrCreateType.MY_QR || isEditingMyQr) {
            when (type) {
                QrCreateType.URL -> {
                    CapsuleField(
                        value = singleInput,
                        onValueChange = { singleInput = it },
                        label = stringResource(R.string.qr_type_url),
                        placeholder = "https://example.com",
                        keyboardType = KeyboardType.Uri,
                        softBlue = softBlue,
                        borderGrey = borderGrey,
                        onPaste = {
                            clipboardManager.getText()?.text?.let { if (it.isNotBlank()) singleInput = it }
                        }
                    )
                }
                QrCreateType.TEXT, QrCreateType.CLIPBOARD -> {
                    MultilineField(
                        value = singleInput,
                        onValueChange = { singleInput = it },
                        label = stringResource(R.string.qr_type_text),
                        placeholder = stringResource(R.string.enter_text_or_url),
                        softBlue = softBlue,
                        borderGrey = borderGrey
                    )
                }
                QrCreateType.PHONE -> {
                    CapsuleField(
                        value = singleInput,
                        onValueChange = { singleInput = it },
                        label = stringResource(R.string.qr_field_phone),
                        placeholder = "+1234567890",
                        keyboardType = KeyboardType.Phone,
                        softBlue = softBlue,
                        borderGrey = borderGrey,
                        onPaste = {
                            clipboardManager.getText()?.text?.let { if (it.isNotBlank()) singleInput = it }
                        }
                    )
                }
                QrCreateType.CONTACT, QrCreateType.MY_QR -> {
                    if (type == QrCreateType.MY_QR) {
                        Text(
                            text = stringResource(R.string.my_qr_desc),
                            color = textMuted,
                            fontSize = 13.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CapsuleField(fullName, { fullName = it }, stringResource(R.string.qr_field_full_name), "", KeyboardType.Text, softBlue, borderGrey)
                        CapsuleField(organization, { organization = it }, stringResource(R.string.qr_field_organization), "", KeyboardType.Text, softBlue, borderGrey)
                        CapsuleField(address, { address = it }, stringResource(R.string.qr_field_address), "", KeyboardType.Text, softBlue, borderGrey)
                        CapsuleField(contactPhone, { contactPhone = it }, stringResource(R.string.qr_field_phone), "", KeyboardType.Phone, softBlue, borderGrey)
                        CapsuleField(contactEmail, { contactEmail = it }, stringResource(R.string.qr_field_email), "", KeyboardType.Email, softBlue, borderGrey)
                        MultilineField(notes, { notes = it }, stringResource(R.string.qr_field_notes), "", softBlue, borderGrey)
                    }
                }
                QrCreateType.EMAIL -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CapsuleField(emailTo, { emailTo = it }, stringResource(R.string.qr_field_email), "name@example.com", KeyboardType.Email, softBlue, borderGrey)
                        CapsuleField(emailSubject, { emailSubject = it }, stringResource(R.string.qr_field_subject), "", KeyboardType.Text, softBlue, borderGrey)
                        MultilineField(emailBody, { emailBody = it }, stringResource(R.string.qr_field_body), "", softBlue, borderGrey)
                    }
                }
                QrCreateType.SMS -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CapsuleField(smsPhone, { smsPhone = it }, stringResource(R.string.qr_field_phone), "+1234567890", KeyboardType.Phone, softBlue, borderGrey)
                        MultilineField(smsMessage, { smsMessage = it }, stringResource(R.string.qr_field_message), "", softBlue, borderGrey)
                    }
                }
                QrCreateType.GEO -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CapsuleField(geoLat, { geoLat = it }, stringResource(R.string.qr_field_latitude), "37.7749", KeyboardType.Decimal, softBlue, borderGrey)
                        CapsuleField(geoLng, { geoLng = it }, stringResource(R.string.qr_field_longitude), "-122.4194", KeyboardType.Decimal, softBlue, borderGrey)
                        CapsuleField(geoQuery, { geoQuery = it }, stringResource(R.string.qr_field_query), "", KeyboardType.Text, softBlue, borderGrey)
                    }
                }
                QrCreateType.CALENDAR -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CapsuleField(calEventName, { calEventName = it }, stringResource(R.string.qr_field_event_name), "", KeyboardType.Text, softBlue, borderGrey)
                        CapsuleField(calStart, { calStart = it }, stringResource(R.string.qr_field_start), "2026-12-01 09:00", KeyboardType.Text, softBlue, borderGrey)
                        CapsuleField(calEnd, { calEnd = it }, stringResource(R.string.qr_field_end), "2026-12-01 10:00", KeyboardType.Text, softBlue, borderGrey)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { calAllDay = !calAllDay }
                        ) {
                            Checkbox(checked = calAllDay, onCheckedChange = { calAllDay = it })
                            Text(text = stringResource(R.string.qr_field_all_day), color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                        }
                        CapsuleField(calLocation, { calLocation = it }, stringResource(R.string.qr_field_location), "", KeyboardType.Text, softBlue, borderGrey)
                        MultilineField(calDescription, { calDescription = it }, stringResource(R.string.qr_field_description), "", softBlue, borderGrey)
                    }
                }
                QrCreateType.WIFI -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CapsuleField(wifiSsid, { wifiSsid = it }, stringResource(R.string.qr_field_ssid), "", KeyboardType.Text, softBlue, borderGrey)
                        if (wifiEncryption != "None") {
                            CapsuleField(wifiPassword, { wifiPassword = it }, stringResource(R.string.qr_field_password), "", KeyboardType.Password, softBlue, borderGrey)
                        }
                        ExposedDropdownMenuBox(
                            expanded = wifiMenuExpanded,
                            onExpandedChange = { wifiMenuExpanded = !wifiMenuExpanded }
                        ) {
                            OutlinedTextField(
                                value = wifiEncryption,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(stringResource(R.string.qr_field_security)) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = wifiMenuExpanded) },
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            )
                            ExposedDropdownMenu(
                                expanded = wifiMenuExpanded,
                                onDismissRequest = { wifiMenuExpanded = false },
                                shape = RoundedCornerShape(16.dp),
                            ) {
                                listOf("WPA/WPA2", "WEP", "None").forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option) },
                                        onClick = {
                                            wifiEncryption = option
                                            wifiMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { wifiHidden = !wifiHidden }
                        ) {
                            Checkbox(checked = wifiHidden, onCheckedChange = { wifiHidden = it })
                            Text(text = stringResource(R.string.qr_field_hidden), color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                        }
                    }
                }
                else -> {
                    // Barcodes
                    val isNumeric = type in listOf(
                        QrCreateType.EAN_8, QrCreateType.EAN_13, QrCreateType.UPC_E,
                        QrCreateType.UPC_A, QrCreateType.ITF, QrCreateType.ISBN,
                        QrCreateType.ISSN, QrCreateType.ITF_14
                    )
                    CapsuleField(
                        value = singleInput,
                        onValueChange = { singleInput = it },
                        label = qrTypeLabel(type),
                        placeholder = barcodePlaceholder(type),
                        keyboardType = if (isNumeric) KeyboardType.Number else KeyboardType.Ascii,
                        softBlue = softBlue,
                        borderGrey = borderGrey,
                        isError = barcodeError != null,
                        supportingText = barcodeError,
                        onPaste = {
                            clipboardManager.getText()?.text?.let { if (it.isNotBlank()) singleInput = it }
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Preview Box
        val isWidePreview = type.is1DBarcode || type.barcodeFormat == BarcodeFormat.PDF_417
        Box(
            modifier = if (isWidePreview) {
                Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .background(
                        if (qrBitmap != null) Color.White else MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(16.dp)
                    )
                    .padding(16.dp)
            } else {
                Modifier
                    .size(260.dp)
                    .background(
                        if (qrBitmap != null) Color.White else MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(16.dp)
                    )
                    .padding(16.dp)
            },
            contentAlignment = Alignment.Center
        ) {
            val bitmap = qrBitmap
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = qrTypeLabel(type),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (type.isBarcode) {
                        BarcodeMiniIcon(tint = softBlue, modifier = Modifier.size(44.dp))
                    } else {
                        Icon(
                            imageVector = QrCodeIcon,
                            contentDescription = null,
                            tint = softBlue,
                            modifier = Modifier.size(48.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(verticalArrangement = Arrangement.Center) {
                        Text(
                            text = stringResource(R.string.enter_text_above),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 18.sp
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.to_generate_qr_code),
                            color = textMuted,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }

        // Color Panel
        AnimatedVisibility(
            visible = showColorPanel && qrBitmap != null,
            enter = expandVertically(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
            exit = shrinkVertically(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut()
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .padding(top = 16.dp),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 4.dp
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Palette,
                                contentDescription = null,
                                tint = softBlue,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.colors),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(
                            onClick = { showColorPanel = false },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = textMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QrColor.entries.forEach { col ->
                            QrColorSwatch(
                                color = col,
                                isSelected = selectedColor == col,
                                onClick = { selectedColor = col }
                            )
                        }
                    }
                }
            }
        }

        // Style Panel (QR Code only)
        AnimatedVisibility(
            visible = showStylePanel && qrBitmap != null && !type.isBarcode,
            enter = expandVertically(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
            exit = shrinkVertically(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut()
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .padding(top = 16.dp),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 4.dp
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = StyleIcon,
                                contentDescription = null,
                                tint = softBlue,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.style),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(
                            onClick = { showStylePanel = false },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = textMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.dots),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            QrDotsStyle.entries.forEach { style ->
                                QrStyleTile(
                                    isSelected = dotsStyle == style,
                                    onClick = { dotsStyle = style }
                                ) { tint ->
                                    DotsPreview(style = style, tint = tint, modifier = Modifier.size(28.dp))
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.marker_border),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            QrMarkerBorder.entries.forEach { border ->
                                QrStyleTile(
                                    isSelected = markerBorder == border,
                                    onClick = { markerBorder = border }
                                ) { tint ->
                                    MarkerBorderPreview(border = border, tint = tint, modifier = Modifier.size(28.dp))
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.marker_center),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            QrMarkerCenter.entries.forEach { center ->
                                QrStyleTile(
                                    isSelected = markerCenter == center,
                                    onClick = { markerCenter = center }
                                ) { tint ->
                                    MarkerCenterPreview(center = center, tint = tint, modifier = Modifier.size(28.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Actions Row
        val saveCoroutineScope = rememberCoroutineScope()
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val currentBitmap = qrBitmap
                        if (currentBitmap != null) {
                            saveCoroutineScope.launch {
                                val highRes = withContext(Dispatchers.Default) {
                                    if (type.isBarcode) {
                                        QrGenerator.generateBarcode(
                                            text = payload,
                                            format = type.barcodeFormat,
                                            color = selectedColor,
                                            width = if (type.is1DBarcode) 1400 else 1024,
                                            height = if (type.is1DBarcode) 520 else 1024
                                        ).getOrNull()
                                    } else {
                                        QrGenerator.generate(
                                            text = payload,
                                            size = 1024,
                                            color = selectedColor,
                                            dotsStyle = dotsStyle,
                                            markerBorder = markerBorder,
                                            markerCenter = markerCenter
                                        )
                                    }
                                } ?: currentBitmap
                                QrGenerator.saveQr(
                                    context = context,
                                    bitmap = highRes,
                                    format = exportFormat,
                                    text = payload,
                                    color = selectedColor,
                                    dotsStyle = dotsStyle,
                                    markerBorder = markerBorder,
                                    markerCenter = markerCenter,
                                    barcodeFormat = type.barcodeFormat
                                )
                            }
                        }
                    },
                    enabled = qrBitmap != null,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        disabledContainerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                        disabledContentColor = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.35f)
                    ),
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Download,
                        contentDescription = null,
                        modifier = Modifier
                            .size(20.dp)
                            .padding(end = 6.dp)
                    )
                    Text(
                        text = stringResource(R.string.save_qr),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                // Color Button
                FilledIconButton(
                    onClick = {
                        if (qrBitmap != null) {
                            showColorPanel = !showColorPanel
                            if (showColorPanel) showStylePanel = false
                        }
                    },
                    enabled = qrBitmap != null,
                    modifier = Modifier.size(40.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (showColorPanel) softBlue else MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = if (showColorPanel) Color.White else MaterialTheme.colorScheme.onSecondaryContainer,
                        disabledContainerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                        disabledContentColor = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.35f)
                    )
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Palette,
                        contentDescription = stringResource(R.string.colors),
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Style Button (QR Code only)
                if (!type.isBarcode) {
                    FilledIconButton(
                        onClick = {
                            if (qrBitmap != null) {
                                showStylePanel = !showStylePanel
                                if (showStylePanel) showColorPanel = false
                            }
                        },
                        enabled = qrBitmap != null,
                        modifier = Modifier.size(40.dp),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (showStylePanel) softBlue else MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = if (showStylePanel) Color.White else MaterialTheme.colorScheme.onSecondaryContainer,
                            disabledContainerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                            disabledContentColor = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.35f)
                        )
                    ) {
                        Icon(
                            imageVector = StyleIcon,
                            contentDescription = stringResource(R.string.style),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Format Button
                FilledIconButton(
                    onClick = {
                        if (qrBitmap != null) showFormatDialog = true
                    },
                    enabled = qrBitmap != null,
                    modifier = Modifier.size(40.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        disabledContainerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                        disabledContentColor = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.35f)
                    )
                ) {
                    Icon(
                        imageVector = FormatListBulleted,
                        contentDescription = stringResource(R.string.export_format),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        if (showFormatDialog) {
            FormatSelectionDialog(
                currentFormat = exportFormat,
                onFormatSelected = { exportFormat = it },
                onDismissRequest = { showFormatDialog = false },
                softBlue = softBlue
            )
        }

        Spacer(modifier = Modifier.height(80.dp))
    }
}

@Composable
private fun CapsuleField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    keyboardType: KeyboardType,
    softBlue: Color,
    borderGrey: Color,
    isError: Boolean = false,
    supportingText: String? = null,
    onPaste: (() -> Unit)? = null
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = if (placeholder.isNotEmpty()) ({ Text(placeholder) }) else null,
        singleLine = true,
        isError = isError,
        supportingText = if (supportingText != null) ({ Text(supportingText) }) else null,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(
            onDone = { keyboardController?.hide() }
        ),
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(Icons.Default.Clear, contentDescription = "Clear", tint = softBlue)
                }
            } else if (onPaste != null) {
                IconButton(onClick = onPaste) {
                    Icon(Icons.Outlined.ContentPaste, contentDescription = "Paste", tint = softBlue)
                }
            }
        },
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = softBlue,
            unfocusedBorderColor = borderGrey,
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent
        ),
        shape = RoundedCornerShape(50),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun MultilineField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    softBlue: Color,
    borderGrey: Color
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = if (placeholder.isNotEmpty()) ({ Text(placeholder) }) else null,
        minLines = 3,
        maxLines = 6,
        trailingIcon = if (value.isNotEmpty()) {
            {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(Icons.Default.Clear, contentDescription = "Clear", tint = softBlue)
                }
            }
        } else null,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = softBlue,
            unfocusedBorderColor = borderGrey,
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent
        ),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    )
}

private fun barcodePlaceholder(type: QrCreateType): String {
    return when (type) {
        QrCreateType.EAN_8 -> "12345670"
        QrCreateType.EAN_13 -> "1234567890128"
        QrCreateType.UPC_E -> "01234565"
        QrCreateType.UPC_A -> "012345678905"
        QrCreateType.ITF -> "12345678"
        QrCreateType.CODE_39 -> "CODE-39"
        QrCreateType.CODE_93 -> "CODE-93"
        QrCreateType.CODE_128 -> "Code 128"
        QrCreateType.CODABAR -> "A12345B"
        QrCreateType.ISBN -> "9780140449136"
        QrCreateType.ISSN -> "9771234567003"
        QrCreateType.GS1_128 -> "(01)01234567890128"
        QrCreateType.ITF_14 -> "12345678901231"
        else -> "Hello"
    }
}
