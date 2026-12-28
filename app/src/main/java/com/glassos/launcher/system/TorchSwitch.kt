package com.glassos.launcher.system

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler

/** The flashlight. Needs no permission. Listens for its state only from the first use on. */
class TorchSwitch(private val context: Context) {
    private var isOn = false
    private var cameraId: String? = null

    fun toggle(): Boolean = runCatching {
        val manager = context.getSystemService(CameraManager::class.java) ?: return false
        val id = cameraId ?: manager.cameraIdList.firstOrNull {
            manager.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }?.also { found ->
            cameraId = found
            manager.registerTorchCallback(object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(changed: String, enabled: Boolean) {
                    if (changed == found) isOn = enabled
                }
            }, Handler(context.mainLooper))
        } ?: return false
        manager.setTorchMode(id, !isOn)
        isOn = !isOn
        true
    }.getOrDefault(false)

}
