# #Bash Auto 🚗

Android aplikacija – dash ekran za auto (Android Auto + telefon u držaču).
Crna pozadina, zeleni 1px okviri, izgled kao meni auta.

- **Lijevo – mini navigacija:** strelica skretanja, metri i ulica iz Google Maps / Waze navigacije, brzinomjer (km/h), trip kilometri, smjer (S/I/J/Z)
- **Centar – player:** slika albuma, naziv, izvođač, traka napretka, ⏮ ⏯ ⏭
- **Desno – lista pjesama:** tabovi **MP3** (sve pjesme s telefona), **RADIO** (BiH, Srbija, Hrvatska, Crna Gora), **YMUSIC** (kontrola i red pjesama iz YMusica)
- Responsivno: položeno = 3 kolone, uspravno = jedno ispod drugog; isti dizajn na ekranu auta

## Prvo pokretanje (telefon)
1. Dozvoli muziku, lokaciju i obavijesti.
2. ⚙ → **Pristup obavijestima** → uključi #Bash Auto (treba za YMusic i Maps strelice).

## Na ekran auta (Android Auto)
Android Auto pokazuje samo aplikacije koje su „s Play Storea“. Za vlastiti APK:

1. Android Auto → Postavke → 10× tapni **Verzija** → ⋮ → **Postavke za programere** → uključi **Nepoznati izvori**.
2. Na telefonu: Postavke → O telefonu → 7× tapni **Broj verzije** → **Opcije za programere** → uključi **USB otklanjanje grešaka**.
3. Na računaru (Android platform-tools / adb), telefon spojen kablom:
   ```
   adb install -r -i com.android.vending BashAuto.apk
   ```
4. Spoji telefon s autom → #Bash Auto je među aplikacijama.

Svaku novu verziju instaliraj istom komandom. Na telefonu aplikacija radi i bez ovoga.

APK se gradi automatski (GitHub Actions) → **Releases**.

Radio stanice: [radio-browser.info](https://www.radio-browser.info) (besplatni katalog).

Instagram: [@basa.gtm](https://instagram.com/basa.gtm) · ☕ [paypal.me/basagtm](https://paypal.me/basagtm)
