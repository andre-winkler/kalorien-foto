package ch.kalorienfoto.app

import android.app.Activity
import android.os.Bundle
import android.widget.ScrollView
import android.widget.TextView

class PrivacyActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (20 * resources.displayMetrics.density).toInt()
        val text = TextView(this).apply {
            textSize = 16f
            setPadding(pad, pad * 3, pad, pad)
            text = """
                Datenschutz – Kalorien Foto

                Diese App ist eine private App für den Eigengebrauch.

                • Bilder, die du teilst oder auswählst, werden zur Auswertung an die Claude-API von Anthropic geschickt (mit deinem eigenen API-Schlüssel). Die App selbst speichert keine Bilder.
                • Die geschätzten Nährwerte (Name, Kalorien, Eiweiß, Kohlenhydrate, Fett, Mahlzeit) werden nur nach Health Connect geschrieben.
                • Die App liest aus Health Connect nur deine Ernährungsdaten von heute, um die Tagessumme anzuzeigen.
                • Es gibt keine Werbung, kein Tracking und keinen eigenen Server.
            """.trimIndent()
        }
        setContentView(ScrollView(this).apply { addView(text) })
    }
}
