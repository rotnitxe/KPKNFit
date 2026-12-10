package com.example.kpkn.screens.progress.design.charts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kpkn.screens.onboarding.design.WizardColors
import com.example.kpkn.screens.onboarding.design.WizardFonts
import com.example.kpkn.screens.onboarding.design.entreno.SymbolPalette
import java.util.Locale

/** Elemento de una tira plana de métricas adaptativas (sin cajas anidadas ni truncados). */
data class AdaptiveMetricItem(
    val label: String,
    val value: String,
    val unit: String? = null,
    val footer: String,
    val valueColor: Color = WizardColors.text,
    val interactiveHint: Boolean = false,
    val onClick: (() -> Unit)? = null,
)

private val MetricLabelStyle = TextStyle(
    fontFamily = WizardFonts.body,
    fontWeight = FontWeight.SemiBold,
    fontSize = 10.5.sp,
    lineHeight = 14.sp,
    letterSpacing = 0.8.sp,
    color = WizardColors.textFaint,
)

private val MetricValueStyle = TextStyle(
    fontFamily = WizardFonts.body,
    fontWeight = FontWeight.SemiBold,
    fontSize = 18.sp,
    lineHeight = 22.sp,
    letterSpacing = (-0.2).sp,
    fontFeatureSettings = "'lnum' 1, 'tnum' 1",
)

private val MetricUnitSpan = SpanStyle(
    fontFamily = WizardFonts.body,
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    color = WizardColors.textMuted,
    letterSpacing = 0.sp,
)

private val MetricFooterStyle = TextStyle(
    fontFamily = WizardFonts.body,
    fontWeight = FontWeight.Normal,
    fontSize = 11.5.sp,
    lineHeight = 15.sp,
    fontFeatureSettings = "'tnum' 1",
)

/**
 * Tira horizontal de KPIs sin cajas anidadas que encoge sus cifras tabulares con [TextAutoSize.StepBased]
 * para garantizar 0 truncados («69,...», «6...») incluso en pantallas de 360 dp y escala tipográfica al 130 %.
 */
@Composable
fun KpknAdaptiveMetricStrip(
    items: List<AdaptiveMetricItem>,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val esLocale = remember { Locale.forLanguageTag("es") }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items.forEach { item ->
            val clickModifier = if (item.onClick != null) {
                Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = item.onClick,
                )
            } else {
                Modifier
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .then(clickModifier)
                    .semantics(mergeDescendants = true) {
                        val unitText = item.unit?.let { " $it" }.orEmpty()
                        contentDescription = "${item.label}: ${item.value}$unitText, ${item.footer}"
                    },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    BasicText(
                        text = item.label.uppercase(esLocale),
                        style = MetricLabelStyle,
                        maxLines = 1,
                        softWrap = false,
                        autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 10.5.sp, stepSize = 0.5.sp),
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (item.interactiveHint) {
                        Text(
                            text = "⇄",
                            style = MetricLabelStyle.copy(color = SymbolPalette.musculo, letterSpacing = 0.sp),
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                BasicText(
                    text = buildAnnotatedString {
                        append(item.value)
                        item.unit?.takeIf { it.isNotEmpty() }?.let { u ->
                            withStyle(MetricUnitSpan) { append(u) }
                        }
                    },
                    style = MetricValueStyle.copy(color = item.valueColor),
                    maxLines = 1,
                    softWrap = false,
                    autoSize = TextAutoSize.StepBased(minFontSize = 9.5.sp, maxFontSize = 18.sp, stepSize = 0.5.sp),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = item.footer,
                    style = MetricFooterStyle,
                    color = WizardColors.textFaint,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
