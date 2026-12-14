package com.skriptor.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date

@Composable
fun ColorDot(color: Color, size: Dp = 10.dp) {
    Box(modifier = Modifier.size(size).background(color, CircleShape))
}

fun formatDate(epochMillis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(epochMillis))

fun languageName(code: String?): String =
    com.skriptor.android.data.LANGUAGES.firstOrNull { it.first == code }?.second ?: (code ?: "automatisch")
