package com.matheush.resizeprint

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AppTheme { WizardScreen() }
        }
    }
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme(primary = Color(0xFF90CAF9))
        else -> lightColorScheme(primary = Color(0xFF1565C0))
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WizardScreen(vm: PrintViewModel = viewModel()) {
    val context = LocalContext.current
    val steps = Step.entries
    BackHandler(enabled = vm.step.ordinal > 0) { vm.back() }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                "Etapa ${vm.step.ordinal + 1} de ${steps.size}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(vm.step.title, fontWeight = FontWeight.SemiBold)
                        }
                    },
                )
                LinearProgressIndicator(
                    progress = { (vm.step.ordinal + 1f) / steps.size },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (vm.step.ordinal > 0) {
                        OutlinedButton(
                            onClick = { vm.back() },
                            modifier = Modifier.weight(1f).height(56.dp),
                        ) { Text("Voltar", style = MaterialTheme.typography.titleMedium) }
                    }
                    if (vm.step != Step.PRINT) {
                        Button(
                            onClick = { vm.next() },
                            enabled = vm.canAdvance,
                            modifier = Modifier.weight(1f).height(56.dp),
                        ) { Text("Próximo", style = MaterialTheme.typography.titleMedium) }
                    } else {
                        val spec = vm.buildSpec()
                        val fits = spec.layoutFor(vm.paper.widthMm, vm.paper.heightMm).fits
                        Button(
                            onClick = { printPhotos(context, spec, vm.paper) },
                            enabled = fits,
                            modifier = Modifier.weight(1f).height(56.dp),
                        ) { Text("Imprimir", style = MaterialTheme.typography.titleMedium) }
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (vm.step) {
                Step.PHOTOS -> PhotosStep(vm)
                Step.SIZE -> SizeStep(vm)
                Step.TEMPLATE -> TemplateStep(vm)
                Step.PAPER -> PaperStep(vm)
                Step.FRAMING -> FramingStep(vm)
                Step.PRINT -> PrintStep(vm)
            }
        }
    }
}
