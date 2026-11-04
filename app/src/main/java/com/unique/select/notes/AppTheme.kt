package com.unique.select.notes

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val NotesLightScheme = lightColorScheme(
    primary = Color(0xFF626B78), onPrimary = Color.White, secondary = Color(0xFF625F68),
    background = Color(0xFFFFF7FF), surface = Color(0xFFFFF7FF), surfaceVariant = Color(0xFFE7E0E9),
    onSurface = Color(0xFF211F26), outline = Color(0xFF817987)
)
private val NotesDarkScheme = darkColorScheme(
    primary = Color(0xFFA8CBE7), onPrimary = Color(0xFF253746), secondary = Color(0xFFC4C9D2),
    background = Color(0xFF151219), surface = Color(0xFF20252B), surfaceVariant = Color(0xFF36333B),
    onSurface = Color(0xFFE7E0E8), outline = Color(0xFF938D99)
)

@Composable
fun UniqueNotesTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) NotesDarkScheme else NotesLightScheme, content = content)
}
