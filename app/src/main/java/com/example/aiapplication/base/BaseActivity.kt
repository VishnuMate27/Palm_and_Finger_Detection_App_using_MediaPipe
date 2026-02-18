package com.example.aiapplication.base

import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment

abstract class BaseActivity : AppCompatActivity() {

    private var permissionCallback: ((Boolean) -> Unit)? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.all { it.value }
        if (allGranted) {
            permissionCallback?.invoke(true)
        } else {
            val deniedPermissions = permissions.filter { !it.value }.keys
            handlePermissionDenied(deniedPermissions)
            permissionCallback?.invoke(false)
        }
        permissionCallback = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
    }

    fun requestPermissions(
        permissions: Array<String>,
        rationale: String = "This permission is required for the app to function properly.",
        callback: (Boolean) -> Unit
    ) {
        val notGranted = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        when {
            notGranted.isEmpty() -> callback(true)
            notGranted.any { shouldShowRequestPermissionRationale(it) } -> {
                showPermissionRationale(rationale) {
                    permissionCallback = callback
                    permissionLauncher.launch(notGranted.toTypedArray())
                }
            }
            else -> {
                permissionCallback = callback
                permissionLauncher.launch(notGranted.toTypedArray())
            }
        }
    }

    fun hasPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun showPermissionRationale(rationale: String, onAccept: () -> Unit) {
        AlertDialog.Builder(this)
            .setTitle("Permission Required")
            .setMessage(rationale)
            .setPositiveButton("Grant") { _, _ -> onAccept() }
            .setNegativeButton("Deny") { dialog, _ ->
                dialog.dismiss()
                permissionCallback?.invoke(false)
                permissionCallback = null
            }
            .setCancelable(false)
            .show()
    }

    private fun handlePermissionDenied(deniedPermissions: Set<String>) {
        val message = "The following permissions were denied: ${
            deniedPermissions.joinToString(", ") { it.substringAfterLast(".") }
        }. Some features may not work properly."
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

}