package com.example.assettracker.util
import android.content.Context
import android.os.Build
import android.provider.Settings
import java.util.UUID
object DeviceInfoProvider {
    @Synchronized fun getDeviceId(context:Context):String {
        val prefs=context.getSharedPreferences("device_identity",Context.MODE_PRIVATE)
        prefs.getString("id",null)?.let { return it }
        val id=Settings.Secure.getString(context.contentResolver,Settings.Secure.ANDROID_ID)
            ?.takeIf { it.isNotBlank() && it!="9774d56d682e549c" } ?: UUID.randomUUID().toString()
        return "DEVICE_$id".also { prefs.edit().putString("id",it).commit() }
    }
    fun getDeviceModel()="${Build.MANUFACTURER} ${Build.MODEL}"
    fun getAndroidVersion()="Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
    fun getBuildDisplay()=Build.DISPLAY
}
