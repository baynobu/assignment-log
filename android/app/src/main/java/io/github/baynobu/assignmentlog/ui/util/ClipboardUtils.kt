package io.github.baynobu.assignmentlog.ui.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import io.github.baynobu.assignmentlog.data.db.MaterialEntity

object ClipboardUtils {
    fun buildCopyableMarkdown(material: MaterialEntity): String {
        val body = material.markdownContent.trim()
        val hasTopHeading = body.startsWith("# ")
        return buildString {
            if (!hasTopHeading) {
                append("# ")
                append(material.title.trim())
                append("\n\n")
            }
            if (!material.sourceUrl.isNullOrBlank() && !body.contains(material.sourceUrl)) {
                append("> Sumber: ")
                append(material.sourceUrl)
                append("\n\n")
            }
            append(body)
        }.trim()
    }

    fun copyMaterialMarkdown(context: Context, material: MaterialEntity) {
        val text = buildCopyableMarkdown(material)
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText(material.title, text))
        Toast.makeText(
            context,
            "Markdown disalin — siap tempel ke coding agent!",
            Toast.LENGTH_SHORT,
        ).show()
    }
}
