package org.cleanpipe.app.util

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.cleanpipe.app.App
import org.cleanpipe.app.settings.NewPipeSettings

object PermissionHelper {
    const val POST_NOTIFICATIONS_REQUEST_CODE = 779
    const val DOWNLOAD_DIALOG_REQUEST_CODE = 778
    const val DOWNLOADS_REQUEST_CODE = 777

    @JvmStatic
    fun checkStoragePermissions(activity: Activity, requestCode: Int): Boolean {
        if (NewPipeSettings.useStorageAccessFramework(activity)) {
            return true // Storage permissions are not needed for SAF
        }
        if (!checkReadStoragePermissions(activity, requestCode)) {
            return false
        }
        return checkWriteStoragePermissions(activity, requestCode)
    }

    @JvmStatic
    fun checkReadStoragePermissions(activity: Activity, requestCode: Int): Boolean {
        if (ContextCompat.checkSelfPermission(activity, Manifest.permission.READ_EXTERNAL_STORAGE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                activity,
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                ),
                requestCode
            )
            return false
        }
        return true
    }

    @JvmStatic
    fun checkWriteStoragePermissions(activity: Activity, requestCode: Int): Boolean {
        if (ContextCompat.checkSelfPermission(activity, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                activity,
                arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE),
                requestCode
            )
            return false
        }
        return true
    }

    @JvmStatic
    fun checkPostNotificationsPermission(activity: Activity, requestCode: Int): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            if (!App.instance.notificationsRequested) {
                ActivityCompat.requestPermissions(
                    activity,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    requestCode
                )
                App.instance.setNotificationsRequested()
                return false
            }
        }
        return true
    }
}
