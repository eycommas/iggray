# IG Gri

Instagram'in gunluk renkli suresi (varsayilan 30 dk) dolunca Curbox'taki gri tonlama grubunu acar,
gece yarisi sifirlanir.

## Kurulum
1. Curbox'ta Instagram'i iceren bir GRI TONLAMA grubu olustur. Bu grubu elle acma; uygulama yonetir.
2. Curbox'ta API'yi ac (Reducers > Curbox API).
3. app/src/main/aidl/neth/iecal/curbox/api/ICurboxApi.aidl dosyasini depodaki gercegiyle degistir:
   https://github.com/curbox-app/curbox-android/blob/kt-rewrite/app/src/main/aidl/neth/iecal/curbox/api/ICurboxApi.aidl
4. Android Studio'da klasoru ac, Run ile telefona yukle (veya Build > Build APK).
5. Uygulamada sirayla: kullanim erisimi, Curbox API izni, pil kisitlamasi, Baslat.
