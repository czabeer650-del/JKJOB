package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale

object PhoneUtils {
    fun normalizePhone(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.length == 10 -> "91$digits"
            digits.length in 11..15 -> digits
            else -> ""
        }
    }

    fun formatDisplay(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.length == 12 && digits.startsWith("91") ->
                "+91 ${digits.substring(2, 7)} ${digits.substring(7)}"
            digits.length == 10 ->
                "+91 ${digits.substring(0, 5)} ${digits.substring(5)}"
            digits.isNotBlank() -> "+$digits"
            else -> "Not added"
        }
    }

    fun launchWhatsAppApply(
        context: Context,
        employerPhone: String,
        jobTitle: String,
        company: String,
        applicantName: String,
        applicantPhone: String,
        note: String,
    ): Boolean {
        val normalized = normalizePhone(employerPhone)
        if (normalized.isEmpty()) return false
        val message = buildString {
            appendLine("Hello $company team,")
            appendLine("I am applying for *$jobTitle* via JK JOB.")
            appendLine("Name: $applicantName")
            appendLine("Phone: ${formatDisplay(applicantPhone)}")
            if (note.isNotBlank()) {
                appendLine("Note: ${note.trim()}")
            }
        }
        val uri = Uri.parse("https://wa.me/$normalized?text=${Uri.encode(message)}")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun formatTimestamp(timestamp: Timestamp?): String {
        val date = timestamp?.toDate() ?: return "Just now"
        return SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(date)
    }
}
