package ua.nika.phone

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.widget.Toast

/** The answer of the installer of Android to the update: confirm, installed, error. */
class UpdateReceiver : BroadcastReceiver() {
  companion object {
    const val ACTION = "ua.nika.phone.UPDATE_STATUS"
  }

  override fun onReceive(c: Context, intent: Intent) {
    val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
    if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
      val confirm: Intent? = intent.getParcelableExtra(Intent.EXTRA_INTENT)
      if (confirm != null) {
        confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
          c.startActivity(confirm)
        } catch (e: Exception) {
          // the person sees nothing: tries again
        }
      }
      return
    }
    if (status == PackageInstaller.STATUS_SUCCESS) return
    val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: ""
    // the second installation was cancelled, but this build is already the new one: say nothing
    if (status == PackageInstaller.STATUS_FAILURE_ABORTED && BuildConfig.VERSION_CODE >= intent.getIntExtra("target", Int.MAX_VALUE)) return
    if (status == PackageInstaller.STATUS_FAILURE_ABORTED) {
      Toast.makeText(c, c.getString(R.string.nika_ph_upd_aborted), Toast.LENGTH_LONG).show()
    } else {
      Toast.makeText(c, c.getString(R.string.nika_ph_upd_fail, msg), Toast.LENGTH_LONG).show()
    }
  }
}
