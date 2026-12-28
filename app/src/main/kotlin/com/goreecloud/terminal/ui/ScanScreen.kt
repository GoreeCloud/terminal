// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.ui

import android.util.Size
import androidx.activity.ComponentActivity
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.goreecloud.terminal.ssh.Code
import java.util.concurrent.Executors

/** The camera, and what lies over it. Pictures are only looked at in the memory of the app, and never kept. */
@Composable
fun ScanScreen(says: String?, busy: String?, found: (String) -> Unit, back: () -> Unit, type: () -> Unit) {
    var camera by remember { mutableStateOf<Camera?>(null) }; var light by remember { mutableStateOf(false) }; var none by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Ink.black)) {
        Eye({ camera = it; none = it == null }, found)
        ScanLooks(if (none) "The camera can’t be used right now." else says, busy, light, if (camera?.cameraInfo?.hasFlashUnit() == true) ({ light = !light; camera?.cameraControl?.enableTorch(light) }) else null, back, type)
    }
}
@Composable
private fun Eye(ready: (Camera?) -> Unit, found: (String) -> Unit) {
    val c = LocalContext.current as ComponentActivity; val now by rememberUpdatedState(found)
    val view = remember { PreviewView(c).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE; scaleType = PreviewView.ScaleType.FILL_CENTER } }
    DisposableEffect(Unit) {
        val look = Executors.newSingleThreadExecutor(); var gone = false; var all: ProcessCameraProvider? = null; val f = ProcessCameraProvider.getInstance(c)
        f.addListener({
            if (!gone) try {
                val p = f.get(); all = p; val seen = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
                val size = ResolutionSelector.Builder().setResolutionStrategy(ResolutionStrategy(Size(1280, 960), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build()
                val read = ImageAnalysis.Builder().setResolutionSelector(size).setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                read.setAnalyzer(look) { i -> i.use { val y = it.planes[0]; val b = ByteArray(y.buffer.remaining()).also { a -> y.buffer.get(a) }; if (b.size >= y.rowStride * (it.height - 1) + it.width) Code.see(b.copyOf(y.rowStride * it.height), y.rowStride, it.width, it.height)?.let { t -> view.post { if (!gone) now(t) } } } }
                p.unbindAll(); ready(p.bindToLifecycle(c, CameraSelector.DEFAULT_BACK_CAMERA, seen, read))
            } catch (e: Exception) { ready(null) }
        }, c.mainExecutor)
        onDispose { gone = true; all?.unbindAll(); look.shutdown() }
    }
    AndroidView({ view }, Modifier.fillMaxSize())
}

/** The approved drawing "Scan its code" (docs/design/scan.png), without what the camera sees. */
@Composable
fun ScanLooks(says: String?, busy: String?, light: Boolean, lamp: (() -> Unit)?, back: () -> Unit, type: () -> Unit) = Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
    Row(Modifier.fillMaxWidth().padding(12.dp, 8.dp), Arrangement.SpaceBetween) {
        Round(Lines.BACK, "Back", press = back)
        if (lamp != null) Round("M8 3h8v4l-2 3v10a1 1 0 0 1-1 1h-2a1 1 0 0 1-1-1V10L8 7zM12 13v2", if (light) "Light off" else "Light on", if (light) Ink.sheet else Ink.raised, press = lamp)
    }
    Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp), Alignment.Center) {
        Box(Modifier.widthIn(max = 270.dp)) { Drawing(270f, 278f, null) { for (p in listOf("M4 52V30a26 26 0 0 1 26-26h22", "M218 4h22a26 26 0 0 1 26 26v22", "M266 226v22a26 26 0 0 1-26 26h-22", "M52 274H30a26 26 0 0 1-26-26v-22")) stroke(p, Ink.amber, 8f) } }
    }
    Column(Modifier.padding(10.dp).clip(RoundedCornerShape(36.dp)).background(Ink.raised).padding(24.dp, 24.dp, 24.dp, 10.dp), Arrangement.spacedBy(14.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Title(busy ?: "Hold the phone up to the code", size = 26.sp); Words(says ?: "Nothing to type, nothing to compare. The computer then asks on its own screen if this phone may come in.", color = if (says != null) Ink.gold else Ink.soft) }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF3A3D45)))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { Words("The computer shows the code after", size = 14.sp, color = Ink.quiet, high = 1.4f); Words("gc-terminal add", color = Ink.gold, mono = true) }
        Plain("Type it instead", Modifier.fillMaxWidth(), press = type)
    }
}
