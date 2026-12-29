package com.example.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.google.firebase.Timestamp
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale

private val ruLocale = Locale("ru", "RU")

fun formatRub(amount: Long): String {
    if (amount <= 0L) return "Цена не указана"
    val formatter = NumberFormat.getIntegerInstance(ruLocale)
    return "${formatter.format(amount)} ₽"
}

fun formatTimestampRu(timestamp: Timestamp?): String {
    if (timestamp == null) return "Только что"
    val formatter = SimpleDateFormat("dd.MM.yyyy, HH:mm", ruLocale)
    return formatter.format(timestamp.toDate())
}

fun formatDateShortRu(timestamp: Timestamp?): String {
    if (timestamp == null) return "—"
    val formatter = SimpleDateFormat("dd MMM", ruLocale)
    return formatter.format(timestamp.toDate())
}

fun safeOpenHttpsUrl(context: Context, rawUrl: String?) {
    val trimmed = rawUrl?.trim().orEmpty()
    if (trimmed.isEmpty()) {
        Toast.makeText(context, "Ссылка на товар не указана", Toast.LENGTH_SHORT).show()
        return
    }
    val uri = Uri.parse(trimmed)
    if (uri.scheme?.lowercase(Locale.ROOT) != "https" || uri.host.isNullOrBlank()) {
        Toast.makeText(context, "Допустимы только защищённые ссылки HTTPS", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    } catch (_: Exception) {
        Toast.makeText(context, "Не удалось открыть ссылку", Toast.LENGTH_SHORT).show()
    }
}

fun sanitizeFirestoreId(raw: String): String {
    val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").trim('_')
    return cleaned.take(100).ifBlank { "item_${System.currentTimeMillis()}" }
}
