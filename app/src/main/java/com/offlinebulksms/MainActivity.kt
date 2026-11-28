package com.offlinebulksms

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.telephony.SubscriptionManager
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.apache.poi.ss.usermodel.WorkbookFactory
import java.io.BufferedReader
import java.io.InputStreamReader

class MainActivity : Activity() {
    private val contacts = arrayListOf<ContactItem>()
    private lateinit var listText: TextView
    private lateinit var simSpinner: Spinner
    private lateinit var messageBox: EditText
    private lateinit var delayBox: EditText
    private lateinit var consentBox: CheckBox
    private lateinit var counters: TextView
    private var subscriptions: List<android.telephony.SubscriptionInfo> = emptyList()
    private val pickFile = 2001
    private val requestPerms = 2002

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        refreshSims()
        requestNeededPermissions()
    }

    private fun buildUi() {
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 24, 22, 18)
            setBackgroundColor(0xFF0B1220.toInt())
        }
        fun label(text: String, size: Float = 15f) = TextView(this).apply {
            this.text = text; textSize = size; setTextColor(0xFFEAF2FF.toInt())
            setPadding(0, 8, 0, 8)
        }
        val title = label("OFFLINE BULK SMS", 24f).apply { setTextColor(0xFF39D6C5.toInt()) }
        outer.addView(title)
        outer.addView(label("Import contacts • Select SIM • Manage campaign"))
        val importBtn = Button(this).apply { text = "IMPORT EXCEL / CSV"; setOnClickListener { openFilePicker() } }
        outer.addView(importBtn)
        outer.addView(label("SIM নির্বাচন"))
        simSpinner = Spinner(this)
        outer.addView(simSpinner)
        outer.addView(label("SMS Message  (নামের জন্য {name} ব্যবহার করুন)"))
        messageBox = EditText(this).apply {
            hint = "আপনার বার্তা লিখুন"; minLines = 3; gravity = Gravity.TOP
            setTextColor(0xFFFFFFFF.toInt()); setHintTextColor(0xFF9AA9BD.toInt())
            setBackgroundColor(0xFF1B2940.toInt())
        }
        outer.addView(messageBox)
        outer.addView(label("প্রতি SMS-এর বিরতি (সেকেন্ড)"))
        delayBox = EditText(this).apply { setText("5"); inputType = 2; setTextColor(0xFFFFFFFF.toInt()) }
        outer.addView(delayBox)
        consentBox = CheckBox(this).apply {
            text = "আমি নিশ্চিত করছি, তালিকার প্রতিটি প্রাপক SMS পাওয়ার সম্মতি দিয়েছেন"
            setTextColor(0xFFEAF2FF.toInt())
        }
        outer.addView(consentBox)
        counters = label("মোট: 0   সফল: 0   ব্যর্থ: 0")
        outer.addView(counters)
        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        buttons.addView(Button(this).apply { text = "START"; setOnClickListener { startCampaign() } },
            LinearLayout.LayoutParams(0, -2, 1f))
        buttons.addView(Button(this).apply { text = "CANCEL"; setOnClickListener { stopCampaign() } },
            LinearLayout.LayoutParams(0, -2, 1f))
        outer.addView(buttons)
        outer.addView(label("Contact list (format: name, phone, consent=yes)"))
        listText = label("No contacts imported")
        val scroll = ScrollView(this).apply { addView(listText) }
        outer.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(outer)
    }

    private fun requestNeededPermissions() {
        val perms = mutableListOf(Manifest.permission.SEND_SMS, Manifest.permission.READ_PHONE_STATE)
        if (Build.VERSION.SDK_INT >= 33) perms.add(Manifest.permission.POST_NOTIFICATIONS)
        val missing = perms.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) ActivityCompat.requestPermissions(this, missing.toTypedArray(), requestPerms)
    }

    private fun refreshSims() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            simSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listOf("Permission required"))
            return
        }
        try {
            subscriptions = getSystemService(SubscriptionManager::class.java).activeSubscriptionInfoList ?: emptyList()
            val labels = subscriptions.map { "SIM ${it.simSlotIndex + 1} — ${it.displayName}" }
            simSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels.ifEmpty { listOf("No active SIM") })
        } catch (_: Exception) {
            simSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listOf("SIM unavailable"))
        }
    }

    private fun openFilePicker() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(
                "text/csv", "text/comma-separated-values", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            ))
        }
        startActivityForResult(i, pickFile)
    }

    @Deprecated("Deprecated by platform API; retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == pickFile && resultCode == RESULT_OK) {
            data?.data?.let { uri ->
                try {
                    val imported = if (uri.toString().lowercase().endsWith(".csv")) readCsv(uri) else readExcel(uri)
                    contacts.clear(); contacts.addAll(imported)
                    renderContacts()
                } catch (e: Exception) {
                    Toast.makeText(this, "Import failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun readCsv(uri: Uri): List<ContactItem> {
        val rows = mutableListOf<ContactItem>()
        contentResolver.openInputStream(uri).use { stream ->
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).useLines { lines ->
                lines.drop(1).forEach { line ->
                    val cols = line.split(",").map { it.trim().trim('"') }
                    if (cols.size >= 3) addContact(rows, cols.getOrElse(0) { "" }, cols.getOrElse(1) { "" }, cols.getOrElse(2) { "" })
                }
            }
        }
        return rows
    }

    private fun readExcel(uri: Uri): List<ContactItem> {
        val rows = mutableListOf<ContactItem>()
        contentResolver.openInputStream(uri).use { stream ->
            val workbook = WorkbookFactory.create(stream)
            val sheet = workbook.getSheetAt(0)
            for (i in 1..sheet.lastRowNum) {
                val row = sheet.getRow(i) ?: continue
                val name = row.getCell(0)?.toString().orEmpty()
                val phone = row.getCell(1)?.toString().orEmpty().substringBefore(".")
                val consent = row.getCell(2)?.toString().orEmpty()
                addContact(rows, name, phone, consent)
            }
            workbook.close()
        }
        return rows
    }

    private fun addContact(out: MutableList<ContactItem>, name: String, rawPhone: String, consent: String) {
        val phone = BangladeshPhone.normalize(rawPhone) ?: return
        val yes = consent.equals("yes", true) || consent.equals("হ্যাঁ") || consent == "1" || consent.equals("true", true)
        if (out.none { it.phone == phone }) out.add(ContactItem(name.ifBlank { "প্রাপক" }, phone, yes))
    }

    private fun renderContacts() {
        listText.text = contacts.mapIndexed { i, c -> "${i + 1}. ${c.name}  ${c.phone}  | ${if (c.consented) "Consented" else "Not consented"} | ${c.status}" }
            .joinToString("\n").ifBlank { "No valid contacts. Required columns: name, phone, consent" }
        counters.text = "মোট: ${contacts.size}   সফল: ${SmsForegroundService.successCount}   ব্যর্থ: ${SmsForegroundService.failedCount}"
    }

    private fun startCampaign() {
        if (!consentBox.isChecked) { toast("প্রাপকের সম্মতি নিশ্চিত করুন"); return }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            requestNeededPermissions(); return
        }
        val sub = subscriptions.getOrNull(simSpinner.selectedItemPosition)
        if (sub == null) { toast("সক্রিয় SIM পাওয়া যায়নি"); return }
        val msg = messageBox.text.toString().trim()
        if (msg.isBlank()) { toast("SMS লিখুন"); return }
        if (contacts.none { it.consented && it.status == "Pending" }) { toast("সম্মতিপ্রাপ্ত Pending নম্বর নেই"); return }
        val delay = (delayBox.text.toString().toLongOrNull() ?: 5L).coerceIn(1L, 600L)
        val i = Intent(this, SmsForegroundService::class.java).apply {
            action = SmsForegroundService.ACTION_START
            putExtra("contacts", ArrayList(contacts))
            putExtra("message", msg)
            putExtra("subId", sub.subscriptionId)
            putExtra("delayMs", delay * 1000)
        }
        ContextCompat.startForegroundService(this, i)
        toast("Campaign started")
    }

    private fun stopCampaign() {
        startService(Intent(this, SmsForegroundService::class.java).setAction(SmsForegroundService.ACTION_STOP))
        toast("Cancel requested")
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
