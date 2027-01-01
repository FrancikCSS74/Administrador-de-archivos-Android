package com.example.filemanager

import android.os.Build
import androidx.annotation.Keep

@Keep
class StorageUserService : IStorageService.Stub() {

    override fun destroy() {
        System.exit(0)
    }

    override fun grantStorageAccess(packageName: String): String {
        return try {
            val commands = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                listOf(
                    arrayOf(
                        "/system/bin/appops", "set", "--uid", packageName,
                        "MANAGE_EXTERNAL_STORAGE", "allow"
                    )
                )
            } else {
                listOf(
                    arrayOf(
                        "/system/bin/pm", "grant", packageName,
                        "android.permission.READ_EXTERNAL_STORAGE"
                    ),
                    arrayOf(
                        "/system/bin/pm", "grant", packageName,
                        "android.permission.WRITE_EXTERNAL_STORAGE"
                    )
                )
            }
            commands.forEach { execute(it) }
            ""
        } catch (e: Exception) {
            e.message ?: e.javaClass.simpleName
        }
    }

    private fun execute(command: Array<String>) {
        val process = Runtime.getRuntime().exec(command)
        val exitCode = process.waitFor()
        if (exitCode != 0) {
            val error = process.errorStream.bufferedReader().readText().trim()
            throw IllegalStateException(
                error.ifEmpty { "Command failed with exit code $exitCode" }
            )
        }
    }
}
