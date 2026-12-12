# Kalorien Foto

Foto oder Screenshot → Claude schätzt Kalorien und Makros → Eintrag landet in Google Health.

Zwei Varianten:

- **Web-App** (Ordner `docs/`, läuft über GitHub Pages): schreibt über die Google Health API direkt in dein Google-Health-Konto. Keine Installation nötig.
- **Android-App** (Ordner `app/`): schreibt über Health Connect auf dem Handy. Muss als APK installiert werden.

## Web-App

Adresse: https://andre-winkler.github.io/kalorien-foto/

In den Einstellungen der Seite brauchst du den Claude API-Schlüssel und die Client-ID eines eigenen Google-Cloud-Projekts
(Google Health API aktiviert, Testmodus, du selbst als Testnutzer, Scopes `googlehealth.nutrition.readonly` und
`googlehealth.nutrition.writeonly`, OAuth-Client vom Typ Webanwendung mit JavaScript-Ursprung `https://andre-winkler.github.io`).

## Android-App

### APK herunterladen

Nach jedem Push baut GitHub die App automatisch (Tab **Actions**). Die fertige Datei liegt danach unter
**Releases → „Neueste Version“ → KalorienFoto.apk**.

### Einrichten auf dem Handy

1. `KalorienFoto.apk` herunterladen und öffnen. Android fragt einmalig, ob der Browser Apps installieren darf → erlauben.
   Falls Google Play Protect warnt: „Trotzdem installieren“.
2. App öffnen, unter **Einstellungen** den Claude API-Schlüssel eintragen (von https://console.anthropic.com → API Keys) und speichern.
3. **Health Connect freigeben** tippen und Ernährung lesen + schreiben erlauben.
4. Fertig: Foto/Screenshot in der Galerie → **Teilen** → **Kalorien Foto**. Claude füllt die Werte aus, du tippst auf **In Health Connect speichern**.
   Wer nicht bestätigen will, aktiviert in den Einstellungen „automatisch speichern“.

### Kosten

Jede Analyse mit `claude-sonnet-5-5` kostet grob unter 1 Rappen. Das Modell lässt sich in den Einstellungen ändern
(z. B. `claude-haiku-5-5` ist noch günstiger, aber ungenauer).

### Hinweise

- Der API-Schlüssel wird nur lokal in der App gespeichert.
