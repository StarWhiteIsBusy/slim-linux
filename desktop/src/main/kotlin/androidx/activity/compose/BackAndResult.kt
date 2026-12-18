@file:Suppress("unused")

package androidx.activity.compose

import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object DesktopBackDispatcher {
    private val handlers = mutableListOf<Pair<Boolean, () -> Unit>>()

    fun push(enabled: Boolean, onBack: () -> Unit): Int {
        handlers.add(enabled to onBack)
        return handlers.lastIndex
    }

    fun update(index: Int, enabled: Boolean, onBack: () -> Unit) {
        if (index in handlers.indices) handlers[index] = enabled to onBack
    }

    fun remove(index: Int) {
        if (index in handlers.indices) handlers[index] = false to {}
    }

    fun dispatch(): Boolean {
        for (i in handlers.indices.reversed()) {
            val (enabled, cb) = handlers[i]
            if (enabled) {
                cb()
                return true
            }
        }
        return false
    }
}

@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    val idx = remember { DesktopBackDispatcher.push(enabled, onBack) }
    DesktopBackDispatcher.update(idx, enabled, onBack)
    DisposableEffect(idx) {
        onDispose { DesktopBackDispatcher.remove(idx) }
    }
}

class ActivityResultLauncher<I>(private val launchBlock: (I) -> Unit) {
    fun launch(input: I) = launchBlock(input)
}

@Composable
fun <I, O> rememberLauncherForActivityResult(
    contract: ActivityResultContract<I, O>,
    onResult: (O) -> Unit,
): ActivityResultLauncher<I> {
    val scope = rememberCoroutineScope()
    return remember(contract, onResult) {
        ActivityResultLauncher { input ->
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    contract.executeDesktop(input)
                }
                onResult(result)
            }
        }
    }
}
