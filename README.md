# TrailVision - Aplicatie GPS Android

Aplicatia este construita pentru Android Studio Iguana, in Kotlin + Jetpack Compose, si ofera:

- harta reala Google Maps;
- inregistrare traseu in timp real;
- trasee salvate local si afisate pe harta cu linii groase colorate;
- marker "omulet" draggable pentru punctul dorit;
- deschidere Street View (IRL) pentru punctul selectat.

## 1) Ce trebuie configurat

1. Deschide proiectul in Android Studio Iguana.
2. Mergi in `app/src/main/AndroidManifest.xml`.
3. Inlocuieste:
   - `PASTE_YOUR_GOOGLE_MAPS_API_KEY_HERE`
   cu cheia ta Google Maps API.
4. Activeaza in Google Cloud urmatoarele API-uri:
   - Maps SDK for Android
   - Street View Static API (optional, dar util)

## 2) Cum functioneaza

- `Start tracking` incepe inregistrarea punctelor GPS.
- `Pauza tracking` opreste temporar urmarirea.
- `Salveaza traseu` salveaza traseul curent in memorie locala.
- `Sterge istoric` elimina toate traseele salvate.
- `Vezi IRL (Street View)` deschide vizualizarea stradala pentru marker-ul omulet (sau locatia ta daca nu a fost mutat).

## 3) Observatii tehnice

- Datele sunt salvate local in `SharedPreferences` sub forma JSON.
- Pentru o versiune avansata poti adauga:
  - Room Database;
  - export GPX;
  - heatmap pentru zone frecvent vizitate;
  - tracking in background cu Foreground Service.
