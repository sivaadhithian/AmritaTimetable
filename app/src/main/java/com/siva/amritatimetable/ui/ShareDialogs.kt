package com.siva.amritatimetable.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.siva.amritatimetable.core.ShareCodeResult
import com.siva.amritatimetable.core.SharedTimetable
import com.siva.amritatimetable.core.aiImportPrompt
import com.siva.amritatimetable.core.decodeTimetableInput
import com.siva.amritatimetable.core.describeShared
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

private fun clipboard(context: Context) = context.getSystemService(ClipboardManager::class.java)

private fun copyToClipboard(context: Context, text: String) {
    clipboard(context).setPrimaryClip(ClipData.newPlainText("Timetable code", text))
    // Android 13 and newer show their own "Copied" message.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, "Code copied", Toast.LENGTH_SHORT).show()
    }
}

/** What can be added: a photo or screenshot, a PDF, or a spreadsheet / Word / text file of the timetable. */
private val timetableFileTypes = arrayOf(
    "image/*",
    "application/pdf",
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "application/vnd.ms-excel",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "text/*"
)

/**
 * Opens the share sheet with the timetable file and the prompt, so the person can pick ChatGPT, Gemini,
 * Claude or any other app that reads that kind of file. Some apps drop the text that comes with a file,
 * so the prompt is also put on the clipboard. The app cannot press send for them.
 */
private fun sendFileToAi(context: Context, file: Uri) {
    val prompt = aiImportPrompt()
    clipboard(context).setPrimaryClip(ClipData.newPlainText("Timetable prompt", prompt))
    val send = Intent(Intent.ACTION_SEND).apply {
        type = context.contentResolver.getType(file) ?: "*/*"
        putExtra(Intent.EXTRA_STREAM, file)
        putExtra(Intent.EXTRA_TEXT, prompt)
        clipData = ClipData.newRawUri("Timetable file", file)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(Intent.createChooser(send, "Open in ChatGPT, Gemini, Claude…"))
        Toast.makeText(
            context,
            "Prompt copied. If the app doesn't show it, paste it, then send.",
            Toast.LENGTH_LONG
        ).show()
    } catch (e: android.content.ActivityNotFoundException) {
        Toast.makeText(context, "No app found that can open this file.", Toast.LENGTH_LONG).show()
    }
}

private fun readClipboard(context: Context): String =
    clipboard(context).primaryClip
        ?.takeIf { it.itemCount > 0 }
        ?.getItemAt(0)
        ?.coerceToText(context)
        ?.toString()
        .orEmpty()

/**
 * The QR code for a share code, as a black-on-white bitmap, or null when the code holds more than
 * a QR code can (then the person copies the code instead). Error correction is the lowest level so
 * that as much as possible fits.
 */
private fun makeQr(code: String): Bitmap? = try {
    val hints = mapOf(
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L,
        EncodeHintType.MARGIN to 2,
        EncodeHintType.CHARACTER_SET to "UTF-8"
    )
    val matrix: BitMatrix = QRCodeWriter().encode(code, BarcodeFormat.QR_CODE, 0, 0, hints)
    val pixels = IntArray(matrix.width * matrix.height) { i ->
        if (matrix[i % matrix.width, i / matrix.width]) AndroidColor.BLACK else AndroidColor.WHITE
    }
    Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
} catch (e: WriterException) {
    null
}

/** Shows the saved timetable as a QR code to scan, or lets the person copy the code. */
@Composable
fun ShareTimetableDialog(code: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var showQr by remember { mutableStateOf(false) }
    val qr = remember(code, showQr) { if (showQr) makeQr(code) else null }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Share your timetable") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Anyone in your section can scan the QR code or enter the code in " +
                        "Timetable › Edit › Import to get the same classes and course names, plus any " +
                        "dates you changed in the calendar. Your own events and reminders are personal " +
                        "and are not included.",
                    style = MaterialTheme.typography.bodySmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showQr = !showQr }) {
                        Text(if (showQr) "Hide QR" else "Show QR")
                    }
                    OutlinedButton(onClick = { copyToClipboard(context, code) }) { Text("Copy code") }
                }
                if (showQr) {
                    if (qr != null) {
                        // White behind the code, so it scans in dark mode too.
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .background(Color.White)
                                .padding(8.dp)
                        ) {
                            Image(
                                bitmap = qr.asImageBitmap(),
                                contentDescription = "QR code of your timetable",
                                filterQuality = FilterQuality.None,
                                modifier = Modifier.size(260.dp)
                            )
                        }
                    } else {
                        Text(
                            "This timetable has too much in it for a QR code. Use Copy code instead.",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

/**
 * Scan a QR code or enter a code, see what it contains, then import it.
 * currentClasses = how many classes are saved now, so the person is warned before replacing them.
 */
@Composable
fun ImportTimetableDialog(
    currentClasses: Int,
    onDismiss: () -> Unit,
    onImport: (SharedTimetable, Boolean) -> Unit
) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    var entering by remember { mutableStateOf(false) }
    var withCalendar by remember { mutableStateOf(true) }
    val result = remember(text) { if (text.isBlank()) null else decodeTimetableInput(text) }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) sendFileToAi(context, uri)
    }

    fun scan() {
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .enableAutoZoom()
            .build()
        GmsBarcodeScanning.getClient(context, options).startScan()
            .addOnSuccessListener { barcode ->
                text = barcode.rawValue.orEmpty()
                entering = false
            }
            .addOnFailureListener {
                Toast.makeText(context, "Couldn't scan. Try Enter code instead.", Toast.LENGTH_LONG).show()
            }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import a timetable") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Scan the QR code a classmate is showing, or enter the code they sent you.",
                    style = MaterialTheme.typography.bodySmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { scan() }) { Text("Scan QR") }
                    OutlinedButton(onClick = { entering = true }) { Text("Enter code") }
                }

                Text(
                    "No code? Use an AI app: add your timetable as a photo, PDF or file, send it in ChatGPT, " +
                        "Gemini or Claude, copy its reply, then come back and paste it here.",
                    style = MaterialTheme.typography.bodySmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pickFile.launch(timetableFileTypes) }) { Text("Add file → AI app") }
                    OutlinedButton(onClick = {
                        entering = true
                        text = readClipboard(context)
                    }) { Text("Paste AI reply") }
                }

                if (entering) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("AMRT… or the AI's reply") },
                        minLines = 3,
                        maxLines = 6
                    )
                    OutlinedButton(onClick = { text = readClipboard(context) }) { Text("Paste from clipboard") }
                }

                when (result) {
                    null -> Unit
                    is ShareCodeResult.Invalid ->
                        Text(result.reason, color = MaterialTheme.colorScheme.error)
                    is ShareCodeResult.Valid -> {
                        Text(
                            "Ready: ${describeShared(result.timetable)}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (result.timetable.hasCalendar) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = withCalendar, onCheckedChange = { withCalendar = it })
                                Text(
                                    "Also add their events and calendar changes",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                        val calendarNote = if (result.timetable.hasCalendar && withCalendar) {
                            "Their events are added to yours, and their changed dates replace the same dates here."
                        } else {
                            "Your calendar and events stay as they are."
                        }
                        if (currentClasses > 0) {
                            Text(
                                "This replaces your current timetable ($currentClasses classes). " +
                                    "Your reminders stay. $calendarNote",
                                style = MaterialTheme.typography.bodySmall
                            )
                        } else if (result.timetable.hasCalendar) {
                            Text(calendarNote, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            val valid = result as? ShareCodeResult.Valid
            TextButton(
                onClick = { valid?.let { onImport(it.timetable, withCalendar && it.timetable.hasCalendar) } },
                enabled = valid != null
            ) {
                Text(if (currentClasses > 0) "Replace timetable" else "Import")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
