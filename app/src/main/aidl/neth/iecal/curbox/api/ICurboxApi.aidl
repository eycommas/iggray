// DIKKAT: Bu dosya Curbox dokumanindaki metod listesine gore yazilmis TAHMINI bir kopyadir.
// Depodaki gercek dosya ile DEGISTIR (ustune yaz):
// https://github.com/curbox-app/curbox-android/blob/kt-rewrite/app/src/main/aidl/neth/iecal/curbox/api/ICurboxApi.aidl
package neth.iecal.curbox.api;

import android.os.Bundle;

interface ICurboxApi {
    int apiVersion();
    boolean isGranted();
    String execute(String command, in Bundle args);
    String query(String state);
    String list(String kind);
}
