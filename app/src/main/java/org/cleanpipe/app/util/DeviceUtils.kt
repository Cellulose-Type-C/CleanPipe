package org.cleanpipe.app.util

import android.annotation.SuppressLint
import android.app.UiModeManager
import android.content.Context
import android.content.Context.INPUT_SERVICE
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Point
import android.hardware.input.InputManager
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import android.util.TypedValue
import android.view.InputDevice
import android.view.KeyEvent
import android.view.WindowInsets
import android.view.WindowManager
import android.webkit.CookieManager
import androidx.annotation.Dimension
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.preference.PreferenceManager
import org.cleanpipe.app.App
import org.cleanpipe.app.R

object DeviceUtils {
    private const val AMAZON_FEATURE_FIRE_TV = "amazon.hardware.fire_tv"
    private val SAMSUNG = Build.MANUFACTURER == "samsung"
    private var isTV: Boolean? = null
    private var isFireTV: Boolean? = null

    const val MEDIA_TUNNELING_DEVICE_BLACKLIST_VERSION = 1015

    private val HI3798MV200 = Build.VERSION.SDK_INT == 24 && Build.DEVICE == "Hi3798MV200"
    private val CVT_MT5886_EU_1G = Build.VERSION.SDK_INT == 24 && Build.DEVICE == "cvt_mt5886_eu_1g"
    private val REALTEKATV = Build.VERSION.SDK_INT == 25 && Build.DEVICE == "RealtekATV"
    private val PH7M_EU_5596 = Build.VERSION.SDK_INT >= 26 && Build.DEVICE == "PH7M_EU_5596"
    private val QM16XE_U = Build.VERSION.SDK_INT == 23 && Build.DEVICE == "QM16XE_U"
    private val BRAVIA_VH1 = Build.VERSION.SDK_INT == 29 && Build.DEVICE == "BRAVIA_VH1"
    private val BRAVIA_VH2 = Build.VERSION.SDK_INT == 29 && Build.DEVICE == "BRAVIA_VH2"
    private val BRAVIA_ATV2 = Build.DEVICE == "BRAVIA_ATV2"
    private val BRAVIA_ATV3_4K = Build.DEVICE == "BRAVIA_ATV3_4K"
    private val TX_50JXW834 = Build.DEVICE == "TX_50JXW834"
    private val HMB9213NW = Build.DEVICE == "HMB9213NW"
    private val LONAVLA = Build.DEVICE == "lonavla"
    private val G10 = Build.DEVICE == "G10"

    @JvmStatic
    fun isFireTv(): Boolean {
        isFireTV?.let { return it }
        val result = App.instance.packageManager.hasSystemFeature(AMAZON_FEATURE_FIRE_TV)
        isFireTV = result
        return result
    }

    @JvmStatic
    fun isTv(context: Context): Boolean {
        isTV?.let { return it }
        val pm = App.instance.packageManager

        var tv = ContextCompat.getSystemService(context, UiModeManager::class.java)
            ?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            isFireTv() ||
            pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val isBatteryAbsent = context.getSystemService(BatteryManager::class.java)
                .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) == 0
            tv = tv || (
                isBatteryAbsent &&
                    !pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN) &&
                    pm.hasSystemFeature(PackageManager.FEATURE_USB_HOST) &&
                    pm.hasSystemFeature(PackageManager.FEATURE_ETHERNET)
                )
        }

        isTV = tv
        return tv
    }

    @JvmStatic
    fun isDesktopMode(context: Context): Boolean {
        val im = context.getSystemService(INPUT_SERVICE) as InputManager
        for (id in im.inputDeviceIds) {
            val inputDevice = im.getInputDevice(id) ?: continue
            if (inputDevice.supportsSource(InputDevice.SOURCE_BLUETOOTH_STYLUS) ||
                inputDevice.supportsSource(InputDevice.SOURCE_MOUSE) ||
                inputDevice.supportsSource(InputDevice.SOURCE_STYLUS) ||
                inputDevice.supportsSource(InputDevice.SOURCE_TOUCHPAD) ||
                inputDevice.supportsSource(InputDevice.SOURCE_TRACKBALL)
            ) {
                return true
            }
        }

        val uiModeManager = ContextCompat.getSystemService(context, UiModeManager::class.java)
        if (uiModeManager != null &&
            uiModeManager.currentModeType == Configuration.UI_MODE_TYPE_DESK
        ) {
            return true
        }

        if (!SAMSUNG) {
            return false
        }

        try {
            val config = context.resources.configuration
            val configClass = config.javaClass
            val semDesktopModeEnabledConst = configClass.getField("SEM_DESKTOP_MODE_ENABLED").getInt(configClass)
            val currentMode = configClass.getField("semDesktopModeEnabled").getInt(config)
            if (semDesktopModeEnabledConst == currentMode) {
                return true
            }
        } catch (_: NoSuchFieldException) {
        } catch (_: IllegalAccessException) {
        }

        @SuppressLint("WrongConstant")
        val desktopModeManager = context.applicationContext.getSystemService("desktopmode")
        if (desktopModeManager != null) {
            try {
                val getDesktopModeStateMethod = desktopModeManager.javaClass.getDeclaredMethod("getDesktopModeState")
                val desktopModeState = getDesktopModeStateMethod.invoke(desktopModeManager)
                val desktopModeStateClass = desktopModeState!!.javaClass
                val getEnabledMethod = desktopModeStateClass.getDeclaredMethod("getEnabled")
                val enabledStatus = getEnabledMethod.invoke(desktopModeState) as Int
                if (enabledStatus == desktopModeStateClass.getDeclaredField("ENABLED").getInt(desktopModeStateClass)) {
                    return true
                }
            } catch (_: Exception) {
            }
        }

        return false
    }

    @JvmStatic
    fun isTablet(context: Context): Boolean {
        val tabletModeSetting = PreferenceManager.getDefaultSharedPreferences(context)
            .getString(context.getString(R.string.tablet_mode_key), "")
        if (tabletModeSetting == context.getString(R.string.tablet_mode_on_key)) {
            return true
        } else if (tabletModeSetting == context.getString(R.string.tablet_mode_off_key)) {
            return false
        }
        return (context.resources.configuration.screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK) >=
            Configuration.SCREENLAYOUT_SIZE_LARGE
    }

    @JvmStatic
    fun isConfirmKey(keyCode: Int): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_CENTER,
        KeyEvent.KEYCODE_ENTER,
        KeyEvent.KEYCODE_SPACE,
        KeyEvent.KEYCODE_NUMPAD_ENTER -> true

        else -> false
    }

    @JvmStatic
    fun dpToPx(@Dimension(unit = Dimension.DP) dp: Int, context: Context): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        dp.toFloat(),
        context.resources.displayMetrics
    ).toInt()

    @JvmStatic
    fun spToPx(@Dimension(unit = Dimension.SP) sp: Int, context: Context): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP,
        sp.toFloat(),
        context.resources.displayMetrics
    ).toInt()

    @JvmStatic
    fun isLandscape(context: Context): Boolean = context.resources.displayMetrics.heightPixels < context.resources.displayMetrics.widthPixels

    @JvmStatic
    fun isInMultiWindow(activity: AppCompatActivity): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && activity.isInMultiWindowMode

    @JvmStatic
    fun hasAnimationsAnimatorDurationEnabled(context: Context): Boolean = Settings.System.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f
    ) != 0f

    @JvmStatic
    @Suppress("DEPRECATION")
    fun getWindowHeight(windowManager: WindowManager): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val windowMetrics = windowManager.currentWindowMetrics
        val windowInsets = windowMetrics.windowInsets
        val insets = windowInsets.getInsetsIgnoringVisibility(
            WindowInsets.Type.navigationBars() or WindowInsets.Type.displayCutout()
        )
        windowMetrics.bounds.height() - (insets.top + insets.bottom)
    } else {
        val point = Point()
        windowManager.defaultDisplay.getSize(point)
        point.y
    }

    @JvmStatic
    fun shouldSupportMediaTunneling(): Boolean = !HI3798MV200 &&
        !CVT_MT5886_EU_1G &&
        !REALTEKATV &&
        !QM16XE_U &&
        !BRAVIA_VH1 &&
        !BRAVIA_VH2 &&
        !BRAVIA_ATV2 &&
        !BRAVIA_ATV3_4K &&
        !PH7M_EU_5596 &&
        !TX_50JXW834 &&
        !HMB9213NW &&
        !LONAVLA &&
        !G10

    @JvmStatic
    fun supportsWebView(): Boolean = try {
        CookieManager.getInstance()
        true
    } catch (_: Throwable) {
        false
    }
}
