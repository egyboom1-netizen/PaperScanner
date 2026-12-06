package com.example.paperscanner

import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import android.widget.Toast
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.example.paperscanner.databinding.ActivityMainBinding
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var currentPdf: File? = null

    private val scannerLauncher =
        registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
                if (scanResult != null) handleScanResult(scanResult)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnScan.setOnClickListener { startScan() }
        binding.btnShare.setOnClickListener { sharePdf() }
        binding.btnSave.setOnClickListener { savePdfToDownloads() }
    }

    private fun startScan() {
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(30)
            .setResultFormats(
                GmsDocumentScannerOptions.RESULT_FORMAT_JPEG,
                GmsDocumentScannerOptions.RESULT_FORMAT_PDF
            )
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()

        GmsDocumentScanning.getClient(options)
            .getStartScanIntent(this)
            .addOnSuccessListener { intentSender ->
                scannerLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, getString(R.string.scan_failed, e.message), Toast.LENGTH_LONG).show()
            }
    }

    private fun handleScanResult(result: GmsDocumentScanningResult) {
        val pages = result.pages.orEmpty()
        if (pages.isNotEmpty()) {
            binding.preview.setImageURI(pages[0].imageUri)
            binding.preview.visibility = View.VISIBLE
            binding.emptyText.visibility = View.GONE
            binding.pageCount.text = getString(R.string.page_count, pages.size)
            binding.pageCount.visibility = View.VISIBLE
        }

        val pdfUri = result.pdf?.uri
        if (pdfUri != null) {
            val name = "Scan_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".pdf"
            val dir = File(cacheDir, "scans").apply { mkdirs() }
            val outFile = File(dir, name)
            contentResolver.openInputStream(pdfUri)?.use { input ->
                outFile.outputStream().use { output -> input.copyTo(output) }
            }
            currentPdf = outFile
            binding.actions.visibility = View.VISIBLE
        }
    }

    private fun sharePdf() {
        val file = currentPdf ?: return
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, getString(R.string.share)))
    }

    private fun savePdfToDownloads() {
        val file = currentPdf ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, file.name)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(MediaStore.Downloads.RELATIVE_PATH, "Download/PaperScanner")
            }
            val target: Uri? = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (target != null) {
                contentResolver.openOutputStream(target)?.use { out ->
                    file.inputStream().use { it.copyTo(out) }
                }
                Toast.makeText(this, R.string.saved, Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this, R.string.save_failed, Toast.LENGTH_LONG).show()
            }
        } else {
            sharePdf()
        }
    }
}
