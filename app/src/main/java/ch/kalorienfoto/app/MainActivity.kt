package ch.kalorienfoto.app

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.MealType
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Mass
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    companion object {
        private const val MAX_EDGE = 1568
        private const val DEFAULT_MODEL = "claude-sonnet-5-5"
        private const val HC_PACKAGE = "com.google.android.apps.healthdata"
    }

    private val writePermission = HealthPermission.getWritePermission(NutritionRecord::class)
    private val readPermission = HealthPermission.getReadPermission(NutritionRecord::class)
    private val hcPermissions = setOf(writePermission, readPermission)

    private val mealTypes = listOf(
        "Frühstück" to MealType.MEAL_TYPE_BREAKFAST,
        "Mittagessen" to MealType.MEAL_TYPE_LUNCH,
        "Abendessen" to MealType.MEAL_TYPE_DINNER,
        "Snack" to MealType.MEAL_TYPE_SNACK,
    )

    private val prefs by lazy { getSharedPreferences("einstellungen", MODE_PRIVATE) }
    private var healthClient: HealthConnectClient? = null
    private var imageBase64: String? = null
    private var busy = false

    private lateinit var settingsBox: LinearLayout
    private lateinit var keyInput: EditText
    private lateinit var modelInput: EditText
    private lateinit var autoSaveBox: CheckBox
    private lateinit var permButton: Button
    private lateinit var todayText: TextView
    private lateinit var preview: ImageView
    private lateinit var hintInput: EditText
    private lateinit var analyzeButton: Button
    private lateinit var nameInput: EditText
    private lateinit var kcalInput: EditText
    private lateinit var proteinInput: EditText
    private lateinit var carbsInput: EditText
    private lateinit var fatInput: EditText
    private lateinit var mealSpinner: Spinner
    private lateinit var saveButton: Button
    private lateinit var statusText: TextView

    private val permissionLauncher = registerForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        if (granted.contains(writePermission)) {
            showStatus("Health Connect ist freigegeben.")
        } else {
            showStatus("Ohne Schreibrecht für Ernährung kann nichts gespeichert werden.")
        }
        refreshHealthState()
    }

    private val pickImage = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) loadImage(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        addOnNewIntentListener { newIntent ->
            setIntent(newIntent)
            handleShareIntent(newIntent)
        }
        if (savedInstanceState == null) handleShareIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshHealthState()
    }

    // ---------------------------------------------------------------- Oberfläche

    private fun dp(v: Int) = (v * resources.displayMetrics.density).roundToInt()

    private fun label(text: String, size: Float = 14f, bold: Boolean = false) = TextView(this).apply {
        this.text = text
        textSize = size
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(10), 0, dp(2))
    }

    private fun field(hint: String, number: Boolean = false) = EditText(this).apply {
        this.hint = hint
        inputType = if (number) {
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        } else {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        isSingleLine = true
    }

    private fun button(text: String, onClick: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        setOnClickListener { onClick() }
    }

    private fun buildUi() {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val root = ScrollView(this).apply {
            isFillViewport = true
            addView(content)
        }

        // Ränder für Statusleiste, Navigationsleiste und Tastatur
        val pad = dp(16)
        content.setPadding(pad, pad, pad, pad)
        root.setOnApplyWindowInsetsListener { _, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                content.setPadding(pad + bars.left, pad + bars.top, pad + bars.right, pad + bars.bottom)
            } else {
                @Suppress("DEPRECATION")
                content.setPadding(
                    pad + insets.systemWindowInsetLeft,
                    pad + insets.systemWindowInsetTop,
                    pad + insets.systemWindowInsetRight,
                    pad + insets.systemWindowInsetBottom,
                )
            }
            insets
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            text = "Kalorien Foto"
            textSize = 24f
            setTypeface(typeface, Typeface.BOLD)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(button("Einstellungen") {
            settingsBox.visibility =
                if (settingsBox.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        })
        content.addView(header)

        todayText = label("Heute: –", 16f, bold = true)
        content.addView(todayText)

        permButton = button("Health Connect freigeben") { requestHealthPermissions() }
        permButton.visibility = View.GONE
        content.addView(permButton)

        // Einstellungen
        settingsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        keyInput = field("sk-ant-…").apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(prefs.getString("api_key", ""))
        }
        modelInput = field(DEFAULT_MODEL).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setText(prefs.getString("model", DEFAULT_MODEL))
        }
        autoSaveBox = CheckBox(this).apply {
            text = "Nach der Analyse automatisch in Health Connect speichern"
            isChecked = prefs.getBoolean("auto_save", false)
        }
        settingsBox.addView(label("Claude API-Schlüssel", bold = true))
        settingsBox.addView(keyInput)
        settingsBox.addView(label("Modell", bold = true))
        settingsBox.addView(modelInput)
        settingsBox.addView(autoSaveBox)
        settingsBox.addView(button("Einstellungen speichern") {
            saveSettings()
            settingsBox.visibility = View.GONE
            showStatus("Einstellungen gespeichert.")
        })
        settingsBox.visibility =
            if (prefs.getString("api_key", "").isNullOrBlank()) View.VISIBLE else View.GONE
        content.addView(settingsBox)

        // Bild
        content.addView(button("Foto oder Screenshot auswählen") {
            pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        })
        content.addView(TextView(this).apply {
            text = "Tipp: In der Galerie oder direkt nach einem Screenshot auf „Teilen“ tippen und „Kalorien Foto“ wählen."
            textSize = 13f
            alpha = 0.7f
        })
        preview = ImageView(this).apply {
            adjustViewBounds = true
            maxHeight = dp(260)
            scaleType = ImageView.ScaleType.FIT_CENTER
            visibility = View.GONE
            setPadding(0, dp(8), 0, dp(8))
        }
        content.addView(preview, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        hintInput = field("Zusatzinfo, z. B. „halbe Portion“ oder „ohne Sauce“ (optional)")
        content.addView(hintInput)
        analyzeButton = button("Mit Claude analysieren") { analyze() }
        content.addView(analyzeButton)

        // Ergebnis
        content.addView(label("Ergebnis (kannst du anpassen)", 16f, bold = true))
        nameInput = field("Name der Mahlzeit")
        kcalInput = field("Kalorien (kcal)", number = true)
        proteinInput = field("Eiweiß (g)", number = true)
        carbsInput = field("Kohlenhydrate (g)", number = true)
        fatInput = field("Fett (g)", number = true)
        content.addView(label("Name"))
        content.addView(nameInput)
        content.addView(label("Kalorien (kcal)"))
        content.addView(kcalInput)
        content.addView(label("Eiweiß (g)"))
        content.addView(proteinInput)
        content.addView(label("Kohlenhydrate (g)"))
        content.addView(carbsInput)
        content.addView(label("Fett (g)"))
        content.addView(fatInput)
        content.addView(label("Mahlzeit"))
        mealSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                mealTypes.map { it.first },
            )
            setSelection(defaultMealIndex())
        }
        content.addView(mealSpinner)
        saveButton = button("In Health Connect speichern") { save() }
        content.addView(saveButton)

        statusText = TextView(this).apply {
            textSize = 15f
            setPadding(0, dp(12), 0, dp(24))
        }
        content.addView(statusText)

        setContentView(root)
    }

    private fun defaultMealIndex(): Int {
        val now = LocalTime.now()
        return when {
            now.isBefore(LocalTime.of(10, 30)) -> 0
            now.isBefore(LocalTime.of(14, 30)) -> 1
            now.isBefore(LocalTime.of(17, 0)) -> 3
            now.isBefore(LocalTime.of(22, 0)) -> 2
            else -> 3
        }
    }

    private fun showStatus(text: String) {
        statusText.text = text
    }

    private fun setBusy(value: Boolean) {
        busy = value
        analyzeButton.isEnabled = !value
        saveButton.isEnabled = !value
    }

    private fun saveSettings() {
        prefs.edit()
            .putString("api_key", keyInput.text.toString().trim())
            .putString("model", modelInput.text.toString().trim().ifEmpty { DEFAULT_MODEL })
            .putBoolean("auto_save", autoSaveBox.isChecked)
            .apply()
    }

    // ---------------------------------------------------------------- Health Connect

    private fun refreshHealthState() {
        val status = HealthConnectClient.getSdkStatus(this)
        if (status == HealthConnectClient.SDK_UNAVAILABLE) {
            healthClient = null
            permButton.visibility = View.GONE
            todayText.text = "Health Connect ist auf diesem Gerät nicht verfügbar."
            return
        }
        if (status == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED) {
            healthClient = null
            permButton.text = "Health Connect installieren oder aktualisieren"
            permButton.visibility = View.VISIBLE
            todayText.text = "Health Connect muss aktualisiert werden."
            return
        }
        val client = HealthConnectClient.getOrCreate(this)
        healthClient = client
        permButton.text = "Health Connect freigeben"
        lifecycleScope.launch {
            try {
                val granted = client.permissionController.getGrantedPermissions()
                permButton.visibility =
                    if (granted.contains(writePermission)) View.GONE else View.VISIBLE
                if (granted.contains(readPermission)) {
                    updateTodayTotal(client)
                } else {
                    todayText.text = "Heute: (keine Leseberechtigung)"
                }
            } catch (e: Exception) {
                todayText.text = "Health Connect: ${e.message}"
            }
        }
    }

    private suspend fun updateTodayTotal(client: HealthConnectClient) {
        try {
            val zone = ZoneId.systemDefault()
            val start = LocalDate.now(zone).atStartOfDay(zone).toInstant()
            val result = client.aggregate(
                AggregateRequest(
                    metrics = setOf(NutritionRecord.ENERGY_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(start, Instant.now()),
                )
            )
            val kcal = result[NutritionRecord.ENERGY_TOTAL]?.inKilocalories ?: 0.0
            todayText.text = "Heute gegessen: ${kcal.roundToInt()} kcal"
        } catch (e: Exception) {
            todayText.text = "Heute: –"
        }
    }

    private fun requestHealthPermissions() {
        val status = HealthConnectClient.getSdkStatus(this)
        if (status == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED) {
            val uri = Uri.parse("market://details?id=$HC_PACKAGE&url=healthconnect%3A%2F%2Fonboarding")
            startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage("com.android.vending"))
            return
        }
        permissionLauncher.launch(hcPermissions)
    }

    private fun save() {
        if (busy) return
        val client = healthClient
        if (client == null) {
            showStatus("Health Connect ist nicht verfügbar.")
            return
        }
        val kcal = parseNumber(kcalInput)
        if (kcal == null || kcal <= 0) {
            showStatus("Bitte eine Kalorienzahl eintragen.")
            return
        }
        val name = nameInput.text.toString().trim().ifEmpty { "Mahlzeit" }
        val protein = parseNumber(proteinInput)
        val carbs = parseNumber(carbsInput)
        val fat = parseNumber(fatInput)
        val mealType = mealTypes[mealSpinner.selectedItemPosition.coerceIn(0, mealTypes.lastIndex)].second

        setBusy(true)
        lifecycleScope.launch {
            try {
                val granted = client.permissionController.getGrantedPermissions()
                if (!granted.contains(writePermission)) {
                    showStatus("Bitte zuerst Health Connect freigeben.")
                    permButton.visibility = View.VISIBLE
                    return@launch
                }
                val end = Instant.now()
                val start = end.minusSeconds(60)
                val offset = ZoneId.systemDefault().rules.getOffset(end)
                val record = NutritionRecord(
                    startTime = start,
                    startZoneOffset = offset,
                    endTime = end,
                    endZoneOffset = offset,
                    metadata = Metadata.manualEntry(),
                    name = name,
                    mealType = mealType,
                    energy = Energy.kilocalories(kcal),
                    protein = protein?.let { Mass.grams(it) },
                    totalCarbohydrate = carbs?.let { Mass.grams(it) },
                    totalFat = fat?.let { Mass.grams(it) },
                )
                client.insertRecords(listOf(record))
                showStatus("✓ Gespeichert: $name, ${kcal.roundToInt()} kcal")
                if (granted.contains(readPermission)) updateTodayTotal(client)
                clearResult(keepStatus = true)
            } catch (e: Exception) {
                showStatus("Speichern fehlgeschlagen: ${e.message}")
            } finally {
                setBusy(false)
            }
        }
    }

    // ---------------------------------------------------------------- Bild und Claude

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        if (intent.type?.startsWith("image/") != true) return
        val uri: Uri? = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        if (uri != null) loadImage(uri)
    }

    private fun loadImage(uri: Uri) {
        lifecycleScope.launch {
            try {
                val (bitmap, b64) = withContext(Dispatchers.IO) { prepareImage(uri) }
                preview.setImageBitmap(bitmap)
                preview.visibility = View.VISIBLE
                imageBase64 = b64
                clearResult()
                mealSpinner.setSelection(defaultMealIndex())
                if (prefs.getString("api_key", "").isNullOrBlank()) {
                    settingsBox.visibility = View.VISIBLE
                    showStatus("Bitte zuerst deinen Claude API-Schlüssel eintragen und speichern.")
                } else {
                    analyze()
                }
            } catch (e: Exception) {
                showStatus("Bild konnte nicht geladen werden: ${e.message}")
            }
        }
    }

    private fun prepareImage(uri: Uri): Pair<Bitmap, String> {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            ?: throw IOException("Datei nicht lesbar")
        var sample = 1
        val longest = max(bounds.outWidth, bounds.outHeight)
        while (longest / (sample * 2) >= MAX_EDGE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: throw IOException("Unbekanntes Bildformat")
        val scale = min(1.0, MAX_EDGE.toDouble() / max(decoded.width, decoded.height))
        val bitmap = if (scale < 1.0) {
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).roundToInt(),
                (decoded.height * scale).roundToInt(),
                true,
            )
        } else {
            decoded
        }
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
        return bitmap to Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun analyze() {
        if (busy) return
        val b64 = imageBase64
        if (b64 == null) {
            showStatus("Bitte zuerst ein Foto oder einen Screenshot auswählen.")
            return
        }
        saveSettings()
        val apiKey = prefs.getString("api_key", "").orEmpty()
        if (apiKey.isBlank()) {
            settingsBox.visibility = View.VISIBLE
            showStatus("Bitte zuerst deinen Claude API-Schlüssel eintragen.")
            return
        }
        val model = prefs.getString("model", DEFAULT_MODEL).orEmpty().ifBlank { DEFAULT_MODEL }
        val hint = hintInput.text.toString().trim()

        setBusy(true)
        showStatus("Claude analysiert das Bild …")
        lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { callClaude(apiKey, model, b64, hint) }
                nameInput.setText(result.optString("name", "Mahlzeit"))
                kcalInput.setText(formatNumber(result.optDouble("kcal", 0.0), decimals = false))
                proteinInput.setText(formatNumber(result.optDouble("protein_g", 0.0)))
                carbsInput.setText(formatNumber(result.optDouble("kohlenhydrate_g", 0.0)))
                fatInput.setText(formatNumber(result.optDouble("fett_g", 0.0)))
                val note = result.optString("anmerkung", "")
                showStatus(if (note.isBlank()) "Fertig. Prüfen und speichern." else "Fertig. $note")
                setBusy(false)
                if (prefs.getBoolean("auto_save", false)) save()
            } catch (e: Exception) {
                showStatus("Analyse fehlgeschlagen: ${e.message}")
                setBusy(false)
            }
        }
    }

    private fun callClaude(apiKey: String, model: String, b64: String, hint: String): JSONObject {
        val prompt = buildString {
            append(
                """
                Du bist Ernährungsexperte. Das Bild kann ein Foto einer Mahlzeit oder eines Getränks sein,
                ein Nährwertetikett, eine Verpackung, eine Speisekarte oder ein Screenshot (z. B. aus einer
                Liefer-App, einem Rezept oder einem Restaurant). Bestimme, was gegessen wird, und schätze
                die Nährwerte für die gesamte gezeigte Portion. Steht auf dem Bild eine Nährwerttabelle,
                nutze diese Angaben und rechne sie auf die gezeigte bzw. übliche Portion um.

                Antworte ausschließlich mit einem JSON-Objekt, ohne weiteren Text:
                {"name": "kurzer deutscher Name", "kcal": Zahl, "protein_g": Zahl,
                 "kohlenhydrate_g": Zahl, "fett_g": Zahl,
                 "anmerkung": "ein kurzer Satz zur angenommenen Portionsgröße"}
                """.trimIndent()
            )
            if (hint.isNotEmpty()) {
                append("\n\nZusatzinfo vom Nutzer: ")
                append(hint)
            }
        }

        val image = JSONObject()
            .put("type", "image")
            .put(
                "source",
                JSONObject()
                    .put("type", "base64")
                    .put("media_type", "image/jpeg")
                    .put("data", b64),
            )
        val text = JSONObject().put("type", "text").put("text", prompt)
        val message = JSONObject()
            .put("role", "user")
            .put("content", JSONArray().put(image).put(text))
        val body = JSONObject()
            .put("model", model)
            .put("max_tokens", 1024)
            .put("messages", JSONArray().put(message))

        val conn = URL("https://api.anthropic.com/v1/messages").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 30_000
            conn.readTimeout = 120_000
            conn.setRequestProperty("content-type", "application/json")
            conn.setRequestProperty("x-api-key", apiKey)
            conn.setRequestProperty("anthropic-version", "2023-06-01")
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val response = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val msg = runCatching {
                    JSONObject(response).getJSONObject("error").getString("message")
                }.getOrDefault(response)
                throw IOException("API-Fehler $code: $msg")
            }

            val content = JSONObject(response).getJSONArray("content")
            val answer = StringBuilder()
            for (i in 0 until content.length()) {
                val block = content.getJSONObject(i)
                if (block.optString("type") == "text") answer.append(block.optString("text"))
            }
            val s = answer.indexOf("{")
            val e = answer.lastIndexOf("}")
            if (s < 0 || e <= s) throw IOException("Unerwartete Antwort: $answer")
            return JSONObject(answer.substring(s, e + 1))
        } finally {
            conn.disconnect()
        }
    }

    // ---------------------------------------------------------------- Hilfsfunktionen

    private fun clearResult(keepStatus: Boolean = false) {
        nameInput.setText("")
        kcalInput.setText("")
        proteinInput.setText("")
        carbsInput.setText("")
        fatInput.setText("")
        if (!keepStatus) showStatus("")
    }

    private fun parseNumber(input: EditText): Double? =
        input.text.toString().trim().replace(',', '.').toDoubleOrNull()

    private fun formatNumber(value: Double, decimals: Boolean = true): String {
        if (value.isNaN() || value <= 0.0) return if (decimals) "0" else ""
        return if (!decimals) {
            value.roundToInt().toString()
        } else {
            val rounded = (value * 10).roundToInt() / 10.0
            if (rounded % 1.0 == 0.0) rounded.toInt().toString()
            else String.format(Locale.US, "%.1f", rounded)
        }
    }
}
