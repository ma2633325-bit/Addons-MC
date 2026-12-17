package com.example.data.installer

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File

enum class LaunchResult {
    LAUNCHED_MINECRAFT,
    MINECRAFT_NOT_INSTALLED,
    FILE_MISSING,
    FAILED
}

class MinecraftInstallerLauncher(private val context: Context) {

    fun isMinecraftBedrockInstalled(): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    MINECRAFT_BEDROCK_PACKAGE,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(MINECRAFT_BEDROCK_PACKAGE, 0)
            }
            true
        }.getOrDefault(false)
    }

    /**
     * Launches a 1-tap automatic import directly into Minecraft Bedrock Edition
     * using a secure FileProvider content:// URI with read permission granted.
     */
    fun launchDirectImportIntoMinecraft(filePath: String): LaunchResult {
        val file = File(filePath)
        if (!file.exists()) return LaunchResult.FILE_MISSING

        if (!isMinecraftBedrockInstalled()) {
            return LaunchResult.MINECRAFT_NOT_INSTALLED
        }

        val contentUri = buildFileProviderUri(file) ?: return LaunchResult.FAILED

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, BEDROCK_MIME_TYPE)
            setPackage(MINECRAFT_BEDROCK_PACKAGE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return try {
            context.startActivity(intent)
            LaunchResult.LAUNCHED_MINECRAFT
        } catch (_: ActivityNotFoundException) {
            LaunchResult.MINECRAFT_NOT_INSTALLED
        } catch (_: Exception) {
            LaunchResult.FAILED
        }
    }

    /**
     * Opens the Android system chooser for opening the .mcpack/.mcworld/.mcaddon file
     * with any compatible app installed on the device.
     */
    fun openWithSystemChooser(filePath: String): Boolean {
        val file = File(filePath)
        if (!file.exists()) return false
        val contentUri = buildFileProviderUri(file) ?: return false

        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, BEDROCK_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(viewIntent, "Importar con Minecraft Bedrock").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return runCatching {
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    fun sharePackageFile(filePath: String, title: String): Boolean {
        val file = File(filePath)
        if (!file.exists()) return false
        val contentUri = buildFileProviderUri(file) ?: return false

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = BEDROCK_MIME_TYPE
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Compartir $title").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return runCatching {
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    fun openMinecraftInPlayStore(): Boolean {
        val marketIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("market://details?id=$MINECRAFT_BEDROCK_PACKAGE")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val webIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/apps/details?id=$MINECRAFT_BEDROCK_PACKAGE")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(marketIntent)
            true
        }.getOrElse {
            runCatching {
                context.startActivity(webIntent)
                true
            }.getOrDefault(false)
        }
    }

    fun openExternalHttpsUrl(rawUrl: String): Boolean {
        val cleaned = rawUrl.trim()
        if (!cleaned.startsWith("https://")) return false
        val uri = runCatching { Uri.parse(cleaned) }.getOrNull() ?: return false
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun shareDownloadLink(url: String): Boolean {
        val cleaned = url.trim()
        if (!cleaned.startsWith("https://")) return false
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Descargar BedrockHub (Addons y Mods para Minecraft Bedrock)")
            putExtra(Intent.EXTRA_TEXT, "Descarga BedrockHub para instalar addons y mods de Minecraft Bedrock:\n$cleaned")
        }
        val chooser = Intent.createChooser(shareIntent, "Compartir enlace de descarga").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    private fun buildFileProviderUri(file: File): Uri? {
        return runCatching {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
        }.getOrNull()
    }

    companion object {
        const val MINECRAFT_BEDROCK_PACKAGE = "com.mojang.minecraftpe"
        const val BEDROCK_MIME_TYPE = "application/octet-stream"
    }
}
