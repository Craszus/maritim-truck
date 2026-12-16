# Maritim Truck

Opplæringsapp for nyansatte på Alnabru godsterminal: kart med spor, bygg, depoter og gangveier, tog, guider for henger og lasting av tog, glosser, utstyr, skift og kontakter. Virker uten nett.

## Installere på Android

1. Last ned `Maritim-Truck.apk` fra siste utgave under **Releases**.
2. Åpne filen på telefonen og tillat installasjon fra nettleseren.
3. Installer nye utgaver oppå den gamle. Avinstallerer du appen, forsvinner notatene som ligger på telefonen.

Krever Android 8 eller nyere.

## Oppdatering

Appen ser etter en ny utgave på GitHub når den starter. Den leser «Bygg <nummer>» i beskrivelsen av siste utgave, sjekker SHA-256 og lar Android installere. Dette krever at repoet er offentlig.

## Tillatelser

Appen spør om posisjon først når du trykker på posisjonsknappen. Posisjonen brukes bare til prikken på kartet og lagres ikke.

## Viktig

Plasseringen av depoter, kjøreruter og enkelte bygg er omtrentlig. Oppslag og instrukser på terminalen gjelder alltid først.

## Bygge selv

Krever Android SDK (platform 36, build-tools 36.0.0), Java og Python, i Git Bash: `VERSION=32 bash android/build.sh`. Skriptet lager en ny signeringsnøkkel hvis den mangler. En app signert med en annen nøkkel kan ikke oppdatere en installert utgave.

## Kilder

- Kartdata: © OpenStreetMap-bidragsytere, ODbL (openstreetmap.org/copyright)
- Bygningstyper: Kartverket, Matrikkelen
- Spornavn, lengder, depoter og sikkerhetsregler: Bane NOR
- Utstyrsbilder: KI-laget. Der et foto er brukt som mal, står fotograf og lisens bak sirkelen med ! på bildet. Disse bildene deles under samme lisens (CC BY-SA).
