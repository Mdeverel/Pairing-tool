package id.pairing.nearby

import android.app.Application

class App : Application() {
    /** Satu instance untuk seluruh proses, agar tetap hidup saat Activity dibuat ulang atau di latar belakang. */
    val nm by lazy { NearbyManager(this) }
}
