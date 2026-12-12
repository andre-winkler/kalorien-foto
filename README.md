# Kalorien Foto

Private Android-App: Foto oder Screenshot teilen → Claude schätzt Kalorien und Makros → Eintrag landet in Health Connect (und damit in Google Health).

## APK herunterladen

Nach jedem Push baut GitHub die App automatisch (Tab **Actions**). Die fertige Datei liegt danach unter
**Releases → „Neueste Version“ → KalorienFoto.apk**.

## Einrichten auf dem Handy

1. `KalorienFoto.apk` herunterladen und öffnen. Android fragt einmalig, ob der Browser Apps installieren darf → erlauben.
   Falls Google Play Protect warnt: „Trotzdem installieren“.
2. App öffnen, unter **Einstellungen** den Claude API-Schlüssel eintragen (von https://console.anthropic.com → API Keys) und speichern.
3. **Health Connect freigeben** tippen und Ernährung lesen + schreiben erlauben.
4. Fertig: Foto/Screenshot in der Galerie → **Teilen** → **Kalorien Foto**. Claude füllt die Werte aus, du tippst auf **In Health Connect speichern**.
   Wer nicht bestätigen will, aktiviert in den Einstellungen „automatisch speichern“.

## Kosten

Jede Analyse mit `claude-sonnet-5-5` kostet grob unter 1 Rappen. Das Modell lässt sich in den Einstellungen ändern
(z. B. `claude-haiku-5-5` ist noch günstiger, aber ungenauer).

## Hinweise

- Der API-Schlüssel wird nur lokal in der App gespeichert.
- Das Repository am besten **privat** lassen (es enthält den Signierschlüssel der App).
