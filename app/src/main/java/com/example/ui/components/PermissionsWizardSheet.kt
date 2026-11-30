package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.aod.OptimizationStep
import com.example.aod.OptimizationSummary
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ElectricSapphire
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.IceCyan
import com.example.ui.theme.OledOutline
import com.example.ui.theme.OledOutlineSubtle
import com.example.ui.theme.OledSurface
import com.example.ui.theme.OledSurfaceElevated

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionsWizardBottomSheet(
    optimizationSummary: OptimizationSummary,
    onRequestStep: (OptimizationStep) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val steps = optimizationSummary.stepStatuses
    var manuallySelectedStep by remember(optimizationSummary.nextPendingStep) {
        mutableStateOf<OptimizationStep?>(null)
    }
    val highlightedStep = remember(optimizationSummary, manuallySelectedStep) {
        val candidate = manuallySelectedStep
        val isCandidatePending = candidate != null && steps.any { it.first == candidate && !it.second }
        if (isCandidatePending) candidate else optimizationSummary.nextPendingStep
    }
    val animatedProgress by animateFloatAsState(
        targetValue = if (optimizationSummary.totalSteps > 0) {
            optimizationSummary.completedSteps.toFloat() / optimizationSummary.totalSteps.toFloat()
        } else 1f,
        animationSpec = tween(400),
        label = "permWizardProgress"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = OledSurface,
        modifier = Modifier.testTag("permissions_wizard_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(
                                if (optimizationSummary.isFullyOptimized) EmeraldContainer
                                else ElectricSapphire.copy(alpha = 0.22f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (optimizationSummary.isFullyOptimized) {
                                Icons.Filled.VerifiedUser
                            } else {
                                Icons.Filled.Shield
                            },
                            contentDescription = null,
                            tint = if (optimizationSummary.isFullyOptimized) EmeraldActive else IceCyan,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = if (optimizationSummary.isFullyOptimized) {
                                "¡Todo configurado al 100%!"
                            } else {
                                "Pongamos Always On al 100%"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (optimizationSummary.isFullyOptimized) {
                                "Todos los permisos esenciales y recomendados están activos"
                            } else {
                                "Faltan ${optimizationSummary.pendingStepsCount} de ${optimizationSummary.totalSteps} accesos para que nunca falle"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (optimizationSummary.isFullyOptimized) EmeraldActive else IceCyan
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("close_permissions_wizard_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Cerrar asistente de permisos",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Progreso de compatibilidad",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${optimizationSummary.completedSteps}/${optimizationSummary.totalSteps} (${optimizationSummary.completionPercent}%)",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (optimizationSummary.isFullyOptimized) EmeraldActive else IceCyan,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { animatedProgress },
                color = if (optimizationSummary.isFullyOptimized) EmeraldActive else IceCyan,
                trackColor = OledSurfaceElevated,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(50))
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (highlightedStep != null) {
                val stepIndex = steps.indexOfFirst { it.first == highlightedStep }.coerceAtLeast(0)
                AnimatedContent(targetState = highlightedStep, label = "highlightedStepCard") { step ->
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = OledSurfaceElevated),
                        border = BorderStroke(1.5.dp, IceCyan.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = AmberContainer,
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.4f))
                                ) {
                                    Text(
                                        text = "Siguiente acceso · Paso ${stepIndex + 1}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = AmberWarning,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Icon(
                                    imageVector = stepIcon(step),
                                    contentDescription = null,
                                    tint = IceCyan,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = step.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = step.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                color = ElectricSapphire.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, ElectricSapphire.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.TouchApp,
                                        contentDescription = null,
                                        tint = IceCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = step.howToEnable,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            Button(
                                onClick = { onRequestStep(step) },
                                shape = RoundedCornerShape(16.dp),
                                contentPadding = PaddingValues(0.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("wizard_grant_current_step_button")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .background(
                                            brush = Brush.horizontalGradient(
                                                colors = listOf(ElectricSapphire, IceCyan)
                                            ),
                                            shape = RoundedCornerShape(16.dp)
                                        )
                                        .padding(horizontal = 16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "Conceder «${step.shortTitle}» ahora",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color(0xFF041322)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                            contentDescription = null,
                                            tint = Color(0xFF041322),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = EmeraldContainer.copy(alpha = 0.65f)),
                    border = BorderStroke(1.5.dp, EmeraldActive),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = EmeraldActive,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "¡Perfecto! Tu Always On funcionará al 100%",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Ya puedes bloquear tu pantalla con total tranquilidad: el reloj se abrirá al instante y sin cierres.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldActive,
                                contentColor = Color(0xFF032117)
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("wizard_done_button")
                        ) {
                            Text("¡Listo, empezar a usar!")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Lista completa de accesos necesarios",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))

            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = OledSurfaceElevated),
                border = BorderStroke(1.dp, OledOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    steps.forEachIndexed { index, (step, granted) ->
                        val isHighlighted = step == highlightedStep
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = !granted) {
                                    manuallySelectedStep = step
                                    onRequestStep(step)
                                }
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                                .testTag("wizard_step_${step.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (granted) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = when {
                                    granted -> EmeraldActive
                                    isHighlighted -> IceCyan
                                    else -> AmberWarning
                                },
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = step.shortTitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isHighlighted) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (granted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                                )
                                if (!granted) {
                                    Text(
                                        text = step.title,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (granted) {
                                Text(
                                    text = "Activo",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = EmeraldActive
                                )
                            } else {
                                Surface(
                                    color = if (isHighlighted) IceCyan.copy(alpha = 0.16f) else AmberContainer,
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        text = step.actionLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isHighlighted) IceCyan else AmberWarning,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                        if (index < steps.lastIndex) {
                            HorizontalDivider(color = OledOutlineSubtle)
                        }
                    }
                }
            }

            if (!optimizationSummary.isFullyOptimized) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Concederlos ahora evita cierres inesperados, pantallas bloqueadas y consumo extra.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("wizard_remind_later_button")
                ) {
                    Text(
                        text = "Recordármelo más tarde",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun MissingPermissionsPersistentCard(
    optimizationSummary: OptimizationSummary,
    onOpenWizard: () -> Unit,
    onRequestStep: (OptimizationStep) -> Unit,
    modifier: Modifier = Modifier
) {
    if (optimizationSummary.isFullyOptimized) return
    val pendingSteps = optimizationSummary.stepStatuses.filter { !it.second }.map { it.first }
    val nextStep = optimizationSummary.nextPendingStep

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("missing_permissions_persistent_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = OledSurface),
        border = BorderStroke(1.5.dp, AmberWarning.copy(alpha = 0.65f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(AmberContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            tint = AmberWarning,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Faltan ${optimizationSummary.pendingStepsCount} permisos para ir al 100%",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Completado al ${optimizationSummary.completionPercent}% · Toca para activarlos rápido",
                            style = MaterialTheme.typography.bodySmall,
                            color = AmberWarning
                        )
                    }
                }
                Surface(
                    color = AmberContainer,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = "${optimizationSummary.completedSteps}/${optimizationSummary.totalSteps}",
                        style = MaterialTheme.typography.labelMedium,
                        color = AmberWarning,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = {
                    if (optimizationSummary.totalSteps > 0) {
                        optimizationSummary.completedSteps.toFloat() / optimizationSummary.totalSteps.toFloat()
                    } else 1f
                },
                color = AmberWarning,
                trackColor = OledSurfaceElevated,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
            )

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Por favor concede estos accesos para que Always On aparezca siempre al bloquear, muestre tus avisos y no lo cierre la batería.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (pendingSteps.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(pendingSteps) { step ->
                        Surface(
                            color = OledSurfaceElevated,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(50))
                                .clickable { onRequestStep(step) }
                                .testTag("pending_perm_chip_${step.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = stepIcon(step),
                                    contentDescription = null,
                                    tint = AmberWarning,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = step.shortTitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Filled.ChevronRight,
                                    contentDescription = null,
                                    tint = AmberWarning,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onOpenWizard,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberWarning,
                        contentColor = Color(0xFF1E1300)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("open_permissions_wizard_button")
                ) {
                    Text("Completar permisos ahora")
                }
                if (nextStep != null) {
                    OutlinedButton(
                        onClick = { onRequestStep(nextStep) },
                        border = BorderStroke(1.dp, OledOutline),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("quick_grant_next_perm_button")
                    ) {
                        Text(nextStep.actionLabel, color = IceCyan)
                    }
                }
            }
        }
    }
}

private fun stepIcon(step: OptimizationStep): ImageVector = when (step) {
    OptimizationStep.OVERLAY -> Icons.Filled.Layers
    OptimizationStep.POST_NOTIFICATIONS -> Icons.Filled.NotificationsActive
    OptimizationStep.NOTIFICATION_LISTENER -> Icons.Filled.LockOpen
    OptimizationStep.FULL_SCREEN_INTENT -> Icons.Filled.DisplaySettings
    OptimizationStep.UNRESTRICTED_BATTERY -> Icons.Filled.BatterySaver
    OptimizationStep.WRITE_SETTINGS -> Icons.Filled.DisplaySettings
}
