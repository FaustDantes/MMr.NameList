package com.michalmarcin.namelist.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.michalmarcin.namelist.R

enum class Section { PEOPLE, EVENTS }

/** F37: "People · Events" under the title. Text tabs; the open one is underlined in the accent color (ADR-038, ADR-043). */
@Composable
fun SectionTabs(selected: Section, onSelect: (Section) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().selectableGroup().testTag("sectionTabs"),
        horizontalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Section.entries.forEach { section ->
            val label = stringResource(if (section == Section.PEOPLE) R.string.section_people else R.string.section_events)
            val isSelected = section == selected
            val colors = MaterialTheme.colorScheme
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .selectable(selected = isSelected, onClick = { if (!isSelected) onSelect(section) }, role = Role.Tab)
                    .testTag("section-${section.name.lowercase()}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) colors.onSurface else colors.onSurfaceVariant,
                    modifier = Modifier
                        .drawBehind {
                            if (isSelected) {
                                val line = 2.dp.toPx()
                                drawRect(colors.primary, topLeft = Offset(0f, size.height - line), size = Size(size.width, line))
                            }
                        }
                        .padding(vertical = 6.dp),
                )
            }
        }
    }
}
